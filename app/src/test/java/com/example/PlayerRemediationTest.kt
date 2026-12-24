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
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ResolvedPlayback
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import com.example.ui.screens.player.EmbedNavigationPolicy
import com.example.ui.screens.player.PlayerViewModel
import com.example.ui.screens.player.WebEmbedBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
class PlayerRemediationTest {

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
    fun `origin rules update cleanly across server and language switches`() {
        val rulesA = EmbedNavigationPolicy.buildAllowedOriginRules(
            refererBase = "https://animeav1.com/",
            embedUrl = "https://player.zilla-networks.com/play/sub-1",
        )
        assertEquals(
            setOf("https://animeav1.com", "https://player.zilla-networks.com"),
            rulesA,
        )

        val rulesB = EmbedNavigationPolicy.buildAllowedOriginRules(
            refererBase = "https://animeav1.com/",
            embedUrl = "https://mp4upload.com/embed-dub-2.html",
        )
        assertEquals(
            setOf("https://animeav1.com", "https://mp4upload.com"),
            rulesB,
        )
        assertFalse(rulesB.contains("https://player.zilla-networks.com"))
    }

    @Test
    fun `isExactDocumentUrl ignores hash fragments and trailing slashes`() {
        assertTrue(
            EmbedNavigationPolicy.isExactDocumentUrl(
                candidate = "https://animeav1.uns.bio/",
                referenceEmbedUrl = "https://animeav1.uns.bio/#tauy6t",
            ),
        )
        assertTrue(
            EmbedNavigationPolicy.isExactDocumentUrl(
                candidate = "https://player.example.com/embed/abc/",
                referenceEmbedUrl = "https://player.example.com/embed/abc",
            ),
        )
        assertFalse(
            EmbedNavigationPolicy.isExactDocumentUrl(
                candidate = "https://player.example.com/other/abc",
                referenceEmbedUrl = "https://player.example.com/embed/abc",
            ),
        )
        assertFalse(
            EmbedNavigationPolicy.isExactDocumentUrl(
                candidate = "https://cdn.example.com/embed/abc",
                referenceEmbedUrl = "https://player.example.com/embed/abc",
            ),
        )
    }

    @Test
    fun `shouldTriggerFailover filters noise challenges and active playback errors`() {
        val embed = "https://animeav1.uns.bio/#tauy6t"

        // Static subresources must never fail the server
        assertFalse(
            EmbedNavigationPolicy.shouldTriggerFailover(
                isForMainFrame = false,
                requestUrl = "https://animeav1.uns.bio/favicon.ico",
                currentEmbedUrl = embed,
                hasActiveVideo = false,
                statusCode = 404,
            ),
        )
        assertFalse(
            EmbedNavigationPolicy.shouldTriggerFailover(
                isForMainFrame = false,
                requestUrl = "https://animeav1.uns.bio/app.js",
                currentEmbedUrl = embed,
                hasActiveVideo = false,
                statusCode = 500,
            ),
        )

        // Ignorable WebView aborts and bot/rate-limit challenges should not trigger instant failover
        assertFalse(
            EmbedNavigationPolicy.shouldTriggerFailover(
                isForMainFrame = false,
                requestUrl = "https://animeav1.uns.bio/",
                currentEmbedUrl = embed,
                hasActiveVideo = false,
                statusCode = null,
                errorDescription = "net::ERR_ABORTED",
                secFetchDest = "iframe",
            ),
        )
        assertFalse(
            EmbedNavigationPolicy.shouldTriggerFailover(
                isForMainFrame = false,
                requestUrl = "https://animeav1.uns.bio/",
                currentEmbedUrl = embed,
                hasActiveVideo = false,
                statusCode = 403,
                secFetchDest = "iframe",
            ),
        )
        assertFalse(
            EmbedNavigationPolicy.shouldTriggerFailover(
                isForMainFrame = false,
                requestUrl = "https://animeav1.uns.bio/",
                currentEmbedUrl = embed,
                hasActiveVideo = false,
                statusCode = 429,
                secFetchDest = "iframe",
            ),
        )

        // Any subresource/iframe error while video is already active must be ignored
        assertFalse(
            EmbedNavigationPolicy.shouldTriggerFailover(
                isForMainFrame = false,
                requestUrl = "https://animeav1.uns.bio/",
                currentEmbedUrl = embed,
                hasActiveVideo = true,
                statusCode = 404,
                secFetchDest = "iframe",
            ),
        )

        // Confirmed 404/410/500 on the exact embed document (fragment stripped) triggers failover
        assertTrue(
            EmbedNavigationPolicy.shouldTriggerFailover(
                isForMainFrame = false,
                requestUrl = "https://animeav1.uns.bio/",
                currentEmbedUrl = embed,
                hasActiveVideo = false,
                statusCode = 404,
                secFetchDest = "iframe",
            ),
        )
        assertTrue(
            EmbedNavigationPolicy.shouldTriggerFailover(
                isForMainFrame = false,
                requestUrl = "https://animeav1.uns.bio/",
                currentEmbedUrl = embed,
                hasActiveVideo = false,
                statusCode = 502,
                secFetchDest = "document",
            ),
        )
        assertTrue(
            EmbedNavigationPolicy.shouldTriggerFailover(
                isForMainFrame = true,
                requestUrl = "https://other.example.com/error",
                currentEmbedUrl = embed,
                hasActiveVideo = false,
                statusCode = 500,
            ),
        )
    }

