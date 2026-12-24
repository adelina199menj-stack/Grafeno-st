package com.example.ui.screens.economy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.firebase.AdminControlRepository
import com.example.data.remote.firebase.CommunityLoadState
import com.example.data.remote.firebase.CommunityProfileRepository
import com.example.data.remote.firebase.economy.EconomyDocKeys
import com.example.data.remote.firebase.economy.EconomyEngagementRepository
import com.example.data.remote.firebase.economy.EconomyLedgerRepository
import com.example.data.remote.firebase.economy.EconomySocialRepository
import com.example.domain.model.EconomyConfig
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.economy.AuctionBidRecord
import com.example.domain.model.economy.AuctionListing
import com.example.domain.model.economy.AuctionStatus
import com.example.domain.model.economy.ClubMembership
import com.example.domain.model.economy.CommunityClub
import com.example.domain.model.economy.CommunityPoll
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EconomyLeaderboardEntry
import com.example.domain.model.economy.EconomyLedgerEntry
import com.example.domain.model.economy.EconomyPricingEngine
import com.example.domain.model.economy.EconomySeason
import com.example.domain.model.economy.EconomyUserSettings
import com.example.domain.model.economy.EconomyWalletExt
import com.example.domain.model.economy.EvaluatedMission
import com.example.domain.model.economy.EventEntryRecord
import com.example.domain.model.economy.ExclusiveEvent
import com.example.domain.model.economy.GiftBadgeType
import com.example.domain.model.economy.GiftDailyLimitState
import com.example.domain.model.economy.InflationAnalyzer
import com.example.domain.model.economy.LeaderboardCategory
import com.example.domain.model.economy.MarketEconomyState
import com.example.domain.model.economy.MissionClaimRecord
import com.example.domain.model.economy.MissionDefinition
import com.example.domain.model.economy.MissionEvaluator
import com.example.domain.model.economy.MissionProgressSnapshot
import com.example.domain.model.economy.PointGiftRecord
import com.example.domain.model.economy.PollVoteRecord
import com.example.domain.model.economy.StarterEconomyCatalog
import com.example.domain.model.economy.UnifiedEconomySnapshot
import com.example.ui.components.AppNotificationHub
import com.example.ui.components.NotificationSeverity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

