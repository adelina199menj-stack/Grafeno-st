package com.example.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.concurrency.AppDispatchers
import com.example.data.local.PlaybackSessionEntity
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.WatchHistoryEntity
import com.example.data.remote.firebase.AdminControlRepository
import com.example.data.remote.firebase.AdminExtendedRepository
import com.example.data.remote.firebase.CommunityLoadState
import com.example.data.remote.firebase.CommunityProfileRepository
import com.example.data.remote.firebase.HandleAlreadyTakenException
import com.example.data.remote.firebase.economy.EconomyLedgerRepository
import com.example.data.repository.AnimeRepository
import com.example.domain.model.economy.EconomyLeaderboardEntry
import com.example.domain.model.economy.EconomyWalletExt
import com.example.domain.model.AdminAccessState
import com.example.domain.model.BannerAudioConfig
import com.example.domain.model.BannerGradientConfig
import com.example.domain.model.CodeRedemption
import com.example.domain.model.CosmeticPlacementConfig
import com.example.domain.model.EconomyConfig
import com.example.domain.model.GenreAffinityCalculator
import com.example.domain.model.GiftBannerAck
import com.example.domain.model.GlobalEventAnnouncement
import com.example.domain.model.HandleValidator
import com.example.domain.model.MediaSourceType
import com.example.domain.model.ModularEffectConfig
import com.example.domain.model.ModularFrameConfig
import com.example.domain.model.PinnedFavoriteAnime
import com.example.domain.model.PointClaimsState
import com.example.domain.model.PointsEconomySummary
import com.example.domain.model.ProfileArtworkCatalog
import com.example.domain.model.PublicLibraryItem
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StarterCosmeticsCatalog
import com.example.domain.model.StoreCatalogConfig
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.StoreWalletState
import com.example.domain.model.UserAdminGrant
import com.example.domain.model.UserBanRecord
import com.example.domain.model.WatchStats
import com.example.domain.model.WatchStatus
import com.example.domain.model.normalizeHexColor
import com.example.ui.components.AppNotificationHub
import com.example.ui.components.NotificationSeverity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface ProfileSyncStatus {
    data object Idle : ProfileSyncStatus
    data object Syncing : ProfileSyncStatus
    data class Synced(val atMs: Long) : ProfileSyncStatus
    data class Error(val message: String) : ProfileSyncStatus
}

sealed interface HandleCheckState {
    data object Idle : HandleCheckState
    data object Checking : HandleCheckState
    data class Available(val handle: String) : HandleCheckState
    data class Taken(val handle: String, val suggestions: List<String>) : HandleCheckState
    data class Invalid(val message: String) : HandleCheckState
}

