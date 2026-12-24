package com.example.modo_dex

import com.example.modo_dex.navigation.DexBackAction
import com.example.modo_dex.navigation.DexBackCoordinator
import org.junit.Assert.assertEquals
import org.junit.Test

class DexBackCoordinatorTest {
    @Test
    fun `follows deterministic back hierarchy without loops`() {
        assertEquals(
            DexBackAction.CLOSE_PANEL,
            DexBackCoordinator.resolve(isPanelOpen = true, isPlayerScreen = true, isPlayerHudVisible = true),
        )
        assertEquals(
            DexBackAction.HIDE_PLAYER_HUD,
            DexBackCoordinator.resolve(isPanelOpen = false, isPlayerScreen = true, isPlayerHudVisible = true),
        )
        assertEquals(
            DexBackAction.POP_SUB_SCREEN,
            DexBackCoordinator.resolve(isPanelOpen = false, isPlayerScreen = true, isPlayerHudVisible = false),
        )
        assertEquals(
            DexBackAction.FOCUS_RAIL,
            DexBackCoordinator.resolve(isFocusInRail = false, isHomeTab = false),
        )
        assertEquals(
            DexBackAction.GO_HOME,
            DexBackCoordinator.resolve(isFocusInRail = true, isHomeTab = false),
        )
        assertEquals(
            DexBackAction.ALLOW_EXIT,
            DexBackCoordinator.resolve(isFocusInRail = true, isHomeTab = true),
        )
    }
}
