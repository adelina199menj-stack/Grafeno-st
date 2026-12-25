package com.example

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.domain.model.AppSettings
import com.example.domain.model.EventCtaType
import com.example.domain.model.GlobalEventAnnouncement
import com.example.domain.model.ReportType
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.BannedAccountScreen
import com.example.ui.auth.CloudSessionViewModel
import com.example.ui.auth.HandleCollisionDialog
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutWithCleanup
import com.example.ui.components.NotificationPillOverlay
import com.example.ui.components.NotificationSeverity
import com.example.ui.components.RedeemCodeDialog
import com.example.ui.components.ReportRequest
import com.example.ui.components.SubmitReportDialog
import com.example.core.network.UrlSecurity
import com.example.data.remote.firebase.RemoteNotificationCoordinator
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeSummary
import com.example.domain.model.NotificationCtaType
import com.example.ui.navigation.AdminConsoleRoute
import com.example.ui.navigation.AdminNotificationsRoute
import com.example.ui.navigation.AnimeDetailRoute
import com.example.ui.navigation.AppRoute
import com.example.ui.navigation.AppearanceStudioRoute
import com.example.ui.navigation.CollectionRoute
import com.example.ui.navigation.DockBadge
import com.example.ui.navigation.EconomyHubRoute
import com.example.ui.navigation.FloatingBottomDock
import com.example.ui.navigation.FloatingNavigationRail
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.NavigationPolicy
import com.example.ui.navigation.PlayerRoute
import com.example.ui.navigation.ProfileRoute
import com.example.ui.navigation.PublicProfileRoute
import com.example.ui.navigation.SafeNavGuard
import com.example.ui.navigation.SearchRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.StatsRoute
import com.example.ui.navigation.TabSelectionAction
import com.example.ui.navigation.TopLevelTab
import com.example.ui.navigation.resolveTabSelectionAction
import com.example.ui.navigation.shouldUseNavigationRail
import com.example.ui.screens.economy.EconomyTab
import com.example.ui.screens.admin.AdminConsoleScreen
import com.example.ui.screens.admin.AdminConsoleTab
import com.example.ui.screens.admin.AdminConsoleViewModel
import com.example.ui.screens.admin.AdminNotificationsScreen
import com.example.ui.screens.collection.CollectionScreen
import com.example.ui.screens.collection.CollectionViewModel
import com.example.ui.screens.detail.AnimeDetailScreen
import com.example.ui.screens.detail.AnimeDetailViewModel
import com.example.ui.screens.economy.EconomyHubScreen
import com.example.ui.screens.economy.EconomyHubViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.player.PlayerScreen
import com.example.ui.screens.player.PlayerViewModel
import com.example.ui.screens.player.comments.EpisodeCommentsSection
import com.example.ui.screens.player.comments.EpisodeCommentsViewModel
import com.example.ui.screens.profile.ProfileHubScreen
import com.example.ui.screens.profile.ProfileViewModel
import com.example.ui.screens.profile.PublicProfileScreen
import com.example.ui.screens.search.SearchScreen
import com.example.ui.screens.search.SearchViewModel
import com.example.ui.screens.settings.AppearanceStudioScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.stats.StatsScreen
import com.example.ui.screens.stats.StatsViewModel
import com.example.ui.theme.ArcticBackdrop
import com.example.ui.theme.KoriAnimeTheme
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.LocalBackdropCapture
import com.example.ui.theme.ThemeSelection
import com.example.ui.theme.backdropSource
import com.example.ui.theme.rememberBackdropCaptureState
import com.example.ui.theme.resolveIsDark
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val app = application as KoriAnimeApp
        setContent {
            val settings by app.container.animeRepository.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            val selection = remember(settings.themePresetId) {
                ThemeSelection.decode(settings.themePresetId)
            }
            val isDark = resolveIsDark(selection.mode)

            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = style,
                    navigationBarStyle = style,
                )
            }

            KoriAnimeTheme(selection = selection) {
                AppAuthGate(app = app)
            }
        }
    }
}

@Composable
private fun AppAuthGate(app: KoriAnimeApp) {
    val auth = remember(app.container.isFirebaseAvailable) {
        if (app.container.isFirebaseAvailable) runCatching { Firebase.auth }.getOrNull() else null
    }
    val preferences = app.container.preferencesRepository
    val scope = rememberCoroutineScope()
    val authStateFlow = remember(auth) { auth?.authStateFlow() ?: kotlinx.coroutines.flow.flowOf(null) }
    val currentUser by authStateFlow.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    val authSkippedState by preferences.authSkippedFlow.collectAsStateWithLifecycle(initialValue = null)
    val suppressAutoSignIn by preferences.suppressAutoSignInFlow.collectAsStateWithLifecycle(initialValue = null)
    val user = currentUser

    when {
        user != null && app.container.firestoreSyncCoordinator != null -> {
            val uid = user.uid
            val coordinator = app.container.firestoreSyncCoordinator!!
            LaunchedEffect(uid) {
                preferences.setAuthSkipped(false)
                preferences.setSuppressAutoSignIn(false)
            }
            val cloudSessionViewModel: CloudSessionViewModel = viewModel(
                key = uid,
                factory = CloudSessionViewModel.factory(
                    syncCoordinator = coordinator,
                    currentUserId = uid,
                ),
            )
            // Keep session ViewModel active across tab switches
            cloudSessionViewModel.syncState.collectAsStateWithLifecycle()
            KoriAnimeRoot(app = app, currentUserId = uid)
        }

        authSkippedState == null -> {
            ArcticBackdrop {}
        }

        authSkippedState == true -> {
            LaunchedEffect(Unit) {
                preferences.setLastActiveScope("guest")
            }
            KoriAnimeRoot(app = app, currentUserId = "guest")
        }

        else -> {
            AuthScreen(
                onAuthSuccess = {
                    scope.launch {
                        preferences.setAuthSkipped(false)
                        preferences.setSuppressAutoSignIn(false)
                    }
                },
                onSkipAuth = {
                    scope.launch {
                        preferences.setAuthSkipped(true)
                        preferences.setSuppressAutoSignIn(true)
                    }
                },
                suppressAutoSignIn = suppressAutoSignIn == true,
            )
        }
    }
}

