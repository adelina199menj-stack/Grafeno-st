package com.example.ui.screens.detail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.network.UrlSecurity
import com.example.data.local.WatchHistoryEntity
import com.example.domain.model.AnimeDetail
import com.example.domain.model.EpisodeItem
import com.example.domain.model.TelemetryCategory
import com.example.domain.model.WatchStatus
import com.example.ui.screens.home.AsyncPosterImage
import com.example.ui.theme.GlassCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

private const val EPISODE_CHUNK_SIZE = 50

@Composable
fun AnimeDetailScreen(
    viewModel: AnimeDetailViewModel,
    onBack: () -> Unit,
    onPlayEpisode: (AnimeDetail, Int) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedEntry by viewModel.savedEntry.collectAsStateWithLifecycle()
    val progressMap by viewModel.episodeProgressMap.collectAsStateWithLifecycle()
    val preset = LocalArcticTheme.current
    val context = LocalContext.current

    when {
        state.isLoading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                FloatingBackButton(
                    onBack = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp),
                )
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = preset.primaryAccent)
                    Text(
                        text = "Cargando ficha…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoriPalette.TextSecondary,
                    )
                }
            }
        }

        state.errorMessage != null || state.detail == null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(16.dp),
            ) {
                FloatingBackButton(
                    onBack = onBack,
                    modifier = Modifier.align(Alignment.TopStart),
                )
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center),
                    contentPadding = PaddingValues(24.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = state.errorMessage ?: "Anime no disponible",
                            style = MaterialTheme.typography.bodyLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        Button(
                            onClick = { viewModel.loadDetail(bypassCache = true) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = preset.primaryAccent,
                                contentColor = preset.onPrimaryAccent,
                            ),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Reintentar")
                        }
                    }
                }
            }
        }

        else -> {
            val detail = state.detail!!
            val episodeChunks = remember(detail.episodes) {
                detail.episodes.chunked(EPISODE_CHUNK_SIZE)
            }
            val safeChunkIndex = state.selectedRangeIndex.coerceIn(
                0,
                (episodeChunks.size - 1).coerceAtLeast(0),
            )
            val visibleEpisodes = episodeChunks.getOrElse(safeChunkIndex) { emptyList() }
            val (recommendedEp, isContinue) = remember(detail, progressMap) {
                viewModel.computeRecommendedEpisode(detail, progressMap)
            }
            val activeStatus = savedEntry?.let { WatchStatus.fromName(it.watchStatus) }
            val totalEpisodes = detail.episodesCount.coerceAtLeast(detail.episodes.size).coerceAtLeast(1)

            // Real aggregate progress across the anime (completed episodes + active episode ratio)
            val overallProgress = remember(detail, progressMap, totalEpisodes) {
                val sumProgress = detail.episodes.sumOf { ep ->
                    val h = progressMap[ep.number]
                    when {
                        h?.completed == true -> 1.0
                        h != null && h.durationMs > 0L -> (h.positionMs.toDouble() / h.durationMs.toDouble()).coerceIn(0.0, 1.0)
                        else -> 0.0
                    }
                }
                (sumProgress / totalEpisodes.toDouble()).toFloat().coerceIn(0f, 1f)
            }

            val listState = rememberLazyListState()
            val isScrolled by remember {
                derivedStateOf {
                    listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 220
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    // 1. Full-Bleed Hero Banner with Title + 3 Compact Chips
                    item {
                        HeroBannerHeader(detail = detail)
                    }

                // 2. Primary CTA Button ("Continuar" / "Reproducir") + Progress Bar
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onPlayEpisode(detail, recommendedEp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .testTag("detail_play_primary"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = preset.primaryAccent,
                                contentColor = preset.onPrimaryAccent,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isContinue) {
                                    "Continuar • Ep. $recommendedEp"
                                } else {
                                    "Continuar"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        // Thin Progress Bar directly under CTA (exact match to screenshot)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(KoriPalette.DividerSubtle),
                        ) {
                            if (overallProgress > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(overallProgress)
                                        .height(3.dp)
                                        .background(KoriPalette.BadgePurple),
                                )
                            }
                        }
                    }
                }

                // 3. Direct to Synopsis Card (omitting Editar ficha, Autocompletar, Mover a Bóveda Privada)
                item {
                    var expanded by remember { mutableStateOf(false) }
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        onClick = { expanded = !expanded },
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Text(
                            text = detail.synopsis.ifBlank {
                                "Sin sinopsis disponible en la ficha extraída."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.TextSecondary,
                            maxLines = if (expanded) 40 else 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 4. Technical Metadata Card (3 clean monospaced key-value rows)
                item {
                    val categoryLabel = TelemetryCategory.fromCategoryId(detail.categoryId).label
                    val statusText = detail.status?.takeIf { it.isNotBlank() } ?: "Disponible"
                    val scoreSuffix = detail.score?.let { " • ★ ${String.format("%.2f", it)}" }.orEmpty()
                    val genresText = if (detail.genres.isNotEmpty()) {
                        detail.genres.joinToString(", ")
                    } else {
                        "Sin clasificar"
                    }
                    val malSuffix = detail.malId?.let { " • MAL #$it" }.orEmpty()
                    val savedLabel = activeStatus?.let { " • En lista (${it.label})" }.orEmpty()

                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetadataKeyValueLine(
                                label = "Categoría / Estado:",
                                value = "$categoryLabel • $statusText$scoreSuffix",
                            )
                            MetadataKeyValueLine(
                                label = "Géneros:",
                                value = genresText,
                            )
                            MetadataKeyValueLine(
                                label = "Origen y catálogo:",
                                value = "animeav1.com • $totalEpisodes eps$malSuffix$savedLabel",
                            )
                        }
                    }
                }

                // 5. Divider + Episodes Header + Block Range Pills
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        com.example.ui.theme.StyledDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Episodios",
                                style = MaterialTheme.typography.headlineSmall,
                                color = KoriPalette.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${detail.episodes.size} disponibles",
                                style = MaterialTheme.typography.labelMedium,
                                color = KoriPalette.TextSecondary,
                            )
                        }

                        if (episodeChunks.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(episodeChunks) { idx, chunk ->
                                    val first = chunk.first().number
                                    val last = chunk.last().number
                                    val selected = idx == safeChunkIndex
                                    val label = if (episodeChunks.size == 1) {
                                        "Bloque 1 ($first–$last)"
                                    } else {
                                        "Bloque ${idx + 1} ($first–$last)"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) preset.primaryAccent else preset.glassSurface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) preset.primaryAccent else preset.glassBorder,
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { viewModel.selectRangeIndex(idx) }
                                            .testTag("episode_block_chip_$idx"),
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) preset.onPrimaryAccent else KoriPalette.TextPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Episode Rows (16:9 Clip Thumbnail + Play Overlay + Progress + Title/Telemetry + Download Action)
                items(visibleEpisodes, key = { it.number }) { ep ->
                    EpisodeThumbnailRow(
                        episode = ep,
                        posterUrl = detail.posterUrl,
                        animeTitle = detail.title,
                        categoryName = detail.categoryName,
                        history = progressMap[ep.number],
                        onPlay = { onPlayEpisode(detail, ep.number) },
                        onDownload = { viewModel.openEpisodeDownloads(ep.number) },
                    )
                }
            }

                // Floating transparent top controls (no enclosing container or backdrop scrim)
                DetailTopOverlayBar(
                    detail = detail,
                    activeStatus = activeStatus,
                    isScrolled = isScrolled,
                    onBack = onBack,
                    onSelectWatchStatus = { status -> viewModel.setWatchStatus(status) },
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                state.downloadsState?.let { dlState ->
                    EpisodeDownloadsSheet(
                        state = dlState,
                        onSelectAudio = viewModel::selectDownloadAudio,
                        onRetry = viewModel::retryEpisodeDownloads,
                        onOpenDownload = { source ->
                            UrlSecurity.openExternalHttpsUrl(context, source.url)
                        },
                        onDismiss = viewModel::dismissEpisodeDownloads,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailTopOverlayBar(
    detail: AnimeDetail,
    activeStatus: WatchStatus?,
    isScrolled: Boolean,
    onBack: () -> Unit,
    onSelectWatchStatus: (WatchStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val preset = LocalArcticTheme.current
    var showStatusMenu by remember { mutableStateOf(false) }

    val categoryBadgeLabel = when (TelemetryCategory.fromCategoryId(detail.categoryId)) {
        TelemetryCategory.MOVIES -> "PELÍCULAS"
        TelemetryCategory.SERIES -> "SERIES"
        TelemetryCategory.OVAS_SPECIALS -> "OVAS / ESP"
    }
    val categoryIcon = when (TelemetryCategory.fromCategoryId(detail.categoryId)) {
        TelemetryCategory.MOVIES -> Icons.Rounded.Movie
        TelemetryCategory.SERIES -> Icons.Rounded.Tv
        TelemetryCategory.OVAS_SPECIALS -> Icons.Rounded.VideoLibrary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingBackButton(onBack = onBack)

            AnimatedContent(
                targetState = isScrolled,
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                },
                label = "detail_topbar_title_badge",
            ) { scrolled ->
                if (scrolled) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = KoriPalette.MediaOverlaySurface,
                        border = BorderStroke(1.dp, KoriPalette.MediaOverlayBorder),
                    ) {
                        Text(
                            text = detail.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = KoriPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = KoriPalette.MediaOverlaySurface,
                        border = BorderStroke(1.dp, KoriPalette.MediaOverlayBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = categoryIcon,
                                contentDescription = null,
                                tint = preset.primaryAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = categoryBadgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = KoriPalette.TextPrimary,
                            )
                        }
                    }
                }
            }
        }

        // Top-Right Favorites / Watchlist Button
        Box {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = if (activeStatus != null) {
                    preset.activePillBg
                } else {
                    KoriPalette.MediaOverlaySurface
                },
                border = BorderStroke(
                    1.dp,
                    if (activeStatus != null) preset.primaryAccent else KoriPalette.MediaOverlayBorder,
                ),
            ) {
                IconButton(
                    onClick = { showStatusMenu = true },
                    modifier = Modifier.testTag("detail_watchlist_menu"),
                ) {
                    Icon(
                        imageVector = if (activeStatus != null) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Favoritos y Mi Lista",
                        tint = if (activeStatus != null) preset.primaryAccent else KoriPalette.TextPrimary,
                    )
                }
            }

            com.example.ui.theme.StyledDropdownMenu(
                expanded = showStatusMenu,
                onDismissRequest = { showStatusMenu = false },
            ) {
                WatchStatus.entries.forEach { status ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (activeStatus == status) "✓ ${status.label} (Quitar)" else status.label,
                                color = KoriPalette.TextPrimary,
                            )
                        },
                        onClick = {
                            showStatusMenu = false
                            onSelectWatchStatus(status)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroBannerHeader(
    detail: AnimeDetail,
) {
    val preset = LocalArcticTheme.current

    val episodesCount = detail.episodesCount.coerceAtLeast(detail.episodes.size)
    val badgeOne = "$episodesCount ${if (episodesCount == 1) "capítulo" else "capítulos"}"
    val badgeTwo = detail.status?.takeIf { it.isNotBlank() }
        ?: detail.score?.let { "★ ${String.format("%.1f", it)}" }
        ?: detail.categoryName
    val badgeThree = when {
        detail.status != null && detail.score != null -> "★ ${String.format("%.1f", detail.score)}"
        detail.malId != null -> "MAL #${detail.malId}"
        else -> "AnimeAV1"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 390.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        // Masked Cover Backdrop Image (alpha-faded seamlessly at bottom via DstIn)
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black,
                                0.56f to Color.Black,
                                0.80f to Color.Black.copy(alpha = 0.50f),
                                0.94f to Color.Black.copy(alpha = 0.10f),
                                1.0f to Color.Transparent,
                            ),
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            AsyncPosterImage(
                model = detail.posterUrl,
                contentDescription = detail.title,
                fallbackTitle = detail.title,
                fallbackCategory = detail.categoryName,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -0.2f),
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Soft Atmospheric Scrim adapting to luminance mode (fades to Transparent at bottom)
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    if (preset.isDark) {
                        Brush.verticalGradient(
                            0.0f to Color(0x8806121C),
                            0.28f to Color(0x22081622),
                            0.60f to Color(0x52081622),
                            0.84f to Color(0x8806121C),
                            1.0f to Color.Transparent,
                        )
                    } else {
                        Brush.verticalGradient(
                            0.0f to preset.bgTop.copy(alpha = 0.48f),
                            0.24f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.68f to preset.bgMid.copy(alpha = 0.68f),
                            0.84f to preset.bgMid.copy(alpha = 0.92f),
                            1.0f to Color.Transparent,
                        )
                    },
                ),
        )

        // Hero Title & 3 Compact Monospace Pills anchored at bottom
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 148.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = detail.title,
                style = MaterialTheme.typography.displaySmall,
                color = KoriPalette.TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroMetadataChip(text = badgeOne)
                HeroMetadataChip(text = badgeTwo)
                HeroMetadataChip(text = badgeThree)
            }
        }
    }
}

