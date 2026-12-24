package com.example.modo_dex.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.example.modo_dex.navigation.DexBackAction
import com.example.modo_dex.navigation.DexBackCoordinator
import com.example.modo_dex.navigation.DexKeyCommand
import com.example.modo_dex.navigation.DexKeyDispatcher
import com.example.modo_dex.performance.LocalDexBudget
import com.example.modo_dex.platform.PlatformCapabilities
import com.example.modo_dex.ux.DpadSeekDebouncer
import com.example.ui.screens.player.LocalPlayerHudExternalConfig
import com.example.ui.screens.player.PlayerExternalHudState
import com.example.ui.screens.player.PlayerHudExternalConfig
import com.example.ui.screens.player.PlayerModalSheet
import com.example.ui.theme.LocalAppDesign

/**
 * Lightweight coordinator around the reused `PlayerScreen` and its original `PlayerHudOverlay`.
 * - Supplies [LocalPlayerHudExternalConfig] so the SAME player HUD runs in D-pad/TV/DeX mode
 *   with live timeline, duration, buffering, quality label, center transport controls, and overscan.
 * - Keeps comments strictly hidden (and uncomposed) until opened manually via button or key `C`.
 * - Coalesces rapid D-pad LEFT/RIGHT seeks over the performance budget debounce window.
 * - Renders translucent right-side overlay panels for Episodes, Audio/Servers, Speed, and Comments.
 */
