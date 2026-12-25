package com.example.domain.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

@Keep
@Serializable
enum class AnimeProviderId(
    val key: String,
    val baseUrl: String,
    val domains: Set<String>,
    val supportsCatalog: Boolean = true,
) {
    ANIMEAV1("animeav1", "https://animeav1.com", setOf("animeav1.com")),
    JKANIME("jkanime", "https://jkanime.net", setOf("jkanime.net")),
    TIOANIME("tioanime", "https://tioanime.com", setOf("tioanime.com")),
    MONOSCHINOS(
        "monoschinos",
        "https://monoschinos.st",
        setOf("monoschinos.st", "www.monoschinos.st", "monoschinos2.com"),
    ),
    HENTAILA("hentaila", "https://hentaila.com", setOf("hentaila.com"), supportsCatalog = false);

    fun acceptsHost(host: String): Boolean = domains.any { host.equals(it, ignoreCase = true) }

    val catalogFilterCapabilities: CatalogFilterCapabilities
        get() = when (this) {
            ANIMEAV1 -> CatalogFilterCapabilities(
                supportsCatalogPage = true,
                supportsSearchPage = true,
                supportsGenre = true,
                supportsGenreWithSearch = true,
                supportsCategory = true,
                supportsYear = true,
                supportsStatus = true,
                supportsSortOrder = true,
            )
            JKANIME, TIOANIME, MONOSCHINOS -> CatalogFilterCapabilities(
                supportsCatalogPage = true,
                supportsSearchPage = false,
                supportsGenre = true,
            )
            HENTAILA -> CatalogFilterCapabilities(
                supportsCatalogPage = false,
                supportsSearchPage = false,
                supportsGenre = false,
            )
        }

    fun storageKey(slug: String): String {
        val collidesWithLegacyEncoding = entries.any {
            it != ANIMEAV1 && slug.startsWith("${it.key}--")
        }
        return if (this == ANIMEAV1 && !collidesWithLegacyEncoding && !slug.startsWith("v2|")) {
            slug
        } else {
            "v2|$key|${slug.length}|$slug"
        }
    }

    fun splitStorageKey(value: String): Pair<AnimeProviderId, String> {
        if (value.startsWith("v2|")) {
            val providerEnd = value.indexOf('|', startIndex = 3)
            val lengthEnd = value.indexOf('|', startIndex = providerEnd + 1)
            if (providerEnd > 3 && lengthEnd > providerEnd) {
                val provider = fromKey(value.substring(3, providerEnd))
                val slug = value.substring(lengthEnd + 1)
                val expectedLength = value.substring(providerEnd + 1, lengthEnd).toIntOrNull()
                if (provider != null && expectedLength == slug.length) return provider to slug
            }
            return ANIMEAV1 to value
        }
        val provider = entries.firstOrNull { it != ANIMEAV1 && value.startsWith("${it.key}--") }
            ?: return ANIMEAV1 to value
        return provider to value.removePrefix("${provider.key}--")
    }

    companion object {
        fun fromKey(raw: String?): AnimeProviderId? =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }

        fun fromUrl(raw: String?): AnimeProviderId? {
            val host = runCatching { java.net.URI(raw).host?.lowercase() }.getOrNull() ?: return null
            return entries.firstOrNull { it.acceptsHost(host) }
        }
    }
}

data class CatalogFilterCapabilities(
    val supportsCatalogPage: Boolean,
    val supportsSearchPage: Boolean,
    val supportsGenre: Boolean,
    val supportsGenreWithSearch: Boolean = false,
    val supportsCategory: Boolean = false,
    val supportsYear: Boolean = false,
    val supportsStatus: Boolean = false,
    val supportsSortOrder: Boolean = false,
) {
    fun supportsPage(query: String): Boolean =
        if (query.isBlank()) supportsCatalogPage else supportsSearchPage

    fun normalize(filter: CatalogFilterQuery): CatalogFilterQuery {
        val searching = filter.query.isNotBlank()
        return filter.copy(
            category = if (supportsCategory) filter.category else AnimeCategory.ALL,
            genre = if (supportsGenre && (!searching || supportsGenreWithSearch)) {
                filter.genre
            } else {
                AnimeGenreFilter.ALL
            },
            year = if (supportsYear) filter.year else null,
            status = if (supportsStatus) filter.status else AnimeStatusFilter.ALL,
            sortOrder = if (supportsSortOrder) filter.sortOrder else CatalogSortOrder.DEFAULT,
            page = if (supportsPage(filter.query)) filter.page.coerceAtLeast(1) else 1,
        )
    }
}