class ProfileViewModel(
    private val animeRepository: AnimeRepository,
    private val preferences: UserPreferencesRepository,
    private val communityRepo: CommunityProfileRepository?,
    private val adminRepo: AdminControlRepository?,
    private val adminExtRepo: AdminExtendedRepository?,
    private val notificationHub: AppNotificationHub,
    val currentUserId: String,
    private val economyLedgerRepo: EconomyLedgerRepository? = null,
) : ViewModel() {

    val isGuest: Boolean get() = currentUserId == "guest" || currentUserId.isBlank()

    val adminAccess: StateFlow<AdminAccessState> =
        if (isGuest || adminRepo == null) {
            flowOf(AdminAccessState())
        } else {
            adminRepo.observeOwnAdminAccessState(currentUserId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdminAccessState())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _remoteSearchResults = MutableStateFlow<List<PublicUserProfile>?>(null)
    private var searchJob: Job? = null

    private val _handleCheckState = MutableStateFlow<HandleCheckState>(HandleCheckState.Idle)
    val handleCheckState: StateFlow<HandleCheckState> = _handleCheckState.asStateFlow()
    private var handleCheckJob: Job? = null

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _isStoreBusy = MutableStateFlow(false)
    val isStoreBusy: StateFlow<Boolean> = _isStoreBusy.asStateFlow()

    private val _profileSyncStatus = MutableStateFlow<ProfileSyncStatus>(ProfileSyncStatus.Idle)
    val profileSyncStatus: StateFlow<ProfileSyncStatus> = _profileSyncStatus.asStateFlow()

    private val profileWriteMutex = Mutex()
    private var lastFailedProfileDraft: PublicUserProfile? = null

    val ownSavedAnime: StateFlow<List<SavedAnimeEntity>> = animeRepository.savedAnimeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchStats: StateFlow<WatchStats> = animeRepository.watchStatsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WatchStats())

    /** Null until DataStore emits the persisted value so audio never plays briefly when saved as muted. */
    val isBannerAudioMuted: StateFlow<Boolean?> = preferences.profileBannerAudioMutedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun toggleBannerAudioMuted() {
        viewModelScope.launch {
            preferences.toggleProfileBannerAudioMuted()
        }
    }

    private val remoteOwnProfileFlow: Flow<CommunityLoadState<PublicUserProfile?>> =
        if (isGuest || communityRepo == null) {
            flowOf(CommunityLoadState.Success(null))
        } else {
            communityRepo.observePublicProfile(currentUserId)
        }

    private val remoteWalletFlow: Flow<CommunityLoadState<StoreWalletState?>> =
        if (isGuest || communityRepo == null) {
            flowOf(CommunityLoadState.Success(null))
        } else {
            communityRepo.observeStoreWallet(currentUserId)
        }

    private val remotePointClaimsFlow: Flow<CommunityLoadState<PointClaimsState?>> =
        if (isGuest || communityRepo == null) {
            flowOf(CommunityLoadState.Success(null))
        } else {
            communityRepo.observePointClaims(currentUserId)
        }

    val economyConfig: StateFlow<EconomyConfig> = animeRepository.activeEconomyConfigFlow

    val ownWalletExt: StateFlow<EconomyWalletExt> =
        if (isGuest || economyLedgerRepo == null) {
            flowOf(EconomyWalletExt(userId = currentUserId))
        } else {
            economyLedgerRepo.observeWalletExt(currentUserId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EconomyWalletExt(userId = currentUserId))

    val ownEconomyStats: StateFlow<EconomyLeaderboardEntry?> =
        if (isGuest || economyLedgerRepo == null) {
            flowOf<EconomyLeaderboardEntry?>(null)
        } else {
            economyLedgerRepo.observeUserLeaderboard(currentUserId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun observeUserEconomyStats(userId: String): Flow<EconomyLeaderboardEntry?> =
        if (userId.isBlank() || userId == "guest" || economyLedgerRepo == null) {
            flowOf(null)
        } else {
            economyLedgerRepo.observeUserLeaderboard(userId)
        }

    val ownAdminGrant: StateFlow<UserAdminGrant?> =
        if (isGuest || adminRepo == null) {
            flowOf<UserAdminGrant?>(null)
        } else {
            adminRepo.observeOwnAdminGrant(currentUserId)
                .map { (it as? CommunityLoadState.Success)?.data }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _optimisticGiftBannerAck = MutableStateFlow<GiftBannerAck?>(null)

    val pendingGiftBannerGrant: StateFlow<UserAdminGrant?> =
        if (isGuest) {
            MutableStateFlow<UserAdminGrant?>(null).asStateFlow()
        } else {
            combine(
                ownAdminGrant,
                preferences.giftBannerAckFlowFor(currentUserId),
                _optimisticGiftBannerAck,
            ) { grant, persistedAck, optimisticAck ->
                if (grant == null || !grant.hasGiftReward) {
                    null
                } else {
                    val effectiveAck = when {
                        persistedAck == null -> optimisticAck
                        optimisticAck == null -> persistedAck
                        else -> GiftBannerAck(
                            bonusPoints = maxOf(persistedAck.bonusPoints, optimisticAck.bonusPoints),
                            giftedItemIds = persistedAck.giftedItemIds + optimisticAck.giftedItemIds,
                        )
                    }
                    grant.takeIf { it.shouldShowGiftBanner(effectiveAck) }
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
        }

    fun dismissGiftBanner(grant: UserAdminGrant) {
        if (isGuest) return
        val ack = grant.toGiftBannerAck()
        val prev = _optimisticGiftBannerAck.value
        val merged = if (prev == null) {
            ack
        } else {
            GiftBannerAck(
                bonusPoints = maxOf(prev.bonusPoints, ack.bonusPoints),
                giftedItemIds = prev.giftedItemIds + ack.giftedItemIds,
            )
        }
        _optimisticGiftBannerAck.value = merged
        viewModelScope.launch {
            preferences.saveGiftBannerAckFor(currentUserId, merged)
        }
    }

    val ownBanRecord: StateFlow<UserBanRecord?> =
        if (isGuest || adminRepo == null) {
            flowOf<UserBanRecord?>(null)
        } else {
            adminRepo.observeOwnBanRecord(currentUserId)
                .map { (it as? CommunityLoadState.Success)?.data }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val ownRedemptions: StateFlow<List<CodeRedemption>> =
        if (isGuest || adminExtRepo == null) {
            flowOf(emptyList())
        } else {
            adminExtRepo.observeOwnRedemptions(currentUserId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeGlobalEvents: StateFlow<List<GlobalEventAnnouncement>> =
        (adminRepo?.observeGlobalEvents(limitCount = 30L) ?: flowOf(CommunityLoadState.Success(emptyList())))
            .map { state ->
                val list = (state as? CommunityLoadState.Success)?.data.orEmpty()
                list.filter {
                    it.isVisibleToUser(
                        isSignedIn = !isGuest,
                        location = null,
                        installedVersionName = com.example.BuildConfig.VERSION_NAME,
                        installedVersionCode = com.example.BuildConfig.VERSION_CODE,
                    )
                }.sortedWith(
                    compareByDescending<GlobalEventAnnouncement> {
                        it.eventType == com.example.domain.model.EventType.UPDATE
                    }
                        .thenByDescending { it.priority }
                        .thenByDescending { it.pinned }
                        .thenByDescending { it.updatedAtMs },
                )
            }
            .flowOn(AppDispatchers.compute)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val catalogConfigFlow: StateFlow<StoreCatalogConfig> =
        (adminRepo?.observeStoreCatalogConfig() ?: flowOf(CommunityLoadState.Success(StoreCatalogConfig())))
            .map { (it as? CommunityLoadState.Success)?.data ?: StoreCatalogConfig() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StoreCatalogConfig())

    private data class DerivedActivitySnapshot(
        val stats: WatchStats,
        val saved: List<SavedAnimeEntity>,
        val history: List<WatchHistoryEntity>,
        val sessions: List<PlaybackSessionEntity>,
        val genresMap: Map<String, List<String>>,
    )

    private val derivedActivityFlow: Flow<DerivedActivitySnapshot> = combine(
        animeRepository.watchStatsFlow,
        animeRepository.savedAnimeFlow,
        animeRepository.watchHistoryFlow,
        animeRepository.playbackSessionsFlow,
        preferences.savedGenresMapFlow,
    ) { stats, saved, history, sessions, genresMap ->
        DerivedActivitySnapshot(
            stats = stats,
            saved = saved,
            history = history,
            sessions = sessions,
            genresMap = genresMap,
        )
    }

    private val attemptedGenreBackfillSlugs = mutableSetOf<String>()
    private var lastSyncedGenreSignature: String? = null

    init {
        viewModelScope.launch {
            animeRepository.ensureClaimsBootstrappedForLegacyUser(currentUserId)
        }
        viewModelScope.launch {
            // Backfill missing real genres for saved titles so affinity reflects actual genres
            delay(800L)
            val saved = animeRepository.savedAnimeFlow.first()
            val genresMap = preferences.savedGenresMapFlow.first()
            val missing = saved
                .map { it.slug }
                .filter { slug ->
                    slug.isNotBlank() &&
                        slug !in attemptedGenreBackfillSlugs &&
                        GenreAffinityCalculator.normalizeGenres(genresMap[slug].orEmpty()).isEmpty()
                }
                .distinct()
                .take(8)
            for (slug in missing) {
                attemptedGenreBackfillSlugs.add(slug)
                runCatching {
                    val detail = animeRepository.fetchAnimeDetail(slug, bypassCache = false)
                    val clean = GenreAffinityCalculator.normalizeGenres(detail.genres)
                    if (clean.isNotEmpty()) {
                        preferences.saveAnimeGenres(detail.slug, clean)
                        if (detail.slug != slug) {
                            preferences.saveAnimeGenres(slug, clean)
                        }
                    }
                }
                delay(200L)
            }
        }
        if (!isGuest) {
            viewModelScope.launch {
                combine(
                    remoteOwnProfileFlow,
                    derivedActivityFlow,
                ) { remoteState, snapshot ->
                    val remote = (remoteState as? CommunityLoadState.Success)?.data ?: return@combine null
                    val computed = GenreAffinityCalculator.computeAffinity(
                        saved = snapshot.saved,
                        history = snapshot.history,
                        genresMap = snapshot.genresMap,
                        pinnedSlugs = remote.pinnedFavorites.map { it.slug }.toSet(),
                    )
                    val sanitizedRemote = GenreAffinityCalculator.sanitizeGenreStats(remote.genreStats)
                    val target = computed.ifEmpty { sanitizedRemote }
                    if (!GenreAffinityCalculator.hasMeaningfulDifference(remote.genreStats, target)) {
                        return@combine null
                    }
                    target
                }.collect { targetGenres ->
                    if (targetGenres == null) return@collect
                    val signature = targetGenres.joinToString("|") { "${it.genre}:${it.count}:${it.percentage}" }
                    if (signature == lastSyncedGenreSignature) return@collect
                    lastSyncedGenreSignature = signature
                    val payload = mapOf<String, Any>(
                        "genreStats" to targetGenres.take(6).map { entry ->
                            mapOf(
                                "genre" to entry.genre.take(32),
                                "count" to entry.count.coerceAtLeast(0),
                                "percentage" to entry.percentage.coerceIn(0, 100),
                            )
                        },
                        "updatedAtMs" to System.currentTimeMillis(),
                    )
                    communityRepo?.updatePublicProfileFields(currentUserId, payload)
                }
            }
        }
    }

    val ownProfile: StateFlow<PublicUserProfile> = combine(
        preferences.localProfileFlowFor(currentUserId),
        remoteOwnProfileFlow,
        derivedActivityFlow,
    ) { local, remoteState, snapshot ->
        val remote = (remoteState as? CommunityLoadState.Success)?.data
        val base = when {
            remote == null -> local
            local.updatedAtMs > remote.updatedAtMs -> local
            else -> remote
        }
        val mergedAdminIdentity = when {
            remote != null && (remote.adminIdentity.enabled || remote.adminIdentity.isAdminIdentity) -> remote.adminIdentity
            else -> local.adminIdentity
        }
        val normalizedHandle = HandleValidator.normalize(base.handleLower.ifBlank { base.handle })
        val cleanName = when {
            normalizedHandle.isNotBlank() -> normalizedHandle
            base.username.isNotBlank() && base.username != "Explorador" -> base.username
            !isGuest -> runCatching { Firebase.auth.currentUser?.displayName?.trim()?.takeIf { it.isNotEmpty() } }.getOrNull() ?: "Explorador"
            else -> "Explorador"
        }
        val computedGenres = GenreAffinityCalculator.computeAffinity(
            saved = snapshot.saved,
            history = snapshot.history,
            genresMap = snapshot.genresMap,
            pinnedSlugs = base.pinnedFavorites.map { it.slug }.toSet(),
        ).ifEmpty {
            GenreAffinityCalculator.sanitizeGenreStats(base.genreStats)
        }
        val latestWatch = snapshot.history.maxByOrNull { it.watchedAt }
        val latestSaved = snapshot.saved.maxByOrNull { it.updatedAt }
        val recentTitle = when {
            latestWatch != null -> latestWatch.animeTitle
            latestSaved != null -> latestSaved.title
            else -> base.recentActivityTitle
        }
        val recentDetail = when {
            latestWatch != null -> "Visto episodio ${latestWatch.episodeNumber}"
            latestSaved != null -> "En ${WatchStatus.fromName(latestSaved.watchStatus).label}"
            else -> base.recentActivityDetail
        }
        val totalWatchMin = (snapshot.stats.totalWatchedMs / 60_000L).toInt()
            .coerceAtLeast(base.totalWatchMinutes)

        base.copy(
            userId = if (isGuest) "guest" else currentUserId,
            username = cleanName.ifBlank { "Explorador" },
            usernameLower = cleanName.ifBlank { "Explorador" }.lowercase(),
            badges = base.badges.filter { it.isNotBlank() && !it.equals("Otaku", ignoreCase = true) }.take(4),
            genreStats = computedGenres,
            recentActivityTitle = recentTitle,
            recentActivityDetail = recentDetail,
            totalWatchMinutes = totalWatchMin,
            savedCount = snapshot.stats.savedTitlesCount,
            watchingCount = snapshot.stats.watchingCount,
            completedCount = snapshot.stats.completedTitlesCount,
            watchedEpisodesCount = snapshot.stats.watchedEpisodesCount,
            adminIdentity = mergedAdminIdentity,
        )
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PublicUserProfile())

    val walletState: StateFlow<StoreWalletState> = combine(
        preferences.localStoreWalletFlowFor(currentUserId),
        remoteWalletFlow,
        ownAdminGrant,
        catalogConfigFlow,
    ) { local, remoteState, grant, cfg ->
        val remote = (remoteState as? CommunityLoadState.Success)?.data
        val activeFreeStarters = StarterCosmeticsCatalog.storeStarterItems
            .filter { it.isFreeStarter && it.itemId !in cfg.deletedItemIds }
            .map { it.itemId }
            .toSet()
        val mergedOwned = (
            local.ownedItemIds +
                remote?.ownedItemIds.orEmpty() +
                grant?.giftedItemIds.orEmpty() +
                activeFreeStarters
            ).toSet()
        val maxSpent = maxOf(local.spentPoints, remote?.spentPoints ?: 0)
        StoreWalletState(
            ownedItemIds = mergedOwned,
            spentPoints = maxSpent,
            updatedAtMs = maxOf(local.updatedAtMs, remote?.updatedAtMs ?: 0L, grant?.updatedAtMs ?: 0L),
        )
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            StoreWalletState(ownedItemIds = starterFreeIds()),
        )

    val pointClaimsState: StateFlow<PointClaimsState> = combine(
        preferences.pointClaimsFlowFor(currentUserId),
        remotePointClaimsFlow,
    ) { local, remoteState ->
        val remote = (remoteState as? CommunityLoadState.Success)?.data
        if (remote == null) {
            local
        } else {
            val latestDailyKey = listOf(local.dailyDateKey, remote.dailyDateKey)
                .filter { it.isNotBlank() }
                .maxOrNull().orEmpty()
            val dailyPts = if (latestDailyKey.isNotEmpty()) {
                maxOf(
                    if (local.dailyDateKey == latestDailyKey) local.dailyEarnedPoints else 0,
                    if (remote.dailyDateKey == latestDailyKey) remote.dailyEarnedPoints else 0,
                )
            } else {
                0
            }
            PointClaimsState(
                claimedEpisodeKeys = local.claimedEpisodeKeys + remote.claimedEpisodeKeys,
                claimedCompletedSlugs = local.claimedCompletedSlugs + remote.claimedCompletedSlugs,
                claimedSavedSlugs = local.claimedSavedSlugs + remote.claimedSavedSlugs,
                dailyDateKey = latestDailyKey,
                dailyEarnedPoints = dailyPts,
                lifetimeEarnedPoints = maxOf(local.lifetimeEarnedPoints, remote.lifetimeEarnedPoints),
                updatedAtMs = maxOf(local.updatedAtMs, remote.updatedAtMs),
            )
        }
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PointClaimsState())

    val economySummary: StateFlow<PointsEconomySummary> = combine(
        pointClaimsState,
        economyConfig,
        walletState,
        ownAdminGrant,
        ownRedemptions,
    ) { claims, eco, wallet, grant, redemptions ->
        PointsEconomySummary.fromClaimsAndEconomy(
            claims = claims,
            economy = eco,
            bonusPoints = grant?.bonusPoints ?: 0,
            spentPoints = wallet.spentPoints,
            redeemedBonusPoints = redemptions.sumOf { it.bonusPoints },
            penaltyPoints = grant?.penaltyPoints ?: 0,
        )
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PointsEconomySummary())

    val allCatalogItems: StateFlow<List<StoreCosmeticItem>> = combine(
        communityRepo?.observeStoreCosmetics(limitCount = 150L)
            ?: flowOf(CommunityLoadState.Success(emptyList())),
        catalogConfigFlow,
    ) { remoteState, cfg ->
        val deletedIds = cfg.deletedItemIds
        val remoteItems = (remoteState as? CommunityLoadState.Success)?.data.orEmpty()
            .filterNot { it.itemId in deletedIds }
        val remoteIds = remoteItems.map { it.itemId }.toSet()
        val starters = StarterCosmeticsCatalog.storeStarterItems
            .filterNot { it.itemId in remoteIds || it.itemId in deletedIds }
        (remoteItems + starters).filter { it.category != StoreCategory.EFFECT }
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            StarterCosmeticsCatalog.storeStarterItems.filter { it.category != StoreCategory.EFFECT },
        )

    val storeCatalog: StateFlow<List<StoreCosmeticItem>> = allCatalogItems
        .map { items -> items.filter { it.active } }
        .flowOn(AppDispatchers.compute)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            StarterCosmeticsCatalog.storeStarterItems.filter { it.active && it.category != StoreCategory.EFFECT },
        )

    val communityUsersState: StateFlow<CommunityLoadState<List<PublicUserProfile>>> =
        combine(
            communityRepo?.observePublicProfiles()
                ?: flowOf(CommunityLoadState.Success(emptyList())),
            _searchQuery,
            _remoteSearchResults,
        ) { loadState, query, remoteSearch ->
            val trimmed = query.trim()
            val handleNeedle = HandleValidator.normalize(trimmed)
            when (loadState) {
                is CommunityLoadState.Loading -> CommunityLoadState.Loading
                is CommunityLoadState.Error -> loadState
                is CommunityLoadState.Success -> {
                    val filtered = if (trimmed.isEmpty()) {
                        loadState.data
                    } else {
                        val combined = (loadState.data + remoteSearch.orEmpty())
                            .distinctBy { it.userId }
                        combined.filter { user ->
                            user.username.contains(trimmed, ignoreCase = true) ||
                                (handleNeedle.isNotEmpty() && user.handleLower.contains(handleNeedle, ignoreCase = true)) ||
                                user.formattedHandle.contains(trimmed, ignoreCase = true) ||
                                user.bio.contains(trimmed, ignoreCase = true) ||
                                user.currentStatus.contains(trimmed, ignoreCase = true) ||
                                user.badges.any { it.contains(trimmed, ignoreCase = true) }
                        }
                    }
                    CommunityLoadState.Success(filtered)
                }
            }
        }
            .flowOn(AppDispatchers.compute)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CommunityLoadState.Loading)

    private fun postNotice(
        message: String,
        severity: NotificationSeverity = NotificationSeverity.INFO,
        dedupKey: String? = null,
    ) {
        viewModelScope.launch {
            notificationHub.post(
                message = message,
                severity = severity,
                dedupKey = dedupKey,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _remoteSearchResults.value = null
            return
        }
        searchJob = viewModelScope.launch {
            delay(280L)
            val res = communityRepo?.searchPublicProfiles(trimmed, limitCount = 30L)
                ?: Result.success(emptyList())
            if (_searchQuery.value.trim() == trimmed) {
                _remoteSearchResults.value = res.getOrNull()
            }
        }
    }

    fun resetHandleCheckState() {
        handleCheckJob?.cancel()
        _handleCheckState.value = HandleCheckState.Idle
    }

    fun checkHandleAvailability(rawHandle: String) {
        handleCheckJob?.cancel()
        val normalized = HandleValidator.normalize(rawHandle)
        if (normalized.isEmpty()) {
            _handleCheckState.value = HandleCheckState.Idle
            return
        }
        val err = HandleValidator.validateFormat(normalized)
        if (err != null) {
            _handleCheckState.value = HandleCheckState.Invalid(err)
            return
        }
        val currentOwn = ownProfile.value.handleLower
        if (!isGuest && currentOwn.isNotBlank() && normalized == currentOwn) {
            _handleCheckState.value = HandleCheckState.Available(normalized)
            return
        }
        _handleCheckState.value = HandleCheckState.Checking
        handleCheckJob = viewModelScope.launch {
            delay(300L)
            val res = communityRepo?.checkHandleAvailability(
                rawHandle = normalized,
                excludeUid = if (isGuest) null else currentUserId,
            ) ?: Result.failure(IllegalStateException("Firebase no está configurado."))
            res.fold(
                onSuccess = { available ->
                    if (available) {
                        _handleCheckState.value = HandleCheckState.Available(normalized)
                    } else {
                        val suggestions = communityRepo?.suggestAvailableHandles(
                            baseHandle = normalized,
                            seedUid = if (isGuest) "guest" else currentUserId,
                        )?.getOrDefault(HandleValidator.buildCandidates(normalized, currentUserId))
                            ?: HandleValidator.buildCandidates(normalized, currentUserId)
                        _handleCheckState.value = HandleCheckState.Taken(normalized, suggestions)
                    }
                },
                onFailure = { e ->
                    _handleCheckState.value = HandleCheckState.Invalid(
                        e.localizedMessage ?: "No se pudo verificar disponibilidad.",
                    )
                },
            )
        }
    }

    fun observePublicUser(userId: String): Flow<CommunityLoadState<PublicUserProfile?>> =
        communityRepo?.observePublicProfile(userId) ?: flowOf(CommunityLoadState.Success(null))

    fun observePublicLibrary(userId: String): Flow<CommunityLoadState<List<PublicLibraryItem>>> =
        communityRepo?.observePublicLibrary(userId) ?: flowOf(CommunityLoadState.Success(emptyList()))

    suspend fun clearSkippedAuthOnSignIn() {
        preferences.setAuthSkipped(false)
        preferences.setSuppressAutoSignIn(false)
    }

    fun saveProfileEdit(
        handle: String,
        bio: String,
        currentStatus: String,
        pinnedFavorites: List<PinnedFavoriteAnime>,
        showPublicLibrary: Boolean,
        visibleStatuses: List<WatchStatus>,
        badges: List<String>,
        onSuccess: () -> Unit = {},
    ) {
        val cleanHandle = HandleValidator.normalize(handle)
        if (cleanHandle.isNotBlank() || !isGuest) {
            val handleError = HandleValidator.validateFormat(cleanHandle)
            if (handleError != null) {
                _handleCheckState.value = HandleCheckState.Invalid(handleError)
                postNotice(handleError, NotificationSeverity.ERROR, dedupKey = "profile_handle_err")
                return
            }
        }
        val cleanBio = bio.trim().take(200)
        val cleanStatus = currentStatus.trim().take(100)
        val cleanPinned = pinnedFavorites.distinctBy { it.slug }.take(5)
        val cleanBadges = badges.map { it.trim().take(20) }
            .filter { it.isNotEmpty() && !it.equals("Otaku", ignoreCase = true) }
            .distinct()
            .take(4)
        val cleanStatuses = visibleStatuses.ifEmpty { WatchStatus.entries }

        viewModelScope.launch {
            _isSavingProfile.value = true
            try {
                val current = ownProfile.value
                // Keep legacy username/usernameLower populated from handle for Firestore rule compatibility
                val syncedUsername = cleanHandle.ifBlank { current.username.ifBlank { "Explorador" } }.take(32)
                val updated = current.copy(
                    userId = if (isGuest) "guest" else currentUserId,
                    username = syncedUsername,
                    usernameLower = syncedUsername.lowercase(),
                    handle = cleanHandle,
                    handleLower = cleanHandle,
                    bio = cleanBio,
                    currentStatus = cleanStatus,
                    pinnedFavorites = cleanPinned,
                    showPublicLibrary = showPublicLibrary,
                    visibleStatuses = cleanStatuses,
                    badges = cleanBadges,
                    updatedAtMs = System.currentTimeMillis(),
                )
                if (!isGuest && communityRepo != null) {
                    val res = communityRepo.claimProfileAndHandle(updated, cleanHandle)
                    if (res.isFailure) {
                        val err = res.exceptionOrNull()
                        if (err is HandleAlreadyTakenException) {
                            val suggestions = communityRepo.suggestAvailableHandles(cleanHandle, currentUserId)
                                .getOrDefault(HandleValidator.buildCandidates(cleanHandle, currentUserId))
                            _handleCheckState.value = HandleCheckState.Taken(cleanHandle, suggestions)
                            postNotice(
                                "El alias @$cleanHandle ya está ocupado.",
                                NotificationSeverity.WARNING,
                                dedupKey = "profile_handle_taken",
                            )
                        } else {
                            postNotice(
                                err?.localizedMessage ?: "No se pudo guardar en la nube.",
                                NotificationSeverity.ERROR,
                                dedupKey = "profile_save",
                            )
                        }
                        return@launch
                    }
                    val savedProfile = res.getOrThrow()
                    preferences.saveLocalProfileFor(currentUserId, savedProfile)
                    val savedList = animeRepository.savedAnimeFlow.first()
                    communityRepo.syncFullPublicLibrary(
                        savedAnime = savedList,
                        showPublicLibrary = savedProfile.showPublicLibrary,
                        visibleStatuses = savedProfile.visibleStatuses,
                    )
                    postNotice("Perfil público actualizado.", NotificationSeverity.SUCCESS, dedupKey = "profile_save")
                    onSuccess()
                } else {
                    preferences.saveLocalProfileFor("guest", updated)
                    postNotice(
                        "Perfil guardado localmente. Conecta Google para publicarlo.",
                        NotificationSeverity.INFO,
                        dedupKey = "profile_save",
                    )
                    onSuccess()
                }
            } finally {
                _isSavingProfile.value = false
            }
        }
    }

    fun isItemOwned(item: StoreCosmeticItem, wallet: StoreWalletState = walletState.value): Boolean =
        item.isFreeStarter || item.itemId in wallet.ownedItemIds

    fun isItemEquipped(item: StoreCosmeticItem, profile: PublicUserProfile = ownProfile.value): Boolean =
        when (item.category) {
            StoreCategory.AVATAR -> if (profile.equippedAvatarId.isNotBlank()) {
                profile.equippedAvatarId == item.itemId
            } else {
                profile.avatarType == item.mediaType && profile.avatarValue == item.mediaValue
            }
            StoreCategory.BANNER -> if (profile.equippedBannerId.isNotBlank()) {
                profile.equippedBannerId == item.itemId
            } else {
                profile.bannerType == item.mediaType && profile.bannerValue == item.mediaValue
            }
            StoreCategory.COMMENT_BANNER -> when {
                profile.commentBannerValue.isBlank() -> false
                profile.equippedCommentBannerId.isNotBlank() -> profile.equippedCommentBannerId == item.itemId
                else -> profile.commentBannerType == item.mediaType && profile.commentBannerValue == item.mediaValue
            }
            StoreCategory.FRAME -> when {
                ModularFrameConfig.isNoFrame(profile.frameMediaType, profile.frameMediaValue) -> false
                profile.equippedFrameId.isNotBlank() -> profile.equippedFrameId == item.itemId
                else -> profile.frameMediaType == MediaSourceType.PRESET &&
                    item.mediaType == MediaSourceType.PRESET &&
                    profile.activeFrame.shape == item.frameConfig.shape &&
                    profile.activeFrame.strokeStyle == item.frameConfig.strokeStyle &&
                    profile.activeFrame.ornament == item.frameConfig.ornament
            }
            StoreCategory.BUNDLE -> {
                val bundle = item.bundleConfig
                if (bundle.includedCount == 0) {
                    false
                } else {
                    val avatarOk = !bundle.includeAvatar || profile.equippedAvatarId == item.itemId
                    val bannerOk = !bundle.includeBanner || profile.equippedBannerId == item.itemId
                    val frameOk = !bundle.includeFrame ||
                        (!ModularFrameConfig.isNoFrame(profile.frameMediaType, profile.frameMediaValue) &&
                            profile.equippedFrameId == item.itemId)
                    avatarOk && bannerOk && frameOk
                }
            }
            StoreCategory.TITLE -> {
                val ext = ownWalletExt.value
                ext.equippedTitle.isNotBlank() && ext.equippedTitle == item.mediaValue.ifBlank { item.title }
            }
            StoreCategory.NAME_COLOR -> {
                val ext = ownWalletExt.value
                ext.equippedNameColorHex.isNotBlank() && ext.equippedNameColorHex.equals(item.mediaValue, ignoreCase = true)
            }
            StoreCategory.CARD_STYLE -> {
                val ext = ownWalletExt.value
                ext.equippedCardStyleId.isNotBlank() && ext.equippedCardStyleId == item.itemId
            }
            StoreCategory.BADGE -> false
            StoreCategory.EFFECT -> false
            StoreCategory.ALL -> false
        }

    fun purchaseStoreItem(item: StoreCosmeticItem) {
        if (_isStoreBusy.value) return
        val activeBan = ownBanRecord.value?.takeIf { it.isActiveAt() }
        if (activeBan != null && activeBan.blocksStoreAccess && !adminAccess.value.isSuperAdmin) {
            postNotice(
                "El acceso a la tienda está restringido en tu cuenta.",
                NotificationSeverity.ERROR,
                dedupKey = "store_restricted",
            )
            return
        }
        val currentWallet = walletState.value
        if (isItemOwned(item, currentWallet)) {
            equipStoreItem(item)
            return
        }
        if (!item.active) {
            postNotice(
                "\"${item.title}\" no está disponible en la tienda en este momento.",
                NotificationSeverity.WARNING,
                dedupKey = "store_item_inactive_${item.itemId}",
            )
            return
        }
        val available = economySummary.value.availablePoints
        if (available < item.pricePoints) {
            val missing = item.pricePoints - available
            postNotice(
                "Te faltan $missing pts para \"${item.title}\".",
                NotificationSeverity.WARNING,
                dedupKey = "store_missing_pts",
            )
            return
        }

        _isStoreBusy.value = true
        viewModelScope.launch {
            try {
                if (!isGuest && communityRepo != null) {
                    val txRes = communityRepo.purchaseStoreItemTransaction(
                        item = item,
                        claimsState = pointClaimsState.value,
                        economyConfig = economyConfig.value,
                        adminGrant = ownAdminGrant.value,
                        redeemedBonusPoints = ownRedemptions.value.sumOf { it.bonusPoints },
                    )
                    if (txRes.isFailure) {
                        postNotice(
                            txRes.exceptionOrNull()?.localizedMessage ?: "No se pudo completar la compra.",
                            NotificationSeverity.ERROR,
                            dedupKey = "store_tx_err",
                        )
                        return@launch
                    }
                    val updatedWallet = txRes.getOrThrow()
                    preferences.saveLocalStoreWalletFor(currentUserId, updatedWallet)
                } else {
                    val nextWallet = currentWallet.copy(
                        ownedItemIds = currentWallet.ownedItemIds + item.itemId,
                        spentPoints = currentWallet.spentPoints + item.pricePoints.coerceAtLeast(0),
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    preferences.saveLocalStoreWalletFor("guest", nextWallet)
                }
                equipStoreItemInternal(item, customBannerMessage = "\"${item.title}\" desbloqueado y equipado.")
            } finally {
                _isStoreBusy.value = false
            }
        }
    }

    fun redeemCode(
        rawCode: String,
        onSuccess: () -> Unit = {},
    ) {
        if (_isStoreBusy.value) return
        val activeBan = ownBanRecord.value?.takeIf { it.isActiveAt() }
        if (activeBan != null && activeBan.blocksStoreAccess && !adminAccess.value.isSuperAdmin) {
            postNotice(
                "No puedes canjear códigos mientras tu acceso a la tienda esté restringido.",
                NotificationSeverity.ERROR,
                dedupKey = "store_restricted",
            )
            return
        }
        if (isGuest) {
            postNotice(
                "Conecta Google para canjear códigos en tu cuenta.",
                NotificationSeverity.WARNING,
                dedupKey = "redeem_guest",
            )
            return
        }
        val cleanCode = rawCode.trim()
        if (cleanCode.length < 4) {
            postNotice(
                "Ingresa un código válido (mínimo 4 caracteres).",
                NotificationSeverity.WARNING,
                dedupKey = "redeem_invalid",
            )
            return
        }
        _isStoreBusy.value = true
        viewModelScope.launch {
            try {
                val res = adminExtRepo?.redeemCodeTransaction(
                    rawCode = cleanCode,
                    userHandle = ownProfile.value.formattedHandle,
                ) ?: Result.failure(IllegalStateException("Firebase no está configurado."))
                res.fold(
                    onSuccess = { redemption ->
                        val rewardText = buildString {
                            if (redemption.bonusPoints > 0) append("+${redemption.bonusPoints} pts")
                            if (redemption.bonusPoints > 0 && redemption.itemIds.isNotEmpty()) append(" y ")
                            if (redemption.itemIds.isNotEmpty()) {
                                append("${redemption.itemIds.size} cosmético(s)")
                            }
                            if (isEmpty()) append("recompensa aplicada")
                        }
                        postNotice(
                            "Código ${redemption.code} canjeado: $rewardText.",
                            NotificationSeverity.SUCCESS,
                            dedupKey = "redeem_ok",
                        )
                        onSuccess()
                    },
                    onFailure = { err ->
                        postNotice(
                            err.localizedMessage ?: "No se pudo canjear el código.",
                            NotificationSeverity.ERROR,
                            dedupKey = "redeem_err",
                        )
                    },
                )
            } finally {
                _isStoreBusy.value = false
            }
        }
    }

    fun equipStoreItem(item: StoreCosmeticItem) {
        if (_isStoreBusy.value) return
        if (!isItemOwned(item)) {
            postNotice("Desbloquea \"${item.title}\" primero en el Catálogo.", NotificationSeverity.WARNING)
            return
        }
        _isStoreBusy.value = true
        viewModelScope.launch {
            try {
                equipStoreItemInternal(item, customBannerMessage = "\"${item.title}\" equipado en tu perfil.")
            } finally {
                _isStoreBusy.value = false
            }
        }
    }

    fun unequipStoreCategory(category: StoreCategory) {
        if (_isStoreBusy.value || category == StoreCategory.ALL) return
        _isStoreBusy.value = true
        viewModelScope.launch {
            try {
                val current = ownProfile.value
                val updated = when (category) {
                    StoreCategory.AVATAR -> current.copy(
                        avatarType = MediaSourceType.PRESET,
                        avatarValue = ProfileArtworkCatalog.DEFAULT_AVATAR_ID,
                        equippedAvatarId = "",
                    )
                    StoreCategory.BANNER -> current.copy(
                        bannerType = MediaSourceType.PRESET,
                        bannerValue = ProfileArtworkCatalog.DEFAULT_BANNER_ID,
                        bannerAudio = BannerAudioConfig(),
                        equippedBannerId = "",
                    )
                    StoreCategory.COMMENT_BANNER -> current.copy(
                        commentBannerType = MediaSourceType.PRESET,
                        commentBannerValue = "",
                        equippedCommentBannerId = "",
                    )
                    StoreCategory.FRAME -> current.copy(
                        activeFrame = ModularFrameConfig(),
                        frameMediaType = MediaSourceType.PRESET,
                        frameMediaValue = ModularFrameConfig.NO_FRAME_VALUE,
                        equippedFrameId = "",
                    )
                    StoreCategory.BUNDLE -> current.copy(
                        avatarType = MediaSourceType.PRESET,
                        avatarValue = ProfileArtworkCatalog.DEFAULT_AVATAR_ID,
                        equippedAvatarId = "",
                        bannerType = MediaSourceType.PRESET,
                        bannerValue = ProfileArtworkCatalog.DEFAULT_BANNER_ID,
                        bannerAudio = BannerAudioConfig(),
                        equippedBannerId = "",
                        activeFrame = ModularFrameConfig(),
                        frameMediaType = MediaSourceType.PRESET,
                        frameMediaValue = ModularFrameConfig.NO_FRAME_VALUE,
                        equippedFrameId = "",
                    )
                    StoreCategory.TITLE -> {
                        if (!isGuest) {
                            economyLedgerRepo?.updateEquippedFlair(currentUserId, equippedTitle = "")
                        }
                        current
                    }
                    StoreCategory.NAME_COLOR -> {
                        if (!isGuest) {
                            economyLedgerRepo?.updateEquippedFlair(currentUserId, equippedNameColorHex = "")
                        }
                        current
                    }
                    StoreCategory.CARD_STYLE -> {
                        if (!isGuest) {
                            economyLedgerRepo?.updateEquippedFlair(currentUserId, equippedCardStyleId = "")
                        }
                        current
                    }
                    StoreCategory.BADGE -> current
                    StoreCategory.EFFECT -> current.copy(
                        activeEffect = ModularEffectConfig(effectType = com.example.domain.model.ProfileEffectType.NONE),
                        equippedEffectId = "",
                    )
                    StoreCategory.ALL -> current
                }.copy(
                    userId = if (isGuest) "guest" else currentUserId,
                    updatedAtMs = System.currentTimeMillis(),
                )
                val isFlairOnly = category == StoreCategory.TITLE ||
                    category == StoreCategory.NAME_COLOR ||
                    category == StoreCategory.CARD_STYLE ||
                    category == StoreCategory.BADGE
                val actionMessage = when (category) {
                    StoreCategory.FRAME -> "Marco quitado."
                    StoreCategory.COMMENT_BANNER -> "Banner de comentarios quitado."
                    StoreCategory.BUNDLE -> "Paquete quitado."
                    StoreCategory.TITLE -> "Título quitado."
                    StoreCategory.NAME_COLOR -> "Color de nombre restablecido."
                    StoreCategory.CARD_STYLE -> "Estilo de tarjeta restablecido."
                    else -> "${category.singularLabel} restablecido."
                }
                if (isFlairOnly) {
                    postNotice(actionMessage, NotificationSeverity.INFO, dedupKey = "store_unequip")
                    return@launch
                }
                preferences.saveLocalProfileFor(currentUserId, updated)
                if (!isGuest && communityRepo != null) {
                    val res = communityRepo.upsertPublicProfile(updated)
                    if (res.isSuccess) {
                        postNotice(actionMessage, NotificationSeverity.INFO, dedupKey = "store_unequip")
                    } else {
                        postNotice(
                            res.exceptionOrNull()?.localizedMessage ?: "No se pudo actualizar el perfil.",
                            NotificationSeverity.ERROR,
                        )
                    }
                } else {
                    postNotice("$actionMessage (local)", NotificationSeverity.INFO, dedupKey = "store_unequip")
                }
            } finally {
                _isStoreBusy.value = false
            }
        }
    }

    private suspend fun equipStoreItemInternal(
        item: StoreCosmeticItem,
        customBannerMessage: String,
    ) {
        val current = ownProfile.value
        val itemPlacement = item.placementConfig.clamped()
        val updated = when (item.category) {
            StoreCategory.AVATAR -> current.copy(
                avatarType = item.mediaType,
                avatarValue = item.mediaValue.ifBlank { ProfileArtworkCatalog.DEFAULT_AVATAR_ID },
                equippedAvatarId = item.itemId,
            )
            StoreCategory.BANNER -> {
                val nextBannerValue = item.mediaValue.ifBlank { ProfileArtworkCatalog.DEFAULT_BANNER_ID }
                val nextAudio = if (com.example.core.media.ProfileMediaFormatUtils.isVideoMediaValue(nextBannerValue)) {
                    BannerAudioConfig()
                } else {
                    item.bannerAudio.clamped()
                }
                current.copy(
                    bannerType = item.mediaType,
                    bannerValue = nextBannerValue,
                    bannerAudio = nextAudio,
                    bannerAlignX = itemPlacement.bannerAlignX,
                    bannerAlignY = itemPlacement.bannerAlignY,
                    placementConfig = current.placementConfig.copy(
                        bannerAlignX = itemPlacement.bannerAlignX,
                        bannerAlignY = itemPlacement.bannerAlignY,
                        bannerZoom = itemPlacement.bannerZoom,
                    ).clamped(),
                    equippedBannerId = item.itemId,
                )
            }
            StoreCategory.COMMENT_BANNER -> current.copy(
                commentBannerType = item.mediaType,
                commentBannerValue = item.mediaValue.trim(),
                placementConfig = current.placementConfig.copy(
                    commentBannerAlignX = itemPlacement.commentBannerAlignX,
                    commentBannerAlignY = itemPlacement.commentBannerAlignY,
                    commentBannerZoom = itemPlacement.commentBannerZoom,
                ).clamped(),
                equippedCommentBannerId = item.itemId,
            )
            StoreCategory.FRAME -> current.copy(
                activeFrame = item.frameConfig.clamped(),
                frameMediaType = item.mediaType,
                frameMediaValue = if (item.mediaType == MediaSourceType.PRESET) "" else item.mediaValue,
                frameScale = itemPlacement.profileScale,
                placementConfig = current.placementConfig.copy(
                    profileScale = itemPlacement.profileScale,
                    profileOffsetX = itemPlacement.profileOffsetX,
                    profileOffsetY = itemPlacement.profileOffsetY,
                    commentScale = itemPlacement.commentScale,
                    commentOffsetX = itemPlacement.commentOffsetX,
                    commentOffsetY = itemPlacement.commentOffsetY,
                ).clamped(),
                equippedFrameId = item.itemId,
            )
            StoreCategory.BUNDLE -> {
                val bundle = item.bundleConfig.clamped()
                val bundlePlacement = bundle.placementConfig.clamped()
                var nextProfile = current
                if (bundle.includeAvatar) {
                    nextProfile = nextProfile.copy(
                        avatarType = bundle.avatarType,
                        avatarValue = bundle.avatarValue.ifBlank { ProfileArtworkCatalog.DEFAULT_AVATAR_ID },
                        equippedAvatarId = item.itemId,
                    )
                }
                if (bundle.includeBanner) {
                    val nextBannerValue = bundle.bannerValue.ifBlank { ProfileArtworkCatalog.DEFAULT_BANNER_ID }
                    val nextAudio = if (com.example.core.media.ProfileMediaFormatUtils.isVideoMediaValue(nextBannerValue)) {
                        BannerAudioConfig()
                    } else {
                        bundle.bannerAudio.clamped()
                    }
                    nextProfile = nextProfile.copy(
                        bannerType = bundle.bannerType,
                        bannerValue = nextBannerValue,
                        bannerAudio = nextAudio,
                        bannerAlignX = bundlePlacement.bannerAlignX,
                        bannerAlignY = bundlePlacement.bannerAlignY,
                        placementConfig = nextProfile.placementConfig.copy(
                            bannerAlignX = bundlePlacement.bannerAlignX,
                            bannerAlignY = bundlePlacement.bannerAlignY,
                            bannerZoom = bundlePlacement.bannerZoom,
                            commentBannerAlignX = bundlePlacement.commentBannerAlignX,
                            commentBannerAlignY = bundlePlacement.commentBannerAlignY,
                            commentBannerZoom = bundlePlacement.commentBannerZoom,
                        ).clamped(),
                        equippedBannerId = item.itemId,
                    )
                }
                if (bundle.includeFrame) {
                    nextProfile = nextProfile.copy(
                        activeFrame = bundle.frameConfig.clamped(),
                        frameMediaType = bundle.frameMediaType,
                        frameMediaValue = if (bundle.frameMediaType == MediaSourceType.PRESET) "" else bundle.frameMediaValue,
                        frameScale = bundlePlacement.profileScale,
                        placementConfig = nextProfile.placementConfig.copy(
                            profileScale = bundlePlacement.profileScale,
                            profileOffsetX = bundlePlacement.profileOffsetX,
                            profileOffsetY = bundlePlacement.profileOffsetY,
                            commentScale = bundlePlacement.commentScale,
                            commentOffsetX = bundlePlacement.commentOffsetX,
                            commentOffsetY = bundlePlacement.commentOffsetY,
                        ).clamped(),
                        equippedFrameId = item.itemId,
                    )
                }
                nextProfile.copy(
                    activeEffect = ModularEffectConfig(effectType = com.example.domain.model.ProfileEffectType.NONE),
                    equippedEffectId = "",
                )
            }
            StoreCategory.TITLE -> {
                if (!isGuest) {
                    val value = item.mediaValue.ifBlank { item.title }
                    economyLedgerRepo?.updateEquippedFlair(currentUserId, equippedTitle = value)
                }
                postNotice(customBannerMessage, NotificationSeverity.SUCCESS, dedupKey = "store_equip")
                return
            }
            StoreCategory.NAME_COLOR -> {
                if (!isGuest) {
                    economyLedgerRepo?.updateEquippedFlair(currentUserId, equippedNameColorHex = item.mediaValue.trim())
                }
                postNotice(customBannerMessage, NotificationSeverity.SUCCESS, dedupKey = "store_equip")
                return
            }
            StoreCategory.CARD_STYLE -> {
                if (!isGuest) {
                    economyLedgerRepo?.updateEquippedFlair(currentUserId, equippedCardStyleId = item.itemId)
                }
                postNotice(customBannerMessage, NotificationSeverity.SUCCESS, dedupKey = "store_equip")
                return
            }
            StoreCategory.BADGE -> {
                postNotice("\"${item.title}\" está en tu colección de insignias.", NotificationSeverity.SUCCESS, dedupKey = "store_equip")
                return
            }
            StoreCategory.EFFECT -> current.copy(
                activeEffect = ModularEffectConfig(effectType = com.example.domain.model.ProfileEffectType.NONE),
                equippedEffectId = "",
            )
            StoreCategory.ALL -> current
        }.copy(
            userId = if (isGuest) "guest" else currentUserId,
            updatedAtMs = System.currentTimeMillis(),
        )

        preferences.saveLocalProfileFor(currentUserId, updated)
        if (!isGuest && communityRepo != null) {
            val res = communityRepo.upsertPublicProfile(updated)
            if (res.isSuccess) {
                postNotice(customBannerMessage, NotificationSeverity.SUCCESS, dedupKey = "store_equip")
            } else {
                postNotice(
                    res.exceptionOrNull()?.localizedMessage ?: "Error al sincronizar el artículo.",
                    NotificationSeverity.ERROR,
                )
            }
        } else {
            postNotice("$customBannerMessage (modo local)", NotificationSeverity.SUCCESS, dedupKey = "store_equip")
        }
    }

    fun selectOrImportAvatar(
        mediaType: MediaSourceType,
        mediaValue: String,
        feedbackLabel: String = "Avatar actualizado",
        placementConfig: CosmeticPlacementConfig? = null,
    ) {
        val cleanVal = mediaValue.trim().ifBlank { ProfileArtworkCatalog.DEFAULT_AVATAR_ID }
        val matchingStarterId = if (mediaType == MediaSourceType.PRESET) {
            StarterCosmeticsCatalog.storeStarterItems
                .firstOrNull { it.category == StoreCategory.AVATAR && it.mediaType == MediaSourceType.PRESET && it.mediaValue == cleanVal && it.isFreeStarter }
                ?.itemId.orEmpty()
        } else {
            ""
        }
        updateAndSyncProfile(
            successMessage = "$feedbackLabel y sincronizado.",
            dedupKey = "profile_media_avatar",
        ) { current ->
            val nextPlacement = placementConfig?.clamped()
            current.copy(
                avatarType = mediaType,
                avatarValue = cleanVal,
                equippedAvatarId = matchingStarterId,
                placementConfig = nextPlacement ?: current.placementConfig,
                frameScale = nextPlacement?.profileScale ?: current.frameScale,
                bannerAlignX = nextPlacement?.bannerAlignX ?: current.bannerAlignX,
                bannerAlignY = nextPlacement?.bannerAlignY ?: current.bannerAlignY,
            )
        }
    }

    fun selectOrImportBanner(
        mediaType: MediaSourceType,
        mediaValue: String,
        feedbackLabel: String = "Banner actualizado",
        placementConfig: CosmeticPlacementConfig? = null,
    ) {
        val cleanVal = mediaValue.trim().ifBlank { ProfileArtworkCatalog.DEFAULT_BANNER_ID }
        val matchingStarterId = if (mediaType == MediaSourceType.PRESET) {
            StarterCosmeticsCatalog.storeStarterItems
                .firstOrNull { it.category == StoreCategory.BANNER && it.mediaType == MediaSourceType.PRESET && it.mediaValue == cleanVal && it.isFreeStarter }
                ?.itemId.orEmpty()
        } else {
            ""
        }
        updateAndSyncProfile(
            successMessage = "$feedbackLabel y sincronizado.",
            dedupKey = "profile_media_banner",
        ) { current ->
            val nextPlacement = placementConfig?.clamped()
            val isVideoBanner = com.example.core.media.ProfileMediaFormatUtils.isVideoMediaValue(cleanVal)
            current.copy(
                bannerType = mediaType,
                bannerValue = cleanVal,
                bannerAudio = if (isVideoBanner) BannerAudioConfig() else current.bannerAudio,
                equippedBannerId = matchingStarterId,
                placementConfig = nextPlacement ?: current.placementConfig,
                frameScale = nextPlacement?.profileScale ?: current.frameScale,
                bannerAlignX = nextPlacement?.bannerAlignX ?: current.bannerAlignX,
                bannerAlignY = nextPlacement?.bannerAlignY ?: current.bannerAlignY,
            )
        }
    }

    fun importCustomFrameMedia(
        mediaType: MediaSourceType,
        mediaValue: String,
        feedbackLabel: String = "Marco actualizado",
        placementConfig: CosmeticPlacementConfig? = null,
    ) {
        val effectiveType = if (mediaValue.isBlank()) MediaSourceType.PRESET else mediaType
        val effectiveValue = if (effectiveType == MediaSourceType.PRESET) {
            if (ModularFrameConfig.isNoFrame(effectiveType, mediaValue)) {
                ModularFrameConfig.NO_FRAME_VALUE
            } else {
                ""
            }
        } else {
            mediaValue.trim()
        }
        updateAndSyncProfile(
            successMessage = "$feedbackLabel y sincronizado.",
            dedupKey = "profile_media_frame",
        ) { current ->
            val nextPlacement = placementConfig?.clamped()
            current.copy(
                frameMediaType = effectiveType,
                frameMediaValue = effectiveValue,
                equippedFrameId = "",
                placementConfig = nextPlacement ?: current.placementConfig,
                frameScale = nextPlacement?.profileScale ?: current.frameScale,
                bannerAlignX = nextPlacement?.bannerAlignX ?: current.bannerAlignX,
                bannerAlignY = nextPlacement?.bannerAlignY ?: current.bannerAlignY,
            )
        }
    }

    fun updateBannerAudio(
        audioConfig: BannerAudioConfig,
        feedbackMessage: String = if (audioConfig.hasAudio) {
            "Sonido del banner guardado para tu perfil."
        } else {
            "Sonido del banner eliminado."
        },
    ) {
        val cleanAudio = audioConfig.clamped()
        updateAndSyncProfile(
            successMessage = feedbackMessage,
            dedupKey = "profile_media_audio",
        ) { current ->
            current.copy(bannerAudio = cleanAudio)
        }
    }

    fun retryPendingProfileSync() {
        val draft = lastFailedProfileDraft ?: ownProfile.value
        if (isGuest) return
        val repo = communityRepo ?: return
        viewModelScope.launch {
            profileWriteMutex.withLock {
                _isStoreBusy.value = true
                _profileSyncStatus.value = ProfileSyncStatus.Syncing
                try {
                    val res = repo.upsertPublicProfile(
                        draft.copy(userId = currentUserId, updatedAtMs = System.currentTimeMillis()),
                    )
                    if (res.isSuccess) {
                        val confirmed = res.getOrThrow()
                        preferences.saveLocalProfileFor(currentUserId, confirmed)
                        lastFailedProfileDraft = null
                        _profileSyncStatus.value = ProfileSyncStatus.Synced(System.currentTimeMillis())
                        postNotice("Cambios sincronizados en la nube.", NotificationSeverity.SUCCESS, dedupKey = "profile_retry_ok")
                    } else {
                        val errMsg = res.exceptionOrNull()?.localizedMessage ?: "Error al sincronizar con la nube."
                        _profileSyncStatus.value = ProfileSyncStatus.Error(errMsg)
                        postNotice(errMsg, NotificationSeverity.ERROR, dedupKey = "profile_retry_err")
                    }
                } finally {
                    _isStoreBusy.value = false
                }
            }
        }
    }

    private fun updateAndSyncProfile(
        successMessage: String,
        dedupKey: String,
        transform: (PublicUserProfile) -> PublicUserProfile,
    ) {
        viewModelScope.launch {
            profileWriteMutex.withLock {
                _isStoreBusy.value = true
                _profileSyncStatus.value = ProfileSyncStatus.Syncing
                try {
                    val base = lastFailedProfileDraft ?: ownProfile.value
                    val updated = transform(base).copy(
                        userId = if (isGuest) "guest" else currentUserId,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    if (!isGuest && communityRepo != null) {
                        val res = communityRepo.upsertPublicProfile(updated)
                        if (res.isSuccess) {
                            val confirmed = res.getOrThrow()
                            preferences.saveLocalProfileFor(currentUserId, confirmed)
                            lastFailedProfileDraft = null
                            _profileSyncStatus.value = ProfileSyncStatus.Synced(System.currentTimeMillis())
                            postNotice(successMessage, NotificationSeverity.SUCCESS, dedupKey = dedupKey)
                        } else {
                            // Keep draft locally only in memory / retry queue so we never mask a cloud failure as saved
                            lastFailedProfileDraft = updated
                            val errMsg = res.exceptionOrNull()?.localizedMessage ?: "No se pudo sincronizar con la nube."
                            _profileSyncStatus.value = ProfileSyncStatus.Error(errMsg)
                            postNotice("$errMsg Pulsa Reintentar para subirlo.", NotificationSeverity.ERROR, dedupKey = dedupKey)
                        }
                    } else {
                        preferences.saveLocalProfileFor(currentUserId, updated)
                        _profileSyncStatus.value = ProfileSyncStatus.Synced(System.currentTimeMillis())
                        postNotice("$successMessage (modo local)", NotificationSeverity.INFO, dedupKey = dedupKey)
                    }
                } finally {
                    _isStoreBusy.value = false
                }
            }
        }
    }

    fun saveCustomizationAdjustments(
        framePrimaryHex: String,
        frameSecondaryHex: String,
        bannerAlignX: Float,
        bannerAlignY: Float,
        frameScale: Float,
        bannerGradient: BannerGradientConfig,
        placementConfig: CosmeticPlacementConfig? = null,
        bannerAudio: BannerAudioConfig? = null,
    ) {
        viewModelScope.launch {
            profileWriteMutex.withLock {
                _isStoreBusy.value = true
                _profileSyncStatus.value = ProfileSyncStatus.Syncing
                try {
                    val current = lastFailedProfileDraft ?: ownProfile.value
                    val updatedFrame = current.activeFrame.copy(
                        primaryColorHex = normalizeHexColor(framePrimaryHex, current.activeFrame.primaryColorHex),
                        secondaryColorHex = normalizeHexColor(frameSecondaryHex, current.activeFrame.secondaryColorHex),
                    ).clamped()
                    val updatedGradient = bannerGradient.clamped()
                    val updatedPlacement = (placementConfig ?: current.placementConfig.copy(
                        bannerAlignX = bannerAlignX,
                        bannerAlignY = bannerAlignY,
                        profileScale = frameScale,
                    )).clamped()
                    val updatedAudio = (bannerAudio ?: current.bannerAudio).clamped()

                    val updated = current.copy(
                        userId = if (isGuest) "guest" else currentUserId,
                        bannerAlignX = updatedPlacement.bannerAlignX,
                        bannerAlignY = updatedPlacement.bannerAlignY,
                        frameScale = updatedPlacement.profileScale,
                        placementConfig = updatedPlacement,
                        bannerAudio = updatedAudio,
                        activeFrame = updatedFrame,
                        activeEffect = ModularEffectConfig(effectType = com.example.domain.model.ProfileEffectType.NONE),
                        equippedEffectId = "",
                        bannerGradient = updatedGradient,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    if (!isGuest && communityRepo != null) {
                        val res = communityRepo.upsertPublicProfile(updated)
                        if (res.isSuccess) {
                            val confirmed = res.getOrThrow()
                            preferences.saveLocalProfileFor(currentUserId, confirmed)
                            lastFailedProfileDraft = null
                            _profileSyncStatus.value = ProfileSyncStatus.Synced(System.currentTimeMillis())
                            postNotice("Ajustes visuales guardados en la nube.", NotificationSeverity.SUCCESS, dedupKey = "visual_customizer")
                        } else {
                            lastFailedProfileDraft = updated
                            val errMsg = res.exceptionOrNull()?.localizedMessage ?: "No se pudieron sincronizar los ajustes."
                            _profileSyncStatus.value = ProfileSyncStatus.Error(errMsg)
                            postNotice("$errMsg Pulsa Reintentar para guardarlos.", NotificationSeverity.ERROR, dedupKey = "visual_customizer")
                        }
                    } else {
                        preferences.saveLocalProfileFor(currentUserId, updated)
                        _profileSyncStatus.value = ProfileSyncStatus.Synced(System.currentTimeMillis())
                        postNotice("Ajustes aplicados localmente.", NotificationSeverity.SUCCESS, dedupKey = "visual_customizer")
                    }
                } finally {
                    _isStoreBusy.value = false
                }
            }
        }
    }

    private fun starterFreeIds(): Set<String> =
        StarterCosmeticsCatalog.storeStarterItems
            .filter { it.isFreeStarter }
            .map { it.itemId }
            .toSet()

    companion object {
        fun factory(
            animeRepository: AnimeRepository,
            preferences: UserPreferencesRepository,
            communityRepo: CommunityProfileRepository?,
            adminRepo: AdminControlRepository?,
            adminExtRepo: AdminExtendedRepository?,
            notificationHub: AppNotificationHub,
            currentUserId: String,
            economyLedgerRepo: EconomyLedgerRepository? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ProfileViewModel(
                    animeRepository = animeRepository,
                    preferences = preferences,
                    communityRepo = communityRepo,
                    adminRepo = adminRepo,
                    adminExtRepo = adminExtRepo,
                    notificationHub = notificationHub,
                    currentUserId = currentUserId,
                    economyLedgerRepo = economyLedgerRepo,
                ) as T
            }
        }
    }
}
