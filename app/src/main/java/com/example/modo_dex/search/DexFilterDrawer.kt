package com.example.modo_dex.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AnimeCategory
import com.example.domain.model.AnimeGenreFilter
import com.example.domain.model.AnimeStatusFilter
import com.example.domain.model.CatalogFilterQuery
import com.example.domain.model.CatalogSortOrder
import com.example.modo_dex.ui.components.DexActionButton
import com.example.modo_dex.ui.components.DexFilterPill
import com.example.modo_dex.ui.components.DexGlassPanel
import com.example.ui.theme.LocalAppDesign

/**
 * D-pad navigable side filter panel replacing ModalBottomSheet / DropdownMenu on TV & DeX.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DexFilterDrawer(
    filter: CatalogFilterQuery,
    enableHover: Boolean,
    onSelectCategory: (AnimeCategory) -> Unit,
    onSelectGenre: (AnimeGenreFilter) -> Unit,
    onSelectStatus: (AnimeStatusFilter) -> Unit,
    onSelectSort: (CatalogSortOrder) -> Unit,
    onClearFilters: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current

    DexGlassPanel(
        modifier = modifier
            .fillMaxHeight()
            .testTag("dex_filter_drawer"),
        elevated = true,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Filtros",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.colors.textPrimary,
                )
                DexActionButton(
                    label = "Cerrar",
                    icon = Icons.Rounded.Close,
                    enableHover = enableHover,
                    onClick = onClose,
                    testTag = "dex_filter_close",
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                item(key = "flt_cat") {
                    FilterSection(title = "Categoría") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                AnimeCategory.ALL,
                                AnimeCategory.TV_ANIME,
                                AnimeCategory.MOVIE,
                                AnimeCategory.OVA,
                                AnimeCategory.SPECIAL,
                            ).forEach { cat ->
                                DexFilterPill(
                                    label = cat.shortFilterLabel,
                                    selected = filter.category == cat,
                                    enableHover = enableHover,
                                    onClick = { onSelectCategory(cat) },
                                )
                            }
                        }
                    }
                }

                item(key = "flt_status") {
                    FilterSection(title = "Estado") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AnimeStatusFilter.entries.forEach { st ->
                                DexFilterPill(
                                    label = st.label,
                                    selected = filter.status == st,
                                    enableHover = enableHover,
                                    onClick = { onSelectStatus(st) },
                                )
                            }
                        }
                    }
                }

                item(key = "flt_sort") {
                    FilterSection(title = "Orden") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CatalogSortOrder.entries.forEach { sort ->
                                DexFilterPill(
                                    label = sort.label,
                                    selected = filter.sortOrder == sort,
                                    enableHover = enableHover,
                                    onClick = { onSelectSort(sort) },
                                )
                            }
                        }
                    }
                }

                item(key = "flt_genre") {
                    FilterSection(title = "Género") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AnimeGenreFilter.entries.forEach { genre ->
                                DexFilterPill(
                                    label = genre.label,
                                    selected = filter.genre == genre,
                                    enableHover = enableHover,
                                    onClick = { onSelectGenre(genre) },
                                )
                            }
                        }
                    }
                }
            }

            DexActionButton(
                label = "Limpiar filtros",
                enableHover = enableHover,
                onClick = onClearFilters,
                testTag = "dex_filter_clear",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun FilterSection(
    title: String,
    content: @Composable () -> Unit,
) {
    val tokens = LocalAppDesign.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = tokens.colors.textSecondary,
        )
        content()
    }
}
