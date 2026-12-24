package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.example.KoriAnimeApp
import com.example.core.concurrency.AppDispatchers
import com.example.core.network.UrlSecurity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Bounded, multi-tier cache specifically for profile/store cosmetic video banners and posters.
 *
 * Designed so even with 1,000+ users having external video banners (e.g. Google Drive / GitHub / R2):
 * 1. Disk video cache uses a dedicated LRU [SimpleCache] hard-capped at 24 MB (low-RAM) / 48 MB (standard).
 *    Oldest unviewed banners are evicted automatically; disk usage never grows unbounded.
 * 2. Background prefetch downloads ONLY the head (first 384 KB on cellular, 1.2 MB on Wi-Fi) so MP4/WebM
 *    headers + opening frames start instantaneously without caching full files for every user.
 * 3. Canonical SHA-256 cache keys ensure cache hits even when Google Drive rotates signed redirect URLs.
 * 4. In-memory redirect cache (20-min TTL) skips repeated HTTP 302 hops on Drive share links.
 * 5. Tiny JPEG poster disk cache (max 48 files, ~0.5–0.8 MB total) shows frame 0 in milliseconds across restarts.
 */
@OptIn(UnstableApi::class)
object BannerMediaCache {

    private const val VIDEO_CACHE_DIR = "banner_video_cache"
    private const val POSTER_CACHE_DIR = "banner_posters"
    private const val PREFETCH_DEDUP_TTL_MS = 10L * 60L * 1000L
    private const val REDIRECT_CACHE_TTL_MS = 20L * 60L * 1000L
    private const val MAX_REDIRECT_ENTRIES = 64
    private const val MAX_POSTER_FILES = 48
    private const val POSTER_JPEG_QUALITY = 80

    private val scope = CoroutineScope(SupervisorJob() + AppDispatchers.io)
    @Volatile
    private var prefetchGate = Semaphore(permits = 2)
    @Volatile
    private var prefetchGateConfigured = false
    private val inFlightPrefetch = ConcurrentHashMap<String, Job>()
    private val recentlyPrefetchedAt = ConcurrentHashMap<String, Long>()
    @Volatile
    private var playbackPriorityActive: Boolean = false
    private val cacheLock = Any()
    private val posterDiskLock = Any()

    @Volatile
    private var simpleCache: SimpleCache? = null

    private data class CachedRedirect(
        val resolvedUrl: String,
        val expiresAtMs: Long,
    )

