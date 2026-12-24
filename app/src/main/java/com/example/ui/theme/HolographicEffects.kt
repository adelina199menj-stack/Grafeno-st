package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Lightweight, API-24-compatible holographic brush helpers.
 *
 * Uses cached Compose [Brush] gradients (never RenderEffect, RuntimeShader, or
 * infinite per-frame animations) to deliver controlled iridescence, chromatic
 * edge refraction, and subtle diagonal sheen while preserving 60 fps list scroll.
 */
@Composable
fun rememberIridescentBorderBrush(
    isSelected: Boolean = false,
    isFocused: Boolean = false,
    accentOverride: Color? = null,
): Brush {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val primary = accentOverride ?: c.primaryAccent
    val secondary = c.secondaryAccent
    val isDark = tokens.isDark
    val specular = c.specularTop
    return remember(primary, secondary, specular, isDark, isSelected, isFocused) {
        buildIridescentBorderBrush(
            primary = primary,
            secondary = secondary,
            specular = specular,
            isDark = isDark,
            emphasized = isSelected || isFocused,
        )
    }
}

fun buildIridescentBorderBrush(
    primary: Color,
    secondary: Color,
    specular: Color,
    isDark: Boolean,
    emphasized: Boolean = false,
): Brush {
    val leadAlpha = when {
        emphasized -> if (isDark) 0.96f else 0.90f
        else -> if (isDark) 0.62f else 0.56f
    }
    val specAlpha = when {
        emphasized -> if (isDark) 0.85f else 0.98f
        else -> if (isDark) 0.42f else 0.78f
    }
    val trailAlpha = when {
        emphasized -> if (isDark) 0.82f else 0.72f
        else -> if (isDark) 0.44f else 0.40f
    }
    return Brush.linearGradient(
        colors = listOf(
            primary.copy(alpha = leadAlpha),
            specular.copy(alpha = specAlpha),
            secondary.copy(alpha = trailAlpha),
            primary.copy(alpha = leadAlpha * 0.68f),
        ),
    )
}

@Composable
fun rememberHolographicSheenBrush(
    subtle: Boolean = true,
): Brush {
    val tokens = LocalAppDesign.current
    val primary = tokens.colors.primaryAccent
    val secondary = tokens.colors.secondaryAccent
    val isDark = tokens.isDark
    return remember(primary, secondary, isDark, subtle) {
        buildHolographicSheenBrush(
            primary = primary,
            secondary = secondary,
            isDark = isDark,
            subtle = subtle,
        )
    }
}

fun buildHolographicSheenBrush(
    primary: Color,
    secondary: Color,
    isDark: Boolean,
    subtle: Boolean = true,
): Brush {
    val topAlpha = if (subtle) {
        if (isDark) 0.085f else 0.24f
    } else {
        if (isDark) 0.14f else 0.34f
    }
    val midAlpha = if (subtle) {
        if (isDark) 0.045f else 0.10f
    } else {
        if (isDark) 0.08f else 0.16f
    }
    return Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = topAlpha),
            primary.copy(alpha = midAlpha),
            Color.Transparent,
            secondary.copy(alpha = midAlpha * 0.9f),
        ),
    )
}

@Composable
fun rememberHolographicActiveBarBrush(): Brush {
    val tokens = LocalAppDesign.current
    val primary = tokens.colors.primaryAccent
    val secondary = tokens.colors.secondaryAccent
    return remember(primary, secondary) {
        Brush.horizontalGradient(
            colors = listOf(primary, secondary),
        )
    }
}
