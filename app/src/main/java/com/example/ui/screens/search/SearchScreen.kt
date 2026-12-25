package com.example.ui.screens.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.SearchHistoryEntity
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeProviderId
import com.example.domain.model.AnimeSummary
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.CatalogSortOrder
import com.example.domain.model.CatalogYearOptions
import com.example.domain.model.WatchStatus
import com.example.ui.screens.home.CatalogFallbackHeroCard
import com.example.ui.screens.home.DirectLinkDialog
import com.example.ui.screens.home.MinimalPosterCard
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.LocalArcticTheme
import com.example.ui.theme.backdropSource
import com.example.ui.theme.rememberBackdropCaptureState

private enum class SearchPickerSheet {
    GENRE,
    YEAR,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenAnime: (AnimeSummary) -> Unit,
    onOpenAnimeSlug: (String) -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier,
    contentStartPadding: Dp = 0.dp,
    scrollToTopSignal: Int = 0,
    activeGlobalEvents: List<com.example.domain.model.GlobalEventAnnouncement> = emptyList(),
    isSignedIn: Boolean = true,
    onEventCtaClick: ((com.example.domain.model.GlobalEventAnnouncement) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val savedBySlug by viewModel.savedStatusBySlug.collectAsStateWithLifecycle()
    val preset = LocalArcticTheme.current
    val tokens = LocalAppDesign.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val searchBackdrop = rememberBackdropCaptureState(
        enabled = tokens.style == AppVisualStyle.GLASSMORPHISM && tokens.elevation.useOpticalBlur,
    )
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var activePickerSheet by remember { mutableStateOf<SearchPickerSheet?>(null) }
    var showDirectLinkDialog by remember { mutableStateOf(false) }
    var floatingHeaderHeightPx by remember { mutableIntStateOf(0) }

    val fallbackHeaderTop = statusBarTop + 126.dp + if (state.isFiltersExpanded) 244.dp else 0.dp
    val contentTopPadding = if (floatingHeaderHeightPx > 0) {
        with(density) { floatingHeaderHeightPx.toDp() }
    } else {
        fallbackHeaderTop
    }

    val zeroListState = rememberLazyListState()
    val resultsGridState = rememberLazyGridState()
    androidx.compose.runtime.LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            if (state.showZeroState) {
                zeroListState.animateScrollToItem(0)
            } else {
                resultsGridState.animateScrollToItem(0)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = contentStartPadding),
    ) {
        // Scrollable layer captured behind the frosted glass search pill & filter panel.
        // Never wrap the overlays inside backdropSource to avoid recursive RenderNode loops.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .backdropSource(searchBackdrop),
        ) {
            if (state.showZeroState) {
                SearchZeroStateContent(
                    listState = zeroListState,
                    history = history,
                    providerId = state.providerId,
                    activeGlobalEvents = activeGlobalEvents,
                    isSignedIn = isSignedIn,
                    onEventCtaClick = onEventCtaClick,
                    onRestoreHistory = viewModel::restoreSearchHistory,
                    onDeleteHistory = viewModel::deleteHistoryEntry,
                    onClearHistory = viewModel::clearAllHistory,
                    onQuickPreset = { cat, status, sort ->
                        viewModel.applyQuickPreset(category = cat, status = status, sortOrder = sort)
                    },
                    onOpenDirectLink = { showDirectLinkDialog = true },
                    contentTopPadding = contentTopPadding,
                    contentBottomPadding = contentBottomPadding,
                )
            } else {
                SearchResultsGrid(
                    state = state,
                    gridState = resultsGridState,
                    savedBySlug = savedBySlug,
                    contentTopPadding = contentTopPadding,
                    contentBottomPadding = contentBottomPadding,
                    onRefresh = viewModel::refresh,
                    onClearFilters = viewModel::clearAllFilters,
                    onOpenLink = { showDirectLinkDialog = true },
                    onOpenAnime = onOpenAnime,
                    onLoadNextPage = viewModel::loadNextPage,
                )
            }
        }

