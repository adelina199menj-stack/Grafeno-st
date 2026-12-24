package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.KoriAnimeApp
import com.example.core.concurrency.AppDispatchers
import com.example.core.media.BannerMediaCache
import com.example.core.media.ProfileMediaFormatUtils
import com.example.core.media.ProfileMediaLimits
import com.example.core.network.UrlSecurity
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private val posterExtractSemaphore = Semaphore(permits = 2)
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private val posterExtractDispatcher = AppDispatchers.io.limitedParallelism(2)
private const val POSTER_EXTRACT_TIMEOUT_MS = 4_500L
private const val BANNER_VIDEO_MAX_WIDTH = 1280
private const val BANNER_VIDEO_MAX_HEIGHT = 720
private const val BANNER_VIDEO_MAX_FPS = 30
private const val BANNER_VIDEO_BUFFER_BYTES = 3 * 1024 * 1024

private object VideoPosterCache {
    private const val MAX_ENTRIES = 24
    private val map = object : LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    @Synchronized
    fun get(key: String): ImageBitmap? = map[key]

    @Synchronized
    fun put(key: String, value: ImageBitmap) {
        map[key] = value
    }

    @Synchronized
    fun clear() {
        map.clear()
    }
}

/**
 * Single-slot warm [ExoPlayer] holder used ONLY for the user's primary profile hero banner.
 * Keeps at most 1 prepared decoder pipeline in memory so returning to Perfil resumes
 * instantaneously with frame 0 already decoded, while pausing immediately when detached.
 * Released on memory pressure, logout, or cache clearing.
 */
@OptIn(UnstableApi::class)
private object WarmBannerPlayerHolder {
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var mediaKey: String? = null
    private var inUse: Boolean = false
    private var evictWhenReleased: Boolean = false
    private var lastWidth: Int = 0
    private var lastHeight: Int = 0
    private var boundTextureView: java.lang.ref.WeakReference<TextureView>? = null

