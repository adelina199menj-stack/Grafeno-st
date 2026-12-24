package com.example.data.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.example.core.concurrency.AppDispatchers
import com.example.core.network.AnimeAv1HttpClient
import com.example.core.network.UrlSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Gestor acotado de caché y precarga multimedia para streams directos (HLS/MP4).
 *
 * - Usa una única instancia de [SimpleCache] en disco con política LRU (48 MB en dispositivos
 *   de poca RAM, 128 MB en estándar) compartida entre la precarga y ExoPlayer.
 * - Ajusta automáticamente el presupuesto de bytes según si la red es medida o no medida.
 * - Evita competir con el stream en reproducción activa y limita la concurrencia a 1 tarea.
 */
@OptIn(UnstableApi::class)
class VideoPreloadManager(
    context: Context,
    private val httpClient: AnimeAv1HttpClient,
) {
    private val appContext = context.applicationContext
    private val preloadScope = CoroutineScope(SupervisorJob() + AppDispatchers.io)
    private val concurrencyGate = Semaphore(permits = 1)
    private val inFlightJobs = ConcurrentHashMap<String, Job>()
    private val recentlyPreloadedAt = ConcurrentHashMap<String, Long>()
    private val activePlaybackUrl = AtomicReference<String?>(null)
    private val playbackSessionActive = AtomicBoolean(false)
    private val pendingCacheClear = AtomicBoolean(false)

    private val deviceProfile by lazy {
        com.example.core.device.DevicePerformance.profile(appContext)
    }

    private val cacheMaxBytes: Long by lazy {
        deviceProfile.videoPreloadDiskCacheBytes
    }

    private val cacheDir: File by lazy {
        File(appContext.cacheDir, CACHE_DIR_NAME)
    }

    @Volatile
    private var cacheInstance: SimpleCache? = null
    private val cacheLock = Any()

    fun getOrCreateCache(): SimpleCache {
        cacheInstance?.let { return it }
        synchronized(cacheLock) {
            cacheInstance?.let { return it }
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val evictor = LeastRecentlyUsedCacheEvictor(cacheMaxBytes)
            val dbProvider = StandaloneDatabaseProvider(appContext)
            return SimpleCache(cacheDir, evictor, dbProvider).also {
                cacheInstance = it
            }
        }
    }

    /**
     * Construye una [CacheDataSource.Factory] de solo lectura sobre [SimpleCache] para ExoPlayer.
     * Consume al instante los bytes precargados sin escribir ni expulsar (LRU/SQLite) cada segmento
     * durante la reproducción activa de un capítulo completo.
     * La cabecera Cookie (si existe) se restringe estrictamente al host de [originUrl] para evitar
     * fugas cross-host en redirecciones o segmentos de CDNs externos.
     */
    fun createPlaybackDataSourceFactory(
        headers: Map<String, String>,
        originUrl: String? = null,
    ): CacheDataSource.Factory {
        val sanitized = sanitizeHeaders(headers)
        val scopedClient = buildOriginScopedClient(sanitized, originUrl)
        val safeDefaultProps = sanitized.filterKeys { !it.equals("Cookie", ignoreCase = true) }
        val upstream = OkHttpDataSource.Factory(scopedClient)
            .setDefaultRequestProperties(safeDefaultProps)
        return CacheDataSource.Factory()
            .setCache(getOrCreateCache())
            .setUpstreamDataSourceFactory(upstream)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /**
     * Fábrica interna con escritura a disco usada únicamente por tareas de precarga acotada.
     */
    private fun createPreloadDataSourceFactory(
        headers: Map<String, String>,
        originUrl: String? = null,
    ): CacheDataSource.Factory {
        val sanitized = sanitizeHeaders(headers)
        val scopedClient = buildOriginScopedClient(sanitized, originUrl)
        val safeDefaultProps = sanitized.filterKeys { !it.equals("Cookie", ignoreCase = true) }
        val upstream = OkHttpDataSource.Factory(scopedClient)
            .setDefaultRequestProperties(safeDefaultProps)
        return CacheDataSource.Factory()
            .setCache(getOrCreateCache())
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private fun buildOriginScopedClient(
        sanitizedHeaders: Map<String, String>,
        originUrl: String?,
    ): okhttp3.OkHttpClient {
        val cookieValue = sanitizedHeaders.entries
            .firstOrNull { it.key.equals("Cookie", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
        val originHttpUrl = originUrl?.toHttpUrlOrNull()
        if (cookieValue == null || originHttpUrl == null) {
            return httpClient.mediaStreamingOkHttpClient
        }
        val expectedHost = originHttpUrl.host.lowercase()
        val expectedScheme = originHttpUrl.scheme.lowercase()
        val expectedPort = originHttpUrl.port
        return httpClient.mediaStreamingOkHttpClient.newBuilder()
            .addInterceptor { chain ->
                val req = chain.request()
                val reqUrl = req.url
                val sameOrigin = reqUrl.scheme.equals(expectedScheme, ignoreCase = true) &&
                    reqUrl.host.equals(expectedHost, ignoreCase = true) &&
                    reqUrl.port == expectedPort
                if (sameOrigin && req.header("Cookie") == null) {
                    chain.proceed(req.newBuilder().header("Cookie", cookieValue).build())
                } else {
                    chain.proceed(req.newBuilder().removeHeader("Cookie").build())
                }
            }
            .build()
    }

    fun isPlaybackActive(): Boolean =
        playbackSessionActive.get() || activePlaybackUrl.get() != null

    /**
     * Indica si hay cualquier reproducción activa (ExoPlayer nativo o WebEmbed).
     * Mientras esté activa, se bloquean y cancelan precargas de segmentos para evitar
     * contención de ancho de banda, disco y locks de [SimpleCache].
     */
    fun setPlaybackSessionActive(active: Boolean) {
        playbackSessionActive.set(active)
        if (active) {
            cancelPendingPreloads()
        } else if (pendingCacheClear.compareAndSet(true, false) && activePlaybackUrl.get() == null) {
            clearCache()
        }
    }

    /**
     * Marca el stream actualmente en reproducción para evitar que la precarga en segundo plano
     * escriba concurrentemente sobre el mismo [SimpleCache] y genere bloqueos o microcortes.
     */
    fun setActivePlaybackUrl(streamUrl: String?) {
        val normalized = streamUrl?.let { UrlSecurity.validatePublicHttpsUrl(it) }
        activePlaybackUrl.set(normalized)
        if (normalized != null) {
            cancelPendingPreloads()
        } else if (pendingCacheClear.compareAndSet(true, false) && !playbackSessionActive.get()) {
            clearCache()
        }
    }

    /**
     * Precarga en segundo plano un stream directo (manifest + primer segmento HLS o cabecera MP4).
     * Deduplica peticiones recientes dentro de una ventana de 10 minutos y nunca compite con el stream activo.
     */
    fun preloadStreamAsync(
        streamUrl: String,
        isHls: Boolean,
        headers: Map<String, String> = emptyMap(),
        priorityKey: String = streamUrl,
    ) {
        val safeUrl = UrlSecurity.validatePublicHttpsUrl(streamUrl) ?: return
        if (isPlaybackActive() || activePlaybackUrl.get() == safeUrl) return
        val now = System.currentTimeMillis()
        val lastAt = recentlyPreloadedAt[safeUrl]
        if (lastAt != null && (now - lastAt) < PRELOAD_DEDUP_TTL_MS) return
        if (inFlightJobs.containsKey(safeUrl)) return

        val job = preloadScope.launch {
            try {
                concurrencyGate.withPermit {
                    if (isPlaybackActive() || activePlaybackUrl.get() == safeUrl) return@withPermit
                    if (isHls) {
                        preloadHlsHead(safeUrl, headers)
                    } else {
                        preloadBytesToCache(
                            url = safeUrl,
                            headers = headers,
                            maxBytes = progressivePreloadBudgetBytes(),
                            allowPartialTruncation = true,
                        )
                    }
                    if (!isPlaybackActive()) {
                        recentlyPreloadedAt[safeUrl] = System.currentTimeMillis()
                        trimDedupMap()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // La precarga es estrictamente de mejor esfuerzo y nunca interrumpe la reproducción.
            } finally {
                inFlightJobs.remove(safeUrl)
            }
        }
        inFlightJobs[safeUrl] = job
    }

    /**
     * Cancela precargas pendientes (por ejemplo, al cambiar rápidamente de episodio o bajo trim de memoria).
     */
    fun cancelPendingPreloads() {
        inFlightJobs.values.forEach { it.cancel() }
        inFlightJobs.clear()
    }

    fun clearCache() {
        cancelPendingPreloads()
        recentlyPreloadedAt.clear()
        if (isPlaybackActive()) {
            pendingCacheClear.set(true)
            return
        }
        val acquired = concurrencyGate.tryAcquire()
        try {
            synchronized(cacheLock) {
                runCatching { cacheInstance?.release() }
                cacheInstance = null
                runCatching {
                    if (cacheDir.exists()) cacheDir.deleteRecursively()
                }
            }
        } finally {
            if (acquired) {
                concurrencyGate.release()
            }
        }
    }

    fun measureCacheBytes(): Long {
        if (!cacheDir.exists()) return 0L
        return runCatching {
            cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun isNetworkMetered(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return runCatching { cm.isActiveNetworkMetered }.getOrDefault(false)
    }

    private fun progressivePreloadBudgetBytes(): Long = when {
        isNetworkMetered() -> minOf(deviceProfile.videoPreloadHeadBytes, 256L * 1024L)
        else -> deviceProfile.videoPreloadHeadBytes
    }

    private fun segmentPreloadCount(): Int = when {
        isNetworkMetered() -> 0
        else -> deviceProfile.videoPreloadHlsSegments
    }

    private suspend fun preloadHlsHead(masterOrMediaUrl: String, headers: Map<String, String>) =
        withContext(AppDispatchers.io) {
            if (isPlaybackActive() || activePlaybackUrl.get() == masterOrMediaUrl) return@withContext
            val manifestBody = fetchPlaylistTextOnce(masterOrMediaUrl, headers) ?: return@withContext
            val parsed = parseHlsPlaylist(masterOrMediaUrl, manifestBody)
            if (parsed.variantUrls.isNotEmpty()) {
                val chosenVariant = parsed.variantUrls.first()
                if (isPlaybackActive() || activePlaybackUrl.get() == masterOrMediaUrl) return@withContext
                val mediaBody = fetchPlaylistTextOnce(chosenVariant, headers) ?: return@withContext
                val mediaParsed = parseHlsPlaylist(chosenVariant, mediaBody)
                prefetchSegments(mediaParsed, headers, rootUrl = masterOrMediaUrl)
            } else {
                prefetchSegments(parsed, headers, rootUrl = masterOrMediaUrl)
            }
        }

    private suspend fun prefetchSegments(
        parsed: ParsedPlaylist,
        headers: Map<String, String>,
        rootUrl: String,
    ) {
        val maxSegmentBytes = progressivePreloadBudgetBytes()
        var spent = 0L

        parsed.initSegmentUrl?.let { initUrl ->
            if (isPlaybackActive() || activePlaybackUrl.get() == rootUrl) return
            if (spent < maxSegmentBytes) {
                // Los init segments fMP4 son pequeños; evitamos truncarlos a mitad de archivo.
                val fetched = preloadBytesToCache(
                    url = initUrl,
                    headers = headers,
                    maxBytes = maxSegmentBytes - spent,
                    allowPartialTruncation = false,
                )
                spent += fetched
            }
        }

        val count = segmentPreloadCount()
        if (count <= 0) return
        parsed.segmentUrls.take(count).forEach { segUrl ->
            if (isPlaybackActive() || activePlaybackUrl.get() == rootUrl || spent >= maxSegmentBytes) return
            // Nunca cacheamos segmentos HLS truncados: eso fuerza peticiones Range extra a mitad del segmento.
            spent += preloadBytesToCache(
                url = segUrl,
                headers = headers,
                maxBytes = maxSegmentBytes - spent,
                allowPartialTruncation = false,
            )
        }
    }

    private suspend fun fetchPlaylistTextOnce(url: String, headers: Map<String, String>): String? {
        val safeUrl = UrlSecurity.validatePublicHttpsUrl(url) ?: return null
        val sanitized = sanitizeHeaders(headers).filterKeys { !it.equals("Cookie", ignoreCase = true) }
        val client = buildOriginScopedClient(sanitizeHeaders(headers), originUrl = safeUrl)
        val request = Request.Builder()
            .url(safeUrl)
            .apply {
                sanitized.forEach { (k, v) -> header(k, v) }
            }
            .get()
            .build()

        return suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use { resp ->
                            if (!resp.isSuccessful) return@use null
                            val body = resp.body ?: return@use null
                            val contentLength = body.contentLength()
                            if (contentLength > MAX_MANIFEST_BYTES) return@use null
                            val bytes = body.byteStream().use { input ->
                                val out = java.io.ByteArrayOutputStream()
                                val buf = ByteArray(8 * 1024)
                                var total = 0
                                while (true) {
                                    if (!cont.isActive || isPlaybackActive()) return@use null
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    total += read
                                    if (total > MAX_MANIFEST_BYTES) return@use null
                                    out.write(buf, 0, read)
                                }
                                out.toByteArray()
                            } ?: return@use null
                            val text = String(bytes, Charsets.UTF_8)
                            if (!text.contains("#EXTM3U")) return@use null
                            text
                        }
                    }.getOrNull()
                    if (cont.isActive) cont.resume(result)
                }
            })
        }
    }

    private suspend fun preloadBytesToCache(
        url: String,
        headers: Map<String, String>,
        maxBytes: Long,
        allowPartialTruncation: Boolean,
    ): Long = withContext(AppDispatchers.io) {
        if (maxBytes <= 0L || isPlaybackActive()) return@withContext 0L
        val safeUrl = UrlSecurity.validatePublicHttpsUrl(url) ?: return@withContext 0L

        if (!allowPartialTruncation) {
            val contentLength = probeContentLengthIfKnown(safeUrl, headers)
            if (contentLength != null && contentLength > maxBytes) {
                return@withContext 0L
            }
            if (contentLength == null) {
                // Sin Content-Length confirmado, evitamos descargar un segmento HLS potencialmente truncado.
                return@withContext 0L
            }
        }

        val length = if (allowPartialTruncation) maxBytes else androidx.media3.common.C.LENGTH_UNSET.toLong()
        val dataSource = createPreloadDataSourceFactory(headers, originUrl = safeUrl).createDataSource()
        val dataSpec = DataSpec.Builder()
            .setUri(Uri.parse(safeUrl))
            .setPosition(0L)
            .setLength(length)
            .build()
        var cachedBytes = 0L
        val writer = CacheWriter(
            dataSource,
            dataSpec,
            ByteArray(16 * 1024),
        ) { _, bytesCached, _ ->
            cachedBytes = bytesCached
            if (isPlaybackActive()) {
                throw CancellationException("Playback became active during preload")
            }
        }
        val cancelHandle = coroutineContext.job.invokeOnCompletion {
            if (it != null) {
                runCatching { writer.cancel() }
            }
        }
        try {
            writer.cache()
            cachedBytes
        } catch (e: CancellationException) {
            runCatching { writer.cancel() }
            throw e
        } catch (_: Throwable) {
            0L
        } finally {
            cancelHandle.dispose()
        }
    }

    private suspend fun probeContentLengthIfKnown(url: String, headers: Map<String, String>): Long? {
        val safeUrl = UrlSecurity.validatePublicHttpsUrl(url) ?: return null
        val sanitizedFull = sanitizeHeaders(headers)
        val sanitized = sanitizedFull.filterKeys { !it.equals("Cookie", ignoreCase = true) }
        val client = buildOriginScopedClient(sanitizedFull, originUrl = safeUrl)
        val request = Request.Builder()
            .url(safeUrl)
            .apply { sanitized.forEach { (k, v) -> header(k, v) } }
            .head()
            .build()
        return suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val len = runCatching {
                        response.use { resp ->
                            if (!resp.isSuccessful) return@use null
                            resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                        }
                    }.getOrNull()
                    if (cont.isActive) cont.resume(len)
                }
            })
        }
    }

    private fun sanitizeHeaders(headers: Map<String, String>): Map<String, String> = buildMap {
        val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value?.trim()?.takeIf { it.isNotEmpty() && !it.any(Char::isISOControl) }
            ?: httpClient.activeUserAgent
        put("User-Agent", ua)

        headers.forEach { (k, v) ->
            if (k.equals("User-Agent", ignoreCase = true)) return@forEach
            val clean = v.trim()
            if (clean.isEmpty() || clean.any(Char::isISOControl)) return@forEach
            if (k.equals("Referer", ignoreCase = true)) {
                UrlSecurity.validatePublicHttpsUrl(clean)?.let { put("Referer", it) }
            } else if (k.equals("Origin", ignoreCase = true)) {
                UrlSecurity.normalizePublicBaseUrl(clean)?.let { put("Origin", it) }
            } else {
                put(k, clean)
            }
        }
    }

    private data class ParsedPlaylist(
        val variantUrls: List<String> = emptyList(),
        val initSegmentUrl: String? = null,
        val segmentUrls: List<String> = emptyList(),
    )

    private fun parseHlsPlaylist(baseUrl: String, content: String): ParsedPlaylist {
        val baseHttpUrl = baseUrl.toHttpUrlOrNull() ?: return ParsedPlaylist()
        val variants = mutableListOf<Pair<Long, String>>()
        val segments = mutableListOf<String>()
        var initUrl: String? = null
        var pendingBandwidth = -1L

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            when {
                line.startsWith("#EXT-X-STREAM-INF:") -> {
                    pendingBandwidth = BANDWIDTH_REGEX.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val uri = URI_ATTR_REGEX.find(line)?.groupValues?.getOrNull(1)
                    if (!uri.isNullOrBlank()) {
                        resolveSafeUrl(baseHttpUrl, uri)?.let { initUrl = it }
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val resolved = resolveSafeUrl(baseHttpUrl, line)
                    if (resolved != null) {
                        if (pendingBandwidth >= 0L) {
                            variants.add(pendingBandwidth to resolved)
                            pendingBandwidth = -1L
                        } else {
                            segments.add(resolved)
                        }
                    } else {
                        pendingBandwidth = -1L
                    }
                }
            }
        }

        // Prioriza variante intermedia (arranque más rápido que 4K/1080p pesado, mejor que audio/240p)
        val sortedVariants = variants.sortedBy { it.first }
        val chosenVariants = if (sortedVariants.size >= 3) {
            listOf(sortedVariants[sortedVariants.size / 2].second)
        } else {
            sortedVariants.map { it.second }
        }

        return ParsedPlaylist(
            variantUrls = chosenVariants,
            initSegmentUrl = initUrl,
            segmentUrls = segments,
        )
    }

    private fun resolveSafeUrl(base: okhttp3.HttpUrl, relative: String): String? {
        val resolved = base.resolve(relative)?.toString() ?: return null
        return UrlSecurity.validatePublicHttpsUrl(resolved)
    }

    private fun trimDedupMap() {
        val now = System.currentTimeMillis()
        recentlyPreloadedAt.entries.removeIf { now - it.value > PRELOAD_DEDUP_TTL_MS }
        while (recentlyPreloadedAt.size > MAX_DEDUP_ENTRIES) {
            val oldest = recentlyPreloadedAt.entries.minByOrNull { it.value }?.key ?: break
            recentlyPreloadedAt.remove(oldest)
        }
    }

    companion object {
        private const val CACHE_DIR_NAME = "video_preload_cache"
        private const val PRELOAD_DEDUP_TTL_MS = 10L * 60L * 1000L
        private const val MAX_DEDUP_ENTRIES = 64
        private const val MAX_MANIFEST_BYTES = 512L * 1024L
        private val BANDWIDTH_REGEX = Regex("""BANDWIDTH=(\d+)""")
        private val URI_ATTR_REGEX = Regex("""URI="([^"]+)"""")
    }
}