        // Floating sticky header (search pill + filter toggle + collapsible filter panel + active filter strip)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { floatingHeaderHeightPx = it.height }
                .statusBarsPadding()
                .padding(top = 10.dp, bottom = 6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AdaptiveSearchPillBar(
                    query = state.filter.query,
                    onQueryChange = viewModel::updateQuery,
                    onSubmit = {
                        focusManager.clearFocus()
                        viewModel.submitSearch()
                    },
                    onClear = { viewModel.updateQuery("") },
                    placeholder = "Buscar anime, película o OVA…",
                    backdropCapture = searchBackdrop,
                    modifier = Modifier.weight(1f),
                )

                AdaptiveFilterToggleButton(
                    isExpanded = state.isFiltersExpanded,
                    activeFilterCount = state.filter.activeFilterCount,
                    onClick = {
                        if (!state.isFiltersExpanded) focusManager.clearFocus()
                        viewModel.toggleFiltersExpanded()
                    },
                    backdropCapture = searchBackdrop,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimeProviderId.entries.forEach { provider ->
                    val selected = state.providerId == provider
                    val label = when (provider) {
                        AnimeProviderId.ANIMEAV1 -> "AnimeAV1"
                        AnimeProviderId.JKANIME -> "JKAnime"
                        AnimeProviderId.TIOANIME -> "TioAnime"
                        AnimeProviderId.MONOSCHINOS -> "MonosChinos"
                        AnimeProviderId.HENTAILA -> "HentaiLA"
                    }
                    Surface(
                        shape = tokens.shapes.pill,
                        color = if (selected) preset.primaryAccent else preset.glassSurface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) preset.primaryAccent else preset.glassBorder,
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(tokens.shapes.pill)
                            .clickable { viewModel.selectProvider(provider) }
                            .testTag("search_provider_${provider.key}"),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) preset.onPrimaryAccent else KoriPalette.TextPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Collapsible Compact 5-Filter Panel (Tipo, Estado, Género, Año, Ordenar por)
            AnimatedVisibility(
                visible = state.isFiltersExpanded,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                SearchFilterPanelContainer(
                    backdropCapture = searchBackdrop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 10.dp)
                        .testTag("search_filters_panel"),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FilterList,
                                    contentDescription = null,
                                    tint = preset.primaryAccent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Filtros del catálogo",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = KoriPalette.TextPrimary,
                                )
                            }

                            if (state.filter.hasAnyFilterOrQuery) {
                                TextButton(
                                    onClick = viewModel::clearAllFilters,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("search_clear_all_filters"),
                                ) {
                                    Text(
                                        text = "Restablecer",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = preset.primaryAccent,
                                    )
                                }
                            }
                        }

