package com.example.ui.screens.player

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.graphics.toRect
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.compose.ContentFrame
import com.example.core.device.DevicePerformance
import com.example.core.network.UrlSecurity
import com.example.domain.model.PlayerPresentationMode
import com.example.domain.model.ResolvedPlayback
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledDivider
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicLong

/**
 * True mientras el reproductor principal (nativo o iframe) está reproduciendo activamente.
 * Permite pausar decodificadores/prefetches secundarios en comentarios para evitar microcortes.
 */
val LocalMainPlaybackActive = compositionLocalOf { false }

/** Allows an external TV/DeX HUD host to suppress the touch-driven [PlayerHudOverlay] when needed. */
val LocalSuppressTouchHud = compositionLocalOf { false }

/**
 * Optional configuration provided via CompositionLocal so TV/DeX shells can reuse the
 * exact same [PlayerHudOverlay] with D-pad focus rings, overscan margins, mouse hover,
 * debounced seek previews, and external translucent side panels without duplicating the HUD.
 */
data class PlayerHudExternalConfig(
    val dpadMode: Boolean = false,
    val overscanHorizontal: Dp = 0.dp,
    val overscanVertical: Dp = 0.dp,
    val enableHover: Boolean = false,
    val hasComments: Boolean = false,
    val externalPanelOpen: Boolean = false,
    val pendingSeekPreviewDeltaMs: Long = 0L,
    val onOpenCommentsPanel: (() -> Unit)? = null,
    val onOpenPanel: ((PlayerModalSheet) -> Unit)? = null,
    val onRequestShowHudNonce: Int = 0,
    val onRequestHideHudNonce: Int = 0,
    val onHudVisibilityChanged: ((Boolean) -> Unit)? = null,
    val onExternalSeekDelta: ((Int) -> Unit)? = null,
)

val LocalPlayerHudExternalConfig = compositionLocalOf<PlayerHudExternalConfig?> { null }

/**
 * Contract exposed to an optional external host (e.g., Modo DEX) so it can wrap the
 * reused [PlayerScreen] engine and original [PlayerHudOverlay] with hardware keys and
 * translucent right-side panels.
 */
data class PlayerExternalHudState(
    val animeTitle: String,
    val episodeNumber: Int,
    val isPlaying: Boolean,
    val isProbingServers: Boolean,
    val activeVideoQualityLabel: String?,
    val presentationMode: com.example.domain.model.PlayerPresentationMode,
    val seekSeconds: Int,
    val playbackSpeed: Float,
    val useCropScale: Boolean,
    val hasNextEpisode: Boolean,
    val episodes: List<com.example.domain.model.EpisodeItem>,
    val selectedAudio: com.example.domain.model.AudioTrackType,
    val preparedServers: List<com.example.domain.model.PreparedServerEntry>,
    val selectedSource: com.example.domain.model.VideoSource?,
    val directTouchPassthrough: Boolean,
    val onBack: () -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onSeekBySeconds: (Int) -> Unit,
    val onNextEpisode: () -> Unit,
    val onSelectEpisode: (Int) -> Unit,
    val onSelectAudio: (com.example.domain.model.AudioTrackType) -> Unit,
    val onSelectServer: (com.example.domain.model.PreparedServerEntry) -> Unit,
    val onSelectSpeed: (Float) -> Unit,
    val onToggleAspectRatio: () -> Unit,
    val onToggleDirectTouch: () -> Unit,
    val commentsContent: (@Composable (episodeNumber: Int) -> Unit)?,
)

private val PlayerVideoBg = Color(0xFF000000)

