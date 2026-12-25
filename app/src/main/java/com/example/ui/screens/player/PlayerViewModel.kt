package com.example.ui.screens.player

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.player.ServerPriority
import com.example.data.repository.AnimeRepository
import com.example.domain.model.AudioTrackType
import com.example.domain.model.AnimeDetail
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.CapturedStreamCandidate
import com.example.domain.model.EpisodeItem
import com.example.domain.model.EpisodeSources
import com.example.domain.model.PlayerPresentationMode
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ResolvedPlayback
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class PlayerUiState(
    val episodeNumber: Int,
    val displayTitle: String = "",
    val displayPosterUrl: String = "",
    val displayCategoryId: Int = 1,
    val episodes: List<EpisodeItem> = emptyList(),
    val isLoadingSources: Boolean = true,
    val isProbingServers: Boolean = false,
    val sources: EpisodeSources? = null,
    val selectedAudio: AudioTrackType = AudioTrackType.SUB,
    val preparedServers: List<PreparedServerEntry> = emptyList(),
    val selectedSource: VideoSource? = null,
    val resolvedPlayback: ResolvedPlayback? = null,
    val presentationMode: PlayerPresentationMode = PlayerPresentationMode.IFRAME_WITH_HUD,
    val capturedNativeCandidate: CapturedStreamCandidate? = null,
    val useDirectIframeTouch: Boolean = false,
    val failoverNotice: String? = null,
    val savedPositionMs: Long = 0L,
    val shouldAutoPlayOnLoad: Boolean = true,
    val seekSeconds: Int = 10,
    val autoPlayNext: Boolean = true,
    val autoNextCancelled: Boolean = false,
    val nextEpisodeNumber: Int? = null,
    val errorMessage: String? = null,
    val waitingForNetwork: Boolean = false,
)

