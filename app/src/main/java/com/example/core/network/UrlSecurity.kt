package com.example.core.network

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Validación centralizada de URLs y slugs bajo política estricta HTTPS público.
 * Rechaza esquemas inseguros (http, file, javascript, content, intent, data, blob)
 * y destinos privados, locales o de metadatos en red.
 */
object UrlSecurity {

    const val DEFAULT_BASE_URL = "https://animeav1.com"

    private val strictSlugRegex = Regex("""^[a-zA-Z0-9][a-zA-Z0-9_-]{0,119}$""")
    private val ipv4LiteralRegex = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    private val blockedHostSuffixes = listOf(
        ".localhost",
        ".local",
        ".internal",
        ".localdomain",
        ".lan",
        ".home",
        ".arpa",
    )

    fun isPublicHttpsUrl(rawUrl: String?): Boolean = validatePublicHttpsUrl(rawUrl) != null

    fun validatePublicHttpsUrl(rawUrl: String?): String? {
        val candidate = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (candidate.any { it.isISOControl() }) return null
        val parsed = candidate.toHttpUrlOrNull() ?: return null
        return if (isAllowedHttpUrl(parsed)) parsed.toString() else null
    }

    fun isAllowedHttpUrl(httpUrl: HttpUrl): Boolean {
        if (!httpUrl.isHttps) return false
        if (httpUrl.username.isNotEmpty() || httpUrl.password.isNotEmpty()) return false
        return isPublicHost(httpUrl.host)
    }

    fun normalizePublicBaseUrl(rawUrl: String?): String? {
        val candidate = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (candidate.any { it.isISOControl() }) return null
        val parsed = candidate.toHttpUrlOrNull() ?: return null
        if (!isAllowedHttpUrl(parsed)) return null
        val cleanPath = parsed.encodedPath.trimEnd('/')
        val portPart = if (parsed.port != 443) ":${parsed.port}" else ""
        return "https://${parsed.host}$portPart$cleanPath"
    }

