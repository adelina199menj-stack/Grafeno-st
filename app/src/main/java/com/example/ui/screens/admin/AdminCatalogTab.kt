package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.media.ProfileMediaFormatUtils
import com.example.domain.model.MediaSourceType
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StarterCosmeticsCatalog
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.StoreItemRarity
import com.example.ui.components.ModularFramedAvatar
import com.example.ui.components.ProfileBannerBackdrop
import com.example.ui.components.parseHexColorOrFallback
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

fun LazyListScope.adminCatalogTabItems(
    catalogItems: List<StoreCosmeticItem>,
    deletedStarters: List<StoreCosmeticItem>,
    ownProfile: PublicUserProfile,
    busy: Boolean,
    onOpenCreate: () -> Unit,
    onEditItem: (StoreCosmeticItem) -> Unit,
    onToggleActive: (StoreCosmeticItem) -> Unit,
    onDeleteAnyItem: (StoreCosmeticItem) -> Unit,
    onRestoreStarter: (String) -> Unit,
    onRestoreAllStarters: () -> Unit,
    onPublishBatch: (StoreCategory, Int, String, Int?, StoreItemRarity?) -> Unit,
) {
    item(key = "admin_catalog_actions") {
        AdminCatalogActionsCard(
            busy = busy,
            totalItems = catalogItems.size,
            onOpenCreate = onOpenCreate,
            onPublishBatch = onPublishBatch,
        )
    }

    item(key = "admin_catalog_list_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Artículos en tienda (${catalogItems.size})",
                style = MaterialTheme.typography.titleMedium,
                color = KoriPalette.TextPrimary,
            )
            Text(
                text = "Incluye predeterminados",
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
            )
        }
    }

    if (catalogItems.isEmpty()) {
        item(key = "admin_catalog_empty") {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = "El catálogo está vacío. Crea un artículo o publica un lote arriba.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        }
    } else {
        items(catalogItems, key = { "admin_cat_${it.itemId}" }) { item ->
            val isStarter = StarterCosmeticsCatalog.storeStarterItems.any { it.itemId == item.itemId }
            var confirmDelete by remember(item.itemId) { mutableStateOf(false) }
            if (confirmDelete) {
                com.example.ui.theme.StyledAlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("Eliminar artículo") },
                    text = {
                        Text("¿Seguro que deseas eliminar \"${item.title}\" del catálogo global?")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                confirmDelete = false
                                onDeleteAnyItem(item)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.ErrorRed),
                        ) {
                            Text("Eliminar", color = KoriPalette.TextPrimary)
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = { confirmDelete = false }) {
                            Text("Cancelar")
                        }
                    },
                )
            }
            AdminStoreCatalogRow(
                item = item,
                ownProfile = ownProfile,
                isStarter = isStarter,
                busy = busy,
                onEdit = { onEditItem(item) },
                onToggleActive = { onToggleActive(item) },
                onDelete = { confirmDelete = true },
            )
        }
    }

    if (deletedStarters.isNotEmpty()) {
        item(key = "admin_deleted_starters") {
            AdminDeletedStartersCard(
                deletedStarters = deletedStarters,
                busy = busy,
                onRestoreOne = onRestoreStarter,
                onRestoreAll = onRestoreAllStarters,
            )
        }
    }
}

