package com.example.modo_dex

import com.example.modo_dex.ux.CommentsPanelPolicy
import com.example.modo_dex.ux.PlaybackDirectFlowPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentsPanelPolicyTest {
    @Test
    fun `comments never auto-open in Modo DEX even on wide landscape displays`() {
        assertFalse(
            CommentsPanelPolicy.shouldAutoOpenTwoPane(
                isDexActive = true,
                isFullscreen = false,
                isInPipMode = false,
                availableWidthDp = 1280,
                hasCommentsContent = true,
            ),
        )
    }

    @Test
    fun `comments can still open manually in Modo DEX when content is provided`() {
        assertTrue(
            CommentsPanelPolicy.canOpenManualPanel(
                isDexActive = true,
                hasCommentsContent = true,
            ),
        )
    }

    @Test
    fun `vertical tablet preserves original two-pane behavior`() {
        assertTrue(
            CommentsPanelPolicy.shouldAutoOpenTwoPane(
                isDexActive = false,
                isFullscreen = false,
                isInPipMode = false,
                availableWidthDp = 900,
                hasCommentsContent = true,
            ),
        )
    }

    @Test
    fun `direct playback applies only when Modo DEX is active`() {
        assertTrue(PlaybackDirectFlowPolicy.shouldPlayDirectly(isDexActive = true))
        assertFalse(PlaybackDirectFlowPolicy.shouldPlayDirectly(isDexActive = false))
    }
}
