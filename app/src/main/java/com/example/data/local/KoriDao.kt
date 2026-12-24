package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface KoriDao {
    @Query("SELECT * FROM saved_anime ORDER BY updatedAt DESC")
    fun observeSavedAnime(): Flow<List<SavedAnimeEntity>>

    @Query("SELECT * FROM saved_anime WHERE slug = :slug LIMIT 1")
    fun observeSavedEntry(slug: String): Flow<SavedAnimeEntity?>

    @Query("SELECT * FROM saved_anime WHERE slug = :slug LIMIT 1")
    suspend fun getSavedEntry(slug: String): SavedAnimeEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM saved_anime WHERE slug = :slug)")
    fun observeIsSaved(slug: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedAnime(entity: SavedAnimeEntity)

    @Query("DELETE FROM saved_anime WHERE slug = :slug")
    suspend fun deleteSavedAnime(slug: String)

    @Query("DELETE FROM saved_anime")
    suspend fun clearSavedAnime()

    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC")
    fun observeHistory(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE slug = :slug ORDER BY episodeNumber ASC")
    fun observeHistoryForSlug(slug: String): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE key = :key LIMIT 1")
    suspend fun getHistoryEntry(key: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchHistory(entity: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE key = :key")
    suspend fun deleteHistoryEntry(key: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearWatchHistory()

    @Query("SELECT * FROM server_health ORDER BY successCount DESC")
    fun observeAllServerHealth(): Flow<List<ServerHealthEntity>>

    @Query("SELECT * FROM server_health")
    suspend fun getAllServerHealth(): List<ServerHealthEntity>

    @Query("SELECT * FROM server_health WHERE serverKey = :serverKey LIMIT 1")
    suspend fun getServerHealth(serverKey: String): ServerHealthEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertServerHealth(entity: ServerHealthEntity)

    @Query("DELETE FROM server_health")
    suspend fun clearServerHealth()

    @Query("SELECT * FROM playback_sessions ORDER BY startedAtMs DESC")
    fun observePlaybackSessions(): Flow<List<PlaybackSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaybackSession(entity: PlaybackSessionEntity): Long

    @Query(
        "UPDATE playback_sessions SET endedAtMs = :endedAtMs, watchedDurationMs = :watchedDurationMs, playbackSpeed = :playbackSpeed WHERE id = :id",
    )
    suspend fun updatePlaybackSession(
        id: Long,
        endedAtMs: Long,
        watchedDurationMs: Long,
        playbackSpeed: Float,
    )

    @Query("DELETE FROM playback_sessions")
    suspend fun clearPlaybackSessions()

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun observeSearchHistory(limit: Int = 12): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchHistory(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE queryKey = :queryKey")
    suspend fun deleteSearchHistoryEntry(queryKey: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()
}
