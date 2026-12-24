package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SavedAnimeEntity::class,
        WatchHistoryEntity::class,
        ServerHealthEntity::class,
        PlaybackSessionEntity::class,
        SearchHistoryEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class KoriDatabase : RoomDatabase() {
    abstract fun koriDao(): KoriDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_anime ADD COLUMN watchStatus TEXT NOT NULL DEFAULT 'WATCHING'")
                db.execSQL("ALTER TABLE saved_anime ADD COLUMN lastWatchedEpisode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saved_anime ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS server_health (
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
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE watch_history ADD COLUMN categoryId INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playback_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        slug TEXT NOT NULL,
                        animeTitle TEXT NOT NULL,
                        posterUrl TEXT NOT NULL,
                        categoryId INTEGER NOT NULL,
                        episodeNumber INTEGER NOT NULL,
                        startedAtMs INTEGER NOT NULL,
                        endedAtMs INTEGER NOT NULL,
                        watchedDurationMs INTEGER NOT NULL,
                        playbackSpeed REAL NOT NULL,
                        dayKey INTEGER NOT NULL,
                        hourOfDay INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_sessions_dayKey ON playback_sessions(dayKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_sessions_slug ON playback_sessions(slug)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_saved_anime_watchStatus ON saved_anime(watchStatus)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_saved_anime_updatedAt ON saved_anime(updatedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_watch_history_slug ON watch_history(slug)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_watch_history_watchedAt ON watch_history(watchedAt)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS search_history (
                        queryKey TEXT NOT NULL PRIMARY KEY,
                        queryText TEXT NOT NULL,
                        filterSummary TEXT NOT NULL,
                        categorySlug TEXT,
                        genreSlug TEXT,
                        year INTEGER,
                        statusParam TEXT,
                        sortOrderParam TEXT,
                        searchedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_search_history_searchedAt ON search_history(searchedAt)")
            }
        }
    }
}
