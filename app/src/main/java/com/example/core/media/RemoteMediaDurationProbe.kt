package com.example.core.media

import android.media.MediaMetadataRetriever
import com.example.core.network.UrlSecurity
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Result of checking the duration of an external HTTPS media URL (video or audio).
 */
sealed interface RemoteMediaDurationResult {
    data object Skipped : RemoteMediaDurationResult
    data object Unknown : RemoteMediaDurationResult
    data class WithinLimit(val durationMs: Long) : RemoteMediaDurationResult
    data class ExceedsLimit(
        val durationMs: Long,
        val maxMs: Long = ProfileMediaLimits.MAX_EXTERNAL_MEDIA_DURATION_MS,
    ) : RemoteMediaDurationResult
}

/**
 * Probes remote HTTPS media durations asynchronously with SSRF protection,
 * bounded concurrency, timeout, and LRU caching so the UI thread never blocks
 * and abusive long videos (e.g. multi-hour files) are rejected before publishing.
 */
object RemoteMediaDurationProbe {

    private const val MAX_CACHE_ENTRIES = 32
    private const val PROBE_TIMEOUT_MS = 4_500L
    private val probeSemaphore = Semaphore(permits = 2)
    private val threadCounter = AtomicInteger(1)
    private val mediaProbeDispatcher = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "kori-media-probe-${threadCounter.getAndIncrement()}").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }.asCoroutineDispatcher()

    private val staticImageExtensions = setOf(
        ".png", ".jpg", ".jpeg", ".bmp", ".ico", ".svg", ".avif", ".jfif",
    )

    private val cache = object : LinkedHashMap<String, RemoteMediaDurationResult>(
        MAX_CACHE_ENTRIES,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, RemoteMediaDurationResult>?,
        ): Boolean = size > MAX_CACHE_ENTRIES
    }

    @Synchronized
    fun getCached(url: String): RemoteMediaDurationResult? = cache[url.trim()]

    @Synchronized
    private fun putCached(url: String, result: RemoteMediaDurationResult) {
        cache[url.trim()] = result
    }

    /**
     * Checks whether a URL should be probed for duration based on its extension/hint.
     * Static image URLs are skipped with zero network overhead.
     */
    fun shouldProbeUrl(url: String, expectAudio: Boolean, allowDirectProbe: Boolean): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        if (expectAudio) return true
        if (ProfileMediaFormatUtils.isVideoUrl(trimmed)) return true
        val path = trimmed.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        if (staticImageExtensions.any { path.endsWith(it) }) return false
        // Animated image containers (gif/webp/apng/heif) aren't probed via MediaMetadataRetriever
        if (path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".apng") ||
            path.endsWith(".heif") || path.endsWith(".heic")
        ) {
            return false
        }
        return allowDirectProbe
    }

    suspend fun probe(
        rawUrl: String,
        expectAudio: Boolean,
        allowDirectProbe: Boolean,
        maxDurationMs: Long = ProfileMediaLimits.MAX_EXTERNAL_MEDIA_DURATION_MS,
    ): RemoteMediaDurationResult {
        val normalized = MediaUrlNormalizer.normalize(rawUrl, expectAudio = expectAudio)
        val validUrl = normalized.resolvedUrl ?: return RemoteMediaDurationResult.Skipped
        if (!shouldProbeUrl(validUrl, expectAudio = expectAudio, allowDirectProbe = allowDirectProbe)) {
            return RemoteMediaDurationResult.Skipped
        }

        val cacheKey = validUrl.substringBefore('#')
        getCached(cacheKey)?.let { return it }

        val result = withContext(mediaProbeDispatcher) {
            probeSemaphore.withPermit {
                getCached(cacheKey)?.let { return@withPermit it }
                val durationMs = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                    readRemoteDurationMs(validUrl)
                }
                val resolved = when {
                    durationMs == null || durationMs <= 0L -> RemoteMediaDurationResult.Unknown
                    durationMs > maxDurationMs -> RemoteMediaDurationResult.ExceedsLimit(durationMs, maxDurationMs)
                    else -> RemoteMediaDurationResult.WithinLimit(durationMs)
                }
                // Cache only definite answers so transient timeouts can be retried
                if (resolved !is RemoteMediaDurationResult.Unknown) {
                    putCached(cacheKey, resolved)
                }
                resolved
            }
        }
        return result
    }

    private fun readRemoteDurationMs(url: String): Long? = runCatching {
        val cleanFetchUrl = UrlSecurity.resolvePublicHttpsNoRedirect(url) ?: return@runCatching null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(cleanFetchUrl, emptyMap())
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()
}