    @Test
    fun `isObservedMediaTrafficUrl detects media streams and rejects previews or insecure urls`() {
        assertTrue(EmbedNavigationPolicy.isObservedMediaTrafficUrl("https://cdn.example.com/v1/master.m3u8?token=1"))
        assertTrue(EmbedNavigationPolicy.isObservedMediaTrafficUrl("https://cdn.example.com/v1/seg-001.ts"))
        assertTrue(EmbedNavigationPolicy.isObservedMediaTrafficUrl("https://cdn.example.com/v1/chunk.m4s?sig=x"))
        assertTrue(EmbedNavigationPolicy.isObservedMediaTrafficUrl("https://cdn.example.com/video.mp4"))

        assertFalse(EmbedNavigationPolicy.isObservedMediaTrafficUrl("https://cdn.example.com/thumb/preview.mp4"))
        assertFalse(EmbedNavigationPolicy.isObservedMediaTrafficUrl("https://cdn.example.com/sprite.m3u8"))
        assertFalse(EmbedNavigationPolicy.isObservedMediaTrafficUrl("http://cdn.example.com/video.mp4"))
        assertFalse(EmbedNavigationPolicy.isObservedMediaTrafficUrl("https://127.0.0.1/master.m3u8"))
    }

    @Test
    fun `bridge script uses debounced addedNodes scan and relaxed interval while keeping compatibility markers`() {
        val script = WebEmbedBridge.buildDocumentStartScript()
        assertTrue(script.contains("shadowRoot"))
        assertTrue(script.contains("isConnected"))
        assertTrue(script.contains("durationchange"))
        assertTrue(script.contains("addedNodes"))
        assertTrue(script.contains("2500"))
        assertTrue(script.contains("styleInjected"))
    }

    @Test
    fun `viewmodel ignores stale failover error keeps soft 408 selectable and avoids state churn on live ticks`() = runTest {
        val http = AnimeAv1HttpClient(context)
        val remote = AnimeAv1RemoteDataSource(http)
        val engine = ServerPrewarmEngine(remote, db.koriDao())
        val preloadManager = VideoPreloadManager(context, http)
        val prefs = UserPreferencesRepository(context)
        val repo = AnimeRepository(context, http, remote, db.koriDao(), prefs, engine, preloadManager)

        val vm = PlayerViewModel(
            slug = "test-anime",
            initialEpisode = 1,
            previewTitle = "Test Anime",
            previewPosterUrl = "https://cdn.animeav1.com/covers/1.jpg",
            initialCategoryId = 1,
            repository = repo,
        )

        val serverA = VideoSource("HLS", "https://player.zilla-networks.com/play/sub-a", AudioTrackType.SUB)
        val serverB = VideoSource("MP4Upload", "https://mp4upload.com/embed-sub-b.html", AudioTrackType.SUB)
        val entryA = PreparedServerEntry(
            source = serverA,
            playback = ResolvedPlayback.WebEmbed(serverA.url, mapOf("Referer" to "https://animeav1.com/"), serverA),
            healthState = ServerHealthState.EMBED_READY,
            healthScore = 0.9f,
        )
        val entryB = PreparedServerEntry(
            source = serverB,
            playback = ResolvedPlayback.WebEmbed(serverB.url, mapOf("Referer" to "https://animeav1.com/"), serverB),
            healthState = ServerHealthState.EMBED_READY,
            healthScore = 0.8f,
        )

        vm.selectPreparedServer(entryA, currentPositionMs = 12_000L)
        vm.selectPreparedServer(entryB, currentPositionMs = 15_000L)

        // Late error from Server A must NOT mark Server B as failed
        vm.onActivePlaybackFailed(
            reason = "Timeout tardío",
            statusCode = 408,
            currentPositionMs = 16_000L,
            expectedSourceUrl = serverA.url,
        )
        assertEquals(serverB, vm.uiState.value.selectedSource)
        assertNull(vm.uiState.value.failoverNotice)

        // Live position ticks must NOT churn uiState.savedPositionMs
        assertEquals(15_000L, vm.uiState.value.savedPositionMs)
        vm.onLivePositionChanged(positionMs = 42_000L, durationMs = 1_400_000L)
        assertEquals(15_000L, vm.uiState.value.savedPositionMs)

        // Explicit server selection still preserves the live in-memory position when called with 0L
        vm.selectPreparedServer(entryA, currentPositionMs = 0L)
        assertEquals(42_000L, vm.uiState.value.savedPositionMs)

        // Soft 408 failure must keep playback non-null in preparedServers when updating, and use 30s cooldown
        val engineCooldownStart = System.currentTimeMillis()
        engine.reportPlaybackFailure(
            slug = "test-anime",
            episodeNumber = 1,
            audio = AudioTrackType.SUB,
            failedSource = serverA,
            statusCode = 408,
            reason = "Tiempo de espera agotado",
            invalidatePlaybackInCache = false,
        )
        advanceUntilIdle()
        val health = db.koriDao().getAllServerHealth().firstOrNull { it.serverName == "HLS" }
        assertNotNull(health)
        assertEquals(408, health!!.lastStatusCode)
        val cooldownDelta = health.cooldownUntil - engineCooldownStart
        assertTrue("Expected ~30s soft cooldown, got ${cooldownDelta}ms", cooldownDelta in 20_000L..45_000L)
    }
}
