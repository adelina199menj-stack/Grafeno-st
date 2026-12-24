package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.monitoring.RuntimeMetricsMonitor
import com.example.data.local.KoriDatabase
import com.example.data.local.PlaybackSessionEntity
import com.example.data.local.SearchHistoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupAndMigrationTest {

    @Test
    fun `room v2 database migrates cleanly through v4 without schema mismatch`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v2_v4.db"
        context.deleteDatabase(dbName)

        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create a real v2 SQLite database matching pre-migration schema
        val v2Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            v2Db.execSQL(
                """
                CREATE TABLE saved_anime (
                    slug TEXT NOT NULL PRIMARY KEY,
                    id TEXT NOT NULL,
                    title TEXT NOT NULL,
                    synopsis TEXT NOT NULL,
                    categoryId INTEGER NOT NULL,
                    categoryName TEXT NOT NULL,
                    posterUrl TEXT NOT NULL,
                    score REAL,
                    episodesCount INTEGER NOT NULL,
                    addedAt INTEGER NOT NULL,
                    watchStatus TEXT NOT NULL,
                    lastWatchedEpisode INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            v2Db.execSQL(
                """
                CREATE TABLE watch_history (
                    key TEXT NOT NULL PRIMARY KEY,
                    slug TEXT NOT NULL,
                    animeTitle TEXT NOT NULL,
                    posterUrl TEXT NOT NULL,
                    episodeNumber INTEGER NOT NULL,
                    positionMs INTEGER NOT NULL,
                    durationMs INTEGER NOT NULL,
                    watchedAt INTEGER NOT NULL,
                    completed INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            v2Db.execSQL(
                """
                CREATE TABLE server_health (
                    serverKey TEXT NOT NULL PRIMARY KEY,
                    serverName TEXT NOT NULL,
                    host TEXT NOT NULL,
                    successCount INTEGER NOT NULL,
                    failureCount INTEGER NOT NULL,
                    lastStatusCode INTEGER NOT NULL,
                    avgLatencyMs INTEGER NOT NULL,
                    lastCheckedAt INTEGER NOT NULL,
                    cooldownUntil INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            v2Db.execSQL(
                """
                INSERT INTO watch_history VALUES (
                    'frieren_ep_1', 'frieren', 'Frieren', 'https://example.com/p.jpg',
                    1, 60000, 1440000, 1700000000000, 0
                )
                """.trimIndent(),
            )
            v2Db.version = 2
        } finally {
            v2Db.close()
        }

        val migratedDb = Room.databaseBuilder(context, KoriDatabase::class.java, dbName)
            .addMigrations(
                KoriDatabase.MIGRATION_1_2,
                KoriDatabase.MIGRATION_2_3,
                KoriDatabase.MIGRATION_3_4,
            )
            .allowMainThreadQueries()
            .build()

        try {
            val dao = migratedDb.koriDao()
            val migratedHistory = dao.getHistoryEntry("frieren_ep_1")
            assertNotNull(migratedHistory)
            assertEquals(1, migratedHistory?.categoryId)

            val sessionId = dao.insertPlaybackSession(
                PlaybackSessionEntity(
                    slug = "frieren",
                    animeTitle = "Frieren",
                    posterUrl = "https://example.com/p.jpg",
                    categoryId = 1,
                    episodeNumber = 1,
                    startedAtMs = 1_000L,
                    endedAtMs = 61_000L,
                    watchedDurationMs = 60_000L,
                    playbackSpeed = 1.25f,
                    dayKey = 20261216,
                    hourOfDay = 20,
                ),
            )
            assertTrue(sessionId > 0L)

            dao.upsertSearchHistory(
                SearchHistoryEntity(
                    queryKey = "frieren|movie|fantasia|2023|emision|popular",
                    queryText = "frieren",
                    filterSummary = "Películas • Fantasía • 2023 • En emisión • Populares",
                    categorySlug = "movie",
                    genreSlug = "fantasia",
                    year = 2023,
                    statusParam = "emision",
                    sortOrderParam = "popular",
                    searchedAt = 1700000005000L,
                ),
            )
            val historyRows = dao.observeSearchHistory().first()
            assertEquals(1, historyRows.size)
            assertEquals("frieren", historyRows.first().queryText)
            assertEquals(2023, historyRows.first().year)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `main activity starts up cleanly without throwing`() {
        org.robolectric.shadows.ShadowChoreographer.setPostFrameCallbackDelay(16)
        try {
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            val activity = controller.get()
            assertNotNull(activity)
            controller.pause().stop().destroy()
        } finally {
            org.robolectric.shadows.ShadowChoreographer.reset()
        }
    }

    @Test
    fun `runtime metrics monitor reads real heap and active threads`() {
        val snapshot = RuntimeMetricsMonitor.sampleOnce()
        assertTrue(snapshot.heapMaxMb > 0.0)
        assertTrue(snapshot.heapUsedMb >= 0.0)
        assertTrue(snapshot.activeThreads > 0)
    }
}
