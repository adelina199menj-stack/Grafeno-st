package com.example.modo_dex

import com.example.modo_dex.core.DexActivationReason
import com.example.modo_dex.core.DexLandscapePolicy
import com.example.modo_dex.core.DexManualPolicy
import com.example.modo_dex.core.DexModeConfig
import com.example.modo_dex.core.DexModeResolver
import com.example.modo_dex.core.DexPresentationContext
import com.example.modo_dex.core.DexProfile
import com.example.modo_dex.core.DexProfileOverride
import com.example.modo_dex.core.DexSessionMode
import com.example.modo_dex.core.PlatformEnvironment
import com.example.modo_dex.core.SmartDexTransitionController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DexModeResolverTest {
    private val phonePortrait = PlatformEnvironment(
        isTelevision = false,
        isDeskMode = false,
        isLandscape = false,
        widthDp = 412,
        heightDp = 915,
        smallestScreenWidthDp = 412,
        hasTouchscreen = true,
        hasHardwareKeyboard = false,
        hasDpadNavigation = false,
        hasMousePointer = false,
    )

    private val phoneLandscape = phonePortrait.copy(
        isLandscape = true,
        widthDp = 915,
        heightDp = 412,
    )

    private val tabletLandscape = PlatformEnvironment(
        isTelevision = false,
        isDeskMode = false,
        isLandscape = true,
        widthDp = 1024,
        heightDp = 640,
        smallestScreenWidthDp = 640,
        hasTouchscreen = true,
        hasHardwareKeyboard = false,
        hasDpadNavigation = false,
        hasMousePointer = false,
    )

    private val tvEnv = PlatformEnvironment(
        isTelevision = true,
        isDeskMode = false,
        isLandscape = true,
        widthDp = 960,
        heightDp = 540,
        smallestScreenWidthDp = 540,
        hasTouchscreen = false,
        hasHardwareKeyboard = false,
        hasDpadNavigation = true,
        hasMousePointer = false,
    )

    private val dexEnv = PlatformEnvironment(
        isTelevision = false,
        isDeskMode = true,
        isLandscape = true,
        widthDp = 1280,
        heightDp = 720,
        smallestScreenWidthDp = 720,
        hasTouchscreen = false,
        hasHardwareKeyboard = true,
        hasDpadNavigation = false,
        hasMousePointer = true,
    )

    @Test
    fun `portrait phone stays in mobile vertical mode by default`() {
        val result = DexModeResolver.resolve(DexModeConfig(), phonePortrait)
        assertFalse(result.isActive)
        assertEquals(DexSessionMode.MobilePortrait, result)
    }

    @Test
    fun `plain landscape phone does not activate when landscape policy is NEVER`() {
        val result = DexModeResolver.resolve(
            DexModeConfig(landscapePolicy = DexLandscapePolicy.NEVER),
            phoneLandscape,
        )
        assertEquals(DexSessionMode.MobilePortrait, result)
    }

    @Test
    fun `TV activates TV_10FT automatically even if landscape policy is NEVER`() {
        val result = DexModeResolver.resolve(
            DexModeConfig(autoDetectTv = true, landscapePolicy = DexLandscapePolicy.NEVER),
            tvEnv,
        )
        val active = result as DexSessionMode.Active
        assertEquals(DexProfile.TV_10FT, active.profile)
        assertEquals(DexActivationReason.AUTO_TV, active.reason)
    }

    @Test
    fun `DeX activates DEX_DESKTOP distinctly from TV`() {
        val result = DexModeResolver.resolve(
            DexModeConfig(autoDetectDex = true, landscapePolicy = DexLandscapePolicy.NEVER),
            dexEnv,
        )
        val active = result as DexSessionMode.Active
        assertEquals(DexProfile.DEX_DESKTOP, active.profile)
        assertEquals(DexActivationReason.AUTO_DEX, active.reason)
    }

    @Test
    fun `manual FORCE_OFF overrides TV and DeX auto-detection`() {
        val tvResult = DexModeResolver.resolve(
            DexModeConfig(manualPolicy = DexManualPolicy.FORCE_OFF, autoDetectTv = true),
            tvEnv,
        )
        val dexResult = DexModeResolver.resolve(
            DexModeConfig(manualPolicy = DexManualPolicy.FORCE_OFF, autoDetectDex = true),
            dexEnv,
        )
        assertEquals(DexSessionMode.MobilePortrait, tvResult)
        assertEquals(DexSessionMode.MobilePortrait, dexResult)
    }

    @Test
    fun `manual FORCE_ON on portrait phone defaults to LANDSCAPE_COMPACT instead of DEX_DESKTOP`() {
        val result = DexModeResolver.resolve(
            DexModeConfig(manualPolicy = DexManualPolicy.FORCE_ON),
            phonePortrait,
        ) as DexSessionMode.Active
        assertEquals(DexProfile.LANDSCAPE_COMPACT, result.profile)
        assertEquals(DexActivationReason.MANUAL_OVERRIDE, result.reason)
    }

    @Test
    fun `manual FORCE_ON honors explicit profile override including LANDSCAPE_COMPACT`() {
        val tvResult = DexModeResolver.resolve(
            DexModeConfig(
                manualPolicy = DexManualPolicy.FORCE_ON,
                profileOverride = DexProfileOverride.TV_10FT,
            ),
            phonePortrait,
        ) as DexSessionMode.Active
        assertEquals(DexProfile.TV_10FT, tvResult.profile)

        val compactResult = DexModeResolver.resolve(
            DexModeConfig(
                manualPolicy = DexManualPolicy.FORCE_ON,
                profileOverride = DexProfileOverride.LANDSCAPE_COMPACT,
            ),
            dexEnv,
        ) as DexSessionMode.Active
        assertEquals(DexProfile.LANDSCAPE_COMPACT, compactResult.profile)
    }

    @Test
    fun `landscape phone 915x412 resolves to LANDSCAPE_COMPACT and NOT DEX_DESKTOP`() {
        val result = DexModeResolver.resolve(DexModeConfig(), phoneLandscape) as DexSessionMode.Active
        assertEquals(DexProfile.LANDSCAPE_COMPACT, result.profile)
        assertEquals(DexActivationReason.AUTO_LANDSCAPE, result.reason)
    }

    @Test
    fun `landscape tablet 1024x640 resolves to DEX_DESKTOP`() {
        val result = DexModeResolver.resolve(
            DexModeConfig(landscapePolicy = DexLandscapePolicy.TABLETS_ONLY),
            tabletLandscape,
        ) as DexSessionMode.Active
        assertEquals(DexProfile.DEX_DESKTOP, result.profile)
        assertEquals(DexActivationReason.AUTO_LANDSCAPE, result.reason)
    }

    @Test
    fun `landscape policy TABLETS_ONLY ignores compact phone`() {
        assertEquals(
            DexSessionMode.MobilePortrait,
            DexModeResolver.resolve(
                DexModeConfig(landscapePolicy = DexLandscapePolicy.TABLETS_ONLY),
                phoneLandscape,
            ),
        )
    }

    @Test
    fun `external presentation display in landscape resolves as AUTO_DEX`() {
        val externalEnv = tabletLandscape.copy(hasExternalDisplay = true)
        val result = DexModeResolver.resolve(DexModeConfig(), externalEnv) as DexSessionMode.Active
        assertEquals(DexProfile.DEX_DESKTOP, result.profile)
        assertEquals(DexActivationReason.AUTO_DEX, result.reason)
    }

    @Test
    fun `manualPolicyForToggle sets FORCE_ON in portrait and clears to AUTO when matching environment`() {
        assertEquals(
            DexManualPolicy.FORCE_ON,
            DexModeResolver.manualPolicyForToggle(
                targetIsDex = true,
                config = DexModeConfig(manualPolicy = DexManualPolicy.AUTO),
                env = phonePortrait,
            ),
        )
        assertEquals(
            DexManualPolicy.AUTO,
            DexModeResolver.manualPolicyForToggle(
                targetIsDex = false,
                config = DexModeConfig(manualPolicy = DexManualPolicy.FORCE_ON),
                env = phonePortrait,
            ),
        )
        assertEquals(
            DexManualPolicy.FORCE_OFF,
            DexModeResolver.manualPolicyForToggle(
                targetIsDex = false,
                config = DexModeConfig(manualPolicy = DexManualPolicy.AUTO),
                env = phoneLandscape,
            ),
        )
        assertEquals(
            DexManualPolicy.AUTO,
            DexModeResolver.manualPolicyForToggle(
                targetIsDex = true,
                config = DexModeConfig(manualPolicy = DexManualPolicy.FORCE_OFF),
                env = phoneLandscape,
            ),
        )
    }

    @Test
    fun `fullscreen on portrait phone never triggers DeX activation even with ALWAYS_LANDSCAPE`() {
        val defaultConfig = DexModeConfig(landscapePolicy = DexLandscapePolicy.ALWAYS_LANDSCAPE)
        val presentation = DexPresentationContext(
            isPlayerActive = true,
            isPlayerFullscreen = true,
            playerOwnsOrientation = true,
        )
        val resolved = DexModeResolver.resolve(
            config = defaultConfig,
            env = phoneLandscape,
            presentation = presentation,
            currentCommittedMode = DexSessionMode.MobilePortrait,
        )
        assertEquals(DexSessionMode.MobilePortrait, resolved)
    }

    @Test
    fun `repeated fullscreen enter and exit cycles produce zero DeX transitions`() {
        val config = DexModeConfig(landscapePolicy = DexLandscapePolicy.ALWAYS_LANDSCAPE)
        val controller = SmartDexTransitionController(initialMode = DexSessionMode.MobilePortrait)

        repeat(6) {
            // Enter fullscreen -> OS rotates to landscape while player owns orientation.
            val entered = DexModeResolver.resolve(
                config = config,
                env = phoneLandscape,
                presentation = DexPresentationContext(
                    isPlayerActive = true,
                    isPlayerFullscreen = true,
                    playerOwnsOrientation = true,
                ),
                currentCommittedMode = controller.state.value.committedMode,
            )
            assertNull(controller.onEnvironmentChanged(entered))
            assertEquals(DexSessionMode.MobilePortrait, controller.state.value.committedMode)

            // Exit fullscreen -> still transiently landscape while OS rotates back to portrait.
            val exiting = DexModeResolver.resolve(
                config = config,
                env = phoneLandscape,
                presentation = DexPresentationContext(
                    isPlayerActive = true,
                    isPlayerFullscreen = false,
                    playerOwnsOrientation = true,
                ),
                currentCommittedMode = controller.state.value.committedMode,
            )
            assertNull(controller.onEnvironmentChanged(exiting))
            assertEquals(DexSessionMode.MobilePortrait, controller.state.value.committedMode)

            // OS finishes rotating back to portrait.
            val settled = DexModeResolver.resolve(
                config = config,
                env = phonePortrait,
                presentation = DexPresentationContext(
                    isPlayerActive = true,
                    isPlayerFullscreen = false,
                    playerOwnsOrientation = false,
                ),
                currentCommittedMode = controller.state.value.committedMode,
            )
            assertNull(controller.onEnvironmentChanged(settled))
            assertEquals(DexSessionMode.MobilePortrait, controller.state.value.committedMode)
        }
    }

    @Test
    fun `physical rotation during mobile playback stays in mobile player`() {
        val resolved = DexModeResolver.resolve(
            config = DexModeConfig(landscapePolicy = DexLandscapePolicy.ALWAYS_LANDSCAPE),
            env = phoneLandscape,
            presentation = DexPresentationContext(isPlayerActive = true),
            currentCommittedMode = DexSessionMode.MobilePortrait,
        )
        assertEquals(DexSessionMode.MobilePortrait, resolved)
    }

    @Test
    fun `active DeX compact mode is preserved during playback and episode changes`() {
        val activeCompact = DexSessionMode.Active(
            profile = DexProfile.LANDSCAPE_COMPACT,
            reason = DexActivationReason.AUTO_LANDSCAPE,
        )
        val resolved = DexModeResolver.resolve(
            config = DexModeConfig(landscapePolicy = DexLandscapePolicy.ALWAYS_LANDSCAPE),
            env = phoneLandscape,
            presentation = DexPresentationContext(
                isPlayerActive = true,
                isPlayerFullscreen = true,
            ),
            currentCommittedMode = activeCompact,
        )
        assertEquals(activeCompact, resolved)
    }

    @Test
    fun `leaving player while transiently returning to portrait does not flash DeX`() {
        val resolved = DexModeResolver.resolve(
            config = DexModeConfig(landscapePolicy = DexLandscapePolicy.ALWAYS_LANDSCAPE),
            env = phoneLandscape,
            presentation = DexPresentationContext(
                isPlayerActive = false,
                isPlayerFullscreen = false,
                playerOwnsOrientation = true,
            ),
            currentCommittedMode = DexSessionMode.MobilePortrait,
        )
        assertEquals(DexSessionMode.MobilePortrait, resolved)
    }

    @Test
    fun `hardware TV and DeX detection remain active even during video playback`() {
        val playbackPresentation = DexPresentationContext(
            isPlayerActive = true,
            isPlayerFullscreen = true,
            isInPipMode = false,
            playerOwnsOrientation = true,
        )
        val tvMode = DexModeResolver.resolve(
            config = DexModeConfig(autoDetectTv = true),
            env = tvEnv,
            presentation = playbackPresentation,
            currentCommittedMode = DexSessionMode.MobilePortrait,
        ) as DexSessionMode.Active
        assertEquals(DexProfile.TV_10FT, tvMode.profile)
        assertEquals(DexActivationReason.AUTO_TV, tvMode.reason)

        val dexMode = DexModeResolver.resolve(
            config = DexModeConfig(autoDetectDex = true),
            env = dexEnv,
            presentation = playbackPresentation,
            currentCommittedMode = DexSessionMode.MobilePortrait,
        ) as DexSessionMode.Active
        assertEquals(DexProfile.DEX_DESKTOP, dexMode.profile)
        assertEquals(DexActivationReason.AUTO_DEX, dexMode.reason)
    }

    @Test
    fun `manual FORCE_ON and FORCE_OFF still override playback suppression explicitly`() {
        val playbackPresentation = DexPresentationContext(
            isPlayerActive = true,
            isPlayerFullscreen = true,
            playerOwnsOrientation = true,
        )
        val forcedOn = DexModeResolver.resolve(
            config = DexModeConfig(manualPolicy = DexManualPolicy.FORCE_ON),
            env = phoneLandscape,
            presentation = playbackPresentation,
            currentCommittedMode = DexSessionMode.MobilePortrait,
        ) as DexSessionMode.Active
        assertEquals(DexActivationReason.MANUAL_OVERRIDE, forcedOn.reason)

        val forcedOff = DexModeResolver.resolve(
            config = DexModeConfig(manualPolicy = DexManualPolicy.FORCE_OFF),
            env = phoneLandscape,
            presentation = playbackPresentation,
            currentCommittedMode = forcedOn,
        )
        assertEquals(DexSessionMode.MobilePortrait, forcedOff)
    }
}
