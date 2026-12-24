package com.example.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

enum class AppVisualStyle(
    val id: String,
    val displayName: String,
    val shortTagline: String,
    val technicalSummary: String,
    val traitChips: List<String>,
) {
    GLASSMORPHISM(
        id = "glassmorphism",
        displayName = "Glassmorphism",
        shortTagline = "Superficies translúcidas con desenfoque óptico y borde especular",
        technicalSummary = "Capas de cristal con gradiente ambiental, reflejos de borde y física de resortes amortiguados.",
        traitChips = listOf("Cristal", "Blur óptico", "Especular"),
    ),
    NEOBRUTALISM(
        id = "neobrutalismo",
        displayName = "Neobrutalismo",
        shortTagline = "Bordes gruesos, sombras rígidas desplazadas y alto contraste",
        technicalSummary = "Geometría angular plana, bloques de sombra dura sin difuminado y presión mecánica instantánea.",
        traitChips = listOf("Borde grueso", "Sombra dura", "Angular"),
    ),
    MATERIAL_3(
        id = "material3",
        displayName = "Material Design 3",
        shortTagline = "Elevación tonal limpia, radios expresivos y resortes naturales",
        technicalSummary = "Jerarquía por capas de tono, movimiento basado en continuidad y lectura equilibrada.",
        traitChips = listOf("Tonal", "Continuo", "Expresivo"),
    ),
    HOLOGRAPHIC(
        id = "holographic",
        displayName = "Holographic UI",
        shortTagline = "Superficies iridiscentes, refracción cromática y profundidad espacial",
        technicalSummary = "Foil óptico de bajo coste con bordes iridiscentes, brillo diagonal discreto y física controlada.",
        traitChips = listOf("Iridiscente", "Refracción", "Espacial"),
    ),
    OBSIDIAN(
        id = "obsidian",
        displayName = "Obsidian UI",
        shortTagline = "Obsidiana pulida, grafito mate y perfiles de titanio de precisión",
        technicalSummary = "Jerarquía por materiales oscuros o piedra satinada, bordes metálicos finos y movimiento amortiguado sin rebote.",
        traitChips = listOf("Grafito", "Titanio", "Sobrio"),
    );

    companion object {
        fun fromId(raw: String?): AppVisualStyle {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: GLASSMORPHISM
        }
    }
}

enum class ThemeMode(
    val id: String,
    val displayName: String,
    val shortLabel: String,
) {
    SYSTEM(
        id = "system",
        displayName = "Según el sistema",
        shortLabel = "Sistema",
    ),
    LIGHT(
        id = "light",
        displayName = "Modo claro",
        shortLabel = "Claro",
    ),
    DARK(
        id = "dark",
        displayName = "Modo oscuro",
        shortLabel = "Oscuro",
    );

    companion object {
        fun fromId(raw: String?): ThemeMode {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: SYSTEM
        }
    }
}

/**
 * Style-specific accent palette definition. Each [AppVisualStyle] owns its own
 * distinct set of palettes so switching colors never blurs visual identity.
 */
@Immutable
data class StyleAccentPalette(
    val id: String,
    val style: AppVisualStyle,
    val displayName: String,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkSecondary: Color,
    val darkOnSecondary: Color,
    val darkAmbientPrimary: Color,
    val darkAmbientSecondary: Color,
    val darkInfoBannerBg: Color,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightSecondary: Color,
    val lightOnSecondary: Color,
    val lightAmbientPrimary: Color,
    val lightAmbientSecondary: Color,
    val lightInfoBannerBg: Color,
) {
    fun previewPrimary(isDark: Boolean): Color = if (isDark) darkPrimary else lightPrimary
    fun previewSecondary(isDark: Boolean): Color = if (isDark) darkSecondary else lightSecondary
}

