package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.network.UrlSecurity
import com.example.data.local.SavedAnimeEntity
import com.example.domain.model.PublicLibraryItem
import com.example.domain.model.WatchStatus
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

const val PUBLIC_LIBRARY_CAROUSEL_LIMIT = 12

data class PublicLibraryEntry(
    val slug: String,
    val title: String,
    val categoryName: String,
    val posterUrl: String,
    val score: Double?,
    val watchStatus: WatchStatus,
    val lastWatchedEpisode: Int,
)

fun SavedAnimeEntity.toPublicLibraryEntry(): PublicLibraryEntry = PublicLibraryEntry(
    slug = slug,
    title = title,
    categoryName = categoryName,
    posterUrl = posterUrl,
    score = score,
    watchStatus = WatchStatus.fromName(watchStatus),
    lastWatchedEpisode = lastWatchedEpisode,
)

fun PublicLibraryItem.toPublicLibraryEntry(): PublicLibraryEntry = PublicLibraryEntry(
    slug = slug,
    title = title,
    categoryName = categoryName,
    posterUrl = posterUrl,
    score = score,
    watchStatus = watchStatus,
    lastWatchedEpisode = lastWatchedEpisode,
)

@Composable
fun PublicLibraryCarouselRow(
    items: List<PublicLibraryEntry>,
    onOpenAnime: (String) -> Unit,
    onOpenAll: () -> Unit,
    cardTestTagPrefix: String,
    modifier: Modifier = Modifier,
    previewLimit: Int = PUBLIC_LIBRARY_CAROUSEL_LIMIT,
) {
    val previewItems = remember(items, previewLimit) { items.take(previewLimit) }
    val remainingCount = (items.size - previewItems.size).coerceAtLeast(0)

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(previewItems, key = { it.slug }) { entry ->
            PublicLibraryCompactCard(
                entry = entry,
                onClick = { onOpenAnime(entry.slug) },
                modifier = Modifier
                    .width(124.dp)
                    .testTag("${cardTestTagPrefix}_${entry.slug}"),
            )
        }
        if (remainingCount > 0) {
            item(key = "library_view_more_card") {
                PublicLibraryViewMoreCard(
                    remainingCount = remainingCount,
                    onClick = onOpenAll,
                )
            }
        }
    }
}

@Composable
fun PublicLibraryCompactCard(
    entry: PublicLibraryEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCategoryMeta: Boolean = true,
) {
    val presetTheme = LocalArcticTheme.current
    val context = LocalContext.current
    val safeUrl = remember(entry.posterUrl) { UrlSecurity.validatePublicHttpsUrl(entry.posterUrl) }

    GlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(presetTheme.glassSurfaceElevated),
            ) {
                if (safeUrl != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(safeUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = KoriPalette.TextMuted,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(26.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.60f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.56f),
                            ),
                        ),
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = presetTheme.glassSurfaceElevated.copy(alpha = 0.90f),
                ) {
                    Text(
                        text = entry.watchStatus.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = presetTheme.primaryAccent,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                entry.score?.let { sc ->
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = KoriPalette.MediaOverlaySurface,
                        border = BorderStroke(0.6.dp, KoriPalette.MediaOverlayBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = KoriPalette.BadgeAmber,
                                modifier = Modifier.size(10.dp),
                            )
                            Text(
                                text = String.format("%.1f", sc),
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextPrimary,
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = KoriPalette.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showCategoryMeta) {
                    Text(
                        text = buildString {
                            append(entry.categoryName)
                            if (entry.lastWatchedEpisode > 0) {
                                append(" • Ep. ${entry.lastWatchedEpisode}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PublicLibraryViewMoreCard(
    remainingCount: Int,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current

    GlassCard(
        modifier = Modifier
            .width(116.dp)
            .testTag("public_library_view_more_card"),
        shape = RoundedCornerShape(16.dp),
        onClick = onClick,
        contentPadding = PaddingValues(12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = presetTheme.primaryAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.4f)),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = presetTheme.primaryAccent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "+$remainingCount más",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = KoriPalette.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Ver biblioteca",
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun PublicLibraryViewAllButton(
    totalCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("public_library_view_all_button"),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.GridView,
                contentDescription = null,
                tint = presetTheme.primaryAccent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Ver todos ($totalCount)",
                style = MaterialTheme.typography.labelLarge,
                color = presetTheme.primaryAccent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicLibraryBrowserSheet(
    title: String,
    entries: List<PublicLibraryEntry>,
    visibleStatuses: List<WatchStatus>,
    initialStatus: WatchStatus?,
    onOpenAnime: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedStatus by remember(initialStatus) { mutableStateOf(initialStatus) }
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(entries, selectedStatus, searchQuery) {
        val q = searchQuery.trim().lowercase()
        entries.filter { entry ->
            (selectedStatus == null || entry.watchStatus == selectedStatus) &&
                (q.isEmpty() || entry.title.lowercase().contains(q) || entry.categoryName.lowercase().contains(q))
        }
    }

    val sheetDesign = com.example.ui.theme.LocalAppDesign.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetDesign.shapes.sheet,
        containerColor = sheetDesign.colors.surfaceContainerHigh,
        contentColor = KoriPalette.TextPrimary,
        dragHandle = { com.example.ui.theme.StyledSheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = KoriPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${filtered.size} de ${entries.size} títulos",
                        style = MaterialTheme.typography.labelMedium,
                        color = KoriPalette.TextSecondary,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("public_library_sheet_close"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar biblioteca",
                        tint = KoriPalette.TextPrimary,
                    )
                }
            }

            if (entries.size > 6) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar en esta biblioteca…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = presetTheme.primaryAccent,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Limpiar búsqueda",
                                    tint = KoriPalette.TextSecondary,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("public_library_sheet_search"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = presetTheme.primaryAccent,
                        unfocusedBorderColor = presetTheme.glassBorder,
                        focusedContainerColor = presetTheme.glassSurface,
                        unfocusedContainerColor = presetTheme.glassSurface,
                        focusedTextColor = KoriPalette.TextPrimary,
                        unfocusedTextColor = KoriPalette.TextPrimary,
                    ),
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    LibrarySheetStatusChip(
                        label = "Todo (${entries.size})",
                        selected = selectedStatus == null,
                        onClick = { selectedStatus = null },
                    )
                }
                items(visibleStatuses) { status ->
                    val count = entries.count { it.watchStatus == status }
                    LibrarySheetStatusChip(
                        label = "${status.label} ($count)",
                        selected = selectedStatus == status,
                        onClick = { selectedStatus = status },
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No se encontraron títulos con ese filtro.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoriPalette.TextSecondary,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("public_library_sheet_grid"),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(filtered, key = { it.slug }) { entry ->
                        PublicLibraryCompactCard(
                            entry = entry,
                            showCategoryMeta = false,
                            onClick = {
                                onDismiss()
                                onOpenAnime(entry.slug)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibrarySheetStatusChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurface,
        border = BorderStroke(1.dp, presetTheme.glassBorder),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
            )
        }
    }
}
