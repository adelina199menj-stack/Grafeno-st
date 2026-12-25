package com.example.ui.screens.collection

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.domain.model.WatchStatus
import com.example.ui.screens.home.AsyncPosterImage
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CollectionScreen(
    viewModel: CollectionViewModel,
    onOpenAnime: (String) -> Unit,
    onPlayEpisode: (slug: String, episodeNumber: Int, animeTitle: String, posterUrl: String, categoryId: Int) -> Unit,
    onExploreSearch: () -> Unit,
    onExploreHome: () -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier,
    contentStartPadding: Dp = 0.dp,
    scrollToTopSignal: Int = 0,
    activeGlobalEvents: List<com.example.domain.model.GlobalEventAnnouncement> = emptyList(),
    isSignedIn: Boolean = true,
    onEventCtaClick: ((com.example.domain.model.GlobalEventAnnouncement) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    val savedListState = rememberLazyListState()
    val historyListState = rememberLazyListState()

    androidx.compose.runtime.LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            if (state.activeSection == CollectionSection.SAVED) {
                savedListState.animateScrollToItem(0)
            } else {
                historyListState.animateScrollToItem(0)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = contentStartPadding),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = design.spacing.screenVertical),
        ) {
        // Header + Compact Segmented Switch (Guardados / Historial)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = design.spacing.screenHorizontal),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Mi Lista",
                style = MaterialTheme.typography.headlineSmall,
                color = KoriPalette.TextPrimary,
                fontWeight = FontWeight.Bold,
            )

            GlassCard(
                shape = design.shapes.pill,
                containerColor = preset.glassSurfaceElevated,
                contentPadding = PaddingValues(3.dp),
            ) {
                Row(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CollectionSection.entries.forEach { section ->
                        val selected = state.activeSection == section
                        val count = if (section == CollectionSection.SAVED) state.allSavedCount else state.historyCount
                        val tabColor by animateColorAsState(
                            targetValue = if (selected) preset.primaryAccent else Color.Transparent,
                            animationSpec = design.motion.colorEffectSpec,
                            label = "collection_tab_color",
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(design.shapes.pill)
                                .background(tabColor)
                                .selectable(
                                    selected = selected,
                                    role = Role.Tab,
                                    onClick = { viewModel.selectSection(section) },
                                )
                                .testTag("collection_tab_${section.name.lowercase()}")
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (count > 0) "${section.label} ($count)" else section.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) preset.onPrimaryAccent else KoriPalette.TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Local quick filter bar when there is data in either section
        if (state.allSavedCount > 0 || state.historyCount > 0) {
            OutlinedTextField(
                value = state.localFilterQuery,
                onValueChange = viewModel::updateFilterQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = design.spacing.screenHorizontal, vertical = 10.dp)
                    .testTag("collection_local_filter"),
                placeholder = {
                    Text(
                        text = if (state.activeSection == CollectionSection.SAVED) {
                            "Filtrar en guardados…"
                        } else {
                            "Filtrar en historial…"
                        },
                        color = KoriPalette.TextSecondary,
                    )
                },
                singleLine = true,
                shape = design.shapes.input,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = preset.primaryAccent,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailingIcon = {
                    if (state.localFilterQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateFilterQuery("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Limpiar filtro",
                                tint = KoriPalette.TextSecondary,
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = preset.primaryAccent,
                    unfocusedBorderColor = preset.glassBorder,
                    focusedContainerColor = preset.glassSurfaceElevated.copy(alpha = 0.85f),
                    unfocusedContainerColor = preset.glassSurfaceElevated.copy(alpha = 0.85f),
                    focusedTextColor = KoriPalette.TextPrimary,
                    unfocusedTextColor = KoriPalette.TextPrimary,
                ),
            )
        } else {
            Spacer(Modifier.height(10.dp))
        }

        if (activeGlobalEvents.isNotEmpty()) {
            com.example.ui.components.GlobalEventsBannerStrip(
                events = activeGlobalEvents,
                maxItems = 1,
                isSignedIn = isSignedIn,
                location = com.example.domain.model.EventDisplayLocation.COLLECTION,
                onEventCtaClick = onEventCtaClick,
                modifier = Modifier.padding(horizontal = design.spacing.screenHorizontal, vertical = 6.dp),
            )
        }

        AnimatedContent(
            targetState = state.activeSection,
            transitionSpec = {
                if (design.motion.reducedMotion) {
                    androidx.compose.animation.EnterTransition.None togetherWith
                        androidx.compose.animation.ExitTransition.None
                } else {
                    fadeIn(design.motion.fadeEffectSpec) togetherWith
                        fadeOut(design.motion.fadeEffectSpec)
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "collection_section_content",
        ) { section ->
            when (section) {
                CollectionSection.SAVED -> SavedSectionContent(
                    state = state,
                    onSelectStatusFilter = viewModel::selectStatusFilter,
                    onSelectSort = viewModel::selectSort,
                    onUpdateStatus = viewModel::updateSavedStatus,
                    onRemoveSaved = viewModel::removeSaved,
                    onOpenAnime = onOpenAnime,
                    onQuickPlay = { item ->
                        val nextEp = (item.lastWatchedEpisode + 1).coerceAtLeast(1)
                        onPlayEpisode(
                            item.slug,
                            nextEp,
                            item.title,
                            item.posterUrl,
                            item.categoryId,
                        )
                    },
                    onClearLocalFilter = {
                        viewModel.updateFilterQuery("")
                        viewModel.selectStatusFilter(null)
                    },
                    onExploreSearch = onExploreSearch,
                    onExploreHome = onExploreHome,
                    contentBottomPadding = contentBottomPadding,
                    listState = savedListState,
                )

                CollectionSection.HISTORY -> HistorySectionContent(
                    state = state,
                    onResumeEntry = { entry ->
                        val targetEp = if (entry.completed) entry.episodeNumber + 1 else entry.episodeNumber
                        onPlayEpisode(
                            entry.slug,
                            targetEp,
                            entry.animeTitle,
                            entry.posterUrl,
                            entry.categoryId,
                        )
                    },
                    onOpenAnime = onOpenAnime,
                    onDeleteEntry = viewModel::deleteHistoryEntry,
                    onRequestClearAll = { showClearHistoryDialog = true },
                    onExploreSearch = onExploreSearch,
                    onExploreHome = onExploreHome,
                    contentBottomPadding = contentBottomPadding,
                    listState = historyListState,
                )
            }
        }
    }
    }

    if (showClearHistoryDialog) {
        val design = com.example.ui.theme.LocalAppDesign.current
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = {
                Text("Limpiar historial", color = KoriPalette.TextPrimary)
            },
            text = {
                Text(
                    text = "Se eliminará todo el progreso de episodios vistos guardado en este dispositivo.",
                    color = KoriPalette.TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryDialog = false
                        viewModel.clearAllHistory()
                    },
                    shape = design.shapes.button,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KoriPalette.ErrorRed,
                        contentColor = KoriPalette.OnError,
                    ),
                ) {
                    Text("Eliminar todo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Cancelar", color = KoriPalette.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SavedSectionContent(
    state: CollectionUiState,
    onSelectStatusFilter: (WatchStatus?) -> Unit,
    onSelectSort: (CollectionSort) -> Unit,
    onUpdateStatus: (String, WatchStatus) -> Unit,
    onRemoveSaved: (String) -> Unit,
    onOpenAnime: (String) -> Unit,
    onQuickPlay: (SavedAnimeEntity) -> Unit,
    onClearLocalFilter: () -> Unit,
    onExploreSearch: () -> Unit,
    onExploreHome: () -> Unit,
    contentBottomPadding: Dp,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (state.allSavedCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = design.spacing.screenHorizontal, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusFilterPill(
                        label = "Todos (${state.allSavedCount})",
                        selected = state.selectedStatusFilter == null,
                        onClick = { onSelectStatusFilter(null) },
                        tag = "saved_filter_all",
                    )
                    StatusFilterPill(
                        label = "${WatchStatus.WATCHING.label} (${state.watchingCount})",
                        selected = state.selectedStatusFilter == WatchStatus.WATCHING,
                        onClick = { onSelectStatusFilter(WatchStatus.WATCHING) },
                        tag = "saved_filter_watching",
                    )
                    StatusFilterPill(
                        label = "${WatchStatus.PLAN_TO_WATCH.label} (${state.planCount})",
                        selected = state.selectedStatusFilter == WatchStatus.PLAN_TO_WATCH,
                        onClick = { onSelectStatusFilter(WatchStatus.PLAN_TO_WATCH) },
                        tag = "saved_filter_plan",
                    )
                    StatusFilterPill(
                        label = "${WatchStatus.COMPLETED.label} (${state.completedCount})",
                        selected = state.selectedStatusFilter == WatchStatus.COMPLETED,
                        onClick = { onSelectStatusFilter(WatchStatus.COMPLETED) },
                        tag = "saved_filter_completed",
                    )
                }

                val design = com.example.ui.theme.LocalAppDesign.current
                Box {
                    Surface(
                        shape = design.shapes.chip,
                        color = preset.glassSurfaceElevated,
                        border = BorderStroke(design.elevation.borderWidth, preset.glassBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(design.shapes.chip)
                            .clickable(role = Role.Button) { sortMenuExpanded = true }
                            .testTag("collection_sort_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = "Ordenar lista",
                                tint = preset.primaryAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = state.sortBy.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextPrimary,
                                maxLines = 1,
                            )
                        }
                    }

                    com.example.ui.theme.StyledDropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        CollectionSort.entries.forEach { sortOption ->
                            DropdownMenuItem(
                                text = { Text(sortOption.label, color = KoriPalette.TextPrimary) },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSelectSort(sortOption)
                                },
                            )
                        }
                    }
                }
            }
        }

        if (state.allSavedCount == 0) {
            CollectionEmptyState(
                icon = Icons.Rounded.BookmarkBorder,
                title = "Tu lista está vacía",
                subtitle = "Guarda animes desde Inicio o Buscador para organizar lo que estás viendo, pendiente o completado.",
                primaryLabel = "Ir a Buscador",
                secondaryLabel = "Ver Inicio",
                onPrimaryClick = onExploreSearch,
                onSecondaryClick = onExploreHome,
                bottomPadding = contentBottomPadding,
            )
        } else if (state.savedItems.isEmpty()) {
            CollectionEmptyState(
                icon = Icons.Rounded.Search,
                title = "Sin coincidencias",
                subtitle = "No hay títulos guardados que coincidan con el filtro actual.",
                primaryLabel = "Mostrar todos",
                secondaryLabel = "Buscar en catálogo",
                onPrimaryClick = onClearLocalFilter,
                onSecondaryClick = onExploreSearch,
                bottomPadding = contentBottomPadding,
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("collection_saved_list"),
                contentPadding = PaddingValues(
                    start = design.spacing.screenHorizontal,
                    end = design.spacing.screenHorizontal,
                    top = 8.dp,
                    bottom = contentBottomPadding + 20.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.savedItems, key = { "saved_${it.slug}" }) { item ->
                    SavedAnimeRowCard(
                        item = item,
                        onOpen = { onOpenAnime(item.slug) },
                        onPlay = { onQuickPlay(item) },
                        onUpdateStatus = { newStatus -> onUpdateStatus(item.slug, newStatus) },
                        onRemove = { onRemoveSaved(item.slug) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedAnimeRowCard(
    item: SavedAnimeEntity,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onUpdateStatus: (WatchStatus) -> Unit,
    onRemove: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    val currentStatus = WatchStatus.fromName(item.watchStatus)
    val statusColor = when (currentStatus) {
        WatchStatus.WATCHING -> preset.primaryAccent
        WatchStatus.PLAN_TO_WATCH -> KoriPalette.BadgeAmber
        WatchStatus.COMPLETED -> KoriPalette.BadgeEmerald
    }
    val progress = if (item.episodesCount > 0) {
        (item.lastWatchedEpisode.toFloat() / item.episodesCount.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progress ?: 0f,
        animationSpec = design.motion.indicatorLeadSpec,
        label = "saved_episode_progress",
    )
    var menuExpanded by remember { mutableStateOf(false) }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_row_${item.slug}"),
        shape = design.shapes.cardCompact,
        onClick = onOpen,
        contentPadding = PaddingValues(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(design.spacing.cardGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier
                    .width(68.dp)
                    .aspectRatio(0.70f),
                shape = design.shapes.badge,
                color = preset.glassSurfaceElevated,
            ) {
                AsyncPosterImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    fallbackTitle = item.title,
                    fallbackCategory = item.categoryName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = KoriPalette.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = design.shapes.badge,
                        color = statusColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = currentStatus.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }

                    Text(
                        text = item.categoryName,
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextSecondary,
                        maxLines = 1,
                    )

                    if (item.score != null && item.score > 0.0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = KoriPalette.BadgeAmber,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = String.format("%.1f", item.score),
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextPrimary,
                            )
                        }
                    }
                }

                val progressText = when {
                    progress != null -> "Ep. ${item.lastWatchedEpisode} / ${item.episodesCount}"
                    item.lastWatchedEpisode > 0 -> "Visto hasta Ep. ${item.lastWatchedEpisode}"
                    else -> "Sin episodios vistos aún"
                }
                Text(
                    text = progressText,
                    style = MaterialTheme.typography.labelSmall,
                    color = KoriPalette.TextSecondary,
                )

                if (progress != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(KoriPalette.DividerSubtle)
                            .semantics {
                                progressBarRangeInfo = ProgressBarRangeInfo(animatedProgress, 0f..1f)
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(statusColor),
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = preset.activePillBg,
                    border = BorderStroke(1.dp, preset.primaryAccent.copy(alpha = 0.45f)),
                ) {
                    IconButton(
                        onClick = onPlay,
                        modifier = Modifier.testTag("saved_play_${item.slug}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Reproducir ${item.title}",
                            tint = preset.primaryAccent,
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("saved_menu_${item.slug}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Cambiar estado de ${item.title}",
                            tint = KoriPalette.TextSecondary,
                        )
                    }

                    com.example.ui.theme.StyledDropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        WatchStatus.entries.forEach { st ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (st == currentStatus) "✓ ${st.label}" else st.label,
                                        color = KoriPalette.TextPrimary,
                                        fontWeight = if (st == currentStatus) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onUpdateStatus(st)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Quitar de Mi Lista", color = KoriPalette.ErrorRed) },
                            onClick = {
                                menuExpanded = false
                                onRemove()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistorySectionContent(
    state: CollectionUiState,
    onResumeEntry: (WatchHistoryEntity) -> Unit,
    onOpenAnime: (String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onRequestClearAll: () -> Unit,
    onExploreSearch: () -> Unit,
    onExploreHome: () -> Unit,
    contentBottomPadding: Dp,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    val visibleHistoryCount = state.historyGroups.sumOf { it.entries.size }

    if (state.historyCount == 0) {
        CollectionEmptyState(
            icon = Icons.Rounded.History,
            title = "Sin episodios vistos todavía",
            subtitle = "Tu progreso de reproducción se guardará aquí automáticamente para continuar justo donde quedaste.",
            primaryLabel = "Ir a Inicio",
            secondaryLabel = "Abrir Buscador",
            onPrimaryClick = onExploreHome,
            onSecondaryClick = onExploreSearch,
            bottomPadding = contentBottomPadding,
        )
    } else if (state.historyGroups.isEmpty()) {
        CollectionEmptyState(
            icon = Icons.Rounded.Search,
            title = "Sin resultados en historial",
            subtitle = "Ningún episodio coincide con tu filtro actual.",
            primaryLabel = "Explorar Buscador",
            secondaryLabel = "Ir a Inicio",
            onPrimaryClick = onExploreSearch,
            onSecondaryClick = onExploreHome,
            bottomPadding = contentBottomPadding,
        )
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("collection_history_list"),
            contentPadding = PaddingValues(
                start = design.spacing.screenHorizontal,
                end = design.spacing.screenHorizontal,
                top = 4.dp,
                bottom = contentBottomPadding + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (state.localFilterQuery.isBlank()) {
                            "$visibleHistoryCount episodios registrados"
                        } else {
                            "$visibleHistoryCount resultados"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = KoriPalette.TextSecondary,
                    )
                    TextButton(
                        onClick = onRequestClearAll,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("history_clear_all_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = KoriPalette.ErrorRed,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Vaciar",
                            style = MaterialTheme.typography.labelMedium,
                            color = KoriPalette.ErrorRed,
                        )
                    }
                }
            }

            state.historyGroups.forEach { group ->
                item(key = "header_${group.bucket.name}") {
                    Text(
                        text = group.bucket.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = preset.primaryAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                items(group.entries, key = { "history_${it.key}" }) { entry ->
                    HistoryRowCard(
                        entry = entry,
                        onResume = { onResumeEntry(entry) },
                        onOpenDetail = { onOpenAnime(entry.slug) },
                        onDelete = { onDeleteEntry(entry.key) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryRowCard(
    entry: WatchHistoryEntity,
    onResume: () -> Unit,
    onOpenDetail: () -> Unit,
    onDelete: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    val timeLabel = remember(entry.watchedAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(entry.watchedAt))
    }
    val progress = if (entry.completed) {
        1f
    } else if (entry.durationMs > 0L) {
        (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progress ?: 0f,
        animationSpec = design.motion.indicatorLeadSpec,
        label = "history_episode_progress",
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_row_${entry.key}"),
        shape = design.shapes.cardCompact,
        onClick = onResume,
        contentPadding = PaddingValues(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(design.spacing.cardGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(84.dp)
                    .aspectRatio(16f / 10f)
                    .clip(design.shapes.badge)
                    .clickable(onClick = onOpenDetail),
            ) {
                AsyncPosterImage(
                    model = entry.posterUrl,
                    contentDescription = entry.animeTitle,
                    fallbackTitle = entry.animeTitle,
                    fallbackCategory = "Ep. ${entry.episodeNumber}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (progress != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .semantics {
                                progressBarRangeInfo = ProgressBarRangeInfo(animatedProgress, 0f..1f)
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .height(3.dp)
                                .background(if (entry.completed) KoriPalette.BadgeEmerald else preset.primaryAccent),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = entry.animeTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = KoriPalette.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Ep. ${entry.episodeNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = preset.primaryAccent,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "• $timeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextMuted,
                    )
                    if (entry.completed) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Completado",
                            tint = KoriPalette.BadgeEmerald,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                val statusSubtitle = if (entry.completed) {
                    "Completado • Toca para ver Ep. ${entry.episodeNumber + 1}"
                } else {
                    val remainingMin = ((entry.durationMs - entry.positionMs).coerceAtLeast(0L) / 60_000L).toInt()
                    if (entry.durationMs > 0L && remainingMin > 0) {
                        "Quedan ${remainingMin} min"
                    } else {
                        "En progreso"
                    }
                }
                Text(
                    text = statusSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = KoriPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("history_delete_${entry.key}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Eliminar del historial",
                    tint = KoriPalette.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    val chipColor by animateColorAsState(
        targetValue = if (selected) preset.primaryAccent else preset.glassSurfaceElevated,
        animationSpec = design.motion.colorEffectSpec,
        label = "collection_filter_color",
    )
    Surface(
        shape = design.shapes.chip,
        color = chipColor,
        border = BorderStroke(
            1.dp,
            if (selected) preset.primaryAccent else preset.glassBorder,
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(design.shapes.chip)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .testTag(tag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) preset.onPrimaryAccent else KoriPalette.TextPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CollectionEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    primaryLabel: String,
    secondaryLabel: String,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    bottomPadding: Dp,
) {
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(bottom = bottomPadding + 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = design.shapes.panel,
            contentPadding = PaddingValues(24.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(preset.primaryAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = preset.primaryAccent,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = KoriPalette.TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onPrimaryClick,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = design.shapes.button,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = preset.primaryAccent,
                            contentColor = preset.onPrimaryAccent,
                        ),
                    ) {
                        Text(primaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onSecondaryClick,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = design.shapes.button,
                        border = BorderStroke(1.dp, preset.glassBorder),
                    ) {
                        Text(
                            text = secondaryLabel,
                            color = KoriPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
