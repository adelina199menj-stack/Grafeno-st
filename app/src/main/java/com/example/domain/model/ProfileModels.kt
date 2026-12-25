package com.example.domain.model

import androidx.annotation.DrawableRes
import com.example.R

enum class FrameShape(val label: String) {
    CIRCLE("Círculo"),
    SQUIRCLE("Squircle"),
    HEXAGON("Hexágono"),
    OCTAGON("Octágono");

    companion object {
        fun fromName(raw: String?): FrameShape =
            entries.firstOrNull { it.name == raw } ?: CIRCLE
    }
}

enum class FrameStrokeStyle(val label: String) {
    SOLID("Sólido"),
    ROTATING_GRADIENT("Degradado vivo"),
    NEON_PULSE("Pulso neón"),
    DOUBLE_PRISM("Doble prisma");

    companion object {
        fun fromName(raw: String?): FrameStrokeStyle =
            entries.firstOrNull { it.name == raw } ?: ROTATING_GRADIENT
    }
}

enum class FrameOrnament(val label: String) {
    NONE("Sin ornamento"),
    CARDINAL_DOTS("Puntos cardinales"),
    CORNER_SPARKS("Destellos"),
    ORBIT_GEMS("Gemas orbitales"),
    CYBER_BRACKETS("Visor táctico");

    companion object {
        fun fromName(raw: String?): FrameOrnament =
            entries.firstOrNull { it.name == raw } ?: CORNER_SPARKS
    }
}

enum class ProfileEffectType(val label: String) {
    NONE("Sin efecto"),
    ORBIT_HALO("Halo orbital"),
    PULSE_AURA("Aura pulsante"),
    CYBER_SCAN("Escáner luminoso"),
    RISING_PARTICLES("Partículas estelares"),
    PRISM_WAVE("Onda prismática");

