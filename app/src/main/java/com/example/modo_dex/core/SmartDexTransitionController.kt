package com.example.modo_dex.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Origin of a Smart DeX environment transition.
 */
enum class SmartDexTrigger {
    /** User explicitly triggered activation/deactivation from Settings or direct toggle. */
    MANUAL_TOGGLE,

    /** Runtime orientation, screen size, DeX, external display, or TV change. */
    AUTO_ENVIRONMENT_CHANGE,
}

/**
 * Immutable descriptor of a single environment switch attempt.
 */
data class SmartDexTransitionRequest(
    val epoch: Long,
    val targetMode: DexSessionMode,
    val trigger: SmartDexTrigger,
    val awaitsOrientationStabilization: Boolean = false,
) {
    val targetIsDex: Boolean get() = targetMode.isActive
    val targetProfile: DexProfile? get() = (targetMode as? DexSessionMode.Active)?.profile
}

/**
 * Explicit lifecycle phases of the Smart DeX transition sequence:
 * Idle -> [AwaitingOrientation] -> Exiting -> Loading -> Entering -> Idle.
 *
 * Separating [AwaitingOrientation] prevents mounting a horizontal shell inside a
 * portrait frame (or vice versa) and eliminates mixed-profile visual glitches.
 */
sealed interface SmartDexTransitionPhase {
    data object Idle : SmartDexTransitionPhase

    data class AwaitingOrientation(val request: SmartDexTransitionRequest) : SmartDexTransitionPhase

    data class Exiting(val request: SmartDexTransitionRequest) : SmartDexTransitionPhase

    data class Loading(val request: SmartDexTransitionRequest) : SmartDexTransitionPhase

    data class Entering(val request: SmartDexTransitionRequest) : SmartDexTransitionPhase

    val activeRequest: SmartDexTransitionRequest?
        get() = when (this) {
            Idle -> null
            is AwaitingOrientation -> request
            is Exiting -> request
            is Loading -> request
            is Entering -> request
        }

    val isTransitioning: Boolean get() = this !is Idle
}

data class SmartDexTransitionState(
    val committedMode: DexSessionMode,
    val phase: SmartDexTransitionPhase = SmartDexTransitionPhase.Idle,
) {
    val isDexShellMounted: Boolean get() = committedMode.isActive
}

/**
 * Pure, deterministic state machine coordinating bidirectional Mobile <-> Compact / DeX / TV transitions.
 *
 * Guarantees:
 * - Cold start commits the detected environment directly with zero intermediate screen.
 * - Rejects concurrent double-triggers while a transition is active.
 * - Coordinates optional orientation stabilization BEFORE swapping shells.
 * - Updates [SmartDexTransitionRequest.targetMode] cleanly when orientation stabilization resolves
 *   a more accurate profile (e.g., portrait -> phone landscape LANDSCAPE_COMPACT).
 * - Defers mid-transition automatic orientation changes until the active transition finishes,
 *   then reconciles cleanly without leaving stale overlays or visual flashes.
 * - Supports safe lifecycle recovery so the overlay can never stay stuck.
 */