    private fun runOnMain(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    @Synchronized
    fun acquire(
        context: Context,
        desiredMediaKey: String,
    ): AcquiredPlayer {
        if (!inUse && player != null) {
            inUse = true
            val alreadyLoaded = (mediaKey == desiredMediaKey)
            return AcquiredPlayer(
                player = player!!,
                isWarmPool = true,
                alreadyLoadedSameMedia = alreadyLoaded,
                cachedWidth = if (alreadyLoaded) lastWidth else 0,
                cachedHeight = if (alreadyLoaded) lastHeight else 0,
            )
        }
        if (player == null && !inUse) {
            val created = buildBannerExoPlayer(context)
            player = created
            mediaKey = null
            inUse = true
            return AcquiredPlayer(
                player = created,
                isWarmPool = true,
                alreadyLoadedSameMedia = false,
                cachedWidth = 0,
                cachedHeight = 0,
            )
        }
        // Another surface already owns the single warm slot; create a regular disposable player.
        return AcquiredPlayer(
            player = buildBannerExoPlayer(context),
            isWarmPool = false,
            alreadyLoadedSameMedia = false,
            cachedWidth = 0,
            cachedHeight = 0,
        )
    }

    @Synchronized
    fun markPrepared(target: ExoPlayer, key: String) {
        if (player === target) {
            mediaKey = key
        }
    }

    @Synchronized
    fun updateVideoSize(target: ExoPlayer, width: Int, height: Int) {
        if (player === target) {
            lastWidth = width
            lastHeight = height
        }
    }

    @Synchronized
    fun bindTextureView(target: ExoPlayer, view: TextureView) {
        if (player === target) {
            boundTextureView = java.lang.ref.WeakReference(view)
        }
    }

    @Synchronized
    fun isEvicted(target: ExoPlayer): Boolean {
        return player !== target || evictWhenReleased
    }

    @Synchronized
    fun unbindTextureView(target: ExoPlayer, view: TextureView) {
        if (player === target && boundTextureView?.get() === view) {
            boundTextureView = null
        }
    }

    @Synchronized
    fun releaseToPool(target: ExoPlayer, evict: Boolean) {
        if (player === target) {
            val shouldEvict = evict || evictWhenReleased
            val tv = boundTextureView?.get()
            boundTextureView = null
            inUse = false
            evictWhenReleased = false
            if (shouldEvict) {
                player = null
                mediaKey = null
                lastWidth = 0
                lastHeight = 0
                runOnMain {
                    runCatching {
                        if (tv != null) target.clearVideoTextureView(tv)
                        target.stop()
                        target.clearMediaItems()
                        target.release()
                    }
                }
            } else {
                runOnMain {
                    runCatching {
                        if (tv != null) target.clearVideoTextureView(tv)
                        target.pause()
                    }
                }
            }
        } else {
            runOnMain {
                runCatching {
                    target.stop()
                    target.clearMediaItems()
                    target.release()
                }
            }
        }
    }

    @Synchronized
    fun releaseAll() {
        val current = player ?: return
        val tv = boundTextureView?.get()
        boundTextureView = null
        if (inUse) {
            // Composable is still mounted (e.g. NavHost exit animation): stop decoding now and
            // defer final player.release() until onDispose to avoid use-after-release.
            evictWhenReleased = true
            mediaKey = null
            lastWidth = 0
            lastHeight = 0
            runOnMain {
                runCatching {
                    if (tv != null) current.clearVideoTextureView(tv)
                    current.pause()
                    current.stop()
                    current.clearMediaItems()
                }
            }
            return
        }
        player = null
        mediaKey = null
        inUse = false
        evictWhenReleased = false
        lastWidth = 0
        lastHeight = 0
        runOnMain {
            runCatching {
                if (tv != null) current.clearVideoTextureView(tv)
                current.stop()
                current.clearMediaItems()
                current.release()
            }
        }
    }

    data class AcquiredPlayer(
        val player: ExoPlayer,
        val isWarmPool: Boolean,
        val alreadyLoadedSameMedia: Boolean,
        val cachedWidth: Int,
        val cachedHeight: Int,
    )
}

internal fun getVideoPosterFromMemory(key: String): ImageBitmap? = VideoPosterCache.get(key)

internal fun putVideoPosterInMemory(key: String, value: ImageBitmap) {
    VideoPosterCache.put(key, value)
}

internal fun releaseWarmBannerPlayer() {
    WarmBannerPlayerHolder.releaseAll()
}

internal fun clearVideoPosterCache() {
    VideoPosterCache.clear()
    WarmBannerPlayerHolder.releaseAll()
    CommentBannerVideoPool.releaseAll()
    BannerMediaCache.clearRedirectAndPrefetchState()
}

@OptIn(UnstableApi::class)
private fun buildBannerExoPlayer(context: Context): ExoPlayer {
    val appContext = context.applicationContext
    val okHttpClient = (appContext as? KoriAnimeApp)?.container?.httpClient?.okHttpClient
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ 1_500,
            /* maxBufferMs = */ 6_000,
            /* bufferForPlaybackMs = */ 250,
            /* bufferForPlaybackAfterRebufferMs = */ 1_000,
        )
        .setTargetBufferBytes(BANNER_VIDEO_BUFFER_BYTES)
        .setPrioritizeTimeOverSizeThresholds(false)
        .build()
    val trackSelector = DefaultTrackSelector(appContext).apply {
        parameters = buildUponParameters()
            .setMaxVideoSize(BANNER_VIDEO_MAX_WIDTH, BANNER_VIDEO_MAX_HEIGHT)
            .setMaxVideoFrameRate(BANNER_VIDEO_MAX_FPS)
            .build()
    }
    val dataSourceFactory = BannerMediaCache.createDataSourceFactory(appContext, okHttpClient)
    return ExoPlayer.Builder(appContext)
        .setLoadControl(loadControl)
        .setTrackSelector(trackSelector)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .build()
        .apply {
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = false
        }
}

