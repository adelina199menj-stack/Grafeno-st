package com.example.modo_dex

import com.example.modo_dex.core.DexActivationReason
import com.example.modo_dex.core.DexProfile
import com.example.modo_dex.core.DexSessionMode
import com.example.modo_dex.core.SmartDexTransitionController
import com.example.modo_dex.core.SmartDexTransitionPhase
import com.example.modo_dex.core.SmartDexTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartDexTransitionControllerTest {
    private val dexMode = DexSessionMode.Active(
        profile = DexProfile.DEX_DESKTOP,
        reason = DexActivationReason.MANUAL_OVERRIDE,
    )
    private val compactMode = DexSessionMode.Active(
        profile = DexProfile.LANDSCAPE_COMPACT,
        reason = DexActivationReason.MANUAL_OVERRIDE,
    )
    private val autoDexMode = DexSessionMode.Active(
        profile = DexProfile.DEX_DESKTOP,
        reason = DexActivationReason.AUTO_DEX,
    )
    private val tvMode = DexSessionMode.Active(
        profile = DexProfile.TV_10FT,
        reason = DexActivationReason.AUTO_TV,
    )
    private val mobileMode = DexSessionMode.MobilePortrait

    @Test
    fun `cold start commits initial environment immediately with no transition overlay`() {
        val controller = SmartDexTransitionController(initialMode = autoDexMode)
        assertEquals(autoDexMode, controller.state.value.committedMode)
        assertEquals(SmartDexTransitionPhase.Idle, controller.state.value.phase)
        assertTrue(controller.state.value.isDexShellMounted)
    }

    @Test
    fun `manual toggle runs full Exiting Loading Entering Idle sequence and rejects double tap`() {
        val controller = SmartDexTransitionController(initialMode = mobileMode)

        val request = controller.requestManualToggle(dexMode)
        assertNotNull(request)
        assertEquals(SmartDexTrigger.MANUAL_TOGGLE, request!!.trigger)
        assertTrue(controller.state.value.phase is SmartDexTransitionPhase.Exiting)
        assertFalse(controller.state.value.isDexShellMounted)

        assertNull(controller.requestManualToggle(dexMode))
        assertNull(controller.requestManualToggle(mobileMode))

        assertTrue(controller.onExitAnimationComplete(request.epoch))
        assertTrue(controller.state.value.phase is SmartDexTransitionPhase.Loading)
        assertTrue(controller.state.value.isDexShellMounted)

        assertTrue(controller.onTargetReady(request.epoch))
        assertTrue(controller.state.value.phase is SmartDexTransitionPhase.Entering)

        assertNull(controller.onEnterAnimationComplete(request.epoch))
        assertEquals(SmartDexTransitionPhase.Idle, controller.state.value.phase)
        assertEquals(dexMode, controller.state.value.committedMode)
    }

    @Test
    fun `awaiting orientation phase stabilizes target profile before exiting mobile shell`() {
        val controller = SmartDexTransitionController(initialMode = mobileMode)

        val request = controller.requestManualToggle(dexMode, waitForOrientation = true)
        assertNotNull(request)
        assertTrue(controller.state.value.phase is SmartDexTransitionPhase.AwaitingOrientation)
        assertFalse(controller.state.value.isDexShellMounted)

        // Concurrent tap rejected during orientation wait
        assertNull(controller.requestManualToggle(mobileMode))

        // Orientation finishes and refines profile to LANDSCAPE_COMPACT
        assertTrue(controller.onOrientationStabilized(request!!.epoch, refinedTargetMode = compactMode))
        val exiting = controller.state.value.phase as SmartDexTransitionPhase.Exiting
        assertEquals(compactMode, exiting.request.targetMode)
        assertFalse(controller.state.value.isDexShellMounted)

        assertTrue(controller.onExitAnimationComplete(request.epoch))
        assertEquals(compactMode, controller.state.value.committedMode)
    }

    @Test
    fun `mid-transition auto rotation reconciles cleanly after active transition finishes`() {
        val controller = SmartDexTransitionController(initialMode = mobileMode)

        val autoReq = controller.onEnvironmentChanged(autoDexMode)
        assertNotNull(autoReq)
        assertEquals(SmartDexTrigger.AUTO_ENVIRONMENT_CHANGE, autoReq!!.trigger)

        assertNull(controller.onEnvironmentChanged(mobileMode))

        assertTrue(controller.onExitAnimationComplete(autoReq.epoch))
        assertTrue(controller.onTargetReady(autoReq.epoch))

        val followUp = controller.onEnterAnimationComplete(autoReq.epoch)
        assertNotNull(followUp)
        assertEquals(mobileMode, followUp!!.targetMode)
        assertTrue(controller.state.value.phase is SmartDexTransitionPhase.Exiting)
    }

    @Test
    fun `profile change inside active DeX updates silently without loading overlay`() {
        val controller = SmartDexTransitionController(initialMode = autoDexMode)
        val started = controller.onEnvironmentChanged(tvMode)
        assertNull(started)
        assertEquals(SmartDexTransitionPhase.Idle, controller.state.value.phase)
        assertEquals(tvMode, controller.state.value.committedMode)
    }

    @Test
    fun `lifecycle interruption recovery clears overlay and settles target mode`() {
        val controller = SmartDexTransitionController(initialMode = mobileMode)
        val request = controller.requestManualToggle(dexMode)!!
        assertTrue(controller.state.value.phase.isTransitioning)

        controller.recoverFromInterruption()
        assertEquals(SmartDexTransitionPhase.Idle, controller.state.value.phase)
        assertEquals(request.targetMode, controller.state.value.committedMode)
    }

    @Test
    fun `dynamic subtitles reflect target environment clearly`() {
        assertEquals("Volviendo al modo móvil", SmartDexTransitionController.subtitleFor(mobileMode))
        assertEquals("Adaptando interfaz para TV", SmartDexTransitionController.subtitleFor(tvMode))
        assertEquals(
            "Activando entorno de escritorio DeX",
            SmartDexTransitionController.subtitleFor(autoDexMode),
        )
        assertEquals(
            "Adaptando vista horizontal compacta",
            SmartDexTransitionController.subtitleFor(compactMode),
        )
    }
}
