package com.example.ui.screens.player

import com.example.core.network.UrlSecurity
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Pure, unit-testable navigation, origin-matching, and error-classification
 * rules for [EmbedIframeWebView].
 */
object EmbedNavigationPolicy {

    private val nonDocumentExtensions = listOf(
        ".ico",
        ".png",
        ".jpg",
        ".jpeg",
        ".webp",
        ".gif",
        ".svg",
        ".css",
        ".js",
        ".mjs",
        ".woff",
        ".woff2",
        ".ttf",
        ".otf",
        ".map",
        ".json",
        ".txt",
        ".vtt",
        ".srt",
        ".ass",
        ".xml",
        ".webmanifest",
    )

    private val ignorableNetworkErrorTokens = listOf(
        "ERR_ABORTED",
        "ERR_CACHE_MISS",
        "ERR_BLOCKED_BY_CLIENT",
        "ERR_BLOCKED_BY_ORB",
    )

    fun isSameOriginUrl(candidate: String, reference: String): Boolean {
        val a = candidate.toHttpUrlOrNull() ?: return false
        val b = reference.toHttpUrlOrNull() ?: return false
        return a.scheme == b.scheme &&
            a.host.equals(b.host, ignoreCase = true) &&
            a.port == b.port
    }

    fun isSameOriginOrExactUrl(candidate: String, allowedBase: String, exactUrl: String): Boolean =
        isSameOriginUrl(candidate, allowedBase) || candidate == exactUrl

    fun safeOriginPatternFor(url: String): String? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        val defaultPort = (parsed.scheme == "https" && parsed.port == 443) ||
            (parsed.scheme == "http" && parsed.port == 80)
        return if (defaultPort) {
            "${parsed.scheme}://${parsed.host}"
        } else {
            "${parsed.scheme}://${parsed.host}:${parsed.port}"
        }
    }

    fun buildAllowedOriginRules(refererBase: String, embedUrl: String): Set<String> = buildSet {
        safeOriginPatternFor(refererBase)?.let(::add)
        safeOriginPatternFor(embedUrl)?.let(::add)
    }

    /**
     * Compares scheme, host, port, and normalized path (ignoring `#fragment`
     * because browsers do not send fragments over HTTP, e.g. `https://host/#id`).
     */
    fun isExactDocumentUrl(candidate: String, referenceEmbedUrl: String): Boolean {
        val a = candidate.substringBefore('#').toHttpUrlOrNull() ?: return false
        val b = referenceEmbedUrl.substringBefore('#').toHttpUrlOrNull() ?: return false
        if (a.scheme != b.scheme || !a.host.equals(b.host, ignoreCase = true) || a.port != b.port) {
            return false
        }
        val pathA = a.encodedPath.trimEnd('/').ifEmpty { "/" }
        val pathB = b.encodedPath.trimEnd('/').ifEmpty { "/" }
        return pathA == pathB
    }

    fun isIgnorableNetworkError(description: String): Boolean =
        ignorableNetworkErrorTokens.any { description.contains(it, ignoreCase = true) }

    /**
     * Clasificador único de tráfico multimedia (manifests HLS/DASH, MP4 y segmentos).
     */
    fun classifyMediaTrafficKind(rawUrl: String?): MediaTrafficKind {
        if (rawUrl.isNullOrBlank()) return MediaTrafficKind.NONE
        val fullLower = rawUrl.lowercase()
        val pathLower = fullLower.substringBefore('?').substringBefore('#')
        if (fullLower.contains("thumb") || fullLower.contains("preview") || fullLower.contains("sprite")) {
            return MediaTrafficKind.NONE
        }
        return when {
            pathLower.endsWith(".m3u8") ||
                fullLower.contains(".m3u8?") ||
                fullLower.contains("/master.m3u8") ||
                fullLower.contains("/playlist.m3u8") -> MediaTrafficKind.HLS_MANIFEST
            pathLower.endsWith(".mpd") || fullLower.contains(".mpd?") -> MediaTrafficKind.DASH_MANIFEST
            pathLower.endsWith(".mp4") || fullLower.contains(".mp4?") -> MediaTrafficKind.PROGRESSIVE_MP4
            pathLower.endsWith(".ts") || fullLower.contains(".ts?") ||
                pathLower.endsWith(".m4s") || fullLower.contains(".m4s?") -> MediaTrafficKind.MEDIA_SEGMENT
            else -> MediaTrafficKind.NONE
        }
    }

    enum class MediaTrafficKind {
        NONE,
        HLS_MANIFEST,
        DASH_MANIFEST,
        PROGRESSIVE_MP4,
        MEDIA_SEGMENT,
    }

    /**
     * Detects active video media traffic (playlists or chunks) so the watchdog
     * does not falsely fail a working embed whose player redirected to another origin.
     */
    fun isObservedMediaTrafficUrl(rawUrl: String?): Boolean {
        val safeUrl = UrlSecurity.validatePublicHttpsUrl(rawUrl) ?: return false
        return classifyMediaTrafficKind(safeUrl) != MediaTrafficKind.NONE
    }

    /**
     * Decides whether an HTTP/network error inside WebView truly represents a
     * broken embed server rather than a failing favicon, script, ad, or JS challenge.
     */
    fun shouldTriggerFailover(
        isForMainFrame: Boolean,
        requestUrl: String,
        currentEmbedUrl: String,
        hasActiveVideo: Boolean,
        statusCode: Int? = null,
        errorDescription: String = "",
        secFetchDest: String? = null,
    ): Boolean {
        if (errorDescription.isNotBlank() && isIgnorableNetworkError(errorDescription)) {
            return false
        }
        if (statusCode != null && statusCode < 400) {
            return false
        }
        if (hasActiveVideo && !isForMainFrame) {
            return false
        }
        if (isForMainFrame) {
            return statusCode == null || statusCode >= 400
        }
        val pathLower = requestUrl.substringBefore('?').substringBefore('#').lowercase()
        if (nonDocumentExtensions.any { pathLower.endsWith(it) }) {
            return false
        }
        if (secFetchDest != null &&
            !secFetchDest.equals("iframe", ignoreCase = true) &&
            !secFetchDest.equals("document", ignoreCase = true) &&
            secFetchDest.isNotBlank()
        ) {
            return false
        }
        if (!isExactDocumentUrl(requestUrl, currentEmbedUrl)) {
            return false
        }
        return when (statusCode) {
            null -> true // Confirmed network error on the exact embed document
            404, 410, 408 -> true
            in 500..599 -> true
            else -> false // Let WebView handle JS challenges (e.g. 403/429); watchdog covers truly dead pages
        }
    }
}
