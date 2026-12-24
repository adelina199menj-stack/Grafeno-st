package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

/**
 * Pure WCAG 2.1 contrast and luminance helpers used both at runtime
 * (to guarantee legible accent ink and foreground colors across palettes)
 * and in automated unit tests across all style/mode/palette combinations.
 */
object DesignContrast {
    const val WCAG_AA_NORMAL_TEXT = 4.5
    const val WCAG_AA_LARGE_OR_UI = 3.0

    fun contrastRatio(foreground: Color, background: Color): Double {
        val opaqueBg = if (background.alpha < 1f) {
            background.copy(alpha = 1f)
        } else {
            background
        }
        val effectiveFg = if (foreground.alpha < 1f) {
            foreground.compositeOver(opaqueBg)
        } else {
            foreground
        }
        val l1 = effectiveFg.luminance().toDouble()
        val l2 = opaqueBg.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Picks black or white (or the provided preferred pair) maximizing contrast on [background].
     */
    fun bestOnColor(
        background: Color,
        lightCandidate: Color = Color(0xFFFFFFFF),
        darkCandidate: Color = Color(0xFF0B0B0D),
    ): Color {
        val lightRatio = contrastRatio(lightCandidate, background)
        val darkRatio = contrastRatio(darkCandidate, background)
        return if (darkRatio >= lightRatio) darkCandidate else lightCandidate
    }

    /**
     * Darkens or lightens [accent] until it satisfies [minRatio] against [surface],
     * falling back to high-contrast ink if needed.
     */
    fun ensureReadableAccentOn(
        accent: Color,
        surface: Color,
        minRatio: Double = WCAG_AA_NORMAL_TEXT,
    ): Color {
        val opaqueSurface = if (surface.alpha < 1f) surface.copy(alpha = 1f) else surface
        if (contrastRatio(accent, opaqueSurface) >= minRatio) return accent

        val darken = opaqueSurface.luminance() >= 0.5f
        val target = if (darken) Color(0xFF080A0F) else Color(0xFFF6F9FF)
        var step = 0.08f
        while (step <= 1.0f) {
            val candidate = Color(
                red = accent.red + (target.red - accent.red) * step,
                green = accent.green + (target.green - accent.green) * step,
                blue = accent.blue + (target.blue - accent.blue) * step,
                alpha = 1f,
            )
            if (contrastRatio(candidate, opaqueSurface) >= minRatio) {
                return candidate
            }
            step += 0.08f
        }
        return bestOnColor(opaqueSurface)
    }
}