/**
 * Loads a lightweight static poster frame for video banners:
 * RAM cache -> tiny LRU disk cache (max 48 files) -> remote/local extraction fallback.
 */
@Composable
fun rememberVideoBannerPoster(
    context: Context,
    mediaValue: String,
): State<ImageBitmap?> {
    val cached = remember(mediaValue) { VideoPosterCache.get(mediaValue) }
    return produceState<ImageBitmap?>(initialValue = cached, key1 = mediaValue) {
        if (value != null || mediaValue.isBlank()) return@produceState
        val appContext = context.applicationContext

        // 1. Check tiny persistent disk poster cache first (~5–10 ms, zero network!)
        val fromDisk = withContext(AppDispatchers.io) {
            BannerMediaCache.loadPosterFromDisk(appContext, mediaValue)
        }
        if (fromDisk != null) {
            val img = fromDisk.asImageBitmap()
            VideoPosterCache.put(mediaValue, img)
            value = img
            return@produceState
        }

        // 2. Fallback to MediaMetadataRetriever only when no poster exists yet
        val extracted = withContext(posterExtractDispatcher) {
            posterExtractSemaphore.withPermit {
                withTimeoutOrNull(POSTER_EXTRACT_TIMEOUT_MS) {
                    runCatching {
                        val uri: Uri = when {
                            ProfileMediaFormatUtils.isVideoDataUri(mediaValue) -> {
                                materializeVideoDataUriToCache(appContext, mediaValue)
                            }
                            ProfileMediaFormatUtils.isVideoUrl(mediaValue) -> {
                                val httpClient = (appContext as? KoriAnimeApp)?.container?.httpClient
                                val resolved = BannerMediaCache.resolvePlaybackUrl(
                                    rawUrl = mediaValue,
                                    okHttpClient = httpClient?.okHttpClient,
                                ) ?: return@runCatching null
                                if (httpClient != null) {
                                    httpClient.prewarmHosts(listOf(resolved))
                                }
                                if (!UrlSecurity.isPublicHttpsUrl(resolved)) return@runCatching null
                                Uri.parse(resolved)
                            }
                            else -> null
                        } ?: return@runCatching null

                        val safeRemoteUrl = if (uri.scheme != "file") {
                            UrlSecurity.resolvePublicHttpsNoRedirect(uri.toString()) ?: return@runCatching null
                        } else {
                            null
                        }

                        val retriever = MediaMetadataRetriever()
                        try {
                            if (uri.scheme == "file") {
                                retriever.setDataSource(uri.path)
                            } else {
                                retriever.setDataSource(safeRemoteUrl ?: return@runCatching null, emptyMap())
                            }
                            val bmp: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                                retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 240)
                            } else {
                                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            }
                            if (bmp != null) {
                                BannerMediaCache.savePosterToDisk(appContext, mediaValue, bmp)
                                bmp.asImageBitmap()
                            } else {
                                null
                            }
                        } finally {
                            runCatching { retriever.release() }
                        }
                    }.getOrNull()
                }
            }
        }
        if (extracted != null) {
            VideoPosterCache.put(mediaValue, extracted)
            value = extracted
        }
    }
}

/**
 * TextureView-backed Media3 ExoPlayer for looping WebM/MP4 profile banners.
 * Uses bounded LRU disk caching ([BannerMediaCache]), canonical cache keys across CDN/Drive
 * redirects, 250 ms startup buffering, smooth poster-to-video crossfade, and an optional
 * single-slot warm player ([preferWarmPlayer]) for instant return to the user's own profile.
 */
