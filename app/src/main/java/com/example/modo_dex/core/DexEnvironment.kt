package com.example.modo_dex.core

/**
 * Distinct presentation profile resolved for the active window.
 * TV (10ft), DeX/Desktop, and compact landscape maintain strictly separate ergonomics.
 */
enum class DexProfile(val displayName: String, val shortDescription: String) {
    /** Living-room TV / Android TV / Google TV with overscan safe margins and D-pad priority. */
    TV_10FT("TV", "Interfaz a distancia con márgenes seguros y control remoto."),

    /** Samsung DeX, desktop windowing, or large external monitor with mouse + keyboard priority. */
    DEX_DESKTOP("DeX / Escritorio", "Distribución amplia para ventanas, ratón y teclado."),

    /** Phone/small tablet rotated into landscape (compact height, direct player priority). */
    LANDSCAPE_COMPACT("Horizontal compacto", "Aprovechamiento óptimo para pantallas compactas horizontales."),
}

/**
 * Snapshot of the physical device and real window environment reported by the platform detector.
 */
data class PlatformEnvironment(
    val isTelevision: Boolean,
    val isDeskMode: Boolean,
    val isLandscape: Boolean,
    val widthDp: Int,
    val heightDp: Int,
    val smallestScreenWidthDp: Int,
    val hasTouchscreen: Boolean,
    val hasHardwareKeyboard: Boolean,
    val hasDpadNavigation: Boolean,
    val hasMousePointer: Boolean,
    val densityDpi: Int = 0,
    val isLowRamDevice: Boolean = false,
    val hasExternalDisplay: Boolean = false,
    val isInMultiWindowMode: Boolean = false,
    val refreshRateHz: Float = 60f,
    val totalRamBytes: Long = 0L,
    val availableRamBytes: Long = 0L,
    val memoryClassMb: Int = 0,
    val cpuCores: Int = 4,
    val supportsRenderEffect: Boolean = false,
) {
    /** True visual aspect ratio from real window dimensions (width / height). */
    val aspectRatio: Float
        get() = if (heightDp > 0) widthDp.toFloat() / heightDp.toFloat() else 1f

    /** True when the active window is physically wider than tall. */
    val isWideWindow: Boolean
        get() = widthDp > heightDp && widthDp >= 480

    /** True when the device is a handheld phone (not TV, not DeX, smallest width < 600dp). */
    val isHandheldPhone: Boolean
        get() = !isTelevision && !isDeskMode && smallestScreenWidthDp < 600

    /** True when the OS desktop/TV/multi-window manager owns screen orientation. */
    val isOrientationManagedBySystem: Boolean
        get() = isTelevision || isDeskMode || isInMultiWindowMode

    /** True when height is tight (typical rotated phone in landscape). */
    val isCompactHeight: Boolean
        get() = heightDp in 1..499

    /** Friendly window format string for status display. */
    val aspectRatioLabel: String
        get() = when {
            aspectRatio >= 2.0f -> "Ultra panorámica"
            aspectRatio >= 1.55f -> "Panorámica (16:9)"
            aspectRatio >= 1.2f -> "Horizontal estándar"
            aspectRatio >= 0.85f -> "Cuadrada"
            else -> "Vertical"
        }
}

/**
 * Resolved session decision for whether Modo DEX is active and which profile applies.
 */
sealed interface DexSessionMode {
    val isActive: Boolean

    data object MobilePortrait : DexSessionMode {
        override val isActive: Boolean = false
    }

    data class Active(
        val profile: DexProfile,
        val reason: DexActivationReason,
    ) : DexSessionMode {
        override val isActive: Boolean = true
    }
}

enum class DexActivationReason(val label: String) {
    MANUAL_OVERRIDE("Activado manualmente"),
    AUTO_TV("Televisor detectado automáticamente"),
    AUTO_DEX("Modo escritorio / DeX detectado"),
    AUTO_LANDSCAPE("Adaptación por orientación horizontal"),
}

/**
 * Independent playback presentation state reported by the host shell.
 * Kept strictly distinct from [PlatformEnvironment] (physical device/window) and screen
 * orientation so fullscreen video playback or PiP never triggers involuntary Modo DEX / TV switches.
 */
data class DexPresentationContext(
    val isPlayerActive: Boolean = false,
    val isPlayerFullscreen: Boolean = false,
    val isInPipMode: Boolean = false,
    val playerOwnsOrientation: Boolean = false,
) {
    /**
     * True whenever plain landscape orientation changes must preserve the current shell
     * instead of automatically toggling between Mobile and Modo DEX.
     * Explicit manual policies and real TV/DeX hardware detection remain unaffected.
     */
    val suppressesAutoLandscape: Boolean
        get() = isPlayerActive || isPlayerFullscreen || isInPipMode || playerOwnsOrientation
}