@Composable
private fun KoriAnimeRoot(
    app: KoriAnimeApp,
    currentUserId: String,
) {
    val repository = app.container.animeRepository
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val density = LocalDensity.current
    val currentTab = NavigationPolicy.topLevelTabFor(currentDest)
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val shouldShowChrome = NavigationPolicy.shouldShowChrome(currentDest, isImeVisible)

    val rootViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)
    val homeViewModel: HomeViewModel = viewModel(
        key = "home_$currentUserId",
        factory = HomeViewModel.factory(repository),
    )
    val profileViewModel: ProfileViewModel = viewModel(
        key = "profile_$currentUserId",
        factory = ProfileViewModel.factory(
            animeRepository = repository,
            preferences = app.container.preferencesRepository,
            communityRepo = app.container.communityProfileRepository,
            adminRepo = app.container.adminControlRepository,
            adminExtRepo = app.container.adminExtendedRepository,
            notificationHub = app.container.notificationHub,
            currentUserId = currentUserId,
            economyLedgerRepo = app.container.economyLedgerRepository,
        ),
    )
    val ownProfile by profileViewModel.ownProfile.collectAsStateWithLifecycle()
    val ownBanRecord by profileViewModel.ownBanRecord.collectAsStateWithLifecycle()
    val adminAccess by profileViewModel.adminAccess.collectAsStateWithLifecycle()
    val activeGlobalEvents by profileViewModel.activeGlobalEvents.collectAsStateWithLifecycle()
    val isStoreBusy by profileViewModel.isStoreBusy.collectAsStateWithLifecycle()
    val pendingCollisionFlow = remember(app.container.firestoreSyncCoordinator) {
        app.container.firestoreSyncCoordinator?.pendingHandleCollision
            ?: kotlinx.coroutines.flow.MutableStateFlow(null)
    }
    val pendingCollision by pendingCollisionFlow.collectAsStateWithLifecycle()
    val rootScope = rememberCoroutineScope()
    val navGuard = remember { SafeNavGuard() }
    val scrollToTopSignals = remember { mutableStateMapOf<TopLevelTab, Int>() }
    var isChromeScrollVisible by remember { mutableStateOf(true) }
    var measuredBottomDockHeightPx by remember { mutableIntStateOf(0) }
    var measuredSideRailWidthPx by remember { mutableIntStateOf(0) }
    var pendingReportRequest by remember { mutableStateOf<ReportRequest?>(null) }
    var isSubmittingReport by remember { mutableStateOf(false) }
    var showRedeemDialog by remember { mutableStateOf(false) }
    var lastAdminTab by remember { mutableStateOf<AdminConsoleTab?>(null) }
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val tokens = LocalAppDesign.current
    val dexStore = remember(app) { com.example.modo_dex.core.DexPreferencesStore(app) }
    LaunchedEffect(dexStore) {
        dexStore.migrateLegacyManualOverrideIfNeeded()
    }
    val hostActivity = appContext as? ComponentActivity
    val orientationManager = remember {
        com.example.modo_dex.platform.DexOrientationManager(
            logger = { msg -> android.util.Log.d("DexCoordinator", msg) },
        )
    }
    val orientationState by orientationManager.state.collectAsStateWithLifecycle()
    var isDexPlayerActive by remember { mutableStateOf(false) }
    var isPlayerFullscreen by remember { mutableStateOf(false) }
    var isPlayerInPipMode by remember { mutableStateOf(false) }
    val isMobilePlayerRouteActive = currentDest?.hasRoute<PlayerRoute>() == true
    val initialPresentation = remember(
        isMobilePlayerRouteActive,
        isPlayerFullscreen,
        isPlayerInPipMode,
        orientationState.playerOwnsLandscape,
    ) {
        com.example.modo_dex.core.DexPresentationContext(
            isPlayerActive = isMobilePlayerRouteActive,
            isPlayerFullscreen = isPlayerFullscreen,
            isInPipMode = isPlayerInPipMode,
            playerOwnsOrientation = orientationState.playerOwnsLandscape,
        )
    }
    val baseDexSnapshot = com.example.modo_dex.core.DexEntryPoint.rememberRuntimeSnapshot(
        store = dexStore,
        presentation = initialPresentation,
    )
    val transitionController = remember {
        com.example.modo_dex.core.SmartDexTransitionController(
            initialMode = baseDexSnapshot.sessionMode,
            logger = { msg -> android.util.Log.d("DexCoordinator", msg) },
        )
    }
    val transitionState by transitionController.state.collectAsStateWithLifecycle()
    val transitionPhase = transitionState.phase
    val isPlayerActive = if (transitionState.isDexShellMounted) {
        isDexPlayerActive
    } else {
        isMobilePlayerRouteActive
    }
    LaunchedEffect(isPlayerActive) {
        if (!isPlayerActive) {
            isPlayerFullscreen = false
            isPlayerInPipMode = false
        }
    }
    LaunchedEffect(isPlayerActive, orientationState.awaitingPlayerPortraitReturn) {
        if (!isPlayerActive && orientationState.awaitingPlayerPortraitReturn) {
            delay(900L)
            orientationManager.clearPendingPlayerReturn()
        }
    }
    val presentationContext = remember(
        isPlayerActive,
        isPlayerFullscreen,
        isPlayerInPipMode,
        orientationState.playerOwnsLandscape,
    ) {
        com.example.modo_dex.core.DexPresentationContext(
            isPlayerActive = isPlayerActive,
            isPlayerFullscreen = isPlayerFullscreen,
            isInPipMode = isPlayerInPipMode,
            playerOwnsOrientation = orientationState.playerOwnsLandscape,
        )
    }
    val dexSnapshot = remember(baseDexSnapshot, presentationContext, transitionState.committedMode) {
        val resolvedMode = com.example.modo_dex.core.DexModeResolver.resolve(
            config = baseDexSnapshot.config,
            env = baseDexSnapshot.environment,
            presentation = presentationContext,
            currentCommittedMode = transitionState.committedMode,
        )
        baseDexSnapshot.copy(sessionMode = resolvedMode)
    }
    LaunchedEffect(isPlayerActive, transitionState.isDexShellMounted) {
        if (isPlayerActive) {
            com.example.core.runtime.RuntimeExecutionCoordinator.enterPlayer("main_activity_player_active")
        } else {
            com.example.core.runtime.RuntimeExecutionCoordinator.exitPlayer(
                returnToDexOrTv = transitionState.isDexShellMounted,
                reason = "main_activity_browse",
            )
            // Restore mobile default playback budget when leaving DeX/TV shell.
            if (!transitionState.isDexShellMounted) {
                com.example.core.runtime.RuntimeExecutionCoordinator.updatePlaybackMediaBudget(null)
            }
        }
    }
    val latestDexEnvironment by rememberUpdatedState(dexSnapshot.environment)
    val handlePlayerFullscreenOrientation: (Boolean) -> Unit = remember(hostActivity, orientationManager) {
        { requested ->
            orientationManager.applyPlayerFullscreen(
                activity = hostActivity,
                requested = requested,
                env = latestDexEnvironment,
            )
        }
    }
    val baseDexSettingsActions = remember(dexStore, rootScope) {
        com.example.modo_dex.core.DexEntryPoint.buildSettingsActions(dexStore, rootScope)
    }
    var sessionManualOverride by remember { mutableStateOf<com.example.modo_dex.core.DexManualPolicy?>(null) }
    var lastEnvIsLandscape by remember { mutableStateOf(dexSnapshot.environment.isLandscape) }
    val dexSettingsActions = remember(baseDexSettingsActions) {
        baseDexSettingsActions.copy(
            onUpdateManualPolicy = { policy ->
                sessionManualOverride = null
                baseDexSettingsActions.onUpdateManualPolicy(policy)
            },
        )
    }
    val effectiveSnapshot = remember(
        dexSnapshot,
        sessionManualOverride,
        presentationContext,
        transitionState.committedMode,
    ) {
        val override = sessionManualOverride
        if (override == null || override == dexSnapshot.config.manualPolicy) {
            dexSnapshot
        } else {
            val overriddenConfig = dexSnapshot.config.copy(manualPolicy = override)
            val overriddenMode = com.example.modo_dex.core.DexModeResolver.resolve(
                config = overriddenConfig,
                env = dexSnapshot.environment,
                presentation = presentationContext,
                currentCommittedMode = transitionState.committedMode,
            )
            dexSnapshot.copy(config = overriddenConfig, sessionMode = overriddenMode)
        }
    }

    var dexClassicOverlay by remember { mutableStateOf<String?>(null) }
    var dexResetToHomeSignal by remember { mutableIntStateOf(0) }
    var mobileResetToHomePending by remember { mutableStateOf(false) }
    var homeFrameReadyEpoch by remember { mutableLongStateOf(0L) }

    val isReducedMotion = tokens.reducedMotion ||
        com.example.core.device.rememberPrefersReducedMotion()
    val allowTransitionBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !isReducedMotion &&
        !effectiveSnapshot.environment.isLowRamDevice &&
        !effectiveSnapshot.environment.isTelevision
    val allowTransitionAmbient = !isReducedMotion &&
        !effectiveSnapshot.environment.isLowRamDevice &&
        !effectiveSnapshot.environment.isTelevision

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, transitionController, orientationManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                transitionController.recoverFromInterruption()
                orientationManager.clearPendingWait()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            orientationManager.release(hostActivity)
        }
    }

    // Consume programmatic orientation changes before checking manual physical rotation.
    LaunchedEffect(
        dexSnapshot.environment.isLandscape,
        dexSnapshot.environment.widthDp,
        dexSnapshot.environment.heightDp,
    ) {
        val consumedByOrientationManager = orientationManager.onEnvironmentStabilized(dexSnapshot.environment)
        if (consumedByOrientationManager) {
            val waiting = transitionController.state.value.phase as?
                com.example.modo_dex.core.SmartDexTransitionPhase.AwaitingOrientation
            if (waiting != null) {
                val refinedMode = com.example.modo_dex.core.DexModeResolver.resolve(
                    config = effectiveSnapshot.config,
                    env = dexSnapshot.environment,
                    presentation = presentationContext,
                    currentCommittedMode = transitionController.state.value.committedMode,
                )
                transitionController.onOrientationStabilized(
                    epoch = waiting.request.epoch,
                    refinedTargetMode = refinedMode,
                )
            }
            lastEnvIsLandscape = dexSnapshot.environment.isLandscape
            return@LaunchedEffect
        }

        if (dexSnapshot.environment.isLandscape != lastEnvIsLandscape) {
            lastEnvIsLandscape = dexSnapshot.environment.isLandscape
            if (!orientationManager.hasPendingOrientationChange &&
                !orientationManager.isForcingLandscape &&
                !presentationContext.suppressesAutoLandscape
            ) {
                sessionManualOverride = null
            }
        }
    }

    // React to runtime orientation, DeX, TV, or external display / Settings policy changes without recreating Activity.
    LaunchedEffect(effectiveSnapshot.sessionMode) {
        val targetIsDex = effectiveSnapshot.sessionMode.isActive
        val wasDex = transitionController.state.value.committedMode.isActive
        val shouldApplyOrientation = targetIsDex != wasDex &&
            !transitionController.state.value.phase.isTransitioning
        val waitForRotation = if (shouldApplyOrientation) {
            orientationManager.applyForTargetMode(
                activity = hostActivity,
                targetIsDex = targetIsDex,
                orientationPolicy = effectiveSnapshot.config.orientationPolicy,
                env = effectiveSnapshot.environment,
            )
        } else {
            false
        }
        transitionController.onEnvironmentChanged(
            latestMode = effectiveSnapshot.sessionMode,
            waitForOrientation = waitForRotation,
        )
    }

    val triggerManualDexToggle: () -> Unit = {
        val targetIsDex = !transitionState.isDexShellMounted
        val baseAutoConfig = dexSnapshot.config.copy(
            manualPolicy = com.example.modo_dex.core.DexManualPolicy.AUTO,
        )
        val nextOverride = com.example.modo_dex.core.DexModeResolver.manualPolicyForToggle(
            targetIsDex = targetIsDex,
            config = baseAutoConfig,
            env = dexSnapshot.environment,
        )
        val targetMode = if (targetIsDex) {
            val resolved = com.example.modo_dex.core.DexModeResolver.resolve(
                config = dexSnapshot.config.copy(manualPolicy = nextOverride),
                env = dexSnapshot.environment,
            )
            if (resolved.isActive) {
                resolved
            } else {
                com.example.modo_dex.core.DexModeResolver.resolve(
                    config = dexSnapshot.config.copy(
                        manualPolicy = com.example.modo_dex.core.DexManualPolicy.FORCE_ON,
                    ),
                    env = dexSnapshot.environment,
                )
            }
        } else {
            com.example.modo_dex.core.DexSessionMode.MobilePortrait
        }

        if (!transitionState.phase.isTransitioning) {
            val waitForRotation = orientationManager.applyForTargetMode(
                activity = hostActivity,
                targetIsDex = targetIsDex,
                orientationPolicy = dexSnapshot.config.orientationPolicy,
                env = dexSnapshot.environment,
            )
            val started = transitionController.requestManualToggle(
                targetMode = targetMode,
                waitForOrientation = waitForRotation,
            )
            if (started != null) {
                dexClassicOverlay = null
                // Keep manual toggle session-scoped so closing and reopening on a portrait
                // phone never stays trapped in DeX/TV mode.
                sessionManualOverride = if (nextOverride == com.example.modo_dex.core.DexManualPolicy.AUTO) {
                    null
                } else {
                    nextOverride
                }
                if (targetIsDex) {
                    dexResetToHomeSignal += 1
                } else {
                    mobileResetToHomePending = true
                    if (dexSnapshot.config.manualPolicy == com.example.modo_dex.core.DexManualPolicy.FORCE_ON) {
                        rootScope.launch {
                            dexStore.updateManualPolicy(com.example.modo_dex.core.DexManualPolicy.AUTO)
                        }
                    }
                }
            }
        }
    }

    // Drive transition phases strictly by orientation stabilization + animation completion + real target Inicio readiness.
    LaunchedEffect(transitionPhase, isReducedMotion, dexSnapshot.environment.isLowRamDevice) {
        when (val phase = transitionPhase) {
            com.example.modo_dex.core.SmartDexTransitionPhase.Idle -> Unit
            is com.example.modo_dex.core.SmartDexTransitionPhase.AwaitingOrientation -> {
                // Safety timeout: if OS auto-rotate lock or split-screen ignores requestedOrientation,
                // proceed smoothly and adapt to real window metrics instead of stalling.
                delay(900L)
                orientationManager.clearPendingWait()
                val refinedMode = com.example.modo_dex.core.DexModeResolver.resolve(
                    config = effectiveSnapshot.config,
                    env = dexSnapshot.environment,
                    presentation = presentationContext,
                    currentCommittedMode = transitionController.state.value.committedMode,
                )
                transitionController.onOrientationStabilized(
                    epoch = phase.request.epoch,
                    refinedTargetMode = refinedMode,
                )
            }
            is com.example.modo_dex.core.SmartDexTransitionPhase.Exiting -> {
                val exitMs = if (isReducedMotion || dexSnapshot.environment.isLowRamDevice) 0L else 200L
                if (exitMs > 0L) delay(exitMs)
                transitionController.onExitAnimationComplete(phase.request.epoch)
            }
            is com.example.modo_dex.core.SmartDexTransitionPhase.Loading -> {
                // Event-driven readiness gate (zero busy frame loop): waits for target frame + hero settled/cached.
                withTimeoutOrNull(4_000L) {
                    androidx.compose.runtime.snapshotFlow { homeFrameReadyEpoch == phase.request.epoch }
                        .first { it }
                    homeViewModel.uiState.first { st ->
                        !(st.isHeroLoading && st.heroItems.isEmpty() && st.heroErrorMessage == null)
                    }
                }
                transitionController.onTargetReady(phase.request.epoch)
            }
            is com.example.modo_dex.core.SmartDexTransitionPhase.Entering -> {
                val enterMs = if (isReducedMotion || dexSnapshot.environment.isLowRamDevice) 0L else 240L
                if (enterMs > 0L) delay(enterMs)
                transitionController.onEnterAnimationComplete(phase.request.epoch)
            }
        }
    }

    val shellAnimSpec = if (isReducedMotion || dexSnapshot.environment.isLowRamDevice) {
        snap<Float>()
    } else {
        tween<Float>(
            durationMillis = when (transitionPhase) {
                is com.example.modo_dex.core.SmartDexTransitionPhase.Exiting -> 220
                is com.example.modo_dex.core.SmartDexTransitionPhase.Entering -> 260
                else -> 140
            },
            easing = FastOutSlowInEasing,
        )
    }
    val shellAlpha by animateFloatAsState(
        targetValue = when (transitionPhase) {
            is com.example.modo_dex.core.SmartDexTransitionPhase.Exiting -> 0.42f
            is com.example.modo_dex.core.SmartDexTransitionPhase.Loading -> 0.85f
            else -> 1f
        },
        animationSpec = shellAnimSpec,
        label = "smart_dex_shell_alpha",
    )
    val shellScale by animateFloatAsState(
        targetValue = when (transitionPhase) {
            is com.example.modo_dex.core.SmartDexTransitionPhase.Exiting -> 0.965f
            is com.example.modo_dex.core.SmartDexTransitionPhase.Loading -> 0.985f
            else -> 1f
        },
        animationSpec = shellAnimSpec,
        label = "smart_dex_shell_scale",
    )
    val shellShiftDp by animateFloatAsState(
        targetValue = when (transitionPhase) {
            is com.example.modo_dex.core.SmartDexTransitionPhase.Exiting -> 14f
            is com.example.modo_dex.core.SmartDexTransitionPhase.Loading -> 6f
            else -> 0f
        },
        animationSpec = shellAnimSpec,
        label = "smart_dex_shell_shift",
    )

    // Restore dock visibility whenever user switches tab, IME closes, or reducedMotion is active.
    LaunchedEffect(currentTab, isImeVisible, tokens.reducedMotion) {
        isChromeScrollVisible = true
    }

    val nestedScrollHideConnection = remember(tokens.reducedMotion) {
        object : NestedScrollConnection {
            private var accumulatedDelta = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (tokens.reducedMotion || source != NestedScrollSource.UserInput) {
                    return Offset.Zero
                }
                val dy = available.y
                if (dy < -1f) {
                    accumulatedDelta = if (accumulatedDelta < 0f) accumulatedDelta + dy else dy
                    if (accumulatedDelta < -28f && isChromeScrollVisible) {
                        isChromeScrollVisible = false
                    }
                } else if (dy > 1f) {
                    accumulatedDelta = if (accumulatedDelta > 0f) accumulatedDelta + dy else dy
                    if (accumulatedDelta > 16f && !isChromeScrollVisible) {
                        isChromeScrollVisible = true
                    }
                }
                return Offset.Zero
            }
        }
    }

    val activeBan = ownBanRecord?.takeIf { it.isActiveAt() }
    LaunchedEffect(activeBan, adminAccess.isSuperAdmin) {
        repository.activePointEarningBlocked =
            activeBan != null && activeBan.blocksPointEarning && !adminAccess.isSuperAdmin
    }
    if (activeBan != null && activeBan.blocksAppAccess && !adminAccess.isSuperAdmin) {
        val context = LocalContext.current
        val credentialManager = remember(context) { CredentialManager.create(context) }
        BannedAccountScreen(
            banRecord = activeBan,
            onSignOut = {
                signOutWithCleanup(
                    credentialManager = credentialManager,
                    scope = rootScope,
                    beforeFirebaseSignOut = {
                        app.container.preferencesRepository.setAuthSkipped(false)
                        app.container.preferencesRepository.setSuppressAutoSignIn(true)
                    },
                    afterFirebaseSignOut = {
                        repository.prepareForSignOut()
                        app.container.notificationHub.clearAll()
                    },
                    onSignOutFailure = {
                        rootScope.launch {
                            app.container.preferencesRepository.setSuppressAutoSignIn(false)
                        }
                    },
                )
            },
        )
        return
    }

    fun navigateTopRoute(route: AppRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun handleTabSelection(tab: TopLevelTab) {
        isChromeScrollVisible = true
        val liveDest = navController.currentDestination
        when (val action = resolveTabSelectionAction(selectedTab = tab, currentDestination = liveDest)) {
            is TabSelectionAction.ScrollToTop -> {
                scrollToTopSignals[action.tab] = (scrollToTopSignals[action.tab] ?: 0) + 1
            }
            is TabSelectionAction.PopToRoot -> {
                val popped = navController.popBackStack(action.route, inclusive = false)
                if (!popped) navigateTopRoute(action.route)
            }
            is TabSelectionAction.SwitchTab -> {
                if (navGuard.allowNavigation("tab_${tab.name}", navController, bypassLifecycleCheck = true)) {
                    navigateTopRoute(action.route)
                }
            }
        }
    }

    fun navigateSingleTopGuarded(route: AppRoute, key: String) {
        if (!navGuard.allowNavigation(key, navController)) return
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    fun openAnimeSafe(slug: String) {
        val (providerId, providerSlug) = AnimeProviderId.ANIMEAV1.splitStorageKey(slug)
        val validated = AnimeDetailRoute(providerSlug, providerId).validatedOrNull() ?: return
        navigateSingleTopGuarded(validated, "detail_${providerId.key}_${validated.slug}")
    }

    fun openAnimeSummarySafe(anime: AnimeSummary) {
        val validated = AnimeDetailRoute(
            slug = anime.slug,
            providerId = anime.providerId,
            canonicalUrl = anime.canonicalUrl,
        ).validatedOrNull() ?: return
        navigateSingleTopGuarded(validated, "detail_${anime.sourceKey}")
    }

    fun openPlayerSafe(
        slug: String,
        episodeNumber: Int,
        animeTitle: String?,
        posterUrl: String?,
        categoryId: Int,
        providerId: AnimeProviderId = AnimeProviderId.ANIMEAV1,
        canonicalAnimeUrl: String? = null,
        canonicalEpisodeUrl: String? = null,
    ) {
        val validated = PlayerRoute(
            slug = slug,
            episodeNumber = episodeNumber,
            category = AnimeCategory.fromId(categoryId),
            previewTitle = animeTitle,
            previewPosterUrl = posterUrl,
            providerId = providerId,
            canonicalAnimeUrl = canonicalAnimeUrl,
            canonicalEpisodeUrl = canonicalEpisodeUrl,
        ).validatedOrNull() ?: return
        navigateSingleTopGuarded(
            validated,
            "player_${validated.providerId.key}_${validated.slug}_${validated.episodeNumber}",
        )
    }

    fun openPublicProfileSafe(uid: String) {
        val validated = PublicProfileRoute(uid).validatedOrNull() ?: return
        navigateSingleTopGuarded(validated, "public_${validated.userId}")
    }

    fun requestReport(req: ReportRequest) {
        if (currentUserId == "guest") {
            rootScope.launch {
                app.container.notificationHub.post(
                    message = "Conecta Google para enviar reportes.",
                    severity = NotificationSeverity.WARNING,
                    dedupKey = "report_guest",
                )
            }
            return
        }
        pendingReportRequest = req
    }

    val handleEventCta: (GlobalEventAnnouncement) -> Unit = { event ->
        when (event.ctaType) {
            EventCtaType.STORE, EventCtaType.PROFILE -> handleTabSelection(TopLevelTab.PROFILE)
            EventCtaType.ANIME -> openAnimeSafe(event.ctaTarget)
            EventCtaType.EXTERNAL_URL -> {
                if (!UrlSecurity.openExternalHttpsUrl(appContext, event.ctaTarget)) {
                    rootScope.launch {
                        app.container.notificationHub.post(
                            message = "El enlace externo no es válido o no pudo abrirse.",
                            severity = NotificationSeverity.WARNING,
                            dedupKey = "event_ext_url_err",
                        )
                    }
                }
            }
            EventCtaType.NONE -> Unit
        }
    }

    val handleNotificationCta: (NotificationCtaType, String) -> Unit = { ctaType, rawTarget ->
        when (ctaType) {
            NotificationCtaType.HOME -> handleTabSelection(TopLevelTab.HOME)
            NotificationCtaType.PROFILE, NotificationCtaType.STORE -> handleTabSelection(TopLevelTab.PROFILE)
            NotificationCtaType.ANIME -> openAnimeSafe(rawTarget)
            NotificationCtaType.EXTERNAL_URL -> {
                if (!UrlSecurity.openExternalHttpsUrl(appContext, rawTarget)) {
                    rootScope.launch {
                        app.container.notificationHub.post(
                            message = "El enlace de la notificación no es válido.",
                            severity = NotificationSeverity.WARNING,
                            dedupKey = "notif_ext_url_err",
                        )
                    }
                }
            }
            NotificationCtaType.NONE -> Unit
        }
    }

    val notificationsRepoForSync = app.container.adminNotificationsRepository
    LaunchedEffect(notificationsRepoForSync, currentUserId) {
        val repo = notificationsRepoForSync ?: return@LaunchedEffect
        val coordinator = RemoteNotificationCoordinator(
            notificationsRepo = repo,
            preferences = app.container.preferencesRepository,
            notificationHub = app.container.notificationHub,
        )
        val job = coordinator.observeAndDispatch(
            scope = this,
            currentUserId = currentUserId,
            onActionTrigger = handleNotificationCta,
        )
        job.join()
    }

    val backdropCapture = rememberBackdropCaptureState(
        enabled = tokens.elevation.useOpticalBlur && shouldShowChrome && !transitionState.isDexShellMounted && !isPlayerActive,
    )
    // No simulated badges: populated only when a real reactive unread source is wired.
    val dockBadges: Map<TopLevelTab, DockBadge> = remember { emptyMap() }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = shellAlpha
                    scaleX = shellScale
                    scaleY = shellScale
                    translationY = with(density) { shellShiftDp.dp.toPx() }
                },
        ) {
            if (transitionState.isDexShellMounted && dexClassicOverlay == null) {
                val activeLoadingEpoch = (transitionPhase as? com.example.modo_dex.core.SmartDexTransitionPhase.Loading)
                    ?.request
                    ?.takeIf { it.targetIsDex }
                    ?.epoch
                com.example.modo_dex.ui.shell.DexShell(
                    app = app,
                    currentUserId = currentUserId,
                    rootViewModelStoreOwner = rootViewModelStoreOwner,
                    snapshot = effectiveSnapshot,
                    settingsActions = dexSettingsActions,
                    onOpenFullSettings = { dexClassicOverlay = "settings" },
                    onOpenAppearanceStudio = { dexClassicOverlay = "appearance" },
                    onExitApp = {
                        (appContext as? ComponentActivity)?.finish()
                    },
                    resetToHomeSignal = dexResetToHomeSignal,
                    onHomeReady = if (activeLoadingEpoch != null) {
                        { homeFrameReadyEpoch = activeLoadingEpoch }
                    } else {
                        null
                    },
                    onPlayerActiveChanged = { active -> isDexPlayerActive = active },
                )
            } else if (transitionState.isDexShellMounted && dexClassicOverlay != null) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    viewModelStoreOwner = rootViewModelStoreOwner,
                    key = "settings_$currentUserId",
                    factory = SettingsViewModel.factory(
                        repository = repository,
                        notificationHub = app.container.notificationHub,
                    ),
                )
                ArcticBackdrop(modifier = Modifier.fillMaxSize()) {
                    when (dexClassicOverlay) {
                        "appearance" -> AppearanceStudioScreen(
                            viewModel = settingsViewModel,
                            contentBottomPadding = 24.dp,
                            onBack = { dexClassicOverlay = null },
                        )
                        else -> SettingsScreen(
                            viewModel = settingsViewModel,
                            contentBottomPadding = 24.dp,
                            onBack = { dexClassicOverlay = null },
                            onOpenAppearanceStudio = { dexClassicOverlay = "appearance" },
                            onOpenDexModeSettings = triggerManualDexToggle,
                            dexModeSubtitle = "Activo — tocar para volver al modo móvil",
                        )
                    }
                }
            } else {
                val activeMobileLoadingEpoch = (transitionPhase as? com.example.modo_dex.core.SmartDexTransitionPhase.Loading)
                    ?.request
                    ?.takeIf { !it.targetIsDex }
                    ?.epoch
                CompositionLocalProvider(LocalBackdropCapture provides backdropCapture) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = shouldUseNavigationRail(maxWidth = maxWidth, maxHeight = maxHeight)
                        val dockReservedPadding = if (useRail) {
                            12.dp
                        } else if (measuredBottomDockHeightPx > 0) {
                            with(density) { measuredBottomDockHeightPx.toDp() }
                        } else {
                            92.dp
                        }
                        val railReservedStartPadding = if (useRail && shouldShowChrome) {
                            if (measuredSideRailWidthPx > 0) {
                                with(density) { measuredSideRailWidthPx.toDp() }
                            } else {
                                88.dp
                            }
                        } else {
                            0.dp
                        }

                        // Recorded layer: atmospheric backdrop + screen content ONLY (never wraps overlays)
                        ArcticBackdrop(
                            modifier = Modifier
                                .fillMaxSize()
                                .backdropSource(backdropCapture)
                                .nestedScroll(nestedScrollHideConnection),
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = HomeRoute,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                            composable<HomeRoute> {
                                LaunchedEffect(activeMobileLoadingEpoch) {
                                    if (activeMobileLoadingEpoch != null) {
                                        withFrameNanos { }
                                        homeFrameReadyEpoch = activeMobileLoadingEpoch
                                    }
                                }
                                HomeScreen(
                                    viewModel = homeViewModel,
                                    onOpenAnime = ::openAnimeSafe,
                        onOpenSearch = { handleTabSelection(TopLevelTab.SEARCH) },
                        onPlayEpisode = ::openPlayerSafe,
                        contentBottomPadding = dockReservedPadding,
                        contentStartPadding = railReservedStartPadding,
                        scrollToTopSignal = scrollToTopSignals[TopLevelTab.HOME] ?: 0,
                        profilePreview = ownProfile,
                        activeGlobalEvents = activeGlobalEvents,
                        isSignedIn = currentUserId != "guest",
                        onEventCtaClick = handleEventCta,
                        onOpenProfile = { handleTabSelection(TopLevelTab.PROFILE) },
                    )
                }

                composable<SearchRoute> {
                    val searchViewModel: SearchViewModel = viewModel(
                        viewModelStoreOwner = rootViewModelStoreOwner,
                        key = "search_$currentUserId",
                        factory = SearchViewModel.factory(repository),
                    )
                    SearchScreen(
                        viewModel = searchViewModel,
                        onOpenAnime = ::openAnimeSummarySafe,
                        onOpenAnimeSlug = ::openAnimeSafe,
                        contentBottomPadding = dockReservedPadding,
                        contentStartPadding = railReservedStartPadding,
                        scrollToTopSignal = scrollToTopSignals[TopLevelTab.SEARCH] ?: 0,
                        activeGlobalEvents = activeGlobalEvents,
                        isSignedIn = currentUserId != "guest",
                        onEventCtaClick = handleEventCta,
                    )
                }

                composable<CollectionRoute> {
                    val collectionViewModel: CollectionViewModel = viewModel(
                        viewModelStoreOwner = rootViewModelStoreOwner,
                        key = "collection_$currentUserId",
                        factory = CollectionViewModel.factory(repository),
                    )
                    CollectionScreen(
                        viewModel = collectionViewModel,
                        onOpenAnime = ::openAnimeSafe,
                        onPlayEpisode = ::openPlayerSafe,
                        onExploreSearch = { handleTabSelection(TopLevelTab.SEARCH) },
                        onExploreHome = { handleTabSelection(TopLevelTab.HOME) },
                        contentBottomPadding = dockReservedPadding,
                        contentStartPadding = railReservedStartPadding,
                        scrollToTopSignal = scrollToTopSignals[TopLevelTab.COLLECTION] ?: 0,
                        activeGlobalEvents = activeGlobalEvents,
                        isSignedIn = currentUserId != "guest",
                        onEventCtaClick = handleEventCta,
                    )
                }

                composable<StatsRoute> {
                    val statsViewModel: StatsViewModel = viewModel(
                        key = "stats_$currentUserId",
                        factory = StatsViewModel.factory(repository),
                    )
                    StatsScreen(
                        viewModel = statsViewModel,
                        onPlayTitle = { metric ->
                            openPlayerSafe(
                                slug = metric.slug,
                                episodeNumber = metric.lastEpisodeNumber,
                                animeTitle = metric.title,
                                posterUrl = metric.posterUrl,
                                categoryId = metric.categoryId,
                            )
                        },
                        onOpenAnime = ::openAnimeSafe,
                        contentBottomPadding = dockReservedPadding,
                        contentStartPadding = railReservedStartPadding,
                        scrollToTopSignal = scrollToTopSignals[TopLevelTab.STATS] ?: 0,
                        activeGlobalEvents = activeGlobalEvents,
                        isSignedIn = currentUserId != "guest",
                        onEventCtaClick = handleEventCta,
                    )
                }

                composable<ProfileRoute> {
                    ProfileHubScreen(
                        viewModel = profileViewModel,
                        onOpenAdminConsole = {
                            if (NavigationPolicy.canOpenAdminConsole(adminAccess.hasAnyAccess, currentUserId)) {
                                navigateSingleTopGuarded(AdminConsoleRoute, "admin_console")
                            } else {
                                rootScope.launch {
                                    app.container.notificationHub.post(
                                        message = app.getString(R.string.nav_admin_restricted_notice),
                                        severity = NotificationSeverity.WARNING,
                                        dedupKey = "admin_denied",
                                    )
                                }
                            }
                        },
                        onOpenPublicProfile = ::openPublicProfileSafe,
                        onOpenAnime = ::openAnimeSafe,
                        onOpenStats = { handleTabSelection(TopLevelTab.STATS) },
                        onOpenEconomyHub = { tab ->
                            navigateSingleTopGuarded(EconomyHubRoute(initialTab = tab), "economy_${tab.name}")
                        },
                        onEventCtaClick = handleEventCta,
                        contentBottomPadding = dockReservedPadding,
                        contentStartPadding = railReservedStartPadding,
                        scrollToTopSignal = scrollToTopSignals[TopLevelTab.PROFILE] ?: 0,
                    )
                }

                composable<EconomyHubRoute>(
                    typeMap = NavigationPolicy.routeTypeMap,
                ) { entry ->
                    val route = entry.toRoute<EconomyHubRoute>()
                    val economySummary by profileViewModel.economySummary.collectAsStateWithLifecycle()
                    val walletState by profileViewModel.walletState.collectAsStateWithLifecycle()
                    val ownBan by profileViewModel.ownBanRecord.collectAsStateWithLifecycle()
                    val isSanctioned = ownBan?.takeIf { it.isActiveAt() }?.blocksPointEarning == true &&
                        !adminAccess.isSuperAdmin
                    val ledgerRepo = app.container.economyLedgerRepository
                    val engagementRepo = app.container.economyEngagementRepository
                    val socialRepo = app.container.economySocialRepository
                    val communityRepo = app.container.communityProfileRepository
                    val adminRepo = app.container.adminControlRepository
                    if (ledgerRepo == null || engagementRepo == null || socialRepo == null ||
                        communityRepo == null || adminRepo == null
                    ) {
                        LaunchedEffect(Unit) {
                            app.container.notificationHub.post(
                                message = "Conecta Firebase (google-services.json) para usar el Hub de Economía.",
                                severity = NotificationSeverity.WARNING,
                                dedupKey = "economy_no_firebase",
                            )
                            navController.popBackStack()
                        }
                        return@composable
                    }
                    val economyVm: EconomyHubViewModel = viewModel(
                        key = "economy_${currentUserId}_${route.initialTab.name}",
                        factory = EconomyHubViewModel.factory(
                            ledgerRepo = ledgerRepo,
                            engagementRepo = engagementRepo,
                            socialRepo = socialRepo,
                            communityRepo = communityRepo,
                            adminRepo = adminRepo,
                            preferences = app.container.preferencesRepository,
                            notificationHub = app.container.notificationHub,
                            currentUserId = currentUserId,
                        ),
                    )
                    EconomyHubScreen(
                        viewModel = economyVm,
                        ownProfile = ownProfile,
                        baseEconomySummary = economySummary,
                        ownedItemsCount = walletState.ownedItemIds.size,
                        isSanctioned = isSanctioned,
                        initialTab = route.initialTab,
                        onOpenPublicProfile = ::openPublicProfileSafe,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable<AdminConsoleRoute> {
                    if (!NavigationPolicy.canOpenAdminConsole(adminAccess.hasAnyAccess, currentUserId)) {
                        LaunchedEffect(Unit) {
                            app.container.notificationHub.post(
                                message = app.getString(R.string.nav_admin_restricted_notice),
                                severity = NotificationSeverity.WARNING,
                                dedupKey = "admin_route_guard",
                            )
                            navController.popBackStack()
                        }
                        return@composable
                    }
                    val commRepo = app.container.communityProfileRepository
                    val admRepo = app.container.adminControlRepository
                    val admExtRepo = app.container.adminExtendedRepository
                    val repRepo = app.container.moderationReportsRepository
                    val admEcoOpsRepo = app.container.adminEconomyOpsRepository
                    val ecoEngRepo = app.container.economyEngagementRepository
                    val ecoSocRepo = app.container.economySocialRepository
                    val ecoLedgerRepo = app.container.economyLedgerRepository
                    if (commRepo == null || admRepo == null || admExtRepo == null || repRepo == null ||
                        admEcoOpsRepo == null || ecoEngRepo == null || ecoSocRepo == null || ecoLedgerRepo == null
                    ) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                        return@composable
                    }
                    val adminViewModel: AdminConsoleViewModel = viewModel(
                        viewModelStoreOwner = rootViewModelStoreOwner,
                        key = "admin_$currentUserId",
                        factory = AdminConsoleViewModel.factory(
                            communityRepo = commRepo,
                            adminRepo = admRepo,
                            adminExtRepo = admExtRepo,
                            reportsRepo = repRepo,
                            notificationHub = app.container.notificationHub,
                            currentUserId = currentUserId,
                            preferences = app.container.preferencesRepository,
                            adminEconomyOpsRepo = admEcoOpsRepo,
                            economyEngagementRepo = ecoEngRepo,
                            economySocialRepo = ecoSocRepo,
                            economyLedgerRepo = ecoLedgerRepo,
                            notificationsRepo = app.container.adminNotificationsRepository,
                        ),
                    )
                    AdminConsoleScreen(
                        viewModel = adminViewModel,
                        ownProfile = ownProfile,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = {
                            lastAdminTab = AdminConsoleTab.EVENTS
                            navigateSingleTopGuarded(AdminNotificationsRoute, "admin_notifications")
                        },
                        initialTab = lastAdminTab,
                        onTabChanged = { lastAdminTab = it },
                    )
                }

                composable<AdminNotificationsRoute> {
                    if (!NavigationPolicy.canOpenAdminConsole(adminAccess.hasAnyAccess, currentUserId)) {
                        LaunchedEffect(Unit) {
                            app.container.notificationHub.post(
                                message = app.getString(R.string.nav_admin_restricted_notice),
                                severity = NotificationSeverity.WARNING,
                                dedupKey = "admin_route_guard",
                            )
                            navController.popBackStack()
                        }
                        return@composable
                    }
                    val commRepo = app.container.communityProfileRepository
                    val admRepo = app.container.adminControlRepository
                    val admExtRepo = app.container.adminExtendedRepository
                    val repRepo = app.container.moderationReportsRepository
                    val admEcoOpsRepo = app.container.adminEconomyOpsRepository
                    val ecoEngRepo = app.container.economyEngagementRepository
                    val ecoSocRepo = app.container.economySocialRepository
                    val ecoLedgerRepo = app.container.economyLedgerRepository
                    if (commRepo == null || admRepo == null || admExtRepo == null || repRepo == null ||
                        admEcoOpsRepo == null || ecoEngRepo == null || ecoSocRepo == null || ecoLedgerRepo == null
                    ) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                        return@composable
                    }
                    val adminViewModel: AdminConsoleViewModel = viewModel(
                        viewModelStoreOwner = rootViewModelStoreOwner,
                        key = "admin_$currentUserId",
                        factory = AdminConsoleViewModel.factory(
                            communityRepo = commRepo,
                            adminRepo = admRepo,
                            adminExtRepo = admExtRepo,
                            reportsRepo = repRepo,
                            notificationHub = app.container.notificationHub,
                            currentUserId = currentUserId,
                            preferences = app.container.preferencesRepository,
                            adminEconomyOpsRepo = admEcoOpsRepo,
                            economyEngagementRepo = ecoEngRepo,
                            economySocialRepo = ecoSocRepo,
                            economyLedgerRepo = ecoLedgerRepo,
                            notificationsRepo = app.container.adminNotificationsRepository,
                        ),
                    )
                    AdminNotificationsScreen(
                        viewModel = adminViewModel,
                        onBack = {
                            lastAdminTab = AdminConsoleTab.EVENTS
                            navController.popBackStack(AdminNotificationsRoute, inclusive = true)
                        },
                        onSelectAdminTab = { tab ->
                            lastAdminTab = tab
                            navController.popBackStack(AdminNotificationsRoute, inclusive = true)
                        },
                    )
                }

                composable<PublicProfileRoute> { entry ->
                    val route = entry.toRoute<PublicProfileRoute>().validatedOrNull()
                    if (route == null) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                        return@composable
                    }
                    PublicProfileScreen(
                        userId = route.userId,
                        viewModel = profileViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenAnime = ::openAnimeSafe,
                        isOwnProfile = route.userId == currentUserId,
                        onReportProfile = { targetProfile ->
                            val label = targetProfile.displayIdentity.ifBlank { "Perfil" }
                            requestReport(
                                ReportRequest(
                                    reportType = ReportType.PROFILE,
                                    targetId = targetProfile.userId,
                                    targetLabel = label,
                                    targetUserId = targetProfile.userId,
                                ),
                            )
                        },
                        onSendGiftClick = {
                            navigateSingleTopGuarded(
                                EconomyHubRoute(initialTab = EconomyTab.GIFTS),
                                "economy_GIFTS",
                            )
                        },
                    )
                }

                composable<SettingsRoute> {
                    val settingsViewModel: SettingsViewModel = viewModel(
                        key = "settings_$currentUserId",
                        factory = SettingsViewModel.factory(
                            repository = repository,
                            notificationHub = app.container.notificationHub,
                        ),
                    )
                    SettingsScreen(
                        viewModel = settingsViewModel,
                        contentBottomPadding = 24.dp,
                        onBack = { navController.popBackStack() },
                        onOpenAppearanceStudio = {
                            navigateSingleTopGuarded(AppearanceStudioRoute, "appearance_studio")
                        },
                        onOpenDexModeSettings = triggerManualDexToggle,
                        dexModeSubtitle = "Cambiar ahora al entorno de escritorio",
                        onOpenRedeemCode = {
                            if (currentUserId == "guest") {
                                rootScope.launch {
                                    app.container.notificationHub.post(
                                        message = "Conecta Google para canjear códigos en tu cuenta.",
                                        severity = NotificationSeverity.WARNING,
                                        dedupKey = "redeem_guest",
                                    )
                                }
                            } else {
                                showRedeemDialog = true
                            }
                        },
                        onOpenSupportReport = {
                            requestReport(
                                ReportRequest(
                                    reportType = ReportType.SUPPORT,
                                    targetId = "app_support_$currentUserId",
                                    targetLabel = "Soporte de cuenta o fallo técnico",
                                    targetUserId = currentUserId,
                                ),
                            )
                        },
                        onOpenEconomyHub = {
                            navigateSingleTopGuarded(
                                EconomyHubRoute(initialTab = EconomyTab.OVERVIEW),
                                "economy_OVERVIEW",
                            )
                        },
                    )
                }

                composable<AppearanceStudioRoute> {
                    val settingsViewModel: SettingsViewModel = viewModel(
                        key = "settings_$currentUserId",
                        factory = SettingsViewModel.factory(
                            repository = repository,
                            notificationHub = app.container.notificationHub,
                        ),
                    )
                    AppearanceStudioScreen(
                        viewModel = settingsViewModel,
                        contentBottomPadding = 24.dp,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable<AnimeDetailRoute> { entry ->
                    val route = entry.toRoute<AnimeDetailRoute>().validatedOrNull()
                    if (route == null) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                        return@composable
                    }
                    val detailVm: AnimeDetailViewModel = viewModel(
                        key = "detail_${route.providerId.key}_${route.slug}",
                        factory = AnimeDetailViewModel.factory(
                            route.slug,
                            repository,
                            route.providerId,
                            route.canonicalUrl,
                        ),
                    )
                    AnimeDetailScreen(
                        viewModel = detailVm,
                        onBack = { navController.popBackStack() },
                        onPlayEpisode = { detail, epNum ->
                            openPlayerSafe(
                                slug = detail.slug,
                                episodeNumber = epNum,
                                animeTitle = detail.title,
                                posterUrl = detail.posterUrl,
                                categoryId = detail.categoryId,
                                providerId = detail.providerId,
                                canonicalAnimeUrl = detail.canonicalUrl,
                                canonicalEpisodeUrl = detail.episodes
                                    .firstOrNull { it.number == epNum }
                                    ?.canonicalUrl,
                            )
                        },
                    )
                }

                composable<PlayerRoute>(
                    typeMap = NavigationPolicy.routeTypeMap,
                ) { entry ->
                    val route = entry.toRoute<PlayerRoute>().validatedOrNull()
                    if (route == null) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                        return@composable
                    }
                    val playerVm: PlayerViewModel = viewModel(
                        key = "player_${route.providerId.key}_${route.slug}_${route.episodeNumber}",
                        factory = PlayerViewModel.factory(
                            slug = route.slug,
                            episodeNumber = route.episodeNumber,
                            previewTitle = route.previewTitle,
                            previewPosterUrl = route.previewPosterUrl,
                            initialCategoryId = route.category.categoryId,
                            repository = repository,
                            providerId = route.providerId,
                            canonicalAnimeUrl = route.canonicalAnimeUrl,
                            canonicalEpisodeUrl = route.canonicalEpisodeUrl,
                        ),
                    )
                    val playerState by playerVm.uiState.collectAsStateWithLifecycle()
                    PlayerScreen(
                        animeTitle = playerState.displayTitle,
                        viewModel = playerVm,
                        onBack = { navController.popBackStack() },
                        onPlaybackUiModeChanged = { isFullscreen, isInPipMode ->
                            isPlayerFullscreen = isFullscreen
                            isPlayerInPipMode = isInPipMode
                            app.container.notificationHub.setPlaybackUiMode(
                                isFullscreen = isFullscreen,
                                isInPipMode = isInPipMode,
                            )
                        },
                        onFullscreenOrientationRequest = handlePlayerFullscreenOrientation,
                        onReportEpisode = { epNum, serverName ->
                            val epKey = "${route.slug}__ep_$epNum"
                            val srvSuffix = serverName.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                            requestReport(
                                ReportRequest(
                                    reportType = ReportType.EPISODE,
                                    targetId = epKey,
                                    targetLabel = "${playerState.displayTitle} • Ep. $epNum$srvSuffix",
                                    episodeKey = epKey,
                                    serverName = serverName,
                                ),
                            )
                        },
                        commentsContent = { activeEpisodeNumber ->
                            // Lazy: EpisodeCommentsViewModel is instantiated ONLY when the user opens comments.
                            val commentsVm: EpisodeCommentsViewModel = viewModel(
                                key = "comments_${currentUserId}_${route.slug}",
                                factory = EpisodeCommentsViewModel.factory(
                                    currentUserId = currentUserId,
                                    commentsRepo = app.container.episodeCommentsRepository,
                                    communityRepo = app.container.communityProfileRepository,
                                    notificationHub = app.container.notificationHub,
                                    economyLedgerRepo = app.container.economyLedgerRepository,
                                ),
                            )
                            EpisodeCommentsSection(
                                slug = route.slug,
                                episodeNumber = activeEpisodeNumber,
                                viewModel = commentsVm,
                                onOpenPublicProfile = ::openPublicProfileSafe,
                            )
                        },
                    )
                }
                }
            }

            if (shouldShowChrome && currentTab != null) {
                val chromeVisible = isChromeScrollVisible
                if (useRail) {
                    FloatingNavigationRail(
                        selectedTab = currentTab,
                        onSelectTab = ::handleTabSelection,
                        onLongPressProfile = {
                            navigateSingleTopGuarded(SettingsRoute, "settings")
                        },
                        isVisible = true,
                        badges = dockBadges,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .onSizeChanged { measuredSideRailWidthPx = it.width },
                    )
                } else {
                    FloatingBottomDock(
                        selectedTab = currentTab,
                        onSelectTab = ::handleTabSelection,
                        onLongPressProfile = {
                            navigateSingleTopGuarded(SettingsRoute, "settings")
                        },
                        isVisible = chromeVisible,
                        badges = dockBadges,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .onSizeChanged { measuredBottomDockHeightPx = it.height },
                    )
                }
            }

            val liveNotification by app.container.notificationHub.currentNotification.collectAsStateWithLifecycle()
            val effectiveNotificationMode = com.example.ui.components.resolveNotificationLayoutMode(
                preset = liveNotification?.styleOverride ?: com.example.domain.model.NotificationStylePreset.THEME_DEFAULT,
                fallback = tokens.layout.notificationMode,
            )
            val isBottomSnackbar = effectiveNotificationMode == com.example.ui.theme.NotificationLayoutMode.BOTTOM_SNACKBAR
            val hasVisibleBottomDock = shouldShowChrome && !useRail && isChromeScrollVisible
            NotificationPillOverlay(
                hub = app.container.notificationHub,
                bottomInsetPadding = if (hasVisibleBottomDock) dockReservedPadding + 8.dp else 12.dp,
                applyBottomNavBarInsets = !hasVisibleBottomDock,
                modifier = Modifier
                    .align(if (isBottomSnackbar) Alignment.BottomCenter else Alignment.TopCenter)
                    .zIndex(50f),
            )

        val activeCoordinator = app.container.firestoreSyncCoordinator
        if (pendingCollision != null && activeCoordinator != null) {
            HandleCollisionDialog(
                pending = pendingCollision!!,
                syncCoordinator = activeCoordinator,
                notificationHub = app.container.notificationHub,
            )
        }

        pendingReportRequest?.let { req ->
            SubmitReportDialog(
                reportType = req.reportType,
                targetLabel = req.targetLabel,
                busy = isSubmittingReport,
                onDismiss = { if (!isSubmittingReport) pendingReportRequest = null },
                onSubmit = { reason, details ->
                    if (isSubmittingReport) return@SubmitReportDialog
                    isSubmittingReport = true
                    rootScope.launch {
                        try {
                            val reportsRepo = app.container.moderationReportsRepository
                            if (reportsRepo == null) {
                                pendingReportRequest = null
                                app.container.notificationHub.post(
                                    message = "Firebase no está configurado en este entorno.",
                                    severity = NotificationSeverity.WARNING,
                                    dedupKey = "report_no_firebase",
                                )
                                return@launch
                            }
                            val res = reportsRepo.submitReport(
                                reportType = req.reportType,
                                targetId = req.targetId,
                                targetLabel = req.targetLabel,
                                targetUserId = req.targetUserId,
                                episodeKey = req.episodeKey,
                                serverName = req.serverName,
                                reporterHandle = ownProfile.formattedHandle,
                                reason = reason,
                                details = details,
                            )
                            res.fold(
                                onSuccess = {
                                    pendingReportRequest = null
                                    app.container.notificationHub.post(
                                        message = "Reporte enviado. Gracias por avisar.",
                                        severity = NotificationSeverity.SUCCESS,
                                        dedupKey = "report_sent",
                                    )
                                },
                                onFailure = { err ->
                                    app.container.notificationHub.post(
                                        message = err.localizedMessage ?: "No se pudo enviar el reporte.",
                                        severity = NotificationSeverity.ERROR,
                                        dedupKey = "report_error",
                                    )
                                },
                            )
                        } finally {
                            isSubmittingReport = false
                        }
                    }
                },
            )
        }

        if (showRedeemDialog) {
            RedeemCodeDialog(
                busy = isStoreBusy,
                isGuest = currentUserId == "guest",
                onDismiss = { if (!isStoreBusy) showRedeemDialog = false },
                onSubmit = { code ->
                    profileViewModel.redeemCode(
                        rawCode = code,
                        onSuccess = { showRedeemDialog = false },
                    )
                },
            )
        }

                LaunchedEffect(mobileResetToHomePending, transitionState.isDexShellMounted) {
                    if (mobileResetToHomePending && !transitionState.isDexShellMounted) {
                        runCatching {
                            navController.navigate(HomeRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    inclusive = false
                                    saveState = false
                                }
                                launchSingleTop = true
                                restoreState = false
                            }
                        }
                        isChromeScrollVisible = true
                        mobileResetToHomePending = false
                    }
                }
            }
        }
            }
        }

        if (transitionPhase.isTransitioning) {
            com.example.modo_dex.ui.components.DexTransitionOverlay(
                phase = transitionPhase,
                reducedMotion = isReducedMotion,
                allowAmbientMotion = allowTransitionAmbient,
                modifier = Modifier.zIndex(100f),
            )
        }
    }
}
