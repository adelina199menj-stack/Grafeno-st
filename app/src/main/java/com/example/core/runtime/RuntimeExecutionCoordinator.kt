package com.example.core.runtime

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Mutually exclusive high-level execution state shared across Mobile, DeX/TV, and Player
 * without coupling vertical screens to `com.example.modo_dex.*`.
 */
enum class ExecutionModeState {
    MOBILE_BROWSE,
    DEX_OR_TV_BROWSE,
    PLAYER_ACTIVE,
    PLAYER_COMMENTS_OPEN,
    ;

    val isPlayerPriority: Boolean
        get() = this == PLAYER_ACTIVE || this == PLAYER_COMMENTS_OPEN
}

/**
 * Dynamic playback resource budget pushed from the active platform/performance policy
 * into ExoPlayer and streaming networking without leaking `modo_dex` types downward.
 */
@Immutable
data class PlaybackMediaBudget(
    val exoMinBufferMs: Int,
    val exoMaxBufferMs: Int,
    val exoBufferForPlaybackMs: Int,
    val exoBufferForPlaybackAfterRebufferMs: Int,
    val exoTargetBufferBytes: Int,
    val exoBackBufferMs: Int,
    val maxVideoWidthPx: Int?,
    val maxVideoHeightPx: Int?,
    val isConstrained: Boolean,
)

/**
 * Lightweight, process-wide coordinator for mutually exclusive execution priority and
 * dynamic playback resource budgets. Keeps zero Activity/View references.
 */
object RuntimeExecutionCoordinator {
    private const val MAX_TRANSITION_LOG = 32

    data class TransitionRecord(
        val timestampMs: Long,
        val from: ExecutionModeState,
        val to: ExecutionModeState,
        val reason: String,
    )

    private val _modeState = MutableStateFlow(ExecutionModeState.MOBILE_BROWSE)
    val modeState: StateFlow<ExecutionModeState> = _modeState.asStateFlow()

    private val _isPlayerPriorityActive = MutableStateFlow(false)
    val isPlayerPriorityActive: StateFlow<Boolean> = _isPlayerPriorityActive.asStateFlow()

    private val _playbackMediaBudget = MutableStateFlow<PlaybackMediaBudget?>(null)
    val playbackMediaBudget: StateFlow<PlaybackMediaBudget?> = _playbackMediaBudget.asStateFlow()

    private val transitionLog = CopyOnWriteArrayList<TransitionRecord>()

    fun setMode(next: ExecutionModeState, reason: String) {
        val prev = _modeState.value
        if (prev == next) return
        _modeState.value = next
        _isPlayerPriorityActive.value = next.isPlayerPriority
        recordTransition(prev, next, reason)
    }

    fun updateBrowseMode(isDexOrTv: Boolean, reason: String) {
        val current = _modeState.value
        if (current.isPlayerPriority) return
        val target = if (isDexOrTv) ExecutionModeState.DEX_OR_TV_BROWSE else ExecutionModeState.MOBILE_BROWSE
        setMode(target, reason)
    }

    fun enterPlayer(reason: String = "player_enter") {
        setMode(ExecutionModeState.PLAYER_ACTIVE, reason)
    }

    fun setPlayerCommentsOpen(open: Boolean) {
        val current = _modeState.value
        if (!current.isPlayerPriority) return
        val target = if (open) ExecutionModeState.PLAYER_COMMENTS_OPEN else ExecutionModeState.PLAYER_ACTIVE
        setMode(target, if (open) "comments_open" else "comments_close")
    }

    fun exitPlayer(returnToDexOrTv: Boolean, reason: String = "player_exit") {
        val target = if (returnToDexOrTv) ExecutionModeState.DEX_OR_TV_BROWSE else ExecutionModeState.MOBILE_BROWSE
        setMode(target, reason)
    }

    fun updatePlaybackMediaBudget(budget: PlaybackMediaBudget?) {
        if (_playbackMediaBudget.value == budget) return
        _playbackMediaBudget.value = budget
    }

    fun recentTransitions(): List<TransitionRecord> = transitionLog.toList()

    private fun recordTransition(
        from: ExecutionModeState,
        to: ExecutionModeState,
        reason: String,
    ) {
        transitionLog.add(
            TransitionRecord(
                timestampMs = System.currentTimeMillis(),
                from = from,
                to = to,
                reason = reason,
            ),
        )
        while (transitionLog.size > MAX_TRANSITION_LOG) {
            runCatching { transitionLog.removeAt(0) }
        }
    }
}