@OptIn(UnstableApi::class)
@Composable
fun ProfileBannerVideoSurface(
    mediaValue: String,
    modifier: Modifier = Modifier,
    directUri: Uri? = null,
    enabled: Boolean = true,
    muted: Boolean = true,
    volume: Float = 0.8f,
    alignX: Float = 0f,
    alignY: Float = 0f,
    zoom: Float = 1f,
    trimStartMs: Long = 0L,
    trimEndMs: Long? = null,
    maxDurationMs: Long = ProfileMediaLimits.MAX_EXTERNAL_MEDIA_DURATION_MS,
    preferWarmPlayer: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentAlignX by rememberUpdatedState(alignX)
    val currentAlignY by rememberUpdatedState(alignY)
    val currentZoom by rememberUpdatedState(zoom)
    val currentMediaValue by rememberUpdatedState(mediaValue)

    val cacheKey = remember(mediaValue, directUri) {
        directUri?.toString() ?: BannerMediaCache.canonicalCacheKey(mediaValue)
    }

    val acquired = remember(context, preferWarmPlayer) {
        if (preferWarmPlayer) {
            WarmBannerPlayerHolder.acquire(context, cacheKey)
        } else {
            WarmBannerPlayerHolder.AcquiredPlayer(
                player = buildBannerExoPlayer(context),
                isWarmPool = false,
                alreadyLoadedSameMedia = false,
                cachedWidth = 0,
                cachedHeight = 0,
            )
        }
    }
    val player = acquired.player
    val hadError = remember { AtomicBoolean(false) }

    var videoWidth by remember { mutableIntStateOf(acquired.cachedWidth) }
    var videoHeight by remember { mutableIntStateOf(acquired.cachedHeight) }
    var firstFrameRendered by remember(mediaValue, directUri) {
        mutableStateOf(acquired.alreadyLoadedSameMedia && acquired.cachedWidth > 0)
    }
    val currentVideoWidth by rememberUpdatedState(videoWidth)
    val currentVideoHeight by rememberUpdatedState(videoHeight)
    val boundTextureViewRef = remember { AtomicReference<TextureView?>(null) }
    val posterCapturedForKey = remember { AtomicReference<String?>(null) }

    val surfaceAlpha by animateFloatAsState(
        targetValue = if (firstFrameRendered) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "banner_video_fade_in",
    )

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                    WarmBannerPlayerHolder.updateVideoSize(player, videoSize.width, videoSize.height)
                }
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
                // Capture a tiny poster directly from the already-decoded frame if none is cached yet.
                val key = currentMediaValue
                if (key.isNotBlank() &&
                    VideoPosterCache.get(key) == null &&
                    posterCapturedForKey.getAndSet(key) != key
                ) {
                    val tv = boundTextureViewRef.get()
                    if (tv != null && tv.isAvailable) {
                        runCatching {
                            val bmp = tv.getBitmap(480, 240)
                            if (bmp != null) {
                                VideoPosterCache.put(key, bmp.asImageBitmap())
                                BannerMediaCache.savePosterToDisk(context.applicationContext, key, bmp)
                            }
                        }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.isCurrentMediaItemLive) {
                    // Reject unbounded live streams so decorative banners never run indefinitely.
                    hadError.set(true)
                    runCatching {
                        player.stop()
                        player.clearMediaItems()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                hadError.set(true)
                firstFrameRendered = false
                runCatching {
                    player.stop()
                    player.clearMediaItems()
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
        }
    }

    LaunchedEffect(player, mediaValue, directUri, enabled, trimStartMs, trimEndMs, maxDurationMs) {
        if (!enabled) {
            player.pause()
            if (!acquired.isWarmPool) {
                player.stop()
                player.clearMediaItems()
            }
            return@LaunchedEffect
        }

        // Fast-path: warm player already holds this exact banner prepared in memory!
        if (acquired.isWarmPool &&
            acquired.alreadyLoadedSameMedia &&
            !hadError.get() &&
            player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_IDLE
        ) {
            player.repeatMode = Player.REPEAT_MODE_ONE
            player.volume = if (muted) 0f else volume.coerceIn(0f, 1f)
            player.playWhenReady = true
            firstFrameRendered = true
            return@LaunchedEffect
        }

        val isExternalHttps = directUri == null && ProfileMediaFormatUtils.isVideoUrl(mediaValue)
        val okHttpClient = (context.applicationContext as? KoriAnimeApp)?.container?.httpClient?.okHttpClient
        val resolvedUri: Uri? = directUri ?: withContext(AppDispatchers.io) {
            when {
                ProfileMediaFormatUtils.isVideoDataUri(mediaValue) -> {
                    materializeVideoDataUriToCache(context.applicationContext, mediaValue)
                }
                isExternalHttps -> {
                    BannerMediaCache.resolvePlaybackUrl(mediaValue, okHttpClient)?.let(Uri::parse)
                }
                else -> null
            }
        }

        if (acquired.isWarmPool && WarmBannerPlayerHolder.isEvicted(player)) {
            return@LaunchedEffect
        }

        if (resolvedUri == null) {
            player.stop()
            player.clearMediaItems()
            return@LaunchedEffect
        }

        val safeStartMs = trimStartMs.coerceAtLeast(0L)
        val effectiveEndMs: Long? = if (isExternalHttps) {
            val hardCapEnd = safeStartMs + maxDurationMs.coerceAtLeast(1_000L)
            if (trimEndMs != null) minOf(trimEndMs, hardCapEnd) else hardCapEnd
        } else {
            trimEndMs
        }

        val itemBuilder = MediaItem.Builder()
            .setUri(resolvedUri)
            .setCustomCacheKey(cacheKey)
        if (safeStartMs > 0L || effectiveEndMs != null) {
            val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(safeStartMs)
            if (effectiveEndMs != null && effectiveEndMs > safeStartMs + 300L) {
                clipBuilder.setEndPositionMs(effectiveEndMs)
            }
            itemBuilder.setClippingConfiguration(clipBuilder.build())
        }

        hadError.set(false)
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.volume = if (muted) 0f else volume.coerceIn(0f, 1f)
        player.setMediaItem(itemBuilder.build())
        player.prepare()
        player.playWhenReady = true
        if (acquired.isWarmPool) {
            WarmBannerPlayerHolder.markPrepared(player, cacheKey)
        }
    }

    LaunchedEffect(player, muted, volume) {
        player.volume = if (muted) 0f else volume.coerceIn(0f, 1f)
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_RESUME -> if (currentEnabled) player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(player) {
        onDispose {
            runCatching {
                val tv = boundTextureViewRef.getAndSet(null)
                if (tv != null) {
                    player.clearVideoTextureView(tv)
                }
            }
            WarmBannerPlayerHolder.releaseToPool(player, evict = !acquired.isWarmPool || hadError.get())
        }
    }

    AndroidView(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = surfaceAlpha },
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        if (boundTextureViewRef.getAndSet(this@apply) !== this@apply) {
                            WarmBannerPlayerHolder.bindTextureView(player, this@apply)
                            player.setVideoTextureView(this@apply)
                        }
                        applyCenterCropMatrix(
                            this@apply,
                            currentVideoWidth,
                            currentVideoHeight,
                            currentAlignX,
                            currentAlignY,
                            currentZoom,
                        )
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                        applyCenterCropMatrix(
                            this@apply,
                            currentVideoWidth,
                            currentVideoHeight,
                            currentAlignX,
                            currentAlignY,
                            currentZoom,
                        )
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        if (boundTextureViewRef.compareAndSet(this@apply, null)) {
                            WarmBannerPlayerHolder.unbindTextureView(player, this@apply)
                            runCatching { player.clearVideoTextureView(this@apply) }
                        }
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
            }
        },
        update = { textureView ->
            if (textureView.isAvailable) {
                if (boundTextureViewRef.getAndSet(textureView) !== textureView) {
                    WarmBannerPlayerHolder.bindTextureView(player, textureView)
                    player.setVideoTextureView(textureView)
                }
                applyCenterCropMatrix(textureView, videoWidth, videoHeight, alignX, alignY, zoom)
            }
        },
    )
}