@Composable
fun PlayerScreen(
    animeTitle: String,
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onReportEpisode: ((episodeNumber: Int, serverName: String) -> Unit)? = null,
    onPlaybackUiModeChanged: ((isFullscreen: Boolean, isInPipMode: Boolean) -> Unit)? = null,
    onFullscreenOrientationRequest: ((requested: Boolean) -> Unit)? = null,
    externalHudHost: (
        @Composable (
            hudState: PlayerExternalHudState,
            videoContent: @Composable (Modifier) -> Unit,
        ) -> Unit
    )? = null,
    commentsContent: (@Composable (episodeNumber: Int) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val design = LocalAppDesign.current
    val isReducedMotion = rememberReducedMotion()
    val audioManager = remember(appContext) {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    fun readDeviceMediaVolume(): Float {
        val am = audioManager ?: return 0.5f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var isInPipMode by remember { mutableStateOf(false) }
    var isLocked by rememberSaveable { mutableStateOf(false) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }
    var useCropScale by rememberSaveable { mutableStateOf(false) }
    var activeSheet by rememberSaveable { mutableStateOf(PlayerModalSheet.NONE) }
    var isMainPlaybackActivelyPlaying by remember { mutableStateOf(false) }
    var videoBoundsRect by remember { mutableStateOf<Rect?>(null) }
    var videoAspectRatio by remember { mutableFloatStateOf(16f / 9f) }
    var localNotice by remember { mutableStateOf<String?>(null) }
    var nativeTrackSelections by remember { mutableStateOf(NativeTrackSelections()) }
    var nativePlayerControlRef by remember { mutableStateOf<Player?>(null) }
    var mediaVolume by remember { mutableFloatStateOf(readDeviceMediaVolume()) }

    var pipPlaybackActions by remember { mutableStateOf<PipPlaybackActions?>(null) }
    var pipCanSeek by remember { mutableStateOf(false) }

    val playbackPositionMsRef = remember { AtomicLong(0L) }
    var lastTrackedEpisodeRef by remember { mutableIntStateOf(state.episodeNumber) }
    val isOnline by PlayerNetworkMonitor.observeOnline(context).collectAsStateWithLifecycle(
        initialValue = PlayerNetworkMonitor.isOnline(context),
    )

    var isCommentsExpanded by rememberSaveable(state.episodeNumber) { mutableStateOf(false) }
    val hasActivePlaybackSession = state.resolvedPlayback != null
    val suppressSecondaryCommentMedia = isMainPlaybackActivelyPlaying ||
        state.isLoadingSources ||
        state.isProbingServers ||
        hasActivePlaybackSession
    LaunchedEffect(hasActivePlaybackSession) {
        viewModel.setPlaybackSessionActive(hasActivePlaybackSession)
        if (!hasActivePlaybackSession) {
            isMainPlaybackActivelyPlaying = false
        }
    }
    LaunchedEffect(isOnline) {
        viewModel.setWaitingForNetwork(!isOnline && state.resolvedPlayback != null)
    }
    DisposableEffect(Unit) {
        com.example.core.runtime.RuntimeExecutionCoordinator.enterPlayer("player_screen_enter")
        com.example.ui.components.releaseWarmBannerPlayer()
        com.example.ui.components.CommentBannerVideoPool.releaseAll()
        onDispose {
            com.example.core.runtime.RuntimeExecutionCoordinator.setPlayerCommentsOpen(false)
        }
    }
    LaunchedEffect(isCommentsExpanded, isFullscreen, isInPipMode) {
        val visibleComments = isCommentsExpanded && !isFullscreen && !isInPipMode
        com.example.core.runtime.RuntimeExecutionCoordinator.setPlayerCommentsOpen(visibleComments)
    }
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.setPlaybackSessionActive(false)
            isMainPlaybackActivelyPlaying = false
        }
    }

    // M20: Leer brillo inicial real del sistema si la ventana no tiene override.
    var brightness by remember {
        val windowVal = context.findActivity()?.window?.attributes?.screenBrightness ?: -1f
        val initial = if (windowVal in 0.01f..1.0f) {
            windowVal
        } else {
            runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
            }.getOrNull()?.coerceIn(0.05f, 1.0f) ?: 0.55f
        }
        mutableFloatStateOf(initial)
    }

    // H09: Mantener pantalla encendida solo mientras se reproduce activamente (no pausado/detenido).
    DisposableEffect(context, isMainPlaybackActivelyPlaying, isInPipMode) {
        val window = context.findActivity()?.window
        val keepOn = isMainPlaybackActivelyPlaying && !isInPipMode
        if (keepOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(state.episodeNumber) {
        if (lastTrackedEpisodeRef != state.episodeNumber) {
            lastTrackedEpisodeRef = state.episodeNumber
            playbackPositionMsRef.set(state.savedPositionMs)
        } else if (playbackPositionMsRef.get() <= 0L && state.savedPositionMs > 0L) {
            playbackPositionMsRef.set(state.savedPositionMs)
        }
    }

    LaunchedEffect(state.savedPositionMs) {
        if (playbackPositionMsRef.get() <= 0L && state.savedPositionMs > 0L) {
            playbackPositionMsRef.set(state.savedPositionMs)
        }
    }

    LaunchedEffect(isLocked) {
        if (isLocked) {
            activeSheet = PlayerModalSheet.NONE
        }
    }

    // M01: Bloquear salida accidental con Back mientras los controles están bloqueados.
    BackHandler(enabled = isLocked || activeSheet != PlayerModalSheet.NONE || state.useDirectIframeTouch || isFullscreen) {
        when {
            isLocked -> localNotice = "Controles bloqueados. Mantén pulsado el candado para desbloquear."
            activeSheet != PlayerModalSheet.NONE -> activeSheet = PlayerModalSheet.NONE
            state.useDirectIframeTouch -> viewModel.toggleDirectIframeTouch()
            isFullscreen -> {
                isLocked = false
                isFullscreen = false
            }
        }
    }

    // Seguimiento de modo Picture-in-Picture
    DisposableEffect(context) {
        val componentActivity = context.findActivity() as? ComponentActivity
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            isInPipMode = info.isInPictureInPictureMode
        }
        componentActivity?.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            componentActivity?.removeOnPictureInPictureModeChangedListener(listener)
        }
    }

    val currentPipActions by rememberUpdatedState(pipPlaybackActions)
    val currentPipSeekSeconds by rememberUpdatedState(state.seekSeconds)
    val currentPipCanSeek by rememberUpdatedState(pipCanSeek)

    // Register non-exported BroadcastReceiver for system PiP playback controls
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != PipControlsController.ACTION_PIP_CONTROL) return
                val actions = currentPipActions ?: return
                val deltaSec = currentPipSeekSeconds.coerceIn(5, 60)
                when (intent.getIntExtra(PipControlsController.EXTRA_CONTROL_TYPE, 0)) {
                    PipControlsController.CONTROL_REWIND -> if (currentPipCanSeek) actions.onSeekBySeconds(-deltaSec)
                    PipControlsController.CONTROL_PLAY_PAUSE -> actions.onTogglePlayPause()
                    PipControlsController.CONTROL_FORWARD -> if (currentPipCanSeek) actions.onSeekBySeconds(deltaSec)
                }
            }
        }
        val filter = IntentFilter(PipControlsController.ACTION_PIP_CONTROL)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val pipSubtitle = "Episodio ${state.episodeNumber}"
    val lastPipSignatureRef = remember { mutableStateOf<String?>(null) }
    val roundedPipBoundsKey = remember(videoBoundsRect) {
        val r = videoBoundsRect ?: return@remember "none"
        "${r.left / 4}_${r.top / 4}_${r.right / 4}_${r.bottom / 4}"
    }
    val pipSignature = remember(
        isMainPlaybackActivelyPlaying,
        pipCanSeek,
        state.seekSeconds,
        roundedPipBoundsKey,
        videoAspectRatio,
        animeTitle,
        pipSubtitle,
    ) {
        val ratioBucket = (videoAspectRatio * 100f).toInt()
        "$isMainPlaybackActivelyPlaying|$pipCanSeek|${state.seekSeconds}|$roundedPipBoundsKey|$ratioBucket|$animeTitle|$pipSubtitle"
    }
    LaunchedEffect(pipSignature) {
        if (lastPipSignatureRef.value == pipSignature) return@LaunchedEffect
        lastPipSignatureRef.value = pipSignature
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val act = context.findActivity() ?: return@LaunchedEffect
            runCatching {
                val params = PipControlsController.buildParams(
                    context = act,
                    aspectRatio = videoAspectRatio,
                    sourceRect = videoBoundsRect,
                    state = PipControlState(
                        isPlaying = isMainPlaybackActivelyPlaying,
                        canSeek = pipCanSeek,
                        seekSeconds = state.seekSeconds,
                        title = animeTitle,
                        subtitle = pipSubtitle,
                    ),
                    autoEnterEnabled = isMainPlaybackActivelyPlaying,
                )
                act.setPictureInPictureParams(params)
            }
        }
    }

    LaunchedEffect(isFullscreen, isInPipMode, onPlaybackUiModeChanged) {
        onPlaybackUiModeChanged?.invoke(isFullscreen, isInPipMode)
    }
    DisposableEffect(onPlaybackUiModeChanged) {
        onDispose {
            onPlaybackUiModeChanged?.invoke(false, false)
        }
    }

    // Brillo de ventana controlado solo mientras el reproductor está activo
    DisposableEffect(context) {
        onDispose {
            context.findActivity()?.let { act ->
                val lp = act.window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                act.window.attributes = lp
            }
        }
    }

    fun updateWindowBrightness(newBrightness: Float) {
        val clamped = newBrightness.coerceIn(0.05f, 1.0f)
        brightness = clamped
        context.findActivity()?.let { act ->
            val lp = act.window.attributes
            lp.screenBrightness = clamped
            act.window.attributes = lp
        }
    }

    fun updateDeviceMediaVolume(newFraction: Float) {
        val clamped = newFraction.coerceIn(0f, 1f)
        mediaVolume = clamped
        val am = audioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val targetIndex = kotlin.math.round(clamped * max).toInt().coerceIn(0, max)
        runCatching {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        }
    }

    // M21: En API < 26 no alternar fullscreen silenciosamente desde el botón PiP.
    fun requestEnterPip() {
        val act = context.findActivity() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PipControlsController.buildParams(
                    context = act,
                    aspectRatio = videoAspectRatio,
                    sourceRect = videoBoundsRect,
                    state = PipControlState(
                        isPlaying = isMainPlaybackActivelyPlaying,
                        canSeek = pipCanSeek,
                        seekSeconds = state.seekSeconds,
                        title = animeTitle,
                        subtitle = pipSubtitle,
                    ),
                    autoEnterEnabled = isMainPlaybackActivelyPlaying,
                )
                act.enterPictureInPictureMode(params)
            }.onFailure {
                localNotice = "PiP no está disponible en este dispositivo."
            }
        } else {
            localNotice = "Picture-in-Picture requiere Android 8.0 o superior."
        }
    }

    val configuration = LocalConfiguration.current
    val isTabletWidth = configuration.smallestScreenWidthDp >= 600
    val isExternalHudActive = externalHudHost != null
    val latestExternalHudActive by rememberUpdatedState(isExternalHudActive)
    val latestOrientationRequest by rememberUpdatedState(onFullscreenOrientationRequest)
    LaunchedEffect(isFullscreen, isInPipMode, isTabletWidth, isExternalHudActive, latestOrientationRequest != null) {
        val activity = context.findActivity()
        if (activity != null && !isInPipMode) {
            val shouldRequestLandscape = isFullscreen && !isTabletWidth && !isExternalHudActive
            val orientationHandler = latestOrientationRequest
            if (orientationHandler != null) {
                orientationHandler(shouldRequestLandscape)
            } else if (!isExternalHudActive) {
                activity.requestedOrientation = if (shouldRequestLandscape) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
            val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen || isExternalHudActive) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    DisposableEffect(context) {
        onDispose {
            val orientationHandler = latestOrientationRequest
            if (orientationHandler != null) {
                orientationHandler(false)
            } else if (!latestExternalHudActive) {
                context.findActivity()?.requestedOrientation =
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            context.findActivity()?.let { act ->
                WindowCompat.getInsetsController(act.window, act.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(state.failoverNotice) {
        if (state.failoverNotice != null) {
            delay(4_000L)
            viewModel.dismissFailoverNotice()
        }
    }

    LaunchedEffect(localNotice) {
        if (localNotice != null) {
            delay(3_200L)
            localNotice = null
        }
    }

    // H21: Preservar subtree de comentarios al alternar entre vertical y doble panel.
    val movableComments = remember(commentsContent) {
        movableContentOf { epNum: Int, active: Boolean ->
            CompositionLocalProvider(LocalMainPlaybackActive provides active) {
                commentsContent?.invoke(epNum)
            }
        }
    }

    val hasNextEpisode = state.nextEpisodeNumber != null

    val renderNativeSurface: @Composable (ResolvedPlayback.DirectStream) -> Unit = { directPlayback ->
        NativeExoPlayerSurface(
            animeTitle = animeTitle,
            playback = directPlayback,
            viewModel = viewModel,
            episodeNumber = state.episodeNumber,
            initialPositionMs = state.savedPositionMs,
            shouldAutoPlayOnLoad = state.shouldAutoPlayOnLoad,
            seekSeconds = state.seekSeconds,
            playbackSpeed = playbackSpeed,
            useCropScale = useCropScale,
            brightness = brightness,
            volume = mediaVolume,
            onVolumeChange = ::updateDeviceMediaVolume,
            onReadCurrentVolume = ::readDeviceMediaVolume,
            activeVideoQualityLabel = nativeTrackSelections.activeVideoQualityLabel,
            autoPlayNext = state.autoPlayNext,
            hasNextEpisode = hasNextEpisode,
            autoNextCancelled = state.autoNextCancelled,
            onCancelAutoNext = viewModel::cancelAutoNext,
            isOnline = isOnline,
            isFullscreen = isFullscreen || isExternalHudActive,
            isLocked = isLocked,
            isInPipMode = isInPipMode,
            onBrightnessChange = ::updateWindowBrightness,
            onOpenSpeedSheet = { activeSheet = PlayerModalSheet.SPEED },
            onToggleLock = { isLocked = !isLocked },
            onOpenEpisodesSheet = { activeSheet = PlayerModalSheet.EPISODES },
            onOpenAudioServersSheet = { activeSheet = PlayerModalSheet.AUDIO_AND_SERVERS },
            onToggleAspectRatio = { useCropScale = !useCropScale },
            onToggleFullscreen = {
                isLocked = false
                isFullscreen = !isFullscreen
            },
            onEnterPip = ::requestEnterPip,
            onNextEpisode = { viewModel.advanceToNextEpisodeIfAvailable() },
            onPlaybackIntentChanged = { viewModel.setPlaybackIntent(it) },
            onIsPlayingChanged = { isMainPlaybackActivelyPlaying = it },
            onVideoAspectRatioChanged = { videoAspectRatio = it },
            onTracksUpdated = { selections, player ->
                nativeTrackSelections = selections
                nativePlayerControlRef = player
            },
            onNotice = { localNotice = it },
            onPositionChanged = { pos, dur ->
                playbackPositionMsRef.set(pos)
                viewModel.onLivePositionChanged(pos, dur, episodeNumber = state.episodeNumber)
            },
            onExplicitSeek = { pos, dur ->
                playbackPositionMsRef.set(pos)
                viewModel.onExplicitSeek(pos, dur, episodeNumber = state.episodeNumber)
            },
            onBack = {
                when {
                    isLocked -> localNotice = "Controles bloqueados. Mantén pulsado el candado para desbloquear."
                    isFullscreen -> {
                        isLocked = false
                        isFullscreen = false
                    }
                    else -> onBack()
                }
            },
            onStreamFailed = { reason, statusCode, penalizeServer ->
                viewModel.onActivePlaybackFailed(
                    reason = reason,
                    statusCode = statusCode ?: 500,
                    currentPositionMs = playbackPositionMsRef.get(),
                    expectedSourceUrl = directPlayback.source.url,
                    penalizeServer = penalizeServer,
                )
            },
            onRegisterPipActions = { pipPlaybackActions = it },
            onUnregisterPipActions = { owned ->
                if (pipPlaybackActions === owned) {
                    pipPlaybackActions = null
                    pipCanSeek = false
                }
            },
            onCanSeekChanged = { pipCanSeek = it },
        )
    }

    val videoViewportContent: @Composable (Modifier) -> Unit = { viewportModifier ->
        Box(
            modifier = viewportModifier
                .background(PlayerVideoBg)
                .clipToBounds()
                .onGloballyPositioned { coords ->
                    videoBoundsRect = coords.boundsInWindow().toAndroidRectF().toRect()
                },
        ) {
            when (val playback = state.resolvedPlayback) {
                is ResolvedPlayback.DirectStream -> renderNativeSurface(playback)

                is ResolvedPlayback.WebEmbed -> {
                    val captured = state.capturedNativeCandidate
                    if (state.presentationMode == PlayerPresentationMode.NATIVE_WITH_HUD && captured != null) {
                        val nativeFromCapture = remember(captured.streamUrl, captured.source.url) {
                            ResolvedPlayback.DirectStream(
                                streamUrl = captured.streamUrl,
                                isHls = captured.isHls,
                                headers = captured.headers,
                                source = captured.source,
                            )
                        }
                        renderNativeSurface(nativeFromCapture)
                    } else {
                        val activeEpForEmbed = state.episodeNumber
                        LaunchedEffect(Unit) {
                            nativeTrackSelections = NativeTrackSelections()
                            nativePlayerControlRef = null
                        }
                        EmbedIframeWebView(
                            animeTitle = animeTitle,
                            episodeNumber = activeEpForEmbed,
                            embedUrl = playback.embedUrl,
                            headers = playback.headers,
                            initialPositionMs = state.savedPositionMs,
                            shouldAutoPlayOnLoad = state.shouldAutoPlayOnLoad,
                            seekSeconds = state.seekSeconds,
                            playbackSpeed = playbackSpeed,
                            useCropScale = useCropScale,
                            brightness = brightness,
                            volume = mediaVolume,
                            onVolumeChange = ::updateDeviceMediaVolume,
                            onReadCurrentVolume = ::readDeviceMediaVolume,
                            autoPlayNext = state.autoPlayNext,
                            hasNextEpisode = hasNextEpisode,
                            autoNextCancelled = state.autoNextCancelled,
                            onCancelAutoNext = viewModel::cancelAutoNext,
                            isFullscreen = isFullscreen || isExternalHudActive,
                            isLocked = isLocked,
                            isInPipMode = isInPipMode,
                            directTouchPassthrough = state.useDirectIframeTouch,
                            isOnlineState = isOnline,
                            isResumePending = { viewModel.isResumePending(activeEpForEmbed) },
                            onClearPendingResume = { viewModel.clearPendingResume(activeEpForEmbed) },
                            onBrightnessChange = ::updateWindowBrightness,
                            onOpenSpeedSheet = { activeSheet = PlayerModalSheet.SPEED },
                            onToggleLock = { isLocked = !isLocked },
                            onOpenEpisodesSheet = { activeSheet = PlayerModalSheet.EPISODES },
                            onOpenAudioServersSheet = { activeSheet = PlayerModalSheet.AUDIO_AND_SERVERS },
                            onToggleAspectRatio = { useCropScale = !useCropScale },
                            onToggleDirectTouch = { viewModel.toggleDirectIframeTouch() },
                            onToggleFullscreen = {
                                isLocked = false
                                isFullscreen = !isFullscreen
                            },
                            onEnterPip = ::requestEnterPip,
                            onNextEpisode = { viewModel.advanceToNextEpisodeIfAvailable() },
                            onEnded = { posMs, durMs ->
                                val eval = viewModel.evaluateAutoNext(
                                    positionMs = posMs,
                                    durationMs = durMs,
                                    ended = true,
                                    isEmbedMode = true,
                                )
                                if (eval is AutoNextState.Execute) {
                                    viewModel.advanceToNextEpisodeIfAvailable()
                                }
                            },
                            onBack = {
                                when {
                                    isLocked -> localNotice = "Controles bloqueados. Mantén pulsado el candado para desbloquear."
                                    isFullscreen -> {
                                        isLocked = false
                                        isFullscreen = false
                                    }
                                    else -> onBack()
                                }
                            },
                            onLoaded = { viewModel.onPlaybackStarted(playback.source) },
                            onPlaybackIntentChanged = { viewModel.setPlaybackIntent(it) },
                            onIsPlayingChanged = { isMainPlaybackActivelyPlaying = it },
                            onActiveTick = { deltaMs, speed -> viewModel.onEmbedActiveTick(deltaMs, speed) },
                            onPersistProgress = { posMs, durMs ->
                                viewModel.persistProgress(
                                    positionMs = posMs,
                                    durationMs = durMs,
                                    episodeNumber = activeEpForEmbed,
                                    isEmbedMode = true,
                                )
                            },
                            onPositionChanged = { pos, dur ->
                                playbackPositionMsRef.set(pos)
                                viewModel.onLivePositionChanged(
                                    positionMs = pos,
                                    durationMs = dur,
                                    episodeNumber = activeEpForEmbed,
                                    isEmbedMode = true,
                                )
                            },
                            onExplicitSeek = { pos, dur ->
                                playbackPositionMsRef.set(pos)
                                viewModel.onExplicitSeek(pos, dur, episodeNumber = activeEpForEmbed)
                            },
                            onFlushTelemetry = { viewModel.flushTelemetry(resetSegment = true) },
                            onPassiveStreamDetected = { observed -> viewModel.onPassiveStreamDetected(observed) },
                            onRegisterPipActions = { pipPlaybackActions = it },
                            onUnregisterPipActions = { owned ->
                                if (pipPlaybackActions === owned) {
                                    pipPlaybackActions = null
                                    pipCanSeek = false
                                }
                            },
                            onCanSeekChanged = { pipCanSeek = it },
                            onEmbedFailed = { reason, code ->
                                val classified = PlaybackFailureClassifier.classifyHttpStatus(code, sourceLabel = "Embed")
                                if (!isOnline) {
                                    viewModel.setWaitingForNetwork(true)
                                } else {
                                    viewModel.onActivePlaybackFailed(
                                        reason = reason,
                                        statusCode = code,
                                        currentPositionMs = playbackPositionMsRef.get(),
                                        expectedSourceUrl = playback.source.url,
                                        penalizeServer = classified.penalizeServer,
                                    )
                                }
                            },
                        )
                    }
                }

                null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isLoadingSources || state.isProbingServers) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(color = design.colors.primaryAccent)
                                Text(
                                    text = if (state.isLoadingSources) {
                                        "Cargando servidores…"
                                    } else {
                                        "Preparando reproducción…"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.72f),
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Text(
                                    text = state.errorMessage ?: "Selecciona un servidor en Audio y calidad.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.72f),
                                )
                                Button(
                                    onClick = { viewModel.loadEpisode(state.episodeNumber, bypassCache = true) },
                                    shape = design.shapes.button,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = design.colors.primaryAccent,
                                        contentColor = design.colors.onPrimaryAccent,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Reintentar")
                                }
                            }
                        }

                        IconButton(
                            onClick = { if (isFullscreen) isFullscreen = false else onBack() },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Volver",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }

            // Aviso discreto de conmutación / failover / red / bloqueo
            val bannerText = state.failoverNotice
                ?: localNotice
                ?: if (state.waitingForNetwork) "Sin conexión. Esperando red para reanudar…" else null
            AnimatedVisibility(
                visible = bannerText != null && !isInPipMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp, start = 56.dp, end = 56.dp),
            ) {
                Surface(
                    shape = design.shapes.badge,
                    color = KoriPalette.MediaOverlaySurface,
                    border = BorderStroke(design.elevation.borderWidth, KoriPalette.MediaOverlayBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = design.colors.primaryAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = bannerText.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    val sheetOverlayHost: @Composable () -> Unit = {
        PlayerSheetModalHost(
            activeSheet = activeSheet,
            isFullscreen = isFullscreen,
            playbackSpeed = playbackSpeed,
            currentEpisodeNumber = state.episodeNumber,
            episodes = state.episodes,
            sources = state.sources,
            selectedAudio = state.selectedAudio,
            preparedServers = state.preparedServers,
            selectedSource = state.selectedSource,
            resolvedPlayback = state.resolvedPlayback,
            presentationMode = state.presentationMode,
            capturedNativeAvailable = state.capturedNativeCandidate != null,
            directTouchPassthrough = state.useDirectIframeTouch,
            isReducedMotion = isReducedMotion,
            onDismiss = { activeSheet = PlayerModalSheet.NONE },
            onSelectSpeed = { playbackSpeed = it },
            onSelectEpisode = { epNum -> viewModel.loadEpisode(epNum) },
            onSelectAudio = { audio -> viewModel.selectAudio(audio, playbackPositionMsRef.get()) },
            onSelectServer = { entry -> viewModel.selectPreparedServer(entry, playbackPositionMsRef.get()) },
            onSwitchToNative = { viewModel.switchToCapturedNative(playbackPositionMsRef.get()) },
            onReturnToIframe = { viewModel.returnToIframeMode(playbackPositionMsRef.get()) },
            onToggleDirectTouch = { viewModel.toggleDirectIframeTouch() },
            onOpenExternalBrowser = state.selectedSource?.let { currentSource ->
                { UrlSecurity.openExternalHttpsUrl(context, currentSource.url) }
            },
            nativeTrackSelections = nativeTrackSelections,
            onSelectNativeAudioTrack = nativePlayerControlRef?.let { player ->
                { option ->
                    applyNativeTrackOption(player, C.TRACK_TYPE_AUDIO, option)
                    nativeTrackSelections = extractNativeTrackSelections(player.currentTracks, player.trackSelectionParameters)
                }
            },
            onSelectNativeTextTrack = nativePlayerControlRef?.let { player ->
                { option ->
                    applyNativeTrackOption(player, C.TRACK_TYPE_TEXT, option)
                    nativeTrackSelections = extractNativeTrackSelections(player.currentTracks, player.trackSelectionParameters)
                }
            },
            onSelectNativeVideoQuality = nativePlayerControlRef?.let { player ->
                { option ->
                    applyNativeTrackOption(player, C.TRACK_TYPE_VIDEO, option)
                    nativeTrackSelections = extractNativeTrackSelections(player.currentTracks, player.trackSelectionParameters)
                }
            },
        )
    }

    // Un único BoxWithConstraints raíz adapta móvil ↔ tablet/foldable sin destruir ExoPlayer/WebView.
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFullscreen || isInPipMode) PlayerVideoBg else design.colors.bgBottom),
    ) {
        val useTwoPaneLayout = !isExternalHudActive &&
            !isFullscreen &&
            !isInPipMode &&
            maxWidth >= 840.dp &&
            commentsContent != null

        if (isExternalHudActive) {
            val hudState = PlayerExternalHudState(
                animeTitle = animeTitle,
                episodeNumber = state.episodeNumber,
                isPlaying = isMainPlaybackActivelyPlaying,
                isProbingServers = state.isProbingServers,
                activeVideoQualityLabel = nativeTrackSelections.activeVideoQualityLabel,
                presentationMode = state.presentationMode,
                seekSeconds = state.seekSeconds,
                playbackSpeed = playbackSpeed,
                useCropScale = useCropScale,
                hasNextEpisode = hasNextEpisode,
                episodes = state.episodes,
                selectedAudio = state.selectedAudio,
                preparedServers = state.preparedServers,
                selectedSource = state.selectedSource,
                directTouchPassthrough = state.useDirectIframeTouch,
                onBack = onBack,
                onTogglePlayPause = { pipPlaybackActions?.onTogglePlayPause?.invoke() },
                onSeekBySeconds = { sec -> pipPlaybackActions?.onSeekBySeconds?.invoke(sec) },
                onNextEpisode = { viewModel.advanceToNextEpisodeIfAvailable() },
                onSelectEpisode = { epNum -> viewModel.loadEpisode(epNum) },
                onSelectAudio = { audio -> viewModel.selectAudio(audio, playbackPositionMsRef.get()) },
                onSelectServer = { entry -> viewModel.selectPreparedServer(entry, playbackPositionMsRef.get()) },
                onSelectSpeed = { playbackSpeed = it },
                onToggleAspectRatio = { useCropScale = !useCropScale },
                onToggleDirectTouch = { viewModel.toggleDirectIframeTouch() },
                commentsContent = commentsContent,
            )
            externalHudHost?.invoke(hudState) { videoModifier ->
                videoViewportContent(videoModifier)
            }
        } else if (useTwoPaneLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Column(modifier = Modifier.weight(0.62f).fillMaxHeight()) {
                    videoViewportContent(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f),
                    )
                    PortraitPlayerActionStrip(
                        playbackSpeed = playbackSpeed,
                        isLocked = isLocked,
                        useCropScale = useCropScale,
                        onOpenSpeedSheet = { activeSheet = PlayerModalSheet.SPEED },
                        onToggleLock = { isLocked = !isLocked },
                        onOpenEpisodesSheet = { activeSheet = PlayerModalSheet.EPISODES },
                        onOpenAudioServersSheet = { activeSheet = PlayerModalSheet.AUDIO_AND_SERVERS },
                        onToggleAspectRatio = { useCropScale = !useCropScale },
                        onReportEpisode = onReportEpisode?.let { cb ->
                            { cb(state.episodeNumber, state.selectedSource?.server.orEmpty()) }
                        },
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight(),
                ) {
                    if (isCommentsExpanded) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            LazyCommentsToggleBar(
                                isExpanded = true,
                                onToggle = { isCommentsExpanded = false },
                            )
                            StyledDivider()
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                movableComments(state.episodeNumber, suppressSecondaryCommentMedia)
                            }
                        }
                    } else {
                        LazyCommentsCollapsedPane(
                            onOpen = { isCommentsExpanded = true },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (!isFullscreen && !isInPipMode) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier
                        },
                    ),
            ) {
                videoViewportContent(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (!isFullscreen && !isInPipMode) Modifier.statusBarsPadding()
                            else Modifier,
                        )
                        .then(
                            if (isFullscreen || isInPipMode) Modifier.fillMaxSize()
                            else Modifier.aspectRatio(16f / 9f),
                        ),
                )

                if (!isFullscreen && !isInPipMode) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        PortraitPlayerActionStrip(
                            playbackSpeed = playbackSpeed,
                            isLocked = isLocked,
                            useCropScale = useCropScale,
                            onOpenSpeedSheet = { activeSheet = PlayerModalSheet.SPEED },
                            onToggleLock = { isLocked = !isLocked },
                            onOpenEpisodesSheet = { activeSheet = PlayerModalSheet.EPISODES },
                            onOpenAudioServersSheet = { activeSheet = PlayerModalSheet.AUDIO_AND_SERVERS },
                            onToggleAspectRatio = { useCropScale = !useCropScale },
                            onReportEpisode = onReportEpisode?.let { cb ->
                                { cb(state.episodeNumber, state.selectedSource?.server.orEmpty()) }
                            },
                        )
                        StyledDivider()

                        // M13: testTag("player_comments_slot") reside únicamente en EpisodeCommentsSection.
                        // Lazy comments: solo se inicializan y abren listeners Firestore cuando el usuario toca abrir.
                        if (commentsContent != null) {
                            LazyCommentsToggleBar(
                                isExpanded = isCommentsExpanded,
                                onToggle = { isCommentsExpanded = !isCommentsExpanded },
                            )
                            if (isCommentsExpanded) {
                                StyledDivider()
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    movableComments(state.episodeNumber, suppressSecondaryCommentMedia)
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        if (!isExternalHudActive) {
            sheetOverlayHost()
        }
    }
}

@Composable
private fun PortraitPlayerActionStrip(
    playbackSpeed: Float,
    isLocked: Boolean,
    useCropScale: Boolean,
    onOpenSpeedSheet: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenEpisodesSheet: () -> Unit,
    onOpenAudioServersSheet: () -> Unit,
    onToggleAspectRatio: () -> Unit,
    onReportEpisode: (() -> Unit)? = null,
) {
    val design = LocalAppDesign.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(design.colors.bgMid)
            .alpha(if (isLocked) 0.38f else 1f)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PortraitActionChip(
            icon = Icons.Rounded.Speed,
            label = if (playbackSpeed != 1.0f) "${playbackSpeed}x" else "Velocidad",
            enabled = !isLocked,
            onClick = onOpenSpeedSheet,
            modifier = Modifier.testTag("portrait_speed_button"),
        )
        PortraitActionChip(
            icon = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            label = if (isLocked) "Bloqueado" else "Bloquear",
            enabled = true,
            onClick = onToggleLock,
            modifier = Modifier.testTag("portrait_lock_button"),
        )
        PortraitActionChip(
            icon = Icons.Rounded.VideoLibrary,
            label = "Capítulos",
            enabled = !isLocked,
            onClick = onOpenEpisodesSheet,
            modifier = Modifier.testTag("portrait_episodes_button"),
        )
        PortraitActionChip(
            icon = Icons.Rounded.Subtitles,
            label = "Audio y calidad",
            enabled = !isLocked,
            onClick = onOpenAudioServersSheet,
            modifier = Modifier.testTag("portrait_audio_subtitles_button"),
        )
        PortraitActionChip(
            icon = Icons.Rounded.AspectRatio,
            label = if (useCropScale) "Original" else "Ajustar",
            enabled = !isLocked,
            onClick = onToggleAspectRatio,
            modifier = Modifier.testTag("portrait_aspect_button"),
        )
        if (onReportEpisode != null) {
            PortraitActionChip(
                icon = Icons.Rounded.Flag,
                label = "Reportar enlace",
                enabled = !isLocked,
                onClick = onReportEpisode,
                modifier = Modifier.testTag("portrait_report_button"),
            )
        }
    }
}

@Composable
private fun PortraitActionChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(design.shapes.chip)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = KoriPalette.TextPrimary,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
            ),
            color = KoriPalette.TextPrimary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun NativeExoPlayerSurface(
    animeTitle: String,
    playback: ResolvedPlayback.DirectStream,
    viewModel: PlayerViewModel,
    episodeNumber: Int,
    initialPositionMs: Long,
    shouldAutoPlayOnLoad: Boolean,
    seekSeconds: Int,
    playbackSpeed: Float,
    useCropScale: Boolean,
    brightness: Float,
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    onReadCurrentVolume: () -> Float,
    activeVideoQualityLabel: String?,
    autoPlayNext: Boolean,
    hasNextEpisode: Boolean,
    autoNextCancelled: Boolean,
    onCancelAutoNext: () -> Unit,
    isOnline: Boolean,
    isFullscreen: Boolean,
    isLocked: Boolean,
    isInPipMode: Boolean,
    onBrightnessChange: (Float) -> Unit,
    onOpenSpeedSheet: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenEpisodesSheet: () -> Unit,
    onOpenAudioServersSheet: () -> Unit,
    onToggleAspectRatio: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onNextEpisode: () -> Unit,
    onPlaybackIntentChanged: (Boolean) -> Unit,
    onIsPlayingChanged: (Boolean) -> Unit = {},
    onVideoAspectRatioChanged: (Float) -> Unit = {},
    onTracksUpdated: (NativeTrackSelections, Player) -> Unit = { _, _ -> },
    onNotice: (String) -> Unit = {},
    onPositionChanged: (Long, Long) -> Unit,
    onExplicitSeek: (Long, Long) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onStreamFailed: (reason: String, statusCode: Int?, penalizeServer: Boolean) -> Unit,
    onRegisterPipActions: (PipPlaybackActions?) -> Unit = {},
    onUnregisterPipActions: (PipPlaybackActions) -> Unit = {},
    onCanSeekChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentIsInPipMode by rememberUpdatedState(isInPipMode)
    val currentPlaybackSource by rememberUpdatedState(playback.source)
    val currentAutoPlayNext by rememberUpdatedState(autoPlayNext)
    val currentOnNextEpisode by rememberUpdatedState(onNextEpisode)
    val currentOnStreamFailed by rememberUpdatedState(onStreamFailed)
    val currentOnIsPlayingChanged by rememberUpdatedState(onIsPlayingChanged)
    val currentIsOnline by rememberUpdatedState(isOnline)
    val currentPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val currentEpisodeNumber by rememberUpdatedState(episodeNumber)
    val currentInitialPositionMs by rememberUpdatedState(initialPositionMs)
    val currentShouldAutoPlay by rememberUpdatedState(shouldAutoPlayOnLoad)
    val currentOnVideoAspectRatioChanged by rememberUpdatedState(onVideoAspectRatioChanged)
    val currentOnTracksUpdated by rememberUpdatedState(onTracksUpdated)
    val currentOnNotice by rememberUpdatedState(onNotice)

    var showControls by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(shouldAutoPlayOnLoad) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosition by remember(playback.streamUrl, episodeNumber) { mutableLongStateOf(initialPositionMs) }
    var bufferedPosition by remember(playback.streamUrl, episodeNumber) { mutableLongStateOf(0L) }
    var duration by remember(playback.streamUrl, episodeNumber) { mutableLongStateOf(0L) }
    var cueLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var hasRetriedCurrentStream by remember(playback.streamUrl, episodeNumber) { mutableStateOf(false) }
    var waitingForOnlineRetry by remember(playback.streamUrl, episodeNumber) { mutableStateOf(false) }

    // H18: Una única instancia de ExoPlayer reutilizada entre cambios de servidor/episodio.
    val dynamicMediaBudget by com.example.core.runtime.RuntimeExecutionCoordinator
        .playbackMediaBudget
        .collectAsStateWithLifecycle()
    val exoPlayer = remember(appContext) {
        val profile = DevicePerformance.profile(appContext)
        val runtimeBudget = dynamicMediaBudget
        val minBuf = runtimeBudget?.exoMinBufferMs ?: profile.exoMinBufferMs
        val maxBuf = runtimeBudget?.exoMaxBufferMs ?: profile.exoMaxBufferMs
        val playBuf = runtimeBudget?.exoBufferForPlaybackMs ?: profile.exoBufferForPlaybackMs
        val rebufBuf = runtimeBudget?.exoBufferForPlaybackAfterRebufferMs ?: profile.exoBufferForPlaybackAfterRebufferMs
        val targetBytes = runtimeBudget?.exoTargetBufferBytes ?: profile.exoTargetBufferBytes
        val backBuf = runtimeBudget?.exoBackBufferMs ?: profile.exoBackBufferMs
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBuf, maxBuf, playBuf, rebufBuf)
            .setTargetBufferBytes(targetBytes)
            .setBackBuffer(backBuf, false)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        // H02: Habilitar fallback de decodificador en dispositivos con codecs incompletos.
        val renderersFactory = DefaultRenderersFactory(appContext)
            .setEnableDecoderFallback(true)

        ExoPlayer.Builder(appContext, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player ->
                val capW = runtimeBudget?.maxVideoWidthPx ?: if (DevicePerformance.isLowRamDevice(appContext)) 1280 else null
                val capH = runtimeBudget?.maxVideoHeightPx ?: if (DevicePerformance.isLowRamDevice(appContext)) 720 else null
                if (capW != null && capH != null) {
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setMaxVideoSize(capW, capH)
                        .build()
                }
            }
    }
    LaunchedEffect(exoPlayer, dynamicMediaBudget?.maxVideoWidthPx, dynamicMediaBudget?.maxVideoHeightPx) {
        val capW = dynamicMediaBudget?.maxVideoWidthPx
        val capH = dynamicMediaBudget?.maxVideoHeightPx
        if (capW != null && capH != null) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setMaxVideoSize(capW, capH)
                .build()
        } else if (!DevicePerformance.isLowRamDevice(appContext)) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearVideoSizeConstraints()
                .build()
        }
    }

    // H23: Métricas de reproducción sin URLs ni cabeceras sensibles.
    DisposableEffect(exoPlayer) {
        val statsListener = PlaybackStatsListener(/* keepHistory = */ false) { _, stats ->
            PlayerLogger.d(
                "exo_stats",
                mapOf(
                    "rebufferCount" to stats.totalRebufferCount,
                    "rebufferMs" to stats.totalRebufferTimeMs,
                    "droppedFrames" to stats.totalDroppedFrames,
                    "joinMs" to stats.meanJoinTimeMs,
                ),
            )
        }
        exoPlayer.addAnalyticsListener(statsListener)
        onDispose {
            exoPlayer.removeAnalyticsListener(statsListener)
        }
    }

    // Cargar/cambiar stream reutilizando el mismo ExoPlayer.
    LaunchedEffect(exoPlayer, playback.streamUrl, episodeNumber) {
        waitingForOnlineRetry = false
        hasRetriedCurrentStream = false
        cueLines = emptyList()
        viewModel.setActivePlaybackUrl(playback.streamUrl)
        val dataSourceFactory = viewModel.createPlaybackDataSourceFactory(
            headers = playback.headers,
            originUrl = playback.streamUrl,
        )
        val mediaItem = MediaItem.Builder()
            .setUri(playback.streamUrl)
            .apply {
                if (playback.isHls) setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            .build()
        val loadErrorPolicy = DefaultLoadErrorHandlingPolicy(4)
        val mediaSource = if (playback.isHls) {
            HlsMediaSource.Factory(dataSourceFactory)
                .setAllowChunklessPreparation(true)
                .setLoadErrorHandlingPolicy(loadErrorPolicy)
                .createMediaSource(mediaItem)
        } else {
            ProgressiveMediaSource.Factory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(loadErrorPolicy)
                .createMediaSource(mediaItem)
        }
        exoPlayer.setMediaSource(mediaSource)
        if (currentInitialPositionMs > 3_000L) {
            exoPlayer.seekTo(currentInitialPositionMs)
        }
        exoPlayer.setPlaybackSpeed(currentPlaybackSpeed)
        exoPlayer.playWhenReady = currentShouldAutoPlay
        exoPlayer.prepare()
    }

    // Reintentar automáticamente al recuperar conectividad tras estado offline.
    LaunchedEffect(isOnline, waitingForOnlineRetry) {
        if (isOnline && waitingForOnlineRetry) {
            waitingForOnlineRetry = false
            exoPlayer.prepare()
        }
    }

    LaunchedEffect(exoPlayer, playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
    }

    val externalHudConfig = LocalPlayerHudExternalConfig.current
    val externalPanelOpen = externalHudConfig?.externalPanelOpen == true
    LaunchedEffect(externalHudConfig?.onRequestShowHudNonce) {
        if ((externalHudConfig?.onRequestShowHudNonce ?: 0) > 0) {
            showControls = true
            interactionNonce++
        }
    }
    LaunchedEffect(externalHudConfig?.onRequestHideHudNonce) {
        if ((externalHudConfig?.onRequestHideHudNonce ?: 0) > 0) {
            showControls = false
        }
    }
    LaunchedEffect(showControls, externalHudConfig) {
        externalHudConfig?.onHudVisibilityChanged?.invoke(showControls && !externalPanelOpen)
    }

    LaunchedEffect(showControls, isPlaying, interactionNonce, isLocked, isScrubbing, externalPanelOpen) {
        if (showControls && isPlaying && !isLocked && !isScrubbing && !externalPanelOpen) {
            delay(if (externalHudConfig?.dpadMode == true) 4_500L else 3_800L)
            showControls = false
        }
    }

    // H08/H18: Persistir y liberar decodificador en ON_STOP (no ON_PAUSE), preparar al volver en ON_START.
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!currentIsInPipMode) {
                        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: 0L
                        viewModel.persistProgress(
                            positionMs = pos,
                            durationMs = dur,
                            episodeNumber = currentEpisodeNumber,
                        )
                        viewModel.flushTelemetry()
                        exoPlayer.pause()
                        exoPlayer.stop()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (exoPlayer.playbackState == Player.STATE_IDLE && exoPlayer.currentMediaItem != null) {
                        exoPlayer.prepare()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(exoPlayer) {
        var reportedSuccess = false
        var isDisposed = false
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                if (isDisposed) return
                isPlaying = playing
                currentOnIsPlayingChanged(playing)
                if (playing && !reportedSuccess) {
                    reportedSuccess = true
                    viewModel.onPlaybackStarted(currentPlaybackSource)
                } else if (!playing) {
                    viewModel.flushTelemetry()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (isDisposed) return
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED && currentAutoPlayNext) {
                    val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: 0L
                    viewModel.persistProgress(
                        positionMs = dur,
                        durationMs = dur,
                        episodeNumber = currentEpisodeNumber,
                    )
                    viewModel.flushTelemetry(resetSegment = true)
                    currentOnNextEpisode()
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (isDisposed || videoSize.width <= 0 || videoSize.height <= 0) return
                val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                if (ratio.isFinite() && ratio > 0f) {
                    currentOnVideoAspectRatioChanged(ratio)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (isDisposed) return
                currentOnTracksUpdated(
                    extractNativeTrackSelections(tracks, exoPlayer.trackSelectionParameters),
                    exoPlayer,
                )
            }

            override fun onCues(cueGroup: CueGroup) {
                if (isDisposed) return
                cueLines = cueGroup.cues.mapNotNull { it.text?.toString() }.filter { it.isNotBlank() }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isDisposed) return
                val classified = PlaybackFailureClassifier.classifyPlaybackException(
                    error = error,
                    isOnline = currentIsOnline,
                    hasRetriedOnce = hasRetriedCurrentStream,
                )
                PlayerLogger.w(
                    "exo_error",
                    mapOf(
                        "kind" to classified.kind.name,
                        "action" to classified.action.name,
                        "status" to classified.statusCode,
                        "code" to error.errorCodeName,
                    ),
                )
                when (classified.action) {
                    PlaybackFailureAction.WAIT_FOR_NETWORK -> {
                        waitingForOnlineRetry = true
                        viewModel.setWaitingForNetwork(true)
                        currentOnNotice(classified.userMessage)
                    }
                    PlaybackFailureAction.RETRY_ONCE -> {
                        hasRetriedCurrentStream = true
                        currentOnNotice("Reintentando conexión con el servidor…")
                        exoPlayer.prepare()
                    }
                    PlaybackFailureAction.DECODER_FALLBACK_NOTICE -> {
                        viewModel.flushTelemetry(resetSegment = true)
                        currentOnNotice(classified.userMessage)
                        currentOnStreamFailed(classified.userMessage, classified.statusCode, false)
                    }
                    PlaybackFailureAction.SOFT_FAILOVER,
                    PlaybackFailureAction.HARD_FAILOVER,
                    -> {
                        viewModel.flushTelemetry(resetSegment = true)
                        currentOnStreamFailed(
                            classified.userMessage,
                            classified.statusCode,
                            classified.penalizeServer,
                        )
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            isDisposed = true
            currentOnIsPlayingChanged(false)
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: 0L
            viewModel.persistProgress(
                positionMs = pos,
                durationMs = dur,
                episodeNumber = currentEpisodeNumber,
            )
            viewModel.flushTelemetry(resetSegment = true)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    val currentShowControls by rememberUpdatedState(showControls)

    LaunchedEffect(exoPlayer, showControls) {
        if (showControls) {
            currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
            duration = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        }
    }

    // H10/H19/M26: Ticker con tiempo monotónico, velocidad actualizada y suspendido cuando no está STARTED.
    LaunchedEffect(lifecycleOwner, exoPlayer) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var elapsedSincePersistMs = 0L
            var lastMonoMs = SystemClock.elapsedRealtime()
            while (true) {
                val nowMonoMs = SystemClock.elapsedRealtime()
                val monoDelta = (nowMonoMs - lastMonoMs).coerceIn(0L, 2_500L)
                lastMonoMs = nowMonoMs

                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val bufPos = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: 0L
                onPositionChanged(pos, dur)
                if (currentShowControls) {
                    if (currentPosition != pos) currentPosition = pos
                    if (bufferedPosition != bufPos) bufferedPosition = bufPos
                    if (duration != dur) duration = dur
                }
                if (exoPlayer.isPlaying && exoPlayer.playbackState == Player.STATE_READY) {
                    viewModel.onActivePlaybackTick(monoDelta, currentPlaybackSpeed)
                    elapsedSincePersistMs += monoDelta
                    if (elapsedSincePersistMs >= 5_000L) {
                        elapsedSincePersistMs = 0L
                        viewModel.persistProgress(pos, dur, episodeNumber = currentEpisodeNumber)
                        viewModel.checkPrewarmNextEpisode(pos, dur)
                    }
                }
                delay(if (currentShowControls) 500L else 1_000L)
            }
        }
    }

    val canSeekNow = exoPlayer.isCurrentMediaItemSeekable && duration > 0L
    val currentOnCanSeekChanged by rememberUpdatedState(onCanSeekChanged)
    val currentOnRegisterPipActions by rememberUpdatedState(onRegisterPipActions)
    val currentOnUnregisterPipActions by rememberUpdatedState(onUnregisterPipActions)

    val triggerNativePlayPause: () -> Unit = {
        val wantsPlay = !exoPlayer.playWhenReady || exoPlayer.playbackState == Player.STATE_ENDED
        onPlaybackIntentChanged(wantsPlay)
        if (wantsPlay) {
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0L)
            }
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                exoPlayer.prepare()
            }
            exoPlayer.play()
        } else {
            exoPlayer.pause()
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: 0L
            viewModel.persistProgress(pos, dur, episodeNumber = currentEpisodeNumber)
        }
    }

    val triggerNativeSeekBySeconds: (Int) -> Unit = { delta ->
        val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: duration
        val target = (exoPlayer.currentPosition + delta * 1000L).coerceAtLeast(0L)
        val clamped = if (dur > 0L) target.coerceAtMost(dur) else target
        exoPlayer.seekTo(clamped)
        currentPosition = clamped
        onExplicitSeek(clamped, dur)
    }

    val currentNativePlayPause by rememberUpdatedState(triggerNativePlayPause)
    val currentNativeSeekBySeconds by rememberUpdatedState(triggerNativeSeekBySeconds)

    LaunchedEffect(canSeekNow) {
        currentOnCanSeekChanged(canSeekNow)
    }
    DisposableEffect(exoPlayer) {
        val actions = PipPlaybackActions(
            onTogglePlayPause = { currentNativePlayPause() },
            onSeekBySeconds = { delta -> currentNativeSeekBySeconds(delta) },
        )
        currentOnRegisterPipActions(actions)
        onDispose {
            currentOnUnregisterPipActions(actions)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ContentFrame(
            player = exoPlayer,
            modifier = Modifier.fillMaxSize(),
            contentScale = if (useCropScale) ContentScale.Crop else ContentScale.Fit,
        )

        NativeCueSubtitleOverlay(
            cues = cueLines,
            bottomPadding = if (showControls && !isLocked && !isInPipMode) {
                if (isFullscreen) 114.dp else 56.dp
            } else {
                28.dp
            },
        )

        if (!LocalSuppressTouchHud.current) {
            PlayerHudOverlay(
            animeTitle = animeTitle,
            episodeNumber = episodeNumber,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            currentPositionMs = currentPosition,
            durationMs = duration,
            bufferedPositionMs = bufferedPosition,
            seekSeconds = seekSeconds,
            playbackSpeed = playbackSpeed,
            useCropScale = useCropScale,
            brightness = brightness,
            volume = volume,
            onVolumeChange = onVolumeChange,
            onReadCurrentVolume = onReadCurrentVolume,
            activeVideoQualityLabel = activeVideoQualityLabel,
            onScrubbingChanged = { scrubbing -> isScrubbing = scrubbing },
            isFullscreen = isFullscreen,
            isLocked = isLocked,
            isInPipMode = isInPipMode,
            showControls = showControls,
            canSeek = canSeekNow,
            hasNextEpisode = hasNextEpisode,
            autoNextCancelled = autoNextCancelled,
            onCancelAutoNext = onCancelAutoNext,
            onToggleControls = {
                showControls = !showControls
                if (showControls) interactionNonce++
            },
            onKeepControlsAlive = { interactionNonce++ },
            // H07: Separar intención playWhenReady de isPlaying real.
            onPlayPause = triggerNativePlayPause,
            onSeekBySeconds = triggerNativeSeekBySeconds,
            onSeekToPositionMs = { targetMs ->
                val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: duration
                val clamped = if (dur > 0L) targetMs.coerceIn(0L, dur) else targetMs.coerceAtLeast(0L)
                exoPlayer.seekTo(clamped)
                currentPosition = clamped
                onExplicitSeek(clamped, dur)
            },
            onBrightnessChange = onBrightnessChange,
            onOpenSpeedSheet = {
                externalHudConfig?.onOpenPanel?.invoke(PlayerModalSheet.SPEED) ?: onOpenSpeedSheet()
            },
            onToggleLock = onToggleLock,
            onOpenEpisodesSheet = {
                externalHudConfig?.onOpenPanel?.invoke(PlayerModalSheet.EPISODES) ?: onOpenEpisodesSheet()
            },
            onOpenAudioServersSheet = {
                externalHudConfig?.onOpenPanel?.invoke(PlayerModalSheet.AUDIO_AND_SERVERS) ?: onOpenAudioServersSheet()
            },
            onToggleAspectRatio = onToggleAspectRatio,
            onToggleFullscreen = onToggleFullscreen,
            onEnterPip = onEnterPip,
            onBack = onBack,
            onNextEpisode = onNextEpisode,
                autoPlayNext = autoPlayNext,
                directTouchPassthrough = false,
            )
        }
    }
}

@Composable
private fun LazyCommentsToggleBar(
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    Surface(
        color = design.colors.bgMid,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .testTag("player_comments_toggle_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Forum,
                contentDescription = null,
                tint = design.colors.primaryAccent,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isExpanded) "Ocultar comentarios" else "Comentarios",
                    style = MaterialTheme.typography.titleSmall,
                    color = KoriPalette.TextPrimary,
                )
                if (!isExpanded) {
                    Text(
                        text = "Toca para cargar · En pausa durante el vídeo",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (isExpanded) "Ocultar comentarios" else "Mostrar comentarios",
                tint = KoriPalette.TextSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun LazyCommentsCollapsedPane(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    Box(
        modifier = modifier
            .background(design.colors.bgMid)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Forum,
                contentDescription = null,
                tint = design.colors.primaryAccent,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "Comentarios pausados",
                style = MaterialTheme.typography.titleSmall,
                color = KoriPalette.TextPrimary,
            )
            Text(
                text = "Se cargan únicamente al abrirlos para priorizar el reproductor.",
                style = MaterialTheme.typography.bodySmall,
                color = KoriPalette.TextSecondary,
            )
            Button(
                onClick = onOpen,
                shape = design.shapes.button,
                colors = ButtonDefaults.buttonColors(
                    containerColor = design.colors.primaryAccent,
                    contentColor = design.colors.onPrimaryAccent,
                ),
                modifier = Modifier.testTag("player_comments_open_button"),
            ) {
                Text("Abrir comentarios")
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
