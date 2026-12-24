package com.example.ui.screens.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.concurrency.AppDispatchers
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.repository.AnimeRepository
import com.example.domain.model.WatchStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

enum class CollectionSection(val label: String) {
    SAVED("Guardados"),
    HISTORY("Historial"),
}

enum class CollectionSort(val label: String) {
    RECENT("Recientes"),
    TITLE("Título A–Z"),
    SCORE("Puntuación"),
}

enum class HistoryDayBucket(val label: String) {
    TODAY("Hoy"),
    YESTERDAY("Ayer"),
    EARLIER("Anteriores"),
}

data class HistoryGroup(
    val bucket: HistoryDayBucket,
    val entries: List<WatchHistoryEntity>,
)

data class CollectionUiState(
    val activeSection: CollectionSection = CollectionSection.SAVED,
    val selectedStatusFilter: WatchStatus? = null,
    val sortBy: CollectionSort = CollectionSort.RECENT,
    val localFilterQuery: String = "",
    val allSavedCount: Int = 0,
    val watchingCount: Int = 0,
    val planCount: Int = 0,
    val completedCount: Int = 0,
    val savedItems: List<SavedAnimeEntity> = emptyList(),
    val historyCount: Int = 0,
    val historyGroups: List<HistoryGroup> = emptyList(),
)

private data class CollectionControls(
    val section: CollectionSection = CollectionSection.SAVED,
    val statusFilter: WatchStatus? = null,
    val sortBy: CollectionSort = CollectionSort.RECENT,
    val query: String = "",
)

class CollectionViewModel(
    private val repository: AnimeRepository,
) : ViewModel() {

    private val controls = MutableStateFlow(CollectionControls())

    val uiState: StateFlow<CollectionUiState> = combine(
        controls,
        repository.savedAnimeFlow,
        repository.watchHistoryFlow,
    ) { ctrl, saved, history ->
        val normalizedQuery = ctrl.query.trim().lowercase()

        val filteredSaved = saved
            .asSequence()
            .filter { entity ->
                ctrl.statusFilter == null || entity.watchStatus == ctrl.statusFilter.name
            }
            .filter { entity ->
                normalizedQuery.isEmpty() ||
                    entity.title.lowercase().contains(normalizedQuery) ||
                    entity.categoryName.lowercase().contains(normalizedQuery)
            }
            .toList()
            .let { list ->
                when (ctrl.sortBy) {
                    CollectionSort.RECENT -> list.sortedByDescending { maxOf(it.updatedAt, it.addedAt) }
                    CollectionSort.TITLE -> list.sortedBy { it.title.lowercase() }
                    CollectionSort.SCORE -> list.sortedWith(
                        compareByDescending<SavedAnimeEntity> { it.score ?: -1.0 }
                            .thenByDescending { it.updatedAt },
                    )
                }
            }

        val filteredHistory = history
            .filter { entry ->
                normalizedQuery.isEmpty() || entry.animeTitle.lowercase().contains(normalizedQuery)
            }
            .sortedByDescending { it.watchedAt }

        CollectionUiState(
            activeSection = ctrl.section,
            selectedStatusFilter = ctrl.statusFilter,
            sortBy = ctrl.sortBy,
            localFilterQuery = ctrl.query,
            allSavedCount = saved.size,
            watchingCount = saved.count { it.watchStatus == WatchStatus.WATCHING.name },
            planCount = saved.count { it.watchStatus == WatchStatus.PLAN_TO_WATCH.name },
            completedCount = saved.count { it.watchStatus == WatchStatus.COMPLETED.name },
            savedItems = filteredSaved,
            historyCount = history.size,
            historyGroups = groupHistoryByDay(filteredHistory),
        )
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CollectionUiState())

    fun selectSection(section: CollectionSection) {
        controls.update { it.copy(section = section) }
    }

    fun selectStatusFilter(status: WatchStatus?) {
        controls.update { it.copy(statusFilter = status) }
    }

    fun selectSort(sort: CollectionSort) {
        controls.update { it.copy(sortBy = sort) }
    }

    fun updateFilterQuery(query: String) {
        controls.update { it.copy(query = query) }
    }

    fun updateSavedStatus(slug: String, status: WatchStatus) {
        viewModelScope.launch {
            repository.updateWatchStatus(slug, status)
        }
    }

    fun removeSaved(slug: String) {
        viewModelScope.launch {
            repository.removeSavedAnime(slug)
        }
    }

    fun deleteHistoryEntry(key: String) {
        viewModelScope.launch {
            repository.deleteWatchHistoryEntry(key)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearWatchHistory()
        }
    }

    companion object {
        fun groupHistoryByDay(
            entries: List<WatchHistoryEntity>,
            nowMs: Long = System.currentTimeMillis(),
        ): List<HistoryGroup> {
            if (entries.isEmpty()) return emptyList()

            val todayStart = Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val yesterdayStart = todayStart - 86_400_000L

            val today = mutableListOf<WatchHistoryEntity>()
            val yesterday = mutableListOf<WatchHistoryEntity>()
            val earlier = mutableListOf<WatchHistoryEntity>()

            entries.forEach { entry ->
                when {
                    entry.watchedAt >= todayStart -> today += entry
                    entry.watchedAt >= yesterdayStart -> yesterday += entry
                    else -> earlier += entry
                }
            }

            return buildList {
                if (today.isNotEmpty()) add(HistoryGroup(HistoryDayBucket.TODAY, today))
                if (yesterday.isNotEmpty()) add(HistoryGroup(HistoryDayBucket.YESTERDAY, yesterday))
                if (earlier.isNotEmpty()) add(HistoryGroup(HistoryDayBucket.EARLIER, earlier))
            }
        }

        fun factory(repository: AnimeRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CollectionViewModel(repository) as T
                }
            }
    }
}
