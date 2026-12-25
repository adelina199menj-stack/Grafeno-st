package com.example.data.remote.firebase

import androidx.annotation.Keep
import com.example.data.local.SavedAnimeEntity
import com.example.domain.model.BannerAudioConfig
import com.example.domain.model.BannerAudioSourceType
import com.example.domain.model.BannerGradientConfig
import com.example.domain.model.BannerGradientStyle
import com.example.domain.model.CommunityCosmeticPreset
import com.example.domain.model.CosmeticKind
import com.example.domain.model.CosmeticPlacementBounds
import com.example.domain.model.CosmeticPlacementConfig
import com.example.domain.model.FrameOrnament
import com.example.domain.model.FrameShape
import com.example.domain.model.FrameStrokeStyle
import com.example.domain.model.GenreStatEntry
import com.example.domain.model.HandleValidator
import com.example.domain.model.MediaSourceType
import com.example.domain.model.ModularEffectConfig
import com.example.domain.model.ModularFrameConfig
import com.example.domain.model.PinnedFavoriteAnime
import com.example.domain.model.PointClaimsState
import com.example.domain.model.ProfileArtworkCatalog
import com.example.domain.model.ProfileEffectType
import com.example.domain.model.PublicLibraryItem
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.PurchaseReceiptRecord
import com.example.domain.model.StoreBundleConfig
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.StoreItemRarity
import com.example.domain.model.StoreWalletState
import com.example.domain.model.WatchStatus
import com.example.domain.model.normalizeHexColor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

fun ModularFrameConfig.toFirestoreMap(): Map<String, Any> {
    val safe = clamped()
    return mapOf(
        "shape" to safe.shape.name,
        "strokeStyle" to safe.strokeStyle.name,
        "primaryColorHex" to safe.primaryColorHex,
        "secondaryColorHex" to safe.secondaryColorHex,
        "tertiaryColorHex" to safe.tertiaryColorHex,
        "strokeWidthDp" to safe.strokeWidthDp.toDouble(),
        "glowRadiusDp" to safe.glowRadiusDp.toDouble(),
        "doubleRing" to safe.doubleRing,
        "ornament" to safe.ornament.name,
        "speedMultiplier" to safe.speedMultiplier.toDouble(),
    )
}

fun modularFrameFromMap(raw: Map<String, Any?>?): ModularFrameConfig {
    if (raw.isNullOrEmpty()) return ModularFrameConfig()
    return ModularFrameConfig(
        shape = FrameShape.fromName(raw["shape"] as? String),
        strokeStyle = FrameStrokeStyle.fromName(raw["strokeStyle"] as? String),
        primaryColorHex = normalizeHexColor(raw["primaryColorHex"] as? String, "#33C9FF"),
        secondaryColorHex = normalizeHexColor(raw["secondaryColorHex"] as? String, "#7B4DFF"),
        tertiaryColorHex = normalizeHexColor(raw["tertiaryColorHex"] as? String, "#22D3EE"),
        strokeWidthDp = (raw["strokeWidthDp"] as? Number)?.toFloat() ?: 3.5f,
        glowRadiusDp = (raw["glowRadiusDp"] as? Number)?.toFloat() ?: 12f,
        doubleRing = (raw["doubleRing"] as? Boolean) ?: true,
        ornament = FrameOrnament.fromName(raw["ornament"] as? String),
        speedMultiplier = (raw["speedMultiplier"] as? Number)?.toFloat() ?: 1.0f,
    ).clamped()
}

fun ModularEffectConfig.toFirestoreMap(): Map<String, Any> {
    val safe = clamped()
    return mapOf(
        "effectType" to safe.effectType.name,
        "accentColorHex" to safe.accentColorHex,
        "secondaryColorHex" to safe.secondaryColorHex,
        "speedMultiplier" to safe.speedMultiplier.toDouble(),
        "intensity" to safe.intensity.toDouble(),
    )
}

fun modularEffectFromMap(raw: Map<String, Any?>?): ModularEffectConfig {
    if (raw.isNullOrEmpty()) return ModularEffectConfig()
    return ModularEffectConfig(
        effectType = ProfileEffectType.fromName(raw["effectType"] as? String),
        accentColorHex = normalizeHexColor(raw["accentColorHex"] as? String, "#33C9FF"),
        secondaryColorHex = normalizeHexColor(raw["secondaryColorHex"] as? String, "#7B4DFF"),
        speedMultiplier = (raw["speedMultiplier"] as? Number)?.toFloat() ?: 1.0f,
        intensity = (raw["intensity"] as? Number)?.toFloat() ?: 0.7f,
    ).clamped()
}

fun StoreBundleConfig.toFirestoreMap(): Map<String, Any> {
    val safe = clamped()
    return mapOf(
        "includeAvatar" to safe.includeAvatar,
        "avatarType" to safe.avatarType.name,
        "avatarValue" to safe.avatarValue.take(380_000),
        "includeBanner" to safe.includeBanner,
        "bannerType" to safe.bannerType.name,
        "bannerValue" to safe.bannerValue.take(380_000),
        "bannerAudio" to safe.bannerAudio.toFirestoreMap(),
        "includeFrame" to safe.includeFrame,
        "frameMediaType" to safe.frameMediaType.name,
        "frameMediaValue" to safe.frameMediaValue.take(380_000),
        "frameConfig" to safe.frameConfig.toFirestoreMap(),
        "placementConfig" to safe.placementConfig.toFirestoreMap(),
    )
}

