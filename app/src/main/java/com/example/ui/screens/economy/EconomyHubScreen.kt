package com.example.ui.screens.economy

import androidx.activity.compose.BackHandler
import androidx.annotation.Keep
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.PointsEconomySummary
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.economy.EconomyPricingEngine
import com.example.domain.model.economy.UnifiedEconomySnapshot
import com.example.ui.components.economy.EconomyFloatingHeader
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.backdropSource
import com.example.ui.theme.rememberBackdropCaptureState

@Keep
enum class EconomyTab(val label: String) {
    OVERVIEW("Resumen"),
    RANKINGS("Salón"),
    MISSIONS("Misiones"),
    GIFTS("Regalos"),
    COMMUNITY("Comunidad"),
    CLUBS("Clubes"),
    AUCTIONS("Subastas");

    companion object {
        fun fromKey(raw: String?): EconomyTab =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OVERVIEW
    }
}

@Composable
fun EconomyHubScreen(
    viewModel: EconomyHubViewModel,
    ownProfile: PublicUserProfile,
    baseEconomySummary: PointsEconomySummary,
    ownedItemsCount: Int,
    isSanctioned: Boolean,
    initialTab: EconomyTab = EconomyTab.OVERVIEW,
    onOpenPublicProfile: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val design = LocalAppDesign.current
    val density = LocalDensity.current
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var floatingHeaderHeightPx by remember { mutableIntStateOf(0) }

    val economyBackdrop = rememberBackdropCaptureState(enabled = design.style == AppVisualStyle.GLASSMORPHISM)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val walletExt by viewModel.walletExt.collectAsStateWithLifecycle()
    val walletExtLoaded by viewModel.walletExtLoaded.collectAsStateWithLifecycle()
    val ledger by viewModel.ledgerEntries.collectAsStateWithLifecycle()
    val selectedRankCategory by viewModel.selectedRankCategory.collectAsStateWithLifecycle()
    val rankings by viewModel.rankings.collectAsStateWithLifecycle()
    val activeSeason by viewModel.activeSeason.collectAsStateWithLifecycle()
    val evaluatedMissions by viewModel.evaluatedMissions.collectAsStateWithLifecycle()
    val polls by viewModel.polls.collectAsStateWithLifecycle()
    val userVotes by viewModel.userVotes.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val userEventEntries by viewModel.userEventEntries.collectAsStateWithLifecycle()
    val receivedGifts by viewModel.receivedGifts.collectAsStateWithLifecycle()
    val sentGifts by viewModel.sentGifts.collectAsStateWithLifecycle()
    val dailyGiftLimit by viewModel.dailyGiftLimit.collectAsStateWithLifecycle()
    val clubs by viewModel.clubs.collectAsStateWithLifecycle()
    val memberships by viewModel.userMemberships.collectAsStateWithLifecycle()
    val auctions by viewModel.auctions.collectAsStateWithLifecycle()
    val selectedAuctionId by viewModel.selectedAuctionId.collectAsStateWithLifecycle()
    val selectedAuctionBids by viewModel.selectedAuctionBids.collectAsStateWithLifecycle()
    val communityProfiles by viewModel.communityProfiles.collectAsStateWithLifecycle()
    val economyConfig by viewModel.economyConfig.collectAsStateWithLifecycle()
    val marketState by viewModel.marketEconomyState.collectAsStateWithLifecycle()
    val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val unifiedSnapshot = remember(baseEconomySummary, walletExt, ownedItemsCount, ownProfile.badges.size) {
        UnifiedEconomySnapshot(
            welcomeBonus = baseEconomySummary.welcomeBonus,
            baseAvailablePoints = baseEconomySummary.availablePoints,
            baseLifetimePoints = baseEconomySummary.totalEarned,
            walletExt = walletExt,
            collectiblesCount = ownedItemsCount,
            badgesCount = ownProfile.badges.size,
        )
    }

    LaunchedEffect(unifiedSnapshot.rankProgress.rank, unifiedSnapshot.lifetimeEarnedPoints) {
        viewModel.updateUserRankContext(
            rank = unifiedSnapshot.rankProgress.rank,
            lifetimePoints = unifiedSnapshot.lifetimeEarnedPoints,
        )
    }

    LaunchedEffect(
        ownProfile.watchedEpisodesCount,
        ownProfile.completedCount,
        ownProfile.savedCount,
        ownedItemsCount,
        ownProfile.badges.size,
    ) {
        viewModel.updateMissionSnapshot(
            episodesWatched = ownProfile.watchedEpisodesCount,
            seriesCompleted = ownProfile.completedCount,
            collectionSize = ownProfile.savedCount,
            badgesEarned = (ownedItemsCount + ownProfile.badges.size),
        )
    }

    LaunchedEffect(
        walletExtLoaded,
        ownProfile.username,
        unifiedSnapshot.availablePoints,
        unifiedSnapshot.lifetimeEarnedPoints,
        walletExt.equippedTitle,
        walletExt.equippedNameColorHex,
        walletExt.activeClubId,
        userSettings.showBalancePublicly,
    ) {
        if (viewModel.isSignedIn && walletExtLoaded && ownProfile.username.isNotBlank()) {
            viewModel.syncOwnLeaderboard(
                ownProfile = ownProfile,
                snapshot = unifiedSnapshot,
                showBalancePublicly = userSettings.showBalancePublicly,
            )
        }
    }

    val reduceMotion = userSettings.reduceMotionOverride
    val claimableMissionsCount = remember(evaluatedMissions) { evaluatedMissions.count { it.canClaim } }
    val activeAuctionsCount = remember(auctions) { auctions.count { it.status.name == "ACTIVE" } }

    val contentTopPadding = if (floatingHeaderHeightPx > 0) {
        with(density) { floatingHeaderHeightPx.toDp() } + 6.dp
    } else {
        statusBarTop + 78.dp
    }
    val tabContentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = contentTopPadding,
        bottom = navBarBottom + 24.dp,
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrollable content layer captured behind the translucent floating pill header.
        // Never place EconomyFloatingHeader inside backdropSource to avoid recursive RenderNode loops.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .backdropSource(economyBackdrop),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val dir = if (forward) 1 else -1
                        (fadeIn(tween(190)) + slideInHorizontally(tween(220)) { width -> (width * 0.08f * dir).toInt() }) togetherWith
                            (fadeOut(tween(140)) + slideOutHorizontally(tween(190)) { width -> -(width * 0.06f * dir).toInt() })
                    }
                },
                label = "economy_hub_tab",
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
            ) { tab ->
                when (tab) {
                    EconomyTab.OVERVIEW -> EconomyOverviewTab(
                        snapshot = unifiedSnapshot,
                        activeSeason = activeSeason,
                        marketState = marketState,
                        ledger = ledger,
                        showBalance = userSettings.showBalancePublicly,
                        isSignedIn = viewModel.isSignedIn,
                        claimableMissionsCount = claimableMissionsCount,
                        activeAuctionsCount = activeAuctionsCount,
                        reduceMotion = reduceMotion,
                        contentPadding = tabContentPadding,
                        onNavigateTab = { activeTab = it },
                    )
                    EconomyTab.RANKINGS -> EconomyRankingsTab(
                        selectedCategory = selectedRankCategory,
                        entries = rankings,
                        currentUserId = viewModel.currentUserId,
                        contentPadding = tabContentPadding,
                        onSelectCategory = viewModel::selectRankCategory,
                        onOpenProfile = onOpenPublicProfile,
                    )
                    EconomyTab.MISSIONS -> EconomyMissionsTab(
                        missions = evaluatedMissions,
                        isBusy = isBusy,
                        isSignedIn = viewModel.isSignedIn,
                        reduceMotion = reduceMotion,
                        contentPadding = tabContentPadding,
                        onClaim = { viewModel.claimMission(it, unifiedSnapshot) },
                    )
                    EconomyTab.GIFTS -> EconomyGiftsTab(
                        currentUserId = viewModel.currentUserId,
                        isSignedIn = viewModel.isSignedIn,
                        availableBalance = unifiedSnapshot.availablePoints,
                        policy = economyConfig.toGiftLimitPolicy(
                            rank = unifiedSnapshot.rankProgress.rank,
                            lifetimePoints = unifiedSnapshot.lifetimeEarnedPoints,
                        ),
                        marketState = marketState,
                        userRank = unifiedSnapshot.rankProgress.rank,
                        lifetimePoints = unifiedSnapshot.lifetimeEarnedPoints,
                        dailyLimit = dailyGiftLimit,
                        communityProfiles = communityProfiles,
                        receivedGifts = receivedGifts,
                        sentGifts = sentGifts,
                        isBusy = isBusy,
                        reduceMotion = reduceMotion,
                        contentPadding = tabContentPadding,
                        onSendGift = { receiver, amount, badge, message, onResult ->
                            viewModel.sendGift(
                                ownProfile = ownProfile,
                                receiver = receiver,
                                amountPoints = amount,
                                badgeType = badge,
                                message = message,
                                snapshot = unifiedSnapshot,
                                isSanctioned = isSanctioned,
                                onResult = onResult,
                            )
                        },
                    )
                    EconomyTab.COMMUNITY -> EconomyCommunityTab(
                        polls = polls,
                        userVotes = userVotes,
                        events = events,
                        userEventEntries = userEventEntries,
                        userRank = unifiedSnapshot.rankProgress.rank,
                        isSignedIn = viewModel.isSignedIn,
                        isBusy = isBusy,
                        reduceMotion = reduceMotion,
                        contentPadding = tabContentPadding,
                        onVote = { poll, optionId, votes ->
                            viewModel.votePoll(poll, optionId, votes, unifiedSnapshot)
                        },
                        onJoinEvent = { event, note ->
                            viewModel.joinEvent(event, ownProfile, note, unifiedSnapshot)
                        },
                    )
                    EconomyTab.CLUBS -> {
                        val createQuote = remember(economyConfig.clubCreateCost, marketState, unifiedSnapshot.rankProgress.rank, unifiedSnapshot.lifetimeEarnedPoints) {
                            EconomyPricingEngine.quoteClubAction(
                                baseCost = economyConfig.clubCreateCost,
                                market = marketState,
                                rank = unifiedSnapshot.rankProgress.rank,
                                lifetimePoints = unifiedSnapshot.lifetimeEarnedPoints,
                            )
                        }
                        val expandQuote = remember(economyConfig.clubExpandSlotCost, marketState, unifiedSnapshot.rankProgress.rank, unifiedSnapshot.lifetimeEarnedPoints) {
                            EconomyPricingEngine.quoteClubAction(
                                baseCost = economyConfig.clubExpandSlotCost,
                                market = marketState,
                                rank = unifiedSnapshot.rankProgress.rank,
                                lifetimePoints = unifiedSnapshot.lifetimeEarnedPoints,
                            )
                        }
                        EconomyClubsTab(
                            clubs = clubs,
                            memberships = memberships,
                            currentUserId = viewModel.currentUserId,
                            createCost = createQuote.finalCost,
                            expandCost = expandQuote.finalCost,
                            createQuote = createQuote,
                            expandQuote = expandQuote,
                            isSignedIn = viewModel.isSignedIn,
                            isBusy = isBusy,
                            reduceMotion = reduceMotion,
                            contentPadding = tabContentPadding,
                            onCreateClub = { name, desc, badge, hex, onResult ->
                                viewModel.createClub(ownProfile, name, desc, badge, hex, unifiedSnapshot, onResult)
                            },
                            onUpdateClub = { clubId, name, desc, badge, hex, note, onResult ->
                                viewModel.updateClubDetails(clubId, name, desc, badge, hex, note, onResult)
                            },
                            onJoinClub = { viewModel.joinClub(ownProfile, it) },
                            onLeaveClub = { viewModel.leaveClub(it) },
                            onExpandClub = { viewModel.expandClub(it, unifiedSnapshot) },
                        )
                    }
                    EconomyTab.AUCTIONS -> EconomyAuctionsTab(
                        auctions = auctions,
                        selectedAuctionBids = selectedAuctionBids,
                        selectedAuctionId = selectedAuctionId,
                        currentUserId = viewModel.currentUserId,
                        availableBalance = unifiedSnapshot.availablePoints,
                        minIncrementPercent = economyConfig.auctionMinIncrementPercent,
                        marketState = marketState,
                        userRank = unifiedSnapshot.rankProgress.rank,
                        lifetimePoints = unifiedSnapshot.lifetimeEarnedPoints,
                        isSignedIn = viewModel.isSignedIn,
                        isBusy = isBusy,
                        reduceMotion = reduceMotion,
                        contentPadding = tabContentPadding,
                        onToggleBids = viewModel::selectAuctionForBids,
                        onPlaceBid = { auction, amount ->
                            viewModel.placeBid(
                                auction = auction,
                                ownProfile = ownProfile,
                                bidAmount = amount,
                                snapshot = unifiedSnapshot,
                                isSanctioned = isSanctioned,
                            )
                        },
                    )
                }
            }
        }

        // Translucent floating top pill bar overlaid over the scrolling backdrop.
        EconomyFloatingHeader(
            activeTab = activeTab,
            onSelectTab = { activeTab = it },
            onBack = onBack,
            claimableMissionsCount = claimableMissionsCount,
            activeAuctionsCount = activeAuctionsCount,
            reduceMotion = reduceMotion,
            backdropCapture = economyBackdrop,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { floatingHeaderHeightPx = it.height },
        )
    }
}
