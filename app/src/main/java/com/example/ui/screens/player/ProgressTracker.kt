package com.example.ui.screens.player

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Fuente única de verdad en memoria para posición y duración por episodio,
 * con protección contra sobrescrituras por anuncios breves o ticks previos al resume.
 */
class ProgressTracker(
    private val minMainContentDurationMs: Long = DEFAULT_MIN_MAIN_CONTENT_DURATION_MS,
) {
    private val positionsMs = ConcurrentHashMap<Int, Long>()
    private val durationsMs = ConcurrentHashMap<Int, Long>()
    private val pendingResumeTargetMs = ConcurrentHashMap<Int, Long>()

    fun seedFromStorage(episodeNumber: Int, savedPositionMs: Long, durationMs: Long = 0L) {
        val safePos = savedPositionMs.coerceAtLeast(0L)
        if (safePos > 0L) {
            positionsMs[episodeNumber] = safePos
            if (safePos > RESUME_GUARD_THRESHOLD_MS) {
                pendingResumeTargetMs[episodeNumber] = safePos
            } else {
                pendingResumeTargetMs.remove(episodeNumber)
            }
        }
        if (durationMs > 0L) {
            durationsMs[episodeNumber] = durationMs
        }
    }

    fun getPositionMs(episodeNumber: Int): Long = positionsMs[episodeNumber] ?: 0L

    fun getDurationMs(episodeNumber: Int): Long = durationsMs[episodeNumber] ?: 0L

    fun isResumePending(episodeNumber: Int): Boolean = pendingResumeTargetMs.containsKey(episodeNumber)

    fun clearPendingResume(episodeNumber: Int) {
        pendingResumeTargetMs.remove(episodeNumber)
    }

    /**
     * Evalúa si un tick en vivo es confiable para actualizar progreso y persistirse.
     * Descarta:
     *  - Duraciones menores al umbral de contenido principal (evita anuncios pre-roll).
     *  - Posiciones tempranas (<=2s) si existe progreso previo >5s.
     *  - Ticks lejanos al objetivo de reanudación pendiente hasta que el seek confirme.
     */
    fun recordLivePosition(
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
        isEmbedMode: Boolean = false,
    ): Boolean {
        val safePos = positionMs.coerceAtLeast(0L)
        if (isEmbedMode && durationMs in 1L until minMainContentDurationMs) {
            return false
        }
        if (durationMs > 0L) {
            durationsMs[episodeNumber] = durationMs
        }

        val pendingTarget = pendingResumeTargetMs[episodeNumber]
        if (pendingTarget != null) {
            val reachedTarget = abs(safePos - pendingTarget) <= RESUME_CONFIRM_TOLERANCE_MS ||
                safePos >= pendingTarget
            if (reachedTarget) {
                pendingResumeTargetMs.remove(episodeNumber)
            } else {
                return false
            }
        }

        val prev = positionsMs[episodeNumber] ?: 0L
        if (safePos <= EARLY_POS_GUARD_MS && prev > RESUME_GUARD_THRESHOLD_MS) {
            return false
        }
        if (safePos > 0L) {
            positionsMs[episodeNumber] = safePos
            return true
        }
        return false
    }

    fun recordExplicitSeek(
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
    ): Long {
        val safePos = positionMs.coerceAtLeast(0L)
        val effectiveDur = if (durationMs > 0L) {
            durationsMs[episodeNumber] = durationMs
            durationMs
        } else {
            durationsMs[episodeNumber] ?: 0L
        }
        val clamped = if (effectiveDur > 0L) safePos.coerceIn(0L, effectiveDur) else safePos
        pendingResumeTargetMs.remove(episodeNumber)
        positionsMs[episodeNumber] = clamped
        return clamped
    }

    fun canPersist(
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
        allowResetToStart: Boolean,
        isEmbedMode: Boolean,
    ): Boolean {
        if (allowResetToStart) return true
        if (positionMs <= 0L) return false
        if (isEmbedMode && durationMs in 1L until minMainContentDurationMs) return false
        if (pendingResumeTargetMs.containsKey(episodeNumber)) return false
        val known = positionsMs[episodeNumber] ?: 0L
        if (positionMs <= EARLY_POS_GUARD_MS && known > RESUME_GUARD_THRESHOLD_MS) return false
        return true
    }

    fun resolvePreservedPosition(
        episodeNumber: Int,
        reportedPositionMs: Long,
        fallbackStatePositionMs: Long,
    ): Long {
        val memPos = positionsMs[episodeNumber] ?: 0L
        val pending = pendingResumeTargetMs[episodeNumber] ?: 0L
        return when {
            pending > RESUME_GUARD_THRESHOLD_MS && reportedPositionMs <= EARLY_POS_GUARD_MS -> pending
            reportedPositionMs > RESUME_GUARD_THRESHOLD_MS -> reportedPositionMs
            memPos > RESUME_GUARD_THRESHOLD_MS -> memPos
            fallbackStatePositionMs > RESUME_GUARD_THRESHOLD_MS -> fallbackStatePositionMs
            else -> maxOf(reportedPositionMs, memPos, fallbackStatePositionMs).coerceAtLeast(0L)
        }
    }

    companion object {
        const val DEFAULT_MIN_MAIN_CONTENT_DURATION_MS = 60_000L
        const val RESUME_GUARD_THRESHOLD_MS = 3_000L
        const val EARLY_POS_GUARD_MS = 2_000L
        const val RESUME_CONFIRM_TOLERANCE_MS = 6_000L
    }
}
