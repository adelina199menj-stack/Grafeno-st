package com.example

import com.example.core.runtime.ExecutionModeState
import com.example.core.runtime.PlaybackMediaBudget
import com.example.core.runtime.RuntimeExecutionCoordinator
import com.example.ui.screens.player.PlaybackSessionTracker
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RuntimeExecutionCoordinatorTest {

    @Before
    fun resetCoordinator() {
        RuntimeExecutionCoordinator.exitPlayer(returnToDexOrTv = false, reason = "test_reset")
        RuntimeExecutionCoordinator.updatePlaybackMediaBudget(null)
    }

    @Test
    fun browseModeSwitching_doesNotOverridePlayerActive() {
        RuntimeExecutionCoordinator.updateBrowseMode(isDexOrTv = true, reason = "dex_on")
        assertEquals(ExecutionModeState.DEX_OR_TV_BROWSE, RuntimeExecutionCoordinator.modeState.value)
        assertFalse(RuntimeExecutionCoordinator.isPlayerPriorityActive.value)

        RuntimeExecutionCoordinator.enterPlayer("open_ep")
        assertEquals(ExecutionModeState.PLAYER_ACTIVE, RuntimeExecutionCoordinator.modeState.value)
        assertTrue(RuntimeExecutionCoordinator.isPlayerPriorityActive.value)

        RuntimeExecutionCoordinator.updateBrowseMode(isDexOrTv = false, reason = "spurious_flip")
        assertEquals(ExecutionModeState.PLAYER_ACTIVE, RuntimeExecutionCoordinator.modeState.value)
        assertTrue(RuntimeExecutionCoordinator.isPlayerPriorityActive.value)
    }

    @Test
    fun commentsSubState_onlyTransitionsInsidePlayerPriority() {
        RuntimeExecutionCoordinator.setPlayerCommentsOpen(true)
        assertEquals(ExecutionModeState.MOBILE_BROWSE, RuntimeExecutionCoordinator.modeState.value)

        RuntimeExecutionCoordinator.enterPlayer("open_ep")
        RuntimeExecutionCoordinator.setPlayerCommentsOpen(true)
        assertEquals(ExecutionModeState.PLAYER_COMMENTS_OPEN, RuntimeExecutionCoordinator.modeState.value)
        assertTrue(RuntimeExecutionCoordinator.isPlayerPriorityActive.value)

        RuntimeExecutionCoordinator.setPlayerCommentsOpen(false)
        assertEquals(ExecutionModeState.PLAYER_ACTIVE, RuntimeExecutionCoordinator.modeState.value)

        RuntimeExecutionCoordinator.exitPlayer(returnToDexOrTv = true, reason = "back_to_dex")
        assertEquals(ExecutionModeState.DEX_OR_TV_BROWSE, RuntimeExecutionCoordinator.modeState.value)
        assertFalse(RuntimeExecutionCoordinator.isPlayerPriorityActive.value)
    }

    @Test
    fun playbackMediaBudget_updatesAndClears() {
        assertNull(RuntimeExecutionCoordinator.playbackMediaBudget.value)
        val lowBudget = PlaybackMediaBudget(
            exoMinBufferMs = 15_000,
            exoMaxBufferMs = 30_000,
            exoBufferForPlaybackMs = 2_000,
            exoBufferForPlaybackAfterRebufferMs = 4_000,
            exoTargetBufferBytes = 16 * 1024 * 1024,
            exoBackBufferMs = 10_000,
            maxVideoWidthPx = 1280,
            maxVideoHeightPx = 720,
            isConstrained = true,
        )
        RuntimeExecutionCoordinator.updatePlaybackMediaBudget(lowBudget)
        assertEquals(lowBudget, RuntimeExecutionCoordinator.playbackMediaBudget.value)
        RuntimeExecutionCoordinator.updatePlaybackMediaBudget(null)
        assertNull(RuntimeExecutionCoordinator.playbackMediaBudget.value)
    }

    @Test
    fun playbackSessionTracker_recordTickNeedsFlush_avoidsCoroutinePerTick() = runTest {
        var mono = 1_000L
        var wall = 10_000L
        val writes = mutableListOf<PlaybackSessionTracker.SegmentWrite>()
        val tracker = PlaybackSessionTracker(
            monotonicMs = { mono },
            wallClockMs = { wall },
            persistSegment = { write ->
                writes.add(write)
                42L
            },
        )

        // Regular 500ms ticks under 10s must NOT trigger DB flush coroutines.
        assertFalse(tracker.recordTickNeedsFlush(episodeNumber = 1, deltaMs = 500L, playbackSpeed = 1.0f))
        mono += 500L
        wall += 500L
        assertFalse(tracker.recordTickNeedsFlush(episodeNumber = 1, deltaMs = 500L, playbackSpeed = 1.0f))
        assertTrue(writes.isEmpty())

        // Crossing 10s triggers a single periodic flush.
        mono += 10_000L
        wall += 10_000L
        assertTrue(tracker.recordTickNeedsFlush(episodeNumber = 1, deltaMs = 500L, playbackSpeed = 1.0f))
        tracker.drainPendingFlush()
        assertEquals(1, writes.size)
        assertEquals(1_500L, writes.first().watchedDurationMs)

        // Changing episode forces a rotate flush.
        mono += 500L
        wall += 500L
        assertTrue(tracker.recordTickNeedsFlush(episodeNumber = 2, deltaMs = 500L, playbackSpeed = 1.0f))
        tracker.drainPendingFlush()
        assertEquals(2, writes.size)
    }
}
