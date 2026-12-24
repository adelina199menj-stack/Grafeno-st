package com.example.modo_dex.navigation

/**
 * Deterministic Back button decision order for Modo DEX:
 * 1. Close open modal/side panel and restore focus to trigger.
 * 2. Hide player controls HUD (if player HUD visible).
 * 3. Move focus from content back to the SideRail on the active tab.
 * 4. If already on SideRail on a non-Home tab, jump back to Home.
 * 5. Otherwise allow exiting the app without loops.
 */
enum class DexBackAction {
    CLOSE_PANEL,
    HIDE_PLAYER_HUD,
    POP_SUB_SCREEN,
    FOCUS_RAIL,
    GO_HOME,
    ALLOW_EXIT,
}

object DexBackCoordinator {
    fun resolve(
        isPanelOpen: Boolean = false,
        isPlayerScreen: Boolean = false,
        isPlayerHudVisible: Boolean = false,
        isSubScreen: Boolean = false,
        isFocusInRail: Boolean = false,
        isHomeTab: Boolean = true,
    ): DexBackAction = when {
        isPanelOpen -> DexBackAction.CLOSE_PANEL
        isPlayerScreen && isPlayerHudVisible -> DexBackAction.HIDE_PLAYER_HUD
        isPlayerScreen -> DexBackAction.POP_SUB_SCREEN
        isSubScreen -> DexBackAction.POP_SUB_SCREEN
        !isFocusInRail -> DexBackAction.FOCUS_RAIL
        !isHomeTab -> DexBackAction.GO_HOME
        else -> DexBackAction.ALLOW_EXIT
    }
}
