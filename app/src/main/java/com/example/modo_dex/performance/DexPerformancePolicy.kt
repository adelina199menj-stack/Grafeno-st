package com.example.modo_dex.performance

import com.example.core.device.DeviceTier
import com.example.modo_dex.core.DexProfile
import com.example.modo_dex.core.PlatformEnvironment

/**
 * Autonomous hardware performance tier tailored for TV / DeX / compact landscape runtime budgets.
 */
enum class DexPerformanceTier(val displayName: String, val summary: String) {
    TV_LOW(
        displayName = "Ligero (optimizado)",
        summary = "Sin blur ni sombras pesadas, decodificación ligera para memoria limitada.",
    ),
    TV_STANDARD(
        displayName = "TV equilibrado",
        summary = "Fluidez constante con animaciones moderadas y transparencias controladas.",
    ),
    DESKTOP_STANDARD(
        displayName = "Equilibrado",
        summary = "Buena calidad visual con efectos optimizados para pantallas amplias.",
    ),
    DESKTOP_HIGH(
        displayName = "Alto rendimiento",
        summary = "Máxima fidelidad visual, sombras y transiciones suaves.",
    ),
}

/**
 * Immutable rendering, animation, image, and playback budget derived strictly from
 * real detectable device capabilities and the active environment profile.
 */
data class DexPerformanceBudget(
    val tier: DexPerformanceTier,
    val allowOpticalBlur: Boolean,
    val allowTransparency: Boolean,
    val allowShadows: Boolean,
    val allowFocusScaleAnimation: Boolean,
    val animationDurationMs: Int,
    val allowInfiniteDecorativeMotion: Boolean,
    val coilCrossfadeMs: Int,
    val coilAllowRgb565: Boolean,
    val imageDecodeScale: Float,
    val maxVideoWidthPx: Int?,
    val maxVideoHeightPx: Int?,
    val exoMinBufferMs: Int,
    val exoMaxBufferMs: Int,
    val exoBufferForPlaybackMs: Int,
    val exoBufferForPlaybackAfterRebufferMs: Int,
    val dpadSeekDebounceMs: Long,
    val surfaceAlphaFallback: Float,
)

/**
 * Autonomous policy mapping real device telemetry + active environment profile into
 * deterministic rendering and media budgets without exposing technical toggles to users.
 */
object DexPerformancePolicy {
    private const val MB = 1024L * 1024L
    private const val LOW_AVAILABLE_RAM_BYTES = 350L * MB
    private const val HIGH_REFRESH_RATE_HZ = 90f

