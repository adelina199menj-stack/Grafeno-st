package com.example.core.media

import java.util.Locale

/**
 * Single source of truth for media format detection and Firestore-safe size budgets
 * across user profile customization, the interactive studio, store items, and admin tools.
 */
object ProfileMediaLimits {
    const val MAX_AVATAR_DATA_URI_CHARS = 200_000
    const val MAX_AVATAR_RAW_BYTES = 144 * 1024

    const val MAX_FRAME_DATA_URI_CHARS = 220_000
    const val MAX_FRAME_RAW_BYTES = 158 * 1024

    const val MAX_BANNER_IMAGE_DATA_URI_CHARS = 240_000
    const val MAX_BANNER_IMAGE_RAW_BYTES = 172 * 1024

    const val MAX_BANNER_VIDEO_DATA_URI_CHARS = 380_000
    const val MAX_BANNER_VIDEO_RAW_BYTES = 272 * 1024

    const val MAX_STORE_MEDIA_DATA_URI_CHARS = 380_000

    const val MAX_BANNER_VIDEO_DURATION_MS = 10_000L
    const val MAX_ANIMATED_IMAGE_DURATION_MS = 5_000L
    const val MAX_EXTERNAL_MEDIA_DURATION_MS = 60_000L

    fun maxDurationMsFor(
        isBanner: Boolean,
        isVideo: Boolean,
        isExternalUrl: Boolean = false,
    ): Long {
        if (isExternalUrl) return MAX_EXTERNAL_MEDIA_DURATION_MS
        return if (isBanner && isVideo) MAX_BANNER_VIDEO_DURATION_MS else MAX_ANIMATED_IMAGE_DURATION_MS
    }

    fun isExternalDurationExceeded(durationMs: Long?): Boolean {
        return durationMs != null && durationMs > MAX_EXTERNAL_MEDIA_DURATION_MS
    }

    fun formatDurationShort(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}

object ProfileMediaFormatUtils {

    private val videoExtensions = setOf(".webm", ".mp4", ".mov", ".m4v", ".mkv")
    private val animatedImageMimes = setOf(
        "image/gif",
        "image/webp",
        "image/heif",
        "image/heic",
        "image/apng",
    )

    val avatarAndFramePickerMimes: Array<String> = arrayOf(
        "image/gif",
        "image/webp",
        "image/png",
        "image/jpeg",
        "image/heif",
        "image/heic",
        "image/apng",
        "video/webm",
        "video/mp4",
        "video/quicktime",
        "image/*",
        "video/*",
    )

    val bannerPickerMimes: Array<String> = arrayOf(
        "video/webm",
        "video/mp4",
        "video/quicktime",
        "image/gif",
        "image/webp",
        "image/png",
        "image/jpeg",
        "image/heif",
        "image/heic",
        "image/*",
        "video/*",
    )

    fun dataUriMimeType(dataUri: String): String {
        if (!dataUri.startsWith("data:", ignoreCase = true)) return ""
        return dataUri
            .substringAfter("data:")
            .substringBefore(';')
            .substringBefore(',')
            .trim()
            .lowercase(Locale.ROOT)
    }

    fun isVideoDataUri(value: String): Boolean {
        return value.startsWith("data:video/", ignoreCase = true)
    }

    fun isImageDataUri(value: String): Boolean {
        return value.startsWith("data:image/", ignoreCase = true)
    }

    fun isValidVisualMediaDataUri(value: String, allowVideo: Boolean): Boolean {
        if (isImageDataUri(value)) return true
        return allowVideo && isVideoDataUri(value)
    }

    fun hasVideoFileExtension(value: String): Boolean {
        val path = value
            .substringBefore('?')
            .substringBefore('#')
            .lowercase(Locale.ROOT)
        return videoExtensions.any { path.endsWith(it) }
    }

    fun isVideoUrl(value: String): Boolean {
        if (!value.startsWith("https://", ignoreCase = true)) return false
        return hasVideoFileExtension(value) || MediaUrlNormalizer.hasVideoHint(value)
    }

    fun isVideoMediaValue(value: String): Boolean {
        val trimmed = value.trim()
        return isVideoDataUri(trimmed) || isVideoUrl(trimmed)
    }

