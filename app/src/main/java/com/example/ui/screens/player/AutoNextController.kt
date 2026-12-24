package com.example.ui.screens.player

import com.example.domain.model.EpisodeItem

sealed interface AutoNextState {
    data object Hidden : AutoNextState
    data class Countdown(val nextEpisodeNumber: Int, val secondsRemaining: Int) : AutoNextState
    data object Cancelled : AutoNextState
    data class Execute(val nextEpisodeNumber: Int) : AutoNextState
}

/**
 * Máquina de estados pura para "Siguiente episodio" y resolución segura del siguiente número
 * existente en el catálogo (nunca inventa `current + 1` si no existe).
 */
class AutoNextController {

    private var episodeNumber: Int = 0
    private var cancelledForEpisode: Boolean = false
    private var executedForEpisode: Boolean = false

    fun resetForEpisode(episodeNumber: Int) {
        if (this.episodeNumber != episodeNumber) {
            this.episodeNumber = episodeNumber
            cancelledForEpisode = false
            executedForEpisode = false
        }
    }

    fun cancelCurrent() {
        cancelledForEpisode = true
    }

    fun evaluate(
        currentEpisodeNumber: Int,
        episodes: List<EpisodeItem>,
        autoPlayNext: Boolean,
        positionMs: Long,
        durationMs: Long,
        ended: Boolean,
        isMainContent: Boolean = durationMs >= MIN_MAIN_CONTENT_DURATION_MS,
    ): AutoNextState {
        resetForEpisode(currentEpisodeNumber)
        if (!autoPlayNext) return AutoNextState.Hidden
        val nextEpisode = findNextEpisodeNumber(episodes, currentEpisodeNumber) ?: return AutoNextState.Hidden
        if (cancelledForEpisode) return AutoNextState.Cancelled
        if (executedForEpisode) return AutoNextState.Hidden
        if (!isMainContent) return AutoNextState.Hidden

        if (ended) {
            executedForEpisode = true
            return AutoNextState.Execute(nextEpisode)
        }

        if (durationMs > MIN_MAIN_CONTENT_DURATION_MS && positionMs >= 0L) {
            val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
            if (remainingMs <= COUNTDOWN_WINDOW_MS) {
                val secs = ((remainingMs + 999L) / 1000L).toInt().coerceIn(1, 10)
                return AutoNextState.Countdown(nextEpisodeNumber = nextEpisode, secondsRemaining = secs)
            }
        }
        return AutoNextState.Hidden
    }

    fun canCancel(): Boolean = !cancelledForEpisode

    companion object {
        const val MIN_MAIN_CONTENT_DURATION_MS = 30_000L
        const val COUNTDOWN_WINDOW_MS = 10_000L

        /**
         * Devuelve el primer episodio en [episodes] cuyo número sea estrictamente mayor a [currentEpisodeNumber].
         * Si la lista está vacía o no existe episodio posterior, devuelve null.
         */
        fun findNextEpisodeNumber(episodes: List<EpisodeItem>, currentEpisodeNumber: Int): Int? =
            episodes
                .asSequence()
                .map { it.number }
                .filter { it > currentEpisodeNumber }
                .minOrNull()
    }
}
