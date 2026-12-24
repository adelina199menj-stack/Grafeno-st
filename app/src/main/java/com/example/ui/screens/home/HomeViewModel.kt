package com.example.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.concurrency.AppDispatchers
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.repository.AnimeRepository
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.AnimeSummary
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogSortOrder
import com.example.domain.model.PaginationInfo
import com.example.domain.model.WatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

data class HomeUiState(
    val selectedCategory: AnimeCategory = AnimeCategory.ALL,
    val selectedGenre: AnimeGenreFilter = AnimeGenreFilter.ALL,
    val selectedStatus: AnimeStatusFilter = AnimeStatusFilter.ALL,
    val selectedSortOrder: CatalogSortOrder = CatalogSortOrder.DEFAULT,
    val activeLaneTitle: String? = null,
    val isExploreAllGrid: Boolean = false,
    val isFiltersExpanded: Boolean = false,
    val searchQuery: String = "",
    val heroItems: List<AnimeSummary> = emptyList(),
    val isHeroLoading: Boolean = true,
    val heroErrorMessage: String? = null,
    val lanes: List<HomeLaneState> = HomeLaneId.entries.map { HomeLaneState(id = it) },
    val isGridLoading: Boolean = false,
    val isGridLoadingMore: Boolean = false,
    val gridItems: List<AnimeSummary> = emptyList(),
    val gridPagination: PaginationInfo = PaginationInfo(1, 20, 1, 0),
    val gridErrorMessage: String? = null,
    val compactGrid: Boolean = false,
) {
    val displayMode: HomeDisplayMode
        get() = if (
            !isExploreAllGrid &&
            searchQuery.isBlank() &&
            selectedCategory == AnimeCategory.ALL &&
            selectedGenre == AnimeGenreFilter.ALL &&
            selectedStatus == AnimeStatusFilter.ALL &&
            selectedSortOrder == CatalogSortOrder.DEFAULT
        ) {
            HomeDisplayMode.CAROUSELS
        } else {
            HomeDisplayMode.FILTERED_GRID
        }
}

