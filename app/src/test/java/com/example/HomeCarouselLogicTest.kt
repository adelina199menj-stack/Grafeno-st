package com.example

import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.WatchStatus
import com.example.ui.screens.home.HomeDisplayMode
import com.example.ui.screens.home.HomeLaneId
import com.example.ui.screens.home.HomeUiState
import com.example.ui.screens.home.HomeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCarouselLogicTest {

    @Test
    fun `buildContinueWatchingList merges history and active watching items ordered by recency`() {
        val history = listOf(
            // In-progress episode 3 (should resume Ep. 3 with ~50% progress)
            WatchHistoryEntity(
                key = "frieren_ep_3",
                slug = "frieren",
                animeTitle = "Frieren",
                posterUrl = "https://example.com/frieren.jpg",
                categoryId = 1,
                episodeNumber = 3,
                positionMs = 720_000L,
                durationMs = 1_440_000L,
                watchedAt = 2_000L,
                completed = false,
            ),
            // Completed episode 1 of a 12-ep series (should suggest Next: Ep. 2)
            WatchHistoryEntity(
                key = "dandadan_ep_1",
                slug = "dandadan",
                animeTitle = "Dandadan",
                posterUrl = "https://example.com/dandadan.jpg",
                categoryId = 1,
                episodeNumber = 1,
                positionMs = 1_400_000L,
                durationMs = 1_440_000L,
                watchedAt = 3_000L,
                completed = true,
            ),
            // Finished entire 12-ep series marked COMPLETED (should be excluded from Continue Watching)
            WatchHistoryEntity(
                key = "lain_ep_13",
                slug = "lain",
                animeTitle = "Serial Experiments Lain",
                posterUrl = "https://example.com/lain.jpg",
                categoryId = 1,
                episodeNumber = 13,
                positionMs = 1_400_000L,
                durationMs = 1_440_000L,
                watchedAt = 5_000L,
                completed = true,
            ),
        )

        val saved = listOf(
            SavedAnimeEntity(
                slug = "lain",
                id = "10",
                title = "Serial Experiments Lain",
                synopsis = "",
                categoryId = 1,
                categoryName = "Series",
                posterUrl = "https://example.com/lain.jpg",
                score = 8.9,
                episodesCount = 13,
                watchStatus = WatchStatus.COMPLETED.name,
                lastWatchedEpisode = 13,
                updatedAt = 5_000L,
            ),
            // Marked WATCHING in library with no history row yet (should appear!)
            SavedAnimeEntity(
                slug = "one-piece",
                id = "197",
                title = "One Piece",
                synopsis = "",
                categoryId = 1,
                categoryName = "Series",
                posterUrl = "https://example.com/op.jpg",
                score = 8.8,
                episodesCount = 1100,
                watchStatus = WatchStatus.WATCHING.name,
                lastWatchedEpisode = 104,
                addedAt = 1_000L,
                updatedAt = 4_000L,
            ),
            // Plan to watch should NOT appear in Continue Watching
            SavedAnimeEntity(
                slug = "planned-show",
                id = "22",
                title = "Planned Show",
                synopsis = "",
                categoryId = 1,
                categoryName = "Series",
                posterUrl = "https://example.com/planned.jpg",
                score = 7.5,
                episodesCount = 12,
                watchStatus = WatchStatus.PLAN_TO_WATCH.name,
                lastWatchedEpisode = 0,
                updatedAt = 9_000L,
            ),
        )

        val result = HomeViewModel.buildContinueWatchingList(history = history, saved = saved)
        assertEquals(3, result.size)
        assertEquals(listOf("one-piece", "dandadan", "frieren"), result.map { it.slug })

        val onePiece = result[0]
        assertEquals(104, onePiece.targetEpisodeNumber)

        val dandadan = result[1]
        assertTrue(dandadan.isNextEpisode)
        assertEquals(2, dandadan.targetEpisodeNumber)

        val frieren = result[2]
        assertFalse(frieren.isNextEpisode)
        assertEquals(3, frieren.targetEpisodeNumber)
        assertEquals(0.5f, frieren.progressFraction, 0.01f)
    }

    @Test
    fun `home ui state switches cleanly between carousels and filtered grid`() {
        val defaultState = HomeUiState()
        assertEquals(HomeDisplayMode.CAROUSELS, defaultState.displayMode)

        assertEquals(
            HomeDisplayMode.FILTERED_GRID,
            defaultState.copy(selectedCategory = AnimeCategory.MOVIE).displayMode,
        )
        assertEquals(
            HomeDisplayMode.FILTERED_GRID,
            defaultState.copy(selectedGenre = AnimeGenreFilter.FANTASY).displayMode,
        )
        assertEquals(
            HomeDisplayMode.FILTERED_GRID,
            defaultState.copy(searchQuery = "frieren").displayMode,
        )
        assertEquals(
            HomeDisplayMode.FILTERED_GRID,
            defaultState.copy(isExploreAllGrid = true).displayMode,
        )
    }

    @Test
    fun `initial startup lanes are bounded to avoid burst loading all 13 genres`() {
        val startupLanes = HomeLaneId.entries.filter { it.loadOnStartup }
        val lazyLanes = HomeLaneId.entries.filterNot { it.loadOnStartup }
        assertEquals(4, startupLanes.size)
        assertTrue(lazyLanes.size >= 8)
    }
}