                        // Row 1: Tipo + Estado (Dropdowns)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TypeDropdownSelector(
                                selected = state.filter.category,
                                onSelect = viewModel::selectCategory,
                                enabled = state.providerId.catalogFilterCapabilities.supportsCategory,
                                modifier = Modifier.weight(1f),
                            )
                            StatusDropdownSelector(
                                selected = state.filter.status,
                                onSelect = viewModel::selectStatus,
                                enabled = state.providerId.catalogFilterCapabilities.supportsStatus,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Row 2: Género + Año (Compact Pickers opening fast bottom sheet)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterDropdownTrigger(
                                label = "Género",
                                valueText = if (state.filter.genre == AnimeGenreFilter.ALL) "Seleccionar" else state.filter.genre.label,
                                isActive = state.filter.genre != AnimeGenreFilter.ALL,
                                leadingIcon = Icons.Rounded.AutoAwesome,
                                onClick = { activePickerSheet = SearchPickerSheet.GENRE },
                                enabled = state.providerId.catalogFilterCapabilities.supportsGenre &&
                                    (state.filter.query.isBlank() ||
                                        state.providerId.catalogFilterCapabilities.supportsGenreWithSearch),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("filter_trigger_genre"),
                            )
                            FilterDropdownTrigger(
                                label = "Año",
                                valueText = state.filter.year?.toString() ?: "Seleccionar",
                                isActive = state.filter.year != null,
                                leadingIcon = Icons.Rounded.CalendarMonth,
                                onClick = { activePickerSheet = SearchPickerSheet.YEAR },
                                enabled = state.providerId.catalogFilterCapabilities.supportsYear,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("filter_trigger_year"),
                            )
                        }

                        // Row 3: Ordenar por (Dropdown)
                        SortOrderDropdownSelector(
                            selected = state.filter.sortOrder,
                            onSelect = viewModel::selectSortOrder,
                            enabled = state.providerId.catalogFilterCapabilities.supportsSortOrder,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Compact Active Filters Strip (shown when filters are selected and panel is collapsed)
            AnimatedVisibility(
                visible = !state.isFiltersExpanded && state.filter.activeFilterCount > 0,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.filter.category != AnimeCategory.ALL) {
                        RemovableFilterPill(
                            text = "Tipo: ${state.filter.category.shortFilterLabel}",
                            onClear = { viewModel.selectCategory(AnimeCategory.ALL) },
                        )
                    }
                    if (state.filter.genre != AnimeGenreFilter.ALL) {
                        RemovableFilterPill(
                            text = "Género: ${state.filter.genre.label}",
                            onClear = { viewModel.selectGenre(AnimeGenreFilter.ALL) },
                        )
                    }
                    if (state.filter.year != null) {
                        RemovableFilterPill(
                            text = "Año: ${state.filter.year}",
                            onClear = { viewModel.selectYear(null) },
                        )
                    }
                    if (state.filter.status != AnimeStatusFilter.ALL) {
                        RemovableFilterPill(
                            text = "Estado: ${state.filter.status.label}",
                            onClear = { viewModel.selectStatus(AnimeStatusFilter.ALL) },
                        )
                    }
                    if (state.filter.sortOrder != CatalogSortOrder.DEFAULT) {
                        RemovableFilterPill(
                            text = "Orden: ${state.filter.sortOrder.label}",
                            onClear = { viewModel.selectSortOrder(CatalogSortOrder.DEFAULT) },
                        )
                    }
                }
            }
        }
    }

    activePickerSheet?.let { sheet ->
        val sheetDesign = LocalAppDesign.current
        ModalBottomSheet(
            onDismissRequest = { activePickerSheet = null },
            shape = sheetDesign.shapes.sheet,
            containerColor = sheetDesign.colors.surfaceContainerHigh,
            contentColor = KoriPalette.TextPrimary,
            dragHandle = { com.example.ui.theme.StyledSheetDragHandle() },
        ) {
            when (sheet) {
                SearchPickerSheet.GENRE -> {
                    var genreQuery by remember { mutableStateOf("") }
                    val filteredGenres = remember(genreQuery) {
                        if (genreQuery.isBlank()) AnimeGenreFilter.entries
                        else AnimeGenreFilter.entries.filter {
                            it == AnimeGenreFilter.ALL ||
                                it.label.contains(genreQuery.trim(), ignoreCase = true)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Seleccionar género",
                            style = MaterialTheme.typography.titleLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        OutlinedTextField(
                            value = genreQuery,
                            onValueChange = { genreQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Filtrar género…", color = KoriPalette.TextSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = preset.primaryAccent,
                                unfocusedBorderColor = preset.glassBorder,
                                focusedTextColor = KoriPalette.TextPrimary,
                                unfocusedTextColor = KoriPalette.TextPrimary,
                            ),
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(filteredGenres, key = { it.name }) { genre ->
                                val selected = state.filter.genre == genre
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) preset.primaryAccent else preset.glassSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) preset.primaryAccent else preset.glassBorder,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            viewModel.selectGenre(genre)
                                            activePickerSheet = null
                                        }
                                        .testTag("genre_option_${genre.name}"),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = genre.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) preset.onPrimaryAccent else KoriPalette.TextPrimary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SearchPickerSheet.YEAR -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Seleccionar año",
                                style = MaterialTheme.typography.titleLarge,
                                color = KoriPalette.TextPrimary,
                            )
                            if (state.filter.year != null) {
                                TextButton(
                                    onClick = {
                                        viewModel.selectYear(null)
                                        activePickerSheet = null
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Todos", color = preset.primaryAccent)
                                }
                            }
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 78.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item {
                                val selected = state.filter.year == null
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) preset.primaryAccent else preset.glassSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) preset.primaryAccent else preset.glassBorder,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            viewModel.selectYear(null)
                                            activePickerSheet = null
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "Todos",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) preset.onPrimaryAccent else KoriPalette.TextPrimary,
                                        )
                                    }
                                }
                            }
                            items(CatalogYearOptions.years, key = { it }) { yr ->
                                val selected = state.filter.year == yr
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) preset.primaryAccent else preset.glassSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) preset.primaryAccent else preset.glassBorder,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            viewModel.selectYear(yr)
                                            activePickerSheet = null
                                        }
                                        .testTag("year_option_$yr"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = yr.toString(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) preset.onPrimaryAccent else KoriPalette.TextPrimary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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

    if (showDirectLinkDialog) {
        DirectLinkDialog(
            onDismiss = { showDirectLinkDialog = false },
            onNavigateSlug = { slug ->
                showDirectLinkDialog = false
                onOpenAnimeSlug(slug)
            },
        )
    }
}