@Keep
enum class AnimeCategory(
    val categoryId: Int,
    val label: String,
    val querySlug: String?,
) {
    ALL(0, "Todo", null),
    TV_ANIME(1, "TV Anime", "tv-anime"),
    MOVIE(2, "Películas", "movie"),
    OVA(3, "OVAs", "ova"),
    ONA(5, "ONAs", "ona"),
    SPECIAL(4, "Especiales", "special");

    val shortFilterLabel: String
        get() = when (this) {
            ALL -> "Todo"
            TV_ANIME -> "Series"
            MOVIE -> "Películas"
            OVA -> "OVAs"
            ONA -> "ONAs"
            SPECIAL -> "Especiales"
        }

    companion object {
        fun fromId(id: Int): AnimeCategory = when (id) {
            1 -> TV_ANIME
            2 -> MOVIE
            3 -> OVA
            4 -> SPECIAL
            5 -> ONA
            else -> TV_ANIME
        }

        fun fromRawLabelOrSlug(raw: String?): AnimeCategory? {
            val normalized = raw?.trim()?.lowercase() ?: return null
            return when {
                normalized.contains("pel") || normalized.contains("movie") -> MOVIE
                normalized.contains("ova") -> OVA
                normalized.contains("ona") -> ONA
                normalized.contains("esp") || normalized.contains("special") -> SPECIAL
                normalized.contains("tv") || normalized.contains("serie") || normalized == "anime" -> TV_ANIME
                else -> null
            }
        }
    }
}

enum class AnimeStatusFilter(val label: String, val queryParam: String?) {
    ALL("Todos", null),
    ONGOING("En emisión", "emision"),
    FINISHED("Finalizado", "finalizado"),
    UPCOMING("Próximamente", "proximamente");

    companion object {
        fun fromQueryParam(raw: String?): AnimeStatusFilter =
            entries.firstOrNull { it.queryParam == raw } ?: ALL
    }
}

enum class AnimeGenreFilter(val label: String, val querySlug: String?) {
    ALL("Todos", null),
    ACTION("Acción", "accion"),
    ADVENTURE("Aventura", "aventura"),
    SCIFI("Ciencia Ficción", "ciencia-ficcion"),
    COMEDY("Comedia", "comedia"),
    SPORTS("Deportes", "deportes"),
    DRAMA("Drama", "drama"),
    ECCHI("Ecchi", "ecchi"),
    SCHOOL("Escolar", "escolares"),
    FANTASY("Fantasía", "fantasia"),
    HAREM("Harem", "harem"),
    HISTORICAL("Histórico", "historico"),
    ISEKAI("Isekai", "isekai"),
    JOSEI("Josei", "josei"),
    MAGIC("Magia", "magia"),
    MECHA("Mecha", "mecha"),
    MILITARY("Militar", "militar"),
    MYSTERY("Misterio", "misterio"),
    MUSIC("Música", "musica"),
    PSYCHOLOGICAL("Psicológico", "psicologico"),
    ROMANCE("Romance", "romance"),
    SEINEN("Seinen", "seinen"),
    SHOJO("Shoujo", "shoujo"),
    SHONEN("Shounen", "shounen"),
    SLICE_OF_LIFE("Slice of Life", "recuentos-de-la-vida"),
    SUPERNATURAL("Sobrenatural", "sobrenatural"),
    THRILLER("Suspenso", "suspenso"),
    HORROR("Terror", "terror");

    companion object {
        fun fromQuerySlug(raw: String?): AnimeGenreFilter =
            entries.firstOrNull { it.querySlug == raw } ?: ALL
    }
}

enum class CatalogSortOrder(val label: String, val queryParam: String?) {
    DEFAULT("Predeterminado", null),
    POPULAR("Populares", "popular"),
    SCORE("Puntuación", "score"),
    LATEST_RELEASES("Últimos estrenos", "latest_releases"),
    RECENTLY_ADDED("Últimos agregados", "latest_added"),
    TITLE("Título (A–Z)", "title");

    companion object {
        fun fromQueryParam(raw: String?): CatalogSortOrder =
            entries.firstOrNull { it.queryParam == raw } ?: DEFAULT
    }
}

