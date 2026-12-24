package com.example.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.ui.theme.StyledButton
import com.example.ui.theme.StyledOutlinedButton
import com.example.ui.theme.StyledProgressRing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.network.UrlSecurity
import com.example.domain.model.AnimeCategory
import com.example.domain.model.GlobalEventAnnouncement
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.WatchStatus
import com.example.ui.components.GlobalEventsBannerStrip
import com.example.ui.components.ModularFramedAvatar
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

private val HomeCategories = listOf(
    AnimeCategory.ALL,
    AnimeCategory.TV_ANIME,
    AnimeCategory.MOVIE,
    AnimeCategory.OVA,
)

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenAnime: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onPlayEpisode: (slug: String, episodeNumber: Int, animeTitle: String, posterUrl: String, categoryId: Int) -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier,
    profilePreview: PublicUserProfile? = null,
    activeGlobalEvents: List<GlobalEventAnnouncement> = emptyList(),
    isSignedIn: Boolean = true,
    onEventCtaClick: ((GlobalEventAnnouncement) -> Unit)? = null,
    onOpenProfile: (() -> Unit)? = null,
    contentStartPadding: Dp = 0.dp,
    scrollToTopSignal: Int = 0,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val savedBySlug by viewModel.savedStatusBySlug.collectAsStateWithLifecycle()
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    val density = LocalDensity.current
    var showDirectLinkDialog by remember { mutableStateOf(false) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val heroTopSafePadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 72.dp
    val fallbackTopPadding = heroTopSafePadding + 6.dp
    val measuredTopPadding = if (headerHeightPx > 0) {
        with(density) { headerHeightPx.toDp() }
    } else {
        fallbackTopPadding
    }
    val carouselsListState = rememberLazyListState()
    val filteredGridState = rememberLazyGridState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            if (state.displayMode == HomeDisplayMode.CAROUSELS) {
                carouselsListState.animateScrollToItem(0)
            } else {
                filteredGridState.animateScrollToItem(0)
            }
        }
    }
    val isCarouselsScrolled by remember {
        derivedStateOf {
            state.displayMode == HomeDisplayMode.CAROUSELS &&
                (carouselsListState.firstVisibleItemIndex > 0 || carouselsListState.firstVisibleItemScrollOffset > 140)
        }
    }
    val headerScrimStrength by animateFloatAsState(
        targetValue = if (state.displayMode == HomeDisplayMode.FILTERED_GRID || isCarouselsScrolled) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "home_header_scrim",
    )

    val continueBySlug = remember(continueWatching) {
        continueWatching.associateBy { it.slug }
    }

    BackHandler(enabled = state.displayMode == HomeDisplayMode.FILTERED_GRID) {
        viewModel.resetToDiscovery()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = contentStartPadding),
    ) {
        // Full-bleed edge-to-edge scrolling layer rendered underneath the floating top header & status bar
        AnimatedContent(
            targetState = state.displayMode,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            modifier = Modifier.fillMaxSize(),
            label = "home_display_mode",
        ) { mode ->
            when (mode) {
                HomeDisplayMode.CAROUSELS -> {
                    LazyColumn(
                        state = carouselsListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("home_carousels_feed"),
                        contentPadding = PaddingValues(
                            top = 0.dp,
                            bottom = contentBottomPadding + 20.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(design.spacing.sectionGap),
                    ) {
                        item(key = "hero_spotlight", contentType = "hero") {
                            when {
                                state.isHeroLoading && state.heroItems.isEmpty() -> {
                                    HeroSpotlightSkeleton(topSafePadding = heroTopSafePadding)
                                }
                                state.heroErrorMessage != null && state.heroItems.isEmpty() -> {
                                    Box(
                                        modifier = Modifier.padding(
                                            top = heroTopSafePadding + 8.dp,
                                            start = 16.dp,
                                            end = 16.dp,
                                        ),
                                    ) {
                                        CatalogFallbackHeroCard(
                                            title = "No se pudo conectar con animeav1.com",
                                            description = state.heroErrorMessage
                                                ?: "Verifica tu conexión o abre un enlace directo.",
                                            isError = true,
                                            onPrimaryClick = viewModel::refresh,
                                            onSearchClick = onOpenSearch,
                                            onLinkClick = { showDirectLinkDialog = true },
                                        )
                                    }
                                }
                                else -> {
                                    HeroSpotlightPager(
                                        items = state.heroItems,
                                        savedBySlug = savedBySlug,
                                        continueBySlug = continueBySlug,
                                        onPlayAnime = { anime, cw ->
                                            onPlayEpisode(
                                                anime.slug,
                                                cw?.targetEpisodeNumber ?: 1,
                                                anime.title,
                                                anime.posterUrl,
                                                anime.categoryId,
                                            )
                                        },
                                        onOpenAnime = onOpenAnime,
                                        onToggleSave = viewModel::toggleQuickSave,
                                        topSafePadding = heroTopSafePadding,
                                    )
                                }
                            }
                        }

                        if (activeGlobalEvents.isNotEmpty()) {
                            item(key = "home_global_events", contentType = "events") {
                                GlobalEventsBannerStrip(
                                    events = activeGlobalEvents,
                                    maxItems = 2,
                                    isSignedIn = isSignedIn,
                                    location = com.example.domain.model.EventDisplayLocation.HOME,
                                    onEventCtaClick = onEventCtaClick,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }

                        if (continueWatching.isNotEmpty()) {
                            item(key = "continue_watching_lane", contentType = "continue_watching") {
                                ContinueWatchingCarouselSection(
                                    items = continueWatching,
                                    onResume = { cw ->
                                        onPlayEpisode(
                                            cw.slug,
                                            cw.targetEpisodeNumber,
                                            cw.animeTitle,
                                            cw.posterUrl,
                                            cw.categoryId,
                                        )
                                    },
                                    onOpenAnime = onOpenAnime,
                                )
                            }
                        }

                        items(state.lanes, key = { "lane_${it.id.name}" }, contentType = { "genre_lane" }) { lane ->
                            LaunchedEffect(lane.id) {
                                viewModel.ensureLaneLoaded(lane.id)
                            }
                            GenreCarouselSection(
                                lane = lane,
                                savedBySlug = savedBySlug,
                                onOpenAnime = onOpenAnime,
                                onSeeAll = viewModel::openLaneAsGrid,
                                onRetry = viewModel::retryLane,
                            )
                        }
                    }
                }

                HomeDisplayMode.FILTERED_GRID -> {
                    FilteredCatalogGrid(
                        state = state,
                        gridState = filteredGridState,
                        savedBySlug = savedBySlug,
                        contentTopPadding = measuredTopPadding,
                        contentBottomPadding = contentBottomPadding,
                        onBackToDiscovery = viewModel::resetToDiscovery,
                        onOpenLink = { showDirectLinkDialog = true },
                        onRefresh = viewModel::refresh,
                        onClearFilters = viewModel::resetToDiscovery,
                        onOpenSearch = onOpenSearch,
                        onOpenAnime = onOpenAnime,
                        onLoadNextPage = viewModel::loadNextPage,
                    )
                }
            }
        }

        // Floating Top Header Overlay (transparent/light over hero at top, richer frosted scrim when scrolled)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to preset.bgTop.copy(alpha = 0.56f + (0.36f * headerScrimStrength)),
                            0.68f to preset.bgTop.copy(alpha = 0.22f + (0.38f * headerScrimStrength)),
                            1.0f to Color.Transparent,
                        ),
                    ),
                )
                .onSizeChanged { headerHeightPx = it.height }
                .statusBarsPadding()
                .padding(top = 10.dp, bottom = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCard(
                    modifier = Modifier.weight(1f),
                    shape = design.shapes.pill,
                    containerColor = if (design.style == com.example.ui.theme.AppVisualStyle.NEOBRUTALISM) {
                        design.colors.floatingGlassTint
                    } else {
                        preset.glassSurfaceElevated.copy(alpha = 0.80f)
                    },
                    contentPadding = PaddingValues(4.dp),
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val itemHorizontalPadding = if (maxWidth < 276.dp) 10.dp else 14.dp
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .widthIn(min = maxWidth),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HomeCategories.forEach { category ->
                                val selected = category == state.selectedCategory && !state.isExploreAllGrid
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(design.shapes.chip)
                                        .background(if (selected) preset.primaryAccent else Color.Transparent)
                                        .then(
                                            if (selected && design.style == com.example.ui.theme.AppVisualStyle.NEOBRUTALISM) {
                                                Modifier.border(
                                                    width = 1.5.dp,
                                                    color = design.colors.border,
                                                    shape = design.shapes.chip,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable { viewModel.selectCategory(category) }
                                        .testTag("filter_${category.name.lowercase()}")
                                        .padding(horizontal = itemHorizontalPadding, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = category.shortFilterLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) preset.onPrimaryAccent else KoriPalette.TextSecondary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                if (profilePreview != null && onOpenProfile != null) {
                    val shortcutPlacement = profilePreview.effectiveProfilePlacement
                    ModularFramedAvatar(
                        avatarType = profilePreview.avatarType,
                        avatarValue = profilePreview.avatarValue,
                        username = profilePreview.username,
                        frameConfig = profilePreview.activeFrame,
                        size = 48.dp,
                        frameScale = shortcutPlacement.profileScale,
                        frameOffsetX = shortcutPlacement.profileOffsetX,
                        frameOffsetY = shortcutPlacement.profileOffsetY,
                        frameMediaType = profilePreview.frameMediaType,
                        frameMediaValue = profilePreview.frameMediaValue,
                        onClick = onOpenProfile,
                        contentDescriptionText = "Abrir perfil y comunidad",
                        modifier = Modifier.testTag("home_profile_shortcut"),
                    )
                }
            }
        }

        // Material 3 extended FAB: only rendered when M3 layout is active AND real saved progress exists.
        val firstContinue = continueWatching.firstOrNull()
        if (design.layout.showContinueFab && firstContinue != null && state.displayMode == HomeDisplayMode.CAROUSELS) {
            ExtendedFloatingActionButton(
                onClick = {
                    onPlayEpisode(
                        firstContinue.slug,
                        firstContinue.targetEpisodeNumber,
                        firstContinue.animeTitle,
                        firstContinue.posterUrl,
                        firstContinue.categoryId,
                    )
                },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                    )
                },
                text = {
                    Text(
                        text = "Continuar",
                        fontWeight = FontWeight.Bold,
                    )
                },
                containerColor = design.colors.primaryAccent,
                contentColor = design.colors.onPrimaryAccent,
                shape = design.shapes.cardCompact,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .then(if (contentBottomPadding <= 24.dp) Modifier.navigationBarsPadding() else Modifier)
                    .padding(
                        end = 16.dp,
                        bottom = if (contentBottomPadding > 24.dp) contentBottomPadding + 14.dp else 16.dp,
                    )
                    .testTag("home_continue_fab"),
            )
        }
    }

    if (showDirectLinkDialog) {
        DirectLinkDialog(
            onDismiss = { showDirectLinkDialog = false },
            onNavigateSlug = { slug ->
                showDirectLinkDialog = false
                onOpenAnime(slug)
            },
        )
    }
}

@Composable
private fun FilteredCatalogGrid(
    state: HomeUiState,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    savedBySlug: Map<String, com.example.data.local.SavedAnimeEntity>,
    contentTopPadding: Dp,
    contentBottomPadding: Dp,
    onBackToDiscovery: () -> Unit,
    onOpenLink: () -> Unit,
    onRefresh: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAnime: (String) -> Unit,
    onLoadNextPage: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = if (state.compactGrid) 128.dp else 148.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_catalog_grid"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentTopPadding,
            bottom = contentBottomPadding + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.activeLaneTitle != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBackToDiscovery,
                        modifier = Modifier.testTag("grid_back_to_carousels"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver a carriles",
                            tint = preset.primaryAccent,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.activeLaneTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = KoriPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.gridItems.isNotEmpty()) {
                            Text(
                                text = "${state.gridItems.size} de ${state.gridPagination.totalRecords} títulos • Pág. ${state.gridPagination.currentPage}/${state.gridPagination.totalPages}",
                                style = MaterialTheme.typography.labelMedium,
                                color = KoriPalette.TextSecondary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenLink,
                        modifier = Modifier.testTag("home_link_icon"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "Abrir enlace HTTPS",
                            tint = preset.primaryAccent,
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("home_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Recargar resultados",
                            tint = KoriPalette.TextSecondary,
                        )
                    }
                }
            }
        }

        if (state.isGridLoading && state.gridItems.isEmpty()) {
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
                        StyledProgressRing()
                        Text(
                            text = "Cargando títulos del catálogo…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else if (state.gridErrorMessage != null && state.gridItems.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CatalogFallbackHeroCard(
                    title = "No se pudo cargar la sección",
                    description = state.gridErrorMessage,
                    isError = true,
                    onPrimaryClick = onRefresh,
                    onSearchClick = onOpenSearch,
                    onLinkClick = onOpenLink,
                )
            }
        } else if (!state.isGridLoading && state.gridItems.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CatalogFallbackHeroCard(
                    title = "Sin resultados para estos filtros",
                    description = "Limpia los filtros activos o busca con filtros avanzados en Buscador.",
                    isError = false,
                    onPrimaryClick = onClearFilters,
                    onSearchClick = onOpenSearch,
                    onLinkClick = onOpenLink,
                )
            }
        } else {
            items(state.gridItems, key = { "grid_${it.slug}" }) { anime ->
                MinimalPosterCard(
                    anime = anime,
                    watchStatus = savedBySlug[anime.slug]?.let { WatchStatus.fromName(it.watchStatus) },
                    onClick = { onOpenAnime(anime.slug) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (state.gridPagination.currentPage < state.gridPagination.totalPages) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isGridLoadingMore) {
                            StyledProgressRing(size = 28.dp, strokeWidth = 3.dp)
                        } else {
                            StyledOutlinedButton(
                                onClick = onLoadNextPage,
                                modifier = Modifier.testTag("load_more_button"),
                            ) {
                                Text(
                                    text = "Cargar página ${state.gridPagination.currentPage + 1}",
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

@Composable
fun CatalogFallbackHeroCard(
    title: String,
    description: String,
    isError: Boolean,
    onPrimaryClick: () -> Unit,
    onSearchClick: () -> Unit,
    onLinkClick: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = design.shapes.card,
        contentPadding = PaddingValues(design.spacing.panelPadding + 6.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(design.shapes.badge)
                    .background(
                        if (isError) KoriPalette.BadgeAmber.copy(alpha = 0.16f)
                        else preset.primaryAccent.copy(alpha = 0.16f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isError) Icons.Rounded.WarningAmber else Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = if (isError) KoriPalette.BadgeAmber else KoriPalette.AccentText,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = KoriPalette.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = KoriPalette.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StyledButton(
                    onClick = onPrimaryClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("fallback_retry_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(text = if (isError) "Reintentar" else "Ver todo")
                }
                StyledOutlinedButton(
                    onClick = onSearchClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = KoriPalette.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(text = "Buscar", color = KoriPalette.TextPrimary)
                }
            }
            StyledOutlinedButton(
                onClick = onLinkClick,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = preset.primaryAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(text = "Enlace HTTPS", color = KoriPalette.TextPrimary)
            }
        }
    }
}

@Composable
fun DirectLinkDialog(
    onDismiss: () -> Unit,
    onNavigateSlug: (String) -> Unit,
) {
    val preset = LocalArcticTheme.current
    val design = com.example.ui.theme.LocalAppDesign.current
    var input by remember { mutableStateOf("https://animeav1.com/media/one-piece") }
    var validationError by remember { mutableStateOf<String?>(null) }

    com.example.ui.theme.StyledAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Abrir enlace de animeav1.com",
                color = KoriPalette.TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Introduce una URL HTTPS pública o el slug del anime (ej. one-piece, serial-experiments-lain).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        validationError = null
                    },
                    singleLine = true,
                    isError = validationError != null,
                    shape = design.shapes.input,
                    colors = com.example.ui.theme.styledOutlinedTextFieldColors(),
                )
                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.ErrorRed,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val slug = UrlSecurity.sanitizeSlug(input)
                    if (slug != null) {
                        onNavigateSlug(slug)
                    } else {
                        validationError = "Ingresa un slug válido o URL https:// pública sin rutas internas."
                    }
                },
                shape = design.shapes.button,
                colors = ButtonDefaults.buttonColors(
                    containerColor = preset.primaryAccent,
                    contentColor = preset.onPrimaryAccent,
                ),
            ) {
                Text("Abrir")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = KoriPalette.TextSecondary)
            }
        },
    )
}
