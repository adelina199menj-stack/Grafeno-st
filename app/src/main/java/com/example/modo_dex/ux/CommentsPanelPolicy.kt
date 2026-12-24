package com.example.modo_dex.ux

/**
 * Explicit policy controlling comments visibility inside the player.
 * In Modo DEX / landscape / TV / DeX, comments NEVER open automatically
 * and are only composed/subscribed after an explicit user action.
 */
object CommentsPanelPolicy {
    fun shouldAutoOpenTwoPane(
        isDexActive: Boolean,
        isFullscreen: Boolean,
        isInPipMode: Boolean,
        availableWidthDp: Int,
        hasCommentsContent: Boolean,
    ): Boolean {
        if (isDexActive) return false
        if (isFullscreen || isInPipMode) return false
        if (!hasCommentsContent) return false
        return availableWidthDp >= 840
    }

    fun canOpenManualPanel(
        isDexActive: Boolean,
        hasCommentsContent: Boolean,
    ): Boolean = isDexActive && hasCommentsContent
}

/**
 * Policy deciding the primary click action when selecting a title card.
 * In Modo DEX / horizontal, primary OK/click opens the player directly.
 */
object PlaybackDirectFlowPolicy {
    fun shouldPlayDirectly(isDexActive: Boolean): Boolean = isDexActive
}
