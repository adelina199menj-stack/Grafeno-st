package com.example

import com.example.domain.model.EpisodeItem
import com.example.ui.screens.player.AutoNextController
import com.example.ui.screens.player.AutoNextState
import com.example.ui.screens.player.EmbedNavigationPolicy
import com.example.ui.screens.player.EmbedWatchdogTracker
import com.example.ui.screens.player.NativeModeAllowlist
import com.example.ui.screens.player.PlaybackFailureAction
import com.example.ui.screens.player.PlaybackFailureClassifier
import com.example.ui.screens.player.PlaybackFailureKind
import com.example.ui.screens.player.PlaybackSessionTracker
import com.example.ui.screens.player.PlayerLogger
import com.example.ui.screens.player.ProgressTracker
import com.example.ui.screens.player.WebEmbedBridge
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerCoreLogicTest {

    @Test
    fun `player logger redacts query strings fragments cookies and tokens`() {
        val captured = mutableListOf<String>()
        val previousSink = PlayerLogger.sink
        PlayerLogger.sink = { _, _, msg -> captured.add(msg) }
        try {
            val redactedUrl = PlayerLogger.redactUrl("https://cdn.example.com/hls/master.m3u8?token=secret123#frag")
            assertEquals("https://cdn.example.com/hls/master.m3u8", redactedUrl)

            val headers = PlayerLogger.redactHeaders(
                mapOf(
                    "Referer" to "https://example.com/",
                    "Cookie" to "session=abc",
                    "Authorization" to "Bearer xyz",
                    "User-Agent" to "TestUA",
                ),
            )
            assertFalse(headers.contains("Cookie"))
            assertFalse(headers.contains("Authorization"))
            assertTrue(headers.contains("Referer"))

            PlayerLogger.w(
                "test_event",
                mapOf(
                    "streamUrl" to "https://cdn.example.com/video.mp4?sig=topsecret",
                    "cookie" to "sid=999",
                    "authToken" to "tok_abc",
                    "status" to 403,
                ),
            )
            val line = captured.single()
            assertFalse(line.contains("topsecret"))
            assertFalse(line.contains("sid=999"))
            assertFalse(line.contains("tok_abc"))
            assertTrue(line.contains("status=403"))
        } finally {
            PlayerLogger.sink = previousSink
        }
    }

    @Test
    fun `playback failure classifier distinguishes offline timeout 404 403 5xx and decoder errors`() {
        val offline = PlaybackFailureClassifier.classifyExoPlayerError(
            errorCode = androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            errorCodeName = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED",
            httpStatusCode = null,
            isOnline = false,
            hasRetriedOnce = false,
        )
        assertEquals(PlaybackFailureKind.OFFLINE, offline.kind)
        assertEquals(PlaybackFailureAction.WAIT_FOR_NETWORK, offline.action)
        assertFalse(offline.penalizeServer)

        val gone = PlaybackFailureClassifier.classifyHttpStatus(404)
        assertEquals(PlaybackFailureKind.NOT_FOUND_OR_GONE, gone.kind)
        assertEquals(PlaybackFailureAction.HARD_FAILOVER, gone.action)
        assertTrue(gone.invalidateCache)
        assertTrue(gone.penalizeServer)

        val rateLimit = PlaybackFailureClassifier.classifyHttpStatus(429)
        assertEquals(PlaybackFailureKind.ACCESS_DENIED_OR_RATE_LIMIT, rateLimit.kind)
        assertEquals(PlaybackFailureAction.SOFT_FAILOVER, rateLimit.action)
        assertFalse(rateLimit.invalidateCache)

        val first503 = PlaybackFailureClassifier.classifyHttpStatus(503, hasRetriedOnce = false)
        assertEquals(PlaybackFailureAction.RETRY_ONCE, first503.action)
        assertFalse(first503.penalizeServer)

        val second503 = PlaybackFailureClassifier.classifyHttpStatus(503, hasRetriedOnce = true)
        assertEquals(PlaybackFailureAction.SOFT_FAILOVER, second503.action)
        assertTrue(second503.penalizeServer)

        val decoder = PlaybackFailureClassifier.classifyExoPlayerError(
            errorCode = androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            errorCodeName = "ERROR_CODE_DECODER_INIT_FAILED",
            httpStatusCode = null,
            isOnline = true,
            hasRetriedOnce = false,
        )
        assertEquals(PlaybackFailureKind.DECODER_ERROR, decoder.kind)
        assertEquals(PlaybackFailureAction.DECODER_FALLBACK_NOTICE, decoder.action)
        assertFalse(decoder.penalizeServer)
    }

    @Test
    fun `auto next controller never invents episode beyond catalog and honors cancel`() {
        val controller = AutoNextController()
        val episodes = listOf(EpisodeItem(1, 1), EpisodeItem(2, 2), EpisodeItem(5, 5))

        assertEquals(2, AutoNextController.findNextEpisodeNumber(episodes, 1))
        assertEquals(5, AutoNextController.findNextEpisodeNumber(episodes, 2))
        assertNull(AutoNextController.findNextEpisodeNumber(episodes, 5))
        assertNull(AutoNextController.findNextEpisodeNumber(emptyList(), 1))

        val countdown = controller.evaluate(
            currentEpisodeNumber = 1,
            episodes = episodes,
            autoPlayNext = true,
            positionMs = 1_195_000L,
            durationMs = 1_200_000L,
            ended = false,
        )
        assertTrue(countdown is AutoNextState.Countdown)
        assertEquals(2, (countdown as AutoNextState.Countdown).nextEpisodeNumber)

        controller.cancelCurrent()
        val afterCancel = controller.evaluate(
            currentEpisodeNumber = 1,
            episodes = episodes,
            autoPlayNext = true,
            positionMs = 1_200_000L,
            durationMs = 1_200_000L,
            ended = true,
        )
        assertEquals(AutoNextState.Cancelled, afterCancel)

        // Anuncio breve (< minMainContentDurationMs) no debe disparar auto-next.
        controller.resetForEpisode(2)
        val adEnd = controller.evaluate(
            currentEpisodeNumber = 2,
            episodes = episodes,
            autoPlayNext = true,
            positionMs = 15_000L,
            durationMs = 15_000L,
            ended = true,
            isMainContent = false,
        )
        assertEquals(AutoNextState.Hidden, adEnd)
    }

    @Test
    fun `progress tracker guards against pre-roll duration and pending resume overwrite`() {
        val tracker = ProgressTracker()
        tracker.seedFromStorage(episodeNumber = 3, savedPositionMs = 420_000L, durationMs = 1_440_000L)
        assertTrue(tracker.isResumePending(3))

        // Un tick inicial en 1s no debe sobrescribir la posición guardada de 420s.
        assertFalse(tracker.recordLivePosition(3, positionMs = 1_000L, durationMs = 1_440_000L, isEmbedMode = true))
        assertFalse(tracker.canPersist(3, positionMs = 1_000L, durationMs = 1_440_000L, allowResetToStart = false, isEmbedMode = true))
        assertEquals(420_000L, tracker.resolvePreservedPosition(3, reportedPositionMs = 1_000L, fallbackStatePositionMs = 0L))

        // Un anuncio pre-roll de 20s debe ser ignorado en modo embed.
        assertFalse(tracker.recordLivePosition(3, positionMs = 12_000L, durationMs = 20_000L, isEmbedMode = true))
        assertEquals(420_000L, tracker.getPositionMs(3))

        // Cuando el reproductor alcanza el punto de reanudación, se libera el candado.
        assertTrue(tracker.recordLivePosition(3, positionMs = 418_000L, durationMs = 1_440_000L, isEmbedMode = true))
        assertFalse(tracker.isResumePending(3))
        assertTrue(tracker.canPersist(3, positionMs = 425_000L, durationMs = 1_440_000L, allowResetToStart = false, isEmbedMode = true))

        // Seek explícito a 0 sí permite persistir reinicio.
        val seeked = tracker.recordExplicitSeek(3, positionMs = 0L, durationMs = 1_440_000L)
        assertEquals(0L, seeked)
        assertTrue(tracker.canPersist(3, positionMs = 0L, durationMs = 1_440_000L, allowResetToStart = true, isEmbedMode = false))
    }

    @Test
    fun `playback session tracker performs a single insert across overlapping flushes`() = runBlocking {
        val mono = AtomicLong(1_000L)
        val wall = AtomicLong(1_700_000_000_000L)
        val inserts = AtomicInteger(0)
        val updates = AtomicInteger(0)
        val tracker = PlaybackSessionTracker(
            monotonicMs = { mono.get() },
            wallClockMs = { wall.get() },
            persistSegment = { write ->
                if (write.existingSessionId == null) {
                    inserts.incrementAndGet()
                    42L
                } else {
                    updates.incrementAndGet()
                    write.existingSessionId
                }
            },
        )

        tracker.onTick(episodeNumber = 1, deltaMs = 2_000L, playbackSpeed = 1.0f)
        mono.addAndGet(11_000L)
        wall.addAndGet(11_000L)
        listOf(
            async { tracker.flush(resetSegment = false) },
            async { tracker.flush(resetSegment = false) },
            async { tracker.flush(resetSegment = true) },
        ).awaitAll()

        assertEquals(1, inserts.get())
        assertTrue(updates.get() >= 1)

        // Verifica captura sincrónica para onCleared().
        mono.addAndGet(5_000L)
        wall.addAndGet(5_000L)
        tracker.onTick(episodeNumber = 2, deltaMs = 2_500L, playbackSpeed = 1.25f)
        val pending = tracker.capturePendingOnClear()
        assertNotNull(pending)
        assertEquals(2, pending?.episode)
        assertEquals(2_500L, pending?.watchedDurationMs)
        assertTrue(pending?.syncToCloud == true)
    }

    @Test
    fun `embed watchdog ignores offline background and direct touch and detects stall`() {
        val tracker = EmbedWatchdogTracker(loadTimeoutMs = 5_000L, stallTimeoutMs = 4_000L)

        // Sin red ni lifecycle STARTED no debe disparar timeout.
        repeat(10) {
            assertEquals(
                EmbedWatchdogTracker.Outcome.OK,
                tracker.step(
                    tickMs = 1_000L,
                    isLifecycleStarted = false,
                    isOnline = true,
                    isDirectTouch = false,
                    hasVideo = false,
                    isPlaying = false,
                    isPaused = true,
                    isEnded = false,
                    hasActiveMediaTraffic = false,
                    currentTimeSec = 0f,
                ),
            )
            assertEquals(
                EmbedWatchdogTracker.Outcome.OK,
                tracker.step(
                    tickMs = 1_000L,
                    isLifecycleStarted = true,
                    isOnline = false,
                    isDirectTouch = false,
                    hasVideo = false,
                    isPlaying = false,
                    isPaused = true,
                    isEnded = false,
                    hasActiveMediaTraffic = false,
                    currentTimeSec = 0f,
                ),
            )
            assertEquals(
                EmbedWatchdogTracker.Outcome.OK,
                tracker.step(
                    tickMs = 1_000L,
                    isLifecycleStarted = true,
                    isOnline = true,
                    isDirectTouch = true,
                    hasVideo = false,
                    isPlaying = false,
                    isPaused = true,
                    isEnded = false,
                    hasActiveMediaTraffic = false,
                    currentTimeSec = 0f,
                ),
            )
        }

        // Vídeo activo estancado en 10.0s durante 4s debe disparar STALLED.
        var outcome = EmbedWatchdogTracker.Outcome.OK
        repeat(5) {
            outcome = tracker.step(
                tickMs = 1_000L,
                isLifecycleStarted = true,
                isOnline = true,
                isDirectTouch = false,
                hasVideo = true,
                isPlaying = true,
                isPaused = false,
                isEnded = false,
                hasActiveMediaTraffic = true,
                currentTimeSec = 10f,
            )
        }
        assertEquals(EmbedWatchdogTracker.Outcome.STALLED, outcome)
    }

    @Test
    fun `native mode allowlist enforces host rules when configured`() {
        val previous = NativeModeAllowlist.allowedHosts
        try {
            NativeModeAllowlist.allowedHosts = setOf("trusted.example", "animeav1.com")
            assertTrue(NativeModeAllowlist.isAllowed("https://trusted.example/embed/1"))
            assertTrue(NativeModeAllowlist.isAllowed("https://cdn.trusted.example/embed/1"))
            assertTrue(NativeModeAllowlist.isAllowed("https://animeav1.com/embed/1"))
            assertFalse(NativeModeAllowlist.isAllowed("http://trusted.example/embed/1"))
            assertFalse(NativeModeAllowlist.isAllowed("https://evil.example/embed/1"))
            assertFalse(NativeModeAllowlist.isAllowed("https://127.0.0.1/embed/1"))
            assertFalse(NativeModeAllowlist.isAllowed("not-a-url"))
        } finally {
            NativeModeAllowlist.allowedHosts = previous
        }
    }

    @Test
    fun `media traffic classification and bridge controls hidden contract`() {
        assertEquals(EmbedNavigationPolicy.MediaTrafficKind.HLS_MANIFEST, EmbedNavigationPolicy.classifyMediaTrafficKind("https://cdn.example.com/master.m3u8"))
        assertEquals(EmbedNavigationPolicy.MediaTrafficKind.DASH_MANIFEST, EmbedNavigationPolicy.classifyMediaTrafficKind("https://cdn.example.com/manifest.mpd"))
        assertEquals(EmbedNavigationPolicy.MediaTrafficKind.PROGRESSIVE_MP4, EmbedNavigationPolicy.classifyMediaTrafficKind("https://cdn.example.com/video.mp4"))
        assertEquals(EmbedNavigationPolicy.MediaTrafficKind.MEDIA_SEGMENT, EmbedNavigationPolicy.classifyMediaTrafficKind("https://cdn.example.com/seg1.ts"))
        assertEquals(EmbedNavigationPolicy.MediaTrafficKind.NONE, EmbedNavigationPolicy.classifyMediaTrafficKind("https://cdn.example.com/app.js"))

        val hideCmd = WebEmbedBridge.Command.SetControlsHidden(true).toJsonString()
        assertTrue(hideCmd.contains("setControlsHidden"))
        assertTrue(hideCmd.contains("true"))

        val oversized = "x".repeat(WebEmbedBridge.MAX_BRIDGE_MESSAGE_CHARS + 100)
        assertNull(WebEmbedBridge.parseIncomingMessage(oversized, "https://cdn.example.com"))

        val stateJson = """{"type":"state","isTopFrame":false,"frameHref":"https://cdn.example.com/e","hasVideo":true,"playing":false,"paused":true,"waiting":true,"ended":false,"currentTime":12.5,"duration":120.0,"rate":1.0,"controlsHidden":true}"""
        val parsed = WebEmbedBridge.parseIncomingMessage(stateJson, "https://cdn.example.com")
            as? WebEmbedBridge.ParsedBridgeMessage.State
        assertNotNull(parsed)
        assertTrue(parsed!!.state.isPaused)
        assertTrue(parsed.state.isWaiting)
        assertFalse(parsed.state.isEnded)
        assertTrue(parsed.state.controlsHidden)
    }
}
