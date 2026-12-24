package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Lightweight, API-24-compatible material brush helpers for Obsidian UI.
 *
 * Uses cached Compose [Brush] gradients (zero RenderEffect, zero shaders, zero
 * heavy texture bitmaps, zero infinite animations) to distinguish four material
 * tiers: polished obsidian, matte graphite, brushed titanium, and smoked glass.
 */
@Composable
fun rememberMetallicBorderBrush(
    isSelected: Boolean = false,
    isFocused: Boolean = false,
    accentOverride: Color? = null,
): Brush {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val primary = accentOverride ?: c.primaryAccent
    val specular = c.specularTop
    val border = c.border
    val bottom = c.specularBottom
    val isDark = tokens.isDark
    return remember(primary, specular, border, bottom, isDark, isSelected, isFocused) {
        buildMetallicBorderBrush(
            specular = specular,
            border = border,
            bottom = bottom,
            accent = primary,
            isDark = isDark,
            emphasized = isSelected || isFocused,
        )
    }
}

fun buildMetallicBorderBrush(
    specular: Color,
    border: Color,
    bottom: Color,
    accent: Color,
    isDark: Boolean,
    emphasized: Boolean = false,
): Brush {
    if (emphasized) {
        return Brush.linearGradient(
            colors = listOf(
                accent.copy(alpha = if (isDark) 0.90f else 0.85f),
                specular.copy(alpha = if (isDark) 0.68f else 0.92f),
                accent.copy(alpha = if (isDark) 0.56f else 0.50f),
                border.copy(alpha = if (isDark) 0.72f else 0.64f),
            ),
        )
    }
    return Brush.verticalGradient(
        colors = listOf(
            specular.copy(alpha = if (isDark) 0.58f else 0.92f),
            border.copy(alpha = if (isDark) 0.78f else 0.72f),
            bottom.copy(alpha = if (isDark) 0.52f else 0.48f),
        ),
    )
}

/**
 * Subtle directional surface finish differentiating polished obsidian,
 * matte graphite, and satin mineral stone without visual noise.
 */
@Composable
fun rememberObsidianSurfaceSheenBrush(
    elevated: Boolean = false,
): Brush {
    val tokens = LocalAppDesign.current
    val isDark = tokens.isDark
    val highlight = tokens.colors.specularTop
    return remember(highlight, isDark, elevated) {
        buildObsidianSurfaceSheenBrush(
            highlight = highlight,
            isDark = isDark,
            elevated = elevated,
        )
    }
}

fun buildObsidianSurfaceSheenBrush(
    highlight: Color,
    isDark: Boolean,
    elevated: Boolean = false,
): Brush {
    val topAlpha = if (elevated) {
        if (isDark) 0.085f else 0.58f
    } else {
        if (isDark) 0.050f else 0.36f
    }
    val bottomAlpha = if (isDark) 0.08f else 0.025f
    return Brush.verticalGradient(
        colors = listOf(
            highlight.copy(alpha = topAlpha),
            Color.Transparent,
            Color.Black.copy(alpha = bottomAlpha),
        ),
    )
}

/**
 * Fine machined titanium hairline used on focused inputs and bottom sheet handles.
 */
@Composable
fun rememberObsidianEdgeBrush(): Brush {
    val tokens = LocalAppDesign.current
    val borderStrong = tokens.colors.borderStrong
    val accent = tokens.colors.primaryAccent
    val isDark = tokens.isDark
    return remember(borderStrong, accent, isDark) {
        Brush.horizontalGradient(
            colors = listOf(
                borderStrong.copy(alpha = if (isDark) 0.45f else 0.35f),
                accent.copy(alpha = if (isDark) 0.85f else 0.78f),
                borderStrong.copy(alpha = if (isDark) 0.45f else 0.35f),
            ),
        )
    }
}
