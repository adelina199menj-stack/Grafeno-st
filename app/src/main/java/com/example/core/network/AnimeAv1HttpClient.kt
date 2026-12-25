package com.example.core.network

import android.content.Context
import com.example.core.concurrency.AppDispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class ScraperException(message: String, cause: Throwable? = null) : IOException(message, cause) {
    class Blocked(val statusCode: Int, message: String) : ScraperException(message)
    class NotFound(message: String) : ScraperException(message)
    class Network(message: String, cause: Throwable? = null) : ScraperException(message)
}

data class HttpFetchResult(
    val url: String,
    val finalUrl: String,
    val statusCode: Int,
    val contentType: String,
    val body: String,
    val latencyMs: Long = 0L,
)

data class HttpProbeResult(
    val url: String,
    val finalUrl: String,
    val statusCode: Int,
    val contentType: String,
    val isReachable: Boolean,
    val latencyMs: Long,
)

class InMemoryCookieJar(
    private val maxHosts: Int = 128,
    private val maxCookiesPerHost: Int = 64,
) : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val host = url.host
        val now = System.currentTimeMillis()
        if (!store.containsKey(host) && store.size >= maxHosts) {
            pruneExpiredAndEmpty(now)
            if (!store.containsKey(host) && store.size >= maxHosts) {
                store.keys.firstOrNull()?.let { store.remove(it) }
            }
        }
        val existing = store.getOrPut(host) { mutableListOf() }
        synchronized(existing) {
            existing.removeAll { it.expiresAt <= now }
            cookies.forEach { fresh ->
                existing.removeAll { it.name == fresh.name }
                if (fresh.expiresAt > now) {
                    existing.add(fresh)
                }
            }
            if (existing.size > maxCookiesPerHost) {
                existing.subList(0, existing.size - maxCookiesPerHost).clear()
            }
            if (existing.isEmpty()) {
                store.remove(host, existing)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val host = url.host
        val existing = store[host] ?: return emptyList()
        return synchronized(existing) {
            existing.removeAll { it.expiresAt <= now }
            if (existing.isEmpty()) {
                store.remove(host, existing)
                emptyList()
            } else {
                existing.filter { it.matches(url) }
            }
        }
    }

    private fun pruneExpiredAndEmpty(now: Long) {
        val iter = store.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            synchronized(entry.value) {
                entry.value.removeAll { it.expiresAt <= now }
                if (entry.value.isEmpty()) {
                    iter.remove()
                }
            }
        }
    }

    fun clear() {
        store.clear()
    }
}

class AnimeAv1HttpClient(context: Context) {
    private val appContext = context.applicationContext
    private val deviceProfile by lazy {
        com.example.core.device.DevicePerformance.profile(appContext)
    }
    private val httpCache: Cache by lazy {
        Cache(File(appContext.cacheDir, "animeav1_http_cache"), deviceProfile.okHttpCacheBytes)
    }
    private val cookieJar = InMemoryCookieJar()

    @Volatile
    var activeUserAgent: String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

    @Volatile
    var activeReferer: String = "${UrlSecurity.DEFAULT_BASE_URL}/"

    private data class CachedDnsEntry(
        val addresses: List<InetAddress>,
        val cachedAtMs: Long,
    )

    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()
    private val dnsCacheTtlMs = 60_000L

    private val publicDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (!UrlSecurity.isPublicHost(hostname)) {
                throw UnknownHostException("Host no público bloqueado: $hostname")
            }
            val key = hostname.lowercase()
            val now = System.currentTimeMillis()
            dnsCache[key]?.let { cached ->
                if (now - cached.cachedAtMs < dnsCacheTtlMs) {
                    return cached.addresses
                }
            }

