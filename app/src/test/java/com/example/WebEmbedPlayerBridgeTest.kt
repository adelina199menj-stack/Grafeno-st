package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.network.AnimeAv1HttpClient
import com.example.data.local.KoriDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.player.ServerPrewarmEngine
import com.example.data.player.VideoPreloadManager
import com.example.data.repository.AnimeRepository
import com.example.data.scraper.AnimeAv1RemoteDataSource
import com.example.domain.model.AudioTrackType
import com.example.domain.model.PlayerPresentationMode
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ResolvedPlayback
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import com.example.ui.screens.player.PlayerViewModel
import com.example.ui.screens.player.WebEmbedBridge
import com.example.ui.screens.player.WebEmbedStreamObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WebEmbedPlayerBridgeTest {

    private lateinit var context: Context
    private lateinit var db: KoriDatabase
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, KoriDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `stream observer detects public https m3u8 and mp4 while ignoring segments and unsafe urls`() {
        val hlsObserved = WebEmbedStreamObserver.inspectUrlAndHeaders(
            rawUrl = "https://cdn-hls.zilla-networks.com/v1/master.m3u8?token=abc123",
            requestHeaders = mapOf(
                "Referer" to "https://player.zilla-networks.com/play/999",
                "Origin" to "https://player.zilla-networks.com",
                "User-Agent" to "CustomUA/1.0",
            ),
            cookieHeader = "session=ok123",
            fallbackReferer = "https://animeav1.com/",
            defaultUserAgent = "FallbackUA",
        )
        assertNotNull(hlsObserved)
        assertTrue(hlsObserved!!.isHls)
        assertEquals("https://player.zilla-networks.com/play/999", hlsObserved.headers["Referer"])
        assertEquals("https://player.zilla-networks.com", hlsObserved.headers["Origin"])
        assertEquals("CustomUA/1.0", hlsObserved.headers["User-Agent"])
        assertEquals("session=ok123", hlsObserved.headers["Cookie"])

        val mp4Observed = WebEmbedStreamObserver.inspectUrlAndHeaders(
            rawUrl = "https://pixeldrain.com/api/file/xyz123.mp4?download",
            requestHeaders = emptyMap(),
            fallbackReferer = "https://animeav1.com/",
            defaultUserAgent = "FallbackUA",
        )
        assertNotNull(mp4Observed)
        assertFalse(mp4Observed!!.isHls)
        assertEquals("https://animeav1.com/", mp4Observed.headers["Referer"])

        // Segmentos y URLs inseguras deben ignorarse
        assertNull(
            WebEmbedStreamObserver.inspectUrlAndHeaders(
                rawUrl = "https://cdn-hls.zilla-networks.com/v1/seg-001.ts",
                requestHeaders = emptyMap(),
                fallbackReferer = "https://animeav1.com/",
                defaultUserAgent = "FallbackUA",
            ),
        )
        assertNull(
            WebEmbedStreamObserver.inspectUrlAndHeaders(
                rawUrl = "http://cdn.insecure.example/video.m3u8",
                requestHeaders = emptyMap(),
                fallbackReferer = "https://animeav1.com/",
                defaultUserAgent = "FallbackUA",
            ),
        )
        assertNull(
            WebEmbedStreamObserver.inspectUrlAndHeaders(
                rawUrl = "https://127.0.0.1/master.m3u8",
                requestHeaders = emptyMap(),
                fallbackReferer = "https://animeav1.com/",
                defaultUserAgent = "FallbackUA",
            ),
        )
    }

    @Test
    fun `web embed bridge parses valid state messages and rejects untrusted origins or non-finite values`() {
        val stateJson = """
            {
              "type": "state",
              "hasVideo": true,
              "isPlaying": true,
              "currentTime": 124.5,
              "duration": 1420.0,
              "bufferedEnd": 240.0,
              "playbackRate": 1.25,
              "controlsHidden": true
            }
        """.trimIndent()

        val valid = WebEmbedBridge.parseIncomingMessage(
            rawMessage = stateJson,
            sourceOrigin = "https://player.zilla-networks.com",
        )
        assertTrue(valid is WebEmbedBridge.ParsedBridgeMessage.State)
        val parsedMsg = valid as WebEmbedBridge.ParsedBridgeMessage.State
        val state = parsedMsg.state
        assertTrue(state.hasVideo)
        assertTrue(state.isPlaying)
        assertFalse(parsedMsg.isTopFrame)
        assertEquals(124.5f, state.currentTimeSec, 0.01f)
        assertEquals(1420.0f, state.durationSec, 0.01f)
        assertEquals(1.25f, state.playbackRate, 0.01f)
        assertTrue(state.controlsHidden)

        // Verifica que el script incluya soporte Shadow DOM, reconexión y durationchange
        val script = WebEmbedBridge.buildDocumentStartScript()
        assertTrue(script.contains("shadowRoot"))
        assertTrue(script.contains("isConnected"))
        assertTrue(script.contains("durationchange"))

        // Orígenes no públicos o HTTP deben ser rechazados
        assertNull(WebEmbedBridge.parseIncomingMessage(stateJson, "http://player.zilla-networks.com"))
        assertNull(WebEmbedBridge.parseIncomingMessage(stateJson, "https://127.0.0.1"))
        assertNull(WebEmbedBridge.parseIncomingMessage(stateJson, "null"))
        assertNull(WebEmbedBridge.parseIncomingMessage(stateJson, ""))

        // Valores fuera de rango se sanean de forma segura
        val outOfRangeJson = """{"type":"state","hasVideo":true,"isPlaying":false,"currentTime":-5,"duration":-1,"playbackRate":99.0,"isTopFrame":true,"frameHref":"https://mp4upload.com/embed"}"""
        val sanitized = WebEmbedBridge.parseIncomingMessage(outOfRangeJson, "https://mp4upload.com")
            as WebEmbedBridge.ParsedBridgeMessage.State
        assertTrue(sanitized.isTopFrame)
        assertEquals("https://mp4upload.com/embed", sanitized.frameHref)
        assertEquals(0f, sanitized.state.currentTimeSec, 0.001f)
        assertEquals(0f, sanitized.state.durationSec, 0.001f)
        assertEquals(1.0f, sanitized.state.playbackRate, 0.001f)
    }

    @Test
    fun `viewmodel preserves position and intent across manual server switch and auto failover`() = runTest {
        val http = AnimeAv1HttpClient(context)
        val remote = AnimeAv1RemoteDataSource(http)
        val engine = ServerPrewarmEngine(remote, db.koriDao())
        val preloadManager = VideoPreloadManager(context, http)
        val prefs = UserPreferencesRepository(context)
        val repo = AnimeRepository(context, http, remote, db.koriDao(), prefs, engine, preloadManager)

        val vm = PlayerViewModel(
            slug = "frieren",
            initialEpisode = 1,
            previewTitle = "Frieren",
            previewPosterUrl = "https://cdn.animeav1.com/covers/1.jpg",
            initialCategoryId = 1,
            repository = repo,
        )

        val serverA = VideoSource("HLS", "https://player.zilla-networks.com/play/abc", AudioTrackType.SUB)
        val serverB = VideoSource("MP4Upload", "https://mp4upload.com/embed-xyz.html", AudioTrackType.SUB)
        val entryA = PreparedServerEntry(
            source = serverA,
            playback = ResolvedPlayback.WebEmbed(serverA.url, mapOf("Referer" to "https://animeav1.com/"), serverA),
            healthState = ServerHealthState.EMBED_READY,
        )
        val entryB = PreparedServerEntry(
            source = serverB,
            playback = ResolvedPlayback.WebEmbed(serverB.url, mapOf("Referer" to "https://animeav1.com/"), serverB),
            healthState = ServerHealthState.EMBED_READY,
        )

        vm.selectPreparedServer(entryA)
        assertEquals(PlayerPresentationMode.IFRAME_WITH_HUD, vm.uiState.value.presentationMode)
        assertTrue(vm.uiState.value.shouldAutoPlayOnLoad)

        // Usuario pausa y cambia de servidor manualmente en el minuto 04:05 (245_000ms)
        vm.setPlaybackIntent(false)
        assertFalse(vm.uiState.value.shouldAutoPlayOnLoad)
        vm.selectPreparedServer(entryB, currentPositionMs = 245_000L)
        assertEquals(serverB, vm.uiState.value.selectedSource)
        assertEquals(245_000L, vm.uiState.value.savedPositionMs)
        assertFalse(vm.uiState.value.shouldAutoPlayOnLoad)

        // Failover automático tras error también conserva la posición y cambia de servidor si hay otro disponible
        vm.setPlaybackIntent(true)
        vm.toggleDirectIframeTouch()
        assertTrue(vm.uiState.value.useDirectIframeTouch)
        vm.toggleDirectIframeTouch()
        assertFalse(vm.uiState.value.useDirectIframeTouch)
        vm.onActivePlaybackFailed(reason = "Tiempo de espera agotado", statusCode = 408, currentPositionMs = 310_000L)
        assertEquals(310_000L, vm.uiState.value.savedPositionMs)
    }
}