class PlayerViewModel(
    private val slug: String,
    initialEpisode: Int,
    previewTitle: String?,
    previewPosterUrl: String?,
    initialCategoryId: Int,
    val repository: AnimeRepository,
    private val providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
    private val canonicalAnimeUrl: String? = null,
    private val initialCanonicalEpisodeUrl: String? = null,
    private val savedStateHandle: SavedStateHandle? = null,
) : ViewModel() {

    private val requestedInitialEpisode = initialEpisode
    private val sourceKey = providerId.storageKey(slug)

    private val restoredEpisode: Int =
        savedStateHandle?.get<Int>(STATE_KEY_EPISODE)?.takeIf { it > 0 } ?: initialEpisode

    @Volatile
    private var resolvedAnimeTitle: String = previewTitle?.trim().takeUnless { it.isNullOrEmpty() }
        ?: com.example.ui.navigation.PlayerRoute.humanizedSlugTitle(slug)

    @Volatile
    private var resolvedPosterUrl: String = previewPosterUrl?.trim().orEmpty()

    @Volatile
    private var resolvedCategoryId: Int = initialCategoryId.takeIf { it > 0 } ?: 1

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            episodeNumber = restoredEpisode,
            displayTitle = resolvedAnimeTitle,
            displayPosterUrl = resolvedPosterUrl,
            displayCategoryId = resolvedCategoryId,
        ),
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val failedUrlsThisSession: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val probedCapturedUrlsThisSession: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val progressTracker = ProgressTracker()
    private val autoNextController = AutoNextController()

    private var preferredServerName: String = "HLS"
    private var prewarmedNextEpisode: Int? = null
    private var prewarmedAlternateAudioForEpisode: Int? = null
    private var embedActiveAccumulatedMs: Long = 0L
    private var activePlaybackAccumulatedMs: Long = 0L
    private var probeJob: Job? = null
    private var captureVerifyJob: Job? = null
    private var currentPrimaryWaitStartedMonoMs: Long = 0L
    private val animeDetailDeferred: Deferred<AnimeDetail?> by lazy {
        viewModelScope.async {
            try {
                when {
                    canonicalAnimeUrl != null ->
                        repository.fetchAnimeDetail(providerId, canonicalAnimeUrl)
                    providerId != AnimeProviderId.ANIMEAV1 ->
                        repository.fetchAnimeDetailForProvider(providerId, slug)
                    else -> repository.fetchAnimeDetail(slug)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun canonicalEpisodeUrl(episodeNumber: Int): String? =
        _uiState.value.episodes.firstOrNull { it.number == episodeNumber }?.canonicalUrl
            ?: initialCanonicalEpisodeUrl.takeIf { episodeNumber == requestedInitialEpisode }

    private suspend fun canonicalEpisodeUrlForLoad(episodeNumber: Int): String? {
        return resolveCanonicalEpisodeUrl(
            providerId = providerId,
            episodeNumber = episodeNumber,
            requestedInitialEpisode = requestedInitialEpisode,
            initialCanonicalEpisodeUrl = initialCanonicalEpisodeUrl,
            loadedEpisodes = _uiState.value.episodes,
        ) {
            val detail = animeDetailDeferred.await()
            detail?.let(::applyAnimeDetail)
            detail?.episodes.orEmpty()
        }
    }

    private val sessionTracker = PlaybackSessionTracker(
        monotonicMs = { safeMonotonicMs() },
        wallClockMs = { System.currentTimeMillis() },
        persistSegment = { write ->
            var savedId: Long? = null
            val latch = kotlinx.coroutines.CompletableDeferred<Long?>()
            repository.flushPlaybackSessionAsync(
                existingSessionId = write.existingSessionId,
                slug = sourceKey,
                animeTitle = resolvedAnimeTitle,
                posterUrl = resolvedPosterUrl,
                categoryId = resolvedCategoryId,
                episodeNumber = write.episode,
                startedAtMs = write.startedAtMs,
                endedAtMs = write.endedAtMs,
                watchedDurationMs = write.watchedDurationMs,
                playbackSpeed = write.playbackSpeed,
                syncToCloud = write.syncToCloud,
                onComplete = { insertedId ->
                    latch.complete(insertedId)
                },
            )
            savedId = latch.await()
            PlayerLogger.d(
                "session_flush",
                mapOf(
                    "episode" to write.episode,
                    "sessionId" to savedId,
                    "watchedMs" to write.watchedDurationMs,
                    "sync" to write.syncToCloud,
                ),
            )
            savedId
        },
    )

    init {
        loadEpisode(restoredEpisode)
        loadEpisodesList()
    }

    fun setPlaybackSessionActive(active: Boolean) {
        repository.setPlaybackSessionActive(active)
    }

    fun setActivePlaybackUrl(streamUrl: String?) {
        repository.setActivePlaybackUrl(streamUrl)
    }

    fun createPlaybackDataSourceFactory(headers: Map<String, String>, originUrl: String?) =
        repository.videoPreloadManager.createPlaybackDataSourceFactory(headers, originUrl)

    fun currentPositionMsFor(episodeNumber: Int = _uiState.value.episodeNumber): Long {
        val tracked = progressTracker.getPositionMs(episodeNumber)
        return if (tracked > 0L) tracked else _uiState.value.savedPositionMs
    }

    fun isResumePending(episodeNumber: Int = _uiState.value.episodeNumber): Boolean =
        progressTracker.isResumePending(episodeNumber)

    fun clearPendingResume(episodeNumber: Int = _uiState.value.episodeNumber) {
        progressTracker.clearPendingResume(episodeNumber)
    }

    fun cancelAutoNext() {
        autoNextController.cancelCurrent()
        _uiState.update { it.copy(autoNextCancelled = true) }
        PlayerLogger.d("auto_next_cancelled", mapOf("episode" to _uiState.value.episodeNumber))
    }

    fun evaluateAutoNext(
        positionMs: Long,
        durationMs: Long,
        ended: Boolean,
        isEmbedMode: Boolean = false,
    ): AutoNextState {
        val state = _uiState.value
        val isMainContent = if (isEmbedMode) {
            durationMs >= ProgressTracker.DEFAULT_MIN_MAIN_CONTENT_DURATION_MS
        } else {
            durationMs >= AutoNextController.MIN_MAIN_CONTENT_DURATION_MS
        }
        return autoNextController.evaluate(
            currentEpisodeNumber = state.episodeNumber,
            episodes = state.episodes,
            autoPlayNext = state.autoPlayNext,
            positionMs = positionMs,
            durationMs = durationMs,
            ended = ended,
            isMainContent = isMainContent,
        )
    }

    fun advanceToNextEpisodeIfAvailable(): Boolean {
        val state = _uiState.value
        if (state.autoNextCancelled || !state.autoPlayNext) return false
        val nextEp = AutoNextController.findNextEpisodeNumber(state.episodes, state.episodeNumber)
            ?: return false
        PlayerLogger.i("auto_next_execute", mapOf("from" to state.episodeNumber, "to" to nextEp))
        loadEpisode(nextEp)
        return true
    }

    fun setWaitingForNetwork(waiting: Boolean) {
        _uiState.update { st ->
            if (st.waitingForNetwork == waiting) st else st.copy(waitingForNetwork = waiting)
        }
    }

    private fun loadEpisodesList() {
        viewModelScope.launch {
            animeDetailDeferred.await()?.let(::applyAnimeDetail)
        }
    }

    private fun applyAnimeDetail(detail: AnimeDetail) {
        if (detail.title.isNotBlank()) resolvedAnimeTitle = detail.title
        if (detail.posterUrl.isNotBlank()) resolvedPosterUrl = detail.posterUrl
        if (detail.categoryId > 0) resolvedCategoryId = detail.categoryId
        _uiState.update { st ->
            val mergedEpisodes = if (detail.episodes.isNotEmpty()) detail.episodes else st.episodes
            st.copy(
                displayTitle = resolvedAnimeTitle,
                displayPosterUrl = resolvedPosterUrl,
                displayCategoryId = resolvedCategoryId,
                episodes = mergedEpisodes,
                nextEpisodeNumber = AutoNextController.findNextEpisodeNumber(mergedEpisodes, st.episodeNumber),
            )
        }
    }

    fun loadEpisode(episodeNumber: Int, bypassCache: Boolean = false) {
        flushTelemetry(resetSegment = true)
        probeJob?.cancel()
        captureVerifyJob?.cancel()
        repository.cancelPendingVideoPreloads()
        repository.cancelPendingServerProbes(
            activeSlug = slug,
            activeEpisodeNumber = episodeNumber,
            cancelActiveEpisodeRemaining = false,
            providerId = providerId,
        )
        repository.setActivePlaybackUrl(null)
        failedUrlsThisSession.clear()
        probedCapturedUrlsThisSession.clear()
        autoNextController.resetForEpisode(episodeNumber)
        savedStateHandle?.set(STATE_KEY_EPISODE, episodeNumber)
        prewarmedNextEpisode = null
        prewarmedAlternateAudioForEpisode = null
        embedActiveAccumulatedMs = 0L
        activePlaybackAccumulatedMs = 0L
        currentPrimaryWaitStartedMonoMs = safeMonotonicMs()

        // Actualiza episodeNumber inmediatamente para evitar UI desfasada (M24)
        _uiState.update { st ->
            st.copy(
                episodeNumber = episodeNumber,
                isLoadingSources = true,
                isProbingServers = false,
                preparedServers = emptyList(),
                resolvedPlayback = null,
                selectedSource = null,
                presentationMode = PlayerPresentationMode.IFRAME_WITH_HUD,
                capturedNativeCandidate = null,
                useDirectIframeTouch = false,
                failoverNotice = null,
                autoNextCancelled = false,
                nextEpisodeNumber = AutoNextController.findNextEpisodeNumber(st.episodes, episodeNumber),
                waitingForNetwork = false,
                errorMessage = null,
            )
        }

        PlayerLogger.i("player_load", mapOf("slug" to slug, "episode" to episodeNumber, "bypassCache" to bypassCache))

        probeJob = viewModelScope.launch {
            try {
                val settings = repository.settingsFlow.first()
                preferredServerName = settings.preferredServer
                val dbSavedPos = repository.getSavedPositionMs(sourceKey, episodeNumber)
                val memSavedPos = progressTracker.getPositionMs(episodeNumber)
                val savedPos = if (memSavedPos > 0L) memSavedPos else dbSavedPos
                if (savedPos > 0L) {
                    progressTracker.seedFromStorage(episodeNumber, savedPos)
                }
                val canonicalUrl = canonicalEpisodeUrlForLoad(episodeNumber)
                if (providerId != AnimeProviderId.ANIMEAV1 && canonicalUrl.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            isLoadingSources = false,
                            errorMessage = "No se encontró la URL canónica del episodio para ${providerId.key}.",
                        )
                    }
                    return@launch
                }

                if (!bypassCache) {
                    val cachedSources = repository.getCachedEpisodeSources(
                        slug,
                        episodeNumber,
                        providerId,
                        canonicalUrl,
                    )
                    if (cachedSources != null) {
                        val audio = resolvePreferredAudio(cachedSources, settings.preferredAudio)
                        val cachedPrepared = repository.getCachedPreparedServers(
                            slug = slug,
                            episodeNumber = episodeNumber,
                            audio = audio,
                            preferredServer = settings.preferredServer,
                            providerId = providerId,
                            canonicalEpisodeUrl = canonicalUrl,
                        )
                        val overlaidCached = cachedPrepared?.let(::overlaySessionFailures)
                        val instantPlayable = overlaidCached?.let {
                            pickBestPlayable(it, settings.preferredServer, allowLastResortNow = true)
                        }
                        if (overlaidCached != null && instantPlayable != null) {
                            repository.setActivePlaybackUrl(
                                (instantPlayable.playback as? ResolvedPlayback.DirectStream)?.streamUrl,
                            )
                            _uiState.update {
                                it.copy(
                                    episodeNumber = episodeNumber,
                                    isLoadingSources = false,
                                    isProbingServers = false,
                                    sources = cachedSources,
                                    selectedAudio = audio,
                                    preparedServers = overlaidCached,
                                    selectedSource = instantPlayable.source,
                                    resolvedPlayback = instantPlayable.playback,
                                    presentationMode = defaultModeFor(instantPlayable.playback),
                                    capturedNativeCandidate = null,
                                    useDirectIframeTouch = false,
                                    failoverNotice = null,
                                    savedPositionMs = savedPos,
                                    shouldAutoPlayOnLoad = true,
                                    seekSeconds = settings.seekSeconds,
                                    autoPlayNext = settings.autoPlayNext,
                                    errorMessage = null,
                                )
                            }
                            PlayerLogger.i(
                                "server_selected",
                                mapOf("episode" to episodeNumber, "server" to instantPlayable.source.server, "cached" to true),
                            )
                            return@launch
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        savedPositionMs = savedPos,
                        shouldAutoPlayOnLoad = true,
                        seekSeconds = settings.seekSeconds,
                        autoPlayNext = settings.autoPlayNext,
                    )
                }

                val epSources = repository.fetchEpisodeSources(
                    providerId = providerId,
                    slug = slug,
                    episodeNumber = episodeNumber,
                    canonicalEpisodeUrl = canonicalUrl,
                    bypassCache = bypassCache,
                )
                val audio = resolvePreferredAudio(epSources, settings.preferredAudio)
                val embeds = epSources.embedsFor(audio)
                if (embeds.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isLoadingSources = false,
                            sources = epSources,
                            selectedAudio = audio,
                            errorMessage = "No se encontraron servidores disponibles para este episodio.",
                        )
                    }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        isLoadingSources = false,
                        isProbingServers = true,
                        sources = epSources,
                        selectedAudio = audio,
                    )
                }

                prepareAudioServers(
                    episodeNumber = episodeNumber,
                    audio = audio,
                    embeds = embeds,
                    bypassCache = bypassCache,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                PlayerLogger.e("player_load_error", mapOf("episode" to episodeNumber), err)
                _uiState.update {
                    it.copy(
                        isLoadingSources = false,
                        isProbingServers = false,
                        errorMessage = err.message ?: "Error al extraer fuentes del episodio.",
                    )
                }
            }
        }
    }

    private fun resolvePreferredAudio(
        epSources: EpisodeSources,
        preferredAudio: AudioTrackType,
    ): AudioTrackType = when {
        epSources.embedsFor(preferredAudio).isNotEmpty() -> preferredAudio
        epSources.subEmbeds.isNotEmpty() -> AudioTrackType.SUB
        else -> AudioTrackType.DUB
    }

    fun selectAudio(audio: AudioTrackType, currentPositionMs: Long = 0L) {
        val state = _uiState.value
        if (state.selectedAudio == audio && (state.resolvedPlayback != null || state.isProbingServers)) return
        val epSources = state.sources ?: return
        val embeds = epSources.embedsFor(audio)
        if (embeds.isEmpty()) return
        probeJob?.cancel()
        captureVerifyJob?.cancel()
        repository.cancelPendingVideoPreloads()
        repository.setActivePlaybackUrl(null)
        failedUrlsThisSession.clear()
        probedCapturedUrlsThisSession.clear()
        embedActiveAccumulatedMs = 0L
        activePlaybackAccumulatedMs = 0L
        currentPrimaryWaitStartedMonoMs = safeMonotonicMs()
        val preservedPos = resolvePreservedPosition(state.episodeNumber, currentPositionMs)

        val cachedPrepared = repository.getCachedPreparedServers(
            slug = slug,
            episodeNumber = state.episodeNumber,
            audio = audio,
            preferredServer = preferredServerName,
            providerId = providerId,
            canonicalEpisodeUrl = canonicalEpisodeUrl(state.episodeNumber),
        )?.let(::overlaySessionFailures)
        val instantPlayable = cachedPrepared?.let {
            pickBestPlayable(it, preferredServerName, allowLastResortNow = true)
        }
        if (cachedPrepared != null && instantPlayable != null) {
            repository.setActivePlaybackUrl(
                (instantPlayable.playback as? ResolvedPlayback.DirectStream)?.streamUrl,
            )
            _uiState.update {
                it.copy(
                    selectedAudio = audio,
                    isProbingServers = false,
                    preparedServers = cachedPrepared,
                    selectedSource = instantPlayable.source,
                    resolvedPlayback = instantPlayable.playback,
                    presentationMode = defaultModeFor(instantPlayable.playback),
                    capturedNativeCandidate = null,
                    useDirectIframeTouch = false,
                    savedPositionMs = preservedPos,
                    failoverNotice = null,
                    errorMessage = null,
                )
            }
            return
        }

        probeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedAudio = audio,
                    isProbingServers = true,
                    resolvedPlayback = null,
                    selectedSource = null,
                    presentationMode = PlayerPresentationMode.IFRAME_WITH_HUD,
                    capturedNativeCandidate = null,
                    useDirectIframeTouch = false,
                    savedPositionMs = preservedPos,
                    failoverNotice = null,
                    errorMessage = null,
                )
            }
            prepareAudioServers(
                episodeNumber = state.episodeNumber,
                audio = audio,
                embeds = embeds,
                bypassCache = false,
            )
        }
    }

    private fun overlaySessionFailures(entries: List<PreparedServerEntry>): List<PreparedServerEntry> {
        if (failedUrlsThisSession.isEmpty()) return entries
        return entries.map { entry ->
            if (entry.source.url in failedUrlsThisSession) {
                entry.copy(
                    healthState = ServerHealthState.UNHEALTHY,
                    healthScore = 0f,
                )
            } else {
                entry
            }
        }
    }

    private suspend fun prepareAudioServers(
        episodeNumber: Int,
        audio: AudioTrackType,
        embeds: List<VideoSource>,
        bypassCache: Boolean,
        attemptedTracks: Set<AudioTrackType> = setOf(audio),
    ) {
        val rawFinalList = repository.prepareServersParallel(
            slug = slug,
            episodeNumber = episodeNumber,
            audio = audio,
            sources = embeds,
            bypassCache = bypassCache,
            providerId = providerId,
            canonicalEpisodeUrl = canonicalEpisodeUrl(episodeNumber),
        ) { rawProgressive ->
            val progressive = overlaySessionFailures(rawProgressive)
            val waitedLongEnough = (safeMonotonicMs() - currentPrimaryWaitStartedMonoMs) >= PRIMARY_WAIT_TIMEOUT_MS
            val bestPlayable = pickBestPlayable(
                entries = progressive,
                preferredServer = preferredServerName,
                allowLastResortNow = waitedLongEnough,
            )

            var newlySelectedDirectUrl: String? = null
            var didSelect = false
            _uiState.update { st ->
                if (st.resolvedPlayback == null && bestPlayable != null) {
                    newlySelectedDirectUrl = (bestPlayable.playback as? ResolvedPlayback.DirectStream)?.streamUrl
                    didSelect = true
                    st.copy(
                        preparedServers = progressive,
                        selectedSource = bestPlayable.source,
                        resolvedPlayback = bestPlayable.playback,
                        presentationMode = defaultModeFor(bestPlayable.playback),
                    )
                } else {
                    st.copy(preparedServers = progressive)
                }
            }
            if (didSelect) {
                repository.setActivePlaybackUrl(newlySelectedDirectUrl)
                PlayerLogger.i(
                    "server_selected",
                    mapOf("episode" to episodeNumber, "server" to bestPlayable?.source?.server, "progressive" to true),
                )
            }
        }

        val finalList = overlaySessionFailures(rawFinalList)
        val current = _uiState.value
        if (current.resolvedPlayback == null) {
            val best = pickBestPlayable(
                entries = finalList,
                preferredServer = preferredServerName,
                allowLastResortNow = true,
            ) ?: ServerPriority.sortPreparedEntries(
                entries = finalList.filter { it.playback != null && it.source.url !in failedUrlsThisSession },
                preferredServer = preferredServerName,
            ).firstOrNull()
            if (best != null) {
                repository.setActivePlaybackUrl(
                    (best.playback as? ResolvedPlayback.DirectStream)?.streamUrl,
                )
                _uiState.update {
                    it.copy(
                        isProbingServers = false,
                        preparedServers = finalList,
                        selectedSource = best.source,
                        resolvedPlayback = best.playback,
                        presentationMode = defaultModeFor(best.playback),
                        errorMessage = null,
                    )
                }
                PlayerLogger.i(
                    "server_selected",
                    mapOf("episode" to episodeNumber, "server" to best.source.server, "progressive" to false),
                )
            } else {
                val altAudio = if (audio == AudioTrackType.SUB) AudioTrackType.DUB else AudioTrackType.SUB
                val altEmbeds = current.sources?.embedsFor(altAudio).orEmpty()
                if (altAudio !in attemptedTracks && altEmbeds.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            selectedAudio = altAudio,
                            failoverNotice = "Servidores ${audio.name} caídos; probando ${altAudio.name}…",
                        )
                    }
                    prepareAudioServers(
                        episodeNumber = episodeNumber,
                        audio = altAudio,
                        embeds = altEmbeds,
                        bypassCache = false,
                        attemptedTracks = attemptedTracks + altAudio,
                    )
                } else {
                    _uiState.update {
                        it.copy(
                            isProbingServers = false,
                            preparedServers = finalList,
                            errorMessage = "No hay servidores disponibles para este episodio.",
                        )
                    }
                }
            }
        } else {
            _uiState.update {
                it.copy(
                    isProbingServers = false,
                    preparedServers = finalList,
                )
            }
        }
    }

    private fun pickBestPlayable(
        entries: List<PreparedServerEntry>,
        preferredServer: String,
        allowLastResortNow: Boolean,
    ): PreparedServerEntry? {
        val candidates = entries.filter {
            it.isPlayable && it.source.url !in failedUrlsThisSession
        }
        if (candidates.isEmpty()) return null

        val primaryCandidates = candidates.filterNot { ServerPriority.isLastResortServer(it.source) }
        if (primaryCandidates.isNotEmpty()) {
            val bestPrimary = ServerPriority.sortPreparedEntries(primaryCandidates, preferredServer).first()
            val waitingHigherPrimary = !allowLastResortNow &&
                bestPrimary.healthState != ServerHealthState.READY &&
                ServerPriority.serverRank(bestPrimary.source) > 2 &&
                !bestPrimary.source.server.equals(preferredServer, ignoreCase = true) &&
                entries.any { entry ->
                    entry.healthState == ServerHealthState.PROBING &&
                        !ServerPriority.isLastResortServer(entry.source) &&
                        (entry.source.server.equals(preferredServer, ignoreCase = true) ||
                            ServerPriority.serverRank(entry.source) < ServerPriority.serverRank(bestPrimary.source))
                }
            return if (waitingHigherPrimary) null else bestPrimary
        }

        val primaryStillProbing = entries.any {
            !ServerPriority.isLastResortServer(it.source) && it.healthState == ServerHealthState.PROBING
        }
        if (!allowLastResortNow && primaryStillProbing) {
            return null
        }

        return ServerPriority.sortPreparedEntries(candidates, preferredServer).firstOrNull()
    }

    fun setPlaybackIntent(isPlaying: Boolean) {
        _uiState.update { it.copy(shouldAutoPlayOnLoad = isPlaying) }
    }

    fun selectPreparedServer(entry: PreparedServerEntry, currentPositionMs: Long = 0L) {
        val playback = entry.playback ?: return
        captureVerifyJob?.cancel()
        repository.cancelPendingVideoPreloads()
        failedUrlsThisSession.remove(entry.source.url)
        probedCapturedUrlsThisSession.clear()
        embedActiveAccumulatedMs = 0L
        activePlaybackAccumulatedMs = 0L
        repository.setActivePlaybackUrl(
            (playback as? ResolvedPlayback.DirectStream)?.streamUrl,
        )
        val preservedPos = resolvePreservedPosition(_uiState.value.episodeNumber, currentPositionMs)
        if (preservedPos > ProgressTracker.RESUME_GUARD_THRESHOLD_MS) {
            progressTracker.seedFromStorage(_uiState.value.episodeNumber, preservedPos)
        }
        _uiState.update {
            it.copy(
                selectedSource = entry.source,
                resolvedPlayback = playback,
                presentationMode = defaultModeFor(playback),
                capturedNativeCandidate = null,
                useDirectIframeTouch = false,
                savedPositionMs = preservedPos,
                failoverNotice = null,
                waitingForNetwork = false,
                errorMessage = null,
            )
        }
        PlayerLogger.i(
            "server_selected",
            mapOf("episode" to _uiState.value.episodeNumber, "server" to entry.source.server, "manual" to true),
        )
    }

    fun onPassiveStreamDetected(observed: WebEmbedStreamObserver.ObservedMediaRequest) {
        val state = _uiState.value
        val activeSource = state.selectedSource ?: return
        if (state.resolvedPlayback !is ResolvedPlayback.WebEmbed) return
        if (!NativeModeAllowlist.isAllowed(activeSource.url)) return
        if (observed.streamUrl in failedUrlsThisSession) return
        if (!probedCapturedUrlsThisSession.add(observed.streamUrl)) return

        val isMaster = observed.streamUrl.contains("master", ignoreCase = true)
        val existing = state.capturedNativeCandidate
        if (existing != null && existing.isMasterPlaylist && !isMaster) {
            // No reemplazar un master playlist ya verificado con una playlist de variante
            return
        }

        captureVerifyJob?.cancel()
        captureVerifyJob = viewModelScope.launch {
            val probe = repository.httpClient.probeUrl(
                url = observed.streamUrl,
                headers = observed.headers,
                useRangeHeader = true,
            )
            if (probe.isReachable) {
                val resolvedUrl = probe.finalUrl.ifBlank { observed.streamUrl }
                val latest = _uiState.value
                val latestCandidate = latest.capturedNativeCandidate
                val wouldDowngradeMaster = latestCandidate != null &&
                    latestCandidate.isMasterPlaylist && !isMaster
                if (latest.selectedSource?.url == activeSource.url &&
                    latest.resolvedPlayback is ResolvedPlayback.WebEmbed &&
                    !wouldDowngradeMaster
                ) {
                    val candidate = CapturedStreamCandidate(
                        streamUrl = resolvedUrl,
                        isHls = observed.isHls,
                        headers = observed.headers,
                        source = activeSource,
                        isMasterPlaylist = isMaster,
                    )
                    _uiState.update { it.copy(capturedNativeCandidate = candidate) }
                    PlayerLogger.d(
                        "stream_captured",
                        mapOf(
                            "url" to resolvedUrl,
                            "hls" to observed.isHls,
                            "master" to isMaster,
                            "headers" to PlayerLogger.redactHeaders(observed.headers),
                        ),
                    )
                }
            }
        }
    }

    fun switchToCapturedNative(currentPositionMs: Long) {
        val state = _uiState.value
        val candidate = state.capturedNativeCandidate ?: return
        repository.cancelPendingVideoPreloads()
        repository.setActivePlaybackUrl(candidate.streamUrl)
        val preservedPos = resolvePreservedPosition(state.episodeNumber, currentPositionMs)
        _uiState.update {
            it.copy(
                presentationMode = PlayerPresentationMode.NATIVE_WITH_HUD,
                savedPositionMs = preservedPos,
                useDirectIframeTouch = false,
                failoverNotice = "Modo nativo: los subtítulos del iframe pueden no estar disponibles",
            )
        }
    }

    fun returnToIframeMode(currentPositionMs: Long) {
        val state = _uiState.value
        if (state.resolvedPlayback !is ResolvedPlayback.WebEmbed) return
        repository.setActivePlaybackUrl(null)
        val preservedPos = resolvePreservedPosition(state.episodeNumber, currentPositionMs)
        _uiState.update {
            it.copy(
                presentationMode = PlayerPresentationMode.IFRAME_WITH_HUD,
                savedPositionMs = preservedPos,
            )
        }
    }

    fun toggleDirectIframeTouch() {
        _uiState.update { it.copy(useDirectIframeTouch = !it.useDirectIframeTouch) }
    }

    fun onActivePlaybackFailed(
        reason: String,
        statusCode: Int = 404,
        currentPositionMs: Long = 0L,
        expectedSourceUrl: String? = null,
        penalizeServer: Boolean = true,
    ) {
        val state = _uiState.value
        if (expectedSourceUrl != null && state.selectedSource?.url != expectedSourceUrl) {
            return
        }
        PlayerLogger.w(
            "playback_error",
            mapOf(
                "episode" to state.episodeNumber,
                "server" to state.selectedSource?.server,
                "status" to statusCode,
                "penalize" to penalizeServer,
                "reason" to reason,
            ),
        )
        val preservedPos = resolvePreservedPosition(state.episodeNumber, currentPositionMs)
        val activeCandidate = state.capturedNativeCandidate
        if (state.presentationMode == PlayerPresentationMode.NATIVE_WITH_HUD &&
            state.resolvedPlayback is ResolvedPlayback.WebEmbed &&
            activeCandidate != null
        ) {
            failedUrlsThisSession.add(activeCandidate.streamUrl)
            repository.setActivePlaybackUrl(null)
            _uiState.update {
                it.copy(
                    presentationMode = PlayerPresentationMode.IFRAME_WITH_HUD,
                    capturedNativeCandidate = null,
                    savedPositionMs = preservedPos,
                    failoverNotice = "Flujo nativo falló → continuando en Iframe",
                    errorMessage = null,
                )
            }
            return
        }

        if (state.presentationMode == PlayerPresentationMode.IFRAME_WITH_HUD &&
            state.resolvedPlayback is ResolvedPlayback.WebEmbed &&
            activeCandidate != null &&
            activeCandidate.streamUrl !in failedUrlsThisSession
        ) {
            repository.cancelPendingVideoPreloads()
            repository.setActivePlaybackUrl(activeCandidate.streamUrl)
            _uiState.update {
                it.copy(
                    presentationMode = PlayerPresentationMode.NATIVE_WITH_HUD,
                    savedPositionMs = preservedPos,
                    useDirectIframeTouch = false,
                    failoverNotice = "Iframe sin respuesta → cambiado a Reproductor Nativo",
                    errorMessage = null,
                )
            }
            return
        }

        val failed = state.selectedSource ?: return
        if (penalizeServer) {
            failedUrlsThisSession.add(failed.url)
        }

        val invalidateInCache = penalizeServer && (statusCode == 404 || statusCode == 410)
        val isSoftTimeout = !penalizeServer || (statusCode == 408 && !invalidateInCache)
        val updatedList = state.preparedServers.map { entry ->
            if (entry.source.url == failed.url) {
                if (isSoftTimeout) {
                    val keptState = if (entry.playback is ResolvedPlayback.DirectStream) {
                        ServerHealthState.READY
                    } else {
                        ServerHealthState.EMBED_READY
                    }
                    entry.copy(
                        healthState = if (entry.playback != null) keptState else ServerHealthState.UNHEALTHY,
                        statusCode = statusCode.takeIf { it > 0 },
                        healthScore = if (penalizeServer) {
                            (entry.healthScore * 0.6f).coerceAtLeast(0.15f)
                        } else {
                            entry.healthScore
                        },
                        diagnosticNote = if (penalizeServer) "Lento / tiempo agotado ($reason)" else reason,
                    )
                } else {
                    entry.copy(
                        playback = null,
                        healthState = ServerHealthState.UNHEALTHY,
                        statusCode = statusCode.takeIf { it > 0 },
                        healthScore = 0f,
                        diagnosticNote = reason,
                    )
                }
            } else {
                entry
            }
        }

        val nextHealthy = pickBestPlayable(
            entries = updatedList,
            preferredServer = preferredServerName,
            allowLastResortNow = true,
        )
        if (nextHealthy != null) {
            repository.cancelPendingVideoPreloads()
            probedCapturedUrlsThisSession.clear()
            repository.setActivePlaybackUrl(
                (nextHealthy.playback as? ResolvedPlayback.DirectStream)?.streamUrl,
            )
            embedActiveAccumulatedMs = 0L
            activePlaybackAccumulatedMs = 0L
            _uiState.update {
                it.copy(
                    preparedServers = updatedList,
                    selectedSource = nextHealthy.source,
                    resolvedPlayback = nextHealthy.playback,
                    presentationMode = defaultModeFor(nextHealthy.playback),
                    capturedNativeCandidate = null,
                    useDirectIframeTouch = false,
                    savedPositionMs = preservedPos,
                    failoverNotice = "${failed.server} falló → cambiado a ${nextHealthy.source.server}",
                    errorMessage = null,
                )
            }
            PlayerLogger.i(
                "failover",
                mapOf("from" to failed.server, "to" to nextHealthy.source.server, "status" to statusCode),
            )
        } else {
            repository.setActivePlaybackUrl(null)
            _uiState.update {
                it.copy(
                    preparedServers = updatedList,
                    resolvedPlayback = null,
                    capturedNativeCandidate = null,
                    savedPositionMs = preservedPos,
                    failoverNotice = null,
                    errorMessage = "Los servidores disponibles para este episodio fallaron ($reason).",
                )
            }
        }

        if (penalizeServer) {
            viewModelScope.launch {
                repository.reportServerFailure(
                    slug = slug,
                    episodeNumber = state.episodeNumber,
                    audio = state.selectedAudio,
                    source = failed,
                    statusCode = statusCode,
                    reason = reason,
                    invalidatePlaybackInCache = invalidateInCache,
                    providerId = providerId,
                    canonicalEpisodeUrl = canonicalEpisodeUrl(state.episodeNumber),
                )
            }
        }
    }

    private fun defaultModeFor(playback: ResolvedPlayback?): PlayerPresentationMode =
        if (playback is ResolvedPlayback.DirectStream) {
            PlayerPresentationMode.NATIVE_WITH_HUD
        } else {
            PlayerPresentationMode.IFRAME_WITH_HUD
        }

    fun onPlaybackStarted(source: VideoSource) {
        val currentEp = _uiState.value.episodeNumber
        // Stop remaining server probes immediately once a server is actively playing.
        repository.cancelPendingServerProbes(
            activeSlug = slug,
            activeEpisodeNumber = currentEp,
            cancelActiveEpisodeRemaining = true,
        )
        viewModelScope.launch {
            repository.reportServerSuccess(source)
        }
    }

    private fun maybePrewarmAlternateAudio() {
        val state = _uiState.value
        val currentEp = state.episodeNumber
        val currentAudio = state.selectedAudio
        if (prewarmedAlternateAudioForEpisode == currentEp) return
        val altAudio = if (currentAudio == AudioTrackType.SUB) AudioTrackType.DUB else AudioTrackType.SUB
        if (state.sources?.embedsFor(altAudio)?.isNotEmpty() == true) {
            prewarmedAlternateAudioForEpisode = currentEp
            viewModelScope.launch {
                repository.prewarmAlternateAudioSilently(
                    slug,
                    currentEp,
                    currentAudio,
                    providerId,
                    canonicalEpisodeUrl(currentEp),
                )
            }
        }
    }

    fun dismissFailoverNotice() {
        _uiState.update { it.copy(failoverNotice = null) }
    }

    fun checkPrewarmNextEpisode(positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val state = _uiState.value
        val nextEp = AutoNextController.findNextEpisodeNumber(state.episodes, state.episodeNumber) ?: return
        if (prewarmedNextEpisode == nextEp) return
        if (positionMs >= (durationMs * 0.75f)) {
            triggerPrewarmNextEpisode(nextEp)
        }
    }

    fun onEmbedActiveTick(deltaMs: Long, playbackSpeed: Float = 1.0f) {
        onActivePlaybackTick(deltaMs, playbackSpeed)
        if (deltaMs in 1L..10_000L) {
            embedActiveAccumulatedMs += deltaMs
            if (embedActiveAccumulatedMs >= 180_000L) {
                val state = _uiState.value
                val nextEp = AutoNextController.findNextEpisodeNumber(state.episodes, state.episodeNumber) ?: return
                if (prewarmedNextEpisode != nextEp) {
                    triggerPrewarmNextEpisode(nextEp)
                }
            }
        }
    }

    private fun triggerPrewarmNextEpisode(nextEp: Int) {
        prewarmedNextEpisode = nextEp
        val audio = _uiState.value.selectedAudio
        viewModelScope.launch {
            repository.prewarmNextEpisodeSilently(
                slug,
                nextEp,
                audio,
                providerId,
                canonicalEpisodeUrl(nextEp),
            )
        }
    }

    fun onActivePlaybackTick(deltaMs: Long, playbackSpeed: Float) {
        if (deltaMs <= 0L || deltaMs > 10_000L) return
        activePlaybackAccumulatedMs += deltaMs
        if (activePlaybackAccumulatedMs >= 90_000L) {
            maybePrewarmAlternateAudio()
        }
        val currentEp = _uiState.value.episodeNumber
        if (sessionTracker.recordTickNeedsFlush(currentEp, deltaMs, playbackSpeed)) {
            viewModelScope.launch {
                sessionTracker.drainPendingFlush()
            }
        }
    }

    fun flushTelemetry(resetSegment: Boolean = false) {
        viewModelScope.launch {
            sessionTracker.flush(resetSegment)
        }
    }

    private fun resolvePreservedPosition(episodeNumber: Int, reportedPositionMs: Long): Long =
        progressTracker.resolvePreservedPosition(
            episodeNumber = episodeNumber,
            reportedPositionMs = reportedPositionMs,
            fallbackStatePositionMs = _uiState.value.savedPositionMs,
        )

    fun onLivePositionChanged(
        positionMs: Long,
        durationMs: Long = 0L,
        episodeNumber: Int = _uiState.value.episodeNumber,
        isEmbedMode: Boolean = false,
    ) {
        progressTracker.recordLivePosition(
            episodeNumber = episodeNumber,
            positionMs = positionMs,
            durationMs = durationMs,
            isEmbedMode = isEmbedMode,
        )
    }

    fun onExplicitSeek(
        positionMs: Long,
        durationMs: Long = 0L,
        episodeNumber: Int = _uiState.value.episodeNumber,
    ) {
        val clamped = progressTracker.recordExplicitSeek(
            episodeNumber = episodeNumber,
            positionMs = positionMs,
            durationMs = durationMs,
        )
        _uiState.update { st ->
            if (st.episodeNumber == episodeNumber) st.copy(savedPositionMs = clamped) else st
        }
        persistProgress(
            positionMs = clamped,
            durationMs = durationMs,
            allowResetToStart = true,
            episodeNumber = episodeNumber,
            isEmbedMode = false,
        )
    }

    fun persistProgress(
        positionMs: Long,
        durationMs: Long,
        allowResetToStart: Boolean = false,
        episodeNumber: Int = _uiState.value.episodeNumber,
        isEmbedMode: Boolean = false,
    ) {
        val safePos = positionMs.coerceAtLeast(0L)
        if (!progressTracker.canPersist(episodeNumber, safePos, durationMs, allowResetToStart, isEmbedMode)) {
            return
        }
        val effectiveDur = if (durationMs > 0L) durationMs else progressTracker.getDurationMs(episodeNumber)
        if (!allowResetToStart) {
            progressTracker.recordLivePosition(episodeNumber, safePos, effectiveDur, isEmbedMode)
        }
        repository.saveWatchProgressAsync(
            slug = sourceKey,
            animeTitle = resolvedAnimeTitle,
            posterUrl = resolvedPosterUrl,
            categoryId = resolvedCategoryId,
            episodeNumber = episodeNumber,
            positionMs = safePos,
            durationMs = effectiveDur,
        )
    }

    override fun onCleared() {
        repository.setPlaybackSessionActive(false)
        repository.setActivePlaybackUrl(null)
        repository.cancelPendingVideoPreloads()
        val ep = _uiState.value.episodeNumber
        val lastPos = progressTracker.getPositionMs(ep).takeIf { it > 0L } ?: _uiState.value.savedPositionMs
        val lastDur = progressTracker.getDurationMs(ep)
        if (lastPos > 1_000L && !progressTracker.isResumePending(ep)) {
            repository.saveWatchProgressAsync(
                slug = sourceKey,
                animeTitle = resolvedAnimeTitle,
                posterUrl = resolvedPosterUrl,
                categoryId = resolvedCategoryId,
                episodeNumber = ep,
                positionMs = lastPos,
                durationMs = lastDur,
            )
        }
        sessionTracker.capturePendingOnClear()?.let { write ->
            repository.flushPlaybackSessionAsync(
                existingSessionId = write.existingSessionId,
                slug = sourceKey,
                animeTitle = resolvedAnimeTitle,
                posterUrl = resolvedPosterUrl,
                categoryId = resolvedCategoryId,
                episodeNumber = write.episode,
                startedAtMs = write.startedAtMs,
                endedAtMs = write.endedAtMs,
                watchedDurationMs = write.watchedDurationMs,
                playbackSpeed = write.playbackSpeed,
                syncToCloud = true,
            )
        }
        super.onCleared()
    }

    companion object {
        private const val STATE_KEY_EPISODE = "active_episode"
        private const val PRIMARY_WAIT_TIMEOUT_MS = 3_500L

        private fun safeMonotonicMs(): Long =
            runCatching { SystemClock.elapsedRealtime() }.getOrDefault(System.currentTimeMillis())

        fun factory(
            slug: String,
            episodeNumber: Int,
            previewTitle: String?,
            previewPosterUrl: String?,
            initialCategoryId: Int,
            repository: AnimeRepository,
            providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
            canonicalAnimeUrl: String? = null,
            canonicalEpisodeUrl: String? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PlayerViewModel(
                    slug = slug,
                    initialEpisode = episodeNumber,
                    previewTitle = previewTitle,
                    previewPosterUrl = previewPosterUrl,
                    initialCategoryId = initialCategoryId,
                    repository = repository,
                    providerId = providerId,
                    canonicalAnimeUrl = canonicalAnimeUrl,
                    initialCanonicalEpisodeUrl = canonicalEpisodeUrl,
                ) as T
            }
        }
    }
}