@Immutable
data class ThemeSelection(
    val style: AppVisualStyle = AppVisualStyle.GLASSMORPHISM,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val paletteId: String = defaultPaletteIdFor(style),
) {
    /**
     * Resolves the guaranteed valid palette belonging to [style].
     */
    fun resolvedPalette(): StyleAccentPalette = resolvePaletteFor(style, paletteId)

    /**
     * Serializes style, luminance mode, and palette ID into the existing `themePresetId` slot
     * (max 31 chars, safely within Firestore's `<= 40` char rule).
     */
    fun encode(): String {
        val validPalette = resolvedPalette().id
        return "${style.id}:${mode.id}:$validPalette"
    }

    companion object {
        val DEFAULT = ThemeSelection(
            style = AppVisualStyle.GLASSMORPHISM,
            mode = ThemeMode.SYSTEM,
            paletteId = defaultPaletteIdFor(AppVisualStyle.GLASSMORPHISM),
        )

        private val LEGACY_PRESET_IDS = setOf("cristal_artico", "azul_abisal", "obsidiana")

        fun decode(raw: String?): ThemeSelection {
            val clean = raw?.trim()?.lowercase().orEmpty()
            if (clean.isEmpty() || clean in LEGACY_PRESET_IDS) {
                return DEFAULT
            }
            val parts = clean.split(':', limit = 3)
            val style = AppVisualStyle.fromId(parts.getOrNull(0))
            val mode = ThemeMode.fromId(parts.getOrNull(1))
            val palette = resolvePaletteFor(style, parts.getOrNull(2))
            return ThemeSelection(style = style, mode = mode, paletteId = palette.id)
        }
    }
}

@Immutable
data class DesignColorTokens(
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val ambientGlowPrimary: Color,
    val ambientGlowSecondary: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceContainerLow: Color,
    val surfaceContainerHigh: Color,
    val border: Color,
    val borderStrong: Color,
    val specularTop: Color,
    val specularBottom: Color,
    val shadowColor: Color,
    val primaryAccent: Color,
    val onPrimaryAccent: Color,
    val secondaryAccent: Color,
    val onSecondaryAccent: Color,
    val accentText: Color,
    val onActivePill: Color,
    val activePillBg: Color,
    val activePillBorder: Color,
    val infoBannerBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val dividerSubtle: Color,
    val floatingGlassTint: Color,
    val floatingGlassChipBg: Color,
    val floatingGlassBorderTop: Color,
    val floatingGlassBorderBottom: Color,
    val mediaOverlaySurface: Color,
    val mediaOverlaySurfaceSubtle: Color,
    val mediaOverlayBorder: Color,
    val mediaPlayScrim: Color,
    val badgeCyan: Color,
    val badgePurple: Color,
    val badgeAmber: Color,
    val badgeBlue: Color,
    val badgeEmerald: Color,
    val badgeViolet: Color,
    val badgeTeal: Color,
    val errorRed: Color,
    val onError: Color,
    val scrimOverlay: Color,
)

@Immutable
data class DesignShapeTokens(
    val card: CornerBasedShape,
    val cardCompact: CornerBasedShape,
    val panel: CornerBasedShape,
    val sheet: CornerBasedShape,
    val pill: Shape,
    val button: Shape,
    val chip: Shape,
    val input: CornerBasedShape,
    val badge: CornerBasedShape,
    val dock: Shape,
    val dockItem: Shape,
    val dialog: CornerBasedShape,
    val notification: CornerBasedShape,
    val dropdown: CornerBasedShape,
)

@Immutable
data class DesignElevationTokens(
    val borderWidth: Dp,
    val borderWidthSelected: Dp,
    val dividerThickness: Dp,
    val hardShadowOffsetX: Dp,
    val hardShadowOffsetY: Dp,
    val buttonShadowOffset: Dp,
    val pillShadowOffset: Dp,
    val dockShadowElevation: Dp,
    val cardShadowElevation: Dp,
    val overlayShadowElevation: Dp,
    val opticalBlurRadius: Dp,
    val useOpticalBlur: Boolean,
    val useHardShadow: Boolean,
    val useSpecularBorder: Boolean,
    val useAmbientMesh: Boolean,
    val useIridescentBorder: Boolean = false,
    val useMetallicMaterial: Boolean = false,
)

@Immutable
data class DesignMotionTokens(
    val reducedMotion: Boolean,
    val useRipple: Boolean,
    val pressScale: Float,
    val pressDurationMs: Int,
    val overlayDurationMs: Int,
    val spatialFastSpec: FiniteAnimationSpec<Float>,
    val spatialDefaultDpSpec: FiniteAnimationSpec<Dp>,
    val colorEffectSpec: AnimationSpec<Color>,
    val fadeEffectSpec: FiniteAnimationSpec<Float>,
    val indicatorLeadSpec: FiniteAnimationSpec<Float>,
    val indicatorTrailSpec: FiniteAnimationSpec<Float>,
    val iconBounceSpec: FiniteAnimationSpec<Float>,
    val chromeVisibilitySpec: FiniteAnimationSpec<Float>,
)

enum class DockLayoutMode {
    FLOATING_CAPSULE,
    DOCKED_FLUSH,
    M3_NAV_BAR,
    FLOATING_ISLANDS,
    FLAT_HAIRLINE,
}

