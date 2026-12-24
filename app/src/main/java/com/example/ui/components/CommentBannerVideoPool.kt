package com.example.ui.components

import android.content.Context
import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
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
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Bounded, audio-disabled [ExoPlayer] pool dedicated to animated banners inside comment threads.
 *
 * Limits memory and hardware MediaCodec decoders even on threads with 100+ comments:
 * - Hard cap of [MAX_POOL_PLAYERS] players total across the process.
 * - Audio renderer disabled (`C.TRACK_TYPE_AUDIO`), zero volume, and no audio focus requests.
 * - Video track capped at 480x160 @ 24 fps with a 512 KB buffer.
 * - Released immediately on memory pressure, cache clear, or ON_STOP/fullscreen transitions.
 */
@OptIn(UnstableApi::class)
object CommentBannerVideoPool {
    private const val MAX_POOL_PLAYERS = 2
    private const val COMMENT_VIDEO_MAX_WIDTH = 480
    private const val COMMENT_VIDEO_MAX_HEIGHT = 160
    private const val COMMENT_VIDEO_MAX_FPS = 24
    private const val COMMENT_VIDEO_BUFFER_BYTES = 512 * 1024
    private const val COMMENT_POSTER_WIDTH_PX = 360
    private const val COMMENT_POSTER_HEIGHT_PX = 110

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private class Slot(val player: ExoPlayer) {
        var inUse: Boolean = false
        var evictWhenReleased: Boolean = false
        var lastMediaKey: String? = null
        var lastWidth: Int = 0
        var lastHeight: Int = 0
        var boundTextureView: java.lang.ref.WeakReference<TextureView>? = null
    }

