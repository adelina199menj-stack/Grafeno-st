package com.example.core.media

import com.example.core.network.UrlSecurity
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

enum class MediaLinkKind(val label: String) {
    IMAGE("IMG"),
    GIF("GIF"),
    VIDEO("VIDEO"),
    AUDIO("AUDIO"),
    DIRECT_URL("URL"),
    PAGE_WARNING("PÁGINA"),
    INVALID("INVÁLIDA"),
}

data class NormalizedMediaUrl(
    val rawInput: String,
    val resolvedUrl: String?,
    val wasRewritten: Boolean,
    val rewriteNote: String?,
    val detectedKind: MediaLinkKind,
    val warning: String?,
) {
    val isValidPublicHttps: Boolean get() = resolvedUrl != null
}

/**
 * Normalizes common public HTTPS share links into direct media URLs while
 * strictly preserving [UrlSecurity] HTTPS-only and SSRF protections.
 */
object MediaUrlNormalizer {

    const val VIDEO_FRAGMENT_HINT = "video"

    private val imageExtensions = setOf(".png", ".jpg", ".jpeg", ".webp", ".heif", ".heic", ".apng", ".bmp")
    private val gifExtensions = setOf(".gif")
    private val videoExtensions = setOf(".webm", ".mp4", ".mov", ".m4v", ".mkv")
    private val audioExtensions = setOf(".mp3", ".ogg", ".oga", ".m4a", ".aac", ".wav", ".opus", ".flac")

