package com.example.modo_dex.ui.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.domain.model.WatchStatus
import com.example.modo_dex.focus.dexFocusable
import com.example.modo_dex.performance.DexMediaBudget
import com.example.modo_dex.performance.LocalDexBudget
import com.example.modo_dex.performance.dexGlassSurfaceColor
import com.example.modo_dex.ui.components.DexActionButton
import com.example.modo_dex.ui.components.DexFilterPill
import com.example.modo_dex.ui.components.DexGlassPanel
import com.example.ui.screens.detail.AnimeDetailViewModel
import com.example.ui.theme.LocalAppDesign

private const val EPISODES_PER_BLOCK = 50
private const val SYNOPSIS_COLLAPSE_THRESHOLD = 210

/**
 * 2-column TV & DeX Anime Detail screen.
 * Displays complete info (score + votes, MAL badge, genres, saved WatchStatus indicator,
 * expandable synopsis) alongside immediately visible episode blocks and grid.
 * Never auto-opens comments.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DexDetailScreen(
    viewModel: AnimeDetailViewModel,
    onBack: () -> Unit,
    onPlayEpisode: (slug: String, episodeNumber: Int, title: String, posterUrl: String, categoryId: Int) -> Unit,
    enableHover: Boolean,
    useStackedLayout: Boolean = false,
    isCompactHeight: Boolean = false,
    lastPlayedEpisodeNumber: Int? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedEntry by viewModel.savedEntry.collectAsStateWithLifecycle()
    val progressMap by viewModel.episodeProgressMap.collectAsStateWithLifecycle()
    val tokens = LocalAppDesign.current
    val budget = LocalDexBudget.current
    val context = LocalContext.current
    val playRequester = remember { FocusRequester() }
    val lastEpisodeRequester = remember { FocusRequester() }
    val episodeGridState = rememberLazyGridState()
    var isSynopsisExpanded by remember(state.detail?.slug) { mutableStateOf(false) }

    val detail = state.detail
    LaunchedEffect(detail?.slug, lastPlayedEpisodeNumber) {
        if (detail != null) {
            if (lastPlayedEpisodeNumber != null) {
                val restored = runCatching { lastEpisodeRequester.requestFocus() }.isSuccess
                if (!restored) runCatching { playRequester.requestFocus() }
            } else {
                runCatching { playRequester.requestFocus() }
            }
        }
    }

    when {
        state.isLoading && detail == null -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = tokens.colors.primaryAccent)
            }
        }

        detail == null -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                DexGlassPanel(elevated = true) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = state.errorMessage ?: "No se pudo cargar la ficha.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.colors.textPrimary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DexActionButton(
                                label = "Reintentar",
                                icon = Icons.Rounded.Refresh,
                                primary = true,
                                enableHover = enableHover,
                                onClick = { viewModel.loadDetail(bypassCache = true) },
                            )
                            DexActionButton(
                                label = "Volver",
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                enableHover = enableHover,
                                onClick = onBack,
                            )
                        }
                    }
                }
            }
        }

        else -> {
            val (recommendedEp, isResume) = remember(detail, progressMap) {
                viewModel.computeRecommendedEpisode(detail, progressMap)
            }
            val blocks = remember(detail.episodes) {
                detail.episodes.chunked(EPISODES_PER_BLOCK)
            }
            val safeRangeIndex = state.selectedRangeIndex.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
            val visibleEpisodes = blocks.getOrNull(safeRangeIndex).orEmpty()

            // Switch to the block containing lastPlayedEpisodeNumber when returning from Player
            LaunchedEffect(lastPlayedEpisodeNumber, blocks.size) {
                if (lastPlayedEpisodeNumber != null && blocks.size > 1) {
                    val targetBlock = blocks.indexOfFirst { block ->
                        block.any { it.number == lastPlayedEpisodeNumber }
                    }
                    if (targetBlock >= 0 && targetBlock != safeRangeIndex) {
                        viewModel.selectRangeIndex(targetBlock)
                    }
                }
            }

            LaunchedEffect(safeRangeIndex, lastPlayedEpisodeNumber) {
                val targetEpIdx = if (lastPlayedEpisodeNumber != null) {
                    visibleEpisodes.indexOfFirst { it.number == lastPlayedEpisodeNumber }
                } else {
                    -1
                }
                if (targetEpIdx >= 0) {
                    episodeGridState.scrollToItem(targetEpIdx)
                } else {
                    episodeGridState.scrollToItem(0)
                }
            }

            val posterRequest = remember(detail.posterUrl, budget.coilAllowRgb565) {
                DexMediaBudget.buildImageRequest(
                    context = context,
                    url = detail.posterUrl,
                    targetWidthPx = 360,
                    targetHeightPx = 540,
                    budget = budget,
                )
            }

            val activeWatchStatus = savedEntry?.watchStatus?.let { WatchStatus.fromName(it) }

            Row(
                modifier = modifier
                    .fillMaxSize()
                    .testTag("dex_detail_screen"),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                // Left column: unstretched 2:3 poster, full metadata, genres, saved status, expandable synopsis
                Column(
                    modifier = Modifier
                        .weight(0.39f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DexActionButton(
                        label = "Volver",
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        enableHover = enableHover,
                        onClick = onBack,
                        testTag = "dex_detail_back",
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Surface(
                            modifier = Modifier
                                .width(if (isCompactHeight) 104.dp else 136.dp)
                                .aspectRatio(2f / 3f),
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.colors.surfaceContainerLow,
                            border = BorderStroke(1.dp, tokens.colors.borderStrong.copy(alpha = 0.6f)),
                        ) {
                            AsyncImage(
                                model = posterRequest,
                                contentDescription = detail.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = detail.title,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 26.sp,
                                ),
                                color = tokens.colors.textPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOfNotNull(
                                    detail.categoryName,
                                    detail.status,
                                    "${detail.episodes.size.coerceAtLeast(detail.episodesCount)} eps",
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.colors.textSecondary,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (detail.score != null && detail.score > 0.0) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = tokens.colors.badgeAmber,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = String.format("%.1f", detail.score),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = tokens.colors.textPrimary,
                                        )
                                    }
                                }
                                if (detail.votes != null && detail.votes > 0) {
                                    Text(
                                        text = "(${detail.votes} votos)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = tokens.colors.textMuted,
                                    )
                                }
                            }
                            if (detail.malId != null && detail.malId > 0) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = dexGlassSurfaceColor(tokens, elevated = false),
                                    border = BorderStroke(1.dp, tokens.colors.border),
                                ) {
                                    Text(
                                        text = "MAL #${detail.malId}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = tokens.colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Primary playback action
                    DexActionButton(
                        label = if (isResume) "Continuar Ep. $recommendedEp" else "Reproducir Ep. $recommendedEp",
                        icon = Icons.Rounded.PlayArrow,
                        primary = true,
                        enableHover = enableHover,
                        testTag = "dex_detail_play_recommended",
                        onClick = {
                            onPlayEpisode(
                                detail.slug,
                                recommendedEp,
                                detail.title,
                                detail.posterUrl,
                                detail.categoryId,
                            )
                        },
                        modifier = Modifier.focusRequester(playRequester),
                    )

                    // Saved status clarity & quick selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = if (activeWatchStatus != null) tokens.colors.primaryAccent else tokens.colors.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = activeWatchStatus?.let { "En Mi Lista: ${it.label}" } ?: "Guardar en Mi Lista",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (activeWatchStatus != null) tokens.colors.primaryAccent else tokens.colors.textSecondary,
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(WatchStatus.entries) { _, status ->
                                DexFilterPill(
                                    label = status.label,
                                    selected = activeWatchStatus == status,
                                    enableHover = enableHover,
                                    testTag = "dex_detail_status_${status.name.lowercase()}",
                                    onClick = { viewModel.setWatchStatus(status) },
                                )
                            }
                        }
                    }

                    // Genre chips
                    if (detail.genres.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            detail.genres.forEach { genre ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = dexGlassSurfaceColor(tokens, elevated = false),
                                    border = BorderStroke(1.dp, tokens.colors.border),
                                ) {
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Expandable synopsis (never permanently cut off)
                    if (detail.synopsis.isNotBlank()) {
                        val canExpand = detail.synopsis.length > SYNOPSIS_COLLAPSE_THRESHOLD
                        DexGlassPanel(contentPadding = PaddingValues(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Sinopsis",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = tokens.colors.textPrimary,
                                )
                                Text(
                                    text = detail.synopsis,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                    color = tokens.colors.textSecondary,
                                    maxLines = if (isSynopsisExpanded || !canExpand) Int.MAX_VALUE else 5,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (canExpand) {
                                    DexFilterPill(
                                        label = if (isSynopsisExpanded) "Ver menos" else "Ver sinopsis completa",
                                        selected = isSynopsisExpanded,
                                        icon = if (isSynopsisExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        enableHover = enableHover,
                                        testTag = "dex_detail_synopsis_toggle",
                                        onClick = { isSynopsisExpanded = !isSynopsisExpanded },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }

                // Right column: immediately visible block selector + focusable episode grid
                Column(
                    modifier = Modifier
                        .weight(0.61f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Episodios (${detail.episodes.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = tokens.colors.textPrimary,
                        )
                        val watchedCount = remember(progressMap) {
                            progressMap.values.count { it.completed }
                        }
                        if (watchedCount > 0) {
                            Text(
                                text = "$watchedCount vistos",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = tokens.colors.primaryAccent,
                            )
                        }
                    }

                    if (blocks.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(
                                items = blocks,
                                key = { idx, _ -> "ep_block_$idx" },
                            ) { idx, block ->
                                val first = block.firstOrNull()?.number ?: (idx * EPISODES_PER_BLOCK + 1)
                                val last = block.lastOrNull()?.number ?: first
                                DexFilterPill(
                                    label = "$first–$last",
                                    selected = idx == safeRangeIndex,
                                    enableHover = enableHover,
                                    testTag = "dex_ep_block_$idx",
                                    onClick = { viewModel.selectRangeIndex(idx) },
                                )
                            }
                        }
                    }

                    LazyVerticalGrid(
                        state = episodeGridState,
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("dex_episodes_grid"),
                    ) {
                        items(
                            items = visibleEpisodes,
                            key = { "ep_${it.number}" },
                            contentType = { "episode_tile" },
                        ) { episode ->
                            val history = progressMap[episode.number]
                            val progress = if (history != null && history.durationMs > 0L) {
                                (history.positionMs.toFloat() / history.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            val isRecommended = episode.number == recommendedEp
                            val isLastPlayed = episode.number == lastPlayedEpisodeNumber
                            val shape = RoundedCornerShape(14.dp)

                            Surface(
                                modifier = Modifier
                                    .then(if (isLastPlayed) Modifier.focusRequester(lastEpisodeRequester) else Modifier)
                                    .testTag("dex_ep_tile_${episode.number}")
                                    .dexFocusable(
                                        shape = shape,
                                        onClick = {
                                            onPlayEpisode(
                                                detail.slug,
                                                episode.number,
                                                detail.title,
                                                detail.posterUrl,
                                                detail.categoryId,
                                            )
                                        },
                                        enableHover = enableHover,
                                        focusedScale = 1.045f,
                                        unfocusedBorderColor = if (isRecommended || isLastPlayed) {
                                            tokens.colors.primaryAccent.copy(alpha = 0.68f)
                                        } else {
                                            tokens.colors.border
                                        },
                                    ),
                                shape = shape,
                                color = if (isRecommended) {
                                    tokens.colors.primaryAccent.copy(alpha = 0.16f)
                                } else {
                                    dexGlassSurfaceColor(tokens, elevated = false)
                                },
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "Ep. ${episode.number}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (isRecommended) tokens.colors.primaryAccent else tokens.colors.textPrimary,
                                        )
                                        if (history?.completed == true) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Visto",
                                                tint = tokens.colors.primaryAccent,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = when {
                                            history?.completed == true -> "Completado"
                                            progress > 0.05f -> "En progreso"
                                            isRecommended -> "Siguiente"
                                            else -> "Reproducir"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.colors.textSecondary,
                                        maxLines = 1,
                                    )
                                    if (progress > 0.03f) {
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            color = tokens.colors.primaryAccent,
                                            trackColor = Color.White.copy(alpha = 0.18f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp),
                                        )
                                    } else {
                                        Spacer(Modifier.height(3.dp))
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
