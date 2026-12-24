package com.example.modo_dex.performance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.device.DeviceTier
import com.example.modo_dex.core.DexProfile
import com.example.ui.theme.AppDesignTokens

/**
 * Provides the active [DexPerformanceBudget] across Modo DEX UI trees without
 * querying ActivityManager repeatedly during composition or scroll.
 */
val LocalDexBudget = staticCompositionLocalOf {
    DexPerformancePolicy.resolve(
        profile = DexProfile.TV_10FT,
        deviceTier = DeviceTier.LOW,
        isLowRamDevice = false,
        prefersReducedMotion = false,
        supportsRenderEffect = false,
    )
}

/**
 * Resolves a panel background respecting Grafeno ST visual identity while disabling
 * expensive realtime GPU blur and unnecessary alpha overdraw on low-end hardware.
 */
@Composable
fun dexGlassSurfaceColor(
    tokens: AppDesignTokens,
    elevated: Boolean = false,
    budget: DexPerformanceBudget = LocalDexBudget.current,
): Color {
    val base = if (elevated) tokens.colors.surfaceElevated else tokens.colors.surface
    return when {
        budget.allowOpticalBlur && budget.allowTransparency -> base
        budget.allowTransparency -> {
            val fallbackBg = if (elevated) tokens.colors.surfaceContainerHigh else tokens.colors.bgMid
            fallbackBg.copy(alpha = budget.surfaceAlphaFallback)
        }
        else -> {
            val opaqueBg = if (elevated) tokens.colors.surfaceContainerHigh else tokens.colors.bgMid
            opaqueBg.copy(alpha = 1f)
        }
    }
}

/**
 * Returns calibrated elevation only when hardware budget allows shadows.
 */
fun dexShadowElevation(
    requested: Dp,
    budget: DexPerformanceBudget,
): Dp = if (budget.allowShadows) requested else 0.dp