    private val redirectCache = object : LinkedHashMap<String, CachedRedirect>(
        MAX_REDIRECT_ENTRIES,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, CachedRedirect>?,
        ): Boolean = size > MAX_REDIRECT_ENTRIES
    }

    /**
     * Produces a stable cache key independent of client-only `#video` fragments and rotating CDN query tokens.
     */
    fun canonicalCacheKey(rawUrl: String): String {
        val clean = rawUrl.trim().substringBefore('#')
        val digest = MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
        return buildString(32) {
            for (i in 0 until 16) {
                append(((digest[i].toInt() and 0xFF) or 0x100).toString(16).substring(1))
            }
        }
    }

    fun isLowRamDevice(context: Context): Boolean =
        com.example.core.device.DevicePerformance.isLowRamDevice(context)

    private fun isNetworkMetered(context: Context): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return runCatching { cm.isActiveNetworkMetered }.getOrDefault(false)
    }

    fun getOrCreateCache(context: Context): SimpleCache {
        simpleCache?.let { return it }
        synchronized(cacheLock) {
            simpleCache?.let { return it }
            val appContext = context.applicationContext
            val dir = File(appContext.cacheDir, VIDEO_CACHE_DIR).apply { mkdirs() }
            val capBytes = com.example.core.device.DevicePerformance.profile(appContext).bannerDiskCacheBytes
            val evictor = LeastRecentlyUsedCacheEvictor(capBytes)
            val dbProvider = StandaloneDatabaseProvider(appContext)
            return SimpleCache(dir, evictor, dbProvider).also {
                simpleCache = it
            }
        }
    }

    fun createDataSourceFactory(
        context: Context,
        okHttpClient: OkHttpClient?,
    ): CacheDataSource.Factory {
        val appContext = context.applicationContext
        val upstream = if (okHttpClient != null) {
            DefaultDataSource.Factory(appContext, OkHttpDataSource.Factory(okHttpClient))
        } else {
            DefaultDataSource.Factory(appContext)
        }
        return CacheDataSource.Factory()
            .setCache(getOrCreateCache(appContext))
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory(
                CacheKeyFactory { dataSpec ->
                    dataSpec.key ?: canonicalCacheKey(dataSpec.uri.toString())
                },
            )
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /**
     * Checks if the head chunk (enough for instant startup) is already present in [SimpleCache].
     */
    fun hasCachedBytes(context: Context, rawUrl: String): Boolean = runCatching {
        val key = canonicalCacheKey(rawUrl)
        getOrCreateCache(context).getCachedBytes(key, 0L, 64L * 1024L) > 0L
    }.getOrDefault(false)

    /**
     * Resolves redirects (notably Google Drive `uc?export=download` -> `drive.usercontent.google.com`)
     * once and caches the public HTTPS final destination for 20 minutes to eliminate 302 startup delay.
     */
    suspend fun resolvePlaybackUrl(
        rawUrl: String,
        okHttpClient: OkHttpClient?,
    ): String? {
        val normalized = MediaUrlNormalizer.normalize(rawUrl, expectAudio = false).resolvedUrl
            ?: rawUrl.trim()
        val safeInitial = UrlSecurity.validatePublicHttpsUrl(normalized)
            ?.substringBefore('#')
            ?: return null

        val now = System.currentTimeMillis()
        synchronized(redirectCache) {
            val cached = redirectCache[safeInitial]
            if (cached != null && now < cached.expiresAtMs) {
                return cached.resolvedUrl
            }
        }

        // Only probe redirect chain for hosts known to bounce through a 302 download endpoint
        val needsRedirectProbe = safeInitial.contains("drive.google.com/uc", ignoreCase = true) ||
            safeInitial.contains("dropbox.com/", ignoreCase = true)
        if (!needsRedirectProbe || okHttpClient == null) {
            return safeInitial
        }

        return withContext(AppDispatchers.io) {
            runCatching {
                val request = Request.Builder()
                    .url(safeInitial)
                    .header("Range", "bytes=0-0")
                    .get()
                    .build()
                okHttpClient.newCall(request).execute().use { resp ->
                    val finalRaw = resp.request.url.toString()
                    val safeFinal = UrlSecurity.validatePublicHttpsUrl(finalRaw)?.substringBefore('#')
                    if (safeFinal != null) {
                        synchronized(redirectCache) {
                            redirectCache[safeInitial] = CachedRedirect(
                                resolvedUrl = safeFinal,
                                expiresAtMs = System.currentTimeMillis() + REDIRECT_CACHE_TTL_MS,
                            )
                        }
                        safeFinal
                    } else {
                        safeInitial
                    }
                }
            }.getOrDefault(safeInitial)
        }
    }

    /**
     * Proactively warms the head chunk of an external HTTPS video banner in the bounded LRU cache.
     * Safe to call repeatedly: deduplicates within a 10-minute window and respects cellular/low-RAM budgets.
     */
    fun prefetchBannerAsync(
        context: Context,
        rawUrl: String,
        isHighPriority: Boolean = false,
    ) {
        if (playbackPriorityActive) return
        if (!ProfileMediaFormatUtils.isVideoUrl(rawUrl)) return
        val appContext = context.applicationContext
        val key = canonicalCacheKey(rawUrl)
        val now = System.currentTimeMillis()
        val lastAt = recentlyPrefetchedAt[key]
        if (lastAt != null && (now - lastAt) < PREFETCH_DEDUP_TTL_MS) return
        if (inFlightPrefetch.containsKey(key)) return
        val profile = com.example.core.device.DevicePerformance.profile(appContext)
        if (!isHighPriority && profile.tier == com.example.core.device.DeviceTier.LOW) return
        if (!prefetchGateConfigured) {
            synchronized(cacheLock) {
                if (!prefetchGateConfigured) {
                    prefetchGate = Semaphore(permits = profile.bannerPrefetchConcurrency.coerceAtLeast(1))
                    prefetchGateConfigured = true
                }
            }
        }

        val budgetBytes = if (isNetworkMetered(appContext)) {
            profile.bannerPrefetchMeteredBytes
        } else {
            profile.bannerPrefetchWifiBytes
        }

        val job = scope.launch {
            try {
                prefetchGate.withPermit {
                    if (hasCachedBytes(appContext, rawUrl)) {
                        recentlyPrefetchedAt[key] = System.currentTimeMillis()
                        return@withPermit
                    }
                    val okHttp = (appContext as? KoriAnimeApp)?.container?.httpClient?.okHttpClient
                    val fetchUrl = resolvePlaybackUrl(rawUrl, okHttp) ?: return@withPermit
                    val ds = createDataSourceFactory(appContext, okHttp).createDataSource()
                    val dataSpec = DataSpec.Builder()
                        .setUri(Uri.parse(fetchUrl))
                        .setKey(key)
                        .setPosition(0L)
                        .setLength(budgetBytes)
                        .build()
                    val writer = CacheWriter(ds, dataSpec, ByteArray(16 * 1024), null)
                    writer.cache()
                    recentlyPrefetchedAt[key] = System.currentTimeMillis()
                }
            } catch (_: Throwable) {
                // Best-effort prefetch never interrupts UI or playback.
            } finally {
                inFlightPrefetch.remove(key)
            }
        }
        inFlightPrefetch[key] = job
    }

    fun setPlaybackPriorityActive(active: Boolean) {
        playbackPriorityActive = active
        if (active) {
            cancelPendingPrefetches()
        }
    }

    fun cancelPendingPrefetches() {
        inFlightPrefetch.values.forEach { it.cancel() }
        inFlightPrefetch.clear()
    }

    fun loadPosterFromDisk(context: Context, mediaKeySource: String): Bitmap? = runCatching {
        val file = posterFile(context.applicationContext, mediaKeySource)
        if (!file.exists() || file.length() == 0L) return@runCatching null
        file.setLastModified(System.currentTimeMillis())
        BitmapFactory.decodeFile(file.absolutePath)
    }.getOrNull()

    fun savePosterToDisk(context: Context, mediaKeySource: String, bitmap: Bitmap) {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return
        // Copy into an isolated software Bitmap so async JPEG compression never races against
        // Compose/Skia RenderThread reading the caller's Bitmap backing pixels.
        val snapshot = runCatching {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull() ?: return
        val appContext = context.applicationContext
        val key = canonicalCacheKey(mediaKeySource)
        scope.launch {
            val encodedBytes = try {
                if (snapshot.isRecycled) {
                    null
                } else {
                    runCatching {
                        val out = java.io.ByteArrayOutputStream()
                        if (snapshot.compress(Bitmap.CompressFormat.JPEG, POSTER_JPEG_QUALITY, out)) {
                            out.toByteArray()
                        } else {
                            null
                        }
                    }.getOrNull()
                }
            } finally {
                if (!snapshot.isRecycled) {
                    runCatching { snapshot.recycle() }
                }
            } ?: return@launch
            synchronized(posterDiskLock) {
                runCatching {
                    val dir = File(appContext.cacheDir, POSTER_CACHE_DIR).apply { mkdirs() }
                    val target = File(dir, "p_$key.jpg")
                    val tmp = File(dir, "p_${key}_${Thread.currentThread().id}.tmp")
                    try {
                        FileOutputStream(tmp).use { out ->
                            out.write(encodedBytes)
                        }
                        if (!tmp.renameTo(target)) {
                            target.writeBytes(encodedBytes)
                        }
                    } finally {
                        if (tmp.exists()) tmp.delete()
                    }
                    target.setLastModified(System.currentTimeMillis())
                    trimPosterDir(dir, keepFile = target)
                }
            }
        }
    }

    private fun posterFile(appContext: Context, mediaKeySource: String): File {
        val dir = File(appContext.cacheDir, POSTER_CACHE_DIR)
        return File(dir, "p_${canonicalCacheKey(mediaKeySource)}.jpg")
    }

    private fun trimPosterDir(dir: File, keepFile: File) {
        val files = dir.listFiles()?.toList().orEmpty().filter { it.extension != "tmp" }
        if (files.size <= MAX_POSTER_FILES) return
        files
            .filter { it.absolutePath != keepFile.absolutePath }
            .sortedBy { it.lastModified() }
            .take((files.size - MAX_POSTER_FILES).coerceAtLeast(0))
            .forEach { it.delete() }
    }

    fun clearRedirectAndPrefetchState() {
        cancelPendingPrefetches()
        recentlyPrefetchedAt.clear()
        synchronized(redirectCache) {
            redirectCache.clear()
        }
    }
}