@OptIn(ExperimentalCoroutinesApi::class)
class EconomyHubViewModel(
    private val ledgerRepo: EconomyLedgerRepository,
    private val engagementRepo: EconomyEngagementRepository,
    private val socialRepo: EconomySocialRepository,
    private val communityRepo: CommunityProfileRepository,
    private val adminRepo: AdminControlRepository,
    private val preferences: UserPreferencesRepository,
    private val notificationHub: AppNotificationHub,
    val currentUserId: String,
) : ViewModel() {

    val isSignedIn: Boolean = currentUserId.isNotBlank() && currentUserId != "guest"
    private val actionMutex = Mutex()

    private val _selectedRankCategory = MutableStateFlow(LeaderboardCategory.LIFETIME)
    val selectedRankCategory: StateFlow<LeaderboardCategory> = _selectedRankCategory.asStateFlow()

    private val _selectedAuctionId = MutableStateFlow("")
    val selectedAuctionId: StateFlow<String> = _selectedAuctionId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _walletExtLoaded = MutableStateFlow(!isSignedIn)
    val walletExtLoaded: StateFlow<Boolean> = _walletExtLoaded.asStateFlow()

    private val _missionSnapshot = MutableStateFlow(MissionProgressSnapshot())
    private val _userRankContext = MutableStateFlow(EconomicRank.BRONCE to 0)

    private var lastSyncedLeaderboardSignature: String? = null

    // Baseline trackers to fire diff-based notifications without spamming on initial load.
    private var giftsBaselineCaptured = false
    private var knownReceivedGiftIds: Set<String> = emptySet()

    private var auctionsBaselineCaptured = false
    private var previousLeadingAuctionIds: Set<String> = emptySet()

    private var missionsBaselineCaptured = false
    private var previousClaimableMissionIds: Set<String> = emptySet()

    val economyConfig: StateFlow<EconomyConfig> = adminRepo.observeEconomyConfig()
        .map { state -> (state as? CommunityLoadState.Success)?.data ?: EconomyConfig() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EconomyConfig())

    val userSettings: StateFlow<EconomyUserSettings> = preferences.economyUserSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EconomyUserSettings())

    val walletExt: StateFlow<EconomyWalletExt> = ledgerRepo.observeWalletExt(if (isSignedIn) currentUserId else "")
        .onEach { _walletExtLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EconomyWalletExt(userId = currentUserId))

    val ledgerEntries: StateFlow<List<EconomyLedgerEntry>> = ledgerRepo.observeLedger(if (isSignedIn) currentUserId else "")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rankings: StateFlow<List<EconomyLeaderboardEntry>> = _selectedRankCategory
        .flatMapLatest { cat -> ledgerRepo.observeLeaderboard(cat) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val allLeaderboardsMap: StateFlow<Map<String, EconomyLeaderboardEntry>> =
        ledgerRepo.observeAllLeaderboardsMap(limit = 150L)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val marketEconomyState: StateFlow<MarketEconomyState> = combine(
        allLeaderboardsMap,
        economyConfig,
    ) { leaders, cfg ->
        InflationAnalyzer.analyze(
            leaderboards = leaders.values.toList(),
            adjustments = emptyList(),
            macroPolicy = cfg.toMacroPolicy(),
        ).marketState
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MarketEconomyState())

    val seasons: StateFlow<List<EconomySeason>> = engagementRepo.observeSeasons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), listOf(StarterEconomyCatalog.starterSeason))

    val activeSeason: StateFlow<EconomySeason> = seasons
        .map { list -> list.firstOrNull { it.status.name == "ACTIVE" } ?: list.firstOrNull() ?: StarterEconomyCatalog.starterSeason }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StarterEconomyCatalog.starterSeason)

    private val rawMissions: StateFlow<List<MissionDefinition>> = engagementRepo.observeMissions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StarterEconomyCatalog.starterMissions)

    private val missionClaims: StateFlow<List<MissionClaimRecord>> = engagementRepo.observeMissionClaims(if (isSignedIn) currentUserId else "")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val polls: StateFlow<List<CommunityPoll>> = engagementRepo.observePolls()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StarterEconomyCatalog.starterPolls)

    val userVotes: StateFlow<Map<String, PollVoteRecord>> = engagementRepo.observeUserVotes(if (isSignedIn) currentUserId else "")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val events: StateFlow<List<ExclusiveEvent>> = engagementRepo.observeEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StarterEconomyCatalog.starterEvents)

    val userEventEntries: StateFlow<Map<String, EventEntryRecord>> = engagementRepo.observeUserEventEntries(if (isSignedIn) currentUserId else "")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val receivedGifts: StateFlow<List<PointGiftRecord>> = socialRepo.observeReceivedGifts(if (isSignedIn) currentUserId else "")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sentGifts: StateFlow<List<PointGiftRecord>> = socialRepo.observeSentGifts(if (isSignedIn) currentUserId else "")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dailyGiftLimit: StateFlow<GiftDailyLimitState?> = socialRepo.observeDailyLimit(if (isSignedIn) currentUserId else "")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val clubs: StateFlow<List<CommunityClub>> = socialRepo.observeClubs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StarterEconomyCatalog.starterClubs)

    val userMemberships: StateFlow<Map<String, ClubMembership>> = socialRepo.observeUserMemberships(if (isSignedIn) currentUserId else "")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val auctions: StateFlow<List<AuctionListing>> = socialRepo.observeAuctions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedAuctionBids: StateFlow<List<AuctionBidRecord>> = _selectedAuctionId
        .flatMapLatest { id -> socialRepo.observeBidsForAuction(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val communityProfiles: StateFlow<List<PublicUserProfile>> = communityRepo.observePublicProfiles()
        .map { state -> (state as? CommunityLoadState.Success)?.data ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Single shared mission evaluation stream. Replaces the previous per-recomposition flow creation.
     */
    val evaluatedMissions: StateFlow<List<EvaluatedMission>> = combine(
        rawMissions,
        missionClaims,
        userEventEntries,
        sentGifts,
        userMemberships,
        _missionSnapshot,
        _userRankContext,
        activeSeason,
        marketEconomyState,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val defs = values[0] as List<MissionDefinition>
        @Suppress("UNCHECKED_CAST")
        val claims = values[1] as List<MissionClaimRecord>
        @Suppress("UNCHECKED_CAST")
        val evtEntries = values[2] as Map<String, EventEntryRecord>
        @Suppress("UNCHECKED_CAST")
        val sent = values[3] as List<PointGiftRecord>
        @Suppress("UNCHECKED_CAST")
        val memberships = values[4] as Map<String, ClubMembership>
        val baseSnapshot = values[5] as MissionProgressSnapshot
        @Suppress("UNCHECKED_CAST")
        val rankCtx = values[6] as Pair<EconomicRank, Int>
        val season = values[7] as EconomySeason
        val market = values[8] as MarketEconomyState

        val dayKey = EconomyDocKeys.todayKeyUtc()
        val weekKey = EconomyDocKeys.weekKeyUtc()
        val claimedIds = claims.map { it.claimId }.toSet()
        val fullSnapshot = baseSnapshot.copy(
            eventsParticipated = evtEntries.size,
            giftsSent = sent.size,
            clubsJoined = memberships.size,
        )
        MissionEvaluator.evaluateAll(
            definitions = defs,
            snapshot = fullSnapshot,
            claimedIds = claimedIds,
            dayKey = dayKey,
            weekKey = weekKey,
            userRank = rankCtx.first,
            lifetimePoints = rankCtx.second,
            seasonMultiplier = season.bonusMultiplier,
            marketState = market,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (isSignedIn) {
            observeEconomyNotifications()
        }
    }

    private fun observeEconomyNotifications() {
        viewModelScope.launch {
            receivedGifts.collect { gifts ->
                val ids = gifts.map { it.giftId }.filter { it.isNotBlank() }.toSet()
                if (!giftsBaselineCaptured) {
                    if (gifts.isNotEmpty() || _walletExtLoaded.value) {
                        knownReceivedGiftIds = ids
                        giftsBaselineCaptured = true
                    }
                    return@collect
                }
                val newlyArrived = gifts.filter { it.giftId.isNotBlank() && it.giftId !in knownReceivedGiftIds }
                knownReceivedGiftIds = ids
                if (newlyArrived.isNotEmpty() && userSettings.value.notifyGiftReceived) {
                    val latest = newlyArrived.maxByOrNull { it.createdAtMs } ?: return@collect
                    notificationHub.post(
                        message = "Recibiste un regalo de ${latest.senderName} (+${latest.amountPoints} pts).",
                        severity = NotificationSeverity.SUCCESS,
                        dedupKey = "econ_gift_in_${latest.giftId}",
                    )
                }
            }
        }

        viewModelScope.launch {
            auctions.collect { list ->
                val leadingNow = list
                    .filter { it.status == AuctionStatus.ACTIVE && it.bidsCount > 0 && it.highestBidderId == currentUserId }
                    .map { it.auctionId }
                    .toSet()
                if (!auctionsBaselineCaptured) {
                    if (list.isNotEmpty() || _walletExtLoaded.value) {
                        previousLeadingAuctionIds = leadingNow
                        auctionsBaselineCaptured = true
                    }
                    return@collect
                }
                val displacedIds = previousLeadingAuctionIds - leadingNow
                previousLeadingAuctionIds = leadingNow
                if (displacedIds.isNotEmpty() && userSettings.value.notifyAuctionOutbid) {
                    val displacedAuction = list.firstOrNull {
                        it.auctionId in displacedIds && it.status == AuctionStatus.ACTIVE && it.highestBidderId != currentUserId
                    }
                    if (displacedAuction != null) {
                        notificationHub.post(
                            message = "Superaron tu oferta en \"${displacedAuction.title}\". Tus puntos fueron reembolsados.",
                            severity = NotificationSeverity.WARNING,
                            dedupKey = "econ_outbid_${displacedAuction.auctionId}_${displacedAuction.currentBid}",
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            evaluatedMissions.collect { list ->
                if (list.isEmpty()) return@collect
                val claimableNow = list.filter { it.canClaim }.map { "${it.definition.missionId}_${it.periodKey}" }.toSet()
                if (!missionsBaselineCaptured) {
                    previousClaimableMissionIds = claimableNow
                    missionsBaselineCaptured = true
                    return@collect
                }
                val newlyClaimable = claimableNow - previousClaimableMissionIds
                previousClaimableMissionIds = claimableNow
                if (newlyClaimable.isNotEmpty() && userSettings.value.notifyMissionComplete) {
                    val mission = list.firstOrNull { "${it.definition.missionId}_${it.periodKey}" in newlyClaimable }
                    if (mission != null) {
                        notificationHub.post(
                            message = "Misión completada: \"${mission.definition.title}\" (+${mission.effectiveRewardPoints} pts).",
                            severity = NotificationSeverity.SUCCESS,
                            dedupKey = "econ_mission_ready_${mission.definition.missionId}_${mission.periodKey}",
                        )
                    }
                }
            }
        }
    }

    fun updateMissionSnapshot(
        episodesWatched: Int,
        seriesCompleted: Int,
        collectionSize: Int,
        badgesEarned: Int,
    ) {
        val next = MissionProgressSnapshot(
            episodesWatched = episodesWatched.coerceAtLeast(0),
            seriesCompleted = seriesCompleted.coerceAtLeast(0),
            collectionSize = collectionSize.coerceAtLeast(0),
            badgesEarned = badgesEarned.coerceAtLeast(0),
        )
        if (_missionSnapshot.value != next) {
            _missionSnapshot.value = next
        }
    }

    fun updateUserRankContext(rank: EconomicRank, lifetimePoints: Int) {
        val next = rank to lifetimePoints.coerceAtLeast(0)
        if (_userRankContext.value != next) {
            _userRankContext.value = next
        }
    }

    fun selectRankCategory(category: LeaderboardCategory) {
        _selectedRankCategory.value = category
    }

    fun selectAuctionForBids(auctionId: String) {
        _selectedAuctionId.value = if (_selectedAuctionId.value == auctionId) "" else auctionId
    }

    fun syncOwnLeaderboard(
        ownProfile: PublicUserProfile,
        snapshot: UnifiedEconomySnapshot,
        showBalancePublicly: Boolean,
    ) {
        if (!isSignedIn || !_walletExtLoaded.value) return
        val displayName = ownProfile.username.trim()
        if (displayName.isBlank()) return

        val rank = snapshot.rankProgress
        val signature = buildString {
            append(currentUserId).append('|')
            append(displayName).append('|')
            append(ownProfile.handleLower).append('|')
            append(snapshot.lifetimeEarnedPoints).append('|')
            append(snapshot.availablePoints).append('|')
            append(showBalancePublicly).append('|')
            append(rank.prestigeScore).append('|')
            append(snapshot.walletExt.seasonId).append('|')
            append(snapshot.walletExt.seasonPoints).append('|')
            append(snapshot.collectiblesCount).append('|')
            append(snapshot.walletExt.giftsSentPoints).append('|')
            append(snapshot.walletExt.receivedGiftsCount).append('|')
            append(snapshot.walletExt.tradeVolumePoints).append('|')
            append(snapshot.walletExt.equippedTitle).append('|')
            append(snapshot.walletExt.equippedNameColorHex).append('|')
            append(snapshot.walletExt.equippedCardStyleId).append('|')
            append(snapshot.walletExt.activeClubId)
        }
        if (signature == lastSyncedLeaderboardSignature) return
        lastSyncedLeaderboardSignature = signature

        viewModelScope.launch {
            val entry = EconomyLeaderboardEntry(
                userId = currentUserId,
                displayName = displayName,
                handle = ownProfile.handleLower.ifBlank { ownProfile.handle },
                avatarType = ownProfile.avatarType.name,
                avatarValue = ownProfile.avatarValue,
                rank = rank.rank,
                rankLabel = rank.fullLabel,
                lifetimeEarned = snapshot.lifetimeEarnedPoints,
                availableBalance = snapshot.availablePoints,
                publicBalanceSort = if (showBalancePublicly) snapshot.availablePoints else 0,
                showBalancePublicly = showBalancePublicly,
                prestigeScore = rank.prestigeScore,
                seasonId = snapshot.walletExt.seasonId,
                seasonPoints = snapshot.walletExt.seasonPoints,
                collectiblesCount = snapshot.collectiblesCount,
                giftedPointsTotal = snapshot.walletExt.giftsSentPoints,
                receivedGiftsCount = snapshot.walletExt.receivedGiftsCount,
                tradeVolumePoints = snapshot.walletExt.tradeVolumePoints,
                equippedTitle = snapshot.walletExt.equippedTitle,
                equippedNameColorHex = snapshot.walletExt.equippedNameColorHex,
                equippedCardStyleId = snapshot.walletExt.equippedCardStyleId,
                activeClubId = snapshot.walletExt.activeClubId,
                activeClubName = snapshot.walletExt.activeClubName,
                activeClubBadge = snapshot.walletExt.activeClubBadge,
            )
            val result = ledgerRepo.syncLeaderboardEntry(entry)
            if (result.isFailure) {
                lastSyncedLeaderboardSignature = null
            }
        }
    }

    fun claimMission(
        evaluated: EvaluatedMission,
        snapshot: UnifiedEconomySnapshot,
    ) {
        if (!ensureSignedIn("iniciar sesión para reclamar misiones")) return
        runGuarded("Recompensa reclamada: +${evaluated.effectiveRewardPoints} pts") {
            engagementRepo.claimMission(
                userId = currentUserId,
                mission = evaluated.definition,
                periodKey = evaluated.periodKey,
                currentAvailableBalance = snapshot.availablePoints,
                currentLifetimePoints = snapshot.lifetimeEarnedPoints,
                userRank = snapshot.rankProgress.rank,
                effectiveRewardOverride = evaluated.effectiveRewardPoints,
                effectiveSeasonRewardOverride = evaluated.effectiveSeasonPoints,
            )
        }
    }

    fun votePoll(
        poll: CommunityPoll,
        optionId: String,
        votes: Int,
        snapshot: UnifiedEconomySnapshot,
    ) {
        if (!ensureSignedIn("iniciar sesión para votar")) return
        runGuarded("Voto registrado en \"${poll.title}\"") {
            engagementRepo.votePoll(
                userId = currentUserId,
                poll = poll,
                optionId = optionId,
                votesToAdd = votes,
                availableBalance = snapshot.availablePoints,
                currentLifetimePoints = snapshot.lifetimeEarnedPoints,
                seasonId = activeSeason.value.seasonId,
                expectedWalletExtNetDelta = snapshot.walletExt.netAvailableDelta,
            )
        }
    }

    fun joinEvent(
        event: ExclusiveEvent,
        ownProfile: PublicUserProfile,
        predictionNote: String,
        snapshot: UnifiedEconomySnapshot,
    ) {
        if (!ensureSignedIn("iniciar sesión para participar en eventos")) return
        runGuarded("Inscripción confirmada en \"${event.title}\"") {
            engagementRepo.joinEvent(
                userId = currentUserId,
                userName = ownProfile.username,
                userRank = snapshot.rankProgress.rank,
                event = event,
                predictionNote = predictionNote,
                availableBalance = snapshot.availablePoints,
                currentLifetimePoints = snapshot.lifetimeEarnedPoints,
                seasonId = activeSeason.value.seasonId,
                expectedWalletExtNetDelta = snapshot.walletExt.netAvailableDelta,
            )
        }
    }

    fun sendGift(
        ownProfile: PublicUserProfile,
        receiver: PublicUserProfile,
        amountPoints: Int,
        badgeType: GiftBadgeType,
        message: String,
        snapshot: UnifiedEconomySnapshot,
        isSanctioned: Boolean,
        onResult: (Boolean) -> Unit = {},
    ) {
        if (!ensureSignedIn("iniciar sesión para enviar regalos")) {
            onResult(false)
            return
        }
        val quote = EconomyPricingEngine.quoteGift(
            grossAmount = amountPoints,
            market = marketEconomyState.value,
            rank = snapshot.rankProgress.rank,
            lifetimePoints = snapshot.lifetimeEarnedPoints,
        )
        val summaryMsg = if (quote.feeBurned > 0) {
            "Regalo enviado a ${receiver.displayIdentity} (neto +${quote.recipientNet} pts, comisión quemada ${quote.feeBurned} pts)"
        } else {
            "Regalo enviado a ${receiver.displayIdentity}"
        }
        runGuarded(
            successMessage = summaryMsg,
            onResult = onResult,
        ) {
            socialRepo.sendGift(
                senderId = currentUserId,
                senderName = ownProfile.username,
                senderHandle = ownProfile.handleLower.ifBlank { ownProfile.handle },
                receiverId = receiver.userId,
                receiverName = receiver.username,
                receiverHandle = receiver.handleLower.ifBlank { receiver.handle },
                amountPoints = amountPoints,
                badgeType = badgeType,
                message = message,
                senderAvailableBalance = snapshot.availablePoints,
                senderIsSanctioned = isSanctioned,
                policy = economyConfig.value.toGiftLimitPolicy(
                    rank = snapshot.rankProgress.rank,
                    lifetimePoints = snapshot.lifetimeEarnedPoints,
                ),
                seasonId = activeSeason.value.seasonId,
                currentLifetimePoints = snapshot.lifetimeEarnedPoints,
                expectedWalletExtNetDelta = snapshot.walletExt.netAvailableDelta,
                feeBurned = quote.feeBurned,
            ).onSuccess { flagged ->
                if (flagged) {
                    notificationHub.post(
                        message = "Tu transferencia fue enviada y marcada para revisión automática por monto inusual.",
                        severity = NotificationSeverity.WARNING,
                        dedupKey = "econ_gift_flagged_${receiver.userId}_$amountPoints",
                    )
                }
            }.map { Unit }
        }
    }

    fun createClub(
        ownProfile: PublicUserProfile,
        name: String,
        description: String,
        badgeLabel: String,
        accentColorHex: String,
        snapshot: UnifiedEconomySnapshot,
        onResult: (Boolean) -> Unit = {},
    ) {
        if (!ensureSignedIn("iniciar sesión para crear clubes")) {
            onResult(false)
            return
        }
        val quote = EconomyPricingEngine.quoteClubAction(
            baseCost = economyConfig.value.clubCreateCost,
            market = marketEconomyState.value,
            rank = snapshot.rankProgress.rank,
            lifetimePoints = snapshot.lifetimeEarnedPoints,
        )
        runGuarded(
            successMessage = "Club creado correctamente (-${quote.finalCost} pts)",
            onResult = onResult,
        ) {
            socialRepo.createClub(
                ownerId = currentUserId,
                ownerName = ownProfile.username,
                name = name,
                description = description,
                badgeLabel = badgeLabel,
                accentColorHex = accentColorHex,
                createCost = quote.finalCost,
                availableBalance = snapshot.availablePoints,
                seasonId = activeSeason.value.seasonId,
                currentLifetimePoints = snapshot.lifetimeEarnedPoints,
                expectedWalletExtNetDelta = snapshot.walletExt.netAvailableDelta,
            ).map { Unit }
        }
    }

    fun updateClubDetails(
        clubId: String,
        name: String,
        description: String,
        badgeLabel: String,
        accentColorHex: String,
        internalEventNote: String,
        onResult: (Boolean) -> Unit = {},
    ) {
        if (!ensureSignedIn("iniciar sesión para editar clubes")) {
            onResult(false)
            return
        }
        runGuarded(
            successMessage = "Cambios del club guardados",
            onResult = onResult,
        ) {
            socialRepo.updateClubDetails(
                ownerId = currentUserId,
                clubId = clubId,
                name = name,
                description = description,
                badgeLabel = badgeLabel,
                accentColorHex = accentColorHex,
                internalEventNote = internalEventNote,
            )
        }
    }

    fun joinClub(ownProfile: PublicUserProfile, club: CommunityClub) {
        if (!ensureSignedIn("iniciar sesión para unirte a un club")) return
        runGuarded("Te uniste a ${club.name}") {
            socialRepo.joinClub(currentUserId, ownProfile.username, club)
        }
    }

    fun leaveClub(club: CommunityClub) {
        if (!ensureSignedIn("iniciar sesión para gestionar clubes")) return
        runGuarded("Saliste de ${club.name}") {
            socialRepo.leaveClub(currentUserId, club)
        }
    }

    fun expandClub(club: CommunityClub, snapshot: UnifiedEconomySnapshot) {
        if (!ensureSignedIn("iniciar sesión para expandir un club")) return
        val quote = EconomyPricingEngine.quoteClubAction(
            baseCost = economyConfig.value.clubExpandSlotCost,
            market = marketEconomyState.value,
            rank = snapshot.rankProgress.rank,
            lifetimePoints = snapshot.lifetimeEarnedPoints,
        )
        runGuarded("Se agregaron +15 espacios a ${club.name} (-${quote.finalCost} pts)") {
            socialRepo.expandClubSlots(
                ownerId = currentUserId,
                club = club,
                cost = quote.finalCost,
                availableBalance = snapshot.availablePoints,
                seasonId = activeSeason.value.seasonId,
                currentLifetimePoints = snapshot.lifetimeEarnedPoints,
                expectedWalletExtNetDelta = snapshot.walletExt.netAvailableDelta,
            )
        }
    }

    fun placeBid(
        auction: AuctionListing,
        ownProfile: PublicUserProfile,
        bidAmount: Int,
        snapshot: UnifiedEconomySnapshot,
        isSanctioned: Boolean,
    ) {
        if (!ensureSignedIn("iniciar sesión para ofertar en subastas")) return
        runGuarded("Oferta registrada: $bidAmount pts") {
            socialRepo.placeBid(
                auctionId = auction.auctionId,
                bidderId = currentUserId,
                bidderName = ownProfile.username,
                bidAmount = bidAmount,
                availableBalance = snapshot.availablePoints,
                isSanctioned = isSanctioned,
                minIncrementPercent = economyConfig.value.auctionMinIncrementPercent,
                seasonId = activeSeason.value.seasonId,
                currentLifetimePoints = snapshot.lifetimeEarnedPoints,
                expectedWalletExtNetDelta = snapshot.walletExt.netAvailableDelta,
                bidderRank = snapshot.rankProgress.rank,
            )
        }
    }

    fun equipIdentityCosmetic(item: StoreCosmeticItem) {
        if (!ensureSignedIn("iniciar sesión para equipar cosméticos")) return
        val value = item.mediaValue.ifBlank { item.title }
        runGuarded("Equipado: ${item.title}") {
            when (item.category) {
                StoreCategory.TITLE -> ledgerRepo.updateEquippedFlair(currentUserId, equippedTitle = value).map { Unit }
                StoreCategory.NAME_COLOR -> ledgerRepo.updateEquippedFlair(currentUserId, equippedNameColorHex = value).map { Unit }
                StoreCategory.CARD_STYLE -> ledgerRepo.updateEquippedFlair(currentUserId, equippedCardStyleId = value).map { Unit }
                else -> Result.success(Unit)
            }
        }
    }

    fun clearTitle() {
        if (!isSignedIn) return
        runGuarded("Título desequipado") {
            ledgerRepo.updateEquippedFlair(currentUserId, equippedTitle = "").map { Unit }
        }
    }

    fun updateUserSettings(settings: EconomyUserSettings) {
        viewModelScope.launch {
            preferences.updateEconomyUserSettings(settings)
        }
    }

    private fun ensureSignedIn(actionText: String): Boolean {
        if (isSignedIn) return true
        viewModelScope.launch {
            notificationHub.post(
                message = "Necesitas $actionText.",
                severity = NotificationSeverity.WARNING,
                dedupKey = "econ_guest_guard",
            )
        }
        return false
    }

    private fun runGuarded(
        successMessage: String,
        onResult: (Boolean) -> Unit = {},
        block: suspend () -> Result<Unit>,
    ) {
        if (!actionMutex.tryLock()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            var succeeded = false
            try {
                val res = block()
                res.onSuccess {
                    succeeded = true
                    notificationHub.post(
                        message = successMessage,
                        severity = NotificationSeverity.SUCCESS,
                        dedupKey = "econ_ok_${successMessage.hashCode()}",
                    )
                }.onFailure { err ->
                    notificationHub.post(
                        message = err.message ?: "No se pudo completar la operación.",
                        severity = NotificationSeverity.ERROR,
                        dedupKey = "econ_err_${err.message.hashCode()}",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                actionMutex.unlock()
                onResult(succeeded)
            }
        }
    }

    companion object {
        fun factory(
            ledgerRepo: EconomyLedgerRepository,
            engagementRepo: EconomyEngagementRepository,
            socialRepo: EconomySocialRepository,
            communityRepo: CommunityProfileRepository,
            adminRepo: AdminControlRepository,
            preferences: UserPreferencesRepository,
            notificationHub: AppNotificationHub,
            currentUserId: String,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = EconomyHubViewModel(
                ledgerRepo = ledgerRepo,
                engagementRepo = engagementRepo,
                socialRepo = socialRepo,
                communityRepo = communityRepo,
                adminRepo = adminRepo,
                preferences = preferences,
                notificationHub = notificationHub,
                currentUserId = currentUserId,
            ) as T
        }
    }
}
