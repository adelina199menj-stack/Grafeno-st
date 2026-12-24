package com.example.domain.model

import java.text.Normalizer

enum class CommentSortMode(val label: String) {
    RECENT("Recientes"),
    TOP("Destacados"),
}

enum class CommentReportReason(val label: String) {
    SPAM("Spam o autopromoción"),
    SPOILER("Spoiler sin marcar"),
    HARASSMENT("Acoso o falta de respeto"),
    INJECTION("Código o enlace sospechoso"),
    OTHER("Otro motivo"),
}

data class EpisodeComment(
    val commentId: String,
    val episodeKey: String,
    val slug: String,
    val episodeNumber: Int,
    val parentCommentId: String = "",
    val authorId: String,
    val authorNameSnapshot: String,
    val authorHandleSnapshot: String = "",
    val body: String,
    val spoiler: Boolean = false,
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val likesCount: Int = 0,
    val repliesCount: Int = 0,
    val createdAtMs: Long = 0L,
) {
    val isReply: Boolean get() = parentCommentId.isNotBlank()
}

data class CommentThread(
    val root: EpisodeComment,
    val replies: List<EpisodeComment> = emptyList(),
)

sealed interface SanitizedCommentResult {
    data class Valid(val text: String) : SanitizedCommentResult
    data class Invalid(val reason: String) : SanitizedCommentResult
}

/**
 * Deterministic plain-text sanitizer aligned with Firestore security rules.
 * Preserves compound emojis (ZWJ U+200D and variation selectors U+FE0F) while
 * stripping control characters, bidi spoofing markers, and markup/script injection patterns.
 */
object CommentSanitizer {
    const val MAX_COMMENT_LENGTH = 500
    const val MAX_REPORT_DETAILS_LENGTH = 240
    const val COOLDOWN_SECONDS = 10

    private val DANGEROUS_PATTERN = Regex(
        pattern = "(<\\s*/?\\s*(script|iframe|object|embed|svg|style|link|meta|img)|javascript\\s*:|vbscript\\s*:|data\\s*:\\s*text/html|on[a-z]+\\s*=)",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val EXCESS_NEWLINES = Regex("\\n{3,}")

    private fun isDisallowedChar(ch: Char): Boolean {
        val code = ch.code
        // Preserve newline and standard printable characters; preserve ZWJ (0x200D) and VS16 (0xFE0F) for emojis
        if (ch == '\n' || ch == '\u200D' || ch == '\uFE0F' || ch == '\uFE0E') return false
        if (code < 0x20 || code == 0x7F) return true
        // Strip zero-width non-emoji markers and bidi override/isolate controls
        return ch == '\u200B' || ch == '\u200C' || ch == '\u200E' || ch == '\u200F' ||
            ch == '\u061C' || ch == '\u2060' || ch == '\uFEFF' ||
            ch in '\u202A'..'\u202E' || ch in '\u2066'..'\u2069'
    }

    fun normalizeForInput(raw: String, maxLength: Int = MAX_COMMENT_LENGTH): String {
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFC)
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('\t', ' ')
        val sb = StringBuilder(normalized.length)
        for (ch in normalized) {
            if (!isDisallowedChar(ch)) {
                sb.append(ch)
            }
        }
        val collapsed = EXCESS_NEWLINES.replace(sb.toString(), "\n\n")
        return if (collapsed.length <= maxLength) {
            collapsed
        } else {
            truncateSafely(collapsed, maxLength)
        }
    }

    fun validate(raw: String, maxLength: Int = MAX_COMMENT_LENGTH): SanitizedCommentResult {
        val cleaned = normalizeForInput(raw, maxLength).trim()
        if (cleaned.isEmpty()) {
            return SanitizedCommentResult.Invalid("Escribe un comentario antes de enviar.")
        }
        if (cleaned.length > maxLength) {
            return SanitizedCommentResult.Invalid("El comentario supera el límite de $maxLength caracteres.")
        }
        if (DANGEROUS_PATTERN.containsMatchIn(cleaned)) {
            return SanitizedCommentResult.Invalid(
                "No se permiten etiquetas HTML, scripts ni enlaces ejecutables.",
            )
        }
        return SanitizedCommentResult.Valid(cleaned)
    }

    fun sanitizeReportDetails(raw: String): String {
        val cleaned = normalizeForInput(raw, MAX_REPORT_DETAILS_LENGTH).trim()
        return if (DANGEROUS_PATTERN.containsMatchIn(cleaned)) {
            ""
        } else {
            cleaned
        }
    }

    fun containsDangerousPattern(raw: String): Boolean {
        val cleaned = normalizeForInput(raw, MAX_COMMENT_LENGTH * 2)
        return DANGEROUS_PATTERN.containsMatchIn(cleaned)
    }

    private fun truncateSafely(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        var end = maxChars
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) {
            end -= 1
        }
        return text.substring(0, end)
    }
}

object CommentTimeFormatter {
    fun formatRelative(createdAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (createdAtMs <= 0L) return "Ahora"
        val diffSec = ((nowMs - createdAtMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 45L -> "Hace un momento"
            diffSec < 3600L -> "Hace ${diffSec / 60L} min"
            diffSec < 86_400L -> "Hace ${diffSec / 3600L} h"
            diffSec < 604_800L -> "Hace ${diffSec / 86_400L} d"
            else -> "Hace ${diffSec / 604_800L} sem"
        }
    }
}