    private val blockedWrapperHosts = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "youtu.be",
        "tiktok.com",
        "www.tiktok.com",
        "instagram.com",
        "www.instagram.com",
        "x.com",
        "twitter.com",
        "mobile.twitter.com",
        "mega.nz",
        "www.mediafire.com",
        "mediafire.com",
    )

    fun normalize(rawInput: String, expectAudio: Boolean = false): NormalizedMediaUrl {
        val cleaned = cleanRawInput(rawInput)
        if (cleaned.isEmpty()) {
            return NormalizedMediaUrl(
                rawInput = rawInput,
                resolvedUrl = null,
                wasRewritten = false,
                rewriteNote = null,
                detectedKind = MediaLinkKind.INVALID,
                warning = null,
            )
        }

        val initialCheck = UrlSecurity.validatePublicHttpsUrl(cleaned)
        if (initialCheck == null) {
            val warning = when {
                cleaned.startsWith("http://", ignoreCase = true) ->
                    "Solo se permiten enlaces seguros https:// (cambia http:// por https://)."
                !cleaned.contains("://") ->
                    "El enlace debe empezar con https://"
                else ->
                    "URL no válida o dirección privada/local bloqueada."
            }
            return NormalizedMediaUrl(
                rawInput = rawInput,
                resolvedUrl = null,
                wasRewritten = false,
                rewriteNote = null,
                detectedKind = MediaLinkKind.INVALID,
                warning = warning,
            )
        }

        val parsed = initialCheck.toHttpUrlOrNull()
            ?: return NormalizedMediaUrl(
                rawInput = rawInput,
                resolvedUrl = null,
                wasRewritten = false,
                rewriteNote = null,
                detectedKind = MediaLinkKind.INVALID,
                warning = "No se pudo interpretar la URL.",
            )

        val (rewrittenUrl, rewriteNote) = rewriteKnownShareLink(parsed)
        val finalUrl = UrlSecurity.validatePublicHttpsUrl(rewrittenUrl ?: initialCheck)
            ?: return NormalizedMediaUrl(
                rawInput = rawInput,
                resolvedUrl = null,
                wasRewritten = false,
                rewriteNote = null,
                detectedKind = MediaLinkKind.INVALID,
                warning = "El enlace convertido no es una URL https:// pública válida.",
            )

        val finalParsed = finalUrl.toHttpUrlOrNull()
        val warning = finalParsed?.let { detectHtmlPageWarning(it, expectAudio) }
        val kind = detectKind(finalParsed, warning != null, expectAudio)
        val wasRewritten = rewriteNote != null && !finalUrl.equals(initialCheck, ignoreCase = false)

        return NormalizedMediaUrl(
            rawInput = rawInput,
            resolvedUrl = finalUrl,
            wasRewritten = wasRewritten,
            rewriteNote = if (wasRewritten) rewriteNote else null,
            detectedKind = kind,
            warning = warning,
        )
    }

    fun hasVideoHint(url: String): Boolean {
        val fragment = url.substringAfter('#', missingDelimiterValue = "").lowercase(Locale.ROOT)
        return fragment == VIDEO_FRAGMENT_HINT
    }

    fun applyVideoHint(url: String, enabled: Boolean): String {
        val base = url.trim().substringBefore('#')
        if (base.isEmpty()) return ""
        return if (enabled && !ProfileMediaFormatUtils.hasVideoFileExtension(base)) {
            "$base#$VIDEO_FRAGMENT_HINT"
        } else {
            base
        }
    }

    private fun cleanRawInput(raw: String): String {
        return raw.trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .removeSurrounding("<", ">")
            .trim()
    }

    private fun rewriteKnownShareLink(url: HttpUrl): Pair<String?, String?> {
        val host = url.host.lowercase(Locale.ROOT)
        val segments = url.pathSegments.filter { it.isNotBlank() }

        // 1. GitHub blob/raw -> raw.githubusercontent.com
        if (host == "github.com" || host == "www.github.com") {
            if (segments.size >= 5 && (segments[2] == "blob" || segments[2] == "raw")) {
                val owner = segments[0]
                val repo = segments[1]
                val branchAndPath = segments.drop(3)
                val builder = HttpUrl.Builder()
                    .scheme("https")
                    .host("raw.githubusercontent.com")
                    .addPathSegment(owner)
                    .addPathSegment(repo)
                branchAndPath.forEach { builder.addPathSegment(it) }
                url.fragment?.let { builder.fragment(it) }
                return builder.build().toString() to "Convertido a enlace directo de GitHub raw."
            }
        }

        // 2. Dropbox share link -> dl.dropboxusercontent.com
        if (host == "dropbox.com" || host == "www.dropbox.com") {
            val builder = url.newBuilder()
                .scheme("https")
                .host("dl.dropboxusercontent.com")
                .removeAllQueryParameters("dl")
                .removeAllQueryParameters("raw")
            return builder.build().toString() to "Convertido a descarga directa de Dropbox."
        }

        // 3. Google Drive share link -> uc?export=download&id=...
        if (host == "drive.google.com") {
            val fileId = when {
                segments.size >= 3 && segments[0] == "file" && segments[1] == "d" -> segments[2]
                segments.size == 1 && segments[0] == "open" -> url.queryParameter("id")
                segments.size == 1 && segments[0] == "uc" -> url.queryParameter("id")
                else -> null
            }?.takeIf { it.matches(Regex("^[a-zA-Z0-9_-]{10,120}$")) }

            if (fileId != null) {
                val builder = HttpUrl.Builder()
                    .scheme("https")
                    .host("drive.google.com")
                    .addPathSegment("uc")
                    .addQueryParameter("export", "download")
                    .addQueryParameter("id", fileId)
                url.fragment?.let { builder.fragment(it) }
                return builder.build().toString() to "Convertido a enlace directo de Drive."
            }
        }

        // 4. Imgur .gifv -> direct .mp4
        if ((host == "i.imgur.com" || host == "imgur.com" || host == "www.imgur.com") &&
            segments.size == 1 &&
            segments[0].lowercase(Locale.ROOT).endsWith(".gifv")
        ) {
            val mp4Name = segments[0].dropLast(5) + ".mp4"
            val builder = HttpUrl.Builder()
                .scheme("https")
                .host("i.imgur.com")
                .addPathSegment(mp4Name)
            return builder.build().toString() to "Convertido .gifv a video directo .mp4."
        }

        return null to null
    }

    private fun detectHtmlPageWarning(url: HttpUrl, expectAudio: Boolean): String? {
        val host = url.host.lowercase(Locale.ROOT)
        val path = url.encodedPath.lowercase(Locale.ROOT)
        val hasDirectMediaExt = imageExtensions.any { path.endsWith(it) } ||
            gifExtensions.any { path.endsWith(it) } ||
            videoExtensions.any { path.endsWith(it) } ||
            audioExtensions.any { path.endsWith(it) }

        if (host in blockedWrapperHosts) {
            return "Este enlace abre una página web, no un archivo directo. Usa un enlace directo al archivo."
        }
        if ((host == "imgur.com" || host == "www.imgur.com") && !hasDirectMediaExt) {
            return "Copia el enlace directo del archivo (debe empezar con i.imgur.com y terminar en .png, .gif o .mp4)."
        }
        if (host == "ibb.co" || host == "www.ibb.co") {
            return "Copia el enlace directo de imagen (i.ibb.co/...)."
        }
        if ((host == "tenor.com" || host == "www.tenor.com") && path.startsWith("/view/")) {
            return "Este enlace es de la página de vista previa. Usa la URL directa del .gif o .mp4."
        }
        if ((host == "giphy.com" || host == "www.giphy.com") && !hasDirectMediaExt) {
            return "Usa el enlace directo de medios (.gif o .mp4), no la página web."
        }
        if (host == "github.com" && path.contains("/tree/")) {
            return "Enlazaste una carpeta, no un archivo."
        }
        if (expectAudio && (imageExtensions.any { path.endsWith(it) } || gifExtensions.any { path.endsWith(it) })) {
            return "Parece una imagen en vez de un archivo de audio (.mp3, .ogg, .m4a)."
        }
        if (!expectAudio && audioExtensions.any { path.endsWith(it) }) {
            return "Parece un archivo de audio en vez de imagen o video."
        }
        if (path.endsWith(".html") || path.endsWith(".htm") || path.endsWith(".php")) {
            return "El enlace apunta a una página web, no a un archivo multimedia."
        }
        return null
    }

    private fun detectKind(url: HttpUrl?, hasWarning: Boolean, expectAudio: Boolean): MediaLinkKind {
        if (url == null) return MediaLinkKind.INVALID
        if (hasWarning) return MediaLinkKind.PAGE_WARNING
        val path = url.encodedPath.lowercase(Locale.ROOT)
        val frag = url.fragment?.lowercase(Locale.ROOT)
        return when {
            frag == VIDEO_FRAGMENT_HINT || videoExtensions.any { path.endsWith(it) } -> MediaLinkKind.VIDEO
            audioExtensions.any { path.endsWith(it) } -> MediaLinkKind.AUDIO
            gifExtensions.any { path.endsWith(it) } -> MediaLinkKind.GIF
            imageExtensions.any { path.endsWith(it) } -> MediaLinkKind.IMAGE
            expectAudio -> MediaLinkKind.AUDIO
            else -> MediaLinkKind.DIRECT_URL
        }
    }
}