@Composable
fun DexPlayerHost(
    hudState: PlayerExternalHudState,
    capabilities: PlatformCapabilities,
    sidePanelWidthFraction: Float,
    videoContent: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val budget = LocalDexBudget.current
    val scope = rememberCoroutineScope()
    val hostFocusRequester = remember { FocusRequester() }

    var activePanel by remember { mutableStateOf(DexPlayerPanelType.NONE) }
    var pendingSeekDeltaMs by remember { mutableLongStateOf(0L) }
    var isHudVisible by remember { mutableStateOf(true) }
    var showHudNonce by remember { mutableIntStateOf(0) }
    var hideHudNonce by remember { mutableIntStateOf(0) }

    val seekDebouncer = remember(budget.dpadSeekDebounceMs, hudState.onSeekBySeconds) {
        DpadSeekDebouncer(
            debounceMs = budget.dpadSeekDebounceMs,
            onCommitSeek = { accumulatedMs ->
                val sec = (accumulatedMs / 1000L).toInt()
                if (sec != 0) {
                    hudState.onSeekBySeconds(sec)
                }
                pendingSeekDeltaMs = 0L
            },
        )
    }

    DisposableEffect(seekDebouncer) {
        onDispose { seekDebouncer.cancel() }
    }

    val requestShowHud = {
        showHudNonce++
    }

    val handleBack: () -> Unit = {
        when (
            DexBackCoordinator.resolve(
                isPanelOpen = activePanel != DexPlayerPanelType.NONE,
                isPlayerScreen = true,
                isPlayerHudVisible = isHudVisible,
            )
        ) {
            DexBackAction.CLOSE_PANEL -> {
                activePanel = DexPlayerPanelType.NONE
                requestShowHud()
            }

            DexBackAction.HIDE_PLAYER_HUD -> {
                hideHudNonce++
            }

            else -> hudState.onBack()
        }
    }

    BackHandler(onBack = handleBack)

    LaunchedEffect(Unit) {
        runCatching { hostFocusRequester.requestFocus() }
    }

    val externalConfig = remember(
        capabilities.overscanHorizontal,
        capabilities.overscanVertical,
        capabilities.enableHoverFeedback,
        hudState.commentsContent != null,
        activePanel,
        pendingSeekDeltaMs,
        showHudNonce,
        hideHudNonce,
    ) {
        PlayerHudExternalConfig(
            dpadMode = true,
            overscanHorizontal = capabilities.overscanHorizontal,
            overscanVertical = capabilities.overscanVertical,
            enableHover = capabilities.enableHoverFeedback,
            hasComments = hudState.commentsContent != null,
            externalPanelOpen = activePanel != DexPlayerPanelType.NONE,
            pendingSeekPreviewDeltaMs = pendingSeekDeltaMs,
            onOpenCommentsPanel = if (hudState.commentsContent != null) {
                { activePanel = DexPlayerPanelType.COMMENTS }
            } else {
                null
            },
            onOpenPanel = { sheet ->
                activePanel = when (sheet) {
                    PlayerModalSheet.EPISODES -> DexPlayerPanelType.EPISODES
                    PlayerModalSheet.AUDIO_AND_SERVERS -> DexPlayerPanelType.SERVERS
                    PlayerModalSheet.SPEED -> DexPlayerPanelType.SPEED
                    PlayerModalSheet.NONE -> DexPlayerPanelType.NONE
                }
            },
            onRequestShowHudNonce = showHudNonce,
            onRequestHideHudNonce = hideHudNonce,
            onHudVisibilityChanged = { visible -> isHudVisible = visible },
            onExternalSeekDelta = { sec ->
                pendingSeekDeltaMs = seekDebouncer.enqueue(sec * 1000L, scope)
            },
        )
    }

    val panelAnimMs = if (budget.animationDurationMs <= 0) 0 else 200

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(hostFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                // Let open side panels handle D-pad navigation; intercept only Escape/Back/E/C shortcuts
                if (activePanel != DexPlayerPanelType.NONE) {
                    return@onPreviewKeyEvent when (event.key) {
                        Key.Escape, Key.Back -> {
                            activePanel = DexPlayerPanelType.NONE
                            requestShowHud()
                            true
                        }

                        Key.E -> {
                            activePanel = if (activePanel == DexPlayerPanelType.EPISODES) {
                                requestShowHud()
                                DexPlayerPanelType.NONE
                            } else {
                                DexPlayerPanelType.EPISODES
                            }
                            true
                        }

                        Key.C -> {
                            activePanel = if (activePanel == DexPlayerPanelType.COMMENTS) {
                                requestShowHud()
                                DexPlayerPanelType.NONE
                            } else if (hudState.commentsContent != null) {
                                DexPlayerPanelType.COMMENTS
                            } else {
                                activePanel
                            }
                            true
                        }

                        else -> false
                    }
                }

                // When HUD is hidden, intercept D-pad LEFT/RIGHT directly for debounced seeking
                if (!isHudVisible && (event.key == Key.DirectionLeft || event.key == Key.DirectionRight)) {
                    val dir = if (event.key == Key.DirectionRight) 1L else -1L
                    val deltaMs = dir * hudState.seekSeconds.coerceIn(5, 30) * 1000L
                    pendingSeekDeltaMs = seekDebouncer.enqueue(deltaMs, scope)
                    return@onPreviewKeyEvent true
                }

                // Any navigation press while HUD is hidden wakes the original PlayerHudOverlay cleanly
                if (
                    !isHudVisible && (
                        event.key == Key.DirectionCenter ||
                            event.key == Key.Enter ||
                            event.key == Key.DirectionUp ||
                            event.key == Key.DirectionDown
                        )
                ) {
                    requestShowHud()
                    return@onPreviewKeyEvent true
                }

                when (DexKeyDispatcher.parseDownCommand(event)) {
                    DexKeyCommand.PLAY_PAUSE -> {
                        hudState.onTogglePlayPause()
                        requestShowHud()
                        true
                    }

                    DexKeyCommand.SEEK_BACKWARD -> {
                        val deltaMs = -hudState.seekSeconds.coerceIn(5, 30) * 1000L
                        pendingSeekDeltaMs = seekDebouncer.enqueue(deltaMs, scope)
                        true
                    }

                    DexKeyCommand.SEEK_FORWARD -> {
                        val deltaMs = hudState.seekSeconds.coerceIn(5, 30) * 1000L
                        pendingSeekDeltaMs = seekDebouncer.enqueue(deltaMs, scope)
                        true
                    }

                    DexKeyCommand.NEXT_EPISODE -> {
                        if (hudState.hasNextEpisode) hudState.onNextEpisode()
                        requestShowHud()
                        true
                    }

                    DexKeyCommand.TOGGLE_COMMENTS -> {
                        if (hudState.commentsContent != null) {
                            activePanel = DexPlayerPanelType.COMMENTS
                        }
                        true
                    }

                    DexKeyCommand.TOGGLE_EPISODES -> {
                        activePanel = DexPlayerPanelType.EPISODES
                        true
                    }

                    DexKeyCommand.BACK -> {
                        handleBack()
                        true
                    }

                    else -> false
                }
            },
    ) {
        CompositionLocalProvider(LocalPlayerHudExternalConfig provides externalConfig) {
            videoContent(Modifier.fillMaxSize())
        }

        AnimatedVisibility(
            visible = activePanel != DexPlayerPanelType.NONE,
            enter = fadeIn(tween(panelAnimMs)),
            exit = fadeOut(tween(panelAnimMs)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.colors.scrimOverlay.copy(alpha = 0.45f)),
            ) {
                DexPlayerSidePanelHost(
                    activePanel = activePanel,
                    currentEpisodeNumber = hudState.episodeNumber,
                    episodes = hudState.episodes,
                    selectedAudio = hudState.selectedAudio,
                    preparedServers = hudState.preparedServers,
                    selectedSource = hudState.selectedSource,
                    isProbingServers = hudState.isProbingServers,
                    activeVideoQualityLabel = hudState.activeVideoQualityLabel,
                    presentationMode = hudState.presentationMode,
                    playbackSpeed = hudState.playbackSpeed,
                    directTouchPassthrough = hudState.directTouchPassthrough,
                    overscanH = capabilities.overscanHorizontal,
                    overscanV = capabilities.overscanVertical,
                    enableHover = capabilities.enableHoverFeedback,
                    onDismiss = {
                        activePanel = DexPlayerPanelType.NONE
                        requestShowHud()
                    },
                    onSelectEpisode = hudState.onSelectEpisode,
                    onSelectAudio = hudState.onSelectAudio,
                    onSelectServer = hudState.onSelectServer,
                    onSelectSpeed = hudState.onSelectSpeed,
                    onToggleDirectTouch = hudState.onToggleDirectTouch,
                    commentsContent = hudState.commentsContent,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxWidth(sidePanelWidthFraction.coerceIn(0.34f, 0.46f))
                        .animateEnterExit(
                            enter = slideInHorizontally(tween(panelAnimMs)) { it / 3 },
                            exit = slideOutHorizontally(tween(panelAnimMs)) { it / 3 },
                        ),
                )
            }
        }
    }
}
