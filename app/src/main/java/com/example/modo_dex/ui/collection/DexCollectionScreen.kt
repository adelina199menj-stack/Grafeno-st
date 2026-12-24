package com.example.modo_dex.ui.collection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.WatchStatus
import com.example.modo_dex.core.DexPlaybackLauncher
import com.example.modo_dex.platform.DexWindowMetrics
import com.example.modo_dex.ui.components.DexFilterPill
import com.example.modo_dex.ui.components.DexGlassPanel
import com.example.modo_dex.ui.components.DexPosterCard
import com.example.ui.screens.collection.CollectionSection
import com.example.ui.screens.collection.CollectionViewModel
import com.example.ui.theme.LocalAppDesign

/**
 * Adaptive 3–6 column library & watch-history screen for TV and DeX.
 * OK on any saved title or history entry launches playback directly.
 */
@Composable
fun DexCollectionScreen(
    viewModel: CollectionViewModel,
    launcher: DexPlaybackLauncher,
    metrics: DexWindowMetrics,
    enableHover: Boolean,
    entryFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalAppDesign.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("dex_collection_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Mi Lista",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = tokens.colors.textPrimary,
            )
            Spacer(Modifier.weight(1f))
            DexFilterPill(
                label = "Guardados (${state.allSavedCount})",
                selected = state.activeSection == CollectionSection.SAVED,
                enableHover = enableHover,
                testTag = "dex_col_tab_saved",
                onClick = { viewModel.selectSection(CollectionSection.SAVED) },
                modifier = Modifier.focusRequester(entryFocusRequester),
            )
            DexFilterPill(
                label = "Historial (${state.historyCount})",
                selected = state.activeSection == CollectionSection.HISTORY,
                enableHover = enableHover,
                testTag = "dex_col_tab_history",
                onClick = { viewModel.selectSection(CollectionSection.HISTORY) },
            )
        }

        if (state.activeSection == CollectionSection.SAVED) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item(key = "filter_all") {
                    DexFilterPill(
                        label = "Todos",
                        selected = state.selectedStatusFilter == null,
                        enableHover = enableHover,
                        onClick = { viewModel.selectStatusFilter(null) },
                    )
                }
                items(
                    items = WatchStatus.entries,
                    key = { "status_${it.name}" },
                ) { status ->
                    DexFilterPill(
                        label = status.label,
                        selected = state.selectedStatusFilter == status,
                        enableHover = enableHover,
                        onClick = { viewModel.selectStatusFilter(status) },
                    )
                }
            }
        }

        if (state.activeSection == CollectionSection.SAVED) {
            if (state.savedItems.isEmpty()) {
                DexEmptyStateCard(
                    icon = Icons.Rounded.BookmarkBorder,
                    title = "No hay títulos guardados",
                    subtitle = "Añade series o películas desde su ficha para verlas aquí.",
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(metrics.gridColumns),
                    verticalArrangement = Arrangement.spacedBy(metrics.cardSpacing),
                    horizontalArrangement = Arrangement.spacedBy(metrics.cardSpacing),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(
                        items = state.savedItems,
                        key = { _, item -> "saved_${item.slug}" },
                        contentType = { _, _ -> "poster_card" },
                    ) { _, item ->
                        DexPosterCard(
                            title = item.title,
                            subtitle = WatchStatus.fromName(item.watchStatus).label,
                            score = item.score,
                            posterUrl = item.posterUrl,
                            enableHover = enableHover,
                            testTag = "dex_saved_${item.slug}",
                            onClick = {
                                launcher.openDetail(item.slug)
                            },
                        )
                    }
                }
            }
        } else {
            val hasHistory = androidx.compose.runtime.remember(state.historyGroups) {
                state.historyGroups.any { it.entries.isNotEmpty() }
            }
            if (!hasHistory) {
                DexEmptyStateCard(
                    icon = Icons.Rounded.History,
                    title = "Sin historial reciente",
                    subtitle = "Los episodios que reproduzcas aparecerán aquí.",
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(metrics.gridColumns),
                    verticalArrangement = Arrangement.spacedBy(metrics.cardSpacing),
                    horizontalArrangement = Arrangement.spacedBy(metrics.cardSpacing),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    state.historyGroups.forEach { group ->
                        item(
                            key = "hist_header_${group.bucket.name}",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            Text(
                                text = group.bucket.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = tokens.colors.textSecondary,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        itemsIndexed(
                            items = group.entries,
                            key = { _, entry -> "hist_${entry.key}" },
                            contentType = { _, _ -> "poster_card" },
                        ) { _, entry ->
                            val progress = if (entry.durationMs > 0L) {
                                (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            DexPosterCard(
                                title = entry.animeTitle,
                                subtitle = if (entry.completed) "Completado" else "En progreso",
                                badgeText = "Ep. ${entry.episodeNumber}",
                                posterUrl = entry.posterUrl,
                                progressFraction = progress,
                                showPlayOnFocus = true,
                                enableHover = enableHover,
                                testTag = "dex_hist_${entry.slug}_${entry.episodeNumber}",
                                onClick = {
                                    launcher.playDirect(
                                        slug = entry.slug,
                                        episodeNumber = entry.episodeNumber,
                                        title = entry.animeTitle,
                                        posterUrl = entry.posterUrl,
                                        categoryId = entry.categoryId,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DexEmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    val tokens = LocalAppDesign.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        contentAlignment = Alignment.Center,
    ) {
        DexGlassPanel(elevated = false) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.colors.primaryAccent,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.colors.textPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
            }
        }
    }
}