enum class NotificationLayoutMode {
    TOP_ISLAND,
    TILTED_STICKER,
    BOTTOM_SNACKBAR,
    SIDE_PANEL,
    TOP_BANNER,
}

enum class HeroLayoutMode {
    LAYERED_CARD,
    BLOCK_POSTER,
    ASYMMETRIC_EXPRESSIVE,
    CHAMFERED_FRAME,
    FULL_BLEED_EDITORIAL,
}

@Immutable
data class DesignSpacingTokens(
    val screenHorizontal: Dp,
    val screenVertical: Dp,
    val sectionGap: Dp,
    val cardGap: Dp,
    val cardPadding: Dp,
    val cardCompactPadding: Dp,
    val panelPadding: Dp,
    val listRowHorizontal: Dp,
    val listRowVertical: Dp,
    val topBarHeight: Dp,
    val densityScale: Float,
)

@Immutable
data class DesignLayoutTokens(
    val dockMode: DockLayoutMode,
    val notificationMode: NotificationLayoutMode,
    val heroMode: HeroLayoutMode,
    val heroCornerShape: CornerBasedShape,
    val dockHeight: Dp,
    val showContinueFab: Boolean,
    val showEditorialDividers: Boolean,
    val notificationTiltDegrees: Float,
)

@Immutable
data class DesignLightingTokens(
    val noBlurSurfaceAlphaDark: Float,
    val noBlurSurfaceAlphaLight: Float,
    val sheenIntensity: Float,
    val iridescentStrength: Float,
    val metallicHighlightStrength: Float,
    val ambientGlowIntensity: Float,
)

@Immutable
data class AppDesignTokens(
    val selection: ThemeSelection,
    val palette: StyleAccentPalette,
    val isDark: Boolean,
    val reducedMotion: Boolean,
    val colors: DesignColorTokens,
    val shapes: DesignShapeTokens,
    val elevation: DesignElevationTokens,
    val motion: DesignMotionTokens,
    val typography: Typography,
    val spacing: DesignSpacingTokens,
    val layout: DesignLayoutTokens,
    val lighting: DesignLightingTokens,
) {
    val style: AppVisualStyle get() = selection.style
    val mode: ThemeMode get() = selection.mode

    // Compatibility accessors consumed across existing screens
    val id: String get() = selection.encode()
    val displayName: String get() = style.displayName
    val bgTop: Color get() = colors.bgTop
    val bgMid: Color get() = colors.bgMid
    val bgBottom: Color get() = colors.bgBottom
    val ambientGlow: Color get() = colors.ambientGlowPrimary
    val glassSurface: Color get() = colors.surface
    val glassSurfaceElevated: Color get() = colors.surfaceElevated
    val glassBorder: Color get() = colors.border
    val primaryAccent: Color get() = colors.primaryAccent
    val onPrimaryAccent: Color get() = colors.onPrimaryAccent
    val activePillBg: Color get() = colors.activePillBg
    val infoBannerBg: Color get() = colors.infoBannerBg

    val resolvedModeLabel: String
        get() = when (mode) {
            ThemeMode.SYSTEM -> "Sistema (${if (isDark) "Oscuro" else "Claro"})"
            ThemeMode.LIGHT -> "Claro"
            ThemeMode.DARK -> "Oscuro"
        }
}

/**
 * Style-specific motion physics.
 * When [reducedMotion] is true, all spatial displacement, bounce, and press scale
 * are replaced with instant/discrete transitions to honor Android accessibility settings.
 */
