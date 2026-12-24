package com.example.modo_dex.ux

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Coalesces repeated D-pad LEFT/RIGHT seek presses into a single `seekTo()` call
 * after [debounceMs] (300 ms default), preventing MediaCodec decoder stalls on low-RAM TVs
 * while still exposing the immediate preview delta for responsive HUD feedback.
 */
class DpadSeekDebouncer(
    private val debounceMs: Long = 300L,
    private val onCommitSeek: (accumulatedDeltaMs: Long) -> Unit,
) {
    private var pendingDeltaMs: Long = 0L
    private var scheduledJob: Job? = null

    val pendingSeekDeltaMs: Long
        get() = pendingDeltaMs

    fun enqueue(deltaMs: Long, scope: CoroutineScope): Long {
        if (deltaMs == 0L) return pendingDeltaMs
        pendingDeltaMs += deltaMs
        scheduledJob?.cancel()
        val snapshot = pendingDeltaMs
        scheduledJob = scope.launch {
            delay(debounceMs)
            val commit = pendingDeltaMs
            pendingDeltaMs = 0L
            scheduledJob = null
            if (commit != 0L) {
                onCommitSeek(commit)
            }
        }
        return snapshot
    }

    fun flushNow(): Long {
        scheduledJob?.cancel()
        scheduledJob = null
        val commit = pendingDeltaMs
        pendingDeltaMs = 0L
        if (commit != 0L) {
            onCommitSeek(commit)
        }
        return commit
    }

    fun cancel() {
        scheduledJob?.cancel()
        scheduledJob = null
        pendingDeltaMs = 0L
    }
}