data class CatalogFilterQuery(
    val query: String = "",
    val category: AnimeCategory = AnimeCategory.ALL,
    val genre: AnimeGenreFilter = AnimeGenreFilter.ALL,
    val year: Int? = null,
    val status: AnimeStatusFilter = AnimeStatusFilter.ALL,
    val sortOrder: CatalogSortOrder = CatalogSortOrder.DEFAULT,
    val page: Int = 1,
) {
    val hasAnyFilterOrQuery: Boolean
        get() = query.isNotBlank() || activeFilterCount > 0

    val activeFilterCount: Int
        get() = listOf(
            category != AnimeCategory.ALL,
            genre != AnimeGenreFilter.ALL,
            year != null,
            status != AnimeStatusFilter.ALL,
            sortOrder != CatalogSortOrder.DEFAULT,
        ).count { it }

    fun describeFilters(): String = buildList {
        if (category != AnimeCategory.ALL) add(category.shortFilterLabel)
        if (genre != AnimeGenreFilter.ALL) add(genre.label)
        if (year != null) add(year.toString())
        if (status != AnimeStatusFilter.ALL) add(status.label)
        if (sortOrder != CatalogSortOrder.DEFAULT) add(sortOrder.label)
    }.joinToString(" • ")
}

object CatalogYearOptions {
    val years: List<Int> = (2026 downTo 1985).toList()
}

enum class WatchStatus(val label: String) {
    WATCHING("Viendo"),
    PLAN_TO_WATCH("Pendiente"),
    COMPLETED("Completado");

    companion object {
        fun fromName(raw: String?): WatchStatus =
            entries.firstOrNull { it.name == raw } ?: WATCHING
    }
}

data class AnimeSummary(
    val id: String,
    val slug: String,
    val title: String,
    val synopsis: String,
    val categoryId: Int,
    val categoryName: String,
    val malId: Int?,
    val posterUrl: String,
    val score: Double? = null,
    val status: String? = null,
    val genres: List<String> = emptyList(),
    val year: Int? = null,
    val providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    val canonicalUrl: String? = null,
) {
    val sourceKey: String
        get() = providerId.storageKey(slug)
}

data class PaginationInfo(
    val currentPage: Int,
    val recordsPerPage: Int,
    val totalPages: Int,
    val totalRecords: Int,
)

data class CatalogPage(
    val items: List<AnimeSummary>,
    val pagination: PaginationInfo,
)

data class EpisodeItem(
    val id: Int,
    val number: Int,
    val thumbnailUrl: String? = null,
    val canonicalUrl: String? = null,
)

data class AnimeDetail(
    val slug: String,
    val id: String,
    val title: String,
    val synopsis: String,
    val score: Double?,
    val votes: Int?,
    val malId: Int?,
    val episodesCount: Int,
    val categoryId: Int,
    val categoryName: String,
    val posterUrl: String,
    val status: String?,
    val genres: List<String>,
    val episodes: List<EpisodeItem>,
    val providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    val canonicalUrl: String? = null,
) {
    val sourceKey: String
        get() = providerId.storageKey(slug)
}

enum class AudioTrackType(val label: String) {
    SUB("SUB Español"),
    DUB("DUB Español"),
}

data class VideoSource(
    val server: String,
    val url: String,
    val audioType: AudioTrackType,
    val isDownload: Boolean = false,
)

data class EpisodeSources(
    val subEmbeds: List<VideoSource>,
    val dubEmbeds: List<VideoSource>,
    val subDownloads: List<VideoSource>,
    val dubDownloads: List<VideoSource>,
) {
    fun embedsFor(audio: AudioTrackType): List<VideoSource> =
        if (audio == AudioTrackType.SUB) subEmbeds else dubEmbeds

    fun downloadsFor(audio: AudioTrackType): List<VideoSource> =
        if (audio == AudioTrackType.SUB) subDownloads else dubDownloads

    val hasAnySources: Boolean
        get() = subEmbeds.isNotEmpty() || dubEmbeds.isNotEmpty()
}

sealed interface ResolvedPlayback {
    val source: VideoSource

    data class DirectStream(
        val streamUrl: String,
        val isHls: Boolean,
        val headers: Map<String, String>,
        override val source: VideoSource,
    ) : ResolvedPlayback

    data class WebEmbed(
        val embedUrl: String,
        val headers: Map<String, String>,
        override val source: VideoSource,
        val note: String? = null,
    ) : ResolvedPlayback
}

enum class ServerHealthState(val label: String) {
    PROBING("Preparando"),
    READY("Listo"),
    EMBED_READY("Embed"),
    UNHEALTHY("Caído"),
}

data class PreparedServerEntry(
    val source: VideoSource,
    val playback: ResolvedPlayback? = null,
    val healthState: ServerHealthState = ServerHealthState.PROBING,
    val statusCode: Int? = null,
    val latencyMs: Long? = null,
    val healthScore: Float = 0.5f,
    val diagnosticNote: String? = null,
) {
    val isPlayable: Boolean
        get() = playback != null && healthState != ServerHealthState.UNHEALTHY
}

