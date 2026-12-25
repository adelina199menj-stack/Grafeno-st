package com.example.data.scraper

import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeCategory
import com.example.core.network.ScraperException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class JkAnimeCatalogParserTest {
    @Test
    fun catalogUsesPosterCardsAndDoesNotTreatNavigationAsAnime() {
        val html = fixture("jkanime-catalog.html")
        val page = JkAnimeHtmlParser.parseDirectory(html, page = 1)

        assertEquals(1, page.items.size)
        val anime = page.items.single()
        assertEquals("Blue Season", anime.title)
        assertEquals("https://jkanime.net/blue-season", anime.canonicalUrl)
        assertEquals("https://jkanime.net/uploads/blue-season.webp", anime.posterUrl)
        assertEquals("blue-season", anime.slug)
        assertEquals(AnimeProviderId.JKANIME, anime.providerId)
        assertEquals(AnimeCategory.TV_ANIME.categoryId, anime.categoryId)
        assertEquals(2, page.pagination.totalPages)
        assertEquals(
            "https://jkanime.net/directorio/2",
            JkAnimeHtmlParser.nextPageUrl(html),
        )
        assertTrue(anime.sourceKey.startsWith("v2|jkanime|"))
    }

    @Test
    fun emptyCatalogDoesNotReturnNavigationLinksWithoutPosterImages() {
        val page = JkAnimeHtmlParser.parseDirectory(
            html = """
                <main><div class="page_directorio"><nav>
                  <a href="/historial/">Historial</a>
                  <a href="/solicitudes/">Solicitudes</a>
                </nav></div></main>
            """.trimIndent(),
            page = 1,
        )

        assertTrue(page.items.isEmpty())
    }

    @Test
    fun searchUsesJkAnimeAjaxRecordsAndSkipsAdultCategories() {
        val page = JkAnimeHtmlParser.parseSearch(fixture("jkanime-search.json"))

        assertEquals(1, page.items.size)
        val anime = page.items.single()
        assertEquals("Tokyo Ghoul", anime.title)
        assertEquals("1183", anime.id)
        assertEquals("https://jkanime.net/tokyo-ghoul", anime.canonicalUrl)
        assertEquals("https://cdn.jkdesu.com/assets/images/animes/image/tokyo-ghoul.jpg", anime.posterUrl)
        assertEquals("Concluido", anime.status)
        assertEquals(listOf("Terror", "Sobrenatural"), anime.genres)
        assertEquals(AnimeProviderId.JKANIME, anime.providerId)
        assertEquals(1, page.pagination.totalPages)
    }

    @Test
    fun detailExtractsProviderMetadataAndKeepsEpisodeNumbersAndUrls() {
        val detail = JkAnimeHtmlParser.parseDetail(
            html = fixture("jkanime-detail.html"),
            canonicalUrl = "https://jkanime.net/tokyo-ghoul/",
            episodePath = Regex("""/[a-z0-9-]+/\d+/?$""", RegexOption.IGNORE_CASE),
        )

        assertEquals(AnimeProviderId.JKANIME, detail.providerId)
        assertEquals("https://jkanime.net/tokyo-ghoul", detail.canonicalUrl)
        assertEquals("Tokyo Ghoul", detail.title)
        assertEquals(listOf("Psicologico", "Sobrenatural", "Terror"), detail.genres)
        assertEquals("Concluido", detail.status)
        assertEquals(2, detail.episodesCount)
        assertEquals(listOf(1, 2), detail.episodes.map { it.number })
        assertEquals("https://jkanime.net/tokyo-ghoul/2", detail.episodes.last().canonicalUrl)
    }

    @Test
    fun detailBuildsMissingEpisodeAnchorsFromDeclaredEpisodeCount() {
        val detail = JkAnimeHtmlParser.parseDetail(
            html = """
                <h1>Small Series</h1>
                <div class="aninfo"><ul>
                  <li><span>Tipo:</span> Serie</li>
                  <li><span>Episodios:</span> 3</li>
                </ul></div>
            """.trimIndent(),
            canonicalUrl = "https://jkanime.net/small-series",
            episodePath = Regex("""/[a-z0-9-]+/\d+/?$""", RegexOption.IGNORE_CASE),
        )

        assertEquals(listOf(1, 2, 3), detail.episodes.map { it.number })
        assertEquals(
            "https://jkanime.net/small-series/3",
            detail.episodes.last().canonicalUrl,
        )
    }

    @Test
    fun malformedSearchResponseIsReportedAndEmptyDirectoryIsRecognized() {
        assertThrows(ScraperException.Network::class.java) {
            JkAnimeHtmlParser.parseSearch("""{"error":"unavailable"}""")
        }
        val emptyPage = JkAnimeHtmlParser.parseDirectory(
            """<div class="page_directorio"></div>""",
            page = 3,
        )
        assertTrue(emptyPage.items.isEmpty())
        assertEquals(3, emptyPage.pagination.currentPage)
        assertNull(JkAnimeHtmlParser.nextPageUrl("""<div class="page_directorio"></div>"""))
    }

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/fixtures/$name")).readText()
}