@Suppress("UNCHECKED_CAST")
fun storeBundleFromMap(raw: Map<String, Any?>?): StoreBundleConfig {
    if (raw.isNullOrEmpty()) return StoreBundleConfig()
    return StoreBundleConfig(
        includeAvatar = (raw["includeAvatar"] as? Boolean) ?: false,
        avatarType = MediaSourceType.fromName(raw["avatarType"] as? String),
        avatarValue = (raw["avatarValue"] as? String) ?: ProfileArtworkCatalog.DEFAULT_AVATAR_ID,
        includeBanner = (raw["includeBanner"] as? Boolean) ?: false,
        bannerType = MediaSourceType.fromName(raw["bannerType"] as? String),
        bannerValue = (raw["bannerValue"] as? String) ?: ProfileArtworkCatalog.DEFAULT_BANNER_ID,
        bannerAudio = bannerAudioFromMap(raw["bannerAudio"] as? Map<String, Any?>),
        includeFrame = (raw["includeFrame"] as? Boolean) ?: false,
        frameMediaType = MediaSourceType.fromName(raw["frameMediaType"] as? String),
        frameMediaValue = (raw["frameMediaValue"] as? String).orEmpty(),
        frameConfig = modularFrameFromMap(raw["frameConfig"] as? Map<String, Any?>),
        placementConfig = cosmeticPlacementFromMap(raw["placementConfig"] as? Map<String, Any?>),
    ).clamped()
}

fun BannerGradientConfig.toFirestoreMap(): Map<String, Any> {
    val safe = clamped()
    return mapOf(
        "enabled" to safe.enabled,
        "style" to safe.style.name,
        "topColorHex" to safe.topColorHex,
        "midColorHex" to safe.midColorHex,
        "bottomColorHex" to safe.bottomColorHex,
        "accentColorHex" to safe.accentColorHex,
        "coverage" to safe.coverage.toDouble(),
        "intensity" to safe.intensity.toDouble(),
        "patternScale" to safe.patternScale.toDouble(),
        "animated" to safe.animated,
        "foregroundOverlay" to safe.foregroundOverlay,
    )
}

fun bannerGradientFromMap(raw: Map<String, Any?>?): BannerGradientConfig {
    if (raw.isNullOrEmpty()) return BannerGradientConfig()
    return BannerGradientConfig(
        enabled = (raw["enabled"] as? Boolean) ?: false,
        style = BannerGradientStyle.fromName(raw["style"] as? String),
        topColorHex = normalizeHexColor(raw["topColorHex"] as? String, "#060E1F"),
        midColorHex = normalizeHexColor(raw["midColorHex"] as? String, "#0A1A36"),
        bottomColorHex = normalizeHexColor(raw["bottomColorHex"] as? String, "#060B16"),
        accentColorHex = normalizeHexColor(raw["accentColorHex"] as? String, "#38BDF8"),
        coverage = (raw["coverage"] as? Number)?.toFloat() ?: 0.56f,
        intensity = (raw["intensity"] as? Number)?.toFloat() ?: 0.68f,
        patternScale = (raw["patternScale"] as? Number)?.toFloat() ?: 0.92f,
        animated = (raw["animated"] as? Boolean) ?: true,
        foregroundOverlay = (raw["foregroundOverlay"] as? Boolean) ?: false,
    ).clamped()
}

fun CosmeticPlacementConfig.toFirestoreMap(): Map<String, Any> {
    val safe = clamped()
    return mapOf(
        "profileScale" to safe.profileScale.toDouble(),
        "profileOffsetX" to safe.profileOffsetX.toDouble(),
        "profileOffsetY" to safe.profileOffsetY.toDouble(),
        "bannerAlignX" to safe.bannerAlignX.toDouble(),
        "bannerAlignY" to safe.bannerAlignY.toDouble(),
        "bannerZoom" to safe.bannerZoom.toDouble(),
        "commentScale" to safe.commentScale.toDouble(),
        "commentOffsetX" to safe.commentOffsetX.toDouble(),
        "commentOffsetY" to safe.commentOffsetY.toDouble(),
        "commentBannerAlignX" to safe.commentBannerAlignX.toDouble(),
        "commentBannerAlignY" to safe.commentBannerAlignY.toDouble(),
        "commentBannerZoom" to safe.commentBannerZoom.toDouble(),
    )
}

fun cosmeticPlacementFromMap(raw: Map<String, Any?>?): CosmeticPlacementConfig {
    if (raw.isNullOrEmpty()) return CosmeticPlacementConfig()
    return CosmeticPlacementConfig(
        profileScale = (raw["profileScale"] as? Number)?.toFloat() ?: 1.0f,
        profileOffsetX = (raw["profileOffsetX"] as? Number)?.toFloat() ?: 0f,
        profileOffsetY = (raw["profileOffsetY"] as? Number)?.toFloat() ?: 0f,
        bannerAlignX = (raw["bannerAlignX"] as? Number)?.toFloat() ?: 0f,
        bannerAlignY = (raw["bannerAlignY"] as? Number)?.toFloat() ?: 0f,
        bannerZoom = (raw["bannerZoom"] as? Number)?.toFloat() ?: 1.0f,
        commentScale = (raw["commentScale"] as? Number)?.toFloat() ?: 1.0f,
        commentOffsetX = (raw["commentOffsetX"] as? Number)?.toFloat() ?: 0f,
        commentOffsetY = (raw["commentOffsetY"] as? Number)?.toFloat() ?: 0f,
        commentBannerAlignX = (raw["commentBannerAlignX"] as? Number)?.toFloat() ?: 0f,
        commentBannerAlignY = (raw["commentBannerAlignY"] as? Number)?.toFloat() ?: 0f,
        commentBannerZoom = (raw["commentBannerZoom"] as? Number)?.toFloat() ?: 1.0f,
    ).clamped()
}

fun BannerAudioConfig.toFirestoreMap(): Map<String, Any> {
    val safe = clamped()
    return mapOf(
        "sourceType" to safe.sourceType.name,
        "audioValue" to safe.audioValue,
        "title" to safe.title,
        "mimeType" to safe.mimeType,
        "volume" to safe.volume.toDouble(),
        "loop" to safe.loop,
    )
}

