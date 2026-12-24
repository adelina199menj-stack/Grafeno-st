package com.example.modo_dex.platform

import android.app.Activity
import android.content.pm.ActivityInfo
import com.example.modo_dex.core.DexOrientationPolicy
import com.example.modo_dex.core.PlatformEnvironment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single-owner lease for [Activity.setRequestedOrientation].
 * Prevents the video player and Modo DEX from fighting over orientation or triggering
 * mutually recursive activation/deactivation loops.
 */
enum class OrientationLeaseOwner {
    NONE,
    PLAYER_FULLSCREEN,
    DEX_MODE,
}

/**
 * Observable snapshot of the Activity's orientation lease state.
 */
data class DexOrientationState(
    val owner: OrientationLeaseOwner = OrientationLeaseOwner.NONE,
    val isForcingLandscape: Boolean = false,
    val awaitingTargetLandscape: Boolean? = null,
    val awaitingPlayerPortraitReturn: Boolean = false,
) {
    val hasPendingOrientationChange: Boolean
        get() = awaitingTargetLandscape != null

    /**
     * True while the video player owns landscape orientation OR while waiting for the OS
     * to finish rotating back to portrait immediately after exiting player fullscreen.
     */
    val playerOwnsLandscape: Boolean
        get() = owner == OrientationLeaseOwner.PLAYER_FULLSCREEN || awaitingPlayerPortraitReturn
}

/**
 * Pure decision result for deterministic JVM testing without needing an Android Activity mock.
 */
sealed interface OrientationLeaseCommand {
    data object NoOp : OrientationLeaseCommand
    data object AcquireLandscape : OrientationLeaseCommand
    data object PromoteToDex : OrientationLeaseCommand
    data object RestorePrior : OrientationLeaseCommand
}

/**
 * Coordinates Activity screen orientation changes cleanly across BOTH Modo DEX and the
 * mobile video player fullscreen button via an explicit single-owner lease.
 *
 * Guarantees:
 * - Only one owner ([OrientationLeaseOwner]) may control `requestedOrientation` at a time.
 * - Repeated requests for the same owner/state are strictly idempotent.
 * - Player fullscreen release NEVER clobbers an active [OrientationLeaseOwner.DEX_MODE] lease.
 * - Exiting player fullscreen keeps [DexOrientationState.playerOwnsLandscape] active until
 *   Android completes the return rotation to portrait, avoiding transient DeX flashes.
 * - TV, Samsung DeX, and multi-window desktop managers stay strictly under OS control.
 */