@Composable
private fun TypeDropdownSelector(
    selected: AnimeCategory,
    onSelect: (AnimeCategory) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        FilterDropdownTrigger(
            label = "Tipo",
            valueText = if (selected == AnimeCategory.ALL) "Seleccionar" else selected.label,
            isActive = selected != AnimeCategory.ALL,
            leadingIcon = Icons.Rounded.Category,
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("filter_trigger_type"),
        )
        com.example.ui.theme.StyledDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            AnimeCategory.entries.forEach { cat ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (cat == AnimeCategory.ALL) "Todos los tipos" else cat.label,
                            color = KoriPalette.TextPrimary,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(cat)
                    },
                )
            }
        }
    }
}

@Composable
private fun StatusDropdownSelector(
    selected: AnimeStatusFilter,
    onSelect: (AnimeStatusFilter) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        FilterDropdownTrigger(
            label = "Estado",
            valueText = if (selected == AnimeStatusFilter.ALL) "Seleccionar" else selected.label,
            isActive = selected != AnimeStatusFilter.ALL,
            leadingIcon = Icons.Rounded.RadioButtonChecked,
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("filter_trigger_status"),
        )
        com.example.ui.theme.StyledDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            AnimeStatusFilter.entries.forEach { st ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (st == AnimeStatusFilter.ALL) "Todos los estados" else st.label,
                            color = KoriPalette.TextPrimary,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(st)
                    },
                )
            }
        }
    }
}

@Composable
private fun SortOrderDropdownSelector(
    selected: CatalogSortOrder,
    onSelect: (CatalogSortOrder) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        FilterDropdownTrigger(
            label = "Ordenar por",
            valueText = if (selected == CatalogSortOrder.DEFAULT) "Seleccionar" else selected.label,
            isActive = selected != CatalogSortOrder.DEFAULT,
            leadingIcon = Icons.AutoMirrored.Rounded.Sort,
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("filter_trigger_sort"),
        )
        com.example.ui.theme.StyledDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            CatalogSortOrder.entries.forEach { order ->
                DropdownMenuItem(
                    text = { Text(order.label, color = KoriPalette.TextPrimary) },
                    onClick = {
                        expanded = false
                        onSelect(order)
                    },
                )
            }
        }
    }
}

