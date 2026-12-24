package com.example.ui.screens.player

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

/**
 * Rastreador serializado de sesiones de reproducción.
 * - Usa reloj monotónico para intervalos y reloj de pared únicamente para timestamps persistidos.
 * - Garantiza un solo INSERT por segmento de sesión aunque coincidan flushes periódicos, pausa y salida.
 */
class PlaybackSessionTracker(
    private val monotonicMs: () -> Long,
    private val wallClockMs: () -> Long,
    private val persistSegment: suspend (SegmentWrite) -> Long?,
) {
    data class SegmentWrite(
        val existingSessionId: Long?,
        val episode: Int,
        val startedAtMs: Long,
        val endedAtMs: Long,
        val watchedDurationMs: Long,
        val playbackSpeed: Float,
        val syncToCloud: Boolean,
    )

    private val stateLock = Any()
    private val writeMutex = Mutex()

    private var activeSegmentKey: Long = 0L
    private var activeSessionId: Long? = null
    private var activeSessionStartWallMs: Long = 0L
    private var activeSessionStartMonoMs: Long = 0L
    private var activeSessionWatchedMs: Long = 0L
    private var activeSessionSpeed: Float = 1.0f
    private var activeSessionEpisode: Int = 0
    private var lastFlushMonoMs: Long = 0L

    private data class FlushTask(
        val segmentKey: Long,
        val episode: Int,
        val startedAtMs: Long,
        val endedAtMs: Long,
        val watchedDurationMs: Long,
        val playbackSpeed: Float,
        val resetAfter: Boolean,
    )

    private fun pendingWriteForLocked(
        nowMono: Long,
        nowWall: Long,
        resetAfter: Boolean,
    ): FlushTask? {
        val watched = activeSessionWatchedMs
        val startWall = activeSessionStartWallMs
        val key = activeSegmentKey
        val episode = activeSessionEpisode
        val speed = activeSessionSpeed

        if (watched < MIN_PERSIST_MS || startWall <= 0L) {
            if (resetAfter) {
                resetLocked()
            }
            return null
        }

        lastFlushMonoMs = nowMono
        val task = FlushTask(
            segmentKey = key,
            episode = episode,
            startedAtMs = startWall,
            endedAtMs = nowWall,
            watchedDurationMs = watched,
            playbackSpeed = speed,
            resetAfter = resetAfter,
        )
        if (resetAfter) {
            resetLocked()
        }
        return task
    }

    private fun resetLocked() {
        activeSegmentKey++
        activeSessionId = null
        activeSessionStartWallMs = 0L
        activeSessionStartMonoMs = 0L
        activeSessionWatchedMs = 0L
        lastFlushMonoMs = 0L
    }

    fun setEpisode(episodeNumber: Int): Boolean {
        synchronized(stateLock) {
            if (activeSessionEpisode == episodeNumber) return false
            return activeSessionWatchedMs > 0L
        }
    }

    private var pendingFlushTask: FlushTask? = null
    private var pendingRotateTask: FlushTask? = null

    /**
     * Lightweight synchronous tick recorder. Returns true only when a coroutine must be
     * launched to call [drainPendingFlush] (episode/speed rotation or periodic 10 s flush).
     */
    fun recordTickNeedsFlush(episodeNumber: Int, deltaMs: Long, playbackSpeed: Float): Boolean {
        if (deltaMs <= 0L || deltaMs > MAX_TICK_DELTA_MS) return false
        val nowMono = monotonicMs()
        val nowWall = wallClockMs()
        synchronized(stateLock) {
            val changedContext = activeSessionEpisode != episodeNumber ||
                (activeSessionWatchedMs > 0L && abs(activeSessionSpeed - playbackSpeed) > 0.01f)
            if (changedContext) {
                pendingRotateTask = pendingWriteForLocked(nowMono, nowWall, resetAfter = true)
                activeSessionEpisode = episodeNumber
            }
            if (activeSessionStartWallMs == 0L) {
                activeSessionStartWallMs = nowWall
                activeSessionStartMonoMs = nowMono
                activeSessionSpeed = playbackSpeed
                activeSessionEpisode = episodeNumber
                lastFlushMonoMs = nowMono
            }
            activeSessionWatchedMs += deltaMs
            activeSessionSpeed = playbackSpeed

            if (activeSessionWatchedMs >= MIN_PERSIST_MS && (nowMono - lastFlushMonoMs) >= PERIODIC_FLUSH_INTERVAL_MS) {
                pendingFlushTask = pendingWriteForLocked(nowMono, nowWall, resetAfter = false)
            }
            return pendingRotateTask != null || pendingFlushTask != null
        }
    }

    suspend fun drainPendingFlush() {
        val (rotateTask, periodicTask) = synchronized(stateLock) {
            val pair = pendingRotateTask to pendingFlushTask
            pendingRotateTask = null
            pendingFlushTask = null
            pair
        }
        rotateTask?.let { executeSerialized(it) }
        periodicTask?.let { executeSerialized(it) }
    }

    suspend fun onTick(episodeNumber: Int, deltaMs: Long, playbackSpeed: Float) {
        if (recordTickNeedsFlush(episodeNumber, deltaMs, playbackSpeed)) {
            drainPendingFlush()
        }
    }

    suspend fun flush(resetSegment: Boolean) {
        val nowMono = monotonicMs()
        val nowWall = wallClockMs()
        val task = synchronized(stateLock) {
            pendingWriteForLocked(nowMono, nowWall, resetAfter = resetSegment)
        } ?: return
        executeSerialized(task)
    }

    /**
     * Captura sincrónicamente cualquier segmento pendiente para persistirlo fuera del `viewModelScope` en `onCleared()`.
     */
    fun capturePendingOnClear(): SegmentWrite? {
        val nowMono = monotonicMs()
        val nowWall = wallClockMs()
        return synchronized(stateLock) {
            val task = pendingWriteForLocked(nowMono, nowWall, resetAfter = true) ?: return@synchronized null
            val existingId = if (task.segmentKey == lastPersistedSegmentKey) {
                lastPersistedSessionId
            } else {
                activeSessionId
            }
            SegmentWrite(
                existingSessionId = existingId,
                episode = task.episode,
                startedAtMs = task.startedAtMs,
                endedAtMs = task.endedAtMs,
                watchedDurationMs = task.watchedDurationMs,
                playbackSpeed = task.playbackSpeed,
                syncToCloud = true,
            )
        }
    }

    private var lastPersistedSegmentKey: Long = -1L
    private var lastPersistedSessionId: Long? = null

    private suspend fun executeSerialized(task: FlushTask) {
        writeMutex.withLock {
            val existingId = synchronized(stateLock) {
                if (task.segmentKey == lastPersistedSegmentKey) {
                    lastPersistedSessionId
                } else if (task.segmentKey == activeSegmentKey) {
                    activeSessionId
                } else {
                    null
                }
            }
            val writtenId = persistSegment(
                SegmentWrite(
                    existingSessionId = existingId,
                    episode = task.episode,
                    startedAtMs = task.startedAtMs,
                    endedAtMs = task.endedAtMs,
                    watchedDurationMs = task.watchedDurationMs,
                    playbackSpeed = task.playbackSpeed,
                    syncToCloud = task.resetAfter,
                ),
            )
            if (writtenId != null && writtenId > 0L) {
                synchronized(stateLock) {
                    lastPersistedSegmentKey = task.segmentKey
                    lastPersistedSessionId = writtenId
                    if (!task.resetAfter && task.segmentKey == activeSegmentKey) {
                        activeSessionId = writtenId
                    }
                }
            }
        }
    }

    companion object {
        const val MIN_PERSIST_MS = 1_000L
        const val PERIODIC_FLUSH_INTERVAL_MS = 10_000L
        const val MAX_TICK_DELTA_MS = 10_000L
    }
}