class DexOrientationManager(
    private val logger: (String) -> Unit = {},
) {
    private var previousRequestedOrientation: Int? = null

    private val _state = MutableStateFlow(DexOrientationState())
    val state: StateFlow<DexOrientationState> = _state.asStateFlow()

    val hasPendingOrientationChange: Boolean
        get() = _state.value.hasPendingOrientationChange

    val isForcingLandscape: Boolean
        get() = _state.value.isForcingLandscape

    val leaseOwner: OrientationLeaseOwner
        get() = _state.value.owner

    /**
     * Pure decision helper for deterministic JVM unit tests.
     */
    fun shouldForceLandscapeOnActivation(
        targetIsDex: Boolean,
        orientationPolicy: DexOrientationPolicy,
        env: PlatformEnvironment,
    ): Boolean {
        if (!targetIsDex) return false
        if (orientationPolicy != DexOrientationPolicy.AUTO_LANDSCAPE) return false
        if (env.isOrientationManagedBySystem) return false
        return env.isHandheldPhone && !env.isLandscape
    }

    /**
     * Pure lease transition decision for [OrientationLeaseOwner.PLAYER_FULLSCREEN] requests.
     */
    fun resolvePlayerFullscreenCommand(
        currentOwner: OrientationLeaseOwner,
        requested: Boolean,
        env: PlatformEnvironment,
    ): OrientationLeaseCommand = when {
        requested -> when {
            env.isOrientationManagedBySystem -> OrientationLeaseCommand.NoOp
            currentOwner == OrientationLeaseOwner.DEX_MODE -> OrientationLeaseCommand.NoOp
            currentOwner == OrientationLeaseOwner.PLAYER_FULLSCREEN -> OrientationLeaseCommand.NoOp
            else -> OrientationLeaseCommand.AcquireLandscape
        }

        else -> when (currentOwner) {
            OrientationLeaseOwner.PLAYER_FULLSCREEN -> OrientationLeaseCommand.RestorePrior
            OrientationLeaseOwner.DEX_MODE,
            OrientationLeaseOwner.NONE,
            -> OrientationLeaseCommand.NoOp
        }
    }

    /**
     * Pure lease transition decision for [OrientationLeaseOwner.DEX_MODE] requests.
     */
    fun resolveDexModeCommand(
        currentOwner: OrientationLeaseOwner,
        targetIsDex: Boolean,
        orientationPolicy: DexOrientationPolicy,
        env: PlatformEnvironment,
    ): OrientationLeaseCommand = when {
        targetIsDex -> when {
            currentOwner == OrientationLeaseOwner.DEX_MODE -> OrientationLeaseCommand.NoOp
            shouldForceLandscapeOnActivation(targetIsDex = true, orientationPolicy = orientationPolicy, env = env) ->
                OrientationLeaseCommand.AcquireLandscape
            currentOwner == OrientationLeaseOwner.PLAYER_FULLSCREEN &&
                !env.isOrientationManagedBySystem &&
                orientationPolicy == DexOrientationPolicy.AUTO_LANDSCAPE ->
                OrientationLeaseCommand.PromoteToDex
            else -> OrientationLeaseCommand.NoOp
        }

        else -> when (currentOwner) {
            OrientationLeaseOwner.DEX_MODE -> OrientationLeaseCommand.RestorePrior
            OrientationLeaseOwner.PLAYER_FULLSCREEN,
            OrientationLeaseOwner.NONE,
            -> OrientationLeaseCommand.NoOp
        }
    }

    /**
     * Applies or releases the mobile video player's fullscreen orientation lease.
     * Strictly idempotent and safe to call from Compose effects and `onDispose`.
     */
    fun applyPlayerFullscreen(
        activity: Activity?,
        requested: Boolean,
        env: PlatformEnvironment,
    ) {
        val current = _state.value
        when (resolvePlayerFullscreenCommand(current.owner, requested, env)) {
            OrientationLeaseCommand.NoOp -> {
                if (requested && current.awaitingPlayerPortraitReturn && !env.isOrientationManagedBySystem) {
                    // User tapped fullscreen again while OS was still returning to portrait.
                    _state.value = current.copy(
                        awaitingPlayerPortraitReturn = false,
                        awaitingTargetLandscape = null,
                    )
                    logger("player_fullscreen_cancel_pending_return owner=${current.owner}")
                }
            }

            OrientationLeaseCommand.AcquireLandscape -> {
                if (activity == null) return
                previousRequestedOrientation = activity.requestedOrientation
                val awaitsRotation = !env.isLandscape
                _state.value = DexOrientationState(
                    owner = OrientationLeaseOwner.PLAYER_FULLSCREEN,
                    isForcingLandscape = true,
                    awaitingTargetLandscape = if (awaitsRotation) true else null,
                    awaitingPlayerPortraitReturn = false,
                )
                logger(
                    "acquire_orientation owner=PLAYER_FULLSCREEN prev=$previousRequestedOrientation " +
                        "awaitsRotation=$awaitsRotation envLandscape=${env.isLandscape}",
                )
                runCatching {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }

            OrientationLeaseCommand.RestorePrior -> {
                val restoreOrientation = previousRequestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                previousRequestedOrientation = null
                val expectsPortraitReturn = env.isLandscape && !env.isOrientationManagedBySystem
                _state.value = DexOrientationState(
                    owner = OrientationLeaseOwner.NONE,
                    isForcingLandscape = false,
                    awaitingTargetLandscape = if (expectsPortraitReturn) false else null,
                    awaitingPlayerPortraitReturn = expectsPortraitReturn,
                )
                logger(
                    "release_orientation owner=PLAYER_FULLSCREEN restore=$restoreOrientation " +
                        "expectsPortraitReturn=$expectsPortraitReturn",
                )
                if (activity != null) {
                    runCatching {
                        activity.requestedOrientation = restoreOrientation
                    }
                }
            }

            OrientationLeaseCommand.PromoteToDex -> Unit
        }
    }

    /**
     * Evaluates whether orientation should change for [targetIsDex] and applies it on [activity].
     * Returns `true` if a programmatic orientation transition was dispatched and the coordinator
     * should wait briefly for the window configuration to stabilize before mounting the target shell.
     */
    fun applyForTargetMode(
        activity: Activity?,
        targetIsDex: Boolean,
        orientationPolicy: DexOrientationPolicy,
        env: PlatformEnvironment,
    ): Boolean {
        val current = _state.value
        val command = resolveDexModeCommand(
            currentOwner = current.owner,
            targetIsDex = targetIsDex,
            orientationPolicy = orientationPolicy,
            env = env,
        )
        return when (command) {
            OrientationLeaseCommand.NoOp -> false

            OrientationLeaseCommand.AcquireLandscape -> {
                if (activity == null) return false
                if (current.owner == OrientationLeaseOwner.NONE) {
                    previousRequestedOrientation = activity.requestedOrientation
                }
                _state.value = DexOrientationState(
                    owner = OrientationLeaseOwner.DEX_MODE,
                    isForcingLandscape = true,
                    awaitingTargetLandscape = true,
                    awaitingPlayerPortraitReturn = false,
                )
                logger(
                    "acquire_orientation owner=DEX_MODE prev=$previousRequestedOrientation " +
                        "envLandscape=${env.isLandscape}",
                )
                runCatching {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
                true
            }

            OrientationLeaseCommand.PromoteToDex -> {
                // Player already holds landscape; promote ownership so disposing PlayerScreen
                // during the shell swap cannot revert the phone back to portrait.
                _state.value = DexOrientationState(
                    owner = OrientationLeaseOwner.DEX_MODE,
                    isForcingLandscape = true,
                    awaitingTargetLandscape = null,
                    awaitingPlayerPortraitReturn = false,
                )
                logger("promote_orientation PLAYER_FULLSCREEN->DEX_MODE prev=$previousRequestedOrientation")
                false
            }

            OrientationLeaseCommand.RestorePrior -> {
                val restoreOrientation = previousRequestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                previousRequestedOrientation = null
                val expectsPortraitReturn = env.isLandscape && !env.isOrientationManagedBySystem
                _state.value = DexOrientationState(
                    owner = OrientationLeaseOwner.NONE,
                    isForcingLandscape = false,
                    awaitingTargetLandscape = if (expectsPortraitReturn) false else null,
                    awaitingPlayerPortraitReturn = false,
                )
                logger(
                    "release_orientation owner=DEX_MODE restore=$restoreOrientation " +
                        "expectsPortraitReturn=$expectsPortraitReturn",
                )
                if (activity != null) {
                    runCatching {
                        activity.requestedOrientation = restoreOrientation
                    }
                }
                expectsPortraitReturn
            }
        }
    }

    /**
     * Called whenever [PlatformEnvironment] updates.
     * Returns `true` if this change satisfies (and consumes) a programmatic orientation request
     * so callers know NOT to treat it as a manual physical phone rotation.
     */
    fun onEnvironmentStabilized(env: PlatformEnvironment): Boolean {
        val current = _state.value
        val expected = current.awaitingTargetLandscape
        if (expected != null) {
            val matched = if (expected) {
                env.isLandscape && env.widthDp >= env.heightDp
            } else {
                !env.isLandscape
            }
            if (matched) {
                _state.value = current.copy(
                    awaitingTargetLandscape = null,
                    awaitingPlayerPortraitReturn = false,
                )
                logger("orientation_stabilized expectedLandscape=$expected owner=${current.owner}")
                return true
            }
        } else if (current.awaitingPlayerPortraitReturn && !env.isLandscape) {
            _state.value = current.copy(awaitingPlayerPortraitReturn = false)
            logger("player_return_stabilized_portrait owner=${current.owner}")
            return true
        }
        return false
    }

    /**
     * Clears only the transient post-fullscreen return flag after leaving the player if the user
     * physically keeps the device held sideways.
     */
    fun clearPendingPlayerReturn() {
        val current = _state.value
        if (!current.awaitingPlayerPortraitReturn) return
        _state.value = current.copy(
            awaitingPlayerPortraitReturn = false,
            awaitingTargetLandscape = if (current.awaitingTargetLandscape == false) null else current.awaitingTargetLandscape,
        )
        logger("clear_pending_player_return owner=${current.owner}")
    }

    /**
     * Clears pending wait flags after a safety timeout (e.g., OS auto-rotate lock or split-screen
     * ignores requestedOrientation) so transitions never stall.
     */
    fun clearPendingWait() {
        val current = _state.value
        if (current.awaitingTargetLandscape == null && !current.awaitingPlayerPortraitReturn) return
        _state.value = current.copy(
            awaitingTargetLandscape = null,
            awaitingPlayerPortraitReturn = false,
        )
        logger("clear_pending_wait owner=${current.owner}")
    }

    /**
     * Restores original Activity orientation unconditionally on lifecycle teardown if needed.
     */
    fun release(activity: Activity?) {
        val current = _state.value
        if (current.owner != OrientationLeaseOwner.NONE && activity != null) {
            val restoreOrientation = previousRequestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            logger("lifecycle_release owner=${current.owner} restore=$restoreOrientation")
            runCatching {
                activity.requestedOrientation = restoreOrientation
            }
        }
        previousRequestedOrientation = null
        _state.value = DexOrientationState()
    }
}
