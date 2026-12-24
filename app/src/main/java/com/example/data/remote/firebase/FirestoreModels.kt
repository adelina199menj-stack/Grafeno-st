package com.example.data.remote.firebase

import androidx.annotation.Keep
import com.example.data.local.PlaybackSessionEntity
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.domain.model.AppSettings
import com.example.domain.model.AudioTrackType
import com.example.domain.model.WatchStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

fun sanitizeFirestoreDocId(raw: String): String {
    val cleaned = raw.trim()
        .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    return cleaned.ifBlank { "item" }.take(128)
}

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    val userId: String = "",
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null,
    val themePresetId: String = "glassmorphism:system",
    val preferredAudio: String = AudioTrackType.SUB.name,
    val preferredServer: String = "HLS",
    val seekSeconds: Int = 10,
    val autoPlayNext: Boolean = true,
    val compactGrid: Boolean = false,
    val dailyGoalMinutes: Int = 60,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val safeAudio = if (preferredAudio == AudioTrackType.DUB.name) AudioTrackType.DUB.name else AudioTrackType.SUB.name
        val base = mutableMapOf<String, Any>(
            "userId" to ownerUid,
            "themePresetId" to themePresetId.trim().ifBlank { "glassmorphism:system" }.take(40),
            "preferredAudio" to safeAudio,
            "preferredServer" to preferredServer.trim().ifBlank { "HLS" }.take(40),
            "seekSeconds" to seekSeconds.coerceIn(5, 60),
            "autoPlayNext" to autoPlayNext,
            "compactGrid" to compactGrid,
            "dailyGoalMinutes" to dailyGoalMinutes.coerceIn(15, 360),
            "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { base["displayName"] = it.take(80) }
        email?.trim()?.takeIf { it.isNotEmpty() }?.let { base["email"] = it.take(120) }
        photoUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { base["photoUrl"] = it.take(500) }
        return base
    }

    fun toUpdateMap(): Map<String, Any> {
        val safeAudio = if (preferredAudio == AudioTrackType.DUB.name) AudioTrackType.DUB.name else AudioTrackType.SUB.name
        val updates = mutableMapOf<String, Any>(
            "themePresetId" to themePresetId.trim().ifBlank { "glassmorphism:system" }.take(40),
            "preferredAudio" to safeAudio,
            "preferredServer" to preferredServer.trim().ifBlank { "HLS" }.take(40),
            "seekSeconds" to seekSeconds.coerceIn(5, 60),
            "autoPlayNext" to autoPlayNext,
            "compactGrid" to compactGrid,
            "dailyGoalMinutes" to dailyGoalMinutes.coerceIn(15, 360),
            "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["displayName"] = it.take(80) }
        email?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["email"] = it.take(120) }
        photoUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["photoUrl"] = it.take(500) }
        return updates
    }

    fun applyToSettings(current: AppSettings): AppSettings {
        val audio = AudioTrackType.entries.firstOrNull { it.name == preferredAudio } ?: current.preferredAudio
        return current.copy(
            themePresetId = themePresetId.ifBlank { current.themePresetId },
            preferredAudio = audio,
            preferredServer = preferredServer.ifBlank { current.preferredServer },
            seekSeconds = seekSeconds.coerceIn(5, 60),
            autoPlayNext = autoPlayNext,
            compactGrid = compactGrid,
            dailyGoalMinutes = dailyGoalMinutes.coerceIn(15, 360),
        )
    }

    companion object {
        fun fromSettings(
            uid: String,
            displayName: String?,
            email: String?,
            photoUrl: String?,
            settings: AppSettings,
            updatedAtMs: Long,
        ): UserProfileDoc = UserProfileDoc(
            userId = uid,
            displayName = displayName?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
            email = email?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
            photoUrl = photoUrl?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
            themePresetId = settings.themePresetId.trim().ifBlank { "glassmorphism:system" }.take(40),
            preferredAudio = settings.preferredAudio.name,
            preferredServer = settings.preferredServer.trim().ifBlank { "HLS" }.take(40),
            seekSeconds = settings.seekSeconds.coerceIn(5, 60),
            autoPlayNext = settings.autoPlayNext,
            compactGrid = settings.compactGrid,
            dailyGoalMinutes = settings.dailyGoalMinutes.coerceIn(15, 360),
            updatedAtMs = updatedAtMs.coerceAtLeast(0L),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SavedAnimeDoc(
    val userId: String = "",
    val slug: String = "",
    val animeId: String = "",
    val title: String = "",
    val synopsis: String = "",
    val categoryId: Int = 1,
    val categoryName: String = "",
    val posterUrl: String = "",
    val score: Double? = null,
    val episodesCount: Int = 0,
    val watchStatus: String = WatchStatus.WATCHING.name,
    val lastWatchedEpisode: Int = 0,
    val addedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val safeStatus = WatchStatus.entries.firstOrNull { it.name == watchStatus }?.name ?: WatchStatus.WATCHING.name
        val map = mutableMapOf<String, Any>(
            "userId" to ownerUid,
            "slug" to slug.trim().ifBlank { "anime" }.take(160),
            "animeId" to animeId.trim().take(64),
            "title" to title.trim().ifBlank { slug.ifBlank { "Anime" } }.take(240),
            "synopsis" to synopsis.take(4000),
            "categoryId" to categoryId.coerceIn(0, 20),
            "categoryName" to categoryName.take(60),
            "posterUrl" to posterUrl.take(600),
            "episodesCount" to episodesCount.coerceIn(0, 10000),
            "watchStatus" to safeStatus,
            "lastWatchedEpisode" to lastWatchedEpisode.coerceIn(0, 10000),
            "addedAtMs" to addedAtMs.coerceAtLeast(0L),
            "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        score?.let { map["score"] = it.coerceIn(0.0, 10.0) }
        return map
    }

    fun toUpdateMap(): Map<String, Any> {
        val safeStatus = WatchStatus.entries.firstOrNull { it.name == watchStatus }?.name ?: WatchStatus.WATCHING.name
        val map = mutableMapOf<String, Any>(
            "animeId" to animeId.trim().take(64),
            "title" to title.trim().ifBlank { slug.ifBlank { "Anime" } }.take(240),
            "synopsis" to synopsis.take(4000),
            "categoryId" to categoryId.coerceIn(0, 20),
            "categoryName" to categoryName.take(60),
            "posterUrl" to posterUrl.take(600),
            "episodesCount" to episodesCount.coerceIn(0, 10000),
            "watchStatus" to safeStatus,
            "lastWatchedEpisode" to lastWatchedEpisode.coerceIn(0, 10000),
            "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        score?.let { map["score"] = it.coerceIn(0.0, 10.0) }
        return map
    }

    fun toRoomEntity(): SavedAnimeEntity = SavedAnimeEntity(
        slug = slug,
        id = animeId,
        title = title,
        synopsis = synopsis,
        categoryId = categoryId,
        categoryName = categoryName,
        posterUrl = posterUrl,
        score = score,
        episodesCount = episodesCount,
        addedAt = addedAtMs,
        watchStatus = WatchStatus.entries.firstOrNull { it.name == watchStatus }?.name ?: WatchStatus.WATCHING.name,
        lastWatchedEpisode = lastWatchedEpisode,
        updatedAt = updatedAtMs,
    )

    companion object {
        fun fromRoomEntity(entity: SavedAnimeEntity, ownerUid: String): SavedAnimeDoc = SavedAnimeDoc(
            userId = ownerUid,
            slug = entity.slug.trim().take(160),
            animeId = entity.id.trim().take(64),
            title = entity.title.trim().ifBlank { entity.slug }.take(240),
            synopsis = entity.synopsis.take(4000),
            categoryId = entity.categoryId.coerceIn(0, 20),
            categoryName = entity.categoryName.take(60),
            posterUrl = entity.posterUrl.take(600),
            score = entity.score?.coerceIn(0.0, 10.0),
            episodesCount = entity.episodesCount.coerceIn(0, 10000),
            watchStatus = WatchStatus.entries.firstOrNull { it.name == entity.watchStatus }?.name ?: WatchStatus.WATCHING.name,
            lastWatchedEpisode = entity.lastWatchedEpisode.coerceIn(0, 10000),
            addedAtMs = entity.addedAt.coerceAtLeast(0L),
            updatedAtMs = entity.updatedAt.coerceAtLeast(0L),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class WatchHistoryDoc(
    val userId: String = "",
    val entryKey: String = "",
    val slug: String = "",
    val animeTitle: String = "",
    val posterUrl: String = "",
    val categoryId: Int = 1,
    val episodeNumber: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watchedAtMs: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "entryKey" to entryKey.trim().ifBlank { WatchHistoryEntity.keyFor(slug, episodeNumber) }.take(180),
        "slug" to slug.trim().ifBlank { "anime" }.take(160),
        "animeTitle" to animeTitle.trim().ifBlank { slug.ifBlank { "Anime" } }.take(240),
        "posterUrl" to posterUrl.take(600),
        "categoryId" to categoryId.coerceIn(0, 20),
        "episodeNumber" to episodeNumber.coerceIn(0, 10000),
        "positionMs" to positionMs.coerceAtLeast(0L),
        "durationMs" to durationMs.coerceAtLeast(0L),
        "watchedAtMs" to watchedAtMs.coerceAtLeast(0L),
        "completed" to completed,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "animeTitle" to animeTitle.trim().ifBlank { slug.ifBlank { "Anime" } }.take(240),
        "posterUrl" to posterUrl.take(600),
        "categoryId" to categoryId.coerceIn(0, 20),
        "positionMs" to positionMs.coerceAtLeast(0L),
        "durationMs" to durationMs.coerceAtLeast(0L),
        "watchedAtMs" to watchedAtMs.coerceAtLeast(0L),
        "completed" to completed,
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toRoomEntity(): WatchHistoryEntity = WatchHistoryEntity(
        key = entryKey.ifBlank { WatchHistoryEntity.keyFor(slug, episodeNumber) },
        slug = slug,
        animeTitle = animeTitle,
        posterUrl = posterUrl,
        categoryId = categoryId,
        episodeNumber = episodeNumber,
        positionMs = positionMs,
        durationMs = durationMs,
        watchedAt = watchedAtMs,
        completed = completed,
    )

    companion object {
        fun fromRoomEntity(entity: WatchHistoryEntity, ownerUid: String): WatchHistoryDoc = WatchHistoryDoc(
            userId = ownerUid,
            entryKey = entity.key.trim().take(180),
            slug = entity.slug.trim().take(160),
            animeTitle = entity.animeTitle.trim().ifBlank { entity.slug }.take(240),
            posterUrl = entity.posterUrl.take(600),
            categoryId = entity.categoryId.coerceIn(0, 20),
            episodeNumber = entity.episodeNumber.coerceIn(0, 10000),
            positionMs = entity.positionMs.coerceAtLeast(0L),
            durationMs = entity.durationMs.coerceAtLeast(0L),
            watchedAtMs = entity.watchedAt.coerceAtLeast(0L),
            completed = entity.completed,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PlaybackSessionDoc(
    val userId: String = "",
    val sessionKey: String = "",
    val slug: String = "",
    val animeTitle: String = "",
    val posterUrl: String = "",
    val categoryId: Int = 1,
    val episodeNumber: Int = 0,
    val startedAtMs: Long = 0L,
    val endedAtMs: Long = 0L,
    val watchedDurationMs: Long = 0L,
    val playbackSpeed: Double = 1.0,
    val dayKey: Int = 19700101,
    val hourOfDay: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val safeStart = startedAtMs.coerceAtLeast(0L)
        val safeEnd = endedAtMs.coerceAtLeast(safeStart)
        val safeKey = sessionKey.ifBlank { deterministicSessionKey(slug, episodeNumber, safeStart) }.take(128)
        return mapOf(
            "userId" to ownerUid,
            "sessionKey" to safeKey,
            "slug" to slug.trim().ifBlank { "anime" }.take(160),
            "animeTitle" to animeTitle.trim().ifBlank { slug.ifBlank { "Anime" } }.take(240),
            "posterUrl" to posterUrl.take(600),
            "categoryId" to categoryId.coerceIn(0, 20),
            "episodeNumber" to episodeNumber.coerceIn(0, 10000),
            "startedAtMs" to safeStart,
            "endedAtMs" to safeEnd,
            "watchedDurationMs" to watchedDurationMs.coerceIn(1L, 86_400_000L),
            "playbackSpeed" to playbackSpeed.coerceIn(0.25, 4.0),
            "dayKey" to dayKey.coerceIn(19700101, 29991231),
            "hourOfDay" to hourOfDay.coerceIn(0, 23),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }

    fun toUpdateMap(): Map<String, Any> {
        val safeStart = startedAtMs.coerceAtLeast(0L)
        val safeEnd = endedAtMs.coerceAtLeast(safeStart)
        return mapOf(
            "animeTitle" to animeTitle.trim().ifBlank { slug.ifBlank { "Anime" } }.take(240),
            "posterUrl" to posterUrl.take(600),
            "categoryId" to categoryId.coerceIn(0, 20),
            "episodeNumber" to episodeNumber.coerceIn(0, 10000),
            "endedAtMs" to safeEnd,
            "watchedDurationMs" to watchedDurationMs.coerceIn(1L, 86_400_000L),
            "playbackSpeed" to playbackSpeed.coerceIn(0.25, 4.0),
            "dayKey" to dayKey.coerceIn(19700101, 29991231),
            "hourOfDay" to hourOfDay.coerceIn(0, 23),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }

    fun toRoomEntity(): PlaybackSessionEntity = PlaybackSessionEntity(
        id = 0L,
        slug = slug,
        animeTitle = animeTitle,
        posterUrl = posterUrl,
        categoryId = categoryId,
        episodeNumber = episodeNumber,
        startedAtMs = startedAtMs,
        endedAtMs = endedAtMs,
        watchedDurationMs = watchedDurationMs,
        playbackSpeed = playbackSpeed.toFloat(),
        dayKey = dayKey,
        hourOfDay = hourOfDay,
    )

    companion object {
        fun deterministicSessionKey(
            slug: String,
            episodeNumber: Int,
            startedAtMs: Long,
        ): String {
            val safeEp = episodeNumber.coerceAtLeast(0)
            val safeStart = startedAtMs.coerceAtLeast(0L)
            val suffix = "_ep_${safeEp}_$safeStart"
            val maxSlugLen = (128 - suffix.length).coerceAtLeast(1)
            val safeSlug = sanitizeFirestoreDocId(slug).take(maxSlugLen)
            return "$safeSlug$suffix".take(128)
        }

        fun fromRoomEntity(entity: PlaybackSessionEntity, ownerUid: String): PlaybackSessionDoc {
            val safeStart = entity.startedAtMs.coerceAtLeast(0L)
            val safeEnd = entity.endedAtMs.coerceAtLeast(safeStart)
            return PlaybackSessionDoc(
                userId = ownerUid,
                sessionKey = deterministicSessionKey(entity.slug, entity.episodeNumber, safeStart),
                slug = entity.slug.trim().take(160),
                animeTitle = entity.animeTitle.trim().ifBlank { entity.slug }.take(240),
                posterUrl = entity.posterUrl.take(600),
                categoryId = entity.categoryId.coerceIn(0, 20),
                episodeNumber = entity.episodeNumber.coerceIn(0, 10000),
                startedAtMs = safeStart,
                endedAtMs = safeEnd,
                watchedDurationMs = entity.watchedDurationMs.coerceIn(1L, 86_400_000L),
                playbackSpeed = entity.playbackSpeed.toDouble().coerceIn(0.25, 4.0),
                dayKey = entity.dayKey.coerceIn(19700101, 29991231),
                hourOfDay = entity.hourOfDay.coerceIn(0, 23),
            )
        }
    }
}