fun motionTokensForStyle(
    style: AppVisualStyle,
    reducedMotion: Boolean = false,
): DesignMotionTokens {
    if (reducedMotion) {
        return DesignMotionTokens(
            reducedMotion = true,
            useRipple = style != AppVisualStyle.NEOBRUTALISM,
            pressScale = 1.0f,
            pressDurationMs = 0,
            overlayDurationMs = 110,
            spatialFastSpec = snap(),
            spatialDefaultDpSpec = snap(),
            colorEffectSpec = tween(durationMillis = 90),
            fadeEffectSpec = tween(durationMillis = 110),
            indicatorLeadSpec = snap(),
            indicatorTrailSpec = snap(),
            iconBounceSpec = snap(),
            chromeVisibilitySpec = snap(),
        )
    }
    return when (style) {
        // Glassmorphism: smooth, damped optical float with liquid dual-spring stretch
        AppVisualStyle.GLASSMORPHISM -> DesignMotionTokens(
            reducedMotion = false,
            useRipple = true,
            pressScale = 0.972f,
            pressDurationMs = 160,
            overlayDurationMs = 240,
            spatialFastSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
            spatialDefaultDpSpec = spring(dampingRatio = 0.82f, stiffness = 320f),
            colorEffectSpec = tween(durationMillis = 220, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
            fadeEffectSpec = tween(durationMillis = 220, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
            indicatorLeadSpec = spring(dampingRatio = 0.74f, stiffness = 620f),
            indicatorTrailSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
            iconBounceSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
            chromeVisibilitySpec = spring(dampingRatio = 0.86f, stiffness = 340f),
        )

        // Neobrutalism: crisp, direct mechanical snap — zero bounce or stretch
        AppVisualStyle.NEOBRUTALISM -> DesignMotionTokens(
            reducedMotion = false,
            useRipple = false,
            pressScale = 1.0f,
            pressDurationMs = 65,
            overlayDurationMs = 120,
            spatialFastSpec = tween(durationMillis = 65, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            spatialDefaultDpSpec = tween(durationMillis = 70, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            colorEffectSpec = tween(durationMillis = 65),
            fadeEffectSpec = tween(durationMillis = 95),
            indicatorLeadSpec = tween(durationMillis = 75, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            indicatorTrailSpec = tween(durationMillis = 75, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            iconBounceSpec = snap(),
            chromeVisibilitySpec = tween(durationMillis = 120, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
        )

        // Material Design 3: soft natural continuity with gentle dual-spring glide
        AppVisualStyle.MATERIAL_3 -> DesignMotionTokens(
            reducedMotion = false,
            useRipple = true,
            pressScale = 0.985f,
            pressDurationMs = 140,
            overlayDurationMs = 220,
            spatialFastSpec = spring(dampingRatio = 0.68f, stiffness = 680f),
            spatialDefaultDpSpec = spring(dampingRatio = 0.82f, stiffness = 400f),
            colorEffectSpec = spring(dampingRatio = 1.0f, stiffness = 1200f),
            fadeEffectSpec = tween(durationMillis = 200, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            indicatorLeadSpec = spring(dampingRatio = 0.82f, stiffness = 560f),
            indicatorTrailSpec = spring(dampingRatio = 0.88f, stiffness = 320f),
            iconBounceSpec = spring(dampingRatio = 0.64f, stiffness = 540f),
            chromeVisibilitySpec = spring(dampingRatio = 0.90f, stiffness = 380f),
        )

        // Holographic UI: controlled optical suspension with subtle chromatic follow
        AppVisualStyle.HOLOGRAPHIC -> DesignMotionTokens(
            reducedMotion = false,
            useRipple = true,
            pressScale = 0.978f,
            pressDurationMs = 135,
            overlayDurationMs = 210,
            spatialFastSpec = spring(dampingRatio = 0.84f, stiffness = 460f),
            spatialDefaultDpSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
            colorEffectSpec = tween(durationMillis = 190, easing = CubicBezierEasing(0.18f, 0.95f, 0.30f, 1f)),
            fadeEffectSpec = tween(durationMillis = 195, easing = CubicBezierEasing(0.18f, 0.95f, 0.30f, 1f)),
            indicatorLeadSpec = spring(dampingRatio = 0.82f, stiffness = 580f),
            indicatorTrailSpec = spring(dampingRatio = 0.86f, stiffness = 300f),
            iconBounceSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
            chromeVisibilitySpec = spring(dampingRatio = 0.88f, stiffness = 360f),
        )

        // Obsidian UI: weighted, composed metallic precision with zero excess bounce
        AppVisualStyle.OBSIDIAN -> DesignMotionTokens(
            reducedMotion = false,
            useRipple = true,
            pressScale = 0.988f,
            pressDurationMs = 110,
            overlayDurationMs = 185,
            spatialFastSpec = spring(dampingRatio = 0.94f, stiffness = 520f),
            spatialDefaultDpSpec = spring(dampingRatio = 0.96f, stiffness = 440f),
            colorEffectSpec = tween(durationMillis = 160, easing = CubicBezierEasing(0.22f, 0.90f, 0.30f, 1f)),
            fadeEffectSpec = tween(durationMillis = 175, easing = CubicBezierEasing(0.22f, 0.90f, 0.30f, 1f)),
            indicatorLeadSpec = spring(dampingRatio = 0.96f, stiffness = 640f),
            indicatorTrailSpec = spring(dampingRatio = 0.98f, stiffness = 400f),
            iconBounceSpec = spring(dampingRatio = 0.95f, stiffness = 620f),
            chromeVisibilitySpec = spring(dampingRatio = 0.96f, stiffness = 460f),
        )
    }
}
