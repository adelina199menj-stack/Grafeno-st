package com.example.ui.screens.player

import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import com.example.core.network.UrlSecurity

/**
 * Observador pasivo de red para detectar streams directos (.m3u8 / .mp4)
 * emitidos por un embed sin modificar las peticiones originales del WebView.
 */
object WebEmbedStreamObserver {

    data class ObservedMediaRequest(
        val streamUrl: String,
        val isHls: Boolean,
        val headers: Map<String, String>,
    )

    private val ignoredExtensions = listOf(
        ".ts",
        ".m4s",
        ".m4a",
        ".aac",
        ".vtt",
        ".srt",
        ".ass",
        ".jpg",
        ".jpeg",
        ".png",
        ".webp",
        ".gif",
        ".svg",
        ".css",
        ".js",
        ".woff",
        ".woff2",
        ".json",
    )

    fun inspectRequest(
        request: WebResourceRequest?,
        fallbackReferer: String,
        defaultUserAgent: String,
    ): ObservedMediaRequest? {
        val rawUrl = request?.url?.toString() ?: return null
        val candidate = classifyCandidateUrl(rawUrl) ?: return null
        val headers = request.requestHeaders ?: emptyMap()
        val cookieHeader = runCatching { CookieManager.getInstance().getCookie(candidate.safeUrl) }.getOrNull()
        return buildObservedRequest(
            safeUrl = candidate.safeUrl,
            isHls = candidate.isHls,
            requestHeaders = headers,
            cookieHeader = cookieHeader,
            fallbackReferer = fallbackReferer,
            defaultUserAgent = defaultUserAgent,
        )
    }

    fun inspectUrlAndHeaders(
        rawUrl: String?,
        requestHeaders: Map<String, String>,
        cookieHeader: String? = null,
        fallbackReferer: String,
        defaultUserAgent: String,
    ): ObservedMediaRequest? {
        val candidate = classifyCandidateUrl(rawUrl) ?: return null
        return buildObservedRequest(
            safeUrl = candidate.safeUrl,
            isHls = candidate.isHls,
            requestHeaders = requestHeaders,
            cookieHeader = cookieHeader,
            fallbackReferer = fallbackReferer,
            defaultUserAgent = defaultUserAgent,
        )
    }

    private data class CandidateStream(
        val safeUrl: String,
        val isHls: Boolean,
    )

    /**
     * Filtro rápido sin IPC (sin CookieManager ni parseo adicional) para descartar
     * segmentos .ts/.m4s y recursos estáticos antes de inspeccionar cabeceras.
     */
    fun isPotentialStreamManifestUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val pathLower = rawUrl.lowercase().substringBefore('?').substringBefore('#')
        if (ignoredExtensions.any { pathLower.endsWith(it) }) {
            return false
        }
        return when (EmbedNavigationPolicy.classifyMediaTrafficKind(rawUrl)) {
            EmbedNavigationPolicy.MediaTrafficKind.HLS_MANIFEST,
            EmbedNavigationPolicy.MediaTrafficKind.PROGRESSIVE_MP4,
            -> true
            else -> false
        }
    }

    private fun classifyCandidateUrl(rawUrl: String?): CandidateStream? {
        if (!isPotentialStreamManifestUrl(rawUrl)) return null
        val safeUrl = UrlSecurity.validatePublicHttpsUrl(rawUrl) ?: return null
        val isHls = EmbedNavigationPolicy.classifyMediaTrafficKind(safeUrl) ==
            EmbedNavigationPolicy.MediaTrafficKind.HLS_MANIFEST
        return CandidateStream(safeUrl = safeUrl, isHls = isHls)
    }

    private fun buildObservedRequest(
        safeUrl: String,
        isHls: Boolean,
        requestHeaders: Map<String, String>,
        cookieHeader: String?,
        fallbackReferer: String,
        defaultUserAgent: String,
    ): ObservedMediaRequest {

        val sanitizedHeaders = buildMap {
            val ua = requestHeaders.entries
                .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
                ?.value
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.any(Char::isISOControl) }
                ?: defaultUserAgent
            put("User-Agent", ua)

            val rawReferer = requestHeaders.entries
                .firstOrNull { it.key.equals("Referer", ignoreCase = true) }
                ?.value
            val validReferer = UrlSecurity.validatePublicHttpsUrl(rawReferer)
                ?: UrlSecurity.validatePublicHttpsUrl(fallbackReferer)
            if (validReferer != null) {
                put("Referer", validReferer)
            }

            val rawOrigin = requestHeaders.entries
                .firstOrNull { it.key.equals("Origin", ignoreCase = true) }
                ?.value
            val validOrigin = UrlSecurity.normalizePublicBaseUrl(rawOrigin)
            if (validOrigin != null) {
                put("Origin", validOrigin)
            }

            val safeCookie = cookieHeader
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.any(Char::isISOControl) }
            if (safeCookie != null) {
                put("Cookie", safeCookie)
            }
        }

        return ObservedMediaRequest(
            streamUrl = safeUrl,
            isHls = isHls,
            headers = sanitizedHeaders,
        )
    }
}
