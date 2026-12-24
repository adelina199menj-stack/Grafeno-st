package com.example.modo_dex.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AudioTrackType
import com.example.domain.model.EpisodeItem
import com.example.domain.model.PlayerPresentationMode
import com.example.domain.model.PreparedServerEntry
import com.example.domain.model.ServerHealthState
import com.example.domain.model.VideoSource
import com.example.modo_dex.focus.dexFocusable
import com.example.modo_dex.performance.dexGlassSurfaceColor
import com.example.modo_dex.ui.components.DexActionButton
import com.example.modo_dex.ui.components.DexFilterPill
import com.example.modo_dex.ui.components.DexGlassPanel
import com.example.ui.theme.LocalAppDesign

enum class DexPlayerPanelType(val title: String) {
    NONE(""),
    EPISODES("Episodios"),
    SERVERS("Audio y servidores"),
    SPEED("Velocidad"),
    COMMENTS("Comentarios"),
}

private val SpeedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
private const val PANEL_EPISODES_PER_BLOCK = 50

private val HealthReadyColor = Color(0xFF4ADE80)
private val HealthProbingColor = Color(0xFFFBBF24)
private val HealthUnhealthyColor = Color(0xFFF87171)

/**
 * Right-side translucent overlay panels for the unified TV/DeX player.
 * - Initial focus lands directly on the active item (current episode, active server, active speed)
 *   rather than forcing users to step off the Close button every time.
 * - Comments are NEVER composed unless [activePanel] == [DexPlayerPanelType.COMMENTS].
 */
