package com.example.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.domain.model.AudioTrackType
import com.example.domain.model.EpisodeItem
import com.example.domain.model.EpisodeSources
import com.example.domain.model.PlayerPresentationMode
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ResolvedPlayback
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledDivider

enum class PlayerModalSheet {
    NONE,
    SPEED,
    EPISODES,
    AUDIO_AND_SERVERS,
}

data class NativeTrackOption(
    val id: String,
    val label: String,
    val selected: Boolean,
    val groupIndex: Int,
    val trackIndex: Int,
    val isDisableOption: Boolean = false,
)

data class NativeTrackSelections(
    val audioTracks: List<NativeTrackOption> = emptyList(),
    val textTracks: List<NativeTrackOption> = emptyList(),
    val videoQualities: List<NativeTrackOption> = emptyList(),
    val activeVideoQualityLabel: String? = null,
)

/**
 * Compact floating side panel in fullscreen (keeps video clearly visible on the left)
 * and compact rounded bottom sheet in portrait (keeps the 16:9 viewport clear above).
 * Follows the active app theme (light or dark) through [LocalAppDesign] tokens.
 */
@Composable
fun PlayerSheetModalHost(
    activeSheet: PlayerModalSheet,
    isFullscreen: Boolean,
    playbackSpeed: Float,
    currentEpisodeNumber: Int,
    episodes: List<EpisodeItem>,
    sources: EpisodeSources?,
    selectedAudio: AudioTrackType,
    preparedServers: List<PreparedServerEntry>,
    selectedSource: VideoSource?,
    resolvedPlayback: ResolvedPlayback?,
    presentationMode: PlayerPresentationMode,
    capturedNativeAvailable: Boolean,
    directTouchPassthrough: Boolean,
    isReducedMotion: Boolean = false,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectEpisode: (Int) -> Unit,
    onSelectAudio: (AudioTrackType) -> Unit,
    onSelectServer: (PreparedServerEntry) -> Unit,
    onSwitchToNative: () -> Unit,
    onReturnToIframe: () -> Unit,
    onToggleDirectTouch: () -> Unit,
    onOpenExternalBrowser: (() -> Unit)? = null,
    nativeTrackSelections: NativeTrackSelections = NativeTrackSelections(),
    onSelectNativeAudioTrack: ((NativeTrackOption) -> Unit)? = null,
    onSelectNativeTextTrack: ((NativeTrackOption) -> Unit)? = null,
    onSelectNativeVideoQuality: ((NativeTrackOption) -> Unit)? = null,
) {
    val visible = activeSheet != PlayerModalSheet.NONE
    // Retain last active sheet type during exit transition so content doesn't vanish mid-slide.
    var lastRenderedSheet by remember { mutableStateOf(activeSheet) }
    LaunchedEffect(activeSheet) {
        if (activeSheet != PlayerModalSheet.NONE) {
            lastRenderedSheet = activeSheet
        }
    }
    val sheetToRender = if (visible) activeSheet else lastRenderedSheet
    val animDuration = if (isReducedMotion) 0 else 220

    val design = LocalAppDesign.current
    val c = design.colors
    // Soft translucent scrim preserves video visibility while signaling focus on the panel.
    val scrimColor = if (isFullscreen) Color.Black.copy(alpha = 0.24f) else c.scrimOverlay.copy(alpha = 0.45f)

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(animDuration)),
            exit = fadeOut(animationSpec = tween(if (isReducedMotion) 0 else 170)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        if (isFullscreen) {
            val panelWidth = when (sheetToRender) {
                PlayerModalSheet.SPEED -> 268.dp
                PlayerModalSheet.EPISODES -> 338.dp
                PlayerModalSheet.AUDIO_AND_SERVERS -> 342.dp
                PlayerModalSheet.NONE -> 320.dp
            }
            AnimatedVisibility(
                visible = visible,
                enter = slideInHorizontally(
                    initialOffsetX = { fullWidth -> fullWidth },
                    animationSpec = tween(animDuration),
                ) + fadeIn(animationSpec = tween(animDuration)),
                exit = slideOutHorizontally(
                    targetOffsetX = { fullWidth -> fullWidth },
                    animationSpec = tween(if (isReducedMotion) 0 else 180),
                ) + fadeOut(animationSpec = tween(if (isReducedMotion) 0 else 150)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .displayCutoutPadding()
                    .padding(top = 10.dp, bottom = 10.dp, end = 10.dp),
            ) {
                val panelShape = RoundedCornerShape(20.dp)
                Surface(
                    shape = panelShape,
                    color = c.surfaceContainerHigh.copy(alpha = if (design.isDark) 0.94f else 0.96f),
                    border = BorderStroke(1.dp, c.borderStrong),
                    tonalElevation = 6.dp,
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .width(panelWidth)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("player_side_panel"),
                ) {
                    PlayerPanelBody(
                        sheet = sheetToRender,
                        playbackSpeed = playbackSpeed,
                        currentEpisodeNumber = currentEpisodeNumber,
                        episodes = episodes,
                        sources = sources,
                        selectedAudio = selectedAudio,
                        preparedServers = preparedServers,
                        selectedSource = selectedSource,
                        resolvedPlayback = resolvedPlayback,
                        presentationMode = presentationMode,
                        capturedNativeAvailable = capturedNativeAvailable,
                        directTouchPassthrough = directTouchPassthrough,
                        nativeTrackSelections = nativeTrackSelections,
                        showDragHandle = false,
                        onDismiss = onDismiss,
                        onSelectSpeed = onSelectSpeed,
                        onSelectEpisode = onSelectEpisode,
                        onSelectAudio = onSelectAudio,
                        onSelectServer = onSelectServer,
                        onSwitchToNative = onSwitchToNative,
                        onReturnToIframe = onReturnToIframe,
                        onToggleDirectTouch = onToggleDirectTouch,
                        onOpenExternalBrowser = onOpenExternalBrowser,
                        onSelectNativeAudioTrack = onSelectNativeAudioTrack,
                        onSelectNativeTextTrack = onSelectNativeTextTrack,
                        onSelectNativeVideoQuality = onSelectNativeVideoQuality,
                    )
                }
            }
        } else {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    initialOffsetY = { fullHeight -> fullHeight },
                    animationSpec = tween(animDuration),
                ) + fadeIn(animationSpec = tween(animDuration)),
                exit = slideOutVertically(
                    targetOffsetY = { fullHeight -> fullHeight },
                    animationSpec = tween(if (isReducedMotion) 0 else 180),
                ) + fadeOut(animationSpec = tween(if (isReducedMotion) 0 else 150)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
            ) {
                Surface(
                    shape = design.shapes.sheet,
                    color = c.surfaceContainerHigh.copy(alpha = if (design.isDark) 0.96f else 0.98f),
                    border = BorderStroke(1.dp, c.borderStrong),
                    tonalElevation = 6.dp,
                    shadowElevation = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .heightIn(max = 380.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("player_side_panel"),
                ) {
                    PlayerPanelBody(
                        sheet = sheetToRender,
                        playbackSpeed = playbackSpeed,
                        currentEpisodeNumber = currentEpisodeNumber,
                        episodes = episodes,
                        sources = sources,
                        selectedAudio = selectedAudio,
                        preparedServers = preparedServers,
                        selectedSource = selectedSource,
                        resolvedPlayback = resolvedPlayback,
                        presentationMode = presentationMode,
                        capturedNativeAvailable = capturedNativeAvailable,
                        directTouchPassthrough = directTouchPassthrough,
                        nativeTrackSelections = nativeTrackSelections,
                        showDragHandle = true,
                        onDismiss = onDismiss,
                        onSelectSpeed = onSelectSpeed,
                        onSelectEpisode = onSelectEpisode,
                        onSelectAudio = onSelectAudio,
                        onSelectServer = onSelectServer,
                        onSwitchToNative = onSwitchToNative,
                        onReturnToIframe = onReturnToIframe,
                        onToggleDirectTouch = onToggleDirectTouch,
                        onOpenExternalBrowser = onOpenExternalBrowser,
                        onSelectNativeAudioTrack = onSelectNativeAudioTrack,
                        onSelectNativeTextTrack = onSelectNativeTextTrack,
                        onSelectNativeVideoQuality = onSelectNativeVideoQuality,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerPanelBody(
    sheet: PlayerModalSheet,
    playbackSpeed: Float,
    currentEpisodeNumber: Int,
    episodes: List<EpisodeItem>,
    sources: EpisodeSources?,
    selectedAudio: AudioTrackType,
    preparedServers: List<PreparedServerEntry>,
    selectedSource: VideoSource?,
    resolvedPlayback: ResolvedPlayback?,
    presentationMode: PlayerPresentationMode,
    capturedNativeAvailable: Boolean,
    directTouchPassthrough: Boolean,
    nativeTrackSelections: NativeTrackSelections,
    showDragHandle: Boolean,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectEpisode: (Int) -> Unit,
    onSelectAudio: (AudioTrackType) -> Unit,
    onSelectServer: (PreparedServerEntry) -> Unit,
    onSwitchToNative: () -> Unit,
    onReturnToIframe: () -> Unit,
    onToggleDirectTouch: () -> Unit,
    onOpenExternalBrowser: (() -> Unit)?,
    onSelectNativeAudioTrack: ((NativeTrackOption) -> Unit)?,
    onSelectNativeTextTrack: ((NativeTrackOption) -> Unit)?,
    onSelectNativeVideoQuality: ((NativeTrackOption) -> Unit)?,
) {
    val design = LocalAppDesign.current
    val c = design.colors

    val headerIcon = when (sheet) {
        PlayerModalSheet.SPEED -> Icons.Rounded.Speed
        PlayerModalSheet.EPISODES -> Icons.Rounded.VideoLibrary
        PlayerModalSheet.AUDIO_AND_SERVERS -> Icons.Rounded.Subtitles
        PlayerModalSheet.NONE -> Icons.Rounded.Subtitles
    }
    val headerTitle = when (sheet) {
        PlayerModalSheet.SPEED -> "Velocidad"
        PlayerModalSheet.EPISODES -> if (episodes.isNotEmpty()) "Capítulos (${episodes.size})" else "Capítulos"
        PlayerModalSheet.AUDIO_AND_SERVERS -> "Audio, subtítulos y calidad"
        PlayerModalSheet.NONE -> ""
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (showDragHandle) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(c.borderStrong),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = headerIcon,
                    contentDescription = null,
                    tint = c.primaryAccent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cerrar panel",
                    tint = c.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        StyledDivider()

        when (sheet) {
            PlayerModalSheet.SPEED -> SpeedPanelContent(
                playbackSpeed = playbackSpeed,
                onSelectSpeed = {
                    onSelectSpeed(it)
                    onDismiss()
                },
            )

            PlayerModalSheet.EPISODES -> EpisodesPanelContent(
                episodes = episodes,
                currentEpisodeNumber = currentEpisodeNumber,
                onSelectEpisode = {
                    onSelectEpisode(it)
                    onDismiss()
                },
            )

            PlayerModalSheet.AUDIO_AND_SERVERS -> AudioServersQualityPanelContent(
                sources = sources,
                selectedAudio = selectedAudio,
                preparedServers = preparedServers,
                selectedSource = selectedSource,
                resolvedPlayback = resolvedPlayback,
                presentationMode = presentationMode,
                capturedNativeAvailable = capturedNativeAvailable,
                directTouchPassthrough = directTouchPassthrough,
                nativeTrackSelections = nativeTrackSelections,
                onDismiss = onDismiss,
                onSelectAudio = onSelectAudio,
                onSelectServer = onSelectServer,
                onSwitchToNative = onSwitchToNative,
                onReturnToIframe = onReturnToIframe,
                onToggleDirectTouch = onToggleDirectTouch,
                onOpenExternalBrowser = onOpenExternalBrowser,
                onSelectNativeAudioTrack = onSelectNativeAudioTrack,
                onSelectNativeTextTrack = onSelectNativeTextTrack,
                onSelectNativeVideoQuality = onSelectNativeVideoQuality,
            )

            PlayerModalSheet.NONE -> Unit
        }
    }
}

@Composable
private fun SpeedPanelContent(
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
) {
    val design = LocalAppDesign.current
    val c = design.colors
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    val rows = speeds.chunked(2)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Ritmo de reproducción",
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
        )
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { speed ->
                    val selected = kotlin.math.abs(playbackSpeed - speed) < 0.01f
                    Surface(
                        shape = design.shapes.cardCompact,
                        color = if (selected) c.activePillBg else c.surface,
                        border = BorderStroke(
                            width = if (selected) design.elevation.borderWidthSelected else 1.dp,
                            color = if (selected) c.activePillBorder else c.border,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .clip(design.shapes.cardCompact)
                            .clickable { onSelectSpeed(speed) },
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = "${speed}x",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = if (selected) c.primaryAccent else c.textPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            )
                            if (speed == 1.0f) {
                                Text(
                                    text = "Normal",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (selected) c.primaryAccent else c.textMuted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodesPanelContent(
    episodes: List<EpisodeItem>,
    currentEpisodeNumber: Int,
    onSelectEpisode: (Int) -> Unit,
) {
    val design = LocalAppDesign.current
    val c = design.colors
    val context = LocalContext.current

    if (episodes.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Cargando lista de capítulos…",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )
        }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(episodes, currentEpisodeNumber) {
        val targetIdx = episodes.indexOfFirst { it.number == currentEpisodeNumber }
        if (targetIdx >= 0) {
            listState.scrollToItem(targetIdx)
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(episodes, key = { idx, ep -> "${ep.number}_$idx" }) { _, ep ->
            val isCurrent = ep.number == currentEpisodeNumber
            val cardShape = design.shapes.cardCompact
            Surface(
                shape = cardShape,
                color = if (isCurrent) c.activePillBg else c.surface,
                border = BorderStroke(
                    width = if (isCurrent) design.elevation.borderWidthSelected else 1.dp,
                    color = if (isCurrent) c.activePillBorder else c.border,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(cardShape)
                    .clickable { onSelectEpisode(ep.number) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 16:9 episode thumbnail with cached Coil load and graceful fallback
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surfaceContainerLow),
                        contentAlignment = Alignment.Center,
                    ) {
                        val thumbUrl = ep.thumbnailUrl?.takeIf { it.isNotBlank() }
                        if (thumbUrl != null) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(thumbUrl)
                                    .crossfade(160)
                                    .build(),
                                contentDescription = "Miniatura del episodio ${ep.number}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                loading = {
                                    EpisodeThumbnailPlaceholder(episodeNumber = ep.number)
                                },
                                error = {
                                    EpisodeThumbnailPlaceholder(episodeNumber = ep.number)
                                },
                            )
                        } else {
                            EpisodeThumbnailPlaceholder(episodeNumber = ep.number)
                        }

                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.36f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Reproduciendo actualmente",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "Episodio ${ep.number}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isCurrent) c.primaryAccent else c.textPrimary,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isCurrent) {
                            Surface(
                                shape = design.shapes.badge,
                                color = c.primaryAccent.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = "Reproduciendo",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = c.primaryAccent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        } else {
                            Text(
                                text = "Toca para reproducir",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeThumbnailPlaceholder(episodeNumber: Int) {
    val c = LocalAppDesign.current.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.surfaceContainerLow),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = c.textMuted,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "#$episodeNumber",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                ),
                color = c.textMuted,
            )
        }
    }
}

@Composable
private fun AudioServersQualityPanelContent(
    sources: EpisodeSources?,
    selectedAudio: AudioTrackType,
    preparedServers: List<PreparedServerEntry>,
    selectedSource: VideoSource?,
    resolvedPlayback: ResolvedPlayback?,
    presentationMode: PlayerPresentationMode,
    capturedNativeAvailable: Boolean,
    directTouchPassthrough: Boolean,
    nativeTrackSelections: NativeTrackSelections,
    onDismiss: () -> Unit,
    onSelectAudio: (AudioTrackType) -> Unit,
    onSelectServer: (PreparedServerEntry) -> Unit,
    onSwitchToNative: () -> Unit,
    onReturnToIframe: () -> Unit,
    onToggleDirectTouch: () -> Unit,
    onOpenExternalBrowser: (() -> Unit)?,
    onSelectNativeAudioTrack: ((NativeTrackOption) -> Unit)?,
    onSelectNativeTextTrack: ((NativeTrackOption) -> Unit)?,
    onSelectNativeVideoQuality: ((NativeTrackOption) -> Unit)?,
) {
    val design = LocalAppDesign.current
    val c = design.colors
    val itemShape = design.shapes.cardCompact

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionLabel("Pista de audio")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(AudioTrackType.SUB, AudioTrackType.DUB).forEach { audio ->
                    val count = sources?.embedsFor(audio)?.size ?: 0
                    val selected = selectedAudio == audio
                    Surface(
                        shape = design.shapes.chip,
                        color = if (selected) c.primaryAccent else c.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) c.primaryAccent else c.border,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(design.shapes.chip)
                            .clickable(enabled = count > 0) { onSelectAudio(audio) },
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${audio.label.removeSuffix(" Español")} ($count)",
                                style = MaterialTheme.typography.labelLarge,
                                color = when {
                                    count == 0 -> c.textMuted
                                    selected -> c.onPrimaryAccent
                                    else -> c.textPrimary
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (resolvedPlayback is ResolvedPlayback.WebEmbed) {
            item {
                SectionLabel("Modo de reproducción")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (presentationMode == PlayerPresentationMode.IFRAME_WITH_HUD && capturedNativeAvailable) {
                        Surface(
                            shape = design.shapes.button,
                            color = c.primaryAccent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(design.shapes.button)
                                .clickable {
                                    onSwitchToNative()
                                    onDismiss()
                                }
                                .testTag("player_mode_chip"),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = "Nativo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.onPrimaryAccent,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else if (presentationMode == PlayerPresentationMode.NATIVE_WITH_HUD) {
                        Surface(
                            shape = design.shapes.button,
                            color = c.surface,
                            border = BorderStroke(design.elevation.borderWidthSelected, c.primaryAccent),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(design.shapes.button)
                                .clickable {
                                    onReturnToIframe()
                                    onDismiss()
                                }
                                .testTag("player_mode_chip"),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = "Iframe",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    if (presentationMode == PlayerPresentationMode.IFRAME_WITH_HUD) {
                        Surface(
                            shape = design.shapes.button,
                            color = if (directTouchPassthrough) c.primaryAccent else c.surface,
                            border = BorderStroke(
                                1.dp,
                                if (directTouchPassthrough) c.primaryAccent else c.borderStrong,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(design.shapes.button)
                                .clickable {
                                    onToggleDirectTouch()
                                    onDismiss()
                                }
                                .testTag("player_direct_touch_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TouchApp,
                                    contentDescription = null,
                                    tint = if (directTouchPassthrough) c.onPrimaryAccent else c.textPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (directTouchPassthrough) "Usar HUD" else "Toque directo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (directTouchPassthrough) c.onPrimaryAccent else c.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (nativeTrackSelections.videoQualities.isNotEmpty() && onSelectNativeVideoQuality != null) {
            item(key = "native_quality_header") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HighQuality,
                        contentDescription = null,
                        tint = c.primaryAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    SectionLabel(
                        text = nativeTrackSelections.activeVideoQualityLabel?.let { "Calidad · $it" } ?: "Calidad de vídeo",
                    )
                }
            }
            itemsIndexed(
                nativeTrackSelections.videoQualities,
                key = { idx, t -> "nq_${t.id}_$idx" },
            ) { _, option ->
                NativeTrackRow(
                    option = option,
                    onClick = { onSelectNativeVideoQuality(option) },
                )
            }
        }

        if (nativeTrackSelections.textTracks.isNotEmpty() && onSelectNativeTextTrack != null) {
            item(key = "native_text_header") {
                SectionLabel("Subtítulos")
            }
            itemsIndexed(
                nativeTrackSelections.textTracks,
                key = { idx, t -> "nt_${t.id}_$idx" },
            ) { _, option ->
                NativeTrackRow(
                    option = option,
                    onClick = { onSelectNativeTextTrack(option) },
                )
            }
        }

        if (nativeTrackSelections.audioTracks.isNotEmpty() && onSelectNativeAudioTrack != null) {
            item(key = "native_audio_header") {
                SectionLabel("Pistas de audio del stream")
            }
            itemsIndexed(
                nativeTrackSelections.audioTracks,
                key = { idx, t -> "na_${t.id}_$idx" },
            ) { _, option ->
                NativeTrackRow(
                    option = option,
                    onClick = { onSelectNativeAudioTrack(option) },
                )
            }
        }

        if (preparedServers.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel("Servidores")
                    if (selectedSource != null && onOpenExternalBrowser != null) {
                        IconButton(
                            onClick = onOpenExternalBrowser,
                            modifier = Modifier.testTag("player_open_external_browser"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInBrowser,
                                contentDescription = "Abrir en navegador externo",
                                tint = c.primaryAccent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            itemsIndexed(preparedServers, key = { idx, entry -> "${entry.source.url}_$idx" }) { _, entry ->
                val isSelected = entry.source == selectedSource
                val dotColor = when (entry.healthState) {
                    ServerHealthState.READY -> KoriPalette.BadgeEmerald
                    ServerHealthState.EMBED_READY -> KoriPalette.BadgeAmber
                    ServerHealthState.PROBING -> KoriPalette.BadgeCyan
                    ServerHealthState.UNHEALTHY -> KoriPalette.ErrorRed
                }
                Surface(
                    shape = itemShape,
                    color = if (isSelected) c.activePillBg else c.surface,
                    border = BorderStroke(
                        width = if (isSelected) design.elevation.borderWidthSelected else 1.dp,
                        color = if (isSelected) c.activePillBorder else c.border,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(itemShape)
                        .clickable(enabled = entry.playback != null) {
                            onSelectServer(entry)
                            onDismiss()
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Text(
                                text = entry.source.server,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (entry.playback != null) c.textPrimary else c.textMuted,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = entry.latencyMs?.let { "${it} ms" } ?: entry.healthState.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = dotColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = LocalAppDesign.current.colors.textSecondary,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun NativeTrackRow(
    option: NativeTrackOption,
    onClick: () -> Unit,
) {
    val design = LocalAppDesign.current
    val c = design.colors
    val itemShape = design.shapes.cardCompact
    Surface(
        shape = itemShape,
        color = if (option.selected) c.activePillBg else c.surface,
        border = BorderStroke(
            width = if (option.selected) design.elevation.borderWidthSelected else 1.dp,
            color = if (option.selected) c.activePillBorder else c.border,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(itemShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = option.label,
                style = MaterialTheme.typography.bodySmall,
                color = if (option.selected) c.primaryAccent else c.textPrimary,
                fontWeight = if (option.selected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (option.selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Seleccionado",
                    tint = c.primaryAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