class SmartDexTransitionController(
    initialMode: DexSessionMode,
    private val logger: (String) -> Unit = {},
) {
    private var nextEpoch: Long = 1L
    private var latestObservedMode: DexSessionMode = initialMode
    private var pendingAutoReconcile: Boolean = false

    private val _state = MutableStateFlow(SmartDexTransitionState(committedMode = initialMode))
    val state: StateFlow<SmartDexTransitionState> = _state.asStateFlow()

    /**
     * Initiates a manual bidirectional toggle if idle.
     * Returns null when ignored because another transition is already running.
     */
    fun requestManualToggle(
        targetMode: DexSessionMode,
        waitForOrientation: Boolean = false,
    ): SmartDexTransitionRequest? {
        val current = _state.value
        if (current.phase.isTransitioning) {
            logger("ignore_manual_toggle_busy target=$targetMode phase=${current.phase}")
            return null
        }
        if (current.committedMode.isActive == targetMode.isActive) {
            _state.value = current.copy(committedMode = targetMode)
            return null
        }

        val request = SmartDexTransitionRequest(
            epoch = nextEpoch++,
            targetMode = targetMode,
            trigger = SmartDexTrigger.MANUAL_TOGGLE,
            awaitsOrientationStabilization = waitForOrientation,
        )
        pendingAutoReconcile = false
        val initialPhase = if (waitForOrientation) {
            SmartDexTransitionPhase.AwaitingOrientation(request)
        } else {
            SmartDexTransitionPhase.Exiting(request)
        }
        logger(
            "start_transition trigger=MANUAL_TOGGLE epoch=${request.epoch} " +
                "from=${current.committedMode} to=$targetMode waitOrientation=$waitForOrientation",
        )
        _state.value = current.copy(phase = initialPhase)
        return request
    }

    /**
     * Reacts to runtime environment or policy resolution updates.
     * Profile-only updates within the active DeX shell apply silently with no loading overlay.
     */
    fun onEnvironmentChanged(
        latestMode: DexSessionMode,
        waitForOrientation: Boolean = false,
    ): SmartDexTransitionRequest? {
        latestObservedMode = latestMode
        val current = _state.value

        if (current.phase.isTransitioning) {
            val active = current.phase.activeRequest
            if (current.phase is SmartDexTransitionPhase.AwaitingOrientation && active != null) {
                // Keep the stabilized target profile fresh while waiting for rotation to finish.
                if (latestMode.isActive == active.targetIsDex && latestMode != active.targetMode) {
                    val refined = active.copy(targetMode = latestMode)
                    _state.value = current.copy(phase = SmartDexTransitionPhase.AwaitingOrientation(refined))
                }
                return null
            }
            if (active?.trigger == SmartDexTrigger.AUTO_ENVIRONMENT_CHANGE) {
                pendingAutoReconcile = true
            }
            return null
        }

        if (current.committedMode.isActive == latestMode.isActive) {
            if (current.committedMode != latestMode) {
                _state.value = current.copy(committedMode = latestMode)
            }
            return null
        }

        val request = SmartDexTransitionRequest(
            epoch = nextEpoch++,
            targetMode = latestMode,
            trigger = SmartDexTrigger.AUTO_ENVIRONMENT_CHANGE,
            awaitsOrientationStabilization = waitForOrientation,
        )
        pendingAutoReconcile = false
        val initialPhase = if (waitForOrientation) {
            SmartDexTransitionPhase.AwaitingOrientation(request)
        } else {
            SmartDexTransitionPhase.Exiting(request)
        }
        logger(
            "start_transition trigger=AUTO_ENVIRONMENT_CHANGE epoch=${request.epoch} " +
                "from=${current.committedMode} to=$latestMode waitOrientation=$waitForOrientation",
        )
        _state.value = current.copy(phase = initialPhase)
        return request
    }

    /**
     * Advances AwaitingOrientation -> Exiting once screen orientation/metrics stabilize
     * (or when the safety timeout elapses).
     */
    fun onOrientationStabilized(
        epoch: Long,
        refinedTargetMode: DexSessionMode? = null,
    ): Boolean {
        val current = _state.value
        val waiting = current.phase as? SmartDexTransitionPhase.AwaitingOrientation ?: return false
        if (waiting.request.epoch != epoch) return false

        val resolvedTarget = if (refinedTargetMode != null && refinedTargetMode.isActive == waiting.request.targetIsDex) {
            refinedTargetMode
        } else {
            waiting.request.targetMode
        }
        val nextReq = waiting.request.copy(
            targetMode = resolvedTarget,
            awaitsOrientationStabilization = false,
        )
        _state.value = current.copy(phase = SmartDexTransitionPhase.Exiting(nextReq))
        return true
    }

    /**
     * Advances Exiting -> Loading and swaps [SmartDexTransitionState.committedMode] so the
     * target shell mounts behind the Dark Glass loading overlay.
     */
    fun onExitAnimationComplete(epoch: Long): Boolean {
        val current = _state.value
        val exiting = current.phase as? SmartDexTransitionPhase.Exiting ?: return false
        if (exiting.request.epoch != epoch) return false

        _state.value = SmartDexTransitionState(
            committedMode = exiting.request.targetMode,
            phase = SmartDexTransitionPhase.Loading(exiting.request),
        )
        return true
    }

    /**
     * Advances Loading -> Entering strictly when the target shell reports it is ready.
     */
    fun onTargetReady(epoch: Long): Boolean {
        val current = _state.value
        val loading = current.phase as? SmartDexTransitionPhase.Loading ?: return false
        if (loading.request.epoch != epoch) return false

        _state.value = current.copy(phase = SmartDexTransitionPhase.Entering(loading.request))
        return true
    }

    /**
     * Finishes Entering -> Idle. If an automatic environment change arrived mid-flight and
     * still disagrees with the newly committed shell, starts one clean reconciliation transition.
     */
    fun onEnterAnimationComplete(epoch: Long): SmartDexTransitionRequest? {
        val current = _state.value
        val entering = current.phase as? SmartDexTransitionPhase.Entering ?: return null
        if (entering.request.epoch != epoch) return null

        val shouldReconcile = pendingAutoReconcile &&
            latestObservedMode.isActive != current.committedMode.isActive
        pendingAutoReconcile = false

        if (shouldReconcile) {
            val followUp = SmartDexTransitionRequest(
                epoch = nextEpoch++,
                targetMode = latestObservedMode,
                trigger = SmartDexTrigger.AUTO_ENVIRONMENT_CHANGE,
            )
            _state.value = current.copy(phase = SmartDexTransitionPhase.Exiting(followUp))
            return followUp
        }

        _state.value = current.copy(phase = SmartDexTransitionPhase.Idle)
        return null
    }

    /**
     * Safe recovery hook when the host Activity stops or resumes mid-transition, ensuring
     * the overlay can never remain stuck on screen.
     */
    fun recoverFromInterruption() {
        val current = _state.value
        val activeRequest = current.phase.activeRequest ?: return
        pendingAutoReconcile = false
        _state.value = SmartDexTransitionState(
            committedMode = activeRequest.targetMode,
            phase = SmartDexTransitionPhase.Idle,
        )
    }

    companion object {
        fun subtitleFor(targetMode: DexSessionMode): String = when (targetMode) {
            DexSessionMode.MobilePortrait -> "Volviendo al modo móvil"
            is DexSessionMode.Active -> when {
                targetMode.profile == DexProfile.TV_10FT ->
                    "Adaptando interfaz para TV"
                targetMode.reason == DexActivationReason.AUTO_DEX ->
                    "Activando entorno de escritorio DeX"
                targetMode.profile == DexProfile.DEX_DESKTOP ->
                    "Activando entorno de escritorio"
                else ->
                    "Adaptando vista horizontal compacta"
            }
        }
    }
}
