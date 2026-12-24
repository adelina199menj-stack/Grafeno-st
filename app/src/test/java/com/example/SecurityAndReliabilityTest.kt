package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.network.AnimeAv1HttpClient
import com.example.core.network.UrlSecurity
import com.example.data.local.KoriDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.player.ServerPrewarmEngine
import com.example.data.player.VideoPreloadManager
import com.example.data.repository.AnimeRepository
import com.example.data.scraper.AnimeAv1RemoteDataSource
import com.example.data.scraper.NuxtHtmlParser
import com.example.domain.model.VideoSource
import com.example.domain.model.AudioTrackType
import com.example.ui.screens.stats.StatsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndReliabilityTest {

    private lateinit var context: Context
    private lateinit var db: KoriDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, KoriDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `url security allows public https and blocks dangerous schemes and private hosts`() {
        assertNotNull(UrlSecurity.validatePublicHttpsUrl("https://animeav1.com/catalogo"))
        assertNotNull(UrlSecurity.validatePublicHttpsUrl("https://cdn.animeav1.com/covers/197.jpg"))
        assertEquals("https://animeav1.com", UrlSecurity.normalizePublicBaseUrl("https://animeav1.com/"))

        // Cleartext and dangerous schemes blocked
        assertNull(UrlSecurity.validatePublicHttpsUrl("http://animeav1.com"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("javascript:alert(1)"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("file:///etc/passwd"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("content://com.example.provider/secret"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("intent://scan/#Intent;end"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("data:text/html,<script>alert(1)</script>"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("blob:https://animeav1.com/1234"))

        // Private, loopback, link-local, metadata, and credentialed URLs blocked
        assertNull(UrlSecurity.validatePublicHttpsUrl("https://localhost/media/1"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("https://127.0.0.1/admin"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("https://169.254.169.254/latest/meta-data/"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("https://10.0.0.1/internal"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("https://192.168.1.10/panel"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("https://172.16.5.4/api"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("https://[::1]/"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("https://[fc00::1]/"))
        assertNull(UrlSecurity.validatePublicHttpsUrl("https://user:secret@animeav1.com"))
    }

    @Test
    fun `sanitizeSlug rejects path traversal and query smuggling`() {
        assertEquals("one-piece", UrlSecurity.sanitizeSlug("one-piece"))
        assertEquals("sousou-no-frieren", UrlSecurity.sanitizeSlug("https://animeav1.com/media/sousou-no-frieren"))

        assertNull(UrlSecurity.sanitizeSlug("../../etc/passwd"))
        assertNull(UrlSecurity.sanitizeSlug("one-piece?redirect=evil"))
        assertNull(UrlSecurity.sanitizeSlug("one-piece/../../secret"))
        assertNull(UrlSecurity.sanitizeSlug("http://animeav1.com/media/one-piece"))
        assertNull(UrlSecurity.sanitizeSlug("https://127.0.0.1/media/one-piece"))
        assertNull(UrlSecurity.sanitizeSlug("javascript:alert(1)"))
    }

    @Test
    fun `parser discards cleartext http and dangerous embed or stream urls`() {
        val unsafeSourcesHtml = """
            <html><script>
            {
              embeds:{
                SUB:[
                  {server:"BadHTTP",url:"http://cdn.insecure.example/embed/1"},
                  {server:"BadSSRF",url:"https://169.254.169.254/latest/meta-data"},
                  {server:"BadJS",url:"javascript:alert(1)"},
                  {server:"GoodHLS",url:"https://player.zilla-networks.com/play/valid123"}
                ]
              }
            }
            </script></html>
        """.trimIndent()

        val parsed = NuxtHtmlParser.parseEpisodeSources(unsafeSourcesHtml)
        assertEquals(1, parsed.subEmbeds.size)
        assertEquals("GoodHLS", parsed.subEmbeds.first().server)

        val unsafePlayerHtml = """<script>var cfg = { file: "http://127.0.0.1/video.m3u8" };</script>"""
        assertNull(NuxtHtmlParser.extractDirectStreamUrl(unsafePlayerHtml))
    }

    @Test
    fun `remote data source marks unsafe non-https video source unhealthy without probing`() = runTest {
        val http = AnimeAv1HttpClient(context)
        val remote = AnimeAv1RemoteDataSource(http)
        val blocked = remote.resolveAndProbeSource(
            baseUrl = "https://animeav1.com",
            source = VideoSource("Insecure", "http://127.0.0.1/stream.m3u8", AudioTrackType.SUB),
        )
        assertFalse(blocked.isPlayable)
        assertNull(blocked.playback)
        assertEquals(400, blocked.statusCode)
    }

    @Test
    fun `stats dayKeyToEpochDay remains consistent across extreme positive timezones`() {
        val http = AnimeAv1HttpClient(context)
        val remote = AnimeAv1RemoteDataSource(http)
        val engine = ServerPrewarmEngine(remote, db.koriDao())
        val preloadManager = VideoPreloadManager(context, http)
        val prefs = UserPreferencesRepository(context)
        val repo = AnimeRepository(context, http, remote, db.koriDao(), prefs, engine, preloadManager)
        val statsVm = StatsViewModel(repo)

        val originalTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati")) // UTC+14
            val dec31 = statsVm.dayKeyToEpochDay(20251231)
            val jan01 = statsVm.dayKeyToEpochDay(20260101)
            val jan02 = statsVm.dayKeyToEpochDay(20260102)
            assertEquals(1L, jan01 - dec31)
            assertEquals(1L, jan02 - jan01)
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun `preferences updateBaseUrl rejects cleartext and local hosts`() = runTest {
        val prefs = UserPreferencesRepository(context)
        assertFalse(prefs.updateBaseUrl("http://animeav1.com"))
        assertFalse(prefs.updateBaseUrl("https://127.0.0.1"))
        assertFalse(prefs.updateBaseUrl("javascript:alert(1)"))
        assertTrue(prefs.updateBaseUrl("https://animeav1.com/"))
    }

    @Test
    fun `preferences toggleProfileBannerAudioMuted persists across toggles`() = runTest {
        val prefs = UserPreferencesRepository(context)
        assertFalse(prefs.profileBannerAudioMutedFlow.first())

        val muted = prefs.toggleProfileBannerAudioMuted()
        assertTrue(muted)
        assertTrue(prefs.profileBannerAudioMutedFlow.first())

        val unmuted = prefs.toggleProfileBannerAudioMuted()
        assertFalse(unmuted)
        assertFalse(prefs.profileBannerAudioMutedFlow.first())
    }
}
