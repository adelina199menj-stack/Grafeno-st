package com.example.modo_dex.core

import kotlinx.serialization.Serializable

/**
 * Manual activation override for Modo DEX.
 * - [AUTO]: Evaluate TV, DeX/Desktop, and landscape policies automatically.
 * - [FORCE_ON]: Always activate Modo DEX (and request landscape on handheld devices if allowed).
 * - [FORCE_OFF]: Always keep the standard mobile portrait interface.
 */
@Serializable
enum class DexManualPolicy(val label: String, val description: String) {
    AUTO("Automático", "Detecta TV, DeX u orientación horizontal según tu entorno."),
    FORCE_ON("Siempre activo", "Mantiene Modo DEX activo y gira a horizontal en móviles."),
    FORCE_OFF("Desactivado", "Mantiene siempre la experiencia móvil vertical."),
}

/**
 * Controls when plain landscape orientation (non-TV, non-DeX) activates Modo DEX.
 */
@Serializable
enum class DexLandscapePolicy(val label: String, val description: String) {
    NEVER("Nunca", "No cambiar automáticamente al girar el móvil o tablet."),
    TABLETS_ONLY("Solo tablets (≥ 600 dp)", "Activa al usar pantallas anchas en horizontal."),
    ALWAYS_LANDSCAPE("Siempre en horizontal", "Activa en cualquier dispositivo al estar en horizontal."),
}

/**
 * Preferred orientation behavior when Modo DEX is activated on a handheld device.
 * On Android TV, Samsung DeX, and free-form/multi-window environments the OS always
 * owns window orientation and this setting is safely bypassed.
 */
@Serializable
enum class DexOrientationPolicy(val label: String, val description: String) {
    AUTO_LANDSCAPE("Horizontal automática", "Cambia a horizontal al activar y restaura al salir."),
    FOLLOW_SYSTEM("Según el sistema", "Respeta la orientación física o bloqueo del dispositivo."),
}

/**
 * Environment presentation profile selection when Modo DEX is active.
 * Users can leave [AUTO] so the system chooses the exact profile for the real screen.
 */
@Serializable
enum class DexProfileOverride(val label: String, val description: String) {
    AUTO("Automático", "Elige TV, Escritorio o Horizontal compacto según el dispositivo."),
    TV_10FT("TV", "Diseño a distancia, márgenes overscan y foco D-pad amplio."),
    DEX_DESKTOP("DeX / Escritorio", "Mayor densidad útil, hover de ratón y ventanas redimensionables."),
    LANDSCAPE_COMPACT("Horizontal compacto", "Optimizado para teléfonos en horizontal y reproductor directo."),
}

/**
 * Legacy enum retained solely for decoding old preference values without crashing.
 * Performance and visual effects are now governed autonomously by [DexPerformancePolicy].
 */
@Serializable
enum class DexEffectsMode(val label: String, val description: String) {
    AUTO("Automático según hardware", "Ajustado automáticamente por el perfil de rendimiento."),
    PERFORMANCE("Rendimiento (sin blur)", "Prioriza fluidez constante con superficies opacas."),
    STANDARD("Estándar", "Mantiene transparencias y transiciones según el estilo visual."),
}

/**
 * Immutable user configuration for Modo DEX.
 * Stored device-locally (`dex_mode_preferences`) so phones, tablets, DeX docks,
 * and TVs preserve independent configurations without cloud sync conflicts.
 */
@Serializable
data class DexModeConfig(
    val manualPolicy: DexManualPolicy = DexManualPolicy.AUTO,
    val autoDetectTv: Boolean = true,
    val autoDetectDex: Boolean = true,
    val landscapePolicy: DexLandscapePolicy = DexLandscapePolicy.ALWAYS_LANDSCAPE,
    val orientationPolicy: DexOrientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
    val profileOverride: DexProfileOverride = DexProfileOverride.AUTO,
    val showVirtualSearchKeyboard: Boolean = true,
) {
    val isManuallyEnabled: Boolean
        get() = manualPolicy == DexManualPolicy.FORCE_ON

    val isManuallyDisabled: Boolean
        get() = manualPolicy == DexManualPolicy.FORCE_OFF
}