internal fun applyCenterCropMatrix(
    textureView: TextureView,
    videoWidth: Int,
    videoHeight: Int,
    alignX: Float,
    alignY: Float,
    zoom: Float,
) {
    val viewW = textureView.width.toFloat()
    val viewH = textureView.height.toFloat()
    if (viewW <= 0f || viewH <= 0f || videoWidth <= 0 || videoHeight <= 0) return

    val safeZoom = zoom.coerceIn(1f, 3f)
    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val viewRatio = viewW / viewH

    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = (videoRatio / viewRatio) * safeZoom
        scaleY = safeZoom
    } else {
        scaleX = safeZoom
        scaleY = (viewRatio / videoRatio) * safeZoom
    }

    val scaledW = viewW * scaleX
    val scaledH = viewH * scaleY
    val biasX = (alignX.coerceIn(-1f, 1f) + 1f) * 0.5f
    val biasY = (alignY.coerceIn(-1f, 1f) + 1f) * 0.5f
    val dx = -((scaledW - viewW) * biasX)
    val dy = -((scaledH - viewH) * biasY)

    val matrix = Matrix().apply {
        setScale(scaleX, scaleY, 0f, 0f)
        postTranslate(dx, dy)
    }
    textureView.setTransform(matrix)
}

private val videoCacheLock = Any()
private const val MAX_VIDEO_BASE64_CHARS = 520_000
private const val MAX_VIDEO_DECODED_BYTES = 380 * 1024

