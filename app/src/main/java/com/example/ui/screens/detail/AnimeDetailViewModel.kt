package com.example.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.concurrency.AppDispatchers
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.repository.AnimeRepository
import com.example.domain.model.AnimeDetail
import com.example.domain.model.AudioTrackType
import com.example.domain.model.EpisodeItem
import com.example.domain.model.EpisodeSources
import com.example.domain.model.WatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EpisodeDownloadsState(
    val episodeNumber: Int,
    val isLoading: Boolean = true,
    val sources: EpisodeSources? = null,
    val selectedAudio: AudioTrackType = AudioTrackType.SUB,
    val errorMessage: String? = null,
)

data class AnimeDetailUiState(
    val isLoading: Boolean = true,
    val detail: AnimeDetail? = null,
    val errorMessage: String? = null,
    val selectedRangeIndex: Int = 0,
    val downloadsState: EpisodeDownloadsState? = null,
)

class AnimeDetailViewModel(
    private val slug: String,
    private val repository: AnimeRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnimeDetailUiState())
    val uiState: StateFlow<AnimeDetailUiState> = _uiState.asStateFlow()

    private var detailJob: Job? = null
    private var downloadsJob: Job? = null

    val savedEntry: StateFlow<SavedAnimeEntity?> = repository.observeSavedEntry(slug)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val episodeProgressMap: StateFlow<Map<Int, WatchHistoryEntity>> =
        repository.observeHistoryForSlug(slug)
            .map { list -> list.associateBy { it.episodeNumber } }
            .flowOn(AppDispatchers.compute)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    init {
        loadDetail()
    }

    fun loadDetail(bypassCache: Boolean = false) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val detail = repository.fetchAnimeDetail(slug, bypassCache = bypassCache)
                // If anime has 0 episodes in list (e.g. a movie), synthesize Episode 1 so it can always be played
                val normalized = if (detail.episodes.isEmpty()) {
                    val ep1Thumb = detail.id.takeIf { it.isNotBlank() && it != "0" && it.all(Char::isDigit) }
                        ?.let { "https://cdn.animeav1.com/screenshots/$it/1.jpg" }
                    detail.copy(
                        episodesCount = detail.episodesCount.coerceAtLeast(1),
                        episodes = listOf(EpisodeItem(id = 1, number = 1, thumbnailUrl = ep1Thumb)),
                    )
                } else {
                    detail
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        detail = normalized,
                        errorMessage = null,
                    )
                }
                val (recommendedEp, _) = computeRecommendedEpisode(normalized, episodeProgressMap.value)
                launch {
                    repository.prewarmEpisodeSilently(
                        slug = slug,
                        episodeNumber = recommendedEp,
                        preloadMedia = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "No se pudo extraer la ficha del anime.",
                    )
                }
            }
        }
    }

    fun selectRangeIndex(index: Int) {
        _uiState.update { it.copy(selectedRangeIndex = index) }
    }

    fun setWatchStatus(status: WatchStatus) {
        val detail = _uiState.value.detail ?: return
        viewModelScope.launch {
            val current = savedEntry.value
            if (current != null && current.watchStatus == status.name) {
                repository.removeSavedAnime(detail.slug)
            } else {
                repository.saveAnimeWithStatus(detail, status)
            }
        }
    }

    fun openEpisodeDownloads(episodeNumber: Int, bypassCache: Boolean = false) {
        downloadsJob?.cancel()
        downloadsJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadsState = EpisodeDownloadsState(
                        episodeNumber = episodeNumber,
                        isLoading = true,
                    ),
                )
            }
            try {
                val preferred = repository.settingsFlow.first().preferredAudio
                val sources = repository.fetchEpisodeSources(
                    slug = slug,
                    episodeNumber = episodeNumber,
                    bypassCache = bypassCache,
                )
                val defaultAudio = when {
                    sources.downloadsFor(preferred).isNotEmpty() -> preferred
                    sources.subDownloads.isNotEmpty() -> AudioTrackType.SUB
                    sources.dubDownloads.isNotEmpty() -> AudioTrackType.DUB
                    else -> preferred
                }
                _uiState.update {
                    it.copy(
                        downloadsState = EpisodeDownloadsState(
                            episodeNumber = episodeNumber,
                            isLoading = false,
                            sources = sources,
                            selectedAudio = defaultAudio,
                            errorMessage = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                _uiState.update {
                    it.copy(
                        downloadsState = EpisodeDownloadsState(
                            episodeNumber = episodeNumber,
                            isLoading = false,
                            errorMessage = err.message ?: "No se pudieron obtener los enlaces de descarga.",
                        ),
                    )
                }
            }
        }
    }

    fun retryEpisodeDownloads() {
        val ep = _uiState.value.downloadsState?.episodeNumber ?: return
        openEpisodeDownloads(ep, bypassCache = true)
    }

    fun selectDownloadAudio(audio: AudioTrackType) {
        _uiState.update { st ->
            val current = st.downloadsState ?: return@update st
            st.copy(downloadsState = current.copy(selectedAudio = audio))
        }
    }

    fun dismissEpisodeDownloads() {
        downloadsJob?.cancel()
        downloadsJob = null
        _uiState.update { it.copy(downloadsState = null) }
    }

    fun computeRecommendedEpisode(
        detail: AnimeDetail,
        progressMap: Map<Int, WatchHistoryEntity>,
    ): Pair<Int, Boolean> {
        val latest = progressMap.values.maxByOrNull { it.watchedAt }
        if (latest == null) {
            return (detail.episodes.firstOrNull()?.number ?: 1) to false
        }
        return if (latest.completed) {
            val next = detail.episodes.firstOrNull { it.number > latest.episodeNumber }?.number
                ?: latest.episodeNumber
            next to true
        } else {
            latest.episodeNumber to true
        }
    }

    companion object {
        fun factory(slug: String, repository: AnimeRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AnimeDetailViewModel(slug, repository) as T
                }
            }
    }
}
