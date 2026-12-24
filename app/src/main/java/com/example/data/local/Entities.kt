package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.WatchStatus

@Entity(
    tableName = "saved_anime",
    indices = [
        Index(value = ["watchStatus"]),
        Index(value = ["updatedAt"]),
    ],
)
data class SavedAnimeEntity(
    @PrimaryKey val slug: String,
    val id: String,
    val title: String,
    val synopsis: String,
    val categoryId: Int,
    val categoryName: String,
    val posterUrl: String,
    val score: Double?,
    val episodesCount: Int,
    val addedAt: Long = System.currentTimeMillis(),
    val watchStatus: String = WatchStatus.WATCHING.name,
    val lastWatchedEpisode: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "watch_history",
    indices = [
        Index(value = ["slug"]),
        Index(value = ["watchedAt"]),
    ],
)
data class WatchHistoryEntity(
    @PrimaryKey val key: String,
    val slug: String,
    val animeTitle: String,
    val posterUrl: String,
    val categoryId: Int = 1,
    val episodeNumber: Int,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long = System.currentTimeMillis(),
    val completed: Boolean = false,
) {
    companion object {
        fun keyFor(slug: String, episodeNumber: Int): String = "${slug}_ep_$episodeNumber"
    }
}

@Entity(
    tableName = "search_history",
    indices = [
        Index(value = ["searchedAt"]),
    ],
)
data class SearchHistoryEntity(
    @PrimaryKey val queryKey: String,
    val queryText: String,
    val filterSummary: String = "",
    val categorySlug: String? = null,
    val genreSlug: String? = null,
    val year: Int? = null,
    val statusParam: String? = null,
    val sortOrderParam: String? = null,
    val searchedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playback_sessions",
    indices = [
        Index(value = ["dayKey"]),
        Index(value = ["slug"]),
    ],
)
data class PlaybackSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val slug: String,
    val animeTitle: String,
    val posterUrl: String,
    val categoryId: Int,
    val episodeNumber: Int,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val watchedDurationMs: Long,
    val playbackSpeed: Float = 1.0f,
    val dayKey: Int,
    val hourOfDay: Int,
)

@Entity(tableName = "server_health")
data class ServerHealthEntity(
    @PrimaryKey val serverKey: String,
    val serverName: String,
    val host: String,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val lastStatusCode: Int = 200,
    val avgLatencyMs: Long = 0L,
    val lastCheckedAt: Long = System.currentTimeMillis(),
    val cooldownUntil: Long = 0L,
) {
    fun computeHealthScore(nowMs: Long = System.currentTimeMillis()): Float {
        if (cooldownUntil > nowMs) return 0.05f
        val total = successCount + failureCount
        if (total == 0) return 0.65f
        val successRatio = successCount.toFloat() / total.toFloat()
        val latencyBonus = when {
            avgLatencyMs <= 0L -> 0.10f
            avgLatencyMs < 500L -> 0.18f
            avgLatencyMs < 1500L -> 0.10f
            else -> 0.0f
        }
        return (successRatio * 0.82f + latencyBonus).coerceIn(0.05f, 1.0f)
    }
}