@Composable
fun DexPlayerSidePanelHost(
    activePanel: DexPlayerPanelType,
    currentEpisodeNumber: Int,
    episodes: List<EpisodeItem>,
    selectedAudio: AudioTrackType,
    preparedServers: List<PreparedServerEntry>,
    selectedSource: VideoSource?,
    isProbingServers: Boolean,
    activeVideoQualityLabel: String?,
    presentationMode: PlayerPresentationMode,
    playbackSpeed: Float,
    directTouchPassthrough: Boolean,
    overscanH: Dp,
    overscanV: Dp,
    enableHover: Boolean,
    onDismiss: () -> Unit,
    onSelectEpisode: (Int) -> Unit,
    onSelectAudio: (AudioTrackType) -> Unit,
    onSelectServer: (PreparedServerEntry) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleDirectTouch: () -> Unit,
    commentsContent: (@Composable (episodeNumber: Int) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (activePanel == DexPlayerPanelType.NONE) return
    val tokens = LocalAppDesign.current
    val closeRequester = remember { FocusRequester() }
    val activeItemRequester = remember { FocusRequester() }

    val panelSubtitle = when (activePanel) {
        DexPlayerPanelType.EPISODES -> "Reproduciendo Ep. $currentEpisodeNumber de ${episodes.size}"
        DexPlayerPanelType.SERVERS -> buildString {
            append(if (presentationMode == PlayerPresentationMode.NATIVE_WITH_HUD) "Reproductor nativo" else "Reproductor embed")
            if (!activeVideoQualityLabel.isNullOrBlank()) append(" · $activeVideoQualityLabel")
            if (isProbingServers) append(" · Comprobando…")
        }
        DexPlayerPanelType.SPEED -> "Actual: ${playbackSpeed}x"
        DexPlayerPanelType.COMMENTS -> "Episodio $currentEpisodeNumber · Back para cerrar"
        DexPlayerPanelType.NONE -> ""
    }

    LaunchedEffect(activePanel) {
        val focusedActive = runCatching { activeItemRequester.requestFocus() }.isSuccess
        if (!focusedActive) {
            runCatching { closeRequester.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(
                top = overscanV,
                bottom = overscanV,
                end = overscanH,
                start = 12.dp,
            ),
    ) {
        DexGlassPanel(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dex_player_panel_${activePanel.name.lowercase()}"),
            elevated = true,
            contentPadding = PaddingValues(20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activePanel.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                            ),
                            color = tokens.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (panelSubtitle.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (activePanel == DexPlayerPanelType.SERVERS && isProbingServers) {
                                    CircularProgressIndicator(
                                        color = tokens.colors.primaryAccent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                                Text(
                                    text = panelSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    DexActionButton(
                        label = "Cerrar",
                        icon = Icons.Rounded.Close,
                        enableHover = enableHover,
                        onClick = onDismiss,
                        testTag = "dex_player_panel_close",
                        modifier = Modifier.focusRequester(closeRequester),
                    )
                }

                when (activePanel) {
                    DexPlayerPanelType.EPISODES -> {
                        val blocks = remember(episodes) { episodes.chunked(PANEL_EPISODES_PER_BLOCK) }
                        val initialBlock = remember(currentEpisodeNumber, blocks.size) {
                            blocks.indexOfFirst { block -> block.any { it.number == currentEpisodeNumber } }
                                .coerceAtLeast(0)
                        }
                        var selectedBlock by remember(episodes.size) { mutableIntStateOf(initialBlock) }
                        val safeBlock = selectedBlock.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
                        val visible = blocks.getOrNull(safeBlock).orEmpty()
                        val gridState = rememberLazyGridState()

                        LaunchedEffect(safeBlock, currentEpisodeNumber) {
                            val idx = visible.indexOfFirst { it.number == currentEpisodeNumber }
                            if (idx >= 0) {
                                gridState.scrollToItem(idx)
                            }
                        }

                        if (blocks.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(blocks) { idx, block ->
                                    val first = block.firstOrNull()?.number ?: (idx * PANEL_EPISODES_PER_BLOCK + 1)
                                    val last = block.lastOrNull()?.number ?: first
                                    DexFilterPill(
                                        label = "$first–$last",
                                        selected = idx == safeBlock,
                                        enableHover = enableHover,
                                        onClick = { selectedBlock = idx },
                                    )
                                }
                            }
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(minSize = 86.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            items(visible, key = { "dex_p_ep_${it.number}" }) { ep ->
                                val isCurrent = ep.number == currentEpisodeNumber
                                val shape = RoundedCornerShape(12.dp)
                                Surface(
                                    modifier = Modifier
                                        .then(if (isCurrent) Modifier.focusRequester(activeItemRequester) else Modifier)
                                        .testTag("dex_player_ep_${ep.number}")
                                        .dexFocusable(
                                            shape = shape,
                                            enableHover = enableHover,
                                            focusedScale = 1.04f,
                                            unfocusedBorderColor = if (isCurrent) {
                                                tokens.colors.primaryAccent
                                            } else {
                                                tokens.colors.border
                                            },
                                            onClick = {
                                                onSelectEpisode(ep.number)
                                                onDismiss()
                                            },
                                        ),
                                    shape = shape,
                                    color = if (isCurrent) {
                                        tokens.colors.primaryAccent.copy(alpha = 0.22f)
                                    } else {
                                        dexGlassSurfaceColor(tokens, elevated = false)
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        if (isCurrent) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Reproduciendo",
                                                tint = tokens.colors.primaryAccent,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .padding(end = 2.dp),
                                            )
                                        }
                                        Text(
                                            text = "${ep.number}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (isCurrent) tokens.colors.primaryAccent else tokens.colors.textPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    DexPlayerPanelType.SERVERS -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioTrackType.entries.forEach { audio ->
                                DexFilterPill(
                                    label = audio.label,
                                    selected = selectedAudio == audio,
                                    enableHover = enableHover,
                                    onClick = { onSelectAudio(audio) },
                                )
                            }
                        }

                        DexFilterPill(
                            label = if (directTouchPassthrough) "Puntero directo: Activo" else "Puntero directo: Off",
                            selected = directTouchPassthrough,
                            enableHover = enableHover,
                            onClick = onToggleDirectTouch,
                        )

                        if (preparedServers.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (isProbingServers) "Buscando servidores disponibles…" else "No hay servidores para este idioma.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.colors.textSecondary,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(
                                    items = preparedServers,
                                    key = { "${it.source.server}_${it.source.url}" },
                                ) { entry ->
                                    val isSelected = selectedSource?.url == entry.source.url
                                    val shape = RoundedCornerShape(14.dp)
                                    val healthColor = when (entry.healthState) {
                                        ServerHealthState.READY -> HealthReadyColor
                                        ServerHealthState.EMBED_READY -> tokens.colors.primaryAccent
                                        ServerHealthState.PROBING -> HealthProbingColor
                                        ServerHealthState.UNHEALTHY -> HealthUnhealthyColor
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (isSelected) Modifier.focusRequester(activeItemRequester) else Modifier)
                                            .dexFocusable(
                                                shape = shape,
                                                enableHover = enableHover,
                                                focusedScale = 1.02f,
                                                unfocusedBorderColor = if (isSelected) {
                                                    tokens.colors.primaryAccent
                                                } else {
                                                    tokens.colors.border
                                                },
                                                onClick = {
                                                    onSelectServer(entry)
                                                    onDismiss()
                                                },
                                            ),
                                        shape = shape,
                                        color = if (isSelected) {
                                            tokens.colors.primaryAccent.copy(alpha = 0.22f)
                                        } else {
                                            dexGlassSurfaceColor(tokens, elevated = false)
                                        },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(healthColor),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.source.server,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (isSelected) tokens.colors.primaryAccent else tokens.colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val details = buildList {
                                                    add(entry.healthState.label)
                                                    entry.latencyMs?.let { add("${it}ms") }
                                                    entry.statusCode?.let { if (it >= 400) add("HTTP $it") }
                                                }
                                                Text(
                                                    text = details.joinToString(" • "),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = tokens.colors.textSecondary,
                                                )
                                                if (!entry.diagnosticNote.isNullOrBlank()) {
                                                    Text(
                                                        text = entry.diagnosticNote,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = tokens.colors.textMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Servidor activo",
                                                    tint = tokens.colors.primaryAccent,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DexPlayerPanelType.SPEED -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(SpeedOptions, key = { "spd_$it" }) { speed ->
                                val isSelected = playbackSpeed == speed
                                val shape = RoundedCornerShape(14.dp)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (isSelected) Modifier.focusRequester(activeItemRequester) else Modifier)
                                        .dexFocusable(
                                            shape = shape,
                                            enableHover = enableHover,
                                            focusedScale = 1.02f,
                                            unfocusedBorderColor = if (isSelected) {
                                                tokens.colors.primaryAccent
                                            } else {
                                                tokens.colors.border
                                            },
                                            onClick = {
                                                onSelectSpeed(speed)
                                                onDismiss()
                                            },
                                        ),
                                    shape = shape,
                                    color = if (isSelected) {
                                        tokens.colors.primaryAccent.copy(alpha = 0.22f)
                                    } else {
                                        dexGlassSurfaceColor(tokens, elevated = false)
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (speed == 1.0f) "1.0x (Normal)" else "${speed}x",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (isSelected) tokens.colors.primaryAccent else tokens.colors.textPrimary,
                                        )
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Velocidad activa",
                                                tint = tokens.colors.primaryAccent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DexPlayerPanelType.COMMENTS -> {
                        // Composed ONLY when explicitly opened by user action.
                        if (commentsContent != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("dex_player_manual_comments_slot"),
                            ) {
                                commentsContent(currentEpisodeNumber)
                            }
                        } else {
                            Text(
                                text = "Los comentarios no están disponibles en este entorno.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.colors.textSecondary,
                            )
                        }
                    }

                    DexPlayerPanelType.NONE -> Unit
                }
            }
        }
    }
}
