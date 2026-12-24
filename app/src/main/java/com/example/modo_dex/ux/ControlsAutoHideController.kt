package com.example.modo_dex.ux

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * Auto-hides player controls after [timeoutMs] of inactivity while keeping them visible
 * when paused, buffering, or when a side panel is open.
 */
@Composable
fun rememberControlsAutoHideState(
    initialVisible: Boolean = true,
    timeoutMs: Long = 4_500L,
    isPlaying: Boolean,
    isSidePanelOpen: Boolean,
): Pair<Boolean, () -> Unit> {
    var visible by remember { mutableStateOf(initialVisible) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val bump: () -> Unit = {
        visible = true
        interactionTick += 1
    }

    LaunchedEffect(visible, interactionTick, isPlaying, isSidePanelOpen) {
        if (visible && isPlaying && !isSidePanelOpen) {
            delay(timeoutMs)
            visible = false
        }
    }

    return visible to bump
}

/**
 * Tracks the most recent user input modality to adapt focus rings vs hover styling.
 */
enum class DexInputMode {
    DPAD,
    POINTER,
    TOUCH,
}
