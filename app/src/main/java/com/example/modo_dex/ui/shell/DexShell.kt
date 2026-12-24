package com.example.modo_dex.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.KoriAnimeApp
import com.example.modo_dex.core.DexEntryPoint
import com.example.modo_dex.core.DexPlaybackLauncher
import com.example.modo_dex.core.DexRuntimeSnapshot
import com.example.modo_dex.core.DexSettingsActions
import com.example.modo_dex.focus.LocalDexFocusCoordinator
import com.example.modo_dex.focus.rememberDexFocusCoordinator
import com.example.modo_dex.navigation.DexBackAction
import com.example.modo_dex.navigation.DexBackCoordinator
import com.example.modo_dex.platform.DexWindowMetrics
import com.example.modo_dex.player.DexPlayerHost
import com.example.modo_dex.search.DexSearchScreen
import com.example.modo_dex.ui.collection.DexCollectionScreen
import com.example.modo_dex.ui.detail.DexDetailScreen
import com.example.modo_dex.ui.home.DexHomeScreen
import com.example.modo_dex.ui.settings.DexSettingsScreen
import com.example.ui.screens.collection.CollectionViewModel
import com.example.ui.screens.detail.AnimeDetailViewModel
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.player.PlayerScreen
import com.example.ui.screens.player.PlayerViewModel
import com.example.ui.screens.player.comments.EpisodeCommentsSection
import com.example.ui.screens.player.comments.EpisodeCommentsViewModel
import com.example.ui.screens.search.SearchViewModel
import com.example.ui.theme.ArcticBackdrop

/**
 * Isolated internal back-stack destinations for Modo DEX v1.
 */
sealed interface DexRoute {
    data object Home : DexRoute
    data object Search : DexRoute
    data object Collection : DexRoute
    data object Settings : DexRoute
    data class Detail(val slug: String) : DexRoute
    data class Player(
        val slug: String,
        val episodeNumber: Int,
        val previewTitle: String?,
        val previewPosterUrl: String?,
        val categoryId: Int,
    ) : DexRoute
}

/**
 * Top-level shell for Modo DEX (TV 10ft, DeX/Desktop, and optional Landscape).
 * Reuses the host app's existing ViewModels via [rootViewModelStoreOwner] so switching
 * between mobile vertical and Modo DEX preserves loaded state and playback continuity.
 */