enum class PlayerPresentationMode {
    IFRAME_WITH_HUD,
    NATIVE_WITH_HUD,
}

data class CapturedStreamCandidate(
    val streamUrl: String,
    val isHls: Boolean,
    val headers: Map<String, String>,
    val source: VideoSource,
    val capturedAtMs: Long = System.currentTimeMillis(),
    val isMasterPlaylist: Boolean = false,
)

data class WebVideoBridgeState(
    val hasVideo: Boolean = false,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = true,
    val isWaiting: Boolean = false,
    val isEnded: Boolean = false,
    val currentTimeSec: Float = 0f,
    val durationSec: Float = 0f,
    val bufferedEndSec: Float = 0f,
    val playbackRate: Float = 1.0f,
    val controlsHidden: Boolean = false,
    val lastUpdatedMs: Long = 0L,
)

data class AppSettings(
    val themePresetId: String = "glassmorphism:system",
    val preferredAudio: AudioTrackType = AudioTrackType.SUB,
    val preferredServer: String = "HLS",
    val seekSeconds: Int = 10,
    val autoPlayNext: Boolean = true,
    val baseUrl: String = "https://animeav1.com",
    val userAgentProfile: UserAgentProfile = UserAgentProfile.CHROME_DESKTOP,
    val compactGrid: Boolean = false,
    val dailyGoalMinutes: Int = 60,
)

enum class UserAgentProfile(val label: String, val userAgent: String) {
    CHROME_DESKTOP(
        label = "Chrome Desktop",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
    ),
    CHROME_ANDROID(
        label = "Chrome Android",
        userAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36",
    ),
}

data class WatchStats(
    val savedTitlesCount: Int = 0,
    val watchingCount: Int = 0,
    val planToWatchCount: Int = 0,
    val completedTitlesCount: Int = 0,
    val watchedEpisodesCount: Int = 0,
    val totalWatchedMs: Long = 0L,
    val completedEpisodesCount: Int = 0,
    val categoryBreakdown: Map<String, Int> = emptyMap(),
)

enum class StatsTimeRange(
    val label: String,
    val daysBack: Int?,
    val fullLabel: String,
    val comparisonLabel: String?,
) {
    TODAY("Hoy", 1, "Hoy", "vs ayer"),
    SEVEN_DAYS("7D", 7, "Últimos 7 días", "vs 7d ant."),
    THIRTY_DAYS("30D", 30, "Últimos 30 días", "vs 30d ant."),
    ALL("Todo", null, "Total histórico", null),
}

enum class TelemetryCategory(val label: String, val shortLabel: String) {
    MOVIES("Películas", "Peli"),
    SERIES("Series TV", "Serie"),
    OVAS_SPECIALS("OVAs / Esp.", "OVA");

    companion object {
        fun fromCategoryId(categoryId: Int): TelemetryCategory = when (categoryId) {
            2 -> MOVIES
            3, 4 -> OVAS_SPECIALS
            else -> SERIES
        }
    }
}

enum class DayPeriodSlot(val label: String, val rangeLabel: String) {
    MORNING("Mañana", "06-12h"),
    AFTERNOON("Tarde", "12-18h"),
    NIGHT("Noche", "18-00h"),
    DAWN("Madrugada", "00-06h");

    companion object {
        fun fromHour(hour: Int): DayPeriodSlot = when (hour) {
            in 6..11 -> MORNING
            in 12..17 -> AFTERNOON
            in 18..23 -> NIGHT
            else -> DAWN
        }
    }
}

data class CategoryDistributionItem(
    val category: TelemetryCategory,
    val watchedMs: Long,
    val completedEpisodes: Int,
    val percentage: Int,
)

data class DailyActivityBar(
    val dayKey: Int,
    val dayLabel: String,
    val moviesMs: Long,
    val seriesMs: Long,
    val ovasMs: Long,
    val rangeHint: String = "",
    val sessionsCount: Int = 0,
    val isHighlighted: Boolean = false,
) {
    val totalMs: Long get() = moviesMs + seriesMs + ovasMs
}

data class TimeSlotMetric(
    val slot: DayPeriodSlot,
    val watchedMs: Long,
    val percentage: Int = 0,
    val sessionsCount: Int = 0,
)

data class TopTitleMetric(
    val slug: String,
    val title: String,
    val posterUrl: String,
    val category: TelemetryCategory,
    val categoryId: Int,
    val watchedMs: Long,
    val lastEpisodeNumber: Int,
    val completedEpisodes: Int = 0,
    val sessionsCount: Int = 0,
    val sharePercent: Int = 0,
)