fun bannerAudioFromMap(raw: Map<String, Any?>?): BannerAudioConfig {
    if (raw.isNullOrEmpty()) return BannerAudioConfig()
    return BannerAudioConfig(
        sourceType = BannerAudioSourceType.fromName(raw["sourceType"] as? String),
        audioValue = (raw["audioValue"] as? String).orEmpty(),
        title = (raw["title"] as? String).orEmpty(),
        mimeType = (raw["mimeType"] as? String).orEmpty().ifBlank { "audio/mpeg" },
        volume = (raw["volume"] as? Number)?.toFloat() ?: 0.72f,
        loop = (raw["loop"] as? Boolean) ?: true,
    ).clamped()
}

private fun PinnedFavoriteAnime.toFirestoreMap(): Map<String, Any> {
    val raw = mutableMapOf<String, Any?>(
        "slug" to slug.take(160),
        "title" to title.take(200),
        "posterUrl" to posterUrl.take(600),
        "categoryName" to categoryName.take(60),
        "score" to score?.takeIf { !it.isNaN() && it in 0.0..10.0 },
    )
    @Suppress("UNCHECKED_CAST")
    return raw.filterValues { it != null } as Map<String, Any>
}

private fun pinnedFavoriteFromMap(raw: Map<String, Any?>): PinnedFavoriteAnime? {
    val slug = (raw["slug"] as? String)?.trim().orEmpty()
    val title = (raw["title"] as? String)?.trim().orEmpty()
    if (slug.isEmpty() || title.isEmpty()) return null
    return PinnedFavoriteAnime(
        slug = slug,
        title = title,
        posterUrl = (raw["posterUrl"] as? String).orEmpty(),
        categoryName = (raw["categoryName"] as? String).orEmpty().ifBlank { "TV Anime" },
        score = (raw["score"] as? Number)?.toDouble(),
    )
}

private fun GenreStatEntry.toFirestoreMap(): Map<String, Any> = mapOf(
    "genre" to genre.take(40),
    "count" to count.coerceIn(0, 10000),
    "percentage" to percentage.coerceIn(0, 100),
)