@Composable
fun DexShell(
    app: KoriAnimeApp,
    currentUserId: String,
    rootViewModelStoreOwner: ViewModelStoreOwner,
    snapshot: DexRuntimeSnapshot,
    settingsActions: DexSettingsActions,
    onOpenFullSettings: () -> Unit,
    onOpenAppearanceStudio: () -> Unit,
    onExitApp: () -> Unit,
    resetToHomeSignal: Int = 0,
    onHomeReady: (() -> Unit)? = null,
    onPlayerActiveChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val repository = app.container.animeRepository
    val capabilities = remember(snapshot.activeProfile, snapshot.environment.hasHardwareKeyboard) {
        DexEntryPoint.capabilitiesFor(snapshot)
    }
    val coordinator = rememberDexFocusCoordinator()

    var currentTopTab by remember { mutableStateOf(DexTopDestination.HOME) }
    var subRouteStack by remember { mutableStateOf<List<DexRoute>>(emptyList()) }
    var lastPlayedEpisodeBySlug by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    val activeSubRoute = subRouteStack.lastOrNull()
    val isDexPlayerRouteActive = activeSubRoute is DexRoute.Player
    val latestOnPlayerActiveChanged by rememberUpdatedState(onPlayerActiveChanged)
    LaunchedEffect(isDexPlayerRouteActive) {
        latestOnPlayerActiveChanged(isDexPlayerRouteActive)
    }
    DisposableEffect(Unit) {
        onDispose {
            latestOnPlayerActiveChanged(false)
        }
    }
    var isFocusInRail by remember { mutableStateOf(false) }
    var isSearchFilterDrawerOpen by remember { mutableStateOf(false) }

    val homeViewModel: HomeViewModel = viewModel(
        viewModelStoreOwner = rootViewModelStoreOwner,
        key = "home_$currentUserId",
        factory = HomeViewModel.factory(repository),
    )
    val searchViewModel: SearchViewModel = viewModel(
        viewModelStoreOwner = rootViewModelStoreOwner,
        key = "search_$currentUserId",
        factory = SearchViewModel.factory(repository),
    )
    val collectionViewModel: CollectionViewModel = viewModel(
        viewModelStoreOwner = rootViewModelStoreOwner,
        key = "collection_$currentUserId",
        factory = CollectionViewModel.factory(repository),
    )

    val launcher = remember {
        object : DexPlaybackLauncher {
            override fun playDirect(
                slug: String,
                episodeNumber: Int,
                title: String?,
                posterUrl: String?,
                categoryId: Int,
            ) {
                val safeEp = episodeNumber.coerceAtLeast(1)
                lastPlayedEpisodeBySlug = lastPlayedEpisodeBySlug + (slug to safeEp)
                subRouteStack = subRouteStack + DexRoute.Player(
                    slug = slug,
                    episodeNumber = safeEp,
                    previewTitle = title,
                    previewPosterUrl = posterUrl,
                    categoryId = categoryId,
                )
            }

            override fun openDetail(slug: String) {
                subRouteStack = subRouteStack + DexRoute.Detail(slug = slug)
            }
        }
    }

    LaunchedEffect(resetToHomeSignal) {
        if (resetToHomeSignal > 0) {
            currentTopTab = DexTopDestination.HOME
            subRouteStack = emptyList()
            isSearchFilterDrawerOpen = false
            if (capabilities.preferDpadInitialFocus) {
                coordinator.requestContentEntryFocus()
            }
        }
    }

    LaunchedEffect(currentTopTab, activeSubRoute, onHomeReady) {
        if (onHomeReady != null && activeSubRoute == null && currentTopTab == DexTopDestination.HOME) {
            withFrameNanos { }
            onHomeReady()
        }
    }

    // Request initial predictable focus on TV / D-pad entry
    LaunchedEffect(capabilities.preferDpadInitialFocus, currentTopTab, activeSubRoute == null) {
        if (activeSubRoute == null && capabilities.preferDpadInitialFocus) {
            coordinator.requestContentEntryFocus()
        }
    }

    // Deterministic Back handling outside Player (PlayerHost manages its own Back stack)
    if (activeSubRoute !is DexRoute.Player) {
        BackHandler {
            when (
                DexBackCoordinator.resolve(
                    isPanelOpen = isSearchFilterDrawerOpen && currentTopTab == DexTopDestination.SEARCH && activeSubRoute == null,
                    isPlayerScreen = false,
                    isSubScreen = activeSubRoute != null,
                    isFocusInRail = isFocusInRail,
                    isHomeTab = currentTopTab == DexTopDestination.HOME,
                )
            ) {
                DexBackAction.CLOSE_PANEL -> isSearchFilterDrawerOpen = false
                DexBackAction.POP_SUB_SCREEN -> subRouteStack = subRouteStack.dropLast(1)
                DexBackAction.FOCUS_RAIL -> coordinator.requestRailFocus()
                DexBackAction.GO_HOME -> {
                    currentTopTab = DexTopDestination.HOME
                    coordinator.requestContentEntryFocus()
                }
                else -> onExitApp()
            }
        }
    }

    DexEntryPoint.ProvideBudget(snapshot = snapshot) {
        CompositionLocalProvider(LocalDexFocusCoordinator provides coordinator) {
            ArcticBackdrop(
                modifier = modifier
                    .fillMaxSize()
                    .testTag("dex_shell_root"),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val rootWidthDp = maxWidth.value.toInt().coerceAtLeast(320)
                    val rootHeightDp = maxHeight.value.toInt().coerceAtLeast(240)
                    val isPlayerActive = activeSubRoute is DexRoute.Player
                    val contentWidthDp = if (isPlayerActive) {
                        rootWidthDp
                    } else {
                        (
                            rootWidthDp -
                                (capabilities.overscanHorizontal.value * 2f).toInt() -
                                capabilities.recommendedSideRailWidth.value.toInt() -
                                capabilities.railContentGap.value.toInt()
                            ).coerceAtLeast(240)
                    }
                    val contentHeightDp = if (isPlayerActive) {
                        rootHeightDp
                    } else {
                        (rootHeightDp - (capabilities.overscanVertical.value * 2f).toInt())
                            .coerceAtLeast(200)
                    }
                    val metrics = remember(contentWidthDp, contentHeightDp, capabilities.profile) {
                        DexWindowMetrics.compute(
                            availableWidthDp = contentWidthDp,
                            availableHeightDp = contentHeightDp,
                            profile = capabilities.profile,
                        )
                    }

                    val activePlayer = activeSubRoute as? DexRoute.Player
                    if (activePlayer != null) {
                        val playerVm: PlayerViewModel = viewModel(
                            key = "player_${activePlayer.slug}_${activePlayer.episodeNumber}",
                            factory = PlayerViewModel.factory(
                                slug = activePlayer.slug,
                                episodeNumber = activePlayer.episodeNumber,
                                previewTitle = activePlayer.previewTitle,
                                previewPosterUrl = activePlayer.previewPosterUrl,
                                initialCategoryId = activePlayer.categoryId,
                                repository = repository,
                            ),
                        )
                        val playerState by playerVm.uiState.collectAsStateWithLifecycle()

                        PlayerScreen(
                            animeTitle = playerState.displayTitle,
                            viewModel = playerVm,
                            onBack = { subRouteStack = subRouteStack.dropLast(1) },
                            onPlaybackUiModeChanged = { isFullscreen, isInPipMode ->
                                app.container.notificationHub.setPlaybackUiMode(
                                    isFullscreen = isFullscreen,
                                    isInPipMode = isInPipMode,
                                )
                            },
                            externalHudHost = { hudState, videoContent ->
                                DexPlayerHost(
                                    hudState = hudState,
                                    capabilities = capabilities,
                                    sidePanelWidthFraction = metrics.sidePanelWidthFraction,
                                    videoContent = videoContent,
                                )
                            },
                            commentsContent = { activeEp ->
                                // Composed ONLY when the user manually opens Comments inside DexPlayerSidePanelHost!
                                val commentsVm: EpisodeCommentsViewModel = viewModel(
                                    key = "comments_${currentUserId}_${activePlayer.slug}",
                                    factory = EpisodeCommentsViewModel.factory(
                                        currentUserId = currentUserId,
                                        commentsRepo = app.container.episodeCommentsRepository,
                                        communityRepo = app.container.communityProfileRepository,
                                        notificationHub = app.container.notificationHub,
                                        economyLedgerRepo = app.container.economyLedgerRepository,
                                    ),
                                )
                                EpisodeCommentsSection(
                                    slug = activePlayer.slug,
                                    episodeNumber = activeEp,
                                    viewModel = commentsVm,
                                    onOpenPublicProfile = {},
                                )
                            },
                        )
                    } else {
                        // Adaptive safe frame (TV overscan 48×27dp, DeX 20×14dp, compact landscape 14×10dp)
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    horizontal = capabilities.overscanHorizontal,
                                    vertical = capabilities.overscanVertical,
                                ),
                            horizontalArrangement = Arrangement.spacedBy(capabilities.railContentGap),
                        ) {
                            DexSideRail(
                                selectedDestination = currentTopTab,
                                onSelectDestination = { destination ->
                                    currentTopTab = destination
                                    subRouteStack = emptyList()
                                    coordinator.requestContentEntryFocus()
                                },
                                railFocusRequester = coordinator.railRequester,
                                contentEntryRequester = coordinator.contentEntryRequester,
                                onFocusInRailChanged = { focused -> isFocusInRail = focused },
                                enableHover = capabilities.enableHoverFeedback,
                                useTenFootScale = capabilities.useTenFootScale,
                                railWidth = capabilities.recommendedSideRailWidth,
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .focusProperties { left = coordinator.railRequester },
                            ) {
                                when (val sub = activeSubRoute) {
                                    is DexRoute.Detail -> {
                                        val detailVm: AnimeDetailViewModel = viewModel(
                                            key = "dex_detail_${sub.slug}",
                                            factory = AnimeDetailViewModel.factory(sub.slug, repository),
                                        )
                                        DexDetailScreen(
                                            viewModel = detailVm,
                                            enableHover = capabilities.enableHoverFeedback,
                                            useStackedLayout = metrics.useStackedLayout,
                                            isCompactHeight = metrics.isCompactHeight,
                                            lastPlayedEpisodeNumber = lastPlayedEpisodeBySlug[sub.slug],
                                            onBack = { subRouteStack = subRouteStack.dropLast(1) },
                                            onPlayEpisode = { slug, ep, title, poster, catId ->
                                                launcher.playDirect(slug, ep, title, poster, catId)
                                            },
                                        )
                                    }

                                    else -> when (currentTopTab) {
                                        DexTopDestination.HOME -> DexHomeScreen(
                                            viewModel = homeViewModel,
                                            launcher = launcher,
                                            metrics = metrics,
                                            enableHover = capabilities.enableHoverFeedback,
                                            entryFocusRequester = coordinator.contentEntryRequester,
                                        )

                                        DexTopDestination.SEARCH -> DexSearchScreen(
                                            viewModel = searchViewModel,
                                            launcher = launcher,
                                            metrics = metrics,
                                            showVirtualKeyboard = snapshot.config.showVirtualSearchKeyboard &&
                                                (capabilities.defaultVirtualKeyboard || !snapshot.environment.hasHardwareKeyboard),
                                            enableHover = capabilities.enableHoverFeedback,
                                            entryFocusRequester = coordinator.contentEntryRequester,
                                            onBackHandledByDrawer = { open -> isSearchFilterDrawerOpen = open },
                                        )

                                        DexTopDestination.COLLECTION -> DexCollectionScreen(
                                            viewModel = collectionViewModel,
                                            launcher = launcher,
                                            metrics = metrics,
                                            enableHover = capabilities.enableHoverFeedback,
                                            entryFocusRequester = coordinator.contentEntryRequester,
                                        )

                                        DexTopDestination.SETTINGS -> DexSettingsScreen(
                                            snapshot = snapshot,
                                            actions = settingsActions,
                                            onOpenFullSettings = onOpenFullSettings,
                                            onOpenAppearanceStudio = onOpenAppearanceStudio,
                                            enableHover = capabilities.enableHoverFeedback,
                                            useStackedLayout = metrics.useStackedLayout,
                                            entryFocusRequester = coordinator.contentEntryRequester,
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
