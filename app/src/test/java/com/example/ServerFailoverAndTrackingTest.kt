package com.example

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.network.AnimeAv1HttpClient
import com.example.data.local.KoriDao
import com.example.data.local.KoriDatabase
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.ServerHealthEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.player.ServerPrewarmEngine
import com.example.data.scraper.AnimeAv1RemoteDataSource
import com.example.data.scraper.NuxtHtmlParser
import com.example.domain.model.AudioTrackType
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ResolvedPlayback
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import com.example.domain.model.WatchStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ServerFailoverAndTrackingTest {

    private lateinit var db: KoriDatabase
    private lateinit var dao: KoriDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KoriDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.koriDao()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `extractDirectStreamUrl decodes base64 atob stream url`() {
        val streamUrl = "https://cdn-hls.zilla-networks.com/v1/master.m3u8?token=xyz"
        val encoded = Base64.encodeToString(streamUrl.toByteArray(), Base64.NO_WRAP)
        val html = "<script>var src = atob(\"$encoded\");</script>"

        val resolved = NuxtHtmlParser.extractDirectStreamUrl(html)
        assertEquals(streamUrl, resolved)
    }

    @Test
    fun `server health scoring penalizes cooldowns and rewards low latency`() {
        val now = 1_000_000L
        val healthyFast = ServerHealthEntity(
            serverKey = "hls_cdn.example.com",
            serverName = "HLS",
            host = "cdn.example.com",
            successCount = 10,
            failureCount = 0,
            lastStatusCode = 200,
            avgLatencyMs = 220L,
            lastCheckedAt = now,
            cooldownUntil = 0L,
        )
        val failingCooldown = ServerHealthEntity(
            serverKey = "mega_mega.nz",
            serverName = "Mega",
            host = "mega.nz",
            successCount = 1,
            failureCount = 4,
            lastStatusCode = 404,
            avgLatencyMs = 1800L,
            lastCheckedAt = now,
            cooldownUntil = now + 60_000L,
        )

        val fastScore = healthyFast.computeHealthScore(now)
        val cooldownScore = failingCooldown.computeHealthScore(now)

        assertTrue(fastScore > 0.9f)
        assertEquals(0.05f, cooldownScore, 0.001f)
    }

    @Test
    fun `dao persists anime tracking status transitions and watch history`() = runTest {
        val entity = SavedAnimeEntity(
            slug = "one-piece",
            id = "197",
            title = "One Piece",
            synopsis = "Piratas",
            categoryId = 1,
            categoryName = "TV Anime",
            posterUrl = "https://cdn.animeav1.com/covers/197.jpg",
            score = 8.7,
            episodesCount = 12,
            watchStatus = WatchStatus.PLAN_TO_WATCH.name,
            lastWatchedEpisode = 0,
        )
        dao.upsertSavedAnime(entity)

        val loaded = dao.getSavedEntry("one-piece")
        assertNotNull(loaded)
        assertEquals(WatchStatus.PLAN_TO_WATCH.name, loaded!!.watchStatus)

        dao.upsertSavedAnime(
            loaded.copy(
                watchStatus = WatchStatus.WATCHING.name,
                lastWatchedEpisode = 3,
            ),
        )
        dao.upsertWatchHistory(
            WatchHistoryEntity(
                key = WatchHistoryEntity.keyFor("one-piece", 3),
                slug = "one-piece",
                animeTitle = "One Piece",
                posterUrl = entity.posterUrl,
                episodeNumber = 3,
                positionMs = 1_300_000L,
                durationMs = 1_440_000L,
                completed = true,
            ),
        )

        val updated = dao.getSavedEntry("one-piece")
        assertEquals(WatchStatus.WATCHING.name, updated?.watchStatus)
        assertEquals(3, updated?.lastWatchedEpisode)

        val epHistory = dao.getHistoryEntry(WatchHistoryEntity.keyFor("one-piece", 3))
        assertTrue(epHistory?.completed == true)

        dao.deleteHistoryEntry(WatchHistoryEntity.keyFor("one-piece", 3))
        assertNull(dao.getHistoryEntry(WatchHistoryEntity.keyFor("one-piece", 3)))
    }

    @Test
    fun `reportPlaybackFailure puts server in cooldown and clears health on reset`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val http = AnimeAv1HttpClient(context)
        val remote = AnimeAv1RemoteDataSource(http)
        val engine = ServerPrewarmEngine(remote, dao)

        val source = VideoSource(
            server = "HLS",
            url = "https://player.zilla-networks.com/play/dead404",
            audioType = AudioTrackType.SUB,
        )
        engine.reportPlaybackFailure(
            slug = "dandadan",
            episodeNumber = 1,
            audio = AudioTrackType.SUB,
            failedSource = source,
            statusCode = 404,
            reason = "HTTP 404",
        )

        val healthRows = dao.getAllServerHealth()
        assertEquals(1, healthRows.size)
        val row = healthRows.first()
        assertEquals(404, row.lastStatusCode)
        assertEquals(1, row.failureCount)
        assertTrue(row.cooldownUntil > System.currentTimeMillis())

        engine.reportPlaybackSuccess(
            source = source.copy(url = "https://pixeldrain.com/u/good123"),
            latencyMs = 180L,
        )
        assertEquals(2, dao.getAllServerHealth().size)

        dao.clearServerHealth()
        assertTrue(dao.getAllServerHealth().isEmpty())
    }

    @Test
    fun `prepared cache keys isolate canonical episodes and provider failures`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = ServerPrewarmEngine(
            remote = AnimeAv1RemoteDataSource(AnimeAv1HttpClient(context)),
            dao = dao,
            sourceResolver = { _, source, score ->
                PreparedServerEntry(
                    source = source,
                    playback = ResolvedPlayback.WebEmbed(source.url, emptyMap(), source),
                    healthState = ServerHealthState.EMBED_READY,
                    healthScore = score,
                )
            },
        )
        val canonicalByProvider = AnimeProviderId.entries.associateWith { provider ->
            "${provider.baseUrl}/episodes/cache-identity"
        }
        val sourceByProvider = AnimeProviderId.entries.associateWith { provider ->
            VideoSource(
                server = "Fixture ${provider.key}",
                url = "https://embed.example/${provider.key}",
                audioType = AudioTrackType.SUB,
            )
        }

        AnimeProviderId.entries.forEach { provider ->
            engine.prepareServersParallel(
                baseUrl = provider.baseUrl,
                slug = "same-slug",
                episodeNumber = 1,
                audio = AudioTrackType.SUB,
                sources = listOf(checkNotNull(sourceByProvider[provider])),
                preferredServer = "HLS",
                providerId = provider,
                canonicalEpisodeUrl = checkNotNull(canonicalByProvider[provider]),
                onProgressiveUpdate = {},
            )
        }

        val sameProviderDifferentEpisodeUrl = "https://tioanime.com/ver/same-slug-2"
        assertNull(
            engine.getCachedPrepared(
                slug = "same-slug",
                episodeNumber = 1,
                audio = AudioTrackType.SUB,
                providerId = AnimeProviderId.TIOANIME,
                canonicalEpisodeUrl = sameProviderDifferentEpisodeUrl,
            ),
        )

        AnimeProviderId.entries.filter { it != AnimeProviderId.ANIMEAV1 }.forEach { provider ->
            engine.reportPlaybackFailure(
                slug = "same-slug",
                episodeNumber = 1,
                audio = AudioTrackType.SUB,
                failedSource = checkNotNull(sourceByProvider[provider]),
                statusCode = 404,
                invalidatePlaybackInCache = true,
                providerId = provider,
                canonicalEpisodeUrl = checkNotNull(canonicalByProvider[provider]),
            )
            val failedProviderEntry = engine.getCachedPrepared(
                slug = "same-slug",
                episodeNumber = 1,
                audio = AudioTrackType.SUB,
                providerId = provider,
                canonicalEpisodeUrl = checkNotNull(canonicalByProvider[provider]),
            )?.single()
            assertNull(failedProviderEntry?.playback)
            val animeAv1Entry = engine.getCachedPrepared(
                slug = "same-slug",
                episodeNumber = 1,
                audio = AudioTrackType.SUB,
                providerId = AnimeProviderId.ANIMEAV1,
                canonicalEpisodeUrl = checkNotNull(canonicalByProvider[AnimeProviderId.ANIMEAV1]),
            )?.single()
            assertNotNull(animeAv1Entry?.playback)
        }
    }

    @Test
    fun `resolveAndProbeSource preserves exact unmodified embed url`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val http = AnimeAv1HttpClient(context)
        val remote = AnimeAv1RemoteDataSource(http)

        val pdrainUrl = "https://pixeldrain.com/u/MJzY7Ab1?embed"
        val pdrainEntry = remote.resolveAndProbeSource(
            baseUrl = "https://animeav1.com",
            source = VideoSource(server = "PDrain", url = pdrainUrl, audioType = AudioTrackType.DUB),
        )
        assertTrue(pdrainEntry.playback is ResolvedPlayback.WebEmbed)
        assertEquals(pdrainUrl, (pdrainEntry.playback as ResolvedPlayback.WebEmbed).embedUrl)

        val upnUrl = "https://animeav1.uns.bio/#tauy6t"
        val upnEntry = remote.resolveAndProbeSource(
            baseUrl = "https://animeav1.com",
            source = VideoSource(server = "UPNShare", url = upnUrl, audioType = AudioTrackType.SUB),
        )
        assertTrue(upnEntry.playback is ResolvedPlayback.WebEmbed)
        assertEquals(upnUrl, (upnEntry.playback as ResolvedPlayback.WebEmbed).embedUrl)
    }
}