private fun genreStatFromMap(raw: Map<String, Any?>): GenreStatEntry? {
    val genre = (raw["genre"] as? String)?.trim().orEmpty()
    if (genre.isEmpty()) return null
    return GenreStatEntry(
        genre = genre,
        count = ((raw["count"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
        percentage = ((raw["percentage"] as? Number)?.toInt() ?: 0).coerceIn(0, 100),
    )
}

@Keep
@IgnoreExtraProperties
data class PublicUserProfileDoc(
    val userId: String = "",
    val username: String = "Explorador",
    val handle: String = "",
    val handleLower: String = "",
    val usernameLower: String = "",
    val bio: String = "",
    val currentStatus: String = "",
    val avatarType: String = MediaSourceType.PRESET.name,
    val avatarValue: String = ProfileArtworkCatalog.DEFAULT_AVATAR_ID,
    val bannerType: String = MediaSourceType.PRESET.name,
    val bannerValue: String = ProfileArtworkCatalog.DEFAULT_BANNER_ID,
    val commentBannerType: String = MediaSourceType.PRESET.name,
    val commentBannerValue: String = "",
    val bannerAlignX: Double = 0.0,
    val bannerAlignY: Double = 0.0,
    val frameScale: Double = 1.0,
    val showPublicLibrary: Boolean = true,
    val publicVisible: Boolean = true,
    val visibleStatuses: List<String> = WatchStatus.entries.map { it.name },
    val badges: List<String> = listOf("Coleccionista"),
    val pinnedFavorites: List<Map<String, Any?>> = emptyList(),
    val genreStats: List<Map<String, Any?>> = emptyList(),
    val recentActivityTitle: String = "",
    val recentActivityDetail: String = "",
    val totalWatchMinutes: Long = 0L,
    val activeFrame: Map<String, Any?> = ModularFrameConfig().toFirestoreMap(),
    val activeEffect: Map<String, Any?> = ModularEffectConfig().toFirestoreMap(),
    val bannerGradient: Map<String, Any?> = BannerGradientConfig().toFirestoreMap(),
    val frameMediaType: String = MediaSourceType.PRESET.name,
    val frameMediaValue: String = "",
    val placementConfig: Map<String, Any?> = CosmeticPlacementConfig().toFirestoreMap(),
    val bannerAudio: Map<String, Any?> = BannerAudioConfig().toFirestoreMap(),
    val equippedAvatarId: String = "",
    val equippedBannerId: String = "",
    val equippedCommentBannerId: String = "",
    val equippedFrameId: String = "",
    val equippedEffectId: String = "",
    val savedCount: Long = 0L,
    val watchingCount: Long = 0L,
    val completedCount: Long = 0L,
    val watchedEpisodesCount: Long = 0L,
    val adminIdentity: Map<String, Any?> = emptyMap(),
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): PublicUserProfile {
        val cleanHandle = HandleValidator.normalize(handleLower.ifBlank { handle })
        val cleanName = username.ifBlank { "Explorador" }
        val legacyScale = frameScale.toFloat().coerceIn(
            CosmeticPlacementBounds.MIN_FRAME_SCALE,
            CosmeticPlacementBounds.MAX_FRAME_SCALE,
        )
        val parsedPlacement = if (placementConfig.isEmpty()) {
            CosmeticPlacementConfig(
                profileScale = legacyScale,
                bannerAlignX = bannerAlignX.toFloat().coerceIn(-1f, 1f),
                bannerAlignY = bannerAlignY.toFloat().coerceIn(-1f, 1f),
            ).clamped()
        } else {
            cosmeticPlacementFromMap(placementConfig)
        }
        return PublicUserProfile(
            userId = userId,
            username = cleanName,
            handle = cleanHandle,
            handleLower = cleanHandle,
            usernameLower = usernameLower.ifBlank { cleanName.lowercase() },
            bio = bio,
            currentStatus = currentStatus,
            avatarType = MediaSourceType.fromName(avatarType),
            avatarValue = avatarValue.ifBlank { ProfileArtworkCatalog.DEFAULT_AVATAR_ID },
            bannerType = MediaSourceType.fromName(bannerType),
            bannerValue = bannerValue.ifBlank { ProfileArtworkCatalog.DEFAULT_BANNER_ID },
            commentBannerType = MediaSourceType.fromName(commentBannerType),
            commentBannerValue = commentBannerValue.trim(),
            bannerAlignX = bannerAlignX.toFloat().coerceIn(-1f, 1f),
            bannerAlignY = bannerAlignY.toFloat().coerceIn(-1f, 1f),
            frameScale = legacyScale,
            showPublicLibrary = showPublicLibrary,
            publicVisible = publicVisible,
            visibleStatuses = visibleStatuses.mapNotNull { raw ->
                WatchStatus.entries.firstOrNull { it.name == raw }
            }.distinct().ifEmpty { WatchStatus.entries },
            badges = badges.filter { it.isNotBlank() && !it.equals("Otaku", ignoreCase = true) }.take(4),
            pinnedFavorites = pinnedFavorites.mapNotNull(::pinnedFavoriteFromMap).take(5),
            genreStats = com.example.domain.model.GenreAffinityCalculator.sanitizeGenreStats(
                genreStats.mapNotNull(::genreStatFromMap),
                maxEntries = 6,
            ),
            recentActivityTitle = recentActivityTitle,
            recentActivityDetail = recentActivityDetail,
            totalWatchMinutes = totalWatchMinutes.toInt().coerceAtLeast(0),
            activeFrame = modularFrameFromMap(activeFrame),
            activeEffect = modularEffectFromMap(activeEffect),
            bannerGradient = bannerGradientFromMap(bannerGradient),
            frameMediaType = MediaSourceType.fromName(frameMediaType),
            frameMediaValue = frameMediaValue,
            placementConfig = parsedPlacement,
            bannerAudio = bannerAudioFromMap(bannerAudio),
            equippedAvatarId = equippedAvatarId,
            equippedBannerId = equippedBannerId,
            equippedCommentBannerId = equippedCommentBannerId,
            equippedFrameId = equippedFrameId,
            equippedEffectId = equippedEffectId,
            savedCount = savedCount.toInt().coerceAtLeast(0),
            watchingCount = watchingCount.toInt().coerceAtLeast(0),
            completedCount = completedCount.toInt().coerceAtLeast(0),
            watchedEpisodesCount = watchedEpisodesCount.toInt().coerceAtLeast(0),
            adminIdentity = com.example.domain.model.AdminIdentityStyle.fromMap(adminIdentity),
            updatedAtMs = updatedAtMs,
        )
    }

    companion object {
        fun fromDomain(profile: PublicUserProfile, ownerUid: String): PublicUserProfileDoc {
            val safeBadges = profile.badges.map { it.trim().take(24) }
                .filter { it.isNotEmpty() && !it.equals("Otaku", ignoreCase = true) }
                .take(4)
            val safeStatuses = profile.visibleStatuses.distinct().map { it.name }.take(3)
            val cleanName = profile.username.trim().ifBlank { "Explorador" }.take(40)
            val cleanHandle = HandleValidator.normalize(profile.handleLower.ifBlank { profile.handle })
            return PublicUserProfileDoc(
                userId = ownerUid,
                username = cleanName,
                handle = cleanHandle,
                handleLower = cleanHandle,
                usernameLower = cleanName.lowercase(),
                bio = profile.bio.trim().take(240),
                currentStatus = profile.currentStatus.trim().take(100),
                avatarType = profile.avatarType.name,
                avatarValue = profile.avatarValue.take(200_000),
                bannerType = profile.bannerType.name,
                bannerValue = profile.bannerValue.take(380_000),
                commentBannerType = profile.commentBannerType.name,
                commentBannerValue = profile.commentBannerValue.trim().take(380_000),
                bannerAlignX = profile.bannerAlignX.toDouble().coerceIn(-1.0, 1.0),
                bannerAlignY = profile.bannerAlignY.toDouble().coerceIn(-1.0, 1.0),
                frameScale = profile.frameScale.toDouble().coerceIn(
                    CosmeticPlacementBounds.MIN_FRAME_SCALE.toDouble(),
                    CosmeticPlacementBounds.MAX_FRAME_SCALE.toDouble(),
                ),
                showPublicLibrary = profile.showPublicLibrary,
                publicVisible = true,
                visibleStatuses = safeStatuses,
                badges = safeBadges,
                pinnedFavorites = profile.pinnedFavorites.take(5).map { it.toFirestoreMap() },
                genreStats = com.example.domain.model.GenreAffinityCalculator.sanitizeGenreStats(
                    profile.genreStats,
                    maxEntries = 6,
                ).map { it.toFirestoreMap() },
                recentActivityTitle = profile.recentActivityTitle.trim().take(240),
                recentActivityDetail = profile.recentActivityDetail.trim().take(160),
                totalWatchMinutes = profile.totalWatchMinutes.toLong().coerceIn(0L, 10_000_000L),
                activeFrame = profile.activeFrame.toFirestoreMap(),
                activeEffect = profile.activeEffect.toFirestoreMap(),
                bannerGradient = profile.bannerGradient.toFirestoreMap(),
                frameMediaType = profile.frameMediaType.name,
                frameMediaValue = profile.frameMediaValue.take(220_000),
                placementConfig = profile.effectiveProfilePlacement.toFirestoreMap(),
                bannerAudio = profile.bannerAudio.toFirestoreMap(),
                equippedAvatarId = profile.equippedAvatarId.trim().take(120),
                equippedBannerId = profile.equippedBannerId.trim().take(120),
                equippedCommentBannerId = profile.equippedCommentBannerId.trim().take(120),
                equippedFrameId = profile.equippedFrameId.trim().take(120),
                equippedEffectId = profile.equippedEffectId.trim().take(120),
                savedCount = profile.savedCount.toLong().coerceIn(0L, 10_000L),
                watchingCount = profile.watchingCount.toLong().coerceIn(0L, 10_000L),
                completedCount = profile.completedCount.toLong().coerceIn(0L, 10_000L),
                watchedEpisodesCount = profile.watchedEpisodesCount.toLong().coerceIn(0L, 100_000L),
                updatedAtMs = profile.updatedAtMs.coerceAtLeast(System.currentTimeMillis()),
            )
        }
    }

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val cleanName = username.ifBlank { "Explorador" }.take(40)
        val cleanHandle = HandleValidator.normalize(handleLower.ifBlank { handle })
        return mapOf(
            "userId" to ownerUid,
            "username" to cleanName,
            "handle" to cleanHandle,
            "handleLower" to cleanHandle,
            "usernameLower" to cleanName.lowercase(),
            "bio" to bio.take(240),
            "currentStatus" to currentStatus.take(100),
            "avatarType" to MediaSourceType.fromName(avatarType).name,
            "avatarValue" to avatarValue.take(200_000),
            "bannerType" to MediaSourceType.fromName(bannerType).name,
            "bannerValue" to bannerValue.take(380_000),
            "commentBannerType" to MediaSourceType.fromName(commentBannerType).name,
            "commentBannerValue" to commentBannerValue.trim().take(380_000),
            "bannerAlignX" to bannerAlignX.coerceIn(-1.0, 1.0),
            "bannerAlignY" to bannerAlignY.coerceIn(-1.0, 1.0),
            "frameScale" to frameScale.coerceIn(
                CosmeticPlacementBounds.MIN_FRAME_SCALE.toDouble(),
                CosmeticPlacementBounds.MAX_FRAME_SCALE.toDouble(),
            ),
            "showPublicLibrary" to showPublicLibrary,
            "publicVisible" to publicVisible,
            "visibleStatuses" to visibleStatuses.take(3),
            "badges" to badges.take(4),
            "pinnedFavorites" to pinnedFavorites.take(5),
            "genreStats" to genreStats.take(6),
            "recentActivityTitle" to recentActivityTitle.take(240),
            "recentActivityDetail" to recentActivityDetail.take(160),
            "totalWatchMinutes" to totalWatchMinutes.coerceIn(0L, 10_000_000L),
            "activeFrame" to modularFrameFromMap(activeFrame).toFirestoreMap(),
            "activeEffect" to modularEffectFromMap(activeEffect).toFirestoreMap(),
            "bannerGradient" to bannerGradientFromMap(bannerGradient).toFirestoreMap(),
            "frameMediaType" to MediaSourceType.fromName(frameMediaType).name,
            "frameMediaValue" to frameMediaValue.take(220_000),
            "placementConfig" to cosmeticPlacementFromMap(placementConfig).toFirestoreMap(),
            "bannerAudio" to bannerAudioFromMap(bannerAudio).toFirestoreMap(),
            "equippedAvatarId" to equippedAvatarId.take(120),
            "equippedBannerId" to equippedBannerId.take(120),
            "equippedCommentBannerId" to equippedCommentBannerId.take(120),
            "equippedFrameId" to equippedFrameId.take(120),
            "equippedEffectId" to equippedEffectId.take(120),
            "savedCount" to savedCount.coerceIn(0L, 10_000L),
            "watchingCount" to watchingCount.coerceIn(0L, 10_000L),
            "completedCount" to completedCount.coerceIn(0L, 10_000L),
            "watchedEpisodesCount" to watchedEpisodesCount.coerceIn(0L, 100_000L),
            "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }

    fun toUpdateMap(): Map<String, Any> {
        val cleanName = username.ifBlank { "Explorador" }.take(40)
        val cleanHandle = HandleValidator.normalize(handleLower.ifBlank { handle })
        return mapOf(
            "username" to cleanName,
            "handle" to cleanHandle,
            "handleLower" to cleanHandle,
            "usernameLower" to cleanName.lowercase(),
            "bio" to bio.take(240),
            "currentStatus" to currentStatus.take(100),
            "avatarType" to MediaSourceType.fromName(avatarType).name,
            "avatarValue" to avatarValue.take(200_000),
            "bannerType" to MediaSourceType.fromName(bannerType).name,
            "bannerValue" to bannerValue.take(380_000),
            "commentBannerType" to MediaSourceType.fromName(commentBannerType).name,
            "commentBannerValue" to commentBannerValue.trim().take(380_000),
            "bannerAlignX" to bannerAlignX.coerceIn(-1.0, 1.0),
            "bannerAlignY" to bannerAlignY.coerceIn(-1.0, 1.0),
            "frameScale" to frameScale.coerceIn(
                CosmeticPlacementBounds.MIN_FRAME_SCALE.toDouble(),
                CosmeticPlacementBounds.MAX_FRAME_SCALE.toDouble(),
            ),
            "showPublicLibrary" to showPublicLibrary,
            "publicVisible" to publicVisible,
            "visibleStatuses" to visibleStatuses.take(3),
            "badges" to badges.take(4),
            "pinnedFavorites" to pinnedFavorites.take(5),
            "genreStats" to genreStats.take(6),
            "recentActivityTitle" to recentActivityTitle.take(240),
            "recentActivityDetail" to recentActivityDetail.take(160),
            "totalWatchMinutes" to totalWatchMinutes.coerceIn(0L, 10_000_000L),
            "activeFrame" to modularFrameFromMap(activeFrame).toFirestoreMap(),
            "activeEffect" to modularEffectFromMap(activeEffect).toFirestoreMap(),
            "bannerGradient" to bannerGradientFromMap(bannerGradient).toFirestoreMap(),
            "frameMediaType" to MediaSourceType.fromName(frameMediaType).name,
            "frameMediaValue" to frameMediaValue.take(220_000),
            "placementConfig" to cosmeticPlacementFromMap(placementConfig).toFirestoreMap(),
            "bannerAudio" to bannerAudioFromMap(bannerAudio).toFirestoreMap(),
            "equippedAvatarId" to equippedAvatarId.take(120),
            "equippedBannerId" to equippedBannerId.take(120),
            "equippedCommentBannerId" to equippedCommentBannerId.take(120),
            "equippedFrameId" to equippedFrameId.take(120),
            "equippedEffectId" to equippedEffectId.take(120),
            "savedCount" to savedCount.coerceIn(0L, 10_000L),
            "watchingCount" to watchingCount.coerceIn(0L, 10_000L),
            "completedCount" to completedCount.coerceIn(0L, 10_000L),
            "watchedEpisodesCount" to watchedEpisodesCount.coerceIn(0L, 100_000L),
            "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}

internal fun snapshotToPublicUserProfile(
    snap: com.google.firebase.firestore.DocumentSnapshot,
): PublicUserProfile? {
    if (!snap.exists()) return null
    val doc = snap.toObject(
        PublicUserProfileDoc::class.java,
        com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
    ) ?: return null
    val base = doc.toDomain()
    if (base.adminIdentity.enabled || base.adminIdentity.isAdminIdentity) return base
    val rawAdminMap = snap.get("adminIdentity") as? Map<*, *> ?: return base
    val normalized = buildMap<String, Any?> {
        rawAdminMap.forEach { (k, v) ->
            if (k is String) put(k, v)
        }
    }
    if (normalized.isEmpty()) return base
    return base.copy(
        adminIdentity = com.example.domain.model.AdminIdentityStyle.fromMap(normalized),
    )
}

@Keep
@IgnoreExtraProperties
data class PublicLibraryItemDoc(
    val userId: String = "",
    val slug: String = "",
    val title: String = "",
    val categoryId: Long = 1L,
    val categoryName: String = "TV Anime",
    val posterUrl: String = "",
    val score: Double? = null,
    val episodesCount: Long = 0L,
    val watchStatus: String = WatchStatus.WATCHING.name,
    val lastWatchedEpisode: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): PublicLibraryItem = PublicLibraryItem(
        userId = userId,
        slug = slug,
        title = title,
        categoryId = categoryId.toInt(),
        categoryName = categoryName,
        posterUrl = posterUrl,
        score = score,
        episodesCount = episodesCount.toInt(),
        watchStatus = WatchStatus.fromName(watchStatus),
        lastWatchedEpisode = lastWatchedEpisode.toInt(),
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val safeScore = score?.takeIf { !it.isNaN() && it in 0.0..10.0 }
        val raw = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "slug" to slug.ifBlank { "unknown" }.take(160),
            "title" to title.ifBlank { slug }.take(240),
            "categoryId" to categoryId.coerceIn(0L, 20L),
            "categoryName" to categoryName.take(60),
            "posterUrl" to posterUrl.take(600),
            "score" to safeScore,
            "episodesCount" to episodesCount.coerceIn(0L, 10_000L),
            "watchStatus" to WatchStatus.fromName(watchStatus).name,
            "lastWatchedEpisode" to lastWatchedEpisode.coerceIn(0L, 10_000L),
            "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    fun toUpdateMap(): Map<String, Any> {
        val safeScore = score?.takeIf { !it.isNaN() && it in 0.0..10.0 }
        val raw = mutableMapOf<String, Any?>(
            "title" to title.ifBlank { slug }.take(240),
            "categoryId" to categoryId.coerceIn(0L, 20L),
            "categoryName" to categoryName.take(60),
            "posterUrl" to posterUrl.take(600),
            "score" to safeScore,
            "episodesCount" to episodesCount.coerceIn(0L, 10_000L),
            "watchStatus" to WatchStatus.fromName(watchStatus).name,
            "lastWatchedEpisode" to lastWatchedEpisode.coerceIn(0L, 10_000L),
            "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    companion object {
        fun fromSavedEntity(entity: SavedAnimeEntity, ownerUid: String): PublicLibraryItemDoc =
            PublicLibraryItemDoc(
                userId = ownerUid,
                slug = entity.slug,
                title = entity.title,
                categoryId = entity.categoryId.toLong(),
                categoryName = entity.categoryName,
                posterUrl = entity.posterUrl,
                score = entity.score,
                episodesCount = entity.episodesCount.toLong(),
                watchStatus = WatchStatus.fromName(entity.watchStatus).name,
                lastWatchedEpisode = entity.lastWatchedEpisode.toLong(),
                updatedAtMs = entity.updatedAt,
            )
    }
}

@Keep
@IgnoreExtraProperties
data class CommunityCosmeticDoc(
    val cosmeticId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val name: String = "",
    val description: String = "",
    val kind: String = CosmeticKind.BUNDLE.name,
    val frameConfig: Map<String, Any?> = ModularFrameConfig().toFirestoreMap(),
    val effectConfig: Map<String, Any?> = ModularEffectConfig().toFirestoreMap(),
    val usageCount: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): CommunityCosmeticPreset = CommunityCosmeticPreset(
        cosmeticId = cosmeticId,
        authorId = authorId,
        authorName = authorName.ifBlank { "Creador" },
        name = name.ifBlank { "Diseño modular" },
        description = description,
        kind = CosmeticKind.fromName(kind),
        frameConfig = modularFrameFromMap(frameConfig),
        effectConfig = modularEffectFromMap(effectConfig),
        usageCount = usageCount.toInt().coerceAtLeast(0),
        updatedAtMs = updatedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class StoreCosmeticDoc(
    val itemId: String = "",
    val category: String = StoreCategory.FRAME.name,
    val title: String = "",
    val description: String = "",
    val rarity: String = StoreItemRarity.ESSENTIAL.name,
    val pricePoints: Long = 0L,
    val mediaType: String = MediaSourceType.PRESET.name,
    val mediaValue: String = "",
    val frameConfig: Map<String, Any?> = ModularFrameConfig().toFirestoreMap(),
    val effectConfig: Map<String, Any?> = ModularEffectConfig().toFirestoreMap(),
    val placementConfig: Map<String, Any?> = CosmeticPlacementConfig().toFirestoreMap(),
    val bannerAudio: Map<String, Any?> = BannerAudioConfig().toFirestoreMap(),
    val bundleConfig: Map<String, Any?>? = null,
    val active: Boolean = true,
    val featured: Boolean = false,
    val createdBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): StoreCosmeticItem = StoreCosmeticItem(
        itemId = itemId,
        category = StoreCategory.fromName(category),
        title = title.ifBlank { "Artículo" },
        description = description,
        rarity = StoreItemRarity.fromName(rarity),
        pricePoints = pricePoints.toInt().coerceIn(0, 100_000),
        mediaType = MediaSourceType.fromName(mediaType),
        mediaValue = mediaValue,
        frameConfig = modularFrameFromMap(frameConfig),
        effectConfig = ModularEffectConfig(effectType = ProfileEffectType.NONE),
        placementConfig = cosmeticPlacementFromMap(placementConfig),
        bannerAudio = bannerAudioFromMap(bannerAudio),
        bundleConfig = storeBundleFromMap(bundleConfig),
        active = active,
        featured = featured,
        createdBy = createdBy,
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(adminEmailOrUid: String): Map<String, Any> {
        val cleanTitle = title.trim().ifBlank { "Artículo" }.let {
            if (it.length < 2) it.padEnd(2, '_') else it.take(50)
        }
        val safeCategory = StoreCategory.fromName(category)
        val base = linkedMapOf<String, Any>(
            "itemId" to sanitizeFirestoreDocId(itemId),
            "category" to safeCategory.name,
            "title" to cleanTitle,
            "description" to description.trim().take(180),
            "rarity" to StoreItemRarity.fromName(rarity).name,
            "pricePoints" to pricePoints.coerceIn(0L, 100_000L),
            "mediaType" to MediaSourceType.fromName(mediaType).name,
            "mediaValue" to mediaValue.take(380_000),
            "frameConfig" to modularFrameFromMap(frameConfig).toFirestoreMap(),
            "effectConfig" to ModularEffectConfig(effectType = ProfileEffectType.NONE).toFirestoreMap(),
            "placementConfig" to cosmeticPlacementFromMap(placementConfig).toFirestoreMap(),
            "bannerAudio" to bannerAudioFromMap(bannerAudio).toFirestoreMap(),
            "active" to active,
            "featured" to featured,
            "createdBy" to adminEmailOrUid.take(128).ifBlank { "admin" },
            "updatedAtMs" to updatedAtMs.coerceAtLeast(System.currentTimeMillis()),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (safeCategory == StoreCategory.BUNDLE || !bundleConfig.isNullOrEmpty()) {
            base["bundleConfig"] = storeBundleFromMap(bundleConfig).toFirestoreMap()
        }
        return base
    }

    fun toUpdateMap(): Map<String, Any> {
        val cleanTitle = title.trim().ifBlank { "Artículo" }.let {
            if (it.length < 2) it.padEnd(2, '_') else it.take(50)
        }
        val safeCategory = StoreCategory.fromName(category)
        val base = linkedMapOf<String, Any>(
            "category" to safeCategory.name,
            "title" to cleanTitle,
            "description" to description.trim().take(180),
            "rarity" to StoreItemRarity.fromName(rarity).name,
            "pricePoints" to pricePoints.coerceIn(0L, 100_000L),
            "mediaType" to MediaSourceType.fromName(mediaType).name,
            "mediaValue" to mediaValue.take(380_000),
            "frameConfig" to modularFrameFromMap(frameConfig).toFirestoreMap(),
            "effectConfig" to ModularEffectConfig(effectType = ProfileEffectType.NONE).toFirestoreMap(),
            "placementConfig" to cosmeticPlacementFromMap(placementConfig).toFirestoreMap(),
            "bannerAudio" to bannerAudioFromMap(bannerAudio).toFirestoreMap(),
            "active" to active,
            "featured" to featured,
            "updatedAtMs" to System.currentTimeMillis(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (safeCategory == StoreCategory.BUNDLE || !bundleConfig.isNullOrEmpty()) {
            base["bundleConfig"] = storeBundleFromMap(bundleConfig).toFirestoreMap()
        }
        return base
    }

    companion object {
        fun fromDomain(item: StoreCosmeticItem, creator: String): StoreCosmeticDoc = StoreCosmeticDoc(
            itemId = sanitizeFirestoreDocId(item.itemId),
            category = item.category.name,
            title = item.title,
            description = item.description,
            rarity = item.rarity.name,
            pricePoints = item.pricePoints.toLong().coerceIn(0L, 100_000L),
            mediaType = item.mediaType.name,
            mediaValue = item.mediaValue,
            frameConfig = item.frameConfig.toFirestoreMap(),
            effectConfig = ModularEffectConfig(effectType = ProfileEffectType.NONE).toFirestoreMap(),
            placementConfig = item.placementConfig.toFirestoreMap(),
            bannerAudio = item.bannerAudio.toFirestoreMap(),
            bundleConfig = if (item.category == StoreCategory.BUNDLE) {
                item.bundleConfig.toFirestoreMap()
            } else {
                null
            },
            active = item.active,
            featured = item.featured,
            createdBy = creator.take(128).ifBlank { "admin" },
            updatedAtMs = System.currentTimeMillis(),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class StoreWalletDoc(
    val userId: String = "",
    val ownedItemIds: List<String> = emptyList(),
    val spentPoints: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): StoreWalletState = StoreWalletState(
        ownedItemIds = ownedItemIds.filter { it.isNotBlank() }.toSet(),
        spentPoints = spentPoints.toInt().coerceAtLeast(0),
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "ownedItemIds" to ownedItemIds.distinct().take(300),
        "spentPoints" to spentPoints.coerceIn(0L, 10_000_000L),
        "updatedAtMs" to updatedAtMs.coerceAtLeast(System.currentTimeMillis()),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "ownedItemIds" to ownedItemIds.distinct().take(300),
        "spentPoints" to spentPoints.coerceIn(0L, 10_000_000L),
        "updatedAtMs" to updatedAtMs.coerceAtLeast(System.currentTimeMillis()),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class UsernameReservationDoc(
    val handle: String = "",
    val handleLower: String = "",
    val userId: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(ownerUid: String, normalizedHandle: String): Map<String, Any> = mapOf(
        "handle" to normalizedHandle,
        "handleLower" to normalizedHandle,
        "userId" to ownerUid,
        "updatedAtMs" to System.currentTimeMillis(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(ownerUid: String, normalizedHandle: String): Map<String, Any> = mapOf(
        "handle" to normalizedHandle,
        "handleLower" to normalizedHandle,
        "userId" to ownerUid,
        "updatedAtMs" to System.currentTimeMillis(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class PointClaimsDoc(
    val userId: String = "",
    val claimedEpisodeKeys: List<String> = emptyList(),
    val claimedCompletedSlugs: List<String> = emptyList(),
    val claimedSavedSlugs: List<String> = emptyList(),
    val dailyDateKey: String = "",
    val dailyEarnedPoints: Long = 0L,
    val lifetimeEarnedPoints: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): PointClaimsState = PointClaimsState(
        claimedEpisodeKeys = claimedEpisodeKeys.filter { it.isNotBlank() }.toSet(),
        claimedCompletedSlugs = claimedCompletedSlugs.filter { it.isNotBlank() }.toSet(),
        claimedSavedSlugs = claimedSavedSlugs.filter { it.isNotBlank() }.toSet(),
        dailyDateKey = dailyDateKey,
        dailyEarnedPoints = dailyEarnedPoints.toInt().coerceAtLeast(0),
        lifetimeEarnedPoints = lifetimeEarnedPoints.toInt().coerceAtLeast(0),
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "claimedEpisodeKeys" to claimedEpisodeKeys.distinct().take(5000),
        "claimedCompletedSlugs" to claimedCompletedSlugs.distinct().take(2000),
        "claimedSavedSlugs" to claimedSavedSlugs.distinct().take(2000),
        "dailyDateKey" to dailyDateKey.take(16),
        "dailyEarnedPoints" to dailyEarnedPoints.coerceIn(0L, 100_000L),
        "lifetimeEarnedPoints" to lifetimeEarnedPoints.coerceIn(0L, 10_000_000L),
        "updatedAtMs" to updatedAtMs.coerceAtLeast(System.currentTimeMillis()),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "claimedEpisodeKeys" to claimedEpisodeKeys.distinct().take(5000),
        "claimedCompletedSlugs" to claimedCompletedSlugs.distinct().take(2000),
        "claimedSavedSlugs" to claimedSavedSlugs.distinct().take(2000),
        "dailyDateKey" to dailyDateKey.take(16),
        "dailyEarnedPoints" to dailyEarnedPoints.coerceIn(0L, 100_000L),
        "lifetimeEarnedPoints" to lifetimeEarnedPoints.coerceIn(0L, 10_000_000L),
        "updatedAtMs" to updatedAtMs.coerceAtLeast(System.currentTimeMillis()),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    companion object {
        fun fromDomain(state: PointClaimsState, ownerUid: String): PointClaimsDoc = PointClaimsDoc(
            userId = ownerUid,
            claimedEpisodeKeys = state.claimedEpisodeKeys.distinct().take(5000),
            claimedCompletedSlugs = state.claimedCompletedSlugs.distinct().take(2000),
            claimedSavedSlugs = state.claimedSavedSlugs.distinct().take(2000),
            dailyDateKey = state.dailyDateKey.take(16),
            dailyEarnedPoints = state.dailyEarnedPoints.toLong().coerceAtLeast(0L),
            lifetimeEarnedPoints = state.lifetimeEarnedPoints.toLong().coerceAtLeast(0L),
            updatedAtMs = state.updatedAtMs.coerceAtLeast(System.currentTimeMillis()),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PurchaseReceiptDoc(
    val receiptId: String = "",
    val userId: String = "",
    val itemId: String = "",
    val itemTitle: String = "",
    val pricePoints: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): PurchaseReceiptRecord = PurchaseReceiptRecord(
        receiptId = receiptId,
        userId = userId,
        itemId = itemId,
        itemTitle = itemTitle,
        pricePoints = pricePoints.toInt().coerceAtLeast(0),
        createdAtMs = createdAtMs,
    )

    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "receiptId" to sanitizeFirestoreDocId(receiptId),
        "userId" to ownerUid,
        "itemId" to itemId.take(120),
        "itemTitle" to itemTitle.take(60),
        "pricePoints" to pricePoints.coerceIn(0L, 100_000L),
        "createdAtMs" to createdAtMs.coerceAtLeast(System.currentTimeMillis()),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}
