package com.example

import com.example.domain.model.CommentSanitizer
import com.example.domain.model.CommentTimeFormatter
import com.example.domain.model.SanitizedCommentResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentSanitizerTest {

    @Test
    fun validComment_preservesSpanishAccentsAndCompoundEmojis() {
        val raw = "  ¡Qué animación increíble! 🔥👨‍👩‍👧‍👦❤️\n\n\n\nMe encantó el final.  "
        val result = CommentSanitizer.validate(raw)
        assertTrue(result is SanitizedCommentResult.Valid)
        val text = (result as SanitizedCommentResult.Valid).text
        assertTrue(text.contains("¡Qué animación increíble!"))
        assertTrue(text.contains("👨‍👩‍👧‍👦"))
        assertTrue(text.contains("❤️"))
        assertFalse(text.contains("\n\n\n"))
    }

    @Test
    fun normalizeForInput_stripsControlAndBidiCharsWithoutBreakingZwj() {
        val raw = "Hola\u202Emundo\u200B\u0007\uFEFF 👨‍🎨"
        val cleaned = CommentSanitizer.normalizeForInput(raw)
        assertFalse(cleaned.contains('\u202E'))
        assertFalse(cleaned.contains('\u200B'))
        assertFalse(cleaned.contains('\u0007'))
        assertFalse(cleaned.contains('\uFEFF'))
        assertTrue(cleaned.contains("👨‍🎨"))
    }

    @Test
    fun validate_blocksScriptHtmlAndDangerousSchemes() {
        val payloads = listOf(
            "<script>alert(1)</script>",
            "<IMG src=x onerror=alert(1)>",
            "<iframe src=\"https://evil.test\"></iframe>",
            "Mira esto javascript:alert(1)",
            "vbscript:msgbox(1)",
            "data:text/html,<svg onload=alert(1)>",
            "texto normal onclick=evil()",
        )
        payloads.forEach { payload ->
            val res = CommentSanitizer.validate(payload)
            assertTrue("Expected Invalid for payload: $payload", res is SanitizedCommentResult.Invalid)
        }
    }

    @Test
    fun validate_rejectsBlankAndOverLimitText() {
        assertTrue(CommentSanitizer.validate("   \n\n  ") is SanitizedCommentResult.Invalid)
        val maxText = "a".repeat(CommentSanitizer.MAX_COMMENT_LENGTH)
        assertTrue(CommentSanitizer.validate(maxText) is SanitizedCommentResult.Valid)
        val normalized = CommentSanitizer.normalizeForInput("a".repeat(CommentSanitizer.MAX_COMMENT_LENGTH + 40))
        assertEquals(CommentSanitizer.MAX_COMMENT_LENGTH, normalized.length)
    }

    @Test
    fun normalizeForInput_doesNotSplitTrailingHighSurrogateEmoji() {
        val prefix = "a".repeat(CommentSanitizer.MAX_COMMENT_LENGTH - 1)
        val truncated = CommentSanitizer.normalizeForInput(prefix + "🔥")
        assertEquals(CommentSanitizer.MAX_COMMENT_LENGTH - 1, truncated.length)
        assertFalse(Character.isHighSurrogate(truncated.last()))
    }

    @Test
    fun timeFormatter_formatsRelativeIntervals() {
        val now = 1_000_000_000L
        assertEquals("Hace un momento", CommentTimeFormatter.formatRelative(now - 10_000L, now))
        assertEquals("Hace 5 min", CommentTimeFormatter.formatRelative(now - 5 * 60_000L, now))
        assertEquals("Hace 2 h", CommentTimeFormatter.formatRelative(now - 2 * 3_600_000L, now))
        assertEquals("Hace 3 d", CommentTimeFormatter.formatRelative(now - 3 * 86_400_000L, now))
    }
}
