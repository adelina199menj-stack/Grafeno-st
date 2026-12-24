package com.example.modo_dex.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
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
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeSummary
import com.example.modo_dex.core.DexPlaybackLauncher
import com.example.modo_dex.focus.dexFocusable
import com.example.modo_dex.performance.DexMediaBudget
import com.example.modo_dex.performance.LocalDexBudget
import com.example.modo_dex.performance.dexGlassSurfaceColor
import com.example.modo_dex.platform.DexWindowMetrics
import com.example.modo_dex.ui.components.DexActionButton
import com.example.modo_dex.ui.components.DexFilterPill
import com.example.modo_dex.ui.components.DexPosterCard
import com.example.modo_dex.ui.components.DexSectionHeader
import com.example.ui.screens.home.HomeDisplayMode
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.home.LaneLoadStatus
import com.example.ui.theme.LocalAppDesign

private val HomeQuickCategories = listOf(
    AnimeCategory.ALL,
    AnimeCategory.TV_ANIME,
    AnimeCategory.MOVIE,
    AnimeCategory.OVA,
)

/**
 * TV & DeX optimized Home screen reusing [HomeViewModel].
 * Fixes stretched hero posters/buttons seen in landscape TVs by composing a 16:9
 * atmospheric backdrop with an unstretched 2:3 poster card, wrap-content pills,
 * arrow controls (replacing swipe-only pager), and direct-to-player primary action.
 */