@Composable
private fun AdminCatalogActionsCard(
    busy: Boolean,
    totalItems: Int,
    onOpenCreate: () -> Unit,
    onPublishBatch: (StoreCategory, Int, String, Int?, StoreItemRarity?) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var batchCategory by remember { mutableStateOf(StoreCategory.ALL) }
    var batchCount by remember { mutableStateOf(5) }
    var batchPrefix by remember { mutableStateOf("") }
    var batchPriceText by remember { mutableStateOf("") }
    var showBatchPanel by remember { mutableStateOf(false) }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        borderColor = KoriPalette.BadgeAmber.copy(alpha = 0.4f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Gestión de Tienda Global",
                        style = MaterialTheme.typography.titleMedium,
                        color = KoriPalette.TextPrimary,
                    )
                    Text(
                        text = "$totalItems artículos activos/ocultos • Edición y calibración completa",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextSecondary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onOpenCreate,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_new_item_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = presetTheme.primaryAccent,
                        contentColor = presetTheme.onPrimaryAccent,
                    ),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Nuevo artículo", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { showBatchPanel = !showBatchPanel },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_toggle_batch_drop"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, KoriPalette.BadgeAmber.copy(alpha = 0.65f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = KoriPalette.BadgeAmber,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Lote rápido", color = KoriPalette.BadgeAmber, fontWeight = FontWeight.Bold)
                }
            }

            if (showBatchPanel) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Publicar varios artículos en lote",
                        style = MaterialTheme.typography.labelLarge,
                        color = KoriPalette.BadgeAmber,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StoreCategory.visibleCategories.forEach { cat ->
                            val selected = batchCategory == cat
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { batchCategory = cat },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = cat.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 5, 8).forEach { qty ->
                            val selected = batchCount == qty
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { batchCount = qty },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) KoriPalette.BadgeAmber.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) KoriPalette.BadgeAmber else presetTheme.glassBorder,
                                ),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$qty artículos",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) KoriPalette.BadgeAmber else KoriPalette.TextSecondary,
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = batchPrefix,
                            onValueChange = { if (it.length <= 18) batchPrefix = it },
                            label = { Text("Prefijo opcional") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(14.dp),
                            colors = adminInputColors(),
                        )
                        OutlinedTextField(
                            value = batchPriceText,
                            onValueChange = { raw ->
                                if (raw.all { it.isDigit() } && raw.length <= 5) batchPriceText = raw
                            },
                            label = { Text("Precio (auto)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = adminInputColors(),
                        )
                    }

                    Button(
                        onClick = {
                            onPublishBatch(
                                batchCategory,
                                batchCount,
                                batchPrefix,
                                batchPriceText.toIntOrNull(),
                                null,
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("admin_publish_batch_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KoriPalette.BadgeAmber,
                            contentColor = presetTheme.onPrimaryAccent,
                        ),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Publicar $batchCount en Tienda", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStoreCatalogRow(
    item: StoreCosmeticItem,
    ownProfile: PublicUserProfile,
    isStarter: Boolean,
    busy: Boolean,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val rarityColor = parseHexColorOrFallback(item.rarity.accentHex, presetTheme.primaryAccent)
    val itemPlacement = item.placementConfig.clamped()
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_catalog_row_${item.itemId}"),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, rarityColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val isBundle = item.category == StoreCategory.BUNDLE
                val isCommentBanner = item.category == StoreCategory.COMMENT_BANNER
                val bundle = item.bundleConfig
                val previewBannerType = when {
                    isBundle && bundle.includeBanner -> bundle.bannerType
                    item.category == StoreCategory.BANNER || isCommentBanner -> item.mediaType
                    else -> ownProfile.bannerType
                }
                val previewBannerVal = when {
                    isBundle && bundle.includeBanner -> bundle.bannerValue
                    item.category == StoreCategory.BANNER || isCommentBanner -> item.mediaValue
                    else -> ownProfile.bannerValue
                }
                val showAvatar = isBundle || item.category == StoreCategory.AVATAR || item.category == StoreCategory.FRAME
                if (isCommentBanner) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 24.dp, max = 28.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    ) {
                        ProfileBannerBackdrop(
                            bannerType = previewBannerType,
                            bannerValue = previewBannerVal,
                            bannerAlignX = itemPlacement.commentBannerAlignX,
                            bannerAlignY = itemPlacement.commentBannerAlignY,
                            bannerZoom = itemPlacement.commentBannerZoom,
                            animate = false,
                            playVideo = false,
                            commentMode = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    ProfileBannerBackdrop(
                        bannerType = previewBannerType,
                        bannerValue = previewBannerVal,
                        bannerAlignX = if (item.category == StoreCategory.BANNER || (isBundle && bundle.includeBanner)) itemPlacement.bannerAlignX else 0f,
                        bannerAlignY = if (item.category == StoreCategory.BANNER || (isBundle && bundle.includeBanner)) itemPlacement.bannerAlignY else 0f,
                        bannerZoom = if (item.category == StoreCategory.BANNER || (isBundle && bundle.includeBanner)) itemPlacement.bannerZoom else 1f,
                        animate = false,
                        playVideo = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (showAvatar) {
                    ModularFramedAvatar(
                        avatarType = when {
                            isBundle && bundle.includeAvatar -> bundle.avatarType
                            item.category == StoreCategory.AVATAR -> item.mediaType
                            else -> ownProfile.avatarType
                        },
                        avatarValue = when {
                            isBundle && bundle.includeAvatar -> bundle.avatarValue
                            item.category == StoreCategory.AVATAR -> item.mediaValue
                            else -> ownProfile.avatarValue
                        },
                        username = ownProfile.displayIdentity,
                        frameConfig = when {
                            isBundle && bundle.includeFrame -> bundle.frameConfig
                            item.category == StoreCategory.FRAME -> item.frameConfig
                            else -> ownProfile.activeFrame
                        },
                        size = 42.dp,
                        frameScale = if (item.category == StoreCategory.FRAME || (isBundle && bundle.includeFrame)) itemPlacement.profileScale else 1f,
                        frameOffsetX = if (item.category == StoreCategory.FRAME || (isBundle && bundle.includeFrame)) itemPlacement.profileOffsetX else 0f,
                        frameOffsetY = if (item.category == StoreCategory.FRAME || (isBundle && bundle.includeFrame)) itemPlacement.profileOffsetY else 0f,
                        frameMediaType = when {
                            isBundle && bundle.includeFrame -> bundle.frameMediaType
                            item.category == StoreCategory.FRAME -> item.mediaType
                            else -> ownProfile.frameMediaType
                        },
                        frameMediaValue = when {
                            isBundle && bundle.includeFrame -> bundle.frameMediaValue
                            item.category == StoreCategory.FRAME -> item.mediaValue
                            else -> ownProfile.frameMediaValue
                        },
                        animate = false,
                    )
                }
                val formatBadge = when {
                    isBundle && bundle.includeBanner && bundle.bannerType != MediaSourceType.PRESET ->
                        ProfileMediaFormatUtils.badgeLabelForMedia(bundle.bannerValue)
                    item.mediaType != MediaSourceType.PRESET ->
                        ProfileMediaFormatUtils.badgeLabelForMedia(item.mediaValue)
                    else -> null
                }
                if (formatBadge != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(3.dp),
                        shape = RoundedCornerShape(5.dp),
                        color = presetTheme.bgBottom.copy(alpha = 0.86f),
                        border = BorderStroke(0.5.dp, presetTheme.primaryAccent.copy(alpha = 0.65f)),
                    ) {
                        Text(
                            text = formatBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = presetTheme.primaryAccent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
                val hasAudio = (item.category == StoreCategory.BANNER && item.bannerAudio.hasAudio) ||
                    (isBundle && bundle.includeBanner && bundle.bannerAudio.hasAudio)
                if (hasAudio) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = "Incluye sonido",
                        tint = presetTheme.primaryAccent,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(13.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.category.singularLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = presetTheme.primaryAccent,
                    )
                    Text(
                        text = "${item.pricePoints} pts",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.BadgeAmber,
                    )
                    Text(
                        text = item.rarity.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = rarityColor,
                    )
                    if (isStarter) {
                        Text(
                            text = "• Base",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextMuted,
                        )
                    }
                    if (!item.active) {
                        Text(
                            text = "• Oculto",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.ErrorRed,
                        )
                    }
                    if (item.mediaType == MediaSourceType.DATA_URI) {
                        Text(
                            text = "• Archivo",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.BadgeEmerald,
                        )
                    }
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = KoriPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onEdit,
                enabled = !busy,
                modifier = Modifier.testTag("admin_edit_${item.itemId}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Editar ${item.title}",
                    tint = presetTheme.primaryAccent,
                )
            }
            IconButton(
                onClick = onToggleActive,
                enabled = !busy,
                modifier = Modifier.testTag("admin_visibility_${item.itemId}"),
            ) {
                Icon(
                    imageVector = if (item.active) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = "Alternar visibilidad",
                    tint = if (item.active) KoriPalette.BadgeEmerald else KoriPalette.TextMuted,
                )
            }
            IconButton(
                onClick = onDelete,
                enabled = !busy,
                modifier = Modifier.testTag("admin_delete_${item.itemId}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Eliminar ${item.title}",
                    tint = KoriPalette.ErrorRed,
                )
            }
        }
    }
}

@Composable
private fun AdminDeletedStartersCard(
    deletedStarters: List<StoreCosmeticItem>,
    busy: Boolean,
    onRestoreOne: (String) -> Unit,
    onRestoreAll: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Predeterminados eliminados (${deletedStarters.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = KoriPalette.TextPrimary,
                )
                OutlinedButton(
                    onClick = onRestoreAll,
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Restaurar todos")
                }
            }
            deletedStarters.forEach { starter ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${starter.category.singularLabel}: ${starter.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = KoriPalette.TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = { onRestoreOne(starter.itemId) },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, presetTheme.glassBorder),
                    ) {
                        Text("Restaurar", color = presetTheme.primaryAccent)
                    }
                }
            }
        }
    }
}

@Composable
internal fun <T> AdminChoiceChipsRow(
    label: String,
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { (value, text) ->
                val active = value == selected
                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(value) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(1.dp, if (active) presetTheme.primaryAccent else presetTheme.glassBorder),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun adminInputColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LocalArcticTheme.current.primaryAccent,
    unfocusedBorderColor = LocalArcticTheme.current.glassBorder,
    focusedTextColor = KoriPalette.TextPrimary,
    unfocusedTextColor = KoriPalette.TextPrimary,
)
