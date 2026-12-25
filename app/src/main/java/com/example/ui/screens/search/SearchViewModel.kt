package com.example.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.concurrency.AppDispatchers
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.repository.AnimeRepository
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.AnimeSummary
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogSortOrder
import com.example.domain.model.PaginationInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val filter: CatalogFilterQuery = CatalogFilterQuery(),
    val providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    val isFiltersExpanded: Boolean = true,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val results: List<AnimeSummary> = emptyList(),
    val pagination: PaginationInfo = PaginationInfo(1, 20, 1, 0),
    val errorMessage: String? = null,
    val hasExecutedSearch: Boolean = false,
    val compactGrid: Boolean = false,
) {
    val showZeroState: Boolean
        get() = !hasExecutedSearch && !filter.hasAnyFilterOrQuery && results.isEmpty() && !isLoading
}

class SearchViewModel(
    private val repository: AnimeRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = repository.searchHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedStatusBySlug: StateFlow<Map<String, SavedAnimeEntity>> = repository.savedAnimeFlow
        .map { list -> list.associateBy { it.slug } }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private var searchJob: Job? = null
    private var debounceJob: Job? = null

    init {
        viewModelScope.launch {
            repository.settingsFlow.collect { settings ->
                _uiState.update { it.copy(compactGrid = settings.compactGrid) }
            }
        }
    }

    fun toggleFiltersExpanded() {
        _uiState.update { it.copy(isFiltersExpanded = !it.isFiltersExpanded) }
    }

    fun selectProvider(providerId: AnimeProviderId) {
        if (_uiState.value.providerId == providerId) return
        debounceJob?.cancel()
        searchJob?.cancel()
        _uiState.update {
            val filter = providerId.catalogFilterCapabilities.normalize(it.filter)
            it.copy(
                providerId = providerId,
                filter = filter,
                isLoading = false,
                isLoadingMore = false,
                results = emptyList(),
                pagination = PaginationInfo(1, 20, 1, 0),
                errorMessage = null,
                hasExecutedSearch = false,
            )
        }
        if (!providerId.supportsCatalog && _uiState.value.filter.query.isBlank()) return
        executeSearch(reset = true, recordHistory = false)
    }

    fun updateQuery(newQuery: String) {
        _uiState.update { state ->
            val shouldCollapseFilters = state.isFiltersExpanded &&
                newQuery.isNotEmpty() &&
                newQuery.length > state.filter.query.length
            state.copy(
                filter = state.providerId.catalogFilterCapabilities.normalize(
                    state.filter.copy(query = newQuery, page = 1),
                ),
                isFiltersExpanded = if (shouldCollapseFilters) false else state.isFiltersExpanded,
                errorMessage = null,
            )
        }
        debounceJob?.cancel()
        val trimmed = newQuery.trim()
        if (trimmed.isEmpty() && _uiState.value.filter.activeFilterCount == 0) {
            searchJob?.cancel()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    results = emptyList(),
                    pagination = PaginationInfo(1, 20, 1, 0),
                    hasExecutedSearch = false,
                    errorMessage = null,
                )
            }
            return
        }
        if (trimmed.length >= 2 || _uiState.value.filter.activeFilterCount > 0) {
            debounceJob = viewModelScope.launch {
                delay(360L)
                executeSearch(reset = true, recordHistory = false)
            }
        }
    }

    fun submitSearch(queryOverride: String? = null) {
        debounceJob?.cancel()
        if (queryOverride != null) {
            _uiState.update { state ->
                state.copy(
                    filter = state.providerId.catalogFilterCapabilities.normalize(
                        state.filter.copy(query = queryOverride, page = 1),
                    ),
                )
            }
        }
        val currentFilter = _uiState.value.filter
        if (!currentFilter.hasAnyFilterOrQuery) {
            applyFilterAndSearch(currentFilter.copy(sortOrder = CatalogSortOrder.POPULAR), recordHistory = true)
        } else {
            executeSearch(reset = true, recordHistory = true)
        }
    }

    fun selectCategory(category: AnimeCategory) {
        if (!_uiState.value.providerId.catalogFilterCapabilities.supportsCategory) return
        val current = _uiState.value.filter
        if (current.category == category) return
        applyFilterAndSearch(current.copy(category = category, page = 1), recordHistory = true)
    }

    fun selectGenre(genre: AnimeGenreFilter) {
        val state = _uiState.value
        val capabilities = state.providerId.catalogFilterCapabilities
        if (!capabilities.supportsGenre ||
            (state.filter.query.isNotBlank() && !capabilities.supportsGenreWithSearch)
        ) return
        val current = _uiState.value.filter
        if (current.genre == genre) return
        applyFilterAndSearch(current.copy(genre = genre, page = 1), recordHistory = true)
    }

    fun selectYear(year: Int?) {
        if (!_uiState.value.providerId.catalogFilterCapabilities.supportsYear) return
        val current = _uiState.value.filter
        if (current.year == year) return
        applyFilterAndSearch(current.copy(year = year, page = 1), recordHistory = true)
    }

    fun selectStatus(status: AnimeStatusFilter) {
        if (!_uiState.value.providerId.catalogFilterCapabilities.supportsStatus) return
        val current = _uiState.value.filter
        if (current.status == status) return
        applyFilterAndSearch(current.copy(status = status, page = 1), recordHistory = true)
    }

    fun selectSortOrder(sortOrder: CatalogSortOrder) {
        if (!_uiState.value.providerId.catalogFilterCapabilities.supportsSortOrder) return
        val current = _uiState.value.filter
        if (current.sortOrder == sortOrder) return
        applyFilterAndSearch(current.copy(sortOrder = sortOrder, page = 1), recordHistory = true)
    }

    fun applyQuickPreset(
        category: AnimeCategory = AnimeCategory.ALL,
        genre: AnimeGenreFilter = AnimeGenreFilter.ALL,
        year: Int? = null,
        status: AnimeStatusFilter = AnimeStatusFilter.ALL,
        sortOrder: CatalogSortOrder = CatalogSortOrder.DEFAULT,
    ) {
        val presetFilter = CatalogFilterQuery(
            query = _uiState.value.filter.query,
            category = category,
            genre = genre,
            year = year,
            status = status,
            sortOrder = sortOrder,
            page = 1,
        )
        applyFilterAndSearch(presetFilter, recordHistory = true, collapseFilters = true)
    }

    fun restoreSearchHistory(entry: SearchHistoryEntity) {
        val restored = CatalogFilterQuery(
            query = entry.queryText,
            category = AnimeCategory.entries.firstOrNull { it.querySlug == entry.categorySlug } ?: AnimeCategory.ALL,
            genre = AnimeGenreFilter.fromQuerySlug(entry.genreSlug),
            year = entry.year,
            status = AnimeStatusFilter.fromQueryParam(entry.statusParam),
            sortOrder = CatalogSortOrder.fromQueryParam(entry.sortOrderParam),
            page = 1,
        )
        applyFilterAndSearch(restored, recordHistory = true, collapseFilters = true)
    }

    fun deleteHistoryEntry(queryKey: String) {
        viewModelScope.launch {
            repository.deleteSearchHistoryEntry(queryKey)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearSearchHistory()
        }
    }

    fun clearAllFilters() {
        debounceJob?.cancel()
        searchJob?.cancel()
        _uiState.update { state ->
            state.copy(
                filter = CatalogFilterQuery(),
                isLoading = false,
                isLoadingMore = false,
                results = emptyList(),
                pagination = PaginationInfo(1, 20, 1, 0),
                errorMessage = null,
                hasExecutedSearch = false,
            )
        }
    }

    fun refresh() {
        if (_uiState.value.filter.hasAnyFilterOrQuery || _uiState.value.hasExecutedSearch) {
            executeSearch(reset = true, bypassCache = true, recordHistory = false)
        }
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore) return
        if (!current.providerId.catalogFilterCapabilities.supportsPage(current.filter.query)) return
        if (current.pagination.currentPage >= current.pagination.totalPages) return
        executeSearch(reset = false, bypassCache = false, recordHistory = false)
    }

    private fun applyFilterAndSearch(
        nextFilter: CatalogFilterQuery,
        recordHistory: Boolean,
        collapseFilters: Boolean = false,
    ) {
        debounceJob?.cancel()
        val providerId = _uiState.value.providerId
        val normalizedFilter = providerId.catalogFilterCapabilities.normalize(nextFilter)
        _uiState.update {
            it.copy(
                filter = normalizedFilter,
                isFiltersExpanded = if (collapseFilters) false else it.isFiltersExpanded,
                errorMessage = null,
            )
        }
        if (!normalizedFilter.hasAnyFilterOrQuery ||
            (!providerId.supportsCatalog && normalizedFilter.query.isBlank())
        ) {
            searchJob?.cancel()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    results = emptyList(),
                    pagination = PaginationInfo(1, 20, 1, 0),
                    hasExecutedSearch = false,
                )
            }
            return
        }
        executeSearch(reset = true, recordHistory = recordHistory)
    }

    private fun executeSearch(
        reset: Boolean,
        bypassCache: Boolean = false,
        recordHistory: Boolean = false,
    ) {
        if (reset) {
            searchJob?.cancel()
        } else if (searchJob?.isActive == true) {
            return
        }

        val current = _uiState.value
        if (!current.providerId.catalogFilterCapabilities.supportsPage(current.filter.query) && !reset) return
        val targetPage = if (reset) 1 else current.pagination.currentPage + 1
        val requestFilter = current.providerId.catalogFilterCapabilities.normalize(current.filter.copy(
            query = current.filter.query.trim(),
            page = targetPage,
        ))

        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = reset,
                    isLoadingMore = !reset,
                    errorMessage = null,
                    hasExecutedSearch = true,
                )
            }
            try {
                val page = repository.fetchCatalog(
                    providerId = current.providerId,
                    filter = requestFilter,
                    bypassCache = bypassCache,
                )
                // Guard against stale responses if user mutated filters concurrently
                val activeNow = _uiState.value.filter.copy(query = _uiState.value.filter.query.trim(), page = targetPage)
                if (activeNow != requestFilter || _uiState.value.providerId != current.providerId) return@launch

                _uiState.update { state ->
                    val merged = if (reset) {
                        page.items
                    } else {
                        (state.results + page.items).distinctBy { it.sourceKey }
                    }
                    state.copy(
                        filter = state.filter.copy(page = page.pagination.currentPage),
                        isLoading = false,
                        isLoadingMore = false,
                        results = merged,
                        pagination = page.pagination,
                        errorMessage = null,
                        hasExecutedSearch = true,
                    )
                }

                if (recordHistory && reset && requestFilter.hasAnyFilterOrQuery) {
                    repository.recordSearchHistory(requestFilter)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                if (_uiState.value.providerId != current.providerId) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        errorMessage = err.message ?: "No se pudo completar la búsqueda",
                        hasExecutedSearch = true,
                    )
                }
            }
        }
    }

    companion object {
        fun factory(repository: AnimeRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SearchViewModel(repository) as T
                }
            }
    }
}
