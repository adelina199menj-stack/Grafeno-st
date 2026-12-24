package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Dynamic semantic color facade backed by the active [AppDesignTokens].
 * Reading any property inside a Composable automatically adapts to the active
 * visual style (Glassmorphism, Neobrutalismo, Material Design 3, Holographic UI,
 * Obsidian UI), accent palette, and luminance mode (Light, Dark, System) with
 * verified contrast.
 */
object KoriPalette {
    val TextPrimary: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.textPrimary

    val TextSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.textSecondary

    val TextMuted: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.textMuted

    val DividerSubtle: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.dividerSubtle

    val FloatingGlassTint: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.floatingGlassTint

    val FloatingGlassChipBg: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.floatingGlassChipBg

    val FloatingGlassBorderTop: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.floatingGlassBorderTop

    val FloatingGlassBorderBottom: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.floatingGlassBorderBottom

    val BadgeCyan: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.badgeCyan

    val BadgePurple: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.badgePurple

    val BadgeAmber: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.badgeAmber

    val BadgeBlue: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.badgeBlue

    val BadgeEmerald: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.badgeEmerald

    val BadgeViolet: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.badgeViolet

    val BadgeTeal: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.badgeTeal

    val ErrorRed: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.errorRed

    val OnError: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.onError

    /** Elevated fill for pills/buttons floating over media artwork, tuned per style & mode. */
    val MediaOverlaySurface: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.mediaOverlaySurface

    /** Slightly lighter fill for secondary media controls. */
    val MediaOverlaySurfaceSubtle: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.mediaOverlaySurfaceSubtle

    /** Rim border for controls floating over artwork across all 5 styles. */
    val MediaOverlayBorder: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.mediaOverlayBorder

    /** Dimming wash over episode/video thumbnails behind a play indicator. */
    val MediaPlayScrim: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.mediaPlayScrim

    /** Contrast-verified accent ink safe for text and icons on plain surfaces across all palettes. */
    val AccentText: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.accentText

    /** Contrast-verified foreground color safe on top of activePillBg containers across all palettes. */
    val OnActivePill: Color
        @Composable @ReadOnlyComposable get() = LocalAppDesign.current.colors.onActivePill
}