internal fun materializeVideoDataUriToCache(
    context: Context,
    dataUri: String,
): Uri? = runCatching {
    val base64Part = dataUri.substringAfter("base64,", "")
    if (base64Part.isBlank() || base64Part.length > MAX_VIDEO_BASE64_CHARS) return@runCatching null
    val bytes = Base64.decode(base64Part, Base64.DEFAULT)
    if (bytes.isEmpty() || bytes.size > MAX_VIDEO_DECODED_BYTES) return@runCatching null

    val cacheFolder = File(context.cacheDir, "banner_video").apply { mkdirs() }
    val mime = ProfileMediaFormatUtils.dataUriMimeType(dataUri)
    val ext = when {
        mime.contains("webm") -> "webm"
        mime.contains("mp4") -> "mp4"
        mime.contains("quicktime") -> "mov"
        else -> "webm"
    }
    val hash = sha256VideoShortHex(bytes)
    val targetFile = File(cacheFolder, "banner_$hash.$ext")
    synchronized(videoCacheLock) {
        if (!targetFile.exists() || targetFile.length() != bytes.size.toLong()) {
            val tmpFile = File(cacheFolder, "banner_${hash}_${Thread.currentThread().id}.tmp")
            try {
                tmpFile.writeBytes(bytes)
                if (!tmpFile.renameTo(targetFile)) {
                    targetFile.writeBytes(bytes)
                }
            } finally {
                if (tmpFile.exists()) tmpFile.delete()
            }
        }
        targetFile.setLastModified(System.currentTimeMillis())
        trimVideoCache(cacheFolder, maxFiles = 16, keepFile = targetFile)
    }
    Uri.fromFile(targetFile)
}.getOrNull()

private fun sha256VideoShortHex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return buildString(32) {
        for (i in 0 until 16) {
            append(((digest[i].toInt() and 0xFF) or 0x100).toString(16).substring(1))
        }
    }
}

private fun trimVideoCache(folder: File, maxFiles: Int, keepFile: File) {
    val files = folder.listFiles()?.toList().orEmpty().filter { it.extension != "tmp" }
    if (files.size <= maxFiles) return
    val activeCutoffMs = System.currentTimeMillis() - 30_000L
    files
        .filter { it.absolutePath != keepFile.absolutePath && it.lastModified() < activeCutoffMs }
        .sortedBy { it.lastModified() }
        .take((files.size - maxFiles).coerceAtLeast(0))
        .forEach { it.delete() }
}