    fun isPotentiallyAnimatedImageValue(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return false
        if (trimmed.startsWith("data:", ignoreCase = true)) {
            val mime = dataUriMimeType(trimmed)
            return mime in animatedImageMimes
        }
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            val path = trimmed.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            return path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".apng") ||
                path.endsWith(".heif") || path.endsWith(".heic")
        }
        return false
    }

    fun isVideoMime(mime: String): Boolean =
        mime.trim().lowercase(Locale.ROOT).startsWith("video/")

    fun isSupportedAnimatedImageMime(mime: String): Boolean =
        mime.trim().lowercase(Locale.ROOT) in animatedImageMimes

    fun formatByteSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        return if (kb >= 1024.0) {
            String.format(Locale.US, "%.2f MB", kb / 1024.0)
        } else {
            String.format(Locale.US, "%.0f KB", kb)
        }
    }

    fun estimateDataUriDecodedBytes(dataUri: String): Int {
        val base64 = dataUri.substringAfter("base64,", "")
        if (base64.isEmpty()) return 0
        val padding = when {
            base64.endsWith("==") -> 2
            base64.endsWith("=") -> 1
            else -> 0
        }
        return ((base64.length * 3L) / 4L - padding).toInt().coerceAtLeast(0)
    }

    fun badgeLabelForMedia(value: String): String? {
        val trimmed = value.trim()
        return when {
            isVideoDataUri(trimmed) -> "WEBM"
            isVideoUrl(trimmed) -> "VIDEO"
            trimmed.startsWith("data:image/gif", ignoreCase = true) -> "GIF"
            trimmed.startsWith("data:image/webp", ignoreCase = true) -> "WEBP"
            trimmed.startsWith("data:image/heif", ignoreCase = true) ||
                trimmed.startsWith("data:image/heic", ignoreCase = true) -> "HEIF"
            trimmed.startsWith("https://", ignoreCase = true) &&
                trimmed.substringBefore('?').lowercase(Locale.ROOT).endsWith(".gif") -> "GIF"
            else -> null
        }
    }

    /**
     * Checks raw container magic bytes for animation markers in GIF, WebP, or APNG.
     */
    fun hasAnimationHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 16) return false
        // GIF87a / GIF89a: count at least 2 image descriptor blocks (0x2C) or check NETSCAPE2.0
        if (bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()) {
            return countGifFramesFast(bytes) > 1
        }
        // WebP: RIFF....WEBPVP8X with animation flag bit (0x02)
        if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return bytes.size >= 21 &&
                bytes[12] == 'V'.code.toByte() && bytes[13] == 'P'.code.toByte() &&
                bytes[14] == '8'.code.toByte() && bytes[15] == 'X'.code.toByte() &&
                (bytes[20].toInt() and 0x02) != 0
        }
        // APNG: PNG signature + 'acTL' chunk before first 'IDAT'
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            return hasPngActlChunk(bytes)
        }
        return false
    }

    fun hasPngActlChunk(bytes: ByteArray): Boolean {
        var offset = 8
        while (offset + 8 <= bytes.size) {
            val length = ((bytes[offset].toInt() and 0xFF) shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
            if (length < 0) return false
            val t0 = bytes[offset + 4].toInt().toChar()
            val t1 = bytes[offset + 5].toInt().toChar()
            val t2 = bytes[offset + 6].toInt().toChar()
            val t3 = bytes[offset + 7].toInt().toChar()
            val type = "$t0$t1$t2$t3"
            if (type == "acTL") return true
            if (type == "IDAT" || type == "IEND") return false
            val next = offset.toLong() + 12L + length.toLong()
            if (next <= offset || next > bytes.size) return false
            offset = next.toInt()
        }
        return false
    }

    private fun countGifFramesFast(bytes: ByteArray): Int {
        if (bytes.size < 14) return 0
        val packed = bytes[10].toInt() and 0xFF
        var pos = 13
        if ((packed and 0x80) != 0) {
            val gctSize = 3 * (1 shl ((packed and 0x07) + 1))
            pos += gctSize
        }
        var frames = 0
        while (pos < bytes.size) {
            val blockId = bytes[pos].toInt() and 0xFF
            when (blockId) {
                0x2C -> { // Image descriptor
                    frames++
                    if (frames >= 2) return frames
                    if (pos + 10 >= bytes.size) return frames
                    val imgPacked = bytes[pos + 9].toInt() and 0xFF
                    pos += 10
                    if ((imgPacked and 0x80) != 0) {
                        pos += 3 * (1 shl ((imgPacked and 0x07) + 1))
                    }
                    if (pos >= bytes.size) return frames
                    pos++ // LZW min code size
                    pos = skipGifSubBlocks(bytes, pos)
                }
                0x21 -> { // Extension
                    if (pos + 1 >= bytes.size) return frames
                    pos += 2
                    pos = skipGifSubBlocks(bytes, pos)
                }
                0x3B -> return frames // Trailer
                else -> return frames
            }
        }
        return frames
    }

    private fun skipGifSubBlocks(bytes: ByteArray, start: Int): Int {
        var pos = start
        while (pos < bytes.size) {
            val len = bytes[pos].toInt() and 0xFF
            pos++
            if (len == 0) return pos
            pos += len
        }
        return pos
    }
}