            val resolved = Dns.SYSTEM.lookup(hostname)
            val safe = resolved.filter { UrlSecurity.isPublicResolvedAddress(it) }
            if (safe.isEmpty()) {
                throw UnknownHostException("Dirección IP no pública bloqueada para $hostname")
            }
            if (dnsCache.size >= 64) {
                dnsCache.entries.removeIf { now - it.value.cachedAtMs >= dnsCacheTtlMs }
            }
            dnsCache[key] = CachedDnsEntry(safe, now)
            return safe
        }
    }

    val okHttpClient: OkHttpClient by lazy {
        val boundedDispatcher = Dispatcher().apply {
            maxRequests = deviceProfile.okHttpMaxRequests
            maxRequestsPerHost = deviceProfile.okHttpMaxRequestsPerHost
        }
        OkHttpClient.Builder()
            .cache(httpCache)
            .cookieJar(cookieJar)
            .dns(publicDns)
            .dispatcher(boundedDispatcher)
            .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val req = chain.request()
                if (!UrlSecurity.isAllowedHttpUrl(req.url)) {
                    throw IOException("URL bloqueada por política HTTPS público.")
                }
                chain.proceed(req)
            }
            .addNetworkInterceptor { chain ->
                if (!UrlSecurity.isAllowedHttpUrl(chain.request().url)) {
                    throw IOException("Destino de redirección bloqueado por política HTTPS público.")
                }
                chain.proceed(chain.request())
            }
            .build()
    }

    private val restrictedRedirectClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val mediaConnectionPool by lazy {
        ConnectionPool(6, 5, TimeUnit.MINUTES)
    }

    /**
     * Cliente OkHttp dedicado exclusivamente a reproducción de video (ExoPlayer).
     * - Sin caché HTTP de OkHttp (evita doble caché y corrupción de Range con SimpleCache).
     * - Sin callTimeout global (los streams MP4/HLS largos o lentos nunca se cortan a los 12s).
     * - Dispatcher y ConnectionPool aislados para que scraping, Coil o sondas no saturen el streaming.
     */
    val mediaStreamingOkHttpClient: OkHttpClient by lazy {
        val isLow = deviceProfile.tier == com.example.core.device.DeviceTier.LOW
        val mediaDispatcher = Dispatcher().apply {
            maxRequests = if (isLow) 8 else 16
            maxRequestsPerHost = if (isLow) 4 else 8
        }
        okHttpClient.newBuilder()
            .cache(null)
            .dispatcher(mediaDispatcher)
            .connectionPool(mediaConnectionPool)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .build()
    }

    private val probeClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .cache(null)
            .callTimeout(3_500L, TimeUnit.MILLISECONDS)
            .connectTimeout(3_000L, TimeUnit.MILLISECONDS)
            .readTimeout(3_000L, TimeUnit.MILLISECONDS)
            .build()
    }

    suspend fun prewarmHosts(urls: List<String>, warmSockets: Boolean = false) = withContext(AppDispatchers.io) {
        val validUrls = urls.mapNotNull { UrlSecurity.validatePublicHttpsUrl(it) }
        val hosts = validUrls
            .mapNotNull { runCatching { java.net.URI(it).host?.lowercase() }.getOrNull() }
            .distinct()
        hosts.forEach { host ->
            runCatching { publicDns.lookup(host) }
        }
        if (warmSockets) {
            val origins = validUrls
                .mapNotNull { UrlSecurity.normalizePublicBaseUrl(it) }
                .distinct()
                .take(3)
            origins.forEach { origin ->
                runCatching {
                    val req = Request.Builder()
                        .url("$origin/")
                        .header("User-Agent", activeUserAgent)
                        .header("Connection", "keep-alive")
                        .header("Range", "bytes=0-0")
                        .head()
                        .build()
                    probeClient.newCall(req).execute().use { resp ->
                        runCatching { resp.body?.close() }
                    }
                }
            }
        }
    }

    suspend fun fetchText(
        url: String,
        referer: String? = null,
        bypassCache: Boolean = false,
        userAgent: String? = null,
        allowedRedirectHosts: Set<String>? = null,
    ): HttpFetchResult = withContext(AppDispatchers.io) {
        val safeUrl = UrlSecurity.validatePublicHttpsUrl(url)
            ?: throw ScraperException.Network("URL rechazada por política HTTPS público.")
        val safeReferer = referer?.let { UrlSecurity.validatePublicHttpsUrl(it) }
        val resolvedUserAgent = userAgent?.takeIf { it.isNotBlank() } ?: activeUserAgent
        val normalizedAllowedHosts = allowedRedirectHosts
            ?.mapTo(mutableSetOf()) { it.trim().lowercase() }
        if (normalizedAllowedHosts != null) {
            val initialHost = URI(safeUrl).host?.lowercase()
                ?: throw ScraperException.Network("URL inicial sin host válido.")
            if (initialHost !in normalizedAllowedHosts) {
                throw ScraperException.Network("Host inicial fuera de los dominios permitidos.")
            }
        }
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            val started = System.currentTimeMillis()
            try {
                val requestForUrl: (String) -> Request = { requestUrl ->
                    Request.Builder()
                        .url(requestUrl)
                        .header("User-Agent", resolvedUserAgent)
                        .header(
                            "Accept",
                            "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
                        )
                        .header("Accept-Language", "es-ES,es;q=0.9,en-US;q=0.8,en;q=0.7")
                        .header("Upgrade-Insecure-Requests", "1")
                        .header("Sec-Fetch-Dest", "document")
                        .header("Sec-Fetch-Mode", "navigate")
                        .header("Sec-Fetch-Site", if (safeReferer != null) "same-origin" else "none")
                        .apply {
                            safeReferer?.let { header("Referer", it) }
                            if (bypassCache) header("Cache-Control", "no-cache")
                        }
                        .build()
                }
                val fetchOutcome = if (normalizedAllowedHosts != null) {
                    fetchWithRestrictedRedirects(
                        initialUrl = safeUrl,
                        allowedHosts = normalizedAllowedHosts,
                        validateUrl = { UrlSecurity.validatePublicHttpsUrl(it) },
                    ) { nextUrl ->
                        restrictedRedirectClient.newCall(requestForUrl(nextUrl)).awaitResponse().use { response ->
                            if (response.code in REDIRECT_CODES) {
                                RestrictedFetchResponse(
                                    statusCode = response.code,
                                    location = response.header("Location"),
                                )
                            } else {
                                RestrictedFetchResponse(
                                    statusCode = response.code,
                                    result = response.toFetchResult(url, started),
                                )
                            }
                        }
                    }
                } else {
                    okHttpClient.newCall(requestForUrl(safeUrl)).awaitTextBounded(
                        url = url,
                        startedAtMs = started,
                    )
                }
                return@withContext fetchOutcome
            } catch (e: ScraperException) {
                throw e
            } catch (e: IOException) {
                val networkError = ScraperException.Network(
                    "Error de red: ${e.message ?: "sin conexión"}",
                    e,
                )
                lastError = networkError
                if (attempt == 0) {
                    delay(350L)
                } else {
                    throw networkError
                }
            }
        }
        throw lastError ?: ScraperException.Network("No se pudo completar la petición.")
    }

    private suspend fun Call.awaitTextBounded(
        url: String,
        startedAtMs: Long,
    ): HttpFetchResult = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    try {
                        val result = resp.toFetchResult(url, startedAtMs)
                        if (cont.isActive) {
                            cont.resume(result)
                        }
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resumeWithException(t)
                    }
                }
            }
        })
    }

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resume(response) else response.close()
            }
        })
    }

    private fun Response.toFetchResult(url: String, startedAtMs: Long): HttpFetchResult {
        val code = code
        val body = readBodyBounded(body)
        when {
            code == 404 || code == 410 -> throw ScraperException.NotFound(
                "Recurso no encontrado en $url (HTTP $code).",
            )
            code == 403 || code == 429 || looksLikeBotChallenge(code, body) -> {
                throw ScraperException.Blocked(
                    statusCode = code,
                    message = "Acceso bloqueado por protección anti-bot/Cloudflare (HTTP $code).",
                )
            }
            code == 408 || code >= 500 -> throw IOException("El servidor respondió HTTP $code.")
            !isSuccessful -> throw ScraperException.Network("Error HTTP $code al consultar $url")
        }
        return HttpFetchResult(
            url = url,
            finalUrl = request.url.toString(),
            statusCode = code,
            contentType = header("Content-Type").orEmpty(),
            body = body,
            latencyMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L),
        )
    }

    suspend fun probeUrl(
        url: String,
        headers: Map<String, String> = emptyMap(),
        useRangeHeader: Boolean = true,
    ): HttpProbeResult = withContext(AppDispatchers.io) {
        val safeUrl = UrlSecurity.validatePublicHttpsUrl(url)
            ?: return@withContext HttpProbeResult(
                url = url,
                finalUrl = url,
                statusCode = 400,
                contentType = "",
                isReachable = false,
                latencyMs = 1L,
            )
        val started = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder()
                .url(safeUrl)
                .header("User-Agent", headers["User-Agent"] ?: activeUserAgent)
                .header("Connection", "keep-alive")
                .apply {
                    if (useRangeHeader) {
                        header("Range", "bytes=0-511")
                    }
                    headers.forEach { (k, v) ->
                        if (!k.equals("User-Agent", ignoreCase = true)) {
                            val sanitizedValue = if (k.equals("Referer", ignoreCase = true)) {
                                UrlSecurity.validatePublicHttpsUrl(v) ?: return@forEach
                            } else {
                                v
                            }
                            header(k, sanitizedValue)
                        }
                    }
                }
                .get()
                .build()

            probeClient.newCall(req).execute().use { response ->
                val code = response.code
                val contentType = response.header("Content-Type").orEmpty()
                // Read a small prefix so Range responses drain cleanly and return the socket to ConnectionPool
                runCatching { response.body?.source()?.request(512L) }
                val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                val ok = code in 200..399 || code == 416
                HttpProbeResult(
                    url = url,
                    finalUrl = response.request.url.toString(),
                    statusCode = code,
                    contentType = contentType,
                    isReachable = ok,
                    latencyMs = elapsed,
                )
            }
        }.getOrElse {
            HttpProbeResult(
                url = url,
                finalUrl = url,
                statusCode = 0,
                contentType = "",
                isReachable = false,
                latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
            )
        }
    }

    private fun looksLikeBotChallenge(statusCode: Int, body: String): Boolean {
        if (statusCode == 503 && body.contains("cf-browser-verification", ignoreCase = true)) {
            return true
        }
        return body.contains("Just a moment...", ignoreCase = true) &&
            (body.contains("cloudflare", ignoreCase = true) || body.contains("_cf_chl_opt", ignoreCase = true))
    }

    fun measureTotalCacheBytes(appCacheDir: File): Long {
        fun folderSize(dir: File): Long {
            if (!dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        return folderSize(appCacheDir)
    }

    private fun readBodyBounded(body: okhttp3.ResponseBody?, maxBytes: Long = 6L * 1024L * 1024L): String {
        if (body == null) return ""
        val declared = body.contentLength()
        if (declared > maxBytes) {
            throw ScraperException.Network("Respuesta demasiado grande ($declared bytes).")
        }
        val source = body.source()
        val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
        val out = okio.Buffer()
        var total = 0L
        val chunk = ByteArray(16 * 1024)
        source.inputStream().use { input ->
            while (true) {
                val read = input.read(chunk)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw ScraperException.Network("Respuesta excede el límite seguro de $maxBytes bytes.")
                }
                out.write(chunk, 0, read)
            }
        }
        return out.readString(charset)
    }

    private companion object {
        val REDIRECT_CODES = setOf(300, 301, 302, 303, 307, 308)
    }

    fun clearCaches() {
        runCatching { httpCache.evictAll() }
        cookieJar.clear()
        dnsCache.clear()
    }
}

