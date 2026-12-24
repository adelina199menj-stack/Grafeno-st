package com.example

import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.scraper.NuxtHtmlParser
import com.example.domain.model.GenreAffinityCalculator
import com.example.domain.model.GenreStatEntry
import com.example.domain.model.WatchStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenreAffinityCalculatorTest {

    @Test
    fun `normalizeGenres strips formats and merges accent case duplicates`() {
        val raw = listOf(
            "Acción",
            "accion",
            "Drama",
            "drama",
            "Fantasía",
            "fantasia",
            "TV Anime",
            "Película",
            "OVA",
            "Militar",
            "militar",
        )
        val cleaned = GenreAffinityCalculator.normalizeGenres(raw)
        assertEquals(listOf("Acción", "Drama", "Fantasía", "Militar"), cleaned)
    }

    @Test
    fun `sanitizeGenreStats merges duplicates removes formats and sums to 100`() {
        val legacy = listOf(
            GenreStatEntry(genre = "Acción", count = 1, percentage = 20),
            GenreStatEntry(genre = "accion", count = 1, percentage = 20),
            GenreStatEntry(genre = "Drama", count = 1, percentage = 20),
            GenreStatEntry(genre = "drama", count = 1, percentage = 20),
            GenreStatEntry(genre = "Película", count = 1, percentage = 20),
        )
        val sanitized = GenreAffinityCalculator.sanitizeGenreStats(legacy)
        assertEquals(2, sanitized.size)
        assertEquals("Acción", sanitized[0].genre)
        assertEquals("Drama", sanitized[1].genre)
        assertEquals(100, sanitized.sumOf { it.percentage })
    }

    @Test
    fun `sanitizeGenreStats returns empty when only format labels exist`() {
        val formatOnly = listOf(
            GenreStatEntry(genre = "TV Anime", count = 2, percentage = 50),
            GenreStatEntry(genre = "Película", count = 2, percentage = 50),
        )
        assertTrue(GenreAffinityCalculator.sanitizeGenreStats(formatOnly).isEmpty())
    }

    @Test
    fun `computeAffinity weights engagement status and favorites instead of flat ties`() {
        val saved = listOf(
            SavedAnimeEntity(
                slug = "show-a",
                id = "1",
                title = "Show A",
                synopsis = "",
                categoryId = 1,
                categoryName = "TV Anime",
                posterUrl = "",
                score = 9.0,
                episodesCount = 24,
                watchStatus = WatchStatus.COMPLETED.name,
                lastWatchedEpisode = 24,
            ),
            SavedAnimeEntity(
                slug = "show-b",
                id = "2",
                title = "Show B",
                synopsis = "",
                categoryId = 2,
                categoryName = "Película",
                posterUrl = "",
                score = 8.5,
                episodesCount = 1,
                watchStatus = WatchStatus.PLAN_TO_WATCH.name,
                lastWatchedEpisode = 0,
            ),
        )
        val history = (1..12).map { ep ->
            WatchHistoryEntity(
                key = WatchHistoryEntity.keyFor("show-a", ep),
                slug = "show-a",
                animeTitle = "Show A",
                posterUrl = "",
                episodeNumber = ep,
                positionMs = 1_200_000L,
                durationMs = 1_400_000L,
                completed = true,
            )
        }
        val genresMap = mapOf(
            "show-a" to listOf("Acción", "accion", "Drama", "drama"),
            "show-b" to listOf("Comedia", "Slice of Life"),
        )
        val result = GenreAffinityCalculator.computeAffinity(
            saved = saved,
            history = history,
            genresMap = genresMap,
            pinnedSlugs = setOf("show-a"),
        )
        assertFalse(result.isEmpty())
        assertEquals("Acción", result.first().genre)
        assertTrue("Expected Acción to strongly outrank Comedia", result.first().percentage > result.last().percentage)
        assertEquals(100, result.sumOf { it.percentage })
        assertTrue(result.none { GenreAffinityCalculator.isFormatLabel(it.genre) })
    }

    @Test
    fun `parseAnimeDetail extracts only name property from genre object arrays`() {
        val sampleHtml = """
            <html><script>
            window.__NUXT__={data:{media:{
              id:"5114",
              slug:"fmab",
              title:"FMAB",
              synopsis:"Alchemy",
              category:{id:1,name:"TV Anime",slug:"tv-anime"},
              genres:[
                {id:1,name:"Acción",slug:"accion"},
                {id:2,name:"Drama",slug:"drama"},
                {id:3,name:"Fantasía",slug:"fantasia"}
              ],
              episodes:[{number:1,slug:"fmab-1"}]
            }}}
            </script></html>
        """.trimIndent()

        val detail = NuxtHtmlParser.parseAnimeDetail(sampleHtml, "fmab")
        assertEquals(listOf("Acción", "Drama", "Fantasía"), detail.genres)
    }
}