@Composable
private fun FilterDropdownTrigger(
    label: String,
    valueText: String,
    isActive: Boolean,
    leadingIcon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val preset = LocalArcticTheme.current
    val tokens = LocalAppDesign.current
    val isNeo = tokens.style == AppVisualStyle.NEOBRUTALISM
    val triggerShape = when (tokens.style) {
        AppVisualStyle.GLASSMORPHISM -> RoundedCornerShape(16.dp)
        AppVisualStyle.NEOBRUTALISM -> tokens.shapes.input
        AppVisualStyle.MATERIAL_3 -> RoundedCornerShape(14.dp)
        AppVisualStyle.HOLOGRAPHIC -> tokens.shapes.input
        AppVisualStyle.OBSIDIAN -> tokens.shapes.input
    }
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(triggerShape)
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, onClick = onClick),
        shape = triggerShape,
        color = when {
            isActive -> preset.activePillBg
            tokens.style == AppVisualStyle.GLASSMORPHISM -> preset.glassSurface.copy(alpha = if (tokens.isDark) 0.62f else 0.72f)
            else -> preset.glassSurface
        },
        border = BorderStroke(
            width = if (isNeo) tokens.elevation.borderWidth else 1.dp,
            color = when {
                isNeo -> if (isActive) preset.primaryAccent else tokens.colors.border
                isActive -> preset.primaryAccent.copy(alpha = 0.7f)
                else -> preset.glassBorder
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (isActive) preset.primaryAccent else KoriPalette.TextSecondary,
                modifier = Modifier.size(16.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = KoriPalette.TextMuted,
                    maxLines = 1,
                )
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isActive) preset.primaryAccent else KoriPalette.TextPrimary,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = if (isActive) preset.primaryAccent else KoriPalette.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun RemovableFilterPill(
    text: String,
    onClear: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    val tokens = LocalAppDesign.current
    val isNeo = tokens.style == AppVisualStyle.NEOBRUTALISM
    val pillShape = tokens.shapes.pill
    Surface(
        shape = pillShape,
        color = preset.activePillBg,
        border = BorderStroke(
            width = if (isNeo) tokens.elevation.borderWidth else 1.dp,
            color = if (isNeo) tokens.colors.border else preset.primaryAccent.copy(alpha = 0.55f),
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(pillShape)
            .clickable(onClick = onClear),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = preset.primaryAccent,
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Quitar filtro $text",
                tint = preset.primaryAccent,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchZeroStateContent(
    listState: androidx.compose.foundation.lazy.LazyListState,
    history: List<SearchHistoryEntity>,
    providerId: AnimeProviderId,
    activeGlobalEvents: List<com.example.domain.model.GlobalEventAnnouncement> = emptyList(),
    isSignedIn: Boolean = true,
    onEventCtaClick: ((com.example.domain.model.GlobalEventAnnouncement) -> Unit)? = null,
    onRestoreHistory: (SearchHistoryEntity) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onQuickPreset: (AnimeCategory, AnimeStatusFilter, CatalogSortOrder) -> Unit,
    onOpenDirectLink: () -> Unit,
    contentTopPadding: Dp,
    contentBottomPadding: Dp,
) {
    val preset = LocalArcticTheme.current
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("search_zero_state"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentTopPadding + 8.dp,
            bottom = contentBottomPadding + 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (activeGlobalEvents.isNotEmpty()) {
            item(key = "search_global_events") {
                com.example.ui.components.GlobalEventsBannerStrip(
                    events = activeGlobalEvents,
                    maxItems = 1,
                    isSignedIn = isSignedIn,
                    location = com.example.domain.model.EventDisplayLocation.SEARCH,
                    onEventCtaClick = onEventCtaClick,
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Exploración rápida",
                    style = MaterialTheme.typography.titleSmall,
                    color = KoriPalette.TextPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickSearchPresetChip(
                        label = "Populares",
                        icon = Icons.Rounded.LocalFireDepartment,
                        enabled = providerId.catalogFilterCapabilities.supportsSortOrder,
                        onClick = { onQuickPreset(AnimeCategory.ALL, AnimeStatusFilter.ALL, CatalogSortOrder.POPULAR) },
                    )
                    QuickSearchPresetChip(
                        label = "Mejor puntuación",
                        icon = Icons.Rounded.Star,
                        enabled = providerId.catalogFilterCapabilities.supportsSortOrder,
                        onClick = { onQuickPreset(AnimeCategory.ALL, AnimeStatusFilter.ALL, CatalogSortOrder.SCORE) },
                    )
                    QuickSearchPresetChip(
                        label = "Últimos estrenos",
                        icon = Icons.Rounded.AutoAwesome,
                        enabled = providerId.catalogFilterCapabilities.supportsSortOrder,
                        onClick = { onQuickPreset(AnimeCategory.ALL, AnimeStatusFilter.ALL, CatalogSortOrder.LATEST_RELEASES) },
                    )
                    QuickSearchPresetChip(
                        label = "Películas",
                        icon = Icons.Rounded.Movie,
                        enabled = providerId.catalogFilterCapabilities.supportsCategory &&
                            providerId.catalogFilterCapabilities.supportsSortOrder,
                        onClick = { onQuickPreset(AnimeCategory.MOVIE, AnimeStatusFilter.ALL, CatalogSortOrder.POPULAR) },
                    )
                    QuickSearchPresetChip(
                        label = "En emisión",
                        icon = Icons.Rounded.RadioButtonChecked,
                        enabled = providerId.catalogFilterCapabilities.supportsStatus &&
                            providerId.catalogFilterCapabilities.supportsSortOrder,
                        onClick = { onQuickPreset(AnimeCategory.ALL, AnimeStatusFilter.ONGOING, CatalogSortOrder.POPULAR) },
                    )
                    QuickSearchPresetChip(
                        label = "Enlace HTTPS",
                        icon = Icons.Rounded.Link,
                        enabled = true,
                        onClick = onOpenDirectLink,
                    )
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = preset.primaryAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Búsquedas recientes",
                            style = MaterialTheme.typography.titleSmall,
                            color = KoriPalette.TextPrimary,
                        )
                    }
                    TextButton(
                        onClick = onClearHistory,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Limpiar",
                            style = MaterialTheme.typography.labelMedium,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                }
            }

            items(history, key = { it.queryKey }) { entry ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    onClick = { onRestoreHistory(entry) },
                    contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = KoriPalette.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = entry.queryText.ifBlank { entry.filterSummary.ifBlank { "Búsqueda" } },
                                style = MaterialTheme.typography.titleSmall,
                                color = KoriPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (entry.queryText.isNotBlank() && entry.filterSummary.isNotBlank()) {
                                Text(
                                    text = entry.filterSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = preset.primaryAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteHistory(entry.queryKey) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Eliminar búsqueda",
                                tint = KoriPalette.TextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSearchPresetChip(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    val tokens = LocalAppDesign.current
    val isNeo = tokens.style == AppVisualStyle.NEOBRUTALISM
    val chipShape = tokens.shapes.chip
    Surface(
        shape = chipShape,
        color = when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> preset.glassSurfaceElevated.copy(alpha = if (tokens.isDark) 0.72f else 0.80f)
            else -> preset.glassSurfaceElevated
        },
        border = BorderStroke(
            width = if (isNeo) tokens.elevation.borderWidth else 1.dp,
            color = if (isNeo) tokens.colors.border else preset.glassBorder,
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(chipShape)
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = preset.primaryAccent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = KoriPalette.TextPrimary,
            )
        }
    }
}

@Composable
private fun SearchResultsGrid(
    state: SearchUiState,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    savedBySlug: Map<String, com.example.data.local.SavedAnimeEntity>,
    contentTopPadding: Dp,
    contentBottomPadding: Dp,
    onRefresh: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenLink: () -> Unit,
    onOpenAnime: (AnimeSummary) -> Unit,
    onLoadNextPage: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = if (state.compactGrid) 128.dp else 148.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("search_results_grid"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentTopPadding + 8.dp,
            bottom = contentBottomPadding + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val summaryTitle = when {
                        state.filter.query.isNotBlank() -> "Resultados para \"${state.filter.query.trim()}\""
                        state.filter.sortOrder != CatalogSortOrder.DEFAULT -> state.filter.sortOrder.label
                        state.filter.category != AnimeCategory.ALL -> state.filter.category.label
                        state.filter.genre != AnimeGenreFilter.ALL -> state.filter.genre.label
                        else -> "Catálogo filtrado"
                    }
                    Text(
                        text = summaryTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = KoriPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.results.isNotEmpty()) {
                        Text(
                            text = "${state.results.size} de ${state.pagination.totalRecords} títulos • Pág. ${state.pagination.currentPage}/${state.pagination.totalPages}",
                            style = MaterialTheme.typography.labelMedium,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("search_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Recargar búsqueda",
                        tint = KoriPalette.TextSecondary,
                    )
                }
            }
        }

        if (state.isLoading && state.results.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(28.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(color = preset.primaryAccent)
                        Text(
                            text = "Consultando catálogo…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else if (state.errorMessage != null && state.results.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CatalogFallbackHeroCard(
                    title = "No se pudo consultar el catálogo",
                    description = state.errorMessage,
                    isError = true,
                    onPrimaryClick = onRefresh,
                    onSearchClick = onClearFilters,
                    onLinkClick = onOpenLink,
                )
            }
        } else if (!state.isLoading && state.results.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(24.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Sin resultados para esta combinación",
                            style = MaterialTheme.typography.titleMedium,
                            color = KoriPalette.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Prueba quitando el año o cambiando los filtros activos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onClearFilters,
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = preset.primaryAccent,
                                contentColor = preset.onPrimaryAccent,
                            ),
                        ) {
                            Text("Limpiar filtros", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            items(state.results, key = { "search_${it.sourceKey}" }) { anime ->
                MinimalPosterCard(
                    anime = anime,
                    watchStatus = savedBySlug[anime.sourceKey]?.let { WatchStatus.fromName(it.watchStatus) },
                    onClick = { onOpenAnime(anime) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (state.pagination.currentPage < state.pagination.totalPages) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isLoadingMore) {
                            CircularProgressIndicator(
                                color = preset.primaryAccent,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            OutlinedButton(
                                onClick = onLoadNextPage,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("search_load_more"),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, preset.primaryAccent.copy(alpha = 0.6f)),
                            ) {
                                Text(
                                    text = "Cargar página ${state.pagination.currentPage + 1}",
                                    color = preset.primaryAccent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
