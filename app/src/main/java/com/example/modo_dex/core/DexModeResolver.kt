package com.example.modo_dex.core

/**
 * Pure resolution function that determines whether Modo DEX is active and which
 * profile applies, without conflating TV, DeX/Desktop, and phone landscape orientation.
 *
 * Priority:
 * 1. Manual FORCE_ON -> active (selects TV / DeX / Compact based on real device & window)
 * 2. Manual FORCE_OFF -> inactive (always preserves mobile vertical experience)
 * 3. autoDetectTv && env.isTelevision -> TV_10FT (independent of width/orientation)
 * 4. autoDetectDex && (env.isDeskMode || (env.hasExternalDisplay && env.isWideWindow)) -> DEX_DESKTOP
 * 5. presentation.suppressesAutoLandscape -> preserve currentCommittedMode (never switch on player fullscreen/PiP)
 * 6. landscapePolicy match -> DEX_DESKTOP only on desktop-class windows, else LANDSCAPE_COMPACT
 * 7. Otherwise -> MobilePortrait (existing vertical UI untouched)
 */
object DexModeResolver {
    const val DESKTOP_MIN_WIDTH_DP = 840
    const val DESKTOP_MIN_HEIGHT_DP = 520
    const val TABLET_MIN_SMALLEST_WIDTH_DP = 600

    fun resolve(
        config: DexModeConfig,
        env: PlatformEnvironment,
        presentation: DexPresentationContext = DexPresentationContext(),
        currentCommittedMode: DexSessionMode = DexSessionMode.MobilePortrait,
    ): DexSessionMode {
        return when (config.manualPolicy) {
            DexManualPolicy.FORCE_ON -> DexSessionMode.Active(
                profile = resolveProfile(
                    config = config,
                    fallback = fallbackProfileForEnvironment(env, manualActivation = true),
                ),
                reason = DexActivationReason.MANUAL_OVERRIDE,
            )

            DexManualPolicy.FORCE_OFF -> DexSessionMode.MobilePortrait

            DexManualPolicy.AUTO -> when {
                config.autoDetectTv && env.isTelevision -> DexSessionMode.Active(
                    profile = resolveProfile(config, fallback = DexProfile.TV_10FT),
                    reason = DexActivationReason.AUTO_TV,
                )

                config.autoDetectDex && (env.isDeskMode || (env.hasExternalDisplay && env.isWideWindow)) ->
                    DexSessionMode.Active(
                        profile = resolveProfile(config, fallback = DexProfile.DEX_DESKTOP),
                        reason = DexActivationReason.AUTO_DEX,
                    )

                // Separate physical environment from video presentation:
                // rotating for player fullscreen/PiP or watching inside the player must preserve
                // whichever shell (Mobile or active DeX/Compact) is already committed.
                presentation.suppressesAutoLandscape -> currentCommittedMode

                matchesLandscapePolicy(config.landscapePolicy, env) -> DexSessionMode.Active(
                    profile = resolveProfile(
                        config = config,
                        fallback = fallbackProfileForEnvironment(env, manualActivation = false),
                    ),
                    reason = DexActivationReason.AUTO_LANDSCAPE,
                )

                else -> DexSessionMode.MobilePortrait
            }
        }
    }

    /**
     * Classifies the best autonomous profile strictly from real hardware and window metrics.
     * Crucially: a rotated phone (e.g. 915×412 dp, sw412dp) resolves to [DexProfile.LANDSCAPE_COMPACT],
     * NEVER to [DexProfile.DEX_DESKTOP] just because widthDp >= 840.
     */
    fun fallbackProfileForEnvironment(
        env: PlatformEnvironment,
        manualActivation: Boolean = false,
    ): DexProfile = when {
        env.isTelevision -> DexProfile.TV_10FT
        env.isDeskMode -> DexProfile.DEX_DESKTOP
        env.hasExternalDisplay && !env.isCompactHeight -> DexProfile.DEX_DESKTOP
        isDesktopClassWindow(env) -> DexProfile.DEX_DESKTOP
        manualActivation && env.smallestScreenWidthDp >= TABLET_MIN_SMALLEST_WIDTH_DP -> DexProfile.DEX_DESKTOP
        else -> DexProfile.LANDSCAPE_COMPACT
    }

    /**
     * True when the window has tablet/desktop-class room in BOTH width and height
     * (or a tablet/desktop device in multi-window with sufficient width), never a phone height.
     */
    fun isDesktopClassWindow(env: PlatformEnvironment): Boolean {
        val largestSide = maxOf(env.widthDp, env.heightDp)
        val hasTabletSmallestWidth = env.smallestScreenWidthDp >= TABLET_MIN_SMALLEST_WIDTH_DP
        val hasDesktopBounds = env.widthDp >= DESKTOP_MIN_WIDTH_DP && env.heightDp >= DESKTOP_MIN_HEIGHT_DP
        val hasWideMultiWindow = env.isInMultiWindowMode && hasTabletSmallestWidth && env.widthDp >= 720
        val hasDesktopPeripherals = env.hasMousePointer && env.hasHardwareKeyboard && largestSide >= DESKTOP_MIN_WIDTH_DP
        return hasDesktopBounds || hasWideMultiWindow || (hasTabletSmallestWidth && env.isWideWindow) || hasDesktopPeripherals
    }

    /**
     * Resolves the persisted [DexManualPolicy] when the user toggles DeX mode directly.
     * Clears any stale manual override back to [DexManualPolicy.AUTO] whenever automatic
     * detection in the current environment already matches [targetIsDex].
     */
    fun manualPolicyForToggle(
        targetIsDex: Boolean,
        config: DexModeConfig,
        env: PlatformEnvironment,
    ): DexManualPolicy {
        val autoMode = resolve(config.copy(manualPolicy = DexManualPolicy.AUTO), env)
        return when {
            autoMode.isActive == targetIsDex -> DexManualPolicy.AUTO
            targetIsDex -> DexManualPolicy.FORCE_ON
            else -> DexManualPolicy.FORCE_OFF
        }
    }

    private fun matchesLandscapePolicy(
        policy: DexLandscapePolicy,
        env: PlatformEnvironment,
    ): Boolean {
        if (!env.isLandscape && !env.isWideWindow) return false
        return when (policy) {
            DexLandscapePolicy.NEVER -> false
            DexLandscapePolicy.TABLETS_ONLY ->
                env.smallestScreenWidthDp >= TABLET_MIN_SMALLEST_WIDTH_DP || isDesktopClassWindow(env)
            DexLandscapePolicy.ALWAYS_LANDSCAPE -> true
        }
    }

    private fun resolveProfile(
        config: DexModeConfig,
        fallback: DexProfile,
    ): DexProfile = when (config.profileOverride) {
        DexProfileOverride.AUTO -> fallback
        DexProfileOverride.TV_10FT -> DexProfile.TV_10FT
        DexProfileOverride.DEX_DESKTOP -> DexProfile.DEX_DESKTOP
        DexProfileOverride.LANDSCAPE_COMPACT -> DexProfile.LANDSCAPE_COMPACT
    }
}
