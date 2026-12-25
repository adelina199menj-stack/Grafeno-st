package com.example.data.scraper

import com.example.domain.model.AnimeProviderId
import com.example.domain.model.CatalogPage
import com.example.domain.model.PaginationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProviderAdapterFixtureTest {
    @Test
    fun `hentaila indexed fixtures resolve search media episode and stream references`() {
        val search = fixture("hentaila-search.json")
        val results = HentaiSvelteDataParser.records(search, "results")
        assertEquals("Blue Season", results.single()["title"])
        assertEquals("blue-season", results.single()["slug"])
        assertEquals("101", results.single()["id"].toString())

        val media = HentaiSvelteDataParser.firstObject(fixture("hentaila-media.json")) {
            it.containsKey("title") && it.containsKey("slug")
        }
        assertNotNull(media)
        assertEquals("blue-season", media?.get("slug"))
        val episodes = media?.get("episodes") as? List<*>
        val episode = episodes?.single() as? Map<*, *>
        assertEquals(2, episode?.get("number"))
        assertEquals("/ver/blue-season-2", episode?.get("url"))

        val episodeData = HentaiSvelteDataParser.firstObject(fixture("hentaila-episode.json")) {
            it.containsKey("embeds") || it.containsKey("downloads")
        }
        assertNotNull(episodeData)
        val embeds = episodeData?.get("embeds") as? Map<*, *>
        val subEmbedRefs = embeds?.get("SUB") as? List<*>
        val firstEmbed = subEmbedRefs?.single() as? Map<*, *>
        assertEquals("EmbedServer", firstEmbed?.get("server"))
        assertEquals("https://player.example/embed/episode", firstEmbed?.get("url"))
        val downloads = episodeData?.get("downloads") as? Map<*, *>
        val subDownloadRefs = downloads?.get("SUB") as? List<*>
        assertEquals(1, subDownloadRefs?.size)
    }

    @Test
    fun `provider episode fixtures preserve each canonical path format`() {
        val jkanime = ProviderHtmlSupport.detailFromEpisodeAnchors(
            provider = AnimeProviderId.JKANIME,
            html = """<h1>Blue Season</h1><a href="/blue-season/2/">Episodio 2</a>""",
            canonicalUrl = "https://jkanime.net/blue-season/",
            episodePath = Regex("""/[a-z0-9-]+/\d+/?$""", RegexOption.IGNORE_CASE),
            generatedEpisodeUrl = { slug, number -> "https://jkanime.net/$slug/$number/" },
        )
        val tioanime = ProviderHtmlSupport.detailFromEpisodeAnchors(
            provider = AnimeProviderId.TIOANIME,
            html = """<h1>Blue Season</h1><a href="/ver/blue-season-2">Episodio 2</a>""",
            canonicalUrl = "https://tioanime.com/anime/blue-season",
            episodePath = Regex("""/ver/[a-z0-9-]+-\d+/?$""", RegexOption.IGNORE_CASE),
            generatedEpisodeUrl = { slug, number -> "https://tioanime.com/ver/$slug-$number" },
        )
        val monoschinos = ProviderHtmlSupport.detailFromEpisodeAnchors(
            provider = AnimeProviderId.MONOSCHINOS,
            html = """<h1>Blue Season</h1><a href="/ver/blue-season-episodio-2">Episodio 2</a>""",
            canonicalUrl = "https://monoschinos.st/anime/blue-season",
            episodePath = Regex("""/ver/[a-z0-9-]*episodio-\d+/?$""", RegexOption.IGNORE_CASE),
            generatedEpisodeUrl = { slug, number -> "https://monoschinos.st/ver/$slug-episodio-$number" },
        )

        assertEquals("https://jkanime.net/blue-season/2", jkanime.episodes.single().canonicalUrl)
        assertEquals("https://tioanime.com/ver/blue-season-2", tioanime.episodes.single().canonicalUrl)
        assertEquals(
            "https://monoschinos.st/ver/blue-season-episodio-2",
            monoschinos.episodes.single().canonicalUrl,
        )
        assertTrue(jkanime.episodes.single().canonicalUrl!!.contains("/blue-season/2"))
    }

    @Test
    fun `single page search response cannot advertise a repeated next page`() {
        val result = ProviderHtmlSupport.singlePage(
            CatalogPage(
                items = emptyList(),
                pagination = PaginationInfo(currentPage = 3, recordsPerPage = 20, totalPages = 4, totalRecords = 60),
            ),
        )

        assertEquals(1, result.pagination.currentPage)
        assertEquals(1, result.pagination.totalPages)
    }

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/fixtures/$name")).readText()
}
