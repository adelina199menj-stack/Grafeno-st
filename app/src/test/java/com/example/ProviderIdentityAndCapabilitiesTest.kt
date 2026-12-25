package com.example

import com.example.data.repository.playbackRefererBaseFor
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogSortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderIdentityAndCapabilitiesTest {
    @Test
    fun `provider keys round trip and preserve legacy AnimeAV1 keys`() {
        AnimeProviderId.entries.forEach { provider ->
            val key = provider.storageKey("series-episode")
            assertEquals(provider to "series-episode", AnimeProviderId.ANIMEAV1.splitStorageKey(key))
        }

        assertEquals(
            AnimeProviderId.ANIMEAV1 to "old-series",
            AnimeProviderId.ANIMEAV1.splitStorageKey("old-series"),
        )
        assertEquals(
            AnimeProviderId.TIOANIME to "old-series",
            AnimeProviderId.ANIMEAV1.splitStorageKey("tioanime--old-series"),
        )
    }

    @Test
    fun `legacy-prefix AnimeAV1 slug cannot collide with new provider key`() {
        val animeAv1Slug = "tioanime--blue-season"
        val av1Key = AnimeProviderId.ANIMEAV1.storageKey(animeAv1Slug)
        val tioKey = AnimeProviderId.TIOANIME.storageKey("blue-season")

        assertNotEquals(av1Key, tioKey)
        assertEquals(AnimeProviderId.ANIMEAV1 to animeAv1Slug, AnimeProviderId.ANIMEAV1.splitStorageKey(av1Key))
        assertEquals(AnimeProviderId.TIOANIME to "blue-season", AnimeProviderId.ANIMEAV1.splitStorageKey(tioKey))
    }

    @Test
    fun `provider capabilities retain supported filters and clear unsupported ones`() {
        val requested = CatalogFilterQuery(
            query = "blue",
            category = AnimeCategory.MOVIE,
            genre = AnimeGenreFilter.ACTION,
            year = 2024,
            status = AnimeStatusFilter.ONGOING,
            sortOrder = CatalogSortOrder.POPULAR,
            page = 3,
        )

        val av1 = AnimeProviderId.ANIMEAV1.catalogFilterCapabilities.normalize(requested)
        assertEquals(requested, av1)

        listOf(AnimeProviderId.JKANIME, AnimeProviderId.TIOANIME, AnimeProviderId.MONOSCHINOS)
            .forEach { provider ->
                val normalized = provider.catalogFilterCapabilities.normalize(requested)
                assertEquals(1, normalized.page)
                assertEquals(AnimeGenreFilter.ALL, normalized.genre)
                assertEquals(AnimeCategory.ALL, normalized.category)
                assertEquals(null, normalized.year)
                assertEquals(AnimeStatusFilter.ALL, normalized.status)
                assertEquals(CatalogSortOrder.DEFAULT, normalized.sortOrder)
                assertTrue(provider.catalogFilterCapabilities.supportsPage(""))
                assertTrue(!provider.catalogFilterCapabilities.supportsPage("blue"))
                val catalogFilters = provider.catalogFilterCapabilities.normalize(
                    requested.copy(query = "", genre = AnimeGenreFilter.ACTION, page = 2),
                )
                assertEquals(AnimeGenreFilter.ACTION, catalogFilters.genre)
                assertEquals(2, catalogFilters.page)
            }

        val hentai = AnimeProviderId.HENTAILA.catalogFilterCapabilities.normalize(requested)
        assertEquals(1, hentai.page)
        assertEquals(AnimeGenreFilter.ALL, hentai.genre)
        assertTrue(!AnimeProviderId.HENTAILA.catalogFilterCapabilities.supportsPage(""))
        assertTrue(!AnimeProviderId.HENTAILA.catalogFilterCapabilities.supportsPage("blue"))
    }

    @Test
    fun `playback referer uses source provider while AnimeAV1 keeps configured origin`() {
        AnimeProviderId.entries.forEach { provider ->
            val expected = if (provider == AnimeProviderId.ANIMEAV1) {
                "https://custom-animeav1.example"
            } else {
                provider.baseUrl
            }
            assertEquals(expected, playbackRefererBaseFor(provider, "https://custom-animeav1.example"))
        }
    }
}
