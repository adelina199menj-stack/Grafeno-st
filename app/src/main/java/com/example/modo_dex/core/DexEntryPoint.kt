package com.example.modo_dex.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.device.DevicePerformance
import com.example.core.device.rememberPrefersReducedMotion
import com.example.modo_dex.performance.DexPerformancePolicy
import com.example.modo_dex.performance.LocalDexBudget
import com.example.modo_dex.platform.DexEnvironmentDetector
import com.example.modo_dex.platform.PlatformCapabilities
import com.example.modo_dex.platform.rememberPlatformEnvironment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Single public facade exposed by `com.example.modo_dex` to the host app (`MainActivity` & `SettingsScreen`).
 * Keeps all vertical screens decoupled from Modo DEX internals.
 */
object DexEntryPoint {
    @Composable
    fun rememberRuntimeSnapshot(
        store: DexPreferencesStore,
        presentation: DexPresentationContext = DexPresentationContext(),
        currentCommittedMode: DexSessionMode = DexSessionMode.MobilePortrait,
    ): DexRuntimeSnapshot {
        val configState = store.configFlow.collectAsStateWithLifecycle(initialValue = DexModeConfig())
        val env = rememberPlatformEnvironment()
        val sessionMode = remember(configState.value, env, presentation, currentCommittedMode) {
            DexModeResolver.resolve(
                config = configState.value,
                env = env,
                presentation = presentation,
                currentCommittedMode = currentCommittedMode,
            )
        }
        return remember(configState.value, env, sessionMode) {
            DexRuntimeSnapshot(
                config = configState.value,
                environment = env,
                sessionMode = sessionMode,
            )
        }
    }

    fun buildSettingsActions(
        store: DexPreferencesStore,
        scope: CoroutineScope,
    ): DexSettingsActions = DexSettingsActions(
        onUpdateManualPolicy = { policy -> scope.launch { store.updateManualPolicy(policy) } },
        onUpdateAutoDetectTv = { enabled -> scope.launch { store.updateAutoDetectTv(enabled) } },
        onUpdateAutoDetectDex = { enabled -> scope.launch { store.updateAutoDetectDex(enabled) } },
        onUpdateLandscapePolicy = { policy -> scope.launch { store.updateLandscapePolicy(policy) } },
        onUpdateOrientationPolicy = { policy -> scope.launch { store.updateOrientationPolicy(policy) } },
        onUpdateProfileOverride = { override -> scope.launch { store.updateProfileOverride(override) } },
        onUpdateShowVirtualKeyboard = { show -> scope.launch { store.updateShowVirtualKeyboard(show) } },
        onResetDefaults = { scope.launch { store.resetDefaults() } },
    )

    @Composable
    fun ProvideBudget(
        snapshot: DexRuntimeSnapshot,
        content: @Composable () -> Unit,
    ) {
        val context = LocalContext.current
        val deviceProfile = remember(context) { DevicePerformance.profile(context) }
        val prefersReducedMotion = rememberPrefersReducedMotion()
        val isPlayerPriority by com.example.core.runtime.RuntimeExecutionCoordinator
            .isPlayerPriorityActive
            .collectAsStateWithLifecycle()
        val activeProfile = snapshot.activeProfile ?: DexProfile.TV_10FT

        // Quantize volatile RAM and VRR refresh rate into discrete buckets so minor ticks
        // never invalidate the entire DexShell Compose subtree.
        val ramPressureBucket = when {
            snapshot.environment.availableRamBytes <= 0L -> 0
            snapshot.environment.availableRamBytes <= 350L * 1024L * 1024L -> 1
            else -> 2
        }
        val refreshRateBucket = if (snapshot.environment.refreshRateHz >= 90f) 1 else 0

        val budget = remember(
            activeProfile,
            deviceProfile.tier,
            snapshot.environment.isLowRamDevice,
            snapshot.environment.supportsRenderEffect,
            ramPressureBucket,
            snapshot.environment.memoryClassMb,
            refreshRateBucket,
            prefersReducedMotion,
            isPlayerPriority,
        ) {
            val base = DexPerformancePolicy.resolve(
                profile = activeProfile,
                deviceTier = deviceProfile.tier,
                environment = snapshot.environment,
                prefersReducedMotion = prefersReducedMotion,
            )
            if (isPlayerPriority) {
                base.copy(
                    allowOpticalBlur = false,
                    allowInfiniteDecorativeMotion = false,
                    allowShadows = false,
                )
            } else {
                base
            }
        }

        androidx.compose.runtime.LaunchedEffect(budget, deviceProfile) {
            val isConstrained = budget.tier == com.example.modo_dex.performance.DexPerformanceTier.TV_LOW
            com.example.core.runtime.RuntimeExecutionCoordinator.updatePlaybackMediaBudget(
                com.example.core.runtime.PlaybackMediaBudget(
                    exoMinBufferMs = budget.exoMinBufferMs,
                    exoMaxBufferMs = budget.exoMaxBufferMs,
                    exoBufferForPlaybackMs = budget.exoBufferForPlaybackMs,
                    exoBufferForPlaybackAfterRebufferMs = budget.exoBufferForPlaybackAfterRebufferMs,
                    exoTargetBufferBytes = if (isConstrained) {
                        minOf(deviceProfile.exoTargetBufferBytes, 16 * 1024 * 1024)
                    } else {
                        deviceProfile.exoTargetBufferBytes
                    },
                    exoBackBufferMs = deviceProfile.exoBackBufferMs,
                    maxVideoWidthPx = budget.maxVideoWidthPx,
                    maxVideoHeightPx = budget.maxVideoHeightPx,
                    isConstrained = isConstrained,
                ),
            )
        }

        CompositionLocalProvider(LocalDexBudget provides budget) {
            content()
        }
    }

    fun capabilitiesFor(snapshot: DexRuntimeSnapshot): PlatformCapabilities =
        PlatformCapabilities.forProfile(
            profile = snapshot.activeProfile ?: DexProfile.DEX_DESKTOP,
            hasHardwareKeyboard = snapshot.environment.hasHardwareKeyboard,
        )

    fun detectCurrentEnvironment(context: android.content.Context): PlatformEnvironment =
        DexEnvironmentDetector.detect(context)
}
