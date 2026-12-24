package com.example

import com.example.data.player.ServerPriority
import com.example.data.scraper.NuxtHtmlParser
import com.example.domain.model.AudioTrackType
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ResolvedPlayback
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerPriorityAndPrewarmTest {

    @Test
    fun `upnshare is always ranked strictly last among video sources`() {
        val sources = listOf(
            VideoSource("UPNShare", "https://animeav1.uns.bio/#abc", AudioTrackType.SUB),
            VideoSource("Mega", "https://mega.nz/embed/xyz", AudioTrackType.SUB),
            VideoSource("MP4Upload", "https://mp4upload.com/embed-123.html", AudioTrackType.SUB),
            VideoSource("TeraBox", "https://terabox.com/s/123", AudioTrackType.SUB),
            VideoSource("PDrain", "https://pixeldrain.com/u/abc123", AudioTrackType.SUB),
            VideoSource("HLS", "https://player.zilla-networks.com/play/999", AudioTrackType.SUB),
        )

        val sorted = ServerPriority.sortVideoSources(sources)
        assertEquals(
            listOf("HLS", "PDrain", "MP4Upload", "Mega", "TeraBox", "UPNShare"),
            sorted.map { it.server },
        )
        assertTrue(ServerPriority.isLastResortServer(sorted.last()))
        assertFalse(ServerPriority.isLastResortServer(sorted.first()))
    }

    @Test
    fun `parser orders UPNShare last even when listed first in html`() {
        val html = """
            <html><script>
            {
              embeds:{
                SUB:[
                  {server:"UPNShare",url:"https://animeav1.uns.bio/#first"},
                  {server:"Mega",url:"https://mega.nz/embed/second"},
                  {server:"PDrain",url:"https://pixeldrain.com/u/third?embed"}
                ]
              }
            }
            </script></html>
        """.trimIndent()

        val parsed = NuxtHtmlParser.parseEpisodeSources(html)
        assertEquals(listOf("PDrain", "Mega", "UPNShare"), parsed.subEmbeds.map { it.server })
    }

    @Test
    fun `upnshare stays last even with higher health score and lower latency`() {
        val upnSource = VideoSource("UPNShare", "https://animeav1.uns.bio/#fast", AudioTrackType.SUB)
        val megaSource = VideoSource("Mega", "https://mega.nz/embed/slow", AudioTrackType.SUB)
        val hlsSource = VideoSource("HLS", "https://player.zilla-networks.com/play/hls", AudioTrackType.SUB)

        val entries = listOf(
            PreparedServerEntry(
                source = upnSource,
                playback = ResolvedPlayback.WebEmbed(upnSource.url, emptyMap(), upnSource),
                healthState = ServerHealthState.EMBED_READY,
                statusCode = 200,
                latencyMs = 25L,
                healthScore = 1.0f,
            ),
            PreparedServerEntry(
                source = megaSource,
                playback = ResolvedPlayback.WebEmbed(megaSource.url, emptyMap(), megaSource),
                healthState = ServerHealthState.EMBED_READY,
                statusCode = 200,
                latencyMs = 850L,
                healthScore = 0.50f,
            ),
            PreparedServerEntry(
                source = hlsSource,
                playback = ResolvedPlayback.WebEmbed(hlsSource.url, emptyMap(), hlsSource),
                healthState = ServerHealthState.EMBED_READY,
                statusCode = 200,
                latencyMs = 320L,
                healthScore = 0.80f,
            ),
        )

        val ranked = ServerPriority.sortPreparedEntries(entries, preferredServer = "UPNShare")
        assertEquals(listOf("HLS", "Mega", "UPNShare"), ranked.map { it.source.server })
    }

    @Test
    fun `upnshare becomes fallback option only when all other servers are unhealthy`() {
        val upnSource = VideoSource("UPNShare", "https://animeav1.uns.bio/#backup", AudioTrackType.SUB)
        val hlsSource = VideoSource("HLS", "https://player.zilla-networks.com/play/dead", AudioTrackType.SUB)

        val entries = listOf(
            PreparedServerEntry(
                source = hlsSource,
                playback = null,
                healthState = ServerHealthState.UNHEALTHY,
                statusCode = 404,
                healthScore = 0f,
            ),
            PreparedServerEntry(
                source = upnSource,
                playback = ResolvedPlayback.WebEmbed(upnSource.url, emptyMap(), upnSource),
                healthState = ServerHealthState.EMBED_READY,
                statusCode = 200,
                latencyMs = 90L,
                healthScore = 0.10f,
            ),
        )

        val ranked = ServerPriority.sortPreparedEntries(entries, preferredServer = "HLS")
        assertEquals("UPNShare", ranked.first().source.server)
        assertTrue(ranked.first().isPlayable)
    }
}
