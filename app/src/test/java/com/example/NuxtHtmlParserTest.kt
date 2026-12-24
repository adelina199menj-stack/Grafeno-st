package com.example

import com.example.data.scraper.NuxtHtmlParser
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AudioTrackType
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogSortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NuxtHtmlParserTest {

    @Test
    fun `parseCatalogResults extracts nested category objects and pagination`() {
        val sampleHtml = """
            <html><script>
            window.__NUXT__={data:{results:[
              {
                id:"197",
                title:"One Piece",
                synopsis:"Apenas sobreviviendo en un \"barril\" en medio del mar.",
                categoryId:1,
                slug:"one-piece",
                category:{id:1,name:"TV Anime",slug:"tv-anime",malId:1}
              },
              {
                id:"210",
                title:"One Piece Film: Red",
                synopsis:"Uta, la cantante más querida del mundo.",
                categoryId:2,
                slug:"one-piece-film-red",
                category:{id:2,name:"Movie",slug:"movie",malId:2}
              }
            ],pagination:{currentPage:1,recordsPerPage:20,totalPages:3,totalRecords:53}}}
            </script></html>
        """.trimIndent()

        val page = NuxtHtmlParser.parseCatalogResults(sampleHtml)
        assertEquals(2, page.items.size)

        val first = page.items[0]
        assertEquals("197", first.id)
        assertEquals("One Piece", first.title)
        assertEquals("one-piece", first.slug)
        assertEquals(1, first.categoryId)
        assertEquals("TV Anime", first.categoryName)
        assertEquals("https://cdn.animeav1.com/covers/197.jpg", first.posterUrl)
        assertTrue(first.synopsis.contains("\"barril\""))

        assertEquals(1, page.pagination.currentPage)
        assertEquals(3, page.pagination.totalPages)
        assertEquals(53, page.pagination.totalRecords)
    }

    @Test
    fun `parseCatalogResults does not leak latest sidebar items when active filters exist`() {
        val filteredHtmlWithSidebar = """
            <html>
              <aside>
                <a href="/media/recent-sidebar-show">Recent Sidebar Show</a>
              </aside>
              <main>
                <article>
                  <a href="/media/your-name">
                    <img src="https://cdn.animeav1.com/covers/301.jpg" alt="Your Name" />
                    <span>Película</span>
                    <span>9.1</span>
                    <span>2016</span>
                    <h3>Your Name</h3>
                  </a>
                </article>
                <article>
                  <a href="/media/unrelated-tv-show">
                    <span>TV Anime</span>
                    <h3>Unrelated TV Show</h3>
                  </a>
                </article>
              </main>
              <script>
                window.__NUXT__={data:{latest:[
                  {id:"999",title:"Recent Episode Leakage",slug:"recent-leak",categoryId:1}
                ]}}
              </script>
            </html>
        """.trimIndent()

        val page = NuxtHtmlParser.parseCatalogResults(
            html = filteredHtmlWithSidebar,
            filterQuery = CatalogFilterQuery(
                category = AnimeCategory.MOVIE,
                sortOrder = CatalogSortOrder.POPULAR,
            ),
        )

        assertEquals(1, page.items.size)
        assertEquals("your-name", page.items.first().slug)
        assertEquals(2, page.items.first().categoryId)
        assertEquals(2016, page.items.first().year)
        assertEquals(9.1, page.items.first().score ?: 0.0, 0.01)
    }

    @Test
    fun `parseAnimeDetail extracts metadata and episode numbers`() {
        val sampleHtml = """
            <html><script>
            {
              id:"197",
              title:"One Piece",
              synopsis:"Gol D. Roger era conocido como el Rey de los Piratas.",
              episodesCount:1166,
              score:8.73,
              votes:1445355,
              slug:"one-piece",
              malId:21,
              seasons:null,
              category:{id:1,name:"TV Anime",slug:"tv-anime",malId:1},
              episodes:[{id:3433,number:1},{id:3434,number:2},{id:3435,number:3}]
            }
            </script></html>
        """.trimIndent()

        val detail = NuxtHtmlParser.parseAnimeDetail(sampleHtml, "one-piece")
        assertEquals("One Piece", detail.title)
        assertEquals(1166, detail.episodesCount)
        assertEquals(8.73, detail.score ?: 0.0, 0.001)
        assertEquals(21, detail.malId)
        assertEquals(3, detail.episodes.size)
        assertEquals(listOf(1, 2, 3), detail.episodes.map { it.number })
        assertEquals(3433, detail.episodes.first().id)
    }

    @Test
    fun `parseEpisodeSources extracts SUB and DUB embeds and downloads sorted by preference`() {
        val sampleHtml = """
            <html><script>
            {
              embeds:{
                SUB:[
                  {server:"Mega",url:"https://mega.nz/embed/XYt1VYjL#abc"},
                  {server:"HLS",url:"https://player.zilla-networks.com/play/a351f2"},
                  {server:"UPNShare",url:"https://animeav1.uns.bio/#tauy6t"}
                ],
                DUB:[
                  {server:"PDrain",url:"https://pixeldrain.com/u/MJzY7Ab1?embed"},
                  {server:"HLS",url:"https://player.zilla-networks.com/play/3570e9"}
                ]
              },
              downloads:{
                SUB:[
                  {server:"Mega",url:"https://mega.nz/file/D3hnjLDb#xyz"},
                  {server:"1Fichier",url:"https://1fichier.com/?323mzyoizx"}
                ],
                DUB:[
                  {server:"PDrain",url:"https://pixeldrain.com/u/MJzY7Ab1"}
                ]
              }
            }
            </script></html>
        """.trimIndent()

        val sources = NuxtHtmlParser.parseEpisodeSources(sampleHtml)
        assertEquals(3, sources.subEmbeds.size)
        assertEquals("HLS", sources.subEmbeds.first().server)
        assertEquals(AudioTrackType.SUB, sources.subEmbeds.first().audioType)

        assertEquals(2, sources.dubEmbeds.size)
        assertEquals("HLS", sources.dubEmbeds[0].server)
        assertEquals("PDrain", sources.dubEmbeds[1].server)

        assertEquals(2, sources.subDownloads.size)
        assertEquals(1, sources.dubDownloads.size)
    }

    @Test
    fun `extractDirectStreamUrl and PixelDrain file url resolve cleanly`() {
        val playerHtml = """
            <script>
              const cfg = { file: "https://cdn-hls.zilla-networks.com/stream/abc/master.m3u8?t=123" };
            </script>
        """.trimIndent()

        val hls = NuxtHtmlParser.extractDirectStreamUrl(playerHtml)
        assertNotNull(hls)
        assertTrue(hls!!.endsWith(".m3u8?t=123"))

        val pdrain = NuxtHtmlParser.extractPixelDrainFileUrl("https://pixeldrain.com/u/MJzY7Ab1?embed")
        assertEquals("https://pixeldrain.com/api/file/MJzY7Ab1", pdrain)
    }

    @Test
    fun `parseAnimeDetail ignores nested category slug and preserves anime slug`() {
        val sampleHtml = """
            <html><script>
            window.__NUXT__={data:{media:{
              category:{id:1,name:"TV Anime",slug:"tv-anime",malId:1},
              id:"512",
              title:"Sousou no Frieren",
              synopsis:"Después de derrotar al Rey Demonio.",
              episodesCount:28,
              slug:"sousou-no-frieren",
              episodes:[{id:9001,number:1},{id:9002,number:2}]
            }}}
            </script></html>
        """.trimIndent()

        val detail = NuxtHtmlParser.parseAnimeDetail(sampleHtml, "sousou-no-frieren")
        assertEquals("sousou-no-frieren", detail.slug)
        assertEquals("Sousou no Frieren", detail.title)
        assertEquals("TV Anime", detail.categoryName)
        assertEquals(28, detail.episodesCount)
    }

    @Test
    fun `parseCatalogResults skips category objects and parses latest array when unfiltered`() {
        val sampleHtml = """
            <html><script>
            window.__NUXT__={data:{latest:[
              {
                category:{id:1,name:"TV Anime",slug:"tv-anime"},
                id:"888",
                title:"Dandadan",
                slug:"dandadan",
                status:"En emisión",
                genres:["Acción","Comedia"]
              }
            ]}}
            </script></html>
        """.trimIndent()

        val page = NuxtHtmlParser.parseCatalogResults(sampleHtml)
        assertEquals(1, page.items.size)
        assertEquals("dandadan", page.items.first().slug)
        assertEquals("Dandadan", page.items.first().title)
        assertEquals(listOf("Acción", "Comedia"), page.items.first().genres)
    }

    @Test
    fun `parseEpisodeSources falls back to iframe tags when embeds block is absent`() {
        val html = """
            <html><body>
              <iframe src="https://player.zilla-networks.com/play/fallback123"></iframe>
              <iframe data-src="https://pixeldrain.com/u/AbCdEf12?embed"></iframe>
            </body></html>
        """.trimIndent()

        val sources = NuxtHtmlParser.parseEpisodeSources(html)
        assertEquals(2, sources.subEmbeds.size)
        assertEquals("HLS", sources.subEmbeds[0].server)
        assertEquals("PDrain", sources.subEmbeds[1].server)
    }

    @Test
    fun `parseAnimeDetail extracts episode screenshot clips and falls back to cdn screenshots`() {
        val html = """
            <html>
              <body>
                <article>
                  <img src="https://cdn.animeav1.com/screenshots/529/1.jpg" alt="backdrop" />
                  <a href="/media/death-note/1">Ep 1</a>
                </article>
              </body>
              <script>
              {
                id:"529",
                title:"Death Note",
                episodesCount:2,
                slug:"death-note",
                episodes:[{id:10101,number:1},{id:10102,number:2}]
              }
              </script>
            </html>
        """.trimIndent()

        val detail = NuxtHtmlParser.parseAnimeDetail(html, "death-note")
        assertEquals(2, detail.episodes.size)
        assertEquals("https://cdn.animeav1.com/screenshots/529/1.jpg", detail.episodes[0].thumbnailUrl)
        assertEquals("https://cdn.animeav1.com/screenshots/529/2.jpg", detail.episodes[1].thumbnailUrl)
    }
}
