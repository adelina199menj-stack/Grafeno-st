package com.example.modo_dex

import com.example.modo_dex.core.DexOrientationPolicy
import com.example.modo_dex.core.PlatformEnvironment
import com.example.modo_dex.platform.DexOrientationManager
import com.example.modo_dex.platform.OrientationLeaseCommand
import com.example.modo_dex.platform.OrientationLeaseOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DexOrientationManagerTest {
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

    @Test
    fun `forces landscape only on portrait handheld phones with AUTO_LANDSCAPE`() {
        val manager = DexOrientationManager()
        assertTrue(
            manager.shouldForceLandscapeOnActivation(
                targetIsDex = true,
                orientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
                env = phonePortrait,
            ),
        )
    }

    @Test
    fun `never forces landscape when policy is FOLLOW_SYSTEM`() {
        val manager = DexOrientationManager()
        assertFalse(
            manager.shouldForceLandscapeOnActivation(
                targetIsDex = true,
                orientationPolicy = DexOrientationPolicy.FOLLOW_SYSTEM,
                env = phonePortrait,
            ),
        )
    }

    @Test
    fun `never forces landscape on TV, Samsung DeX, or multi-window`() {
        val manager = DexOrientationManager()
        assertFalse(
            manager.shouldForceLandscapeOnActivation(
                targetIsDex = true,
                orientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
                env = phonePortrait.copy(isTelevision = true),
            ),
        )
        assertFalse(
            manager.shouldForceLandscapeOnActivation(
                targetIsDex = true,
                orientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
                env = phonePortrait.copy(isDeskMode = true),
            ),
        )
        assertFalse(
            manager.shouldForceLandscapeOnActivation(
                targetIsDex = true,
                orientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
                env = phonePortrait.copy(isInMultiWindowMode = true),
            ),
        )
    }

    @Test
    fun `never forces landscape if phone is already landscape or exiting DeX`() {
        val manager = DexOrientationManager()
        assertFalse(
            manager.shouldForceLandscapeOnActivation(
                targetIsDex = true,
                orientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
                env = phoneLandscape,
            ),
        )
        assertFalse(
            manager.shouldForceLandscapeOnActivation(
                targetIsDex = false,
                orientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
                env = phonePortrait,
            ),
        )
    }

    @Test
    fun `player fullscreen acquires landscape idempotently and never steals DEX_MODE lease`() {
        val manager = DexOrientationManager()
        assertEquals(
            OrientationLeaseCommand.AcquireLandscape,
            manager.resolvePlayerFullscreenCommand(
                currentOwner = OrientationLeaseOwner.NONE,
                requested = true,
                env = phonePortrait,
            ),
        )
        assertEquals(
            OrientationLeaseCommand.NoOp,
            manager.resolvePlayerFullscreenCommand(
                currentOwner = OrientationLeaseOwner.PLAYER_FULLSCREEN,
                requested = true,
                env = phoneLandscape,
            ),
        )
        assertEquals(
            OrientationLeaseCommand.NoOp,
            manager.resolvePlayerFullscreenCommand(
                currentOwner = OrientationLeaseOwner.DEX_MODE,
                requested = true,
                env = phoneLandscape,
            ),
        )
    }

    @Test
    fun `player fullscreen release never clobbers DEX_MODE or NONE lease`() {
        val manager = DexOrientationManager()
        assertEquals(
            OrientationLeaseCommand.NoOp,
            manager.resolvePlayerFullscreenCommand(
                currentOwner = OrientationLeaseOwner.DEX_MODE,
                requested = false,
                env = phoneLandscape,
            ),
        )
        assertEquals(
            OrientationLeaseCommand.NoOp,
            manager.resolvePlayerFullscreenCommand(
                currentOwner = OrientationLeaseOwner.NONE,
                requested = false,
                env = phonePortrait,
            ),
        )
        assertEquals(
            OrientationLeaseCommand.RestorePrior,
            manager.resolvePlayerFullscreenCommand(
                currentOwner = OrientationLeaseOwner.PLAYER_FULLSCREEN,
                requested = false,
                env = phoneLandscape,
            ),
        )
    }

    @Test
    fun `manual DeX activation promotes PLAYER_FULLSCREEN ownership without losing landscape`() {
        val manager = DexOrientationManager()
        assertEquals(
            OrientationLeaseCommand.PromoteToDex,
            manager.resolveDexModeCommand(
                currentOwner = OrientationLeaseOwner.PLAYER_FULLSCREEN,
                targetIsDex = true,
                orientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
                env = phoneLandscape,
            ),
        )
        assertEquals(
            OrientationLeaseCommand.NoOp,
            manager.resolveDexModeCommand(
                currentOwner = OrientationLeaseOwner.DEX_MODE,
                targetIsDex = true,
                orientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
                env = phoneLandscape,
            ),
        )
        assertEquals(
            OrientationLeaseCommand.RestorePrior,
            manager.resolveDexModeCommand(
                currentOwner = OrientationLeaseOwner.DEX_MODE,
                targetIsDex = false,
                orientationPolicy = DexOrientationPolicy.AUTO_LANDSCAPE,
                env = phoneLandscape,
            ),
        )
    }

    @Test
    fun `player fullscreen orientation is never mutated on TV, Samsung DeX, or multi-window`() {
        val manager = DexOrientationManager()
        assertEquals(
            OrientationLeaseCommand.NoOp,
            manager.resolvePlayerFullscreenCommand(
                currentOwner = OrientationLeaseOwner.NONE,
                requested = true,
                env = phonePortrait.copy(isTelevision = true),
            ),
        )
        assertEquals(
            OrientationLeaseCommand.NoOp,
            manager.resolvePlayerFullscreenCommand(
                currentOwner = OrientationLeaseOwner.NONE,
                requested = true,
                env = phonePortrait.copy(isDeskMode = true),
            ),
        )
        assertEquals(
            OrientationLeaseCommand.NoOp,
            manager.resolvePlayerFullscreenCommand(
                currentOwner = OrientationLeaseOwner.NONE,
                requested = true,
                env = phonePortrait.copy(isInMultiWindowMode = true),
            ),
        )
    }
}
