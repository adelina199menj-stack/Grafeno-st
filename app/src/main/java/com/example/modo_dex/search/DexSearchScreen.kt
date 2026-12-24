package com.example.modo_dex.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AnimeCategory
import com.example.domain.model.CatalogSortOrder
import com.example.modo_dex.core.DexPlaybackLauncher
import com.example.modo_dex.focus.dexFocusRing
import com.example.modo_dex.focus.dexFocusable
import com.example.modo_dex.performance.dexGlassSurfaceColor
import com.example.modo_dex.platform.DexWindowMetrics
import com.example.modo_dex.ui.components.DexActionButton
import com.example.modo_dex.ui.components.DexFilterPill
import com.example.modo_dex.ui.components.DexGlassPanel
import com.example.modo_dex.ui.components.DexPosterCard
import com.example.ui.screens.search.SearchViewModel
import com.example.ui.theme.LocalAppDesign

/**
 * 2-column TV & DeX search screen reusing [SearchViewModel]:
 * - Left pane: input field (supports physical keyboard directly), optional virtual TV keyboard,
 *   filter drawer toggle, quick presets, and recent search history.
 * - Right pane: adaptive 3–6 column results grid with pagination and direct playback launch.
 */
@Composable
fun DexSearchScreen(
    viewModel: SearchViewModel,
    launcher: DexPlaybackLauncher,
    metrics: DexWindowMetrics,
    showVirtualKeyboard: Boolean,
    enableHover: Boolean,
    entryFocusRequester: FocusRequester,
    onBackHandledByDrawer: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val tokens = LocalAppDesign.current

    var isInputFocused by remember { mutableStateOf(false) }
    var isFilterDrawerOpen by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(isFilterDrawerOpen) {
        onBackHandledByDrawer(isFilterDrawerOpen)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("dex_search_screen"),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Left search controls column
            LazyColumn(
                modifier = Modifier
                    .weight(0.36f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                item(key = "srch_title") {
                    Text(
                        text = "Buscador",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.colors.textPrimary,
                    )
                }

                item(key = "srch_input") {
                    val shape = RoundedCornerShape(16.dp)
                    OutlinedTextField(
                        value = state.filter.query,
                        onValueChange = viewModel::updateQuery,
                        placeholder = {
                            Text(
                                text = "Título del anime…",
                                color = tokens.colors.textMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = if (isInputFocused) tokens.colors.primaryAccent else tokens.colors.textSecondary,
                            )
                        },
                        singleLine = true,
                        shape = shape,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.colors.primaryAccent,
                            unfocusedBorderColor = tokens.colors.border,
                            focusedTextColor = tokens.colors.textPrimary,
                            unfocusedTextColor = tokens.colors.textPrimary,
                            focusedContainerColor = dexGlassSurfaceColor(tokens, elevated = true),
                            unfocusedContainerColor = dexGlassSurfaceColor(tokens, elevated = false),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(entryFocusRequester)
                            .onFocusChanged { isInputFocused = it.isFocused }
                            .dexFocusRing(isFocused = isInputFocused, shape = shape)
                            .testTag("dex_search_input"),
                    )
                }

                item(key = "srch_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DexFilterPill(
                            label = if (state.filter.activeFilterCount > 0) {
                                "Filtros (${state.filter.activeFilterCount})"
                            } else {
                                "Filtros"
                            },
                            selected = state.filter.activeFilterCount > 0,
                            icon = Icons.Rounded.Tune,
                            enableHover = enableHover,
                            testTag = "dex_search_open_filters",
                            onClick = { isFilterDrawerOpen = true },
                        )
                        if (state.filter.hasAnyFilterOrQuery) {
                            DexFilterPill(
                                label = "Limpiar",
                                selected = false,
                                enableHover = enableHover,
                                onClick = viewModel::clearAllFilters,
                            )
                        }
                    }
                }

                if (showVirtualKeyboard) {
                    item(key = "srch_virtual_kb") {
                        DexSearchKeyboard(
                            enableHover = enableHover,
                            onAppendChar = { ch ->
                                viewModel.updateQuery(state.filter.query + ch.lowercase())
                            },
                            onBackspace = {
                                if (state.filter.query.isNotEmpty()) {
                                    viewModel.updateQuery(state.filter.query.dropLast(1))
                                }
                            },
                            onSpace = { viewModel.updateQuery(state.filter.query + " ") },
                            onClear = { viewModel.updateQuery("") },
                            onSubmit = { viewModel.submitSearch() },
                        )
                    }
                }

                item(key = "srch_quick_presets") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Accesos rápidos",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.colors.textSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DexFilterPill(
                                label = "Populares",
                                selected = state.filter.sortOrder == CatalogSortOrder.POPULAR,
                                enableHover = enableHover,
                                onClick = { viewModel.applyQuickPreset(sortOrder = CatalogSortOrder.POPULAR) },
                            )
                            DexFilterPill(
                                label = "Películas",
                                selected = state.filter.category == AnimeCategory.MOVIE,
                                enableHover = enableHover,
                                onClick = { viewModel.applyQuickPreset(category = AnimeCategory.MOVIE) },
                            )
                        }
                    }
                }

                if (history.isNotEmpty()) {
                    item(key = "srch_history_header") {
                        Text(
                            text = "Recientes",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.colors.textSecondary,
                        )
                    }
                    items(
                        items = history.take(6),
                        key = { "sh_${it.queryKey}" },
                    ) { entry ->
                        val shape = RoundedCornerShape(12.dp)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .dexFocusable(
                                    shape = shape,
                                    enableHover = enableHover,
                                    focusedScale = 1.02f,
                                    unfocusedBorderColor = tokens.colors.border.copy(alpha = 0.5f),
                                    onClick = { viewModel.restoreSearchHistory(entry) },
                                ),
                            shape = shape,
                            color = dexGlassSurfaceColor(tokens, elevated = false),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = tokens.colors.textSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = entry.queryText.ifBlank {
                                        entry.filterSummary.ifBlank { "Búsqueda reciente" }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Right results grid
            val resultsColumns = (metrics.gridColumns - 1).coerceAtLeast(if (metrics.useStackedLayout) 2 else 3)
            Box(
                modifier = Modifier
                    .weight(0.64f)
                    .fillMaxHeight(),
            ) {
                when {
                    state.isLoading && state.results.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = tokens.colors.primaryAccent)
                        }
                    }

                    state.errorMessage != null && state.results.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            DexGlassPanel(elevated = true) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = state.errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.colors.textPrimary,
                                    )
                                    DexActionButton(
                                        label = "Reintentar",
                                        primary = true,
                                        enableHover = enableHover,
                                        onClick = { viewModel.refresh() },
                                    )
                                }
                            }
                        }
                    }

                    state.results.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            DexGlassPanel {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = tokens.colors.primaryAccent,
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Text(
                                        text = if (state.hasExecutedSearch) {
                                            "Sin resultados para esta búsqueda"
                                        } else {
                                            "Escribe un título o elige un acceso rápido"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = tokens.colors.textPrimary,
                                    )
                                    Text(
                                        text = "Pulsa OK en cualquier resultado para ver su ficha y episodios.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(resultsColumns),
                            verticalArrangement = Arrangement.spacedBy(metrics.cardSpacing),
                            horizontalArrangement = Arrangement.spacedBy(metrics.cardSpacing),
                            contentPadding = PaddingValues(bottom = 28.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("dex_search_results_grid"),
                        ) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "srch_count") {
                                Text(
                                    text = "${state.results.size} resultados" +
                                        state.filter.describeFilters().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.colors.textSecondary,
                                )
                            }

                            itemsIndexed(
                                items = state.results,
                                key = { _, anime -> "srch_${anime.slug}" },
                                contentType = { _, _ -> "poster_card" },
                            ) { _, anime ->
                                DexPosterCard(
                                    title = anime.title,
                                    subtitle = anime.categoryName,
                                    score = anime.score,
                                    posterUrl = anime.posterUrl,
                                    enableHover = enableHover,
                                    testTag = "dex_srch_card_${anime.slug}",
                                    onClick = {
                                        launcher.openDetail(anime.slug)
                                    },
                                )
                            }

                            if (state.pagination.currentPage < state.pagination.totalPages) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "srch_load_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        DexActionButton(
                                            label = if (state.isLoadingMore) "Cargando…" else "Cargar más",
                                            enabled = !state.isLoadingMore,
                                            enableHover = enableHover,
                                            onClick = { viewModel.loadNextPage() },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Overlay D-pad filter drawer on the right edge (no ModalBottomSheet)
        AnimatedVisibility(
            visible = isFilterDrawerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.colors.scrimOverlay.copy(alpha = 0.55f)),
            ) {
                DexFilterDrawer(
                    filter = state.filter,
                    enableHover = enableHover,
                    onSelectCategory = viewModel::selectCategory,
                    onSelectGenre = viewModel::selectGenre,
                    onSelectStatus = viewModel::selectStatus,
                    onSelectSort = viewModel::selectSortOrder,
                    onClearFilters = viewModel::clearAllFilters,
                    onClose = { isFilterDrawerOpen = false },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(metrics.filterDrawerWidth),
                )
            }
        }
    }
}