    fun resolvePublicHttpsUrl(raw: String?, baseUrl: String): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.any { it.isISOControl() }) return null
        val lower = trimmed.lowercase()

        if (lower.startsWith("http://") ||
            lower.startsWith("javascript:") ||
            lower.startsWith("file:") ||
            lower.startsWith("content:") ||
            lower.startsWith("intent:") ||
            lower.startsWith("data:") ||
            lower.startsWith("blob:")
        ) {
            return null
        }

        if (lower.startsWith("https://")) {
            return validatePublicHttpsUrl(trimmed)
        }

        val cleanBase = normalizePublicBaseUrl(baseUrl) ?: return null
        val baseHttpUrl = cleanBase.toHttpUrlOrNull() ?: return null
        val resolved = baseHttpUrl.resolve(trimmed) ?: return null
        return if (isAllowedHttpUrl(resolved)) resolved.toString() else null
    }

    fun sanitizeSlug(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.contains("..") || trimmed.contains('\\')) return null

        val extracted = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> {
                val parsed = trimmed.toHttpUrlOrNull() ?: return null
                if (!isAllowedHttpUrl(parsed)) return null
                val segments = parsed.pathSegments.filter { it.isNotBlank() }
                val mediaIndex = segments.indexOf("media")
                when {
                    mediaIndex >= 0 && mediaIndex + 1 < segments.size -> segments[mediaIndex + 1]
                    segments.size == 1 -> segments.first()
                    else -> return null
                }
            }
            trimmed.contains("/media/") -> {
                trimmed.substringAfter("/media/")
                    .substringBefore('/')
                    .substringBefore('?')
                    .substringBefore('#')
            }
            trimmed.contains('/') || trimmed.contains('?') || trimmed.contains('#') -> return null
            else -> trimmed
        }.trim()

        return extracted.takeIf { strictSlugRegex.matches(it) }
    }

    fun isPublicHost(rawHost: String?): Boolean {
        val host = rawHost?.trim()?.lowercase()?.trimEnd('.')?.takeIf { it.isNotEmpty() } ?: return false
        if (host == "localhost" || blockedHostSuffixes.any { host.endsWith(it) }) {
            return false
        }

        val bareIpv6 = host.removePrefix("[").removeSuffix("]")
        if (bareIpv6.contains(':')) {
            return isPublicIpv6Literal(bareIpv6)
        }

        val ipv4Match = ipv4LiteralRegex.matchEntire(host)
        if (ipv4Match != null) {
            val octets = ipv4Match.groupValues.drop(1).map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            return isPublicIpv4(octets[0], octets[1], octets[2])
        }

        // Reject single-label hostnames or purely numeric/hex-obfuscated host forms
        if (!host.contains('.')) return false
        if (host.all { it.isDigit() }) return false
        return true
    }

    private fun isPublicIpv4(a: Int, b: Int, c: Int): Boolean {
        return when {
            a == 0 -> false // 0.0.0.0/8
            a == 10 -> false // 10.0.0.0/8 RFC 1918
            a == 100 && b in 64..127 -> false // 100.64.0.0/10 CGNAT
            a == 127 -> false // 127.0.0.0/8 loopback
            a == 169 && b == 254 -> false // 169.254.0.0/16 link-local & cloud metadata
            a == 172 && b in 16..31 -> false // 172.16.0.0/12 RFC 1918
            a == 192 && b == 0 && (c == 0 || c == 2) -> false
            a == 192 && b == 168 -> false // 192.168.0.0/16 RFC 1918
            a == 198 && (b == 18 || b == 19) -> false // benchmark
            a >= 224 -> false // multicast / reserved
            else -> true
        }
    }

    /**
     * Checks whether a DNS-resolved [InetAddress] points to a public routable destination,
     * rejecting loopback, RFC 1918 private ranges, link-local/metadata, CGNAT (100.64.0.0/10),
     * multicast, and IPv6 ULA (fc00::/7).
     */
    fun isPublicResolvedAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return false
        }
        val bytes = address.address
        return if (address is Inet4Address) {
            isPublicIpv4(
                bytes[0].toInt() and 0xFF,
                bytes[1].toInt() and 0xFF,
                bytes[2].toInt() and 0xFF,
            )
        } else {
            // Block fc00::/7 Unique Local Addresses (ULA)
            (bytes[0].toInt() and 0xFE) != 0xFC
        }
    }

    private fun isPublicIpv6Literal(bareHost: String): Boolean {
        val address = runCatching { InetAddress.getByName(bareHost) }.getOrNull() ?: return false
        return isPublicResolvedAddress(address)
    }

    /**
     * Resolves up to [maxRedirects] HTTP redirects manually, enforcing strict public HTTPS
     * and public DNS resolution on every hop so native players/retrievers (like
     * MediaMetadataRetriever) never follow redirects to private, loopback, or metadata IPs.
     * Returns null if any hop is invalid, unsafe, or still redirects after [maxRedirects].
     */
    fun resolvePublicHttpsNoRedirect(
        rawUrl: String?,
        maxRedirects: Int = 5,
        timeoutMs: Int = 3_500,
    ): String? {
        var current = validatePublicHttpsUrl(rawUrl)?.substringBefore('#') ?: return null
        repeat(maxRedirects + 1) { hop ->
            val parsed = current.toHttpUrlOrNull() ?: return null
            if (!isAllowedHttpUrl(parsed)) return null
            val addresses = runCatching { InetAddress.getAllByName(parsed.host) }.getOrNull() ?: return null
            if (addresses.isEmpty() || addresses.any { !isPublicResolvedAddress(it) }) return null

            val conn = runCatching {
                (java.net.URL(current).openConnection() as? java.net.HttpURLConnection)?.apply {
                    instanceFollowRedirects = false
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    requestMethod = "HEAD"
                }
            }.getOrNull() ?: return null

            val status = try {
                conn.responseCode
            } catch (_: Exception) {
                return null
            }
            val location = conn.getHeaderField("Location")
            runCatching { conn.disconnect() }

            if (status in 300..399 && !location.isNullOrBlank()) {
                if (hop >= maxRedirects) return null
                val next = parsed.resolve(location.trim()) ?: return null
                if (!isAllowedHttpUrl(next)) return null
                current = next.toString().substringBefore('#')
            } else {
                return current
            }
        }
        return null
    }

    fun openExternalHttpsUrl(context: Context, rawUrl: String?): Boolean {
        val safeUrl = validatePublicHttpsUrl(rawUrl) ?: return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
