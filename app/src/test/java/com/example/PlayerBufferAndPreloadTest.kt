package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.device.DevicePerformance
import com.example.core.device.DeviceTier
import com.example.core.network.AnimeAv1HttpClient
import com.example.data.player.VideoPreloadManager
import com.example.ui.screens.player.WebEmbedStreamObserver
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerBufferAndPreloadTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun `mediaStreamingOkHttpClient isolates dispatcher pool disables http cache and removes call timeout`() {
        val httpClient = AnimeAv1HttpClient(context)
        val defaultClient = httpClient.okHttpClient
        val mediaClient = httpClient.mediaStreamingOkHttpClient

        assertNotNull(defaultClient.cache)
        assertNull(mediaClient.cache)
        assertEquals(0, mediaClient.callTimeoutMillis)
        assertTrue(mediaClient.readTimeoutMillis >= 25_000)
        assertTrue(mediaClient.connectTimeoutMillis >= 10_000)
        assertNotSame(defaultClient.dispatcher, mediaClient.dispatcher)
        assertNotSame(defaultClient.connectionPool, mediaClient.connectionPool)
        assertTrue(mediaClient.followRedirects)
        assertFalse(mediaClient.followSslRedirects)
    }

    @Test
    fun `mediaStreamingOkHttpClient preserves public https security interceptor`() {
        val httpClient = AnimeAv1HttpClient(context)
        val req = Request.Builder()
            .url("http://cdn.example.com/video.mp4")
            .build()

        try {
            httpClient.mediaStreamingOkHttpClient.newCall(req).execute().close()
            fail("Expected IOException for non-HTTPS stream URL")
        } catch (expected: IOException) {
            assertTrue(expected.message?.contains("HTTPS") == true)
        }
    }

    @Test
    fun `device buffer profiles include back buffer and scale monotonically across tiers`() {
        val low = DevicePerformance.profileFor(DeviceTier.LOW)
        val med = DevicePerformance.profileFor(DeviceTier.MEDIUM)
        val high = DevicePerformance.profileFor(DeviceTier.HIGH)

        assertTrue(low.exoBackBufferMs > 0)
        assertTrue(low.exoBackBufferMs < med.exoBackBufferMs)
        assertTrue(med.exoBackBufferMs < high.exoBackBufferMs)

        assertTrue(low.exoMinBufferMs < med.exoMinBufferMs)
        assertTrue(med.exoMinBufferMs < high.exoMinBufferMs)

        assertTrue(low.exoMaxBufferMs < med.exoMaxBufferMs)
        assertTrue(med.exoMaxBufferMs < high.exoMaxBufferMs)

        assertTrue(low.exoMinBufferMs < low.exoMaxBufferMs)
        assertTrue(med.exoMinBufferMs < med.exoMaxBufferMs)
        assertTrue(high.exoMinBufferMs < high.exoMaxBufferMs)

        assertTrue(low.exoTargetBufferBytes < med.exoTargetBufferBytes)
        assertTrue(med.exoTargetBufferBytes < high.exoTargetBufferBytes)
    }

    @Test
    fun `video preload manager tracks playback session and defers clearCache until idle`() {
        val httpClient = AnimeAv1HttpClient(context)
        val manager = VideoPreloadManager(context, httpClient)
        try {
            assertFalse(manager.isPlaybackActive())

            // Inicializa el caché en disco antes de activar la sesión de reproducción
            val cache = manager.getOrCreateCache()
            assertNotNull(cache)
            assertNotNull(manager.createPlaybackDataSourceFactory(mapOf("Referer" to "https://animeav1.com/")))

            manager.setPlaybackSessionActive(true)
            assertTrue(manager.isPlaybackActive())

            // Solicitar precarga durante reproducción activa debe quedar bloqueado inmediatamente
            manager.preloadStreamAsync(
                streamUrl = "https://cdn.example.com/ep2/master.m3u8",
                isHls = true,
            )

            // clearCache mientras reproduce debe posponerse sin liberar el SimpleCache activo
            manager.clearCache()
            assertTrue(manager.isPlaybackActive())

            // Al terminar la sesión, ejecuta la limpieza diferida
            manager.setPlaybackSessionActive(false)
            assertFalse(manager.isPlaybackActive())
            assertEquals(0L, manager.measureCacheBytes())
        } finally {
            manager.setActivePlaybackUrl(null)
            manager.setPlaybackSessionActive(false)
            manager.clearCache()
        }
    }

    @Test
    fun `video preload manager remains active if playback url is still set after session ends`() {
        val httpClient = AnimeAv1HttpClient(context)
        val manager = VideoPreloadManager(context, httpClient)
        try {
            manager.setPlaybackSessionActive(true)
            manager.setActivePlaybackUrl("https://cdn.example.com/ep1/master.m3u8")
            assertTrue(manager.isPlaybackActive())

            manager.setPlaybackSessionActive(false)
            assertTrue(manager.isPlaybackActive())

            manager.setActivePlaybackUrl(null)
            assertFalse(manager.isPlaybackActive())
        } finally {
            manager.setActivePlaybackUrl(null)
            manager.setPlaybackSessionActive(false)
            manager.clearCache()
        }
    }

    @Test
    fun `isPotentialStreamManifestUrl accepts manifests and rejects segments or static assets`() {
        assertTrue(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/hls/master.m3u8"))
        assertTrue(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/hls/playlist.m3u8?token=abc"))
        assertTrue(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/video/ep1.mp4"))
        assertTrue(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/video/ep1.mp4?expires=123"))

        assertFalse(WebEmbedStreamObserver.isPotentialStreamManifestUrl(null))
        assertFalse(WebEmbedStreamObserver.isPotentialStreamManifestUrl(""))
        assertFalse(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/hls/seg-001.ts"))
        assertFalse(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/hls/chunk-001.m4s"))
        assertFalse(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/assets/player.js"))
        assertFalse(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/assets/style.css"))
        assertFalse(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/assets/poster.png"))
        assertFalse(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/thumb/preview.mp4"))
        assertFalse(WebEmbedStreamObserver.isPotentialStreamManifestUrl("https://cdn.example.com/sprite/index.m3u8"))
    }
}