class HomeViewModel(
    private val repository: AnimeRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var gridJob: Job? = null
    private val laneJobs = ConcurrentHashMap<HomeLaneId, Job>()
    private val laneFetchGate = Semaphore(permits = 2)

    val continueWatching: StateFlow<List<ContinueWatchingItem>> = combine(
        repository.watchHistoryFlow,
        repository.savedAnimeFlow,
    ) { history, saved ->
        buildContinueWatchingList(history = history, saved = saved)
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedStatusBySlug: StateFlow<Map<String, SavedAnimeEntity>> = repository.savedAnimeFlow
        .map { list -> list.associateBy { it.slug } }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    init {
        viewModelScope.launch {
            repository.settingsFlow.collect { settings ->
                _uiState.update { it.copy(compactGrid = settings.compactGrid) }
            }
        }
        loadInitialDiscovery(bypassCache = false)
    }

    fun selectCategory(category: AnimeCategory) {
        val current = _uiState.value
        if (current.selectedCategory == category && !current.isExploreAllGrid && current.activeLaneTitle == null) return
        val nextSortOrder = if (category == AnimeCategory.ALL &&
            current.selectedGenre == AnimeGenreFilter.ALL &&
            current.selectedStatus == AnimeStatusFilter.ALL &&
            current.searchQuery.isBlank()
        ) {
            CatalogSortOrder.DEFAULT
        } else if (current.selectedSortOrder == CatalogSortOrder.DEFAULT) {
            CatalogSortOrder.POPULAR
        } else {
            current.selectedSortOrder
        }
        _uiState.update {
            it.copy(
                selectedCategory = category,
                selectedSortOrder = nextSortOrder,
                activeLaneTitle = null,
                isExploreAllGrid = false,
            )
        }
        if (_uiState.value.displayMode == HomeDisplayMode.FILTERED_GRID) {
            val matchingLane = HomeLaneId.entries.firstOrNull {
                it.category == category &&
                    it.genre == _uiState.value.selectedGenre &&
                    it.statusFilter == _uiState.value.selectedStatus &&
                    it.sortOrder == _uiState.value.selectedSortOrder &&
                    _uiState.value.searchQuery.isBlank()
            }
            val cachedLane = matchingLane?.let { id -> _uiState.value.lanes.firstOrNull { it.id == id } }
            if (cachedLane != null && cachedLane.status == LaneLoadStatus.READY && cachedLane.items.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        isGridLoading = false,
                        isGridLoadingMore = false,
                        gridItems = cachedLane.items,
                        gridPagination = cachedLane.pagination,
                        gridErrorMessage = null,
                    )
                }
            } else {
                loadFilteredGrid(reset = true)
            }
        }
    }

    fun selectGenre(genre: AnimeGenreFilter) {
        val current = _uiState.value
        if (current.selectedGenre == genre) return
        val nextSortOrder = if (genre == AnimeGenreFilter.ALL &&
            current.selectedCategory == AnimeCategory.ALL &&
            current.selectedStatus == AnimeStatusFilter.ALL &&
            current.searchQuery.isBlank() &&
            current.activeLaneTitle == null
        ) {
            CatalogSortOrder.DEFAULT
        } else if (current.selectedSortOrder == CatalogSortOrder.DEFAULT) {
            CatalogSortOrder.POPULAR
        } else {
            current.selectedSortOrder
        }
        _uiState.update {
            it.copy(
                selectedGenre = genre,
                selectedSortOrder = nextSortOrder,
                activeLaneTitle = null,
                isExploreAllGrid = false,
            )
        }
        if (_uiState.value.displayMode == HomeDisplayMode.FILTERED_GRID) {
            loadFilteredGrid(reset = true)
        }
    }

    fun selectStatus(status: AnimeStatusFilter) {
        val current = _uiState.value
        if (current.selectedStatus == status) return
        val nextSortOrder = if (status == AnimeStatusFilter.ALL &&
            current.selectedCategory == AnimeCategory.ALL &&
            current.selectedGenre == AnimeGenreFilter.ALL &&
            current.searchQuery.isBlank() &&
            current.activeLaneTitle == null
        ) {
            CatalogSortOrder.DEFAULT
        } else if (current.selectedSortOrder == CatalogSortOrder.DEFAULT) {
            CatalogSortOrder.POPULAR
        } else {
            current.selectedSortOrder
        }
        _uiState.update {
            it.copy(
                selectedStatus = status,
                selectedSortOrder = nextSortOrder,
                activeLaneTitle = null,
                isExploreAllGrid = false,
            )
        }
        if (_uiState.value.displayMode == HomeDisplayMode.FILTERED_GRID) {
            loadFilteredGrid(reset = true)
        }
    }

    fun selectSortOrder(sortOrder: CatalogSortOrder) {
        if (_uiState.value.selectedSortOrder == sortOrder) return
        _uiState.update {
            it.copy(
                selectedSortOrder = sortOrder,
                activeLaneTitle = null,
                isExploreAllGrid = false,
            )
        }
        if (_uiState.value.displayMode == HomeDisplayMode.FILTERED_GRID) {
            loadFilteredGrid(reset = true)
        }
    }

    fun openLaneAsGrid(laneId: HomeLaneId) {
        val laneState = _uiState.value.lanes.firstOrNull { it.id == laneId }
        val isExploreAll = laneId == HomeLaneId.POPULAR || laneId == HomeLaneId.LATEST_RELEASES || laneId == HomeLaneId.TOP_RATED
        _uiState.update {
            it.copy(
                selectedCategory = laneId.category,
                selectedGenre = laneId.genre,
                selectedStatus = laneId.statusFilter,
                selectedSortOrder = laneId.sortOrder,
                activeLaneTitle = laneId.title,
                isExploreAllGrid = isExploreAll,
                searchQuery = "",
                isFiltersExpanded = false,
                gridErrorMessage = null,
            )
        }
        if (laneState != null && laneState.status == LaneLoadStatus.READY && laneState.items.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    isGridLoading = false,
                    isGridLoadingMore = false,
                    gridItems = laneState.items,
                    gridPagination = laneState.pagination,
                    gridErrorMessage = null,
                )
            }
        } else {
            loadFilteredGrid(reset = true)
        }
    }

    fun resetToDiscovery() {
        gridJob?.cancel()
        _uiState.update {
            it.copy(
                selectedCategory = AnimeCategory.ALL,
                selectedGenre = AnimeGenreFilter.ALL,
                selectedStatus = AnimeStatusFilter.ALL,
                selectedSortOrder = CatalogSortOrder.DEFAULT,
                activeLaneTitle = null,
                isExploreAllGrid = false,
                searchQuery = "",
                isFiltersExpanded = false,
                gridErrorMessage = null,
            )
        }
    }

    fun toggleFiltersExpanded() {
        _uiState.update { it.copy(isFiltersExpanded = !it.isFiltersExpanded) }
    }

    fun toggleQuickSave(summary: AnimeSummary) {
        viewModelScope.launch {
            repository.toggleQuickSave(summary)
        }
    }

    fun refresh() {
        if (_uiState.value.displayMode == HomeDisplayMode.FILTERED_GRID) {
            loadFilteredGrid(reset = true, bypassCache = true)
        } else {
            loadInitialDiscovery(bypassCache = true)
        }
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isGridLoading || current.isGridLoadingMore) return
        if (current.gridPagination.currentPage >= current.gridPagination.totalPages) return
        loadFilteredGrid(reset = false)
    }

    fun ensureLaneLoaded(laneId: HomeLaneId) {
        val lane = _uiState.value.lanes.firstOrNull { it.id == laneId } ?: return
        if (lane.status == LaneLoadStatus.READY || lane.status == LaneLoadStatus.LOADING) return
        if (laneJobs[laneId]?.isActive == true) return
        loadLane(laneId, bypassCache = false)
    }

    fun retryLane(laneId: HomeLaneId) {
        laneJobs[laneId]?.cancel()
        loadLane(laneId, bypassCache = true)
    }

    private fun loadInitialDiscovery(bypassCache: Boolean) {
        val reloadIds = if (bypassCache) {
            _uiState.value.lanes
                .filter { it.id.loadOnStartup || it.status == LaneLoadStatus.READY || it.status == LaneLoadStatus.ERROR }
                .map { it.id }
        } else {
            HomeLaneId.entries.filter { it.loadOnStartup }
        }

        if (bypassCache) {
            laneJobs.values.forEach { it.cancel() }
            laneJobs.clear()
        }

        reloadIds.forEach { laneId ->
            loadLane(laneId, bypassCache = bypassCache)
        }
    }

    private fun loadLane(laneId: HomeLaneId, bypassCache: Boolean) {
        laneJobs[laneId]?.cancel()
        val job = viewModelScope.launch {
            updateLaneState(laneId) {
                it.copy(
                    status = LaneLoadStatus.LOADING,
                    errorMessage = null,
                )
            }
            if (laneId == HomeLaneId.POPULAR) {
                _uiState.update { it.copy(isHeroLoading = it.heroItems.isEmpty(), heroErrorMessage = null) }
            }

            try {
                val page = laneFetchGate.withPermit {
                    repository.fetchCatalog(
                        filter = CatalogFilterQuery(
                            category = laneId.category,
                            genre = laneId.genre,
                            year = laneId.year,
                            status = laneId.statusFilter,
                            sortOrder = laneId.sortOrder,
                            page = 1,
                        ),
                        bypassCache = bypassCache,
                    )
                }
                updateLaneState(laneId) {
                    it.copy(
                        status = LaneLoadStatus.READY,
                        items = page.items,
                        pagination = page.pagination,
                        errorMessage = null,
                    )
                }
                if (laneId == HomeLaneId.POPULAR) {
                    _uiState.update {
                        it.copy(
                            heroItems = page.items.take(5),
                            isHeroLoading = false,
                            heroErrorMessage = null,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                val msg = err.message ?: "No se pudo cargar ${laneId.title}"
                updateLaneState(laneId) {
                    it.copy(
                        status = LaneLoadStatus.ERROR,
                        errorMessage = msg,
                    )
                }
                if (laneId == HomeLaneId.POPULAR) {
                    _uiState.update {
                        it.copy(
                            isHeroLoading = false,
                            heroErrorMessage = msg,
                        )
                    }
                }
            } finally {
                laneJobs.remove(laneId)
            }
        }
        laneJobs[laneId] = job
    }

    private fun updateLaneState(
        laneId: HomeLaneId,
        transform: (HomeLaneState) -> HomeLaneState,
    ) {
        _uiState.update { state ->
            state.copy(
                lanes = state.lanes.map { existing ->
                    if (existing.id == laneId) transform(existing) else existing
                },
            )
        }
    }

    private fun loadFilteredGrid(reset: Boolean, bypassCache: Boolean = false) {
        if (reset) {
            gridJob?.cancel()
        } else if (gridJob?.isActive == true) {
            return
        }

        val snapshot = _uiState.value
        val nextPage = if (reset) 1 else snapshot.gridPagination.currentPage + 1
        val effectiveSortOrder = if (snapshot.selectedSortOrder == CatalogSortOrder.DEFAULT) {
            CatalogSortOrder.POPULAR
        } else {
            snapshot.selectedSortOrder
        }
        val requestFilter = CatalogFilterQuery(
            query = snapshot.searchQuery,
            category = snapshot.selectedCategory,
            genre = snapshot.selectedGenre,
            status = snapshot.selectedStatus,
            sortOrder = effectiveSortOrder,
            page = nextPage,
        )

        gridJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGridLoading = reset,
                    isGridLoadingMore = !reset,
                    gridErrorMessage = null,
                )
            }
            try {
                val page = repository.fetchCatalog(
                    filter = requestFilter,
                    bypassCache = bypassCache,
                )
                _uiState.update { state ->
                    val merged = if (reset) {
                        page.items
                    } else {
                        (state.gridItems + page.items).distinctBy { it.slug }
                    }
                    state.copy(
                        isGridLoading = false,
                        isGridLoadingMore = false,
                        gridItems = merged,
                        gridPagination = page.pagination,
                        gridErrorMessage = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        isGridLoading = false,
                        isGridLoadingMore = false,
                        gridErrorMessage = err.message ?: "No se pudo cargar el catálogo",
                    )
                }
            }
        }
    }

    companion object {
        fun buildContinueWatchingList(
            history: List<WatchHistoryEntity>,
            saved: List<SavedAnimeEntity>,
            maxItems: Int = 16,
        ): List<ContinueWatchingItem> {
            val savedBySlug = saved.associateBy { it.slug }
            val latestHistoryBySlug = history
                .groupBy { it.slug }
                .mapValues { (_, entries) -> entries.maxByOrNull { it.watchedAt }!! }

            val merged = mutableListOf<ContinueWatchingItem>()

            latestHistoryBySlug.values.forEach { entry ->
                val savedEntry = savedBySlug[entry.slug]
                val totalEpisodes = savedEntry?.episodesCount ?: 0
                val isSeriesCompleted = savedEntry?.watchStatus == WatchStatus.COMPLETED.name &&
                    totalEpisodes > 0 &&
                    entry.episodeNumber >= totalEpisodes &&
                    entry.completed

                if (!isSeriesCompleted) {
                    val isNextEp = entry.completed
                    val targetEp = if (isNextEp) entry.episodeNumber + 1 else entry.episodeNumber
                    val progress = if (isNextEp) {
                        0f
                    } else if (entry.durationMs > 0L) {
                        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0.04f, 1f)
                    } else {
                        0.15f
                    }
                    val subtitle = if (isNextEp) {
                        "Siguiente: Ep. $targetEp"
                    } else {
                        val remainingMs = (entry.durationMs - entry.positionMs).coerceAtLeast(0L)
                        val remainingMin = (remainingMs / 60_000L).toInt()
                        if (entry.durationMs > 0L && remainingMin > 0) {
                            "Ep. $targetEp • ${remainingMin}m rest."
                        } else {
                            "Reanudar Ep. $targetEp"
                        }
                    }

                    merged += ContinueWatchingItem(
                        slug = entry.slug,
                        animeTitle = entry.animeTitle,
                        posterUrl = entry.posterUrl,
                        categoryId = savedEntry?.categoryId ?: entry.categoryId,
                        targetEpisodeNumber = targetEp,
                        isNextEpisode = isNextEp,
                        subtitle = subtitle,
                        progressFraction = progress,
                        sortTimestampMs = entry.watchedAt,
                    )
                }
            }

            saved.forEach { item ->
                if (item.watchStatus == WatchStatus.WATCHING.name && item.slug !in latestHistoryBySlug) {
                    val targetEp = item.lastWatchedEpisode.coerceAtLeast(1)
                    val subtitle = if (item.lastWatchedEpisode > 0) {
                        "Viendo • Ep. $targetEp"
                    } else {
                        "En tu lista • Ep. 1"
                    }
                    merged += ContinueWatchingItem(
                        slug = item.slug,
                        animeTitle = item.title,
                        posterUrl = item.posterUrl,
                        categoryId = item.categoryId,
                        targetEpisodeNumber = targetEp,
                        isNextEpisode = item.lastWatchedEpisode > 0,
                        subtitle = subtitle,
                        progressFraction = 0f,
                        sortTimestampMs = maxOf(item.updatedAt, item.addedAt),
                    )
                }
            }

            return merged
                .sortedByDescending { it.sortTimestampMs }
                .take(maxItems)
        }

        fun factory(repository: AnimeRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(repository) as T
                }
            }
    }
}