@Composable
fun DexHomeScreen(
    viewModel: HomeViewModel,
    launcher: DexPlaybackLauncher,
    metrics: DexWindowMetrics,
    enableHover: Boolean,
    entryFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val savedBySlug by viewModel.savedStatusBySlug.collectAsStateWithLifecycle()
    val tokens = LocalAppDesign.current
    val listState = rememberLazyListState()

    var heroIndex by remember(state.heroItems.size) { mutableIntStateOf(0) }
    val safeHeroIndex = if (state.heroItems.isEmpty()) 0 else heroIndex.coerceIn(0, state.heroItems.lastIndex)
    val activeHero = state.heroItems.getOrNull(safeHeroIndex)
    val gridRows = remember(state.gridItems, metrics.gridColumns) {
        state.gridItems.chunked(metrics.gridColumns)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("dex_home_screen"),
        verticalArrangement = Arrangement.spacedBy(metrics.sectionSpacing),
        contentPadding = PaddingValues(bottom = 36.dp),
    ) {
        // Compact wrapped category pills (never stretched across 16:9)
        item(key = "dex_home_categories", contentType = "categories") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = PaddingValues(end = 16.dp),
            ) {
                items(
                    items = HomeQuickCategories,
                    key = { "cat_${it.name}" },
                ) { category ->
                    DexFilterPill(
                        label = category.shortFilterLabel,
                        selected = state.selectedCategory == category && state.displayMode != HomeDisplayMode.CAROUSELS ||
                            (category == AnimeCategory.ALL && state.displayMode == HomeDisplayMode.CAROUSELS),
                        enableHover = enableHover,
                        testTag = "dex_home_cat_${category.name.lowercase()}",
                        onClick = {
                            if (category == AnimeCategory.ALL) {
                                viewModel.resetToDiscovery()
                            } else {
                                viewModel.selectCategory(category)
                            }
                        },
                    )
                }

                item(key = "cat_refresh") {
                    DexFilterPill(
                        label = "Actualizar",
                        selected = false,
                        icon = Icons.Rounded.Refresh,
                        enableHover = enableHover,
                        testTag = "dex_home_refresh",
                        onClick = { viewModel.refresh() },
                    )
                }
            }
        }

        if (state.displayMode == HomeDisplayMode.CAROUSELS) {
            // Fixed 16:9 hero banner with unstretched poster and arrow controls
            item(key = "dex_home_hero", contentType = "hero") {
                if (state.isHeroLoading && activeHero == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(metrics.heroHeight)
                            .clip(tokens.shapes.card)
                            .background(dexGlassSurfaceColor(tokens)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = tokens.colors.primaryAccent)
                    }
                } else if (activeHero != null) {
                    DexHeroBanner(
                        anime = activeHero,
                        heroIndex = safeHeroIndex,
                        heroCount = state.heroItems.size,
                        heroHeight = metrics.heroHeight,
                        showSynopsis = metrics.showHeroSynopsis,
                        showPoster = metrics.showHeroPoster,
                        isCompact = metrics.isCompactHeight,
                        enableHover = enableHover,
                        playFocusRequester = entryFocusRequester,
                        onPlay = {
                            launcher.playDirect(
                                slug = activeHero.slug,
                                episodeNumber = 1,
                                title = activeHero.title,
                                posterUrl = activeHero.posterUrl,
                                categoryId = activeHero.categoryId,
                            )
                        },
                        onOpenDetail = { launcher.openDetail(activeHero.slug) },
                        onPrevHero = {
                            if (state.heroItems.isNotEmpty()) {
                                heroIndex = if (safeHeroIndex == 0) state.heroItems.lastIndex else safeHeroIndex - 1
                            }
                        },
                        onNextHero = {
                            if (state.heroItems.isNotEmpty()) {
                                heroIndex = (safeHeroIndex + 1) % state.heroItems.size
                            }
                        },
                    )
                }
            }

            // Continue Watching lane
            if (continueWatching.isNotEmpty()) {
                item(key = "dex_home_continue", contentType = "lane") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        DexSectionHeader(
                            title = "Continuar viendo",
                            subtitle = "Reanuda directamente donde lo dejaste",
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(metrics.cardSpacing),
                            contentPadding = PaddingValues(end = 16.dp),
                        ) {
                            items(
                                items = continueWatching,
                                key = { "cw_${it.slug}_${it.targetEpisodeNumber}" },
                                contentType = { "poster_card" },
                            ) { item ->
                                DexPosterCard(
                                    title = item.animeTitle,
                                    subtitle = item.subtitle,
                                    badgeText = "Ep. ${item.targetEpisodeNumber}",
                                    posterUrl = item.posterUrl,
                                    progressFraction = item.progressFraction,
                                    showPlayOnFocus = true,
                                    enableHover = enableHover,
                                    testTag = "dex_cw_${item.slug}",
                                    onClick = {
                                        launcher.playDirect(
                                            slug = item.slug,
                                            episodeNumber = item.targetEpisodeNumber,
                                            title = item.animeTitle,
                                            posterUrl = item.posterUrl,
                                            categoryId = item.categoryId,
                                        )
                                    },
                                    modifier = Modifier.width(metrics.posterCardWidth),
                                )
                            }
                        }
                    }
                }
            }

            // Discovery catalog lanes
            state.lanes.forEach { lane ->
                if (lane.status == LaneLoadStatus.READY && lane.items.isNotEmpty()) {
                    item(key = "dex_lane_${lane.id.name}", contentType = "lane") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            DexSectionHeader(
                                title = lane.id.title,
                                subtitle = lane.id.subtitle,
                                trailing = {
                                    DexFilterPill(
                                        label = "Ver todo",
                                        selected = false,
                                        enableHover = enableHover,
                                        testTag = "dex_lane_more_${lane.id.name.lowercase()}",
                                        onClick = { viewModel.openLaneAsGrid(lane.id) },
                                    )
                                },
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(metrics.cardSpacing),
                                contentPadding = PaddingValues(end = 16.dp),
                            ) {
                                itemsIndexed(
                                    items = lane.items,
                                    key = { _, item -> "${lane.id.name}_${item.slug}" },
                                    contentType = { _, _ -> "poster_card" },
                                ) { _, anime ->
                                    DexPosterCard(
                                        title = anime.title,
                                        subtitle = anime.categoryName,
                                        badgeText = if (savedBySlug.containsKey(anime.slug)) "En lista" else null,
                                        score = anime.score,
                                        posterUrl = anime.posterUrl,
                                        enableHover = enableHover,
                                        testTag = "dex_card_${lane.id.name.lowercase()}_${anime.slug}",
                                        onClick = {
                                            launcher.openDetail(anime.slug)
                                        },
                                        modifier = Modifier.width(metrics.posterCardWidth),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Filtered catalog view rendered in adaptive rows (avoids nested vertical scroll)
            item(key = "dex_grid_header", contentType = "header") {
                DexSectionHeader(
                    title = state.activeLaneTitle ?: state.selectedCategory.shortFilterLabel,
                    subtitle = "${state.gridItems.size} títulos mostrados",
                    trailing = {
                        DexFilterPill(
                            label = "Volver a Inicio",
                            selected = false,
                            enableHover = enableHover,
                            onClick = { viewModel.resetToDiscovery() },
                        )
                    },
                )
            }

            if (state.isGridLoading && state.gridItems.isEmpty()) {
                item(key = "dex_grid_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = tokens.colors.primaryAccent)
                    }
                }
            } else {
                itemsIndexed(
                    items = gridRows,
                    key = { rowIndex, rowItems -> "grid_row_${rowIndex}_${rowItems.firstOrNull()?.slug.orEmpty()}" },
                    contentType = { _, _ -> "grid_row" },
                ) { rowIndex, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(metrics.cardSpacing),
                    ) {
                        rowItems.forEachIndexed { colIndex, anime ->
                            DexPosterCard(
                                title = anime.title,
                                subtitle = anime.categoryName,
                                score = anime.score,
                                posterUrl = anime.posterUrl,
                                enableHover = enableHover,
                                onClick = {
                                    launcher.openDetail(anime.slug)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (rowIndex == 0 && colIndex == 0) {
                                            Modifier.focusRequester(entryFocusRequester)
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )
                        }
                        repeat(metrics.gridColumns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                if (state.gridPagination.currentPage < state.gridPagination.totalPages) {
                    item(key = "dex_grid_load_more") {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            DexActionButton(
                                label = if (state.isGridLoadingMore) "Cargando…" else "Cargar más",
                                enabled = !state.isGridLoadingMore,
                                enableHover = enableHover,
                                onClick = { viewModel.loadNextPage() },
                                testTag = "dex_home_load_more",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DexHeroBanner(
    anime: AnimeSummary,
    heroIndex: Int,
    heroCount: Int,
    heroHeight: androidx.compose.ui.unit.Dp,
    showSynopsis: Boolean,
    showPoster: Boolean,
    isCompact: Boolean,
    enableHover: Boolean,
    playFocusRequester: FocusRequester,
    onPlay: () -> Unit,
    onOpenDetail: () -> Unit,
    onPrevHero: () -> Unit,
    onNextHero: () -> Unit,
) {
    val tokens = LocalAppDesign.current
    val budget = LocalDexBudget.current
    val context = LocalContext.current

    val backdropRequest = remember(anime.posterUrl, budget.coilAllowRgb565) {
        DexMediaBudget.buildImageRequest(
            context = context,
            url = anime.posterUrl,
            targetWidthPx = 480,
            targetHeightPx = 270,
            budget = budget,
        )
    }
    val posterRequest = remember(anime.posterUrl, budget.coilAllowRgb565) {
        DexMediaBudget.buildImageRequest(
            context = context,
            url = anime.posterUrl,
            targetWidthPx = 360,
            targetHeightPx = 540,
            budget = budget,
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight),
        shape = tokens.shapes.card,
        color = dexGlassSurfaceColor(tokens, elevated = false),
        border = BorderStroke(1.dp, tokens.colors.border),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Soft atmospheric backdrop (never stretches crisp subject text/faces)
            AsyncImage(
                model = backdropRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.28f),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                tokens.colors.bgTop.copy(alpha = 0.96f),
                                tokens.colors.bgMid.copy(alpha = 0.84f),
                                tokens.colors.bgBottom.copy(alpha = 0.55f),
                            ),
                        ),
                    ),
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isCompact) 18.dp else 28.dp,
                        vertical = if (isCompact) 14.dp else 22.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 16.dp else 28.dp),
            ) {
                // Left column: Title, compact metadata, synopsis, wrapped buttons
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = tokens.colors.primaryAccent.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, tokens.colors.primaryAccent.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = anime.categoryName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.colors.primaryAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        if (anime.score != null && anime.score > 0.0) {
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
                                    text = String.format("%.1f", anime.score),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = tokens.colors.textPrimary,
                                )
                            }
                        }
                        anime.year?.let { year ->
                            Text(
                                text = year.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = tokens.colors.textSecondary,
                            )
                        }
                    }

                    Text(
                        text = anime.title,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isCompact) 21.sp else 28.sp,
                            lineHeight = if (isCompact) 25.sp else 34.sp,
                        ),
                        color = tokens.colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (showSynopsis && anime.synopsis.isNotBlank()) {
                        Text(
                            text = anime.synopsis,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp),
                            color = tokens.colors.textSecondary,
                            maxLines = if (isCompact) 2 else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.height(2.dp))

                    // Wrapped action buttons (never fillMaxWidth / weight(1f)!)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DexActionButton(
                            label = "Reproducir",
                            icon = Icons.Rounded.PlayArrow,
                            primary = true,
                            enableHover = enableHover,
                            testTag = "dex_hero_play_button",
                            onClick = onPlay,
                            modifier = Modifier.focusRequester(playFocusRequester),
                        )
                        DexActionButton(
                            label = "Ficha y episodios",
                            icon = Icons.Rounded.Info,
                            primary = false,
                            enableHover = enableHover,
                            testTag = "dex_hero_detail_button",
                            onClick = onOpenDetail,
                        )

                        if (heroCount > 1) {
                            Spacer(Modifier.width(8.dp))
                            DexHeroArrowButton(
                                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Anterior destacado",
                                enableHover = enableHover,
                                onClick = onPrevHero,
                                testTag = "dex_hero_prev",
                            )
                            Text(
                                text = "${heroIndex + 1}/$heroCount",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = tokens.colors.textSecondary,
                            )
                            DexHeroArrowButton(
                                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Siguiente destacado",
                                enableHover = enableHover,
                                onClick = onNextHero,
                                testTag = "dex_hero_next",
                            )
                        }
                    }
                }

                if (showPoster) {
                    // Right column: sharp unstretched 2:3 vertical poster card
                    Surface(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(2f / 3f),
                        shape = RoundedCornerShape(if (isCompact) 12.dp else 16.dp),
                        color = tokens.colors.surfaceContainerLow,
                        border = BorderStroke(1.dp, tokens.colors.borderStrong.copy(alpha = 0.7f)),
                    ) {
                        AsyncImage(
                            model = posterRequest,
                            contentDescription = anime.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DexHeroArrowButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enableHover: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val tokens = LocalAppDesign.current
    Surface(
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag)
            .dexFocusable(
                shape = CircleShape,
                onClick = onClick,
                enableHover = enableHover,
                focusedScale = 1.06f,
                unfocusedBorderColor = tokens.colors.border,
            ),
        shape = CircleShape,
        color = dexGlassSurfaceColor(tokens, elevated = true),
        contentColor = tokens.colors.textPrimary,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
