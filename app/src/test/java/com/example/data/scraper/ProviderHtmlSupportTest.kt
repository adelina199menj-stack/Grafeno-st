package com.example.data.scraper

import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeDetail
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogPage
import com.example.domain.model.EpisodeSources
import com.example.core.network.UrlSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProviderHtmlSupportTest {
    @Test
    fun registrySelectsProviderByCanonicalDomainAndRejectsUnknownHosts() {
        val adapters = AnimeProviderId.entries.map(::StubAdapter)
        val registry = AnimeProviderRegistry(adapters)
        val tioAdapter = adapters.single { it.providerId == AnimeProviderId.TIOANIME }

        assertSame(tioAdapter, registry.adapterForUrl("https://tioanime.com/ver/blue-season-episodio-2"))
        assertThrows(UnknownAnimeProviderException::class.java) {
            registry.adapterForUrl("https://unregistered.example/anime/title")
        }
    }

    @Test
    fun catalogNormalizesProviderUrlsAndDeduplicatesCanonicalTitles() {
        val html = """
            <a href="/anime/blue-season" data-id="17">
              <img src="/images/blue.jpg" alt="Blue Season">
              <h2>Blue Season</h2>
            </a>
            <a href="https://tioanime.com/anime/blue-season/">
              <h2>Blue Season duplicate</h2>
            </a>
        """.trimIndent()

        val page = ProviderHtmlSupport.listPage(
            provider = AnimeProviderId.TIOANIME,
            html = html,
            page = 1,
            linkPattern = Regex("""/anime/[a-z0-9-]+"""),
        )

        assertEquals(1, page.items.size)
        assertEquals("https://tioanime.com/anime/blue-season", page.items.single().canonicalUrl)
        assertEquals("https://tioanime.com/images/blue.jpg", page.items.single().posterUrl)
        assertEquals(AnimeProviderId.TIOANIME, page.items.single().providerId)
        assertEquals(AnimeProviderId.TIOANIME.storageKey("blue-season"), page.items.single().sourceKey)
    }

    @Test
    fun detailKeepsCanonicalEpisodePathInsteadOfBuildingAnimeSlashEpisode() {
        val detail = ProviderHtmlSupport.detail(
            provider = AnimeProviderId.TIOANIME,
            html = """<h1>Blue Season</h1><p class="description">Description</p>""",
            canonicalUrl = "https://tioanime.com/anime/blue-season/",
            episodeLinks = listOf("/ver/blue-season-episodio-2" to "Episodio 2"),
            generatedEpisodeUrl = { slug, number -> "https://tioanime.com/anime/$slug/$number" },
        )

        assertEquals("https://tioanime.com/anime/blue-season", detail.canonicalUrl)
        assertEquals("https://tioanime.com/ver/blue-season-episodio-2", detail.episodes.single().canonicalUrl)
        assertFalse(detail.episodes.single().canonicalUrl!!.endsWith("/anime/blue-season/2"))
    }

    @Test
    fun tioVideosResolveRelativeUrlsAndKeepExternalEmbedServers() {
        assertEquals(
            "https://tioanime.com",
            UrlSecurity.normalizePublicBaseUrl(AnimeProviderId.TIOANIME.baseUrl),
        )
        val sources = ProviderHtmlSupport.parseTioVideos(
            """videos = [["Local","/embed/episode-2"],["Remote","https://example.org/player"],["Local2","/embed/episode-2"]];""",
            AnimeProviderId.TIOANIME.baseUrl,
        )

        assertEquals(2, sources.size)
        assertEquals("https://tioanime.com/embed/episode-2", sources.first().url)
        assertEquals("https://example.org/player", sources.last().url)
        val resolved = UrlSecurity.resolvePublicHttpsUrl("/anime/demo", AnimeProviderId.TIOANIME.baseUrl)
        assertEquals("https://tioanime.com/anime/demo", resolved)
        assertTrue(AnimeProviderId.TIOANIME.acceptsHost(java.net.URI(checkNotNull(resolved)).host))
        assertNotNull(ProviderHtmlSupport.providerUrl(AnimeProviderId.TIOANIME, "/anime/demo"))
        assertTrue(ProviderHtmlSupport.providerUrl(AnimeProviderId.TIOANIME, "https://example.org/anime/demo") == null)
    }

    private class StubAdapter(
        override val providerId: AnimeProviderId,
    ) : AnimeProviderAdapter {
        override suspend fun fetchCatalog(filter: CatalogFilterQuery, bypassCache: Boolean): CatalogPage =
            error("Not used by this test")

        override suspend fun fetchAnimeDetail(canonicalUrl: String, bypassCache: Boolean): AnimeDetail =
            error("Not used by this test")

        override suspend fun fetchEpisodeSources(
            canonicalUrl: String,
            bypassCache: Boolean,
            options: ProviderEpisodeOptions,
        ): EpisodeSources = error("Not used by this test")
    }
}
