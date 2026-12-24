package com.example.ui.screens.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WorkspacePremium
import com.example.domain.model.economy.RankCalculator
import com.example.ui.components.economy.EconomicRankBadge
import com.example.ui.components.economy.formatEconomyPoints
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.firebase.CommunityLoadState
import com.example.domain.model.EventCtaType
import com.example.domain.model.GenreAffinityCalculator
import com.example.domain.model.GlobalEventAnnouncement
import com.example.domain.model.MediaSourceType
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.WatchStatus
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.components.GlobalEventsBannerStrip
import com.example.ui.components.ModularFramedAvatar
import com.example.ui.components.PointsProgressDialog
import com.example.ui.components.ProfileBannerAudioPlayer
import com.example.ui.components.ProfileBannerBackdrop
import com.example.ui.components.ProfileGenreTasteSection
import com.example.ui.components.ProfileHeroShowcaseCard
import com.example.ui.components.ProfilePinnedShowcaseSection
import com.example.ui.components.ProfileRecentActivityCard
import com.example.ui.components.ProfileStatsSection
import com.example.ui.components.PublicLibraryBrowserSheet
import com.example.ui.components.PublicLibraryCarouselRow
import com.example.ui.components.PublicLibraryViewAllButton
import com.example.ui.components.toPublicLibraryEntry
import com.example.ui.theme.FrostedBackdropOverlay
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import kotlinx.coroutines.launch

private enum class ProfileHubTab(val labelRes: Int) {
    MY_PROFILE(R.string.profile_tab_me),
    STORE(R.string.profile_tab_store),
    INVENTORY(R.string.profile_tab_inventory),
    COMMUNITY(R.string.profile_tab_community),
}

