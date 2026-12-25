package com.example.data.repository

import android.content.Context
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.example.core.concurrency.AppDispatchers
import com.example.core.network.AnimeAv1HttpClient
import com.example.data.local.KoriDao
import com.example.data.local.PlaybackSessionEntity
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.ServerHealthEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.WatchHistoryEntity
import com.example.data.player.ServerPrewarmEngine
import com.example.data.player.VideoPreloadManager
import com.example.data.remote.firebase.CloudSyncState
import com.example.data.remote.firebase.FirestoreSyncCoordinator
import com.example.data.scraper.AnimeAv1RemoteDataSource
import com.example.data.scraper.AnimeAv1ProviderAdapter
import com.example.data.scraper.AnimeProviderRegistry
import com.example.data.scraper.HentaiLaProviderAdapter
import com.example.data.scraper.JkAnimeProviderAdapter
import com.example.data.scraper.MonosChinosProviderAdapter
import com.example.data.scraper.ProviderEpisodeOptions
import com.example.data.scraper.TioAnimeProviderAdapter
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeDetail
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.AnimeSummary
import com.example.domain.model.AppSettings
import com.example.domain.model.AudioTrackType
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogPage
import com.example.domain.model.CatalogSortOrder
import com.example.domain.model.EconomyConfig
import com.example.domain.model.EpisodeSources
import com.example.domain.model.PointClaimsState
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ResolvedPlayback
import com.example.domain.model.VideoSource
import com.example.domain.model.WatchStats
import com.example.domain.model.WatchStatus
import com.example.ui.components.AppNotificationHub
import com.example.ui.components.NotificationSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AnimeRepository(
    private val context: Context,
    val httpClient: AnimeAv1HttpClient,
    private val remote: AnimeAv1RemoteDataSource,
    private val dao: KoriDao,
    val preferences: UserPreferencesRepository,
    private val prewarmEngine: ServerPrewarmEngine,
    val videoPreloadManager: VideoPreloadManager,
    private val providerRegistry: AnimeProviderRegistry = AnimeProviderRegistry(
        listOf(
            AnimeAv1ProviderAdapter(remote) { preferences.settingsFlow.first().baseUrl },
            JkAnimeProviderAdapter(httpClient),
            TioAnimeProviderAdapter(httpClient),
            MonosChinosProviderAdapter(httpClient),
            HentaiLaProviderAdapter(httpClient),
        ),
    ),
    private val cloudSync: FirestoreSyncCoordinator? = null,
    private val notificationHub: AppNotificationHub? = null,
    private val activeScopeProvider: () -> String = { "guest" },
) {
    private val persistenceScope = CoroutineScope(SupervisorJob() + AppDispatchers.io)
    private val accountEpoch = java.util.concurrent.atomic.AtomicLong(0L)

    private val _activeEconomyConfigFlow = kotlinx.coroutines.flow.MutableStateFlow(EconomyConfig())
    val activeEconomyConfigFlow: StateFlow<EconomyConfig> = _activeEconomyConfigFlow

    @Volatile
    var activeEconomyConfig: EconomyConfig = EconomyConfig()
        set(value) {
            field = value
            _activeEconomyConfigFlow.value = value
        }

    @Volatile
    var activePointEarningBlocked: Boolean = false

    val cloudSyncState: StateFlow<CloudSyncState>? get() = cloudSync?.syncState

    val settingsFlow: Flow<AppSettings> = preferences.settingsFlow

    val savedAnimeFlow: Flow<List<SavedAnimeEntity>> = dao.observeSavedAnime()

    val watchHistoryFlow: Flow<List<WatchHistoryEntity>> = dao.observeHistory()

    val playbackSessionsFlow: Flow<List<PlaybackSessionEntity>> = dao.observePlaybackSessions()

    val serverHealthFlow: Flow<List<ServerHealthEntity>> = dao.observeAllServerHealth()

    val searchHistoryFlow: Flow<List<SearchHistoryEntity>> = dao.observeSearchHistory()

    val watchStatsFlow: Flow<WatchStats> = combine(
        savedAnimeFlow,
        watchHistoryFlow,
        playbackSessionsFlow,
    ) { saved, history, sessions ->
        val breakdown = saved.groupingBy { it.categoryName }.eachCount()
        WatchStats(
            savedTitlesCount = saved.size,
            watchingCount = saved.count { it.watchStatus == WatchStatus.WATCHING.name },
            planToWatchCount = saved.count { it.watchStatus == WatchStatus.PLAN_TO_WATCH.name },
            completedTitlesCount = saved.count { it.watchStatus == WatchStatus.COMPLETED.name },
            watchedEpisodesCount = history.size,
            totalWatchedMs = sessions.sumOf { it.watchedDurationMs.coerceAtLeast(0L) },
            completedEpisodesCount = history.count { it.completed },
            categoryBreakdown = breakdown,
        )
    }.flowOn(AppDispatchers.compute)

    fun observeIsSaved(slug: String): Flow<Boolean> = dao.observeIsSaved(slug)

    fun observeSavedEntry(slug: String): Flow<SavedAnimeEntity?> = dao.observeSavedEntry(slug)

    fun observeHistoryForSlug(slug: String): Flow<List<WatchHistoryEntity>> =
        dao.observeHistoryForSlug(slug)

    private suspend fun currentSettings(): AppSettings {
        val settings = preferences.settingsFlow.first()
        httpClient.activeUserAgent = settings.userAgentProfile.userAgent
        httpClient.activeReferer = "${settings.baseUrl.trimEnd('/')}/"
        return settings
    }

    private fun playbackRefererBase(providerId: AnimeProviderId, settings: AppSettings): String =
        playbackRefererBaseFor(providerId, settings.baseUrl)

    suspend fun fetchCatalog(
        filter: CatalogFilterQuery,
        bypassCache: Boolean = false,
    ): CatalogPage = fetchCatalog(AnimeProviderId.ANIMEAV1, filter, bypassCache)

    suspend fun fetchCatalog(
        providerId: AnimeProviderId,
        filter: CatalogFilterQuery,
        bypassCache: Boolean = false,
    ): CatalogPage {
        currentSettings()
        return providerRegistry.fetchCatalog(providerId, filter, bypassCache)
    }

    suspend fun fetchCatalog(
        query: String = "",
        category: AnimeCategory = AnimeCategory.ALL,
        genre: AnimeGenreFilter = AnimeGenreFilter.ALL,
        statusFilter: AnimeStatusFilter = AnimeStatusFilter.ALL,
        sortOrder: CatalogSortOrder = CatalogSortOrder.DEFAULT,
        year: Int? = null,
        page: Int = 1,
        bypassCache: Boolean = false,
    ): CatalogPage = fetchCatalog(
        filter = CatalogFilterQuery(
            query = query,
            category = category,
            genre = genre,
            year = year,
            status = statusFilter,
            sortOrder = sortOrder,
            page = page,
        ),
        bypassCache = bypassCache,
    )

    suspend fun fetchAnimeDetail(slug: String, bypassCache: Boolean = false): AnimeDetail {
        val settings = currentSettings()
        val detail = remote.fetchAnimeDetail(
            baseUrl = settings.baseUrl,
            slug = slug,
            bypassCache = bypassCache,
        )
        if (detail.genres.isNotEmpty() && (dao.getSavedEntry(detail.slug) != null || dao.getSavedEntry(slug) != null)) {
            preferences.saveAnimeGenres(detail.slug, detail.genres)
        }
        return detail
    }

    suspend fun fetchAnimeDetail(
        providerId: AnimeProviderId,
        canonicalUrl: String,
        bypassCache: Boolean = false,
    ): AnimeDetail {
        currentSettings()
        return providerRegistry.fetchAnimeDetail(providerId, canonicalUrl, bypassCache)
    }

    suspend fun fetchAnimeDetailForProvider(
        providerId: AnimeProviderId,
        slug: String,
        bypassCache: Boolean = false,
    ): AnimeDetail {
        currentSettings()
        return providerRegistry.fetchAnimeDetailBySlug(providerId, slug, bypassCache)
    }

    fun getCachedEpisodeSources(
        slug: String,
        episodeNumber: Int,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
    ): EpisodeSources? =
        prewarmEngine.getCachedEpisodeSources(slug, episodeNumber, providerId, canonicalEpisodeUrl)

    suspend fun fetchEpisodeSources(
        slug: String,
        episodeNumber: Int,
        bypassCache: Boolean = false,
    ): EpisodeSources = fetchEpisodeSources(
        providerId = AnimeProviderId.ANIMEAV1,
        slug = slug,
        episodeNumber = episodeNumber,
        canonicalEpisodeUrl = null,
        bypassCache = bypassCache,
    )

    suspend fun fetchEpisodeSources(
        providerId: AnimeProviderId,
        slug: String,
        episodeNumber: Int,
        canonicalEpisodeUrl: String?,
        bypassCache: Boolean = false,
        options: ProviderEpisodeOptions = ProviderEpisodeOptions(),
    ): EpisodeSources {
        val settings = currentSettings()
        return prewarmEngine.getOrFetchEpisodeSources(
            baseUrl = playbackRefererBase(providerId, settings),
            slug = slug,
            episodeNumber = episodeNumber,
            bypassCache = bypassCache,
            providerId = providerId,
            canonicalEpisodeUrl = canonicalEpisodeUrl,
            options = options,
        )
    }

    fun getCachedPreparedServers(
        slug: String,
        episodeNumber: Int,
        audio: AudioTrackType,
        preferredServer: String = "HLS",
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
    ): List<PreparedServerEntry>? =
        prewarmEngine.getCachedPrepared(
            slug,
            episodeNumber,
            audio,
            preferredServer,
            providerId,
            canonicalEpisodeUrl,
        )

    suspend fun prepareServersParallel(
        slug: String,
        episodeNumber: Int,
        audio: AudioTrackType,
        sources: List<VideoSource>,
        bypassCache: Boolean = false,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
        onProgressiveUpdate: suspend (List<PreparedServerEntry>) -> Unit,
    ): List<PreparedServerEntry> {
        val settings = currentSettings()
        return prewarmEngine.prepareServersParallel(
            baseUrl = playbackRefererBase(providerId, settings),
            slug = slug,
            episodeNumber = episodeNumber,
            audio = audio,
            sources = sources,
            preferredServer = settings.preferredServer,
            bypassCache = bypassCache,
            onProgressiveUpdate = onProgressiveUpdate,
            providerId = providerId,
            canonicalEpisodeUrl = canonicalEpisodeUrl,
        )
    }

    suspend fun prewarmEpisodeSilently(
        slug: String,
        episodeNumber: Int,
        preferredAudio: AudioTrackType? = null,
        preloadMedia: Boolean = false,
        warmSockets: Boolean = true,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
    ) {
        val settings = currentSettings()
        val targetAudio = preferredAudio ?: settings.preferredAudio
        runCatching {
            val epSources = prewarmEngine.getOrFetchEpisodeSources(
                baseUrl = playbackRefererBase(providerId, settings),
                slug = slug,
                episodeNumber = episodeNumber,
                bypassCache = false,
                providerId = providerId,
                canonicalEpisodeUrl = canonicalEpisodeUrl,
            )
            val allEmbeds = epSources.subEmbeds + epSources.dubEmbeds
            if (allEmbeds.isNotEmpty() && warmSockets && !videoPreloadManager.isPlaybackActive()) {
                httpClient.prewarmHosts(allEmbeds.map { it.url }, warmSockets = true)
            }
            val audio = when {
                epSources.embedsFor(targetAudio).isNotEmpty() -> targetAudio
                epSources.subEmbeds.isNotEmpty() -> AudioTrackType.SUB
                else -> AudioTrackType.DUB
            }
            val embeds = epSources.embedsFor(audio)
            if (embeds.isNotEmpty()) {
                val prepared = prewarmEngine.prepareServersParallel(
                    baseUrl = playbackRefererBase(providerId, settings),
                    slug = slug,
                    episodeNumber = episodeNumber,
                    audio = audio,
                    sources = embeds,
                    preferredServer = settings.preferredServer,
                    bypassCache = false,
                    onProgressiveUpdate = {},
                    providerId = providerId,
                    canonicalEpisodeUrl = canonicalEpisodeUrl,
                )
                if (preloadMedia) {
                    preloadPreparedDirectStreams(prepared, maxStreams = 1)
                }
            }
        }
    }

    fun cancelPendingVideoPreloads() {
        videoPreloadManager.cancelPendingPreloads()
    }

    fun cancelPendingServerProbes(
        activeSlug: String? = null,
        activeEpisodeNumber: Int? = null,
        cancelActiveEpisodeRemaining: Boolean = false,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    ) {
        prewarmEngine.cancelPendingProbes(
            activeSlug = activeSlug,
            activeEpisodeNumber = activeEpisodeNumber,
            cancelActiveEpisodeRemaining = cancelActiveEpisodeRemaining,
            providerId = providerId,
        )
    }

    fun setActivePlaybackUrl(streamUrl: String?) {
        videoPreloadManager.setActivePlaybackUrl(streamUrl)
    }

    fun setPlaybackSessionActive(active: Boolean) {
        videoPreloadManager.setPlaybackSessionActive(active)
        com.example.core.media.BannerMediaCache.setPlaybackPriorityActive(active)
    }

    fun preloadPreparedDirectStreams(
        entries: List<PreparedServerEntry>,
        maxStreams: Int = 2,
    ) {
        entries.asSequence()
            .mapNotNull { it.playback as? ResolvedPlayback.DirectStream }
            .take(maxStreams)
            .forEach { direct ->
                videoPreloadManager.preloadStreamAsync(
                    streamUrl = direct.streamUrl,
                    isHls = direct.isHls,
                    headers = direct.headers,
                )
            }
    }

    fun preloadDirectStream(
        streamUrl: String,
        isHls: Boolean,
        headers: Map<String, String>,
    ) {
        videoPreloadManager.preloadStreamAsync(
            streamUrl = streamUrl,
            isHls = isHls,
            headers = headers,
        )
    }

    suspend fun prewarmAlternateAudioSilently(
        slug: String,
        episodeNumber: Int,
        activeAudio: AudioTrackType,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
    ) {
        val altAudio = if (activeAudio == AudioTrackType.SUB) AudioTrackType.DUB else AudioTrackType.SUB
        val settings = currentSettings()
        runCatching {
            val epSources = prewarmEngine.getOrFetchEpisodeSources(
                baseUrl = playbackRefererBase(providerId, settings),
                slug = slug,
                episodeNumber = episodeNumber,
                bypassCache = false,
                providerId = providerId,
                canonicalEpisodeUrl = canonicalEpisodeUrl,
            )
            val altEmbeds = epSources.embedsFor(altAudio)
            if (altEmbeds.isNotEmpty()) {
                prewarmEngine.prepareServersParallel(
                    baseUrl = playbackRefererBase(providerId, settings),
                    slug = slug,
                    episodeNumber = episodeNumber,
                    audio = altAudio,
                    sources = altEmbeds,
                    preferredServer = settings.preferredServer,
                    bypassCache = false,
                    onProgressiveUpdate = {},
                    providerId = providerId,
                    canonicalEpisodeUrl = canonicalEpisodeUrl,
                )
            }
        }
    }

    suspend fun prewarmNextEpisodeSilently(
        slug: String,
        nextEpisode: Int,
        preferredAudio: AudioTrackType,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
    ) {
        prewarmEpisodeSilently(
            slug = slug,
            episodeNumber = nextEpisode,
            preferredAudio = preferredAudio,
            preloadMedia = false,
            warmSockets = false,
            providerId = providerId,
            canonicalEpisodeUrl = canonicalEpisodeUrl,
        )
    }

    suspend fun reportServerFailure(
        slug: String,
        episodeNumber: Int,
        audio: AudioTrackType,
        source: VideoSource,
        statusCode: Int = 404,
        reason: String = "Error de flujo",
        invalidatePlaybackInCache: Boolean = (statusCode == 404 || statusCode == 410),
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalEpisodeUrl: String? = null,
    ) {
        prewarmEngine.reportPlaybackFailure(
            slug = slug,
            episodeNumber = episodeNumber,
            audio = audio,
            failedSource = source,
            statusCode = statusCode,
            reason = reason,
            invalidatePlaybackInCache = invalidatePlaybackInCache,
            providerId = providerId,
            canonicalEpisodeUrl = canonicalEpisodeUrl,
        )
    }

    suspend fun reportServerSuccess(source: VideoSource, latencyMs: Long = 0L) {
        prewarmEngine.reportPlaybackSuccess(source, latencyMs)
    }

    suspend fun testConnection(): Result<Int> {
        val settings = currentSettings()
        return remote.testConnection(settings.baseUrl)
    }

    suspend fun saveAnimeWithStatus(detail: AnimeDetail, status: WatchStatus) {
        val sourceKey = detail.sourceKey
        val existing = dao.getSavedEntry(sourceKey)
        val now = System.currentTimeMillis()
        val entity = SavedAnimeEntity(
            slug = sourceKey,
            id = detail.id,
            title = detail.title,
            synopsis = detail.synopsis,
            categoryId = detail.categoryId,
            categoryName = detail.categoryName,
            posterUrl = detail.posterUrl,
            score = detail.score,
            episodesCount = detail.episodesCount.coerceAtLeast(detail.episodes.size),
            addedAt = existing?.addedAt ?: now,
            watchStatus = status.name,
            lastWatchedEpisode = existing?.lastWatchedEpisode ?: 0,
            updatedAt = now,
        )
        dao.upsertSavedAnime(entity)
        if (detail.genres.isNotEmpty()) {
            preferences.saveAnimeGenres(sourceKey, detail.genres)
        }
        cloudSync?.pushSavedAnimeAsync(entity)
        awardPointsIfEligible(
            savedSlug = sourceKey,
            completedSlug = if (status == WatchStatus.COMPLETED) sourceKey else null,
        )
    }

    suspend fun updateWatchStatus(slug: String, status: WatchStatus) {
        val existing = dao.getSavedEntry(slug) ?: return
        val updated = existing.copy(
            watchStatus = status.name,
            updatedAt = System.currentTimeMillis(),
        )
        dao.upsertSavedAnime(updated)
        cloudSync?.pushSavedAnimeAsync(updated)
        if (status == WatchStatus.COMPLETED) {
            awardPointsIfEligible(completedSlug = slug)
        }
    }

    suspend fun removeSavedAnime(slug: String) {
        dao.deleteSavedAnime(slug)
        cloudSync?.deleteSavedAnimeAsync(slug)
    }

    suspend fun toggleQuickSave(summary: AnimeSummary): Boolean {
        val sourceKey = summary.sourceKey
        val existing = dao.getSavedEntry(sourceKey)
        return if (existing != null) {
            dao.deleteSavedAnime(sourceKey)
            cloudSync?.deleteSavedAnimeAsync(sourceKey)
            false
        } else {
            val now = System.currentTimeMillis()
            val entity = SavedAnimeEntity(
                slug = sourceKey,
                id = summary.id,
                title = summary.title,
                synopsis = summary.synopsis,
                categoryId = summary.categoryId,
                categoryName = summary.categoryName,
                posterUrl = summary.posterUrl,
                score = summary.score,
                episodesCount = 0,
                addedAt = now,
                watchStatus = WatchStatus.PLAN_TO_WATCH.name,
                lastWatchedEpisode = 0,
                updatedAt = now,
            )
            dao.upsertSavedAnime(entity)
            cloudSync?.pushSavedAnimeAsync(entity)
            awardPointsIfEligible(savedSlug = sourceKey)
            true
        }
    }

    suspend fun toggleEpisodeCompleted(
        detail: AnimeDetail,
        episodeNumber: Int,
        markCompleted: Boolean,
    ) {
        val sourceKey = detail.sourceKey
        val key = WatchHistoryEntity.keyFor(sourceKey, episodeNumber)
        if (markCompleted) {
            val existing = dao.getHistoryEntry(key)
            val entity = WatchHistoryEntity(
                key = key,
                slug = sourceKey,
                animeTitle = detail.title,
                posterUrl = detail.posterUrl,
                categoryId = detail.categoryId,
                episodeNumber = episodeNumber,
                positionMs = existing?.positionMs ?: 0L,
                durationMs = existing?.durationMs ?: 0L,
                watchedAt = System.currentTimeMillis(),
                completed = true,
            )
            dao.upsertWatchHistory(entity)
            cloudSync?.pushWatchHistoryAsync(entity)
            val completedTitleSlug = syncLibraryStatusAfterProgress(
                sourceKey,
                episodeNumber,
                completed = true,
                detail.episodesCount,
            )
            awardPointsIfEligible(
                episodeKey = key,
                completedSlug = completedTitleSlug,
            )
        } else {
            dao.deleteHistoryEntry(key)
            cloudSync?.deleteWatchHistoryAsync(key)
        }
    }

    fun saveWatchProgressAsync(
        slug: String,
        animeTitle: String,
        posterUrl: String,
        categoryId: Int,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
    ) {
        val epoch = accountEpoch.get()
        persistenceScope.launch {
            if (accountEpoch.get() != epoch) return@launch
            saveWatchProgress(
                slug = slug,
                animeTitle = animeTitle,
                posterUrl = posterUrl,
                categoryId = categoryId,
                episodeNumber = episodeNumber,
                positionMs = positionMs,
                durationMs = durationMs,
            )
        }
    }

    suspend fun saveWatchProgress(
        slug: String,
        animeTitle: String,
        posterUrl: String,
        categoryId: Int = 1,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
    ) {
        val key = WatchHistoryEntity.keyFor(slug, episodeNumber)
        val existing = dao.getHistoryEntry(key)
        val effectiveDurationMs = if (durationMs > 0L) durationMs else (existing?.durationMs ?: 0L)
        val clampedPositionMs = if (effectiveDurationMs > 0L) {
            positionMs.coerceIn(0L, effectiveDurationMs)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        val completed = when {
            effectiveDurationMs > 0L && clampedPositionMs >= (effectiveDurationMs * 0.85f) -> true
            existing?.completed == true && durationMs <= 0L -> true
            else -> false
        }
        val resolvedCategoryId = dao.getSavedEntry(slug)?.categoryId ?: categoryId
        val entity = WatchHistoryEntity(
            key = key,
            slug = slug,
            animeTitle = animeTitle,
            posterUrl = posterUrl,
            categoryId = resolvedCategoryId,
            episodeNumber = episodeNumber,
            positionMs = clampedPositionMs,
            durationMs = effectiveDurationMs,
            watchedAt = System.currentTimeMillis(),
            completed = completed,
        )
        dao.upsertWatchHistory(entity)
        cloudSync?.pushWatchHistoryAsync(entity)
        val cachedTotalEpisodes = remote.getCachedAnimeDetail(slug)?.let { detail ->
            detail.episodesCount.coerceAtLeast(detail.episodes.size)
        } ?: 0
        val completedTitleSlug = syncLibraryStatusAfterProgress(
            slug = slug,
            episodeNumber = episodeNumber,
            completed = completed,
            totalEpisodesHint = cachedTotalEpisodes,
        )
        if (completed) {
            awardPointsIfEligible(
                episodeKey = key,
                completedSlug = completedTitleSlug,
            )
        }
    }

    suspend fun upsertPlaybackSessionSegment(
        existingSessionId: Long?,
        slug: String,
        animeTitle: String,
        posterUrl: String,
        categoryId: Int,
        episodeNumber: Int,
        startedAtMs: Long,
        endedAtMs: Long,
        watchedDurationMs: Long,
        playbackSpeed: Float,
    ): Long {
        if (watchedDurationMs <= 0L) return existingSessionId ?: 0L
        val resolvedCategoryId = dao.getSavedEntry(slug)?.categoryId ?: categoryId
        return if (existingSessionId != null && existingSessionId > 0L) {
            dao.updatePlaybackSession(
                id = existingSessionId,
                endedAtMs = endedAtMs,
                watchedDurationMs = watchedDurationMs,
                playbackSpeed = playbackSpeed,
            )
            existingSessionId
        } else {
            val cal = Calendar.getInstance().apply { timeInMillis = startedAtMs }
            val dayKey = cal.get(Calendar.YEAR) * 10000 +
                (cal.get(Calendar.MONTH) + 1) * 100 +
                cal.get(Calendar.DAY_OF_MONTH)
            val hourOfDay = cal.get(Calendar.HOUR_OF_DAY)
            dao.insertPlaybackSession(
                PlaybackSessionEntity(
                    slug = slug,
                    animeTitle = animeTitle,
                    posterUrl = posterUrl,
                    categoryId = resolvedCategoryId,
                    episodeNumber = episodeNumber,
                    startedAtMs = startedAtMs,
                    endedAtMs = endedAtMs,
                    watchedDurationMs = watchedDurationMs,
                    playbackSpeed = playbackSpeed,
                    dayKey = dayKey,
                    hourOfDay = hourOfDay,
                ),
            )
        }
    }

    fun flushPlaybackSessionAsync(
        existingSessionId: Long?,
        slug: String,
        animeTitle: String,
        posterUrl: String,
        categoryId: Int,
        episodeNumber: Int,
        startedAtMs: Long,
        endedAtMs: Long,
        watchedDurationMs: Long,
        playbackSpeed: Float,
        syncToCloud: Boolean = false,
        onComplete: (Long?) -> Unit = {},
    ) {
        if (watchedDurationMs <= 0L) {
            onComplete(existingSessionId)
            return
        }
        val epoch = accountEpoch.get()
        persistenceScope.launch {
            if (accountEpoch.get() != epoch) {
                onComplete(null)
                return@launch
            }
            val insertedId = runCatching {
                upsertPlaybackSessionSegment(
                    existingSessionId = existingSessionId,
                    slug = slug,
                    animeTitle = animeTitle,
                    posterUrl = posterUrl,
                    categoryId = categoryId,
                    episodeNumber = episodeNumber,
                    startedAtMs = startedAtMs,
                    endedAtMs = endedAtMs,
                    watchedDurationMs = watchedDurationMs,
                    playbackSpeed = playbackSpeed,
                )
            }.getOrNull()
            if (syncToCloud && insertedId != null && insertedId > 0L && accountEpoch.get() == epoch) {
                val resolvedCategoryId = dao.getSavedEntry(slug)?.categoryId ?: categoryId
                val cal = Calendar.getInstance().apply { timeInMillis = startedAtMs }
                val dayKey = cal.get(Calendar.YEAR) * 10000 +
                    (cal.get(Calendar.MONTH) + 1) * 100 +
                    cal.get(Calendar.DAY_OF_MONTH)
                val hourOfDay = cal.get(Calendar.HOUR_OF_DAY)
                cloudSync?.pushPlaybackSessionAsync(
                    PlaybackSessionEntity(
                        id = insertedId,
                        slug = slug,
                        animeTitle = animeTitle,
                        posterUrl = posterUrl,
                        categoryId = resolvedCategoryId,
                        episodeNumber = episodeNumber,
                        startedAtMs = startedAtMs,
                        endedAtMs = endedAtMs,
                        watchedDurationMs = watchedDurationMs,
                        playbackSpeed = playbackSpeed,
                        dayKey = dayKey,
                        hourOfDay = hourOfDay,
                    ),
                )
            }
            onComplete(insertedId)
        }
    }

    suspend fun updateDailyGoalMinutes(minutes: Int) {
        preferences.updateDailyGoalMinutes(minutes)
        cloudSync?.pushSettingsAsync()
    }

    fun notifySettingsChanged() {
        cloudSync?.pushSettingsAsync()
    }

    suspend fun syncCloudNow() {
        cloudSync?.syncNow()
    }

    suspend fun prepareForSignOut() {
        accountEpoch.incrementAndGet()
        cloudSync?.prepareForSignOut()
    }

    suspend fun deleteCloudAccountData(userId: String): Result<Unit> {
        val sync = cloudSync
            ?: return Result.failure(IllegalStateException("Servicio de nube no disponible."))
        accountEpoch.incrementAndGet()
        return sync.deleteAccountData(userId)
    }

    suspend fun wipeAllLocalAccountData(userIdOrGuest: String?) {
        if (cloudSync != null) {
            cloudSync.wipeLocalAccountData(userIdOrGuest)
        } else {
            preferences.wipeAllAccountLocalData(userIdOrGuest)
            dao.clearSavedAnime()
            dao.clearWatchHistory()
            dao.clearPlaybackSessions()
            dao.clearSearchHistory()
        }
        clearAllCache()
    }

    suspend fun ensureClaimsBootstrappedForLegacyUser(userIdOrGuest: String) {
        val scope = preferences.scopeKeyFor(userIdOrGuest)
        val current = preferences.pointClaimsFlowFor(scope).first()
        if (current.lifetimeEarnedPoints > 0 ||
            current.claimedEpisodeKeys.isNotEmpty() ||
            current.claimedCompletedSlugs.isNotEmpty() ||
            current.claimedSavedSlugs.isNotEmpty()
        ) {
            return
        }
        val saved = dao.observeSavedAnime().first()
        val history = dao.observeHistory().first()
        if (saved.isEmpty() && history.isEmpty()) return

        val eco = activeEconomyConfig
        val savedSlugs = saved.map { it.slug }.toSet()
        val completedSlugs = saved.filter { it.watchStatus == WatchStatus.COMPLETED.name }.map { it.slug }.toSet()
        val episodeKeys = history.map { it.key }.toSet()
        val legacyTotal = (episodeKeys.size * eco.pointsPerEpisode) +
            (completedSlugs.size * eco.pointsPerCompletedTitle) +
            (savedSlugs.size * eco.pointsPerSavedTitle)

        val bootstrapped = PointClaimsState(
            claimedEpisodeKeys = episodeKeys,
            claimedCompletedSlugs = completedSlugs,
            claimedSavedSlugs = savedSlugs,
            dailyDateKey = todayDateKey(),
            dailyEarnedPoints = 0,
            lifetimeEarnedPoints = legacyTotal.coerceAtLeast(0),
            updatedAtMs = System.currentTimeMillis(),
        )
        preferences.savePointClaimsFor(scope, bootstrapped)
        if (scope != "guest") {
            cloudSync?.pushPointClaimsAsync(bootstrapped)
        }
    }

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private suspend fun awardPointsIfEligible(
        episodeKey: String? = null,
        completedSlug: String? = null,
        savedSlug: String? = null,
    ) {
        if (activePointEarningBlocked) return
        val scope = preferences.scopeKeyFor(activeScopeProvider())
        val eco = activeEconomyConfig
        val today = todayDateKey()
        var awardedNow = 0
        var changed = false

        val updated = preferences.updatePointClaimsFor(scope) { current ->
            val baseDaily = if (current.dailyDateKey == today) current.dailyEarnedPoints else 0
            val remainingCap = (eco.dailyEarnedCap - baseDaily).coerceAtLeast(0)

            if (remainingCap <= 0) {
                current
            } else {
                var rawGain = 0
                val nextEpisodes = if (!episodeKey.isNullOrBlank() && episodeKey !in current.claimedEpisodeKeys) {
                    rawGain += eco.pointsPerEpisode
                    changed = true
                    current.claimedEpisodeKeys + episodeKey
                } else {
                    current.claimedEpisodeKeys
                }
                val nextCompleted = if (!completedSlug.isNullOrBlank() && completedSlug !in current.claimedCompletedSlugs) {
                    rawGain += eco.pointsPerCompletedTitle
                    changed = true
                    current.claimedCompletedSlugs + completedSlug
                } else {
                    current.claimedCompletedSlugs
                }
                val nextSaved = if (!savedSlug.isNullOrBlank() && savedSlug !in current.claimedSavedSlugs) {
                    rawGain += eco.pointsPerSavedTitle
                    changed = true
                    current.claimedSavedSlugs + savedSlug
                } else {
                    current.claimedSavedSlugs
                }

                if (!changed) {
                    current
                } else {
                    awardedNow = rawGain.coerceAtMost(remainingCap)
                    current.copy(
                        claimedEpisodeKeys = nextEpisodes,
                        claimedCompletedSlugs = nextCompleted,
                        claimedSavedSlugs = nextSaved,
                        dailyDateKey = today,
                        dailyEarnedPoints = baseDaily + awardedNow,
                        lifetimeEarnedPoints = current.lifetimeEarnedPoints + awardedNow,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
            }
        }

        if (changed && scope != "guest") {
            cloudSync?.pushPointClaimsAsync(updated)
        }
        if (awardedNow > 0) {
            notificationHub?.post(
                message = "+$awardedNow pts ganados",
                severity = NotificationSeverity.SUCCESS,
                dedupKey = "pts_${episodeKey ?: completedSlug ?: savedSlug}",
            )
        }
    }

    private suspend fun syncLibraryStatusAfterProgress(
        slug: String,
        episodeNumber: Int,
        completed: Boolean,
        totalEpisodesHint: Int,
    ): String? {
        val saved = dao.getSavedEntry(slug) ?: return null
        val total = totalEpisodesHint.coerceAtLeast(saved.episodesCount)
        val nextStatus = when {
            completed && total > 0 && episodeNumber >= total -> WatchStatus.COMPLETED.name
            saved.watchStatus == WatchStatus.PLAN_TO_WATCH.name -> WatchStatus.WATCHING.name
            else -> saved.watchStatus
        }
        val updated = saved.copy(
            watchStatus = nextStatus,
            lastWatchedEpisode = maxOf(saved.lastWatchedEpisode, episodeNumber),
            updatedAt = System.currentTimeMillis(),
        )
        dao.upsertSavedAnime(updated)
        cloudSync?.pushSavedAnimeAsync(updated)
        return if (nextStatus == WatchStatus.COMPLETED.name) slug else null
    }

    suspend fun getSavedPositionMs(slug: String, episodeNumber: Int): Long {
        return dao.getHistoryEntry(WatchHistoryEntity.keyFor(slug, episodeNumber))?.positionMs ?: 0L
    }

    suspend fun clearWatchHistory() {
        dao.clearWatchHistory()
        dao.clearPlaybackSessions()
        cloudSync?.clearWatchHistoryAsync()
    }

    suspend fun deleteWatchHistoryEntry(key: String) {
        dao.deleteHistoryEntry(key)
        cloudSync?.deleteWatchHistoryAsync(key)
    }

    suspend fun recordSearchHistory(filter: CatalogFilterQuery) {
        if (!filter.hasAnyFilterOrQuery) return
        val normalizedQuery = filter.query.trim()
        val filterSummary = filter.describeFilters()
        val key = listOf(
            normalizedQuery.lowercase(),
            filter.category.querySlug.orEmpty(),
            filter.genre.querySlug.orEmpty(),
            filter.year?.toString().orEmpty(),
            filter.status.queryParam.orEmpty(),
            filter.sortOrder.queryParam.orEmpty(),
        ).joinToString("|")
        dao.upsertSearchHistory(
            SearchHistoryEntity(
                queryKey = key,
                queryText = normalizedQuery,
                filterSummary = filterSummary,
                categorySlug = filter.category.querySlug,
                genreSlug = filter.genre.querySlug,
                year = filter.year,
                statusParam = filter.status.queryParam,
                sortOrderParam = filter.sortOrder.queryParam,
                searchedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteSearchHistoryEntry(queryKey: String) {
        dao.deleteSearchHistoryEntry(queryKey)
    }

    suspend fun clearSearchHistory() {
        dao.clearSearchHistory()
    }

    suspend fun clearSavedLibrary() {
        dao.clearSavedAnime()
        cloudSync?.clearSavedAnimeAsync()
    }

    suspend fun clearServerHealth() {
        dao.clearServerHealth()
        prewarmEngine.clearMemoryCaches()
    }

    suspend fun getCacheSizeMb(): Double = withContext(AppDispatchers.io) {
        val bytes = httpClient.measureTotalCacheBytes(context.cacheDir)
        bytes / (1024.0 * 1024.0)
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun clearAllCache() = withContext(AppDispatchers.io) {
        httpClient.clearCaches()
        remote.clearMemoryCaches()
        prewarmEngine.clearMemoryCaches()
        videoPreloadManager.clearCache()
        com.example.ui.components.clearCosmeticCaches()
        listOf("banner_audio", "banner_video", "banner_video_transcode").forEach { dirName ->
            val cacheDir = java.io.File(context.cacheDir, dirName)
            if (cacheDir.exists()) {
                check(cacheDir.deleteRecursively()) {
                    "No se pudo eliminar la caché local de $dirName."
                }
            }
        }
        val loader = context.imageLoader
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
    }
}