internal data class RestrictedFetchResponse(
    val statusCode: Int,
    val location: String? = null,
    val result: HttpFetchResult? = null,
)

internal suspend fun fetchWithRestrictedRedirects(
    initialUrl: String,
    allowedHosts: Set<String>,
    validateUrl: (String) -> String?,
    maxRedirects: Int = 5,
    fetchOnce: suspend (String) -> RestrictedFetchResponse,
): HttpFetchResult {
    val normalizedHosts = allowedHosts.mapTo(mutableSetOf()) { it.lowercase() }
    var currentUrl = validateUrl(initialUrl)
        ?: throw ScraperException.Network("URL inicial fuera de HTTPS público.")

    repeat(maxRedirects + 1) { redirectCount ->
        val safeCurrent = validateUrl(currentUrl)
            ?: throw ScraperException.Network("Destino de redirección fuera de HTTPS público.")
        val currentHost = URI(safeCurrent).host?.lowercase()
            ?: throw ScraperException.Network("URL sin host válido.")
        if (currentHost !in normalizedHosts) {
            throw ScraperException.Network("Host inicial o destino de redirección fuera de la allowlist.")
        }

        val response = fetchOnce(safeCurrent)
        if (response.statusCode !in setOf(300, 301, 302, 303, 307, 308)) {
            return response.result
                ?: throw ScraperException.Network("Respuesta final sin contenido.")
        }
        if (redirectCount >= maxRedirects) {
            throw ScraperException.Network("Se excedió el límite de redirecciones permitido.")
        }
        val location = response.location
            ?: throw ScraperException.Network("Redirección sin encabezado Location.")
        val resolved = runCatching { URI(safeCurrent).resolve(location).toString() }.getOrNull()
            ?: throw ScraperException.Network("Destino de redirección inválido.")
        val safeTarget = validateUrl(resolved)
            ?: throw ScraperException.Network("Destino de redirección fuera de HTTPS público.")
        val targetHost = URI(safeTarget).host?.lowercase()
            ?: throw ScraperException.Network("Destino de redirección sin host válido.")
        if (targetHost !in normalizedHosts) {
            throw ScraperException.Network("Destino de redirección fuera de la allowlist.")
        }
        currentUrl = safeTarget
    }
    throw ScraperException.Network("No se pudo completar la cadena de redirecciones.")
}