    fun resolve(
        profile: DexProfile,
        deviceTier: DeviceTier,
        isLowRamDevice: Boolean,
        prefersReducedMotion: Boolean,
        supportsRenderEffect: Boolean = true,
        availableRamBytes: Long = 0L,
        memoryClassMb: Int = 0,
        refreshRateHz: Float = 60f,
    ): DexPerformanceBudget {
        val underMemoryPressure = availableRamBytes in 1L..LOW_AVAILABLE_RAM_BYTES
        val lowHeap = memoryClassMb in 1..192
        val constrained = isLowRamDevice || deviceTier == DeviceTier.LOW || lowHeap || underMemoryPressure

        val perfTier = when (profile) {
            DexProfile.TV_10FT -> if (constrained) {
                DexPerformanceTier.TV_LOW
            } else {
                DexPerformanceTier.TV_STANDARD
            }

            DexProfile.LANDSCAPE_COMPACT -> when {
                constrained -> DexPerformanceTier.TV_LOW
                deviceTier == DeviceTier.HIGH && !underMemoryPressure -> DexPerformanceTier.DESKTOP_HIGH
                else -> DexPerformanceTier.DESKTOP_STANDARD
            }

            DexProfile.DEX_DESKTOP -> when {
                constrained -> DexPerformanceTier.TV_LOW
                deviceTier == DeviceTier.HIGH && !underMemoryPressure -> DexPerformanceTier.DESKTOP_HIGH
                else -> DexPerformanceTier.DESKTOP_STANDARD
            }
        }

        val allowBlurByHardware = supportsRenderEffect && when (perfTier) {
            DexPerformanceTier.TV_LOW,
            DexPerformanceTier.TV_STANDARD,
            -> false

            DexPerformanceTier.DESKTOP_STANDARD -> profile == DexProfile.DEX_DESKTOP && !underMemoryPressure
            DexPerformanceTier.DESKTOP_HIGH -> true
        }

        val allowTransparency = perfTier != DexPerformanceTier.TV_LOW
        val allowShadows = perfTier == DexPerformanceTier.DESKTOP_HIGH ||
            (perfTier == DexPerformanceTier.DESKTOP_STANDARD && profile == DexProfile.DEX_DESKTOP)

        val disableMotion = prefersReducedMotion || perfTier == DexPerformanceTier.TV_LOW
        val animDuration = when {
            disableMotion -> 0
            perfTier == DexPerformanceTier.TV_STANDARD -> 150
            refreshRateHz >= HIGH_REFRESH_RATE_HZ && perfTier == DexPerformanceTier.DESKTOP_HIGH -> 180
            else -> 165
        }

        return when (perfTier) {
            DexPerformanceTier.TV_LOW -> DexPerformanceBudget(
                tier = perfTier,
                allowOpticalBlur = false,
                allowTransparency = false,
                allowShadows = false,
                allowFocusScaleAnimation = false,
                animationDurationMs = 0,
                allowInfiniteDecorativeMotion = false,
                coilCrossfadeMs = 0,
                coilAllowRgb565 = true,
                imageDecodeScale = 0.72f,
                maxVideoWidthPx = 1280,
                maxVideoHeightPx = 720,
                exoMinBufferMs = 15_000,
                exoMaxBufferMs = 30_000,
                exoBufferForPlaybackMs = 2_000,
                exoBufferForPlaybackAfterRebufferMs = 4_000,
                dpadSeekDebounceMs = 300L,
                surfaceAlphaFallback = 0.98f,
            )

            DexPerformanceTier.TV_STANDARD -> DexPerformanceBudget(
                tier = perfTier,
                allowOpticalBlur = false,
                allowTransparency = allowTransparency,
                allowShadows = false,
                allowFocusScaleAnimation = !prefersReducedMotion,
                animationDurationMs = animDuration,
                allowInfiniteDecorativeMotion = false,
                coilCrossfadeMs = if (prefersReducedMotion) 0 else 100,
                coilAllowRgb565 = true,
                imageDecodeScale = 0.85f,
                maxVideoWidthPx = if (isLowRamDevice) 1280 else null,
                maxVideoHeightPx = if (isLowRamDevice) 720 else null,
                exoMinBufferMs = 20_000,
                exoMaxBufferMs = 45_000,
                exoBufferForPlaybackMs = 2_500,
                exoBufferForPlaybackAfterRebufferMs = 4_500,
                dpadSeekDebounceMs = 300L,
                surfaceAlphaFallback = 0.92f,
            )

            DexPerformanceTier.DESKTOP_STANDARD -> DexPerformanceBudget(
                tier = perfTier,
                allowOpticalBlur = allowBlurByHardware,
                allowTransparency = allowTransparency,
                allowShadows = allowShadows,
                allowFocusScaleAnimation = !prefersReducedMotion,
                animationDurationMs = animDuration,
                allowInfiniteDecorativeMotion = !prefersReducedMotion && profile == DexProfile.DEX_DESKTOP,
                coilCrossfadeMs = if (prefersReducedMotion) 0 else 130,
                coilAllowRgb565 = profile == DexProfile.LANDSCAPE_COMPACT,
                imageDecodeScale = if (profile == DexProfile.LANDSCAPE_COMPACT) 0.9f else 1.0f,
                maxVideoWidthPx = null,
                maxVideoHeightPx = null,
                exoMinBufferMs = 25_000,
                exoMaxBufferMs = 50_000,
                exoBufferForPlaybackMs = 2_500,
                exoBufferForPlaybackAfterRebufferMs = 5_000,
                dpadSeekDebounceMs = 300L,
                surfaceAlphaFallback = 0.89f,
            )

            DexPerformanceTier.DESKTOP_HIGH -> DexPerformanceBudget(
                tier = perfTier,
                allowOpticalBlur = allowBlurByHardware,
                allowTransparency = true,
                allowShadows = true,
                allowFocusScaleAnimation = !prefersReducedMotion,
                animationDurationMs = animDuration,
                allowInfiniteDecorativeMotion = !prefersReducedMotion,
                coilCrossfadeMs = if (prefersReducedMotion) 0 else 170,
                coilAllowRgb565 = false,
                imageDecodeScale = 1.0f,
                maxVideoWidthPx = null,
                maxVideoHeightPx = null,
                exoMinBufferMs = 30_000,
                exoMaxBufferMs = 65_000,
                exoBufferForPlaybackMs = 2_500,
                exoBufferForPlaybackAfterRebufferMs = 5_000,
                dpadSeekDebounceMs = 300L,
                surfaceAlphaFallback = 0.86f,
            )
        }
    }

    /**
     * Convenience overload consuming a detected [PlatformEnvironment] directly.
     */
    fun resolve(
        profile: DexProfile,
        deviceTier: DeviceTier,
        environment: PlatformEnvironment,
        prefersReducedMotion: Boolean,
    ): DexPerformanceBudget = resolve(
        profile = profile,
        deviceTier = deviceTier,
        isLowRamDevice = environment.isLowRamDevice,
        prefersReducedMotion = prefersReducedMotion,
        supportsRenderEffect = environment.supportsRenderEffect,
        availableRamBytes = environment.availableRamBytes,
        memoryClassMb = environment.memoryClassMb,
        refreshRateHz = environment.refreshRateHz,
    )
}