    companion object {
        fun fromName(raw: String?): ProfileEffectType =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class MediaSourceType {
    PRESET,
    DATA_URI,
    HTTPS_URL;

    companion object {
        fun fromName(raw: String?): MediaSourceType =
            entries.firstOrNull { it.name == raw } ?: PRESET
    }
}

enum class CosmeticKind(val label: String) {
    FRAME("Marco"),
    PROFILE_EFFECT("Animación"),
    BUNDLE("Conjunto");

    companion object {
        fun fromName(raw: String?): CosmeticKind =
            entries.firstOrNull { it.name == raw } ?: BUNDLE
    }
}

enum class StoreCategory(val label: String, val singularLabel: String) {
    ALL("Todo", "Artículo"),
    AVATAR("Avatares", "Avatar"),
    BANNER("Banners", "Banner"),
    COMMENT_BANNER("Comentarios", "Banner de comentarios"),
    FRAME("Marcos", "Marco"),
    TITLE("Títulos", "Título"),
    NAME_COLOR("Colores", "Color de nombre"),
    CARD_STYLE("Tarjetas", "Estilo de tarjeta"),
    BADGE("Insignias", "Insignia"),
    BUNDLE("Paquetes", "Paquete"),
    EFFECT("Efectos", "Efecto"); // Legacy parse-only value; hidden everywhere in UI

    companion object {
        fun fromName(raw: String?): StoreCategory =
            entries.firstOrNull { it.name == raw && it != ALL } ?: FRAME

        val visibleCategories: List<StoreCategory> = listOf(
            ALL, AVATAR, BANNER, COMMENT_BANNER, FRAME, TITLE, NAME_COLOR, CARD_STYLE, BADGE, BUNDLE,
        )
        val purchasableCategories: List<StoreCategory> = listOf(
            AVATAR, BANNER, COMMENT_BANNER, FRAME, TITLE, NAME_COLOR, CARD_STYLE, BADGE, BUNDLE,
        )
    }
}

enum class StoreItemRarity(val label: String, val accentHex: String) {
    ESSENTIAL("Esencial", "#38BDF8"),
    FEATURED("Destacado", "#A77BFF"),
    LIMITED("Edición Limitada", "#F59E0B");

    companion object {
        fun fromName(raw: String?): StoreItemRarity =
            entries.firstOrNull { it.name == raw } ?: ESSENTIAL
    }
}

data class ModularFrameConfig(
    val shape: FrameShape = FrameShape.CIRCLE,
    val strokeStyle: FrameStrokeStyle = FrameStrokeStyle.ROTATING_GRADIENT,
    val primaryColorHex: String = "#33C9FF",
    val secondaryColorHex: String = "#7B4DFF",
    val tertiaryColorHex: String = "#22D3EE",
    val strokeWidthDp: Float = 3.5f,
    val glowRadiusDp: Float = 12f,
    val doubleRing: Boolean = true,
    val ornament: FrameOrnament = FrameOrnament.CORNER_SPARKS,
    val speedMultiplier: Float = 1.0f,
) {
    fun clamped(): ModularFrameConfig = copy(
        primaryColorHex = normalizeHexColor(primaryColorHex, "#33C9FF"),
        secondaryColorHex = normalizeHexColor(secondaryColorHex, "#7B4DFF"),
        tertiaryColorHex = normalizeHexColor(tertiaryColorHex, "#22D3EE"),
        strokeWidthDp = strokeWidthDp.coerceIn(1.5f, 8.0f),
        glowRadiusDp = glowRadiusDp.coerceIn(0f, 24f),
        speedMultiplier = speedMultiplier.coerceIn(0.25f, 3.0f),
    )

    companion object {
        /**
         * Sentinel stored in [PublicUserProfile.frameMediaValue] when [frameMediaType] is
         * [MediaSourceType.PRESET] to indicate that the user explicitly unequipped every frame
         * (no image overlay and no geometric ring). Preserves full compatibility with existing
         * Firestore rules and older app versions.
         */
        const val NO_FRAME_VALUE = "NONE"

        fun isNoFrame(mediaType: MediaSourceType, mediaValue: String): Boolean =
            mediaType == MediaSourceType.PRESET && mediaValue.equals(NO_FRAME_VALUE, ignoreCase = true)
    }
}

data class ModularEffectConfig(
    val effectType: ProfileEffectType = ProfileEffectType.NONE,
    val accentColorHex: String = "#33C9FF",
    val secondaryColorHex: String = "#7B4DFF",
    val speedMultiplier: Float = 1.0f,
    val intensity: Float = 0.7f,
) {
    fun clamped(): ModularEffectConfig = copy(
        accentColorHex = normalizeHexColor(accentColorHex, "#33C9FF"),
        secondaryColorHex = normalizeHexColor(secondaryColorHex, "#7B4DFF"),
        speedMultiplier = speedMultiplier.coerceIn(0.25f, 3.0f),
        intensity = intensity.coerceIn(0.1f, 1.0f),
    )
}

data class PinnedFavoriteAnime(
    val slug: String = "",
    val title: String = "",
    val posterUrl: String = "",
    val categoryName: String = "TV Anime",
    val score: Double? = null,
)

data class GenreStatEntry(
    val genre: String = "",
    val count: Int = 0,
    val percentage: Int = 0,
)

enum class BannerGradientStyle(val label: String) {
    SOFT_FADE("Fundido suave"),
    BLOOD_DRIPS("Gotas de sangre"),
    INK_SPLASH("Tinta líquida"),
    MOLTEN_MAGMA("Magma fundido"),
    FROST_SHARDS("Escarcha ártica"),
    GOLDEN_ICHOR("Oro líquido"),
    ACID_SLIME("Ácido reactivo"),
    SHADOW_SMOKE("Niebla sombría"),
    CYBERPUNK_GRID("Cyberpunk"),
    AURORA_WAVE("Onda aurora"),
    RADIAL_HALO("Halo radial");

    companion object {
        fun fromName(raw: String?): BannerGradientStyle =
            entries.firstOrNull { it.name == raw } ?: SOFT_FADE
    }
}

data class BannerGradientConfig(
    val enabled: Boolean = false,
    val style: BannerGradientStyle = BannerGradientStyle.SOFT_FADE,
    val topColorHex: String = "#060E1F",
    val midColorHex: String = "#0A1A36",
    val bottomColorHex: String = "#060B16",
    val accentColorHex: String = "#38BDF8",
    val coverage: Float = 0.56f,
    val intensity: Float = 0.68f,
    val patternScale: Float = 0.92f,
    val animated: Boolean = true,
    val foregroundOverlay: Boolean = false,
) {
    fun clamped(): BannerGradientConfig = copy(
        topColorHex = normalizeHexColor(topColorHex, "#060E1F"),
        midColorHex = normalizeHexColor(midColorHex, "#0A1A36"),
        bottomColorHex = normalizeHexColor(bottomColorHex, "#060B16"),
        accentColorHex = normalizeHexColor(accentColorHex, "#38BDF8"),
        coverage = coverage.coerceIn(0.20f, 1.0f),
        intensity = intensity.coerceIn(0.10f, 1.0f),
        patternScale = patternScale.coerceIn(0.5f, 1.6f),
    )
}

data class BannerGradientPreset(
    val id: String,
    val label: String,
    val config: BannerGradientConfig,
)

object CosmeticPlacementBounds {
    const val MIN_FRAME_SCALE = 0.60f
    const val MAX_FRAME_SCALE = 1.85f
    const val MAX_FRAME_OFFSET = 0.45f
    const val MIN_BANNER_ZOOM = 1.0f
    const val MAX_BANNER_ZOOM = 2.2f
}

data class CosmeticPlacementConfig(
    val profileScale: Float = 1.0f,
    val profileOffsetX: Float = 0f,
    val profileOffsetY: Float = 0f,
    val bannerAlignX: Float = 0f,
    val bannerAlignY: Float = 0f,
    val bannerZoom: Float = 1.0f,
    val commentScale: Float = 1.0f,
    val commentOffsetX: Float = 0f,
    val commentOffsetY: Float = 0f,
    val commentBannerAlignX: Float = 0f,
    val commentBannerAlignY: Float = 0f,
    val commentBannerZoom: Float = 1.0f,
) {
    fun clamped(): CosmeticPlacementConfig = copy(
        profileScale = profileScale.coerceIn(
            CosmeticPlacementBounds.MIN_FRAME_SCALE,
            CosmeticPlacementBounds.MAX_FRAME_SCALE,
        ),
        profileOffsetX = profileOffsetX.coerceIn(
            -CosmeticPlacementBounds.MAX_FRAME_OFFSET,
            CosmeticPlacementBounds.MAX_FRAME_OFFSET,
        ),
        profileOffsetY = profileOffsetY.coerceIn(
            -CosmeticPlacementBounds.MAX_FRAME_OFFSET,
            CosmeticPlacementBounds.MAX_FRAME_OFFSET,
        ),
        bannerAlignX = bannerAlignX.coerceIn(-1f, 1f),
        bannerAlignY = bannerAlignY.coerceIn(-1f, 1f),
        bannerZoom = bannerZoom.coerceIn(
            CosmeticPlacementBounds.MIN_BANNER_ZOOM,
            CosmeticPlacementBounds.MAX_BANNER_ZOOM,
        ),
        commentScale = commentScale.coerceIn(
            CosmeticPlacementBounds.MIN_FRAME_SCALE,
            CosmeticPlacementBounds.MAX_FRAME_SCALE,
        ),
        commentOffsetX = commentOffsetX.coerceIn(
            -CosmeticPlacementBounds.MAX_FRAME_OFFSET,
            CosmeticPlacementBounds.MAX_FRAME_OFFSET,
        ),
        commentOffsetY = commentOffsetY.coerceIn(
            -CosmeticPlacementBounds.MAX_FRAME_OFFSET,
            CosmeticPlacementBounds.MAX_FRAME_OFFSET,
        ),
        commentBannerAlignX = commentBannerAlignX.coerceIn(-1f, 1f),
        commentBannerAlignY = commentBannerAlignY.coerceIn(-1f, 1f),
        commentBannerZoom = commentBannerZoom.coerceIn(
            CosmeticPlacementBounds.MIN_BANNER_ZOOM,
            CosmeticPlacementBounds.MAX_BANNER_ZOOM,
        ),
    )
}

enum class BannerAudioSourceType(val label: String) {
    NONE("Sin sonido"),
    DATA_URI("Archivo de audio"),
    HTTPS_URL("URL https://");

    companion object {
        fun fromName(raw: String?): BannerAudioSourceType =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

data class BannerAudioConfig(
    val sourceType: BannerAudioSourceType = BannerAudioSourceType.NONE,
    val audioValue: String = "",
    val title: String = "",
    val mimeType: String = "audio/mpeg",
    val volume: Float = 0.72f,
    val loop: Boolean = true,
) {
    val hasAudio: Boolean
        get() = sourceType != BannerAudioSourceType.NONE && audioValue.isNotBlank()

    fun clamped(): BannerAudioConfig {
        val rawVal = if (sourceType == BannerAudioSourceType.NONE) "" else audioValue.trim().take(350_000)
        val cleanSource = if (rawVal.isBlank()) BannerAudioSourceType.NONE else sourceType
        return copy(
            sourceType = cleanSource,
            audioValue = rawVal,
            title = if (cleanSource == BannerAudioSourceType.NONE) "" else title.trim().take(60),
            mimeType = mimeType.trim().ifBlank { "audio/mpeg" }.take(64),
            volume = volume.coerceIn(0f, 1f),
        )
    }
}

object HandleValidator {
    val HANDLE_REGEX = Regex("^[a-z0-9_]{3,24}$")
    private val SEP_REGEX = Regex("[\\s.-]+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9_]")
    private val MULTI_UNDERSCORE_REGEX = Regex("_+")

    val RESERVED_HANDLES: Set<String> = setOf(
        "admin", "superadmin", "soporte", "support", "moderador", "mod",
        "staff", "system", "sistema", "grafeno", "grafenost", "guest",
        "invitado", "explorador", "official", "oficial", "root", "null", "undefined",
    )

    val RESERVED_STAFF_BADGES: Set<String> = setOf(
        "admin", "superadmin", "staff", "moderador", "mod",
        "oficial", "official", "soporte", "support", "root", "sistema", "system",
    )

    fun isReservedStaffBadge(badge: String): Boolean =
        badge.trim().lowercase() in RESERVED_STAFF_BADGES

    fun normalize(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("@")
            .lowercase()
            .replace(SEP_REGEX, "_")
            .replace(NON_ALNUM_REGEX, "")
            .replace(MULTI_UNDERSCORE_REGEX, "_")
            .trim('_')
        return cleaned.take(24)
    }

    fun validateFormat(raw: String): String? {
        val normalized = normalize(raw)
        return when {
            normalized.length < 3 -> "El @usuario debe tener al menos 3 caracteres (letras, números o _)."
            !HANDLE_REGEX.matches(normalized) -> "Solo se permiten minúsculas, números y guion bajo (_)."
            normalized in RESERVED_HANDLES -> "Ese @usuario está reservado por el sistema."
            else -> null
        }
    }

    fun generateFallbackBase(displayName: String?, uid: String?): String {
        val fromName = normalize(displayName.orEmpty())
        if (fromName.length >= 3 && fromName !in RESERVED_HANDLES) {
            return fromName
        }
        val uidPart = normalize(uid.orEmpty()).take(6).ifBlank { "101" }
        val candidate = normalize("usuario_$uidPart")
        return if (candidate.length >= 3 && candidate !in RESERVED_HANDLES) candidate else "usuario_01"
    }

    fun buildCandidates(baseHandle: String, seedSuffix: String): List<String> {
        val base = normalize(baseHandle).let {
            if (it.length >= 3 && it !in RESERVED_HANDLES) it else "usuario"
        }
        val uidToken = normalize(seedSuffix).take(4).ifBlank { "77" }
        val rawPool = listOf(
            "${base.take(19)}_$uidToken",
            "${base.take(20)}_ok",
            "${base.take(21)}_2",
            "${base.take(20)}_st",
            "${base.take(19)}_99",
            "${base.take(19)}_${uidToken.reversed()}",
        )
        return rawPool
            .map { normalize(it) }
            .filter { validateFormat(it) == null && it != base }
            .distinct()
    }
}

data class PublicUserProfile(
    val userId: String = "",
    val username: String = "Explorador",
    val handle: String = "",
    val handleLower: String = "",
    val usernameLower: String = "",
    val bio: String = "",
    val currentStatus: String = "",
    val avatarType: MediaSourceType = MediaSourceType.PRESET,
    val avatarValue: String = ProfileArtworkCatalog.DEFAULT_AVATAR_ID,
    val bannerType: MediaSourceType = MediaSourceType.PRESET,
    val bannerValue: String = ProfileArtworkCatalog.DEFAULT_BANNER_ID,
    val commentBannerType: MediaSourceType = MediaSourceType.PRESET,
    val commentBannerValue: String = "",
    val bannerAlignX: Float = 0f,
    val bannerAlignY: Float = 0f,
    val frameScale: Float = 1.0f,
    val showPublicLibrary: Boolean = true,
    val publicVisible: Boolean = true,
    val visibleStatuses: List<WatchStatus> = WatchStatus.entries,
    val badges: List<String> = listOf("Coleccionista"),
    val activeFrame: ModularFrameConfig = ModularFrameConfig(),
    val activeEffect: ModularEffectConfig = ModularEffectConfig(),
    val bannerGradient: BannerGradientConfig = BannerGradientConfig(),
    val frameMediaType: MediaSourceType = MediaSourceType.PRESET,
    val frameMediaValue: String = "",
    val placementConfig: CosmeticPlacementConfig = CosmeticPlacementConfig(),
    val bannerAudio: BannerAudioConfig = BannerAudioConfig(),
    val equippedAvatarId: String = "",
    val equippedBannerId: String = "",
    val equippedCommentBannerId: String = "",
    val equippedFrameId: String = "",
    val equippedEffectId: String = "",
    val pinnedFavorites: List<PinnedFavoriteAnime> = emptyList(),
    val genreStats: List<GenreStatEntry> = emptyList(),
    val recentActivityTitle: String = "",
    val recentActivityDetail: String = "",
    val totalWatchMinutes: Int = 0,
    val savedCount: Int = 0,
    val watchingCount: Int = 0,
    val completedCount: Int = 0,
    val watchedEpisodesCount: Int = 0,
    val adminIdentity: AdminIdentityStyle = AdminIdentityStyle(),
    val updatedAtMs: Long = 0L,
) {
    val effectiveProfilePlacement: CosmeticPlacementConfig
        get() {
            val base = placementConfig.clamped()
            return if (placementConfig == CosmeticPlacementConfig()) {
                base.copy(
                    profileScale = frameScale.coerceIn(
                        CosmeticPlacementBounds.MIN_FRAME_SCALE,
                        CosmeticPlacementBounds.MAX_FRAME_SCALE,
                    ),
                    bannerAlignX = bannerAlignX.coerceIn(-1f, 1f),
                    bannerAlignY = bannerAlignY.coerceIn(-1f, 1f),
                ).clamped()
            } else {
                base
            }
        }

    val hasVisibleFrame: Boolean
        get() = !ModularFrameConfig.isNoFrame(frameMediaType, frameMediaValue)

    val hasVisibleEffect: Boolean
        get() = activeEffect.effectType != ProfileEffectType.NONE

    val isVideoBanner: Boolean
        get() = com.example.core.media.ProfileMediaFormatUtils.isVideoMediaValue(bannerValue)

    val hasCommentBanner: Boolean
        get() = commentBannerValue.isNotBlank()

    val isVideoCommentBanner: Boolean
        get() = hasCommentBanner && com.example.core.media.ProfileMediaFormatUtils.isVideoMediaValue(commentBannerValue)

    val hasBannerAudioOrVideo: Boolean
        get() = bannerAudio.hasAudio || isVideoBanner

    val formattedHandle: String
        get() {
            val normalized = HandleValidator.normalize(handleLower.ifBlank { handle })
            return if (normalized.isNotBlank()) "@$normalized" else ""
        }

    val displayIdentity: String
        get() = formattedHandle.ifBlank { username.trim().ifBlank { "Explorador" } }
}

data class PublicLibraryItem(
    val userId: String = "",
    val slug: String = "",
    val title: String = "",
    val categoryId: Int = 1,
    val categoryName: String = "TV Anime",
    val posterUrl: String = "",
    val score: Double? = null,
    val episodesCount: Int = 0,
    val watchStatus: WatchStatus = WatchStatus.WATCHING,
    val lastWatchedEpisode: Int = 0,
    val updatedAtMs: Long = 0L,
)

data class CommunityCosmeticPreset(
    val cosmeticId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val name: String = "",
    val description: String = "",
    val kind: CosmeticKind = CosmeticKind.BUNDLE,
    val frameConfig: ModularFrameConfig = ModularFrameConfig(),
    val effectConfig: ModularEffectConfig = ModularEffectConfig(),
    val usageCount: Int = 0,
    val updatedAtMs: Long = 0L,
)

data class StoreBundleConfig(
    val includeAvatar: Boolean = false,
    val avatarType: MediaSourceType = MediaSourceType.PRESET,
    val avatarValue: String = ProfileArtworkCatalog.DEFAULT_AVATAR_ID,
    val includeBanner: Boolean = false,
    val bannerType: MediaSourceType = MediaSourceType.PRESET,
    val bannerValue: String = ProfileArtworkCatalog.DEFAULT_BANNER_ID,
    val bannerAudio: BannerAudioConfig = BannerAudioConfig(),
    val includeFrame: Boolean = false,
    val frameMediaType: MediaSourceType = MediaSourceType.PRESET,
    val frameMediaValue: String = "",
    val frameConfig: ModularFrameConfig = ModularFrameConfig(),
    val placementConfig: CosmeticPlacementConfig = CosmeticPlacementConfig(),
) {
    val includedCount: Int
        get() = (if (includeAvatar) 1 else 0) +
            (if (includeBanner) 1 else 0) +
            (if (includeFrame) 1 else 0)

    val includedLabels: List<String>
        get() = buildList {
            if (includeBanner) add("Banner")
            if (includeAvatar) add("Avatar")
            if (includeFrame) add("Marco")
        }

    val summaryLabel: String
        get() = includedLabels.joinToString(" • ").ifBlank { "Paquete" }

    val isVideoBanner: Boolean
        get() = includeBanner &&
            bannerType != MediaSourceType.PRESET &&
            com.example.core.media.ProfileMediaFormatUtils.isVideoMediaValue(bannerValue)

    val estimatedMediaChars: Int
        get() = (if (includeAvatar) avatarValue.length else 0) +
            (if (includeBanner) bannerValue.length else 0) +
            (if (includeBanner && !isVideoBanner) bannerAudio.audioValue.length else 0) +
            (if (includeFrame) frameMediaValue.length else 0)

    fun clamped(): StoreBundleConfig {
        val cleanBannerVal = if (includeBanner) {
            bannerValue.trim().take(com.example.core.media.ProfileMediaLimits.MAX_STORE_MEDIA_DATA_URI_CHARS)
                .ifBlank { ProfileArtworkCatalog.DEFAULT_BANNER_ID }
        } else {
            ProfileArtworkCatalog.DEFAULT_BANNER_ID
        }
        val cleanAvatarVal = if (includeAvatar) {
            avatarValue.trim().take(com.example.core.media.ProfileMediaLimits.MAX_STORE_MEDIA_DATA_URI_CHARS)
                .ifBlank { ProfileArtworkCatalog.DEFAULT_AVATAR_ID }
        } else {
            ProfileArtworkCatalog.DEFAULT_AVATAR_ID
        }
        val cleanFrameVal = if (includeFrame && frameMediaType != MediaSourceType.PRESET) {
            frameMediaValue.trim().take(com.example.core.media.ProfileMediaLimits.MAX_STORE_MEDIA_DATA_URI_CHARS)
        } else {
            ""
        }
        val hasVideoBanner = includeBanner &&
            bannerType != MediaSourceType.PRESET &&
            com.example.core.media.ProfileMediaFormatUtils.isVideoMediaValue(cleanBannerVal)
        return copy(
            avatarValue = cleanAvatarVal,
            bannerValue = cleanBannerVal,
            bannerAudio = if (includeBanner && !hasVideoBanner) bannerAudio.clamped() else BannerAudioConfig(),
            frameMediaValue = cleanFrameVal,
            frameConfig = frameConfig.clamped(),
            placementConfig = placementConfig.clamped(),
        )
    }

    companion object {
        const val MAX_COMBINED_MEDIA_CHARS = 700_000
    }
}

data class StoreCosmeticItem(
    val itemId: String = "",
    val category: StoreCategory = StoreCategory.FRAME,
    val title: String = "",
    val description: String = "",
    val rarity: StoreItemRarity = StoreItemRarity.ESSENTIAL,
    val pricePoints: Int = 0,
    val mediaType: MediaSourceType = MediaSourceType.PRESET,
    val mediaValue: String = "",
    val frameConfig: ModularFrameConfig = ModularFrameConfig(),
    val effectConfig: ModularEffectConfig = ModularEffectConfig(),
    val placementConfig: CosmeticPlacementConfig = CosmeticPlacementConfig(),
    val bannerAudio: BannerAudioConfig = BannerAudioConfig(),
    val bundleConfig: StoreBundleConfig = StoreBundleConfig(),
    val active: Boolean = true,
    val featured: Boolean = false,
    val createdBy: String = "catalog_core",
    val updatedAtMs: Long = 0L,
) {
    val isFreeStarter: Boolean get() = pricePoints <= 0
}

data class StoreWalletState(
    val ownedItemIds: Set<String> = emptySet(),
    val spentPoints: Int = 0,
    val updatedAtMs: Long = 0L,
)

data class EconomyConfig(
    val docId: String = DOC_ID,
    val welcomeBonus: Int = PointsEconomySummary.WELCOME_BONUS,
    val pointsPerEpisode: Int = PointsEconomySummary.POINTS_PER_EPISODE,
    val pointsPerCompletedTitle: Int = PointsEconomySummary.POINTS_PER_COMPLETED_TITLE,
    val pointsPerSavedTitle: Int = PointsEconomySummary.POINTS_PER_SAVED_TITLE,
    val dailyEarnedCap: Int = DEFAULT_DAILY_CAP,
    val pointsPerComment: Int = 5,
    val dailyCommentRewardCap: Int = 25,
    val streak3DayBonus: Int = 35,
    val streak7DayBonus: Int = 100,
    val globalMultiplier: Float = 1.0f,
    val multiplierActive: Boolean = false,
    val minWatchMinutesForReward: Int = 5,
    val handleChangeCost: Int = 200,
    val delegatedMaxSingleGift: Int = DEFAULT_DELEGATED_MAX_GIFT,
    val giftMaxSingleAmount: Int = DEFAULT_GIFT_MAX_SINGLE,
    val giftDailySendCap: Int = DEFAULT_GIFT_DAILY_SEND_CAP,
    val giftDailyReceiveCap: Int = DEFAULT_GIFT_DAILY_RECEIVE_CAP,
    val giftCooldownSeconds: Int = DEFAULT_GIFT_COOLDOWN_SEC,
    val giftAnomalyThreshold: Int = DEFAULT_GIFT_ANOMALY_THRESHOLD,
    val pollDefaultMaxVotes: Int = DEFAULT_POLL_MAX_VOTES,
    val clubCreateCost: Int = DEFAULT_CLUB_CREATE_COST,
    val clubExpandSlotCost: Int = DEFAULT_CLUB_EXPAND_COST,
    val auctionMinIncrementPercent: Float = DEFAULT_AUCTION_MIN_INCREMENT_PCT,
    val activeSeasonId: String = DEFAULT_SEASON_ID,
    val autoStabilizationEnabled: Boolean = true,
    val targetBurnRatio: Float = DEFAULT_TARGET_BURN_RATIO,
    val minPriceMultiplier: Float = DEFAULT_MIN_PRICE_MULT,
    val maxPriceMultiplier: Float = DEFAULT_MAX_PRICE_MULT,
    val minRewardMultiplier: Float = DEFAULT_MIN_REWARD_MULT,
    val maxRewardMultiplier: Float = DEFAULT_MAX_REWARD_MULT,
    val baseP2pFeeRate: Float = DEFAULT_BASE_P2P_FEE_RATE,
    val baseAuctionFeeRate: Float = DEFAULT_BASE_AUCTION_FEE_RATE,
    val starterPriceProtection: Boolean = true,
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L,
) {
    val effectiveMultiplier: Float
        get() = if (multiplierActive) globalMultiplier.coerceIn(1.0f, 3.0f) else 1.0f

    val effectiveEpisodeReward: Int
        get() = (pointsPerEpisode * effectiveMultiplier).toInt().coerceAtLeast(0)

    fun toMacroPolicy(): com.example.domain.model.economy.MacroPolicyConfig =
        com.example.domain.model.economy.MacroPolicyConfig(
            autoStabilizationEnabled = autoStabilizationEnabled,
            targetBurnRatio = targetBurnRatio,
            minPriceMultiplier = minPriceMultiplier,
            maxPriceMultiplier = maxPriceMultiplier,
            minRewardMultiplier = minRewardMultiplier,
            maxRewardMultiplier = maxRewardMultiplier,
            baseP2pFeeRate = baseP2pFeeRate,
            baseAuctionFeeRate = baseAuctionFeeRate,
            starterPriceProtection = starterPriceProtection,
        ).normalized()

    fun toGiftLimitPolicy(
        rank: com.example.domain.model.economy.EconomicRank = com.example.domain.model.economy.EconomicRank.BRONCE,
        lifetimePoints: Int = rank.minLifetimePoints,
    ): com.example.domain.model.economy.GiftLimitPolicy {
        val baseDaily = giftDailySendCap.coerceIn(10, 25_000)
        return com.example.domain.model.economy.GiftLimitPolicy(
            maxSingleGift = giftMaxSingleAmount.coerceIn(10, 10_000),
            dailySendCap = com.example.domain.model.economy.RankPerksCatalog.effectiveDailyGiftCap(baseDaily, rank, lifetimePoints),
            dailyReceiveCap = giftDailyReceiveCap.coerceIn(10, 50_000),
            cooldownSeconds = giftCooldownSeconds.coerceIn(0, 3_600),
            anomalyAlertThreshold = giftAnomalyThreshold.coerceIn(50, 25_000),
        )
    }

    fun simulateDaysToAfford(targetCost: Int, episodesPerDay: Int = 3): Int {
        if (targetCost <= welcomeBonus) return 0
        val dailyEstimate = (episodesPerDay.coerceAtLeast(1) * effectiveEpisodeReward)
            .coerceAtMost(dailyEarnedCap.coerceAtLeast(effectiveEpisodeReward))
        if (dailyEstimate <= 0) return 999
        val remaining = targetCost - welcomeBonus
        return ((remaining + dailyEstimate - 1) / dailyEstimate).coerceAtLeast(1)
    }

    fun simulateEpisodesToAfford(targetCost: Int): Int {
        if (targetCost <= welcomeBonus) return 0
        val perEp = effectiveEpisodeReward.coerceAtLeast(1)
        return ((targetCost - welcomeBonus + perEp - 1) / perEp).coerceAtLeast(1)
    }

    companion object {
        const val DOC_ID = "economy"
        const val DEFAULT_DAILY_CAP = 180
        const val DEFAULT_DELEGATED_MAX_GIFT = 1000
        const val DEFAULT_GIFT_MAX_SINGLE = 500
        const val DEFAULT_GIFT_DAILY_SEND_CAP = 1000
        const val DEFAULT_GIFT_DAILY_RECEIVE_CAP = 2000
        const val DEFAULT_GIFT_COOLDOWN_SEC = 30
        const val DEFAULT_GIFT_ANOMALY_THRESHOLD = 400
        const val DEFAULT_POLL_MAX_VOTES = 3
        const val DEFAULT_CLUB_CREATE_COST = 400
        const val DEFAULT_CLUB_EXPAND_COST = 200
        const val DEFAULT_AUCTION_MIN_INCREMENT_PCT = 0.05f
        const val DEFAULT_SEASON_ID = "season_2025_q1"
        const val DEFAULT_TARGET_BURN_RATIO = 0.38f
        const val DEFAULT_MIN_PRICE_MULT = 0.90f
        const val DEFAULT_MAX_PRICE_MULT = 1.35f
        const val DEFAULT_MIN_REWARD_MULT = 0.70f
        const val DEFAULT_MAX_REWARD_MULT = 1.15f
        const val DEFAULT_BASE_P2P_FEE_RATE = 0.06f
        const val DEFAULT_BASE_AUCTION_FEE_RATE = 0.05f
    }
}

data class PointClaimsState(
    val claimedEpisodeKeys: Set<String> = emptySet(),
    val claimedCompletedSlugs: Set<String> = emptySet(),
    val claimedSavedSlugs: Set<String> = emptySet(),
    val dailyDateKey: String = "",
    val dailyEarnedPoints: Int = 0,
    val lifetimeEarnedPoints: Int = 0,
    val updatedAtMs: Long = 0L,
) {
    companion object {
        const val DOC_ID = "state"
    }
}

data class PurchaseReceiptRecord(
    val receiptId: String = "",
    val userId: String = "",
    val itemId: String = "",
    val itemTitle: String = "",
    val pricePoints: Int = 0,
    val createdAtMs: Long = 0L,
)

data class PointsEconomySummary(
    val welcomeBonus: Int = WELCOME_BONUS,
    val earnedFromEpisodes: Int = 0,
    val earnedFromCompleted: Int = 0,
    val earnedFromSaved: Int = 0,
    val lifetimeActivityEarned: Int = 0,
    val dailyEarnedPoints: Int = 0,
    val dailyEarnedCap: Int = EconomyConfig.DEFAULT_DAILY_CAP,
    val bonusPoints: Int = 0,
    val redeemedBonusPoints: Int = 0,
    val spentPoints: Int = 0,
    val penaltyPoints: Int = 0,
) {
    val totalEarned: Int
        get() = welcomeBonus + maxOf(
            lifetimeActivityEarned,
            earnedFromEpisodes + earnedFromCompleted + earnedFromSaved,
        ) + bonusPoints + redeemedBonusPoints

    val availablePoints: Int get() = totalEarned - spentPoints - penaltyPoints
    val dailyRemainingPoints: Int get() = (dailyEarnedCap - dailyEarnedPoints).coerceAtLeast(0)

    companion object {
        const val WELCOME_BONUS = 150
        const val POINTS_PER_EPISODE = 15
        const val POINTS_PER_COMPLETED_TITLE = 60
        const val POINTS_PER_SAVED_TITLE = 10

        fun fromClaimsAndEconomy(
            claims: PointClaimsState,
            economy: EconomyConfig,
            bonusPoints: Int = 0,
            spentPoints: Int = 0,
            todayDateKey: String = "",
            redeemedBonusPoints: Int = 0,
            penaltyPoints: Int = 0,
        ): PointsEconomySummary {
            val epPts = claims.claimedEpisodeKeys.size * economy.pointsPerEpisode.coerceAtLeast(0)
            val compPts = claims.claimedCompletedSlugs.size * economy.pointsPerCompletedTitle.coerceAtLeast(0)
            val savedPts = claims.claimedSavedSlugs.size * economy.pointsPerSavedTitle.coerceAtLeast(0)
            val rawActivity = if (claims.lifetimeEarnedPoints > 0 || claims.updatedAtMs > 0L) {
                claims.lifetimeEarnedPoints
            } else {
                epPts + compPts + savedPts
            }
            val effectiveDaily = if (todayDateKey.isBlank() || claims.dailyDateKey == todayDateKey) {
                claims.dailyEarnedPoints.coerceAtLeast(0)
            } else {
                0
            }
            return PointsEconomySummary(
                welcomeBonus = economy.welcomeBonus.coerceAtLeast(0),
                earnedFromEpisodes = epPts,
                earnedFromCompleted = compPts,
                earnedFromSaved = savedPts,
                lifetimeActivityEarned = rawActivity.coerceAtLeast(0),
                dailyEarnedPoints = effectiveDaily,
                dailyEarnedCap = economy.dailyEarnedCap.coerceAtLeast(0),
                bonusPoints = bonusPoints.coerceAtLeast(0),
                redeemedBonusPoints = redeemedBonusPoints.coerceAtLeast(0),
                spentPoints = spentPoints.coerceAtLeast(0),
                penaltyPoints = penaltyPoints.coerceAtLeast(0),
            )
        }

        fun fromProfileStats(
            watchedEpisodesCount: Int,
            completedCount: Int,
            savedCount: Int,
            bonusPoints: Int = 0,
            spentPoints: Int,
        ): PointsEconomySummary {
            val ep = watchedEpisodesCount.coerceAtLeast(0) * POINTS_PER_EPISODE
            val comp = completedCount.coerceAtLeast(0) * POINTS_PER_COMPLETED_TITLE
            val saved = savedCount.coerceAtLeast(0) * POINTS_PER_SAVED_TITLE
            return PointsEconomySummary(
                welcomeBonus = WELCOME_BONUS,
                earnedFromEpisodes = ep,
                earnedFromCompleted = comp,
                earnedFromSaved = saved,
                lifetimeActivityEarned = ep + comp + saved,
                bonusPoints = bonusPoints.coerceAtLeast(0),
                spentPoints = spentPoints.coerceAtLeast(0),
            )
        }
    }
}

object AdminAccessPolicy {
    const val DEVELOPER_ADMIN_EMAIL = "saoblood77@gmail.com"

    fun isDeveloperAdmin(email: String?, isEmailVerified: Boolean): Boolean =
        isEmailVerified && email?.trim()?.equals(DEVELOPER_ADMIN_EMAIL, ignoreCase = true) == true
}

data class AvatarArtworkPreset(
    val id: String,
    val label: String,
    @DrawableRes val drawableRes: Int?,
    val gradientStartHex: String,
    val gradientEndHex: String,
    val glyphTag: String,
)

data class BannerArtworkPreset(
    val id: String,
    val label: String,
    @DrawableRes val drawableRes: Int?,
    val gradientStartHex: String,
    val gradientMidHex: String,
    val gradientEndHex: String,
)

object ProfileArtworkCatalog {
    const val DEFAULT_AVATAR_ID = "avatar_cyber_fox"
    const val DEFAULT_BANNER_ID = "banner_aurora_torii"

    val avatarPresets: List<AvatarArtworkPreset> = listOf(
        AvatarArtworkPreset(
            id = "avatar_cyber_fox",
            label = "Zorro Cian",
            drawableRes = R.drawable.img_avatar_cyber_fox_1797520224144,
            gradientStartHex = "#0B2447",
            gradientEndHex = "#1ED6FF",
            glyphTag = "ZC",
        ),
        AvatarArtworkPreset(
            id = "avatar_astral_mage",
            label = "Vigía Astral",
            drawableRes = R.drawable.img_avatar_astral_mage_1797520223503,
            gradientStartHex = "#1D154A",
            gradientEndHex = "#A77BFF",
            glyphTag = "VA",
        ),
        AvatarArtworkPreset(
            id = "avatar_eclipse_blade",
            label = "Filo Eclipse",
            drawableRes = null,
            gradientStartHex = "#0C2233",
            gradientEndHex = "#38D4B8",
            glyphTag = "FE",
        ),
        AvatarArtworkPreset(
            id = "avatar_sakura_pulse",
            label = "Pulso Carmesí",
            drawableRes = null,
            gradientStartHex = "#361233",
            gradientEndHex = "#FF6B9E",
            glyphTag = "PC",
        ),
        AvatarArtworkPreset(
            id = "avatar_solar_mecha",
            label = "Horizonte Ámbar",
            drawableRes = null,
            gradientStartHex = "#2E1C0B",
            gradientEndHex = "#F59E0B",
            glyphTag = "HA",
        ),
    )

    val bannerPresets: List<BannerArtworkPreset> = listOf(
        BannerArtworkPreset(
            id = "banner_aurora_torii",
            label = "Santuario Aurora",
            drawableRes = R.drawable.img_banner_aurora_torii_1797520224070,
            gradientStartHex = "#071A38",
            gradientMidHex = "#113A5D",
            gradientEndHex = "#2E1B5B",
        ),
        BannerArtworkPreset(
            id = "banner_tokyo_rain",
            label = "Lluvia Nocturna",
            drawableRes = R.drawable.img_banner_tokyo_rain_1797520224592,
            gradientStartHex = "#081229",
            gradientMidHex = "#102C57",
            gradientEndHex = "#1F204D",
        ),
        BannerArtworkPreset(
            id = "banner_abyss_horizon",
            label = "Horizonte Abisal",
            drawableRes = null,
            gradientStartHex = "#071326",
            gradientMidHex = "#0F4C81",
            gradientEndHex = "#3B28CC",
        ),
        BannerArtworkPreset(
            id = "banner_crimson_moon",
            label = "Eclipse Carmesí",
            drawableRes = null,
            gradientStartHex = "#14091B",
            gradientMidHex = "#4C1436",
            gradientEndHex = "#9D174D",
        ),
    )

    fun findAvatar(id: String): AvatarArtworkPreset =
        avatarPresets.firstOrNull { it.id == id } ?: avatarPresets.first()

    fun findBanner(id: String): BannerArtworkPreset =
        bannerPresets.firstOrNull { it.id == id } ?: bannerPresets.first()
}

object StarterCosmeticsCatalog {
    val swatches: List<String> = listOf(
        "#33C9FF",
        "#7B4DFF",
        "#22C55E",
        "#F59E0B",
        "#FF6B9E",
        "#38D4B8",
        "#56B4FF",
        "#F43F5E",
        "#B91C1C",
        "#060B16",
    )

    val bannerGradientPresets: List<BannerGradientPreset> = listOf(
        BannerGradientPreset(
            id = "blood_crimson",
            label = "Gotas Carmesí",
            config = BannerGradientConfig(
                style = BannerGradientStyle.BLOOD_DRIPS,
                topColorHex = "#170206",
                midColorHex = "#5A0A14",
                bottomColorHex = "#0B0205",
                accentColorHex = "#C81E2E",
                coverage = 0.56f,
                intensity = 0.70f,
                patternScale = 0.94f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "arctic_clean",
            label = "Ártico",
            config = BannerGradientConfig(
                style = BannerGradientStyle.SOFT_FADE,
                topColorHex = "#060E1F",
                midColorHex = "#0D254A",
                bottomColorHex = "#050A14",
                accentColorHex = "#38BDF8",
                coverage = 0.54f,
                intensity = 0.66f,
                patternScale = 0.92f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "molten_obsidian",
            label = "Magma Obsidiana",
            config = BannerGradientConfig(
                style = BannerGradientStyle.MOLTEN_MAGMA,
                topColorHex = "#140602",
                midColorHex = "#7C1D08",
                bottomColorHex = "#0D0402",
                accentColorHex = "#EA580C",
                coverage = 0.56f,
                intensity = 0.68f,
                patternScale = 0.92f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "royal_frost",
            label = "Escarcha Real",
            config = BannerGradientConfig(
                style = BannerGradientStyle.FROST_SHARDS,
                topColorHex = "#07182B",
                midColorHex = "#134B7A",
                bottomColorHex = "#040D1A",
                accentColorHex = "#7DD3FC",
                coverage = 0.54f,
                intensity = 0.66f,
                patternScale = 0.92f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "molten_gold",
            label = "Oro Fundido",
            config = BannerGradientConfig(
                style = BannerGradientStyle.GOLDEN_ICHOR,
                topColorHex = "#140D02",
                midColorHex = "#6B4206",
                bottomColorHex = "#0C0802",
                accentColorHex = "#EAB308",
                coverage = 0.54f,
                intensity = 0.68f,
                patternScale = 0.92f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "reactive_acid",
            label = "Ácido Neón",
            config = BannerGradientConfig(
                style = BannerGradientStyle.ACID_SLIME,
                topColorHex = "#041406",
                midColorHex = "#14532D",
                bottomColorHex = "#040B06",
                accentColorHex = "#65A30D",
                coverage = 0.54f,
                intensity = 0.66f,
                patternScale = 0.94f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "abyssal_smoke",
            label = "Niebla Sombría",
            config = BannerGradientConfig(
                style = BannerGradientStyle.SHADOW_SMOKE,
                topColorHex = "#0B0B14",
                midColorHex = "#27273F",
                bottomColorHex = "#05050A",
                accentColorHex = "#A78BFA",
                coverage = 0.56f,
                intensity = 0.68f,
                patternScale = 0.95f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "abyssal_ink",
            label = "Tinta Abisal",
            config = BannerGradientConfig(
                style = BannerGradientStyle.INK_SPLASH,
                topColorHex = "#050712",
                midColorHex = "#17143B",
                bottomColorHex = "#04060E",
                accentColorHex = "#6366F1",
                coverage = 0.54f,
                intensity = 0.68f,
                patternScale = 0.92f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "cyberpunk_neon",
            label = "Cyberpunk",
            config = BannerGradientConfig(
                style = BannerGradientStyle.CYBERPUNK_GRID,
                topColorHex = "#07091A",
                midColorHex = "#4C1D95",
                bottomColorHex = "#080B18",
                accentColorHex = "#00D4E6",
                coverage = 0.56f,
                intensity = 0.66f,
                patternScale = 0.94f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "emerald_aurora",
            label = "Aurora",
            config = BannerGradientConfig(
                style = BannerGradientStyle.AURORA_WAVE,
                topColorHex = "#05141C",
                midColorHex = "#064E3B",
                bottomColorHex = "#050A14",
                accentColorHex = "#34D399",
                coverage = 0.54f,
                intensity = 0.64f,
                patternScale = 0.92f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
        BannerGradientPreset(
            id = "toxic_halo",
            label = "Pulso Tóxico",
            config = BannerGradientConfig(
                style = BannerGradientStyle.RADIAL_HALO,
                topColorHex = "#0A170B",
                midColorHex = "#14532D",
                bottomColorHex = "#060B08",
                accentColorHex = "#84CC16",
                coverage = 0.56f,
                intensity = 0.64f,
                patternScale = 0.92f,
                animated = true,
                foregroundOverlay = false,
            ),
        ),
    )

    val badgeSuggestions: List<String> = listOf(
        "Coleccionista",
        "Cinéfilo",
        "Crítico",
        "Maratón",
        "Shonen",
        "Seinen",
        "Sci-Fi",
        "Fantasía",
        "Misterio",
        "Acción",
    )

    val statusSuggestions: List<String> = listOf(
        "Explorando nuevos estrenos",
        "En maratón de temporada",
        "Buscando joyas ocultas",
        "Revisando clásicos",
        "Al día con emisiones",
    )

    val storeStarterItems: List<StoreCosmeticItem> = listOf(
        // Avatars
        StoreCosmeticItem(
            itemId = "store_avatar_cyber_fox",
            category = StoreCategory.AVATAR,
            title = "Zorro Cian",
            description = "Retrato nocturno con reflejos árticos incluido en tu cuenta.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 0,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "avatar_cyber_fox",
            featured = false,
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_avatar_astral_mage",
            category = StoreCategory.AVATAR,
            title = "Vigía Astral",
            description = "Ilustración estelar con tonos violeta y detalles luminosos.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 120,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "avatar_astral_mage",
            featured = true,
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_avatar_eclipse_blade",
            category = StoreCategory.AVATAR,
            title = "Monograma Eclipse",
            description = "Emblema minimalista esmeralda de alto contraste para comentarios.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 70,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "avatar_eclipse_blade",
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_avatar_sakura_pulse",
            category = StoreCategory.AVATAR,
            title = "Monograma Carmesí",
            description = "Degradado magenta sutil pensado para destacar sobre fondos oscuros.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 90,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "avatar_sakura_pulse",
            createdBy = "catalog_core",
        ),
        // Banners
        StoreCosmeticItem(
            itemId = "store_banner_aurora_torii",
            category = StoreCategory.BANNER,
            title = "Santuario Aurora",
            description = "Paisaje alpino nocturno bajo auroras boreales.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 0,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "banner_aurora_torii",
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_banner_tokyo_rain",
            category = StoreCategory.BANNER,
            title = "Lluvia Nocturna",
            description = "Callejón urbano iluminado por reflejos húmedos y neón frío.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 180,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "banner_tokyo_rain",
            featured = true,
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_banner_abyss_horizon",
            category = StoreCategory.BANNER,
            title = "Horizonte Abisal",
            description = "Degradado oceánico profundo con transiciones cristalinas.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 95,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "banner_abyss_horizon",
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_banner_crimson_moon",
            category = StoreCategory.BANNER,
            title = "Eclipse Carmesí",
            description = "Atmósfera nocturna borgoña de estética editorial.",
            rarity = StoreItemRarity.LIMITED,
            pricePoints = 240,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "banner_crimson_moon",
            createdBy = "catalog_core",
        ),
        // Frames
        StoreCosmeticItem(
            itemId = "store_frame_arctic_prism",
            category = StoreCategory.FRAME,
            title = "Prisma Ártico",
            description = "Squircle luminoso con doble anillo y destellos en esquinas.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 0,
            frameConfig = ModularFrameConfig(
                shape = FrameShape.SQUIRCLE,
                strokeStyle = FrameStrokeStyle.ROTATING_GRADIENT,
                primaryColorHex = "#33C9FF",
                secondaryColorHex = "#7B4DFF",
                tertiaryColorHex = "#38D4B8",
                strokeWidthDp = 3.5f,
                glowRadiusDp = 12f,
                doubleRing = true,
                ornament = FrameOrnament.CORNER_SPARKS,
                speedMultiplier = 1.0f,
            ),
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_frame_cyber_hex",
            category = StoreCategory.FRAME,
            title = "Visor Hexagonal",
            description = "Marco hexagonal de precisión con escuadras tácticas y pulso neón.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 160,
            featured = true,
            frameConfig = ModularFrameConfig(
                shape = FrameShape.HEXAGON,
                strokeStyle = FrameStrokeStyle.NEON_PULSE,
                primaryColorHex = "#38D4B8",
                secondaryColorHex = "#33C9FF",
                tertiaryColorHex = "#56B4FF",
                strokeWidthDp = 4.0f,
                glowRadiusDp = 16f,
                doubleRing = false,
                ornament = FrameOrnament.CYBER_BRACKETS,
                speedMultiplier = 1.25f,
            ),
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_frame_astral_orbit",
            category = StoreCategory.FRAME,
            title = "Órbita Estelar",
            description = "Anillo doble circular con gemas orbitales en movimiento continuo.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 210,
            frameConfig = ModularFrameConfig(
                shape = FrameShape.CIRCLE,
                strokeStyle = FrameStrokeStyle.DOUBLE_PRISM,
                primaryColorHex = "#7B4DFF",
                secondaryColorHex = "#FF6B9E",
                tertiaryColorHex = "#33C9FF",
                strokeWidthDp = 3.4f,
                glowRadiusDp = 17f,
                doubleRing = true,
                ornament = FrameOrnament.ORBIT_GEMS,
                speedMultiplier = 0.95f,
            ),
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_frame_solar_octagon",
            category = StoreCategory.FRAME,
            title = "Corona Solar",
            description = "Octágono dorado de edición limitada con puntos cardinales.",
            rarity = StoreItemRarity.LIMITED,
            pricePoints = 320,
            featured = true,
            frameConfig = ModularFrameConfig(
                shape = FrameShape.OCTAGON,
                strokeStyle = FrameStrokeStyle.ROTATING_GRADIENT,
                primaryColorHex = "#F59E0B",
                secondaryColorHex = "#F43F5E",
                tertiaryColorHex = "#33C9FF",
                strokeWidthDp = 4.2f,
                glowRadiusDp = 18f,
                doubleRing = true,
                ornament = FrameOrnament.CARDINAL_DOTS,
                speedMultiplier = 1.15f,
            ),
            createdBy = "catalog_core",
        ),
        // Titles
        StoreCosmeticItem(
            itemId = "store_title_coleccionista",
            category = StoreCategory.TITLE,
            title = "Coleccionista",
            description = "Título visible bajo tu nombre en perfil, comunidad y comentarios.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 180,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "Coleccionista",
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_title_veterano",
            category = StoreCategory.TITLE,
            title = "Veterano",
            description = "Reconoce tu constancia a lo largo de múltiples temporadas.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 420,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "Veterano",
            featured = true,
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_title_leyenda",
            category = StoreCategory.TITLE,
            title = "Leyenda de Archivo",
            description = "Título de edición limitada reservado para coleccionistas dedicados.",
            rarity = StoreItemRarity.LIMITED,
            pricePoints = 950,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "Leyenda de Archivo",
            featured = true,
            createdBy = "catalog_core",
        ),
        // Name Colors
        StoreCosmeticItem(
            itemId = "store_color_cyan",
            category = StoreCategory.NAME_COLOR,
            title = "Nombre Cian Ártico",
            description = "Acento luminoso azul cian para destacar tu identidad en comentarios.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 140,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "#38BDF8",
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_color_amber",
            category = StoreCategory.NAME_COLOR,
            title = "Nombre Ámbar",
            description = "Tono dorado editorial de alto contraste sobre fondos oscuros.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 300,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "#F59E0B",
            featured = true,
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_color_violet",
            category = StoreCategory.NAME_COLOR,
            title = "Nombre Violeta Astral",
            description = "Matiz violeta exclusivo para miembros de alto prestigio.",
            rarity = StoreItemRarity.LIMITED,
            pricePoints = 620,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "#A78BFA",
            createdBy = "catalog_core",
        ),
        // Card Styles
        StoreCosmeticItem(
            itemId = "store_card_aurora_glass",
            category = StoreCategory.CARD_STYLE,
            title = "Tarjeta Cristal Aurora",
            description = "Acabado translúcido con sutil acento azul en tu tarjeta de perfil.",
            rarity = StoreItemRarity.ESSENTIAL,
            pricePoints = 220,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "AURORA_GLASS",
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_card_amber_folio",
            category = StoreCategory.CARD_STYLE,
            title = "Tarjeta Ámbar Editorial",
            description = "Bordes cálidos de colección para destacar en el Salón de la Fama.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 480,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "AMBER_FOLIO",
            featured = true,
            createdBy = "catalog_core",
        ),
        // Collectible Badges
        StoreCosmeticItem(
            itemId = "store_badge_sello_temporada",
            category = StoreCategory.BADGE,
            title = "Sello Temporada Aurora",
            description = "Insignia conmemorativa de edición limitada para tu vitrina.",
            rarity = StoreItemRarity.LIMITED,
            pricePoints = 350,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "Aurora",
            featured = true,
            createdBy = "catalog_core",
        ),
        StoreCosmeticItem(
            itemId = "store_badge_mecenas",
            category = StoreCategory.BADGE,
            title = "Emblema Mecenas",
            description = "Insignia de reconocimiento para quienes impulsan la comunidad.",
            rarity = StoreItemRarity.FEATURED,
            pricePoints = 280,
            mediaType = MediaSourceType.PRESET,
            mediaValue = "Mecenas",
            createdBy = "catalog_core",
        ),
    )

    val starterPresets: List<CommunityCosmeticPreset> = emptyList()
}

private val strictHexRegex = Regex("^#[0-9a-fA-F]{6,8}$")

fun normalizeHexColor(raw: String?, fallback: String): String {
    val trimmed = raw?.trim().orEmpty()
    return if (strictHexRegex.matches(trimmed)) trimmed.uppercase() else fallback
}