    private fun runOnMain(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private val slots = ArrayList<Slot>(MAX_POOL_PLAYERS)

    data class AcquiredCommentPlayer(
        val player: ExoPlayer,
        val alreadyLoadedSameMedia: Boolean,
        val cachedWidth: Int,
        val cachedHeight: Int,
    )

    @Synchronized
    fun acquire(context: Context, desiredMediaKey: String): AcquiredCommentPlayer? {
        val isActualLowRam = com.example.core.device.DevicePerformance.isLowRamDevice(context)
        val profileMax = com.example.core.device.DevicePerformance
            .profile(context)
            .commentVideoPoolMaxPlayers
        val allowedPlayers = if (isActualLowRam) {
            0
        } else {
            profileMax.coerceIn(1, MAX_POOL_PLAYERS)
        }
        if (allowedPlayers <= 0) {
            return null
        }
        // Prefer reusing an idle slot already prepared with this exact clip.
        val matchingIdle = slots.firstOrNull { !it.inUse && it.lastMediaKey == desiredMediaKey }
        if (matchingIdle != null) {
            matchingIdle.inUse = true
            return AcquiredCommentPlayer(
                player = matchingIdle.player,
                alreadyLoadedSameMedia = true,
                cachedWidth = matchingIdle.lastWidth,
                cachedHeight = matchingIdle.lastHeight,
            )
        }
        val anyIdle = slots.firstOrNull { !it.inUse }
        if (anyIdle != null) {
            anyIdle.inUse = true
            return AcquiredCommentPlayer(
                player = anyIdle.player,
                alreadyLoadedSameMedia = false,
                cachedWidth = 0,
                cachedHeight = 0,
            )
        }
        if (slots.size >= allowedPlayers) {
            return null
        }
        val created = buildCommentExoPlayer(context)
        val slot = Slot(created).apply { inUse = true }
        slots.add(slot)
        return AcquiredCommentPlayer(
            player = created,
            alreadyLoadedSameMedia = false,
            cachedWidth = 0,
            cachedHeight = 0,
        )
    }

    @Synchronized
    fun markPrepared(target: ExoPlayer, mediaKey: String) {
        slots.firstOrNull { it.player === target }?.let {
            it.lastMediaKey = mediaKey
        }
    }

    @Synchronized
    fun updateVideoSize(target: ExoPlayer, width: Int, height: Int) {
        slots.firstOrNull { it.player === target }?.let {
            it.lastWidth = width
            it.lastHeight = height
        }
    }

    @Synchronized
    fun bindTextureView(target: ExoPlayer, view: TextureView) {
        slots.firstOrNull { it.player === target }?.let {
            it.boundTextureView = java.lang.ref.WeakReference(view)
        }
    }

    @Synchronized
    fun isEvicted(target: ExoPlayer): Boolean {
        val slot = slots.firstOrNull { it.player === target } ?: return true
        return slot.evictWhenReleased
    }

    @Synchronized
    fun unbindTextureView(target: ExoPlayer, view: TextureView) {
        slots.firstOrNull { it.player === target }?.let {
            if (it.boundTextureView?.get() === view) {
                it.boundTextureView = null
            }
        }
    }

    @Synchronized
    fun release(target: ExoPlayer, evict: Boolean = false) {
        val idx = slots.indexOfFirst { it.player === target }
        if (idx < 0) {
            runOnMain {
                runCatching {
                    target.stop()
                    target.clearMediaItems()
                    target.release()
                }
            }
            return
        }
        val slot = slots[idx]
        val tv = slot.boundTextureView?.get()
        slot.boundTextureView = null
        val shouldEvict = evict || slot.evictWhenReleased
        if (shouldEvict) {
            slots.removeAt(idx)
            runOnMain {
                runCatching {
                    if (tv != null) slot.player.clearVideoTextureView(tv)
                    slot.player.stop()
                    slot.player.clearMediaItems()
                    slot.player.release()
                }
            }
        } else {
            slot.inUse = false
            runOnMain {
                runCatching {
                    if (tv != null) slot.player.clearVideoTextureView(tv)
                    slot.player.pause()
                }
            }
        }
    }

    @Synchronized
    fun releaseAll() {
        val toEvict = ArrayList<Pair<ExoPlayer, TextureView?>>()
        val toPauseAndStop = ArrayList<Pair<ExoPlayer, TextureView?>>()
        val iterator = slots.iterator()
        while (iterator.hasNext()) {
            val slot = iterator.next()
            val tv = slot.boundTextureView?.get()
            slot.boundTextureView = null
            if (slot.inUse) {
                // Stop decoding immediately while deferring release() until the composable disposes.
                slot.evictWhenReleased = true
                slot.lastMediaKey = null
                slot.lastWidth = 0
                slot.lastHeight = 0
                toPauseAndStop.add(slot.player to tv)
            } else {
                iterator.remove()
                toEvict.add(slot.player to tv)
            }
        }
        if (toEvict.isEmpty() && toPauseAndStop.isEmpty()) return
        runOnMain {
            toPauseAndStop.forEach { (player, tv) ->
                runCatching {
                    if (tv != null) player.clearVideoTextureView(tv)
                    player.pause()
                    player.stop()
                    player.clearMediaItems()
                }
            }
            toEvict.forEach { (player, tv) ->
                runCatching {
                    if (tv != null) player.clearVideoTextureView(tv)
                    player.stop()
                    player.clearMediaItems()
                    player.release()
                }
            }
        }
    }

    internal const val POSTER_W = COMMENT_POSTER_WIDTH_PX
    internal const val POSTER_H = COMMENT_POSTER_HEIGHT_PX

    private fun buildCommentExoPlayer(context: Context): ExoPlayer {
        val appContext = context.applicationContext
        val okHttpClient = (appContext as? KoriAnimeApp)?.container?.httpClient?.okHttpClient
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 800,
                /* maxBufferMs = */ 2_500,
                /* bufferForPlaybackMs = */ 200,
                /* bufferForPlaybackAfterRebufferMs = */ 600,
            )
            .setTargetBufferBytes(COMMENT_VIDEO_BUFFER_BYTES)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val trackSelector = DefaultTrackSelector(appContext).apply {
            parameters = buildUponParameters()
                .setRendererDisabled(C.TRACK_TYPE_AUDIO, true)
                .setMaxVideoSize(COMMENT_VIDEO_MAX_WIDTH, COMMENT_VIDEO_MAX_HEIGHT)
                .setMaxVideoFrameRate(COMMENT_VIDEO_MAX_FPS)
                .build()
        }
        val dataSourceFactory = BannerMediaCache.createDataSourceFactory(appContext, okHttpClient)
        return ExoPlayer.Builder(appContext)
            .setLoadControl(loadControl)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setHandleAudioBecomingNoisy(false)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                playWhenReady = false
            }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun CommentBannerVideoSurface(
    mediaValue: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    alignX: Float = 0f,
    alignY: Float = 0f,
    zoom: Float = 1f,
) {
    if (!enabled || mediaValue.isBlank()) return
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentAlignX by rememberUpdatedState(alignX)
    val currentAlignY by rememberUpdatedState(alignY)
    val currentZoom by rememberUpdatedState(zoom)
    val currentMediaValue by rememberUpdatedState(mediaValue)

    val cacheKey = remember(mediaValue) {
        BannerMediaCache.canonicalCacheKey(mediaValue)
    }

    val acquired = remember(context, cacheKey) {
        CommentBannerVideoPool.acquire(context, cacheKey)
    } ?: return
    val player = acquired.player
    val hadError = remember(player, cacheKey) { AtomicBoolean(false) }

    var videoWidth by remember(player, cacheKey) { mutableIntStateOf(acquired.cachedWidth) }
    var videoHeight by remember(player, cacheKey) { mutableIntStateOf(acquired.cachedHeight) }
    var firstFrameRendered by remember(player, cacheKey) {
        mutableStateOf(false)
    }
    val currentVideoWidth by rememberUpdatedState(videoWidth)
    val currentVideoHeight by rememberUpdatedState(videoHeight)
    val boundTextureViewRef = remember(player, cacheKey) { AtomicReference<TextureView?>(null) }
    val posterCapturedForKey = remember(player, cacheKey) { AtomicReference<String?>(null) }

    val surfaceAlpha by animateFloatAsState(
        targetValue = if (firstFrameRendered) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "comment_banner_video_fade_in",
    )

    DisposableEffect(player, cacheKey) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                    CommentBannerVideoPool.updateVideoSize(player, videoSize.width, videoSize.height)
                }
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
                val key = currentMediaValue
                if (key.isNotBlank() &&
                    getVideoPosterFromMemory(key) == null &&
                    posterCapturedForKey.getAndSet(key) != key
                ) {
                    val tv = boundTextureViewRef.get()
                    if (tv != null && tv.isAvailable) {
                        runCatching {
                            val bmp = tv.getBitmap(
                                CommentBannerVideoPool.POSTER_W,
                                CommentBannerVideoPool.POSTER_H,
                            )
                            if (bmp != null) {
                                putVideoPosterInMemory(key, bmp.asImageBitmap())
                                BannerMediaCache.savePosterToDisk(context.applicationContext, key, bmp)
                            }
                        }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.isCurrentMediaItemLive) {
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

    LaunchedEffect(player, mediaValue, cacheKey) {
        if (acquired.alreadyLoadedSameMedia &&
            !hadError.get() &&
            player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_IDLE
        ) {
            player.volume = 0f
            player.repeatMode = Player.REPEAT_MODE_ONE
            player.playWhenReady = true
            return@LaunchedEffect
        }

        val isExternalHttps = ProfileMediaFormatUtils.isVideoUrl(mediaValue)
        val okHttpClient = (context.applicationContext as? KoriAnimeApp)?.container?.httpClient?.okHttpClient
        val resolvedUri: Uri? = withContext(AppDispatchers.io) {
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
        if (CommentBannerVideoPool.isEvicted(player)) {
            return@LaunchedEffect
        }

        if (resolvedUri == null) {
            player.stop()
            player.clearMediaItems()
            return@LaunchedEffect
        }

        val itemBuilder = MediaItem.Builder()
            .setUri(resolvedUri)
            .setCustomCacheKey(cacheKey)
        if (isExternalHttps) {
            itemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(0L)
                    .setEndPositionMs(ProfileMediaLimits.MAX_EXTERNAL_MEDIA_DURATION_MS)
                    .build(),
            )
        }

        hadError.set(false)
        player.volume = 0f
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.setMediaItem(itemBuilder.build())
        player.prepare()
        player.playWhenReady = true
        CommentBannerVideoPool.markPrepared(player, cacheKey)
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_RESUME -> player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(player, cacheKey) {
        onDispose {
            runCatching {
                val tv = boundTextureViewRef.getAndSet(null)
                if (tv != null) {
                    player.clearVideoTextureView(tv)
                }
            }
            CommentBannerVideoPool.release(player, evict = hadError.get())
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
                            CommentBannerVideoPool.bindTextureView(player, this@apply)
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
                            CommentBannerVideoPool.unbindTextureView(player, this@apply)
                            runCatching { player.clearVideoTextureView(this@apply) }
                        }
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                        if (!firstFrameRendered &&
                            !hadError.get() &&
                            currentVideoWidth > 0 &&
                            boundTextureViewRef.get() === this@apply
                        ) {
                            firstFrameRendered = true
                        }
                    }
                }
            }
        },
        update = { textureView ->
            if (textureView.isAvailable) {
                if (boundTextureViewRef.getAndSet(textureView) !== textureView) {
                    CommentBannerVideoPool.bindTextureView(player, textureView)
                    player.setVideoTextureView(textureView)
                }
                applyCenterCropMatrix(textureView, videoWidth, videoHeight, alignX, alignY, zoom)
            }
        },
    )
}