@Composable
private fun FloatingBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.size(48.dp),
        shape = CircleShape,
        color = KoriPalette.MediaOverlaySurface,
        border = BorderStroke(1.dp, KoriPalette.MediaOverlayBorder),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("detail_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Volver",
                tint = KoriPalette.TextPrimary,
            )
        }
    }
}

@Composable
private fun HeroMetadataChip(text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = KoriPalette.MediaOverlaySurface,
        border = BorderStroke(1.dp, KoriPalette.MediaOverlayBorder),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = KoriPalette.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun MetadataKeyValueLine(
    label: String,
    value: String,
) {
    Text(
        text = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = KoriPalette.TextMuted,
                    fontFamily = JetBrainsMonoFamily,
                ),
            ) {
                append(label)
                append(" ")
            }
            withStyle(
                SpanStyle(
                    color = KoriPalette.TextPrimary,
                    fontFamily = JetBrainsMonoFamily,
                ),
            ) {
                append(value)
            }
        },
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
private fun EpisodeThumbnailRow(
    episode: EpisodeItem,
    posterUrl: String,
    animeTitle: String,
    categoryName: String,
    history: WatchHistoryEntity?,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    val isCompleted = history?.completed == true
    val progress = when {
        isCompleted -> 1f
        history != null && history.durationMs > 0L ->
            (history.positionMs.toFloat() / history.durationMs.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }

    val subtext = when {
        isCompleted -> {
            val dur = history.durationMs.takeIf { it > 0L }?.let { " • ${formatShortDuration(it)}" }.orEmpty()
            "Completado$dur"
        }
        history != null && history.positionMs > 0L -> {
            val durLabel = if (history.durationMs > 0L) formatShortDuration(history.durationMs) else "—"
            "${formatShortDuration(history.positionMs)} / $durLabel"
        }
        else -> "SUB / DUB"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .testTag("episode_row_${episode.number}")
            .padding(horizontal = 16.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 16:9 Thumbnail with Play Overlay + Bottom Progress Bar
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(68.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, preset.glassBorder.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .background(preset.glassSurface),
        ) {
            val primaryThumb = episode.thumbnailUrl ?: posterUrl
            AsyncPosterImage(
                model = primaryThumb,
                secondaryModel = posterUrl,
                contentDescription = "$animeTitle episodio ${episode.number}",
                fallbackTitle = animeTitle,
                fallbackCategory = categoryName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(KoriPalette.MediaPlayScrim),
            )
            Surface(
                modifier = Modifier
                    .size(34.dp)
                    .align(Alignment.Center),
                shape = CircleShape,
                color = KoriPalette.MediaOverlaySurface,
                border = BorderStroke(1.dp, KoriPalette.MediaOverlayBorder),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = KoriPalette.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color(0x66000000)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .background(if (isCompleted) KoriPalette.BadgeEmerald else KoriPalette.BadgePurple),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "${episode.number}. Episodio ${episode.number}",
                style = MaterialTheme.typography.titleMedium,
                color = KoriPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = if (isCompleted) KoriPalette.BadgeEmerald else preset.primaryAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 48.dp Touch Target: Download Episode Button
        IconButton(
            onClick = onDownload,
            modifier = Modifier.testTag("episode_download_${episode.number}"),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(preset.glassSurface)
                    .border(1.dp, preset.glassBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Descargar episodio ${episode.number}",
                    tint = preset.primaryAccent,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

private fun formatShortDuration(ms: Long): String {
    if (ms <= 0L) return "0 s"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        minutes > 0L -> "${minutes} min"
        else -> "${seconds} s"
    }
}