@Composable
fun ProfileHubScreen(
    viewModel: ProfileViewModel,
    onOpenAdminConsole: () -> Unit,
    onOpenPublicProfile: (String) -> Unit,
    onOpenAnime: (String) -> Unit,
    onOpenStats: () -> Unit = {},
    onOpenEconomyHub: (com.example.ui.screens.economy.EconomyTab) -> Unit = {},
    onEventCtaClick: ((GlobalEventAnnouncement) -> Unit)? = null,
    contentBottomPadding: Dp,
    contentStartPadding: Dp = 0.dp,
    scrollToTopSignal: Int = 0,
) {
    val presetTheme = LocalArcticTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val ownProfile by viewModel.ownProfile.collectAsStateWithLifecycle()
    val ownSavedAnime by viewModel.ownSavedAnime.collectAsStateWithLifecycle()
    val communityUsersState by viewModel.communityUsersState.collectAsStateWithLifecycle()
    val storeCatalog by viewModel.storeCatalog.collectAsStateWithLifecycle()
    val allCatalogItems by viewModel.allCatalogItems.collectAsStateWithLifecycle()
    val walletState by viewModel.walletState.collectAsStateWithLifecycle()
    val economySummary by viewModel.economySummary.collectAsStateWithLifecycle()
    val economyConfig by viewModel.economyConfig.collectAsStateWithLifecycle()
    val ownWalletExt by viewModel.ownWalletExt.collectAsStateWithLifecycle()
    val ownEconomyStats by viewModel.ownEconomyStats.collectAsStateWithLifecycle()
    val adminAccess by viewModel.adminAccess.collectAsStateWithLifecycle()
    val activeGlobalEvents by viewModel.activeGlobalEvents.collectAsStateWithLifecycle()
    val pendingGiftBannerGrant by viewModel.pendingGiftBannerGrant.collectAsStateWithLifecycle()
    val ownBanRecord by viewModel.ownBanRecord.collectAsStateWithLifecycle()
    val profileSyncStatus by viewModel.profileSyncStatus.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val isStoreBusy by viewModel.isStoreBusy.collectAsStateWithLifecycle()
    val activeBan = ownBanRecord?.takeIf { it.isActiveAt() }
    val storeBlocked = activeBan != null && activeBan.blocksStoreAccess && !adminAccess.isSuperAdmin

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedStoreCategory by remember { mutableStateOf(StoreCategory.ALL) }
    val storeVideoSlots = remember { mutableStateListOf<String>() }
    var selectedLibraryStatus by remember { mutableStateOf<WatchStatus?>(null) }

    var showEditSheet by remember { mutableStateOf(false) }
    var showPointsPopup by remember { mutableStateOf(false) }
    var showLibrarySheet by remember { mutableStateOf(false) }
    var pendingPurchaseItem by remember { mutableStateOf<StoreCosmeticItem?>(null) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    val authCancelledMessage = stringResource(R.string.auth_error_cancelled)
    val isBannerAudioMutedState by viewModel.isBannerAudioMuted.collectAsStateWithLifecycle()
    val isBannerAudioMuted = isBannerAudioMutedState ?: true

    val handleEventCtaLocally: (GlobalEventAnnouncement) -> Unit = { event ->
        when (event.ctaType) {
            EventCtaType.STORE -> selectedTab = ProfileHubTab.STORE.ordinal
            EventCtaType.PROFILE -> selectedTab = ProfileHubTab.MY_PROFILE.ordinal
            EventCtaType.ANIME, EventCtaType.EXTERNAL_URL -> onEventCtaClick?.invoke(event)
            EventCtaType.NONE -> Unit
        }
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val supportsRealtimeBlur = com.example.ui.theme.rememberSupportsRealtimeBlur()
    val backdropLayer = if (supportsRealtimeBlur) rememberGraphicsLayer() else null
    var rootOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }
    var pillOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }
    var adminOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }
    var pointsOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }

    val design = com.example.ui.theme.LocalAppDesign.current
    val isNeo = design.style == com.example.ui.theme.AppVisualStyle.NEOBRUTALISM
    val glassTint = if (isNeo) {
        design.colors.floatingGlassTint
    } else {
        presetTheme.glassSurfaceElevated.copy(alpha = if (supportsRealtimeBlur) 0.44f else 0.80f)
    }
    val glassBorderBrush = if (isNeo) {
        Brush.verticalGradient(colors = listOf(design.colors.border, design.colors.border))
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.24f),
                presetTheme.glassBorder.copy(alpha = 0.55f),
            ),
        )
    }

    val profileListState = rememberLazyListState()
    val storeListState = rememberLazyListState()
    val inventoryListState = rememberLazyListState()
    val communityListState = rememberLazyListState()

    val activeHubTab = ProfileHubTab.entries[selectedTab]
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            when (activeHubTab) {
                ProfileHubTab.MY_PROFILE -> profileListState.animateScrollToItem(0)
                ProfileHubTab.STORE -> storeListState.animateScrollToItem(0)
                ProfileHubTab.INVENTORY -> inventoryListState.animateScrollToItem(0)
                ProfileHubTab.COMMUNITY -> communityListState.animateScrollToItem(0)
            }
        }
    }
    val haptics = LocalHapticFeedback.current
    var isHeaderDocked by remember { mutableStateOf(false) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    val canAutoDock = activeHubTab == ProfileHubTab.MY_PROFILE &&
        !showEditSheet &&
        !showPointsPopup &&
        !showLibrarySheet &&
        pendingPurchaseItem == null
    val isProfileScrolling = profileListState.isScrollInProgress

    // Immediately restore top bar when leaving MY_PROFILE or opening a dialog/sheet
    LaunchedEffect(canAutoDock) {
        if (!canAutoDock) {
            isHeaderDocked = false
        }
    }

    // Slide tab pill and points badge into the right-edge panel after 3s without touch/scroll
    LaunchedEffect(canAutoDock, isHeaderDocked, isProfileScrolling, interactionNonce) {
        if (canAutoDock && !isHeaderDocked && !isProfileScrolling) {
            delay(3000L)
            isHeaderDocked = true
        }
    }

    val dockProgress by animateFloatAsState(
        targetValue = if (isHeaderDocked) 1f else 0f,
        animationSpec = if (isHeaderDocked) {
            tween(durationMillis = 740, easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f))
        } else {
            tween(durationMillis = 560, easing = CubicBezierEasing(0.18f, 0.92f, 0.28f, 1.0f))
        },
        label = "profile_header_dock_progress",
    )

    // Proactively warm own banner (head chunk only) and up to 2 top Store video banners
    LaunchedEffect(ownProfile.bannerType, ownProfile.bannerValue) {
        if (ownProfile.bannerType == MediaSourceType.HTTPS_URL &&
            com.example.core.media.ProfileMediaFormatUtils.isVideoUrl(ownProfile.bannerValue)
        ) {
            com.example.core.media.BannerMediaCache.prefetchBannerAsync(
                context = context,
                rawUrl = ownProfile.bannerValue,
                isHighPriority = true,
            )
        }
    }
    LaunchedEffect(storeCatalog) {
        storeCatalog
            .filter { it.active }
            .sortedWith(
                compareByDescending<StoreCosmeticItem> { it.featured }
                    .thenBy { it.pricePoints },
            )
            .mapNotNull { item ->
                when {
                    item.category == StoreCategory.BANNER &&
                        item.mediaType == MediaSourceType.HTTPS_URL &&
                        com.example.core.media.ProfileMediaFormatUtils.isVideoUrl(item.mediaValue) -> item.mediaValue
                    item.category == StoreCategory.BUNDLE &&
                        item.bundleConfig.includeBanner &&
                        item.bundleConfig.bannerType == MediaSourceType.HTTPS_URL &&
                        com.example.core.media.ProfileMediaFormatUtils.isVideoUrl(item.bundleConfig.bannerValue) -> item.bundleConfig.bannerValue
                    else -> null
                }
            }
            .distinct()
            .take(2)
            .forEach { url ->
                com.example.core.media.BannerMediaCache.prefetchBannerAsync(
                    context = context,
                    rawUrl = url,
                    isHighPriority = false,
                )
            }
    }

    ProfileBannerAudioPlayer(
        audioConfig = ownProfile.bannerAudio,
        enabled = activeHubTab == ProfileHubTab.MY_PROFILE &&
            !showEditSheet &&
            pendingPurchaseItem == null &&
            isBannerAudioMutedState != null,
        muted = isBannerAudioMuted,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOriginInWindow = it.positionInWindow() }
            .pointerInput(canAutoDock, isHeaderDocked) {
                if (canAutoDock && !isHeaderDocked) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            if (event.changes.any {
                                    it.changedToDownIgnoreConsumed() || it.changedToUpIgnoreConsumed()
                                }
                            ) {
                                interactionNonce++
                            }
                        }
                    }
                }
            },
    ) {
        // Scrollable content fills the entire screen so items glide underneath the floating top bar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (backdropLayer != null) {
                        Modifier.drawWithContent {
                            backdropLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(backdropLayer)
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(start = contentStartPadding)) {
            AnimatedContent(
                targetState = ProfileHubTab.entries[selectedTab],
                transitionSpec = {
                    fadeIn(animationSpec = tween(durationMillis = 190))
                        .togetherWith(fadeOut(animationSpec = tween(durationMillis = 140)))
                },
                label = "profile_hub_tab_transition",
            ) { activeTab ->
                val listState = when (activeTab) {
                    ProfileHubTab.MY_PROFILE -> profileListState
                    ProfileHubTab.STORE -> storeListState
                    ProfileHubTab.INVENTORY -> inventoryListState
                    ProfileHubTab.COMMUNITY -> communityListState
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("profile_hub_list"),
                    contentPadding = if (activeTab == ProfileHubTab.MY_PROFILE) {
                        PaddingValues(
                            top = 0.dp,
                            bottom = contentBottomPadding + 20.dp,
                        )
                    } else {
                        PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = statusBarTopPadding + 74.dp,
                            bottom = contentBottomPadding + 20.dp,
                        )
                    },
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (activeTab) {
                        ProfileHubTab.MY_PROFILE -> {
                            // 1. Unified Edge-to-Edge Hero Showcase (banner flows behind top bar)
                            item(key = "own_hero") {
                                ProfileHeroShowcaseCard(
                                    profile = ownProfile,
                                    isOwnProfile = true,
                                    isGuest = viewModel.isGuest,
                                    onEditClick = { showEditSheet = true },
                                    onOpenStoreClick = {
                                        selectedTab = ProfileHubTab.INVENTORY.ordinal
                                    },
                                    onConnectGoogleClick = {
                                        if (isSigningIn) return@ProfileHeroShowcaseCard
                                        authError = null
                                        isSigningIn = true
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = {
                                                scope.launch {
                                                    viewModel.clearSkippedAuthOnSignIn()
                                                    isSigningIn = false
                                                }
                                            },
                                            onAuthError = { msg ->
                                                isSigningIn = false
                                                authError = msg
                                            },
                                            scope = scope,
                                            onAuthCancelled = {
                                                isSigningIn = false
                                                authError = authCancelledMessage
                                            },
                                        )
                                    },
                                    isConnectingGoogle = isSigningIn,
                                    authError = authError,
                                    isAudioMuted = isBannerAudioMuted,
                                    onToggleAudioMute = { viewModel.toggleBannerAudioMuted() },
                                    isKnownAdmin = adminAccess.hasAnyAccess,
                                    topInsetPadding = statusBarTopPadding + 74.dp,
                                )
                            }

                            if (profileSyncStatus !is ProfileSyncStatus.Idle && !viewModel.isGuest) {
                                item(key = "own_profile_sync_status") {
                                    val (msg, accent) = when (profileSyncStatus) {
                                        is ProfileSyncStatus.Syncing -> "Sincronizando perfil con la nube…" to KoriPalette.BadgeAmber
                                        is ProfileSyncStatus.Synced -> "Perfil sincronizado en la nube" to KoriPalette.BadgeEmerald
                                        is ProfileSyncStatus.Error -> "Sin guardar en la nube: ${(profileSyncStatus as ProfileSyncStatus.Error).message}" to KoriPalette.ErrorRed
                                        ProfileSyncStatus.Idle -> "" to KoriPalette.TextMuted
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .testTag("profile_sync_status_chip"),
                                        shape = RoundedCornerShape(14.dp),
                                        color = accent.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = msg,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = accent,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (profileSyncStatus is ProfileSyncStatus.Error) {
                                                Spacer(Modifier.width(8.dp))
                                                Surface(
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { viewModel.retryPendingProfileSync() }
                                                        .testTag("profile_sync_retry_btn"),
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = KoriPalette.ErrorRed.copy(alpha = 0.2f),
                                                    border = BorderStroke(1.dp, KoriPalette.ErrorRed.copy(alpha = 0.6f)),
                                                ) {
                                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                                        Text("Reintentar", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = KoriPalette.ErrorRed)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (activeGlobalEvents.isNotEmpty()) {
                                item(key = "own_global_events") {
                                    GlobalEventsBannerStrip(
                                        events = activeGlobalEvents,
                                        isSignedIn = !viewModel.isGuest,
                                        location = com.example.domain.model.EventDisplayLocation.PROFILE,
                                        onEventCtaClick = handleEventCtaLocally,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }

                            // 2. Estadísticas (4 compact metric tiles)
                            item(key = "own_stats") {
                                ProfileStatsSection(
                                    profile = ownProfile,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }

                            // 2b. Hub de Economía (3 dimensiones: Disponibles, Históricos, Prestigio)
                            item(key = "own_economy_hub_card") {
                                val lifetimePts = maxOf(
                                    economySummary.totalEarned,
                                    ownEconomyStats?.lifetimeEarned ?: 0,
                                )
                                val rankProg = remember(lifetimePts, ownWalletExt, walletState.ownedItemIds.size) {
                                    RankCalculator.computeProgress(
                                        lifetimePoints = lifetimePts,
                                        collectiblesCount = walletState.ownedItemIds.size,
                                        badgesCount = ownEconomyStats?.receivedGiftsCount ?: 0,
                                        seasonPoints = ownWalletExt.seasonPoints,
                                        giftedPointsTotal = ownWalletExt.giftsSentPoints,
                                    )
                                }
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clickable { onOpenEconomyHub(com.example.ui.screens.economy.EconomyTab.OVERVIEW) }
                                        .testTag("profile_economy_hub_card"),
                                    contentPadding = PaddingValues(14.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.WorkspacePremium,
                                                    contentDescription = "Economía y prestigio",
                                                    tint = design.colors.primaryAccent,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                                Text(
                                                    text = "Economía y prestigio",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = design.colors.textPrimary,
                                                )
                                            }
                                            EconomicRankBadge(
                                                rank = rankProg.rank,
                                                label = rankProg.fullLabel,
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column {
                                                Text(
                                                    text = "Disponibles",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = design.colors.textSecondary,
                                                )
                                                Text(
                                                    text = "${formatEconomyPoints(economySummary.availablePoints)} pts",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = design.colors.primaryAccent,
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "Históricos",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = design.colors.textSecondary,
                                                )
                                                Text(
                                                    text = "${formatEconomyPoints(lifetimePts)} pts",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = design.colors.textPrimary,
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = "Prestigio",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = design.colors.textSecondary,
                                                )
                                                Text(
                                                    text = formatEconomyPoints(rankProg.prestigeScore),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFA78BFA),
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = if (ownWalletExt.equippedTitle.isNotBlank()) {
                                                    "Título: ${ownWalletExt.equippedTitle}"
                                                } else {
                                                    "Misiones, regalos, clubes y subastas"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = design.colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.ChevronRight,
                                                contentDescription = "Abrir hub de economía",
                                                tint = design.colors.textSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. Vitrina Pública (Top Favoritos Fijados)
                            item(key = "own_pinned") {
                                ProfilePinnedShowcaseSection(
                                    pinnedFavorites = ownProfile.pinnedFavorites,
                                    isOwnProfile = true,
                                    onOpenAnime = onOpenAnime,
                                    onEditFavorites = { showEditSheet = true },
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }

                            // 4. Estado Actual & Actividad Reciente
                            item(key = "own_activity") {
                                ProfileRecentActivityCard(
                                    profile = ownProfile,
                                    onClick = onOpenStats,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }

                            // 5. Gráfica de Géneros Favoritos (solo géneros reales normalizados)
                            val ownGenreStats = GenreAffinityCalculator.sanitizeGenreStats(ownProfile.genreStats)
                            if (ownGenreStats.isNotEmpty()) {
                                item(key = "own_genre_chart") {
                                    ProfileGenreTasteSection(
                                        genreStats = ownGenreStats,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }

                            // 6. Public Library Preview
                            val visibleAllowedForHeader = ownProfile.visibleStatuses.map { it.name }.toSet()
                            val visibleSavedCount = ownSavedAnime.count { it.watchStatus in visibleAllowedForHeader }
                            item(key = "own_library_header") {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.public_library_section),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = KoriPalette.TextPrimary,
                                            )
                                            Text(
                                                text = if (ownProfile.showPublicLibrary) "Visible" else "Privada",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (ownProfile.showPublicLibrary) KoriPalette.BadgeEmerald else KoriPalette.TextMuted,
                                            )
                                        }
                                        if (ownProfile.showPublicLibrary && visibleSavedCount > 0) {
                                            PublicLibraryViewAllButton(
                                                totalCount = visibleSavedCount,
                                                onClick = { showLibrarySheet = true },
                                            )
                                        }
                                    }

                                    if (ownProfile.showPublicLibrary && ownSavedAnime.isNotEmpty()) {
                                        val visibleAllowed = remember(ownProfile.visibleStatuses) {
                                            ownProfile.visibleStatuses.map { it.name }.toSet()
                                        }
                                        val visibleList = remember(ownSavedAnime, visibleAllowed) {
                                            ownSavedAnime.filter { it.watchStatus in visibleAllowed }
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            item {
                                                OwnLibraryChip(
                                                    label = "Todo (${visibleList.size})",
                                                    selected = selectedLibraryStatus == null,
                                                    onClick = { selectedLibraryStatus = null },
                                                )
                                            }
                                            items(ownProfile.visibleStatuses) { st ->
                                                val count = visibleList.count { it.watchStatus == st.name }
                                                OwnLibraryChip(
                                                    label = "${st.label} ($count)",
                                                    selected = selectedLibraryStatus == st,
                                                    onClick = { selectedLibraryStatus = st },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (!ownProfile.showPublicLibrary) {
                                item(key = "own_library_private") {
                                    GlassCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        contentPadding = PaddingValues(16.dp),
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = KoriPalette.TextSecondary)
                                            Text(
                                                text = "Tu biblioteca está oculta para otros usuarios. Puedes activarla desde Editar perfil.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = KoriPalette.TextSecondary,
                                            )
                                        }
                                    }
                                }
                            } else if (ownSavedAnime.isEmpty()) {
                                item(key = "own_library_empty") {
                                    GlassCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        contentPadding = PaddingValues(18.dp),
                                    ) {
                                        Text(
                                            text = "Agrega series a Mi Lista para mostrarlas en tu vitrina pública.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = KoriPalette.TextSecondary,
                                        )
                                    }
                                }
                            } else {
                                val visibleAllowed = ownProfile.visibleStatuses.map { it.name }.toSet()
                                val filteredEntries = ownSavedAnime
                                    .filter { it.watchStatus in visibleAllowed }
                                    .filter { selectedLibraryStatus == null || it.watchStatus == selectedLibraryStatus?.name }
                                    .map { it.toPublicLibraryEntry() }
                                item(key = "own_library_row") {
                                    if (filteredEntries.isEmpty()) {
                                        GlassCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp),
                                            contentPadding = PaddingValues(16.dp),
                                        ) {
                                            Text(
                                                text = "Sin títulos en esta categoría.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = KoriPalette.TextSecondary,
                                            )
                                        }
                                    } else {
                                        PublicLibraryCarouselRow(
                                            items = filteredEntries,
                                            onOpenAnime = onOpenAnime,
                                            onOpenAll = { showLibrarySheet = true },
                                            cardTestTagPrefix = "own_library_preview",
                                        )
                                    }
                                }
                            }
                        }

                ProfileHubTab.STORE -> {
                    if (activeGlobalEvents.isNotEmpty()) {
                        item(key = "store_global_events") {
                            GlobalEventsBannerStrip(
                                events = activeGlobalEvents,
                                isSignedIn = !viewModel.isGuest,
                                location = com.example.domain.model.EventDisplayLocation.STORE,
                                onEventCtaClick = handleEventCtaLocally,
                            )
                        }
                    }
                    val grant = pendingGiftBannerGrant
                    if (grant != null) {
                        item(key = "store_admin_gift_banner") {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = tween(durationMillis = 220),
                                        fadeOutSpec = tween(durationMillis = 180),
                                        placementSpec = tween(durationMillis = 220),
                                    )
                                    .testTag("store_admin_gift_banner"),
                                shape = RoundedCornerShape(18.dp),
                                borderColor = KoriPalette.BadgeAmber.copy(alpha = 0.5f),
                                contentPadding = PaddingValues(
                                    start = 14.dp,
                                    top = 8.dp,
                                    bottom = 12.dp,
                                    end = 4.dp,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(top = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = "Regalo recibido en tu cuenta",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = KoriPalette.BadgeAmber,
                                        )
                                        Text(
                                            text = buildString {
                                                if (grant.bonusPoints > 0) append("+${grant.bonusPoints} pts bonus")
                                                if (grant.bonusPoints > 0 && grant.giftedItemIds.isNotEmpty()) append(" • ")
                                                if (grant.giftedItemIds.isNotEmpty()) append("${grant.giftedItemIds.size} cosméticos desbloqueados")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = KoriPalette.TextPrimary,
                                        )
                                        grant.displayGiftNote?.let { giftNote ->
                                            Text(
                                                text = giftNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = KoriPalette.TextSecondary,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.dismissGiftBanner(grant) },
                                        modifier = Modifier.testTag("store_admin_gift_banner_dismiss"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.store_gift_banner_dismiss),
                                            tint = KoriPalette.TextSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (storeBlocked) {
                        item(key = "store_restricted_banner") {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("store_restricted_banner"),
                                shape = RoundedCornerShape(18.dp),
                                borderColor = KoriPalette.ErrorRed.copy(alpha = 0.55f),
                                contentPadding = PaddingValues(12.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "Tienda y canjes restringidos (${activeBan?.effectiveSanctionLevel?.label ?: "Sanción"})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = KoriPalette.ErrorRed,
                                    )
                                    Text(
                                        text = activeBan?.reason?.takeIf { it.isNotBlank() }
                                            ?: "Tu cuenta tiene una restricción temporal para comprar o canjear artículos.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = KoriPalette.TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                    storeCatalogHubItems(
                        ownProfile = ownProfile,
                        catalog = storeCatalog,
                        economy = economySummary,
                        economyConfig = economyConfig,
                        selectedCategory = selectedStoreCategory,
                        onSelectCategory = { selectedStoreCategory = it },
                        isStoreBusy = isStoreBusy,
                        storeBlocked = storeBlocked,
                        onPurchaseOrEquip = { item ->
                            val owned = viewModel.isItemOwned(item, walletState)
                            val canAfford = !storeBlocked && economySummary.availablePoints >= item.pricePoints
                            if (!owned && item.pricePoints > 0 && canAfford) {
                                pendingPurchaseItem = item
                            } else {
                                viewModel.purchaseStoreItem(item)
                            }
                        },
                        onUnequipCategory = viewModel::unequipStoreCategory,
                        isItemOwned = { item -> viewModel.isItemOwned(item, walletState) },
                        isItemEquipped = { item -> viewModel.isItemEquipped(item, ownProfile) },
                        activeVideoSlots = storeVideoSlots,
                    )
                }

                ProfileHubTab.INVENTORY -> {
                    inventoryHubItems(
                        ownProfile = ownProfile,
                        catalog = allCatalogItems,
                        isStoreBusy = isStoreBusy,
                        onEquipOwned = viewModel::equipStoreItem,
                        onUnequipCategory = viewModel::unequipStoreCategory,
                        onApplyAdjustments = viewModel::saveCustomizationAdjustments,
                        isItemOwned = { item -> viewModel.isItemOwned(item, walletState) },
                        isItemEquipped = { item -> viewModel.isItemEquipped(item, ownProfile) },
                    )
                }

                ProfileHubTab.COMMUNITY -> {
                    item(key = "community_search") {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = viewModel::updateSearchQuery,
                            placeholder = {
                                Text(
                                    text = "Buscar usuarios…",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = presetTheme.primaryAccent,
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("community_search_input"),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = presetTheme.primaryAccent,
                                unfocusedBorderColor = presetTheme.glassBorder,
                                focusedTextColor = KoriPalette.TextPrimary,
                                unfocusedTextColor = KoriPalette.TextPrimary,
                                focusedContainerColor = presetTheme.glassSurface,
                                unfocusedContainerColor = presetTheme.glassSurface,
                            ),
                        )
                    }

                    item(key = "community_header") {
                        val memberCount = (communityUsersState as? CommunityLoadState.Success)?.data?.size
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Comunidad",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = KoriPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (memberCount != null && memberCount > 0) {
                                Text(
                                    text = if (memberCount == 1) "1 miembro" else "$memberCount miembros",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KoriPalette.TextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    when (val st = communityUsersState) {
                        is CommunityLoadState.Loading -> {
                            item(key = "community_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(color = presetTheme.primaryAccent)
                                }
                            }
                        }

                        is CommunityLoadState.Error -> {
                            item(key = "community_error") {
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(18.dp),
                                ) {
                                    Text(
                                        text = st.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = KoriPalette.ErrorRed,
                                    )
                                }
                            }
                        }

                        is CommunityLoadState.Success -> {
                            if (st.data.isEmpty()) {
                                item(key = "community_empty") {
                                    GlassCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(20.dp),
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PersonSearch,
                                                contentDescription = null,
                                                tint = presetTheme.primaryAccent,
                                            )
                                            Text(
                                                text = "Aún no hay perfiles públicos que coincidan con tu búsqueda.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = KoriPalette.TextSecondary,
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(st.data, key = { it.userId }) { user ->
                                    CommunityUserCard(
                                        user = user,
                                        onClick = { onOpenPublicProfile(user.userId) },
                                    )
                                }
                            }
                    }
                }
            }
            }
        }
        }
        }
        }

        // Floating Translucent Blurred Top Bar Overlay (smoothly glides into the right-edge panel)
        val headerInteractive = dockProgress < 0.35f
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = contentStartPadding)
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = size.width * 0.96f * dockProgress
                        translationY = 12.dp.toPx() * dockProgress
                        scaleX = 1f - 0.16f * dockProgress
                        scaleY = 1f - 0.24f * dockProgress
                        transformOrigin = TransformOrigin(1f, 0.5f)
                        alpha = (1f - ((dockProgress - 0.35f) / 0.62f).coerceIn(0f, 1f))
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .onGloballyPositioned { pillOriginInWindow = it.positionInWindow() }
                        .clip(design.shapes.pill),
                ) {
                    FrostedBackdropOverlay(
                        backdropLayer = backdropLayer,
                        rootOriginInWindow = { rootOriginInWindow },
                        targetOriginInWindow = { pillOriginInWindow },
                        tintColor = glassTint,
                        borderBrush = glassBorderBrush,
                        shape = design.shapes.pill,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(rememberScrollState())
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProfileHubTab.entries.forEachIndexed { idx, tab ->
                            val active = selectedTab == idx
                            val pillBg by animateColorAsState(
                                targetValue = if (active) {
                                    presetTheme.primaryAccent.copy(alpha = 0.88f)
                                } else {
                                    Color.Transparent
                                },
                                animationSpec = tween(durationMillis = 200),
                                label = "profile_tab_bg",
                            )
                            val labelColor by animateColorAsState(
                                targetValue = if (active) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary.copy(alpha = 0.85f),
                                animationSpec = tween(durationMillis = 200),
                                label = "profile_tab_text",
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .clip(design.shapes.chip)
                                    .background(pillBg)
                                    .then(
                                        if (active && isNeo) {
                                            Modifier.border(1.5.dp, design.colors.border, design.shapes.chip)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable(enabled = headerInteractive) { selectedTab = idx }
                                    .padding(horizontal = 11.dp)
                                    .testTag("profile_hub_tab_${tab.name.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(tab.labelRes),
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = labelColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (adminAccess.hasAnyAccess) {
                    val adminBadgeShape = if (isNeo) design.shapes.badge else CircleShape
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .onGloballyPositioned { adminOriginInWindow = it.positionInWindow() }
                            .clip(adminBadgeShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        FrostedBackdropOverlay(
                            backdropLayer = backdropLayer,
                            rootOriginInWindow = { rootOriginInWindow },
                            targetOriginInWindow = { adminOriginInWindow },
                            tintColor = glassTint,
                            borderBrush = if (isNeo) {
                                Brush.verticalGradient(listOf(design.colors.border, design.colors.border))
                            } else {
                                Brush.verticalGradient(
                                    colors = listOf(
                                        KoriPalette.BadgeAmber.copy(alpha = 0.72f),
                                        KoriPalette.BadgeAmber.copy(alpha = 0.35f),
                                    ),
                                )
                            },
                            shape = adminBadgeShape,
                        )
                        IconButton(
                            onClick = onOpenAdminConsole,
                            enabled = headerInteractive,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("header_admin_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = stringResource(R.string.admin_console_title),
                                tint = KoriPalette.BadgeAmber,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Circular Points Badge on the far right -> jumps to Tienda
                val pointsValue by animateIntAsState(
                    targetValue = economySummary.availablePoints,
                    animationSpec = tween(durationMillis = 400),
                    label = "header_points_value",
                )
                val pointsFontSize = when {
                    pointsValue >= 10_000 -> 10.sp
                    pointsValue >= 1_000 -> 12.sp
                    else -> 14.sp
                }
                val pointsBadgeShape = if (isNeo) design.shapes.badge else CircleShape
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            // Leads slightly ahead of the pill so the motion feels chained & physical
                            translationX = 20.dp.toPx() * dockProgress
                        }
                        .onGloballyPositioned { pointsOriginInWindow = it.positionInWindow() }
                        .clip(pointsBadgeShape)
                        .clickable(enabled = headerInteractive) {
                            showPointsPopup = true
                        }
                        .testTag("header_points_pill"),
                    contentAlignment = Alignment.Center,
                ) {
                    FrostedBackdropOverlay(
                        backdropLayer = backdropLayer,
                        rootOriginInWindow = { rootOriginInWindow },
                        targetOriginInWindow = { pointsOriginInWindow },
                        tintColor = glassTint,
                        borderBrush = if (isNeo) {
                            Brush.verticalGradient(listOf(design.colors.border, design.colors.border))
                        } else {
                            Brush.verticalGradient(
                                colors = listOf(
                                    KoriPalette.BadgeAmber.copy(alpha = 0.75f),
                                    KoriPalette.BadgeAmber.copy(alpha = 0.40f),
                                ),
                            )
                        },
                        borderWidth = if (isNeo) design.elevation.borderWidth else 1.5.dp,
                        shape = pointsBadgeShape,
                        extraOverlay = if (isNeo) null else Brush.radialGradient(
                            colors = listOf(
                                KoriPalette.BadgeAmber.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        val isNegative = pointsValue < 0
                        Text(
                            text = "$pointsValue",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = pointsFontSize,
                                lineHeight = pointsFontSize,
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isNegative) KoriPalette.ErrorRed else KoriPalette.TextPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = "pts",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                lineHeight = 9.sp,
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = if (isNegative) KoriPalette.ErrorRed else KoriPalette.BadgeAmber,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
        }
    }

    // Semi-transparent right-edge handle emerging where the pill & points badge dock
    if (activeHubTab == ProfileHubTab.MY_PROFILE && dockProgress > 0.02f) {
        val edgeReveal = ((dockProgress - 0.28f) / 0.72f).coerceIn(0f, 1f)
        val edgeShape = RoundedCornerShape(
            topStart = 20.dp,
            bottomStart = 20.dp,
            topEnd = 0.dp,
            bottomEnd = 0.dp,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 8.dp)
                .width(48.dp)
                .height(76.dp)
                .graphicsLayer {
                    translationX = 36.dp.toPx() * (1f - edgeReveal)
                    alpha = edgeReveal
                }
                .semantics {
                    contentDescription = "Mostrar barra de perfil y puntos"
                }
                .clickable(
                    enabled = dockProgress > 0.5f,
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isHeaderDocked = false
                        interactionNonce++
                    },
                )
                .testTag("profile_edge_panel_handle"),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(68.dp)
                    .clip(edgeShape)
                    .background(Color.Black.copy(alpha = 0.34f))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.30f),
                                presetTheme.primaryAccent.copy(alpha = 0.42f),
                                Color.White.copy(alpha = 0.16f),
                            ),
                        ),
                        shape = edgeShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(16.dp),
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(KoriPalette.BadgeAmber.copy(alpha = 0.92f)),
                        )
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(20.dp)
                                .clip(CircleShape)
                                .background(presetTheme.primaryAccent.copy(alpha = 0.85f)),
                        )
                    }
                }
            }
        }
    }

    pendingPurchaseItem?.let { itemToConfirm ->
        StorePurchaseConfirmationDialog(
            item = itemToConfirm,
            availablePoints = economySummary.availablePoints,
            busy = isStoreBusy,
            onConfirm = {
                pendingPurchaseItem = null
                viewModel.purchaseStoreItem(itemToConfirm)
            },
            onDismiss = { pendingPurchaseItem = null },
        )
    }

    if (showEditSheet) {
        ProfileEditSheet(
            profile = ownProfile,
            savedAnime = ownSavedAnime,
            isSaving = isSavingProfile,
            viewModel = viewModel,
            onDismiss = { showEditSheet = false },
        )
    }

    if (showPointsPopup) {
        PointsProgressDialog(
            economy = economySummary,
            economyConfig = economyConfig,
            ownedCount = storeCatalog.count { viewModel.isItemOwned(it, walletState) },
            totalCount = storeCatalog.size,
            onDismiss = { showPointsPopup = false },
            onOpenStore = {
                showPointsPopup = false
                selectedTab = ProfileHubTab.STORE.ordinal
            },
            onOpenEconomyHub = {
                showPointsPopup = false
                onOpenEconomyHub(com.example.ui.screens.economy.EconomyTab.OVERVIEW)
            },
        )
    }

    if (showLibrarySheet && ownProfile.showPublicLibrary) {
        val visibleAllowed = remember(ownProfile.visibleStatuses) {
            ownProfile.visibleStatuses.map { it.name }.toSet()
        }
        val entries = remember(ownSavedAnime, visibleAllowed) {
            ownSavedAnime
                .filter { it.watchStatus in visibleAllowed }
                .map { it.toPublicLibraryEntry() }
        }
        PublicLibraryBrowserSheet(
            title = stringResource(R.string.public_library_section),
            entries = entries,
            visibleStatuses = ownProfile.visibleStatuses,
            initialStatus = selectedLibraryStatus,
            onOpenAnime = onOpenAnime,
            onDismiss = { showLibrarySheet = false },
        )
    }
}
}

@Composable
private fun OwnLibraryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurface,
        border = BorderStroke(1.dp, presetTheme.glassBorder),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
            )
        }
    }
}

private val HandleWhitespaceRegex = Regex("\\s+")

@Composable
private fun CommunityUserCard(
    user: PublicUserProfile,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val placement = user.effectiveProfilePlacement
    val userIdentity = remember(user) {
        com.example.domain.model.AdminIdentityCatalog.resolveEffective(user)
    }
    val handleText = remember(user.formattedHandle, user.username) {
        user.formattedHandle.ifBlank {
            "@" + user.username.trim().lowercase().replace(HandleWhitespaceRegex, "_")
        }
    }
    val hasStaffTag = userIdentity.staffTitle.isNotBlank()
    val maxBadgeTags = if (hasStaffTag) 1 else 2
    val extraBadges = remember(user.badges, userIdentity.staffTitle) {
        user.badges
            .filter {
                it.isNotBlank() &&
                    !it.equals("Otaku", ignoreCase = true) &&
                    !it.equals(userIdentity.staffTitle, ignoreCase = true)
            }
            .take(maxBadgeTags)
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("community_user_${user.userId}"),
        shape = RoundedCornerShape(22.dp),
        borderColor = presetTheme.glassBorder,
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp),
        ) {
            ProfileBannerBackdrop(
                bannerType = user.bannerType,
                bannerValue = user.bannerValue,
                effectConfig = user.activeEffect,
                bannerAlignX = placement.bannerAlignX,
                bannerAlignY = placement.bannerAlignY,
                bannerZoom = placement.bannerZoom,
                drawBottomScrim = false,
                animate = true,
                playVideo = true,
                videoMuted = true,
                videoVolume = 0f,
                preferWarmPlayer = true,
                modifier = Modifier.fillMaxSize(),
            )
            // Soft bottom scrim only for legibility of avatar, @handle, verified mark & tags
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.36f to Color.Black.copy(alpha = 0.08f),
                                0.72f to Color.Black.copy(alpha = 0.56f),
                                1.0f to Color.Black.copy(alpha = 0.84f),
                            ),
                        ),
                    ),
            )
            val communityAvatarSize = 54.dp
            val communityIdentitySpacing = remember(
                user.frameMediaType,
                user.frameMediaValue,
                placement.profileScale,
                placement.profileOffsetX,
            ) {
                com.example.ui.components.framedAvatarEndSpacing(
                    avatarSize = communityAvatarSize,
                    frameScale = placement.profileScale,
                    frameOffsetX = placement.profileOffsetX,
                    frameMediaType = user.frameMediaType,
                    frameMediaValue = user.frameMediaValue,
                    baseGapNoFrame = 12.dp,
                    baseGapPresetFrame = 14.dp,
                    baseGapCustomFrame = 16.dp,
                    maxTotalGap = 32.dp,
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(communityIdentitySpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModularFramedAvatar(
                    avatarType = user.avatarType,
                    avatarValue = user.avatarValue,
                    username = user.username,
                    frameConfig = user.activeFrame,
                    size = communityAvatarSize,
                    frameScale = placement.profileScale,
                    frameOffsetX = placement.profileOffsetX,
                    frameOffsetY = placement.profileOffsetY,
                    frameMediaType = user.frameMediaType,
                    frameMediaValue = user.frameMediaValue,
                    animate = false,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    com.example.ui.components.VerifiedIdentityName(
                        text = handleText,
                        profile = user,
                        styleOverride = userIdentity,
                        textStyle = MaterialTheme.typography.titleMedium,
                        defaultColor = Color.White,
                        fontWeight = FontWeight.Bold,
                        badgeSize = 18.dp,
                        badgeSpacing = 6.dp,
                        animateBadge = false,
                        showPresenceDot = false,
                    )
                    if (hasStaffTag || extraBadges.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasStaffTag) {
                                com.example.ui.components.AdminStaffTitleChip(style = userIdentity)
                            }
                            extraBadges.forEach { badge ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Black.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        1.dp,
                                        presetTheme.primaryAccent.copy(alpha = 0.45f),
                                    ),
                                ) {
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
