package com.example

import com.example.data.local.WatchHistoryEntity
import com.example.data.scraper.AnimeAv1RemoteDataSource
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogSortOrder
import com.example.ui.navigation.TopLevelTab
import com.example.ui.screens.collection.CollectionViewModel
import com.example.ui.screens.collection.HistoryDayBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CatalogFilteringAndCollectionTest {

    @Test
    fun `buildCatalogUrl encodes all 5 catalog filters and pagination accurately`() {
        val filter = CatalogFilterQuery(
            query = "frieren",
            category = AnimeCategory.MOVIE,
            genre = AnimeGenreFilter.FANTASY,
            year = 2023,
            status = AnimeStatusFilter.ONGOING,
            sortOrder = CatalogSortOrder.POPULAR,
            page = 2,
        )

        val url = AnimeAv1RemoteDataSource.buildCatalogUrl("https://animeav1.com/", filter)
        assertTrue(url.startsWith("https://animeav1.com/catalogo?"))
        assertTrue(url.contains("search=frieren"))
        assertTrue(url.contains("category=movie"))
        assertTrue(url.contains("genre=fantasia"))
        assertTrue(url.contains("status=emision"))
        assertTrue(url.contains("minYear=2023"))
        assertTrue(url.contains("maxYear=2023"))
        assertTrue(url.contains("order=popular"))
        assertTrue(url.contains("page=2"))
    }

    @Test
    fun `top level dock places Buscador in slot 2 and includes 5th Mi Lista tab`() {
        assertEquals(5, TopLevelTab.entries.size)
        assertEquals(TopLevelTab.HOME, TopLevelTab.entries[0])
        assertEquals(TopLevelTab.SEARCH, TopLevelTab.entries[1])
        assertEquals(TopLevelTab.COLLECTION, TopLevelTab.entries[2])
        assertEquals(TopLevelTab.STATS, TopLevelTab.entries[3])
        assertEquals(TopLevelTab.PROFILE, TopLevelTab.entries[4])
    }

    @Test
    fun `collection history groups episodes into today yesterday and earlier`() {
        val now = 1_750_000_000_000L
        val entries = listOf(
            WatchHistoryEntity("a_1", "a", "Anime A", "", 1, 1, 100, 1000, watchedAt = now - 60_000L),
            WatchHistoryEntity("b_1", "b", "Anime B", "", 1, 2, 100, 1000, watchedAt = now - 86_400_000L),
            WatchHistoryEntity("c_1", "c", "Anime C", "", 1, 3, 100, 1000, watchedAt = now - 5 * 86_400_000L),
        )

        val groups = CollectionViewModel.groupHistoryByDay(entries, nowMs = now)
        assertEquals(3, groups.size)
        assertEquals(HistoryDayBucket.TODAY, groups[0].bucket)
        assertEquals(HistoryDayBucket.YESTERDAY, groups[1].bucket)
        assertEquals(HistoryDayBucket.EARLIER, groups[2].bucket)
    }
}
