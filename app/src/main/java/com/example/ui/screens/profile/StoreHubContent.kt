package com.example.ui.screens.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.media.ProfileMediaFormatUtils
import com.example.domain.model.BannerAudioConfig
import com.example.domain.model.BannerGradientConfig
import com.example.domain.model.BannerGradientStyle
import com.example.domain.model.CosmeticPlacementBounds
import com.example.domain.model.CosmeticPlacementConfig
import com.example.domain.model.EconomyConfig
import com.example.domain.model.MediaSourceType
import com.example.domain.model.PointsEconomySummary
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StarterCosmeticsCatalog
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCosmeticItem
import com.example.ui.components.GlobalCommentIdentityHeader
import com.example.ui.components.ModularFramedAvatar
import com.example.ui.components.ProfileBannerAudioPlayer
import com.example.ui.components.ProfileBannerBackdrop
import com.example.ui.components.ProfileBannerForegroundOverlay
import com.example.ui.components.ProfileBannerGradientOverlay
import com.example.ui.components.VerifiedIdentityName
import com.example.ui.components.parseHexColorOrFallback
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import kotlin.math.roundToInt

private enum class InventoryPreviewMode(val label: String) {
    PROFILE("Vista Perfil"),
    COMMENT("Vista Comentario"),
}

private const val MAX_CONCURRENT_STORE_VIDEOS = 4

fun LazyListScope.storeCatalogHubItems(
    ownProfile: PublicUserProfile,
    catalog: List<StoreCosmeticItem>,
    economy: PointsEconomySummary,
    economyConfig: EconomyConfig = EconomyConfig(),
    selectedCategory: StoreCategory,
    onSelectCategory: (StoreCategory) -> Unit,
    isStoreBusy: Boolean,
    storeBlocked: Boolean = false,
    onPurchaseOrEquip: (StoreCosmeticItem) -> Unit,
    onUnequipCategory: (StoreCategory) -> Unit = {},
    isItemOwned: (StoreCosmeticItem) -> Boolean,
    isItemEquipped: (StoreCosmeticItem) -> Boolean,
    activeVideoSlots: SnapshotStateList<String>? = null,
) {
    item(key = "store_category_chips") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StoreCategory.visibleCategories.forEach { category ->
                val active = selectedCategory == category
                val presetTheme = LocalArcticTheme.current
                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectCategory(category) }
                        .testTag("store_cat_${category.name.lowercase()}"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (active) presetTheme.primaryAccent else presetTheme.glassSurface,
                    border = BorderStroke(1.dp, presetTheme.glassBorder),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
                        )
                    }
                }
            }
        }
    }

    val visibleItems = catalog
        .filter { it.active && it.category != StoreCategory.EFFECT }
        .filter { selectedCategory == StoreCategory.ALL || it.category == selectedCategory }
        .sortedWith(
            compareByDescending<StoreCosmeticItem> { it.featured }
                .thenBy { it.pricePoints },
        )

    if (visibleItems.isEmpty()) {
        item(key = "store_empty") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
            ) {
                Text(
                    text = "No hay artículos activos en esta categoría todavía.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        }
    } else {
        val itemRows = visibleItems.chunked(2)
        items(
            items = itemRows,
            key = { pair -> "catalog_row_${pair.joinToString("_") { it.itemId }}" },
        ) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { item ->
                    val owned = isItemOwned(item)
                    val equipped = isItemEquipped(item)
                    StoreCatalogGridCard(
                        item = item,
                        ownProfile = ownProfile,
                        owned = owned,
                        equipped = equipped,
                        availablePoints = economy.availablePoints,
                        busy = isStoreBusy,
                        storeBlocked = storeBlocked,
                        onAction = {
                            if (equipped && !item.isFreeStarter) {
                                onUnequipCategory(item.category)
                            } else {
                                onPurchaseOrEquip(item)
                            }
                        },
                        activeVideoSlots = activeVideoSlots,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

fun LazyListScope.inventoryHubItems(
    ownProfile: PublicUserProfile,
    catalog: List<StoreCosmeticItem>,
    isStoreBusy: Boolean,
    onEquipOwned: (StoreCosmeticItem) -> Unit,
    onUnequipCategory: (StoreCategory) -> Unit = {},
    onApplyAdjustments: (
        framePrimaryHex: String,
        frameSecondaryHex: String,
        bannerAlignX: Float,
        bannerAlignY: Float,
        frameScale: Float,
        bannerGradient: BannerGradientConfig,
        placementConfig: CosmeticPlacementConfig,
        bannerAudio: BannerAudioConfig,
    ) -> Unit,
    isItemOwned: (StoreCosmeticItem) -> Boolean,
    isItemEquipped: (StoreCosmeticItem) -> Boolean,
) {
    item(key = "store_inventory_customizer") {
        val ownedItems = catalog.filter { it.category != StoreCategory.EFFECT && isItemOwned(it) }
        InventoryLiveCustomizerSection(
            ownProfile = ownProfile,
            ownedItems = ownedItems,
            isItemEquipped = isItemEquipped,
            busy = isStoreBusy,
            onEquipOwned = onEquipOwned,
            onUnequipCategory = onUnequipCategory,
            onApplyAdjustments = onApplyAdjustments,
        )
    }
}

@Composable
private fun StoreCatalogGridCard(
    item: StoreCosmeticItem,
    ownProfile: PublicUserProfile,
    owned: Boolean,
    equipped: Boolean,
    availablePoints: Int,
    busy: Boolean,
    storeBlocked: Boolean = false,
    onAction: () -> Unit,
    activeVideoSlots: SnapshotStateList<String>? = null,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    val rarityColor = parseHexColorOrFallback(item.rarity.accentHex, presetTheme.primaryAccent)
    val canAfford = !storeBlocked && availablePoints >= item.pricePoints

    GlassCard(
        modifier = modifier.testTag("store_item_${item.itemId}"),
        shape = RoundedCornerShape(20.dp),
        borderColor = if (equipped) {
            presetTheme.primaryAccent.copy(alpha = 0.75f)
        } else {
            presetTheme.glassBorder
        },
        contentPadding = PaddingValues(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Top visual showcase box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, rarityColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val ownPlacement = ownProfile.effectiveProfilePlacement
                val isBundle = item.category == StoreCategory.BUNDLE
                val bundle = item.bundleConfig
                val itemPlacement = (if (isBundle) bundle.placementConfig else item.placementConfig).clamped()
                val isCommentBanner = item.category == StoreCategory.COMMENT_BANNER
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
                val isVideoBannerItem = ((item.category == StoreCategory.BANNER || isCommentBanner) &&
                    ProfileMediaFormatUtils.isVideoMediaValue(item.mediaValue)) ||
                    (isBundle && bundle.isVideoBanner)
                if (isVideoBannerItem && activeVideoSlots != null) {
                    LaunchedEffect(item.itemId, activeVideoSlots.size) {
                        if (item.itemId !in activeVideoSlots && activeVideoSlots.size < MAX_CONCURRENT_STORE_VIDEOS) {
                            activeVideoSlots.add(item.itemId)
                        }
                    }
                    DisposableEffect(item.itemId) {
                        onDispose {
                            activeVideoSlots.remove(item.itemId)
                        }
                    }
                }
                val shouldPlayBannerVideo = isVideoBannerItem &&
                    (activeVideoSlots == null || item.itemId in activeVideoSlots)

                val isIdentityFlair = item.category == StoreCategory.TITLE ||
                    item.category == StoreCategory.NAME_COLOR ||
                    item.category == StoreCategory.CARD_STYLE ||
                    item.category == StoreCategory.BADGE
                if (isIdentityFlair) {
                    val accentColor = if (item.category == StoreCategory.NAME_COLOR && item.mediaValue.startsWith("#")) {
                        parseHexColorOrFallback(item.mediaValue, rarityColor)
                    } else {
                        rarityColor
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        accentColor.copy(alpha = 0.24f),
                                        presetTheme.bgBottom.copy(alpha = 0.88f),
                                    ),
                                ),
                            )
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            when (item.category) {
                                StoreCategory.TITLE -> {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = accentColor.copy(alpha = 0.18f),
                                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                                    ) {
                                        Text(
                                            text = item.mediaValue.ifBlank { item.title },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                StoreCategory.NAME_COLOR -> {
                                    Text(
                                        text = ownProfile.displayIdentity.ifBlank { "Usuario" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = accentColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                StoreCategory.CARD_STYLE -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.78f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(presetTheme.glassSurfaceElevated.copy(alpha = 0.72f))
                                            .border(1.5.dp, accentColor.copy(alpha = 0.75f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = KoriPalette.TextPrimary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                StoreCategory.BADGE -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Stars,
                                        contentDescription = item.title,
                                        tint = accentColor,
                                        modifier = Modifier.size(34.dp),
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }
                } else if (isCommentBanner) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(presetTheme.bgBottom.copy(alpha = 0.40f))
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .border(0.75.dp, rarityColor.copy(alpha = 0.45f), RoundedCornerShape(11.dp)),
                        ) {
                            ProfileBannerBackdrop(
                                bannerType = previewBannerType,
                                bannerValue = previewBannerVal,
                                bannerAlignX = itemPlacement.commentBannerAlignX,
                                bannerAlignY = itemPlacement.commentBannerAlignY,
                                bannerZoom = itemPlacement.commentBannerZoom,
                                animate = true,
                                drawBottomScrim = false,
                                playVideo = shouldPlayBannerVideo,
                                videoMuted = true,
                                videoVolume = 0f,
                                commentMode = false,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                } else {
                    ProfileBannerBackdrop(
                        bannerType = previewBannerType,
                        bannerValue = previewBannerVal,
                        bannerAlignX = if (item.category == StoreCategory.BANNER || (isBundle && bundle.includeBanner)) itemPlacement.bannerAlignX else ownPlacement.bannerAlignX,
                        bannerAlignY = if (item.category == StoreCategory.BANNER || (isBundle && bundle.includeBanner)) itemPlacement.bannerAlignY else ownPlacement.bannerAlignY,
                        bannerZoom = if (item.category == StoreCategory.BANNER || (isBundle && bundle.includeBanner)) itemPlacement.bannerZoom else ownPlacement.bannerZoom,
                        animate = true,
                        playVideo = shouldPlayBannerVideo,
                        videoMuted = true,
                        videoVolume = 0f,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (isBundle || item.category == StoreCategory.AVATAR || item.category == StoreCategory.FRAME) {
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
                        size = 62.dp,
                        frameScale = if (item.category == StoreCategory.FRAME || (isBundle && bundle.includeFrame)) itemPlacement.profileScale else ownPlacement.profileScale,
                        frameOffsetX = if (item.category == StoreCategory.FRAME || (isBundle && bundle.includeFrame)) itemPlacement.profileOffsetX else ownPlacement.profileOffsetX,
                        frameOffsetY = if (item.category == StoreCategory.FRAME || (isBundle && bundle.includeFrame)) itemPlacement.profileOffsetY else ownPlacement.profileOffsetY,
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
                        animate = true,
                    )
                }

                // Rarity pill (top-start)
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = presetTheme.bgBottom.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, rarityColor.copy(alpha = 0.55f)),
                ) {
                    Text(
                        text = if (item.rarity.name == "LIMITED") "Limitado" else item.rarity.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = rarityColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                // Audio indicator pill for Banner / Bundle items with sound (top-end)
                val hasAudio = (item.category == StoreCategory.BANNER && item.bannerAudio.hasAudio) ||
                    (isBundle && bundle.includeBanner && bundle.bannerAudio.hasAudio)
                if (hasAudio) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = presetTheme.bgBottom.copy(alpha = 0.84f),
                        border = BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.6f)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = "Incluye sonido en perfil",
                            tint = presetTheme.primaryAccent,
                            modifier = Modifier
                                .padding(horizontal = 5.dp, vertical = 3.dp)
                                .size(13.dp),
                        )
                    }
                }

                // Media format pill & category chip (bottom row, non-overlapping)
                val storeFormatBadge = when {
                    isBundle && bundle.includeBanner && bundle.bannerType != MediaSourceType.PRESET ->
                        ProfileMediaFormatUtils.badgeLabelForMedia(bundle.bannerValue)
                    item.mediaType != MediaSourceType.PRESET ->
                        ProfileMediaFormatUtils.badgeLabelForMedia(item.mediaValue)
                    else -> null
                }
                val categoryChipLabel = when {
                    isBundle -> bundle.summaryLabel
                    isCommentBanner -> item.category.label
                    else -> item.category.singularLabel
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = if (storeFormatBadge != null) {
                        Arrangement.SpaceBetween
                    } else {
                        Arrangement.End
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (storeFormatBadge != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = presetTheme.bgBottom.copy(alpha = 0.86f),
                            border = BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = storeFormatBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = presetTheme.primaryAccent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Surface(
                        modifier = Modifier.weight(1f, fill = false),
                        shape = RoundedCornerShape(8.dp),
                        color = presetTheme.bgBottom.copy(alpha = 0.78f),
                    ) {
                        Text(
                            text = categoryChipLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            // Title & compact description
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = KoriPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.description.ifBlank { item.category.singularLabel },
                    style = MaterialTheme.typography.bodySmall,
                    color = KoriPalette.TextSecondary,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Price row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = presetTheme.glassSurfaceElevated,
                ) {
                    Text(
                        text = if (item.isFreeStarter) "Inicial" else "${item.pricePoints} pts",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (item.isFreeStarter) KoriPalette.BadgeEmerald else KoriPalette.BadgeAmber,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                if (owned && !equipped) {
                    Text(
                        text = "En tu colección",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextMuted,
                        maxLines = 1,
                    )
                }
            }

            // Action CTA (48.dp touch target)
            when {
                equipped -> {
                    val canUnequip = !item.isFreeStarter
                    OutlinedButton(
                        onClick = onAction,
                        enabled = canUnequip && !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("unequip_store_item_${item.itemId}"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, KoriPalette.BadgeEmerald.copy(alpha = 0.7f)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = KoriPalette.BadgeEmerald,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (canUnequip) "Equipado • Quitar" else "Equipado",
                            color = KoriPalette.BadgeEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                owned -> {
                    Button(
                        onClick = onAction,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("equip_store_item_${item.itemId}"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = presetTheme.activePillBg,
                            contentColor = presetTheme.primaryAccent,
                        ),
                    ) {
                        Text("Equipar", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                canAfford -> {
                    Button(
                        onClick = onAction,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("buy_store_item_${item.itemId}"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = presetTheme.primaryAccent,
                            contentColor = presetTheme.onPrimaryAccent,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShoppingBag,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Obtener", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                storeBlocked -> {
                    OutlinedButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("store_blocked_btn_${item.itemId}"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, KoriPalette.ErrorRed.copy(alpha = 0.45f)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = KoriPalette.ErrorRed,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Restringido",
                            color = KoriPalette.ErrorRed,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                else -> {
                    OutlinedButton(
                        onClick = onAction,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, presetTheme.glassBorder),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = KoriPalette.TextMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Faltan ${item.pricePoints - availablePoints}",
                            color = KoriPalette.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private enum class GradientColorSlot(val label: String) {
    TOP("Superior"),
    MID("Medio"),
    BOTTOM("Fondo"),
    ACCENT("Acento"),
}

@Composable
private fun InventoryLiveCustomizerSection(
    ownProfile: PublicUserProfile,
    ownedItems: List<StoreCosmeticItem>,
    isItemEquipped: (StoreCosmeticItem) -> Boolean,
    busy: Boolean,
    onEquipOwned: (StoreCosmeticItem) -> Unit,
    onUnequipCategory: (StoreCategory) -> Unit,
    onApplyAdjustments: (
        framePrimaryHex: String,
        frameSecondaryHex: String,
        bannerAlignX: Float,
        bannerAlignY: Float,
        frameScale: Float,
        bannerGradient: BannerGradientConfig,
        placementConfig: CosmeticPlacementConfig,
        bannerAudio: BannerAudioConfig,
    ) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var previewMode by remember { mutableStateOf(InventoryPreviewMode.PROFILE) }
    var selectedInventoryCat by remember { mutableStateOf(StoreCategory.FRAME) }
    var isAudioPreviewPlaying by remember { mutableStateOf(false) }

    var framePrimaryHex by remember(ownProfile.activeFrame.primaryColorHex) {
        mutableStateOf(ownProfile.activeFrame.primaryColorHex)
    }
    var frameSecondaryHex by remember(ownProfile.activeFrame.secondaryColorHex) {
        mutableStateOf(ownProfile.activeFrame.secondaryColorHex)
    }
    var placementConfig by remember(
        ownProfile.placementConfig,
        ownProfile.frameScale,
        ownProfile.bannerAlignX,
        ownProfile.bannerAlignY,
    ) {
        mutableStateOf(ownProfile.effectiveProfilePlacement)
    }
    var bannerAudio by remember(ownProfile.bannerAudio) {
        mutableStateOf(ownProfile.bannerAudio.clamped())
    }
    var bannerGradient by remember(ownProfile.bannerGradient) {
        mutableStateOf(ownProfile.bannerGradient.clamped())
    }
    var activeGradientSlot by remember { mutableStateOf(GradientColorSlot.ACCENT) }

    // Audio solo suena en Vista Perfil (nunca en Vista Comentario)
    ProfileBannerAudioPlayer(
        audioConfig = bannerAudio,
        enabled = previewMode == InventoryPreviewMode.PROFILE && isAudioPreviewPlaying && !ownProfile.isVideoBanner,
        muted = false,
    )

    val liveDraftProfile = remember(
        ownProfile,
        framePrimaryHex,
        frameSecondaryHex,
        placementConfig,
        bannerAudio,
        bannerGradient,
    ) {
        val clampedPlacement = placementConfig.clamped()
        ownProfile.copy(
            bannerAlignX = clampedPlacement.bannerAlignX,
            bannerAlignY = clampedPlacement.bannerAlignY,
            frameScale = clampedPlacement.profileScale,
            placementConfig = clampedPlacement,
            bannerAudio = bannerAudio.clamped(),
            activeFrame = ownProfile.activeFrame.copy(
                primaryColorHex = framePrimaryHex,
                secondaryColorHex = frameSecondaryHex,
            ).clamped(),
            bannerGradient = bannerGradient.clamped(),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Live Dual Preview Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inventory_live_preview_card"),
            shape = RoundedCornerShape(24.dp),
            borderColor = presetTheme.primaryAccent.copy(alpha = 0.35f),
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Vista previa global en vivo",
                        style = MaterialTheme.typography.titleSmall,
                        color = KoriPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InventoryPreviewMode.entries.forEach { mode ->
                            val selected = previewMode == mode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { previewMode = mode },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                when (previewMode) {
                    InventoryPreviewMode.PROFILE -> {
                        val pPlacement = liveDraftProfile.effectiveProfilePlacement
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(212.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(presetTheme.bgBottom)
                                .border(1.dp, presetTheme.glassBorder, RoundedCornerShape(20.dp)),
                        ) {
                            ProfileBannerBackdrop(
                                bannerType = liveDraftProfile.bannerType,
                                bannerValue = liveDraftProfile.bannerValue,
                                effectConfig = liveDraftProfile.activeEffect,
                                bannerAlignX = pPlacement.bannerAlignX,
                                bannerAlignY = pPlacement.bannerAlignY,
                                bannerZoom = pPlacement.bannerZoom,
                                drawBottomScrim = false,
                                seamlessEdgeFade = true,
                                playVideo = previewMode == InventoryPreviewMode.PROFILE,
                                videoMuted = !isAudioPreviewPlaying || previewMode != InventoryPreviewMode.PROFILE,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(142.dp),
                            )
                            ProfileBannerGradientOverlay(
                                config = liveDraftProfile.bannerGradient,
                                transitionYFraction = 0.65f,
                                modifier = Modifier.matchParentSize(),
                            )
                            if (liveDraftProfile.hasBannerAudioOrVideo) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .clickable { isAudioPreviewPlaying = !isAudioPreviewPlaying },
                                    shape = CircleShape,
                                    color = presetTheme.glassSurfaceElevated.copy(alpha = 0.88f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isAudioPreviewPlaying) presetTheme.primaryAccent else presetTheme.glassBorder,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isAudioPreviewPlaying) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                                            contentDescription = if (isAudioPreviewPlaying) "Detener sonido" else "Probar sonido",
                                            tint = if (isAudioPreviewPlaying) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = if (isAudioPreviewPlaying) "Sonando" else "Probar audio",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isAudioPreviewPlaying) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ModularFramedAvatar(
                                        avatarType = liveDraftProfile.avatarType,
                                        avatarValue = liveDraftProfile.avatarValue,
                                        username = liveDraftProfile.username,
                                        frameConfig = liveDraftProfile.activeFrame,
                                        size = 74.dp,
                                        frameScale = pPlacement.profileScale,
                                        frameOffsetX = pPlacement.profileOffsetX,
                                        frameOffsetY = pPlacement.profileOffsetY,
                                        frameMediaType = liveDraftProfile.frameMediaType,
                                        frameMediaValue = liveDraftProfile.frameMediaValue,
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        VerifiedIdentityName(
                                            text = liveDraftProfile.displayIdentity,
                                            profile = liveDraftProfile,
                                            textStyle = MaterialTheme.typography.titleMedium,
                                            defaultColor = KoriPalette.TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            badgeSize = 15.dp,
                                            animateBadge = false,
                                        )
                                        if (liveDraftProfile.currentStatus.isNotBlank()) {
                                            Text(
                                                text = liveDraftProfile.currentStatus,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = presetTheme.primaryAccent,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = liveDraftProfile.bio.ifBlank {
                                        "Así se fusionará tu banner con el fondo y tu biografía."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KoriPalette.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            ProfileBannerForegroundOverlay(
                                config = liveDraftProfile.bannerGradient,
                                transitionYFraction = 0.65f,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    }

                    InventoryPreviewMode.COMMENT -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlobalCommentIdentityHeader(
                                profile = liveDraftProfile,
                                subtitle = "",
                                animate = true,
                                playCommentVideo = liveDraftProfile.isVideoCommentBanner,
                                animateCommentGif = true,
                                compactCommentMode = true,
                                useLightweightCommentPool = false,
                            )
                            Text(
                                text = "Así lucirán tu banner de comentarios, marco e insignia (sin audio).",
                                style = MaterialTheme.typography.bodySmall,
                                color = KoriPalette.TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // 2. Unlocked Cosmetics Switcher
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Tus cosméticos desbloqueados",
                    style = MaterialTheme.typography.titleSmall,
                    color = KoriPalette.TextPrimary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StoreCategory.purchasableCategories.forEach { cat ->
                        val active = selectedInventoryCat == cat
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedInventoryCat = cat
                                    if (cat == StoreCategory.COMMENT_BANNER) {
                                        previewMode = InventoryPreviewMode.COMMENT
                                    } else if (cat == StoreCategory.BANNER) {
                                        previewMode = InventoryPreviewMode.PROFILE
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (active) presetTheme.primaryAccent else presetTheme.glassBorder,
                            ),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                                )
                            }
                        }
                    }
                }

                val filteredOwned = ownedItems.filter { it.category == selectedInventoryCat }
                if (selectedInventoryCat == StoreCategory.FRAME) {
                    val hasFrame = ownProfile.hasVisibleFrame
                    InventoryRemovableStatusRow(
                        hasActiveItem = hasFrame,
                        activeTitle = "Marco activo",
                        inactiveTitle = "Sin marco",
                        subtitle = when {
                            !hasFrame -> "Tu avatar se muestra sin borde ni anillo."
                            ownProfile.frameMediaType != MediaSourceType.PRESET -> "Marco equipado."
                            else -> "Marco geométrico equipado."
                        },
                        inactiveContentDescription = "Sin marco activo",
                        removeButtonTestTag = "inv_unequip_frame_btn",
                        busy = busy,
                        onRemove = { onUnequipCategory(StoreCategory.FRAME) },
                    )
                } else if (selectedInventoryCat == StoreCategory.COMMENT_BANNER) {
                    val hasCommentBanner = ownProfile.hasCommentBanner
                    InventoryRemovableStatusRow(
                        hasActiveItem = hasCommentBanner,
                        activeTitle = "Banner de comentarios activo",
                        inactiveTitle = "Sin banner de comentarios",
                        subtitle = if (hasCommentBanner) {
                            "Independiente de tu banner de perfil (sin audio)."
                        } else {
                            "Tus comentarios muestran el fondo limpio por defecto."
                        },
                        inactiveContentDescription = "Sin banner de comentarios activo",
                        removeButtonTestTag = "inv_unequip_comment_banner_btn",
                        busy = busy,
                        onRemove = { onUnequipCategory(StoreCategory.COMMENT_BANNER) },
                    )
                }
                if (filteredOwned.isEmpty()) {
                    Text(
                        text = "Desbloquea artículos en Catálogo para equiparlos aquí.",
                        style = MaterialTheme.typography.bodySmall,
                        color = KoriPalette.TextSecondary,
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filteredOwned, key = { "inv_${it.itemId}" }) { item ->
                            val equipped = isItemEquipped(item)
                            val canUnequip = equipped && !item.isFreeStarter
                            val isBundle = item.category == StoreCategory.BUNDLE
                            val bundle = item.bundleConfig
                            val itemPlacement = (if (isBundle) bundle.placementConfig else item.placementConfig).clamped()
                            Surface(
                                modifier = Modifier
                                    .width(126.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = !busy) {
                                        if (canUnequip) {
                                            onUnequipCategory(item.category)
                                        } else if (!equipped) {
                                            onEquipOwned(item)
                                        }
                                    }
                                    .testTag("inventory_equip_${item.itemId}"),
                                shape = RoundedCornerShape(16.dp),
                                color = if (equipped) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                                border = BorderStroke(
                                    width = if (equipped) 1.5.dp else 1.dp,
                                    color = if (equipped) presetTheme.primaryAccent else presetTheme.glassBorder,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val isCommentBannerItem = item.category == StoreCategory.COMMENT_BANNER
                                    Box(
                                        modifier = Modifier
                                            .then(
                                                if (isCommentBannerItem) {
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .height(60.dp)
                                                } else {
                                                    Modifier.size(60.dp)
                                                },
                                            )
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = if (isCommentBannerItem) {
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(34.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            } else {
                                                Modifier.fillMaxSize()
                                            },
                                        ) {
                                            ProfileBannerBackdrop(
                                                bannerType = when {
                                                    isBundle && bundle.includeBanner -> bundle.bannerType
                                                    item.category == StoreCategory.BANNER || isCommentBannerItem -> item.mediaType
                                                    else -> ownProfile.bannerType
                                                },
                                                bannerValue = when {
                                                    isBundle && bundle.includeBanner -> bundle.bannerValue
                                                    item.category == StoreCategory.BANNER || isCommentBannerItem -> item.mediaValue
                                                    else -> ownProfile.bannerValue
                                                },
                                                bannerAlignX = when {
                                                    isCommentBannerItem -> itemPlacement.commentBannerAlignX
                                                    item.category == StoreCategory.BANNER || (isBundle && bundle.includeBanner) -> itemPlacement.bannerAlignX
                                                    else -> 0f
                                                },
                                                bannerAlignY = when {
                                                    isCommentBannerItem -> itemPlacement.commentBannerAlignY
                                                    item.category == StoreCategory.BANNER || (isBundle && bundle.includeBanner) -> itemPlacement.bannerAlignY
                                                    else -> 0f
                                                },
                                                bannerZoom = when {
                                                    isCommentBannerItem -> itemPlacement.commentBannerZoom
                                                    item.category == StoreCategory.BANNER || (isBundle && bundle.includeBanner) -> itemPlacement.bannerZoom
                                                    else -> 1f
                                                },
                                                animate = false,
                                                playVideo = false,
                                                commentMode = isCommentBannerItem,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                        if (isBundle || item.category == StoreCategory.AVATAR || item.category == StoreCategory.FRAME) {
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
                                                size = 48.dp,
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
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = when {
                                            canUnequip -> "Equipado • Quitar"
                                            equipped -> "Equipado"
                                            else -> "Equipar"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (equipped) KoriPalette.BadgeEmerald else presetTheme.primaryAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Banner Gradient & Seamless Transition Customizer
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inventory_banner_gradient_card"),
            shape = RoundedCornerShape(22.dp),
            borderColor = if (bannerGradient.enabled) {
                parseHexColorOrFallback(bannerGradient.accentColorHex, presetTheme.primaryAccent).copy(alpha = 0.35f)
            } else {
                presetTheme.glassBorder
            },
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            bannerGradient = bannerGradient.copy(enabled = !bannerGradient.enabled)
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Degradado y fusión del banner",
                            style = MaterialTheme.typography.titleSmall,
                            color = KoriPalette.TextPrimary,
                        )
                        Text(
                            text = if (bannerGradient.enabled) {
                                "Activado • ${bannerGradient.style.label}"
                            } else {
                                "Desactivado: banner limpio sin degradado"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                    com.example.ui.theme.StyledSwitch(
                        checked = bannerGradient.enabled,
                        onCheckedChange = { bannerGradient = bannerGradient.copy(enabled = it) },
                        modifier = Modifier.testTag("gradient_enabled_switch"),
                    )
                }

                AnimatedVisibility(
                    visible = bannerGradient.enabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Quick artistic presets
                Text(
                    text = "Estilos rápidos",
                    style = MaterialTheme.typography.labelMedium,
                    color = KoriPalette.TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StarterCosmeticsCatalog.bannerGradientPresets.forEach { preset ->
                        val active = bannerGradient.style == preset.config.style &&
                            bannerGradient.accentColorHex.equals(preset.config.accentColorHex, ignoreCase = true) &&
                            bannerGradient.midColorHex.equals(preset.config.midColorHex, ignoreCase = true)
                        val pAccent = parseHexColorOrFallback(preset.config.accentColorHex, presetTheme.primaryAccent)
                        val pBottom = parseHexColorOrFallback(preset.config.bottomColorHex, presetTheme.bgBottom)
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    bannerGradient = preset.config.copy(
                                        enabled = true,
                                        foregroundOverlay = bannerGradient.foregroundOverlay,
                                    ).clamped()
                                }
                                .testTag("gradient_preset_${preset.id}"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                            border = BorderStroke(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) pAccent else presetTheme.glassBorder,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Brush.verticalGradient(listOf(pAccent, pBottom)))
                                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                                )
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) KoriPalette.TextPrimary else KoriPalette.TextSecondary,
                                )
                            }
                        }
                    }
                }

                // Pattern style selector
                Text(
                    text = "Forma de transición",
                    style = MaterialTheme.typography.labelMedium,
                    color = KoriPalette.TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BannerGradientStyle.entries.forEach { style ->
                        val active = bannerGradient.style == style
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { bannerGradient = bannerGradient.copy(style = style) }
                                .testTag("gradient_style_${style.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                            border = BorderStroke(1.dp, if (active) presetTheme.primaryAccent else presetTheme.glassBorder),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) presetTheme.onPrimaryAccent else KoriPalette.TextPrimary,
                                )
                            }
                        }
                    }
                }

                com.example.ui.theme.StyledDivider()

                // Color layer selector + Swatches + Full HSV Custom Color Picker
                Text(
                    text = "Colores de cada capa (elige cualquier tono)",
                    style = MaterialTheme.typography.labelMedium,
                    color = KoriPalette.TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GradientColorSlot.entries.forEach { slot ->
                        val selected = activeGradientSlot == slot
                        val slotHex = when (slot) {
                            GradientColorSlot.TOP -> bannerGradient.topColorHex
                            GradientColorSlot.MID -> bannerGradient.midColorHex
                            GradientColorSlot.BOTTOM -> bannerGradient.bottomColorHex
                            GradientColorSlot.ACCENT -> bannerGradient.accentColorHex
                        }
                        val slotColor = parseHexColorOrFallback(slotHex, presetTheme.primaryAccent)
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { activeGradientSlot = slot }
                                .testTag("gradient_slot_${slot.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) presetTheme.primaryAccent else presetTheme.glassBorder,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(slotColor)
                                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                )
                                Text(
                                    text = slot.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) KoriPalette.TextPrimary else KoriPalette.TextSecondary,
                                )
                            }
                        }
                    }
                }

                val currentSlotHex = when (activeGradientSlot) {
                    GradientColorSlot.TOP -> bannerGradient.topColorHex
                    GradientColorSlot.MID -> bannerGradient.midColorHex
                    GradientColorSlot.BOTTOM -> bannerGradient.bottomColorHex
                    GradientColorSlot.ACCENT -> bannerGradient.accentColorHex
                }
                val updateSlotHex: (String) -> Unit = { newHex ->
                    bannerGradient = when (activeGradientSlot) {
                        GradientColorSlot.TOP -> bannerGradient.copy(topColorHex = newHex)
                        GradientColorSlot.MID -> bannerGradient.copy(midColorHex = newHex)
                        GradientColorSlot.BOTTOM -> bannerGradient.copy(bottomColorHex = newHex)
                        GradientColorSlot.ACCENT -> bannerGradient.copy(accentColorHex = newHex)
                    }.clamped()
                }

                ColorSwatchPickerRow(
                    label = "Paleta rápida (${activeGradientSlot.label})",
                    selectedHex = currentSlotHex,
                    onSelectHex = updateSlotHex,
                )

                HsvColorPickerControls(
                    selectedHex = currentSlotHex,
                    onHexChanged = updateSlotHex,
                )

                com.example.ui.theme.StyledDivider()

                LabeledSlider(
                    label = "Alcance del degradado",
                    valueText = "${(bannerGradient.coverage * 100).roundToInt()}%",
                    value = bannerGradient.coverage,
                    valueRange = 0.20f..1.0f,
                    onValueChange = { bannerGradient = bannerGradient.copy(coverage = it) },
                )
                LabeledSlider(
                    label = "Intensidad y opacidad",
                    valueText = "${(bannerGradient.intensity * 100).roundToInt()}%",
                    value = bannerGradient.intensity,
                    valueRange = 0.10f..1.0f,
                    onValueChange = { bannerGradient = bannerGradient.copy(intensity = it) },
                )
                LabeledSlider(
                    label = "Escala del patrón",
                    valueText = "${String.format("%.2f", bannerGradient.patternScale)}x",
                    value = bannerGradient.patternScale,
                    valueRange = 0.5f..1.6f,
                    onValueChange = { bannerGradient = bannerGradient.copy(patternScale = it) },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            bannerGradient = bannerGradient.copy(
                                foregroundOverlay = !bannerGradient.foregroundOverlay,
                            )
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Superponer sobre botones",
                            style = MaterialTheme.typography.labelLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        Text(
                            text = if (bannerGradient.foregroundOverlay) {
                                "Gotas y detalles pasan por encima de los controles"
                            } else {
                                "Desactivado: efecto profundo detrás del contenido"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                    com.example.ui.theme.StyledSwitch(
                        checked = bannerGradient.foregroundOverlay,
                        onCheckedChange = {
                            bannerGradient = bannerGradient.copy(foregroundOverlay = it)
                        },
                        modifier = Modifier.testTag("gradient_foreground_overlay_switch"),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            bannerGradient = bannerGradient.copy(animated = !bannerGradient.animated)
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Animación del degradado",
                            style = MaterialTheme.typography.labelLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        Text(
                            text = "Movimiento sutil en gotas, láser y ondas",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                    com.example.ui.theme.StyledSwitch(
                        checked = bannerGradient.animated,
                        onCheckedChange = { bannerGradient = bannerGradient.copy(animated = it) },
                        modifier = Modifier.testTag("gradient_animated_switch"),
                    )
                }
                    }
                }
            }
        }

        // 4. Live Visual Adjustment Controls (Colors, Independent Profile/Comment Positions, Effects, Audio)
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inventory_adjustments_card"),
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Ajustes finos (${previewMode.label})",
                        style = MaterialTheme.typography.titleSmall,
                        color = KoriPalette.TextPrimary,
                    )
                    if (previewMode == InventoryPreviewMode.COMMENT) {
                        OutlinedButton(
                            onClick = {
                                placementConfig = placementConfig.copy(
                                    commentScale = placementConfig.profileScale,
                                    commentOffsetX = placementConfig.profileOffsetX,
                                    commentOffsetY = placementConfig.profileOffsetY,
                                    commentBannerAlignX = placementConfig.bannerAlignX,
                                    commentBannerAlignY = placementConfig.bannerAlignY,
                                    commentBannerZoom = placementConfig.bannerZoom,
                                ).clamped()
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, presetTheme.glassBorder),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = presetTheme.primaryAccent)
                            Spacer(Modifier.width(4.dp))
                            Text("Copiar de Perfil", style = MaterialTheme.typography.labelSmall, color = presetTheme.primaryAccent)
                        }
                    }
                }

                ColorSwatchPickerRow(
                    label = "Color principal del marco",
                    selectedHex = framePrimaryHex,
                    onSelectHex = { framePrimaryHex = it },
                )
                ColorSwatchPickerRow(
                    label = "Color secundario del marco",
                    selectedHex = frameSecondaryHex,
                    onSelectHex = { frameSecondaryHex = it },
                )

                com.example.ui.theme.StyledDivider()

                if (previewMode == InventoryPreviewMode.PROFILE) {
                    LabeledSlider(
                        label = "Escala del marco (Perfil)",
                        valueText = "${(placementConfig.profileScale * 100).roundToInt()}%",
                        value = placementConfig.profileScale,
                        valueRange = CosmeticPlacementBounds.MIN_FRAME_SCALE..CosmeticPlacementBounds.MAX_FRAME_SCALE,
                        onValueChange = { placementConfig = placementConfig.copy(profileScale = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Posición marco X (Perfil)",
                        valueText = "${(placementConfig.profileOffsetX * 100).roundToInt()}%",
                        value = placementConfig.profileOffsetX,
                        valueRange = -CosmeticPlacementBounds.MAX_FRAME_OFFSET..CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                        onValueChange = { placementConfig = placementConfig.copy(profileOffsetX = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Posición marco Y (Perfil)",
                        valueText = "${(placementConfig.profileOffsetY * 100).roundToInt()}%",
                        value = placementConfig.profileOffsetY,
                        valueRange = -CosmeticPlacementBounds.MAX_FRAME_OFFSET..CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                        onValueChange = { placementConfig = placementConfig.copy(profileOffsetY = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Zoom del banner (Perfil)",
                        valueText = "${String.format("%.2f", placementConfig.bannerZoom)}x",
                        value = placementConfig.bannerZoom,
                        valueRange = CosmeticPlacementBounds.MIN_BANNER_ZOOM..CosmeticPlacementBounds.MAX_BANNER_ZOOM,
                        onValueChange = { placementConfig = placementConfig.copy(bannerZoom = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Encuadre horizontal banner",
                        valueText = "${(placementConfig.bannerAlignX * 100).roundToInt()}%",
                        value = placementConfig.bannerAlignX,
                        valueRange = -1f..1f,
                        onValueChange = { placementConfig = placementConfig.copy(bannerAlignX = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Encuadre vertical banner",
                        valueText = "${(placementConfig.bannerAlignY * 100).roundToInt()}%",
                        value = placementConfig.bannerAlignY,
                        valueRange = -1f..1f,
                        onValueChange = { placementConfig = placementConfig.copy(bannerAlignY = it).clamped() },
                    )
                } else {
                    LabeledSlider(
                        label = "Escala del marco (Comentarios)",
                        valueText = "${(placementConfig.commentScale * 100).roundToInt()}%",
                        value = placementConfig.commentScale,
                        valueRange = CosmeticPlacementBounds.MIN_FRAME_SCALE..CosmeticPlacementBounds.MAX_FRAME_SCALE,
                        onValueChange = { placementConfig = placementConfig.copy(commentScale = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Posición marco X (Comentarios)",
                        valueText = "${(placementConfig.commentOffsetX * 100).roundToInt()}%",
                        value = placementConfig.commentOffsetX,
                        valueRange = -CosmeticPlacementBounds.MAX_FRAME_OFFSET..CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                        onValueChange = { placementConfig = placementConfig.copy(commentOffsetX = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Posición marco Y (Comentarios)",
                        valueText = "${(placementConfig.commentOffsetY * 100).roundToInt()}%",
                        value = placementConfig.commentOffsetY,
                        valueRange = -CosmeticPlacementBounds.MAX_FRAME_OFFSET..CosmeticPlacementBounds.MAX_FRAME_OFFSET,
                        onValueChange = { placementConfig = placementConfig.copy(commentOffsetY = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Zoom del banner (Comentarios)",
                        valueText = "${String.format("%.2f", placementConfig.commentBannerZoom)}x",
                        value = placementConfig.commentBannerZoom,
                        valueRange = CosmeticPlacementBounds.MIN_BANNER_ZOOM..CosmeticPlacementBounds.MAX_BANNER_ZOOM,
                        onValueChange = { placementConfig = placementConfig.copy(commentBannerZoom = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Encuadre banner X (Comentarios)",
                        valueText = "${(placementConfig.commentBannerAlignX * 100).roundToInt()}%",
                        value = placementConfig.commentBannerAlignX,
                        valueRange = -1f..1f,
                        onValueChange = { placementConfig = placementConfig.copy(commentBannerAlignX = it).clamped() },
                    )
                    LabeledSlider(
                        label = "Encuadre banner Y (Comentarios)",
                        valueText = "${(placementConfig.commentBannerAlignY * 100).roundToInt()}%",
                        value = placementConfig.commentBannerAlignY,
                        valueRange = -1f..1f,
                        onValueChange = { placementConfig = placementConfig.copy(commentBannerAlignY = it).clamped() },
                    )
                }

                if (bannerAudio.hasAudio) {
                    com.example.ui.theme.StyledDivider()
                    LabeledSlider(
                        label = "Volumen del sonido de banner (Perfil)",
                        valueText = "${(bannerAudio.volume * 100).roundToInt()}%",
                        value = bannerAudio.volume,
                        valueRange = 0.05f..1.0f,
                        onValueChange = { bannerAudio = bannerAudio.copy(volume = it).clamped() },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { bannerAudio = bannerAudio.copy(loop = !bannerAudio.loop) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Reproducir en bucle (solo Perfil)",
                            style = MaterialTheme.typography.labelLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        com.example.ui.theme.StyledSwitch(
                            checked = bannerAudio.loop,
                            onCheckedChange = { bannerAudio = bannerAudio.copy(loop = it) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            placementConfig = CosmeticPlacementConfig()
                            bannerGradient = BannerGradientConfig()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, presetTheme.glassBorder),
                    ) {
                        Text("Centrar", color = KoriPalette.TextSecondary)
                    }
                    Button(
                        onClick = {
                            val clampedPlacement = placementConfig.clamped()
                            onApplyAdjustments(
                                framePrimaryHex,
                                frameSecondaryHex,
                                clampedPlacement.bannerAlignX,
                                clampedPlacement.bannerAlignY,
                                clampedPlacement.profileScale,
                                bannerGradient.clamped(),
                                clampedPlacement,
                                bannerAudio.clamped(),
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("apply_inventory_adjustments_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = presetTheme.primaryAccent,
                            contentColor = presetTheme.onPrimaryAccent,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Aplicar ajustes", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun InventoryRemovableStatusRow(
    hasActiveItem: Boolean,
    activeTitle: String,
    inactiveTitle: String,
    subtitle: String,
    inactiveContentDescription: String,
    removeButtonTestTag: String,
    busy: Boolean,
    onRemove: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (!hasActiveItem) presetTheme.activePillBg else presetTheme.glassSurfaceElevated)
            .border(
                width = 1.dp,
                color = if (!hasActiveItem) presetTheme.primaryAccent else presetTheme.glassBorder,
                shape = RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (hasActiveItem) activeTitle else inactiveTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (hasActiveItem) KoriPalette.TextPrimary else presetTheme.primaryAccent,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (hasActiveItem) {
            OutlinedButton(
                onClick = onRemove,
                enabled = !busy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(removeButtonTestTag),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                border = BorderStroke(1.dp, KoriPalette.ErrorRed.copy(alpha = 0.5f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = KoriPalette.ErrorRed,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Quitar",
                    color = KoriPalette.ErrorRed,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = inactiveContentDescription,
                tint = presetTheme.primaryAccent,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(20.dp),
            )
        }
    }
}

@Composable
private fun HsvColorPickerControls(
    selectedHex: String,
    onHexChanged: (String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val resolvedColor = parseHexColorOrFallback(selectedHex, presetTheme.primaryAccent)
    val hsv = remember(selectedHex) {
        FloatArray(3).also { out ->
            android.graphics.Color.colorToHSV(resolvedColor.toArgb(), out)
        }
    }
    val hue = hsv[0]
    val sat = hsv[1]
    val value = hsv[2]

    fun emitHsv(h: Float, s: Float, v: Float) {
        val intColor = android.graphics.Color.HSVToColor(floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))
        onHexChanged(String.format("#%06X", 0xFFFFFF and intColor))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(presetTheme.glassSurfaceElevated.copy(alpha = 0.65f))
            .border(1.dp, presetTheme.glassBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Selector cromático libre",
                style = MaterialTheme.typography.labelMedium,
                color = KoriPalette.TextPrimary,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(resolvedColor)
                        .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                )
                Text(
                    text = selectedHex.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = presetTheme.primaryAccent,
                )
            }
        }

        // Spectrum visual reference bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Red,
                            Color.Yellow,
                            Color.Green,
                            Color.Cyan,
                            Color.Blue,
                            Color.Magenta,
                            Color.Red,
                        ),
                    ),
                ),
        )

        LabeledSlider(
            label = "Tono",
            valueText = "${hue.roundToInt()}°",
            value = hue,
            valueRange = 0f..360f,
            onValueChange = { emitHsv(it, sat, value) },
        )
        LabeledSlider(
            label = "Saturación",
            valueText = "${(sat * 100).roundToInt()}%",
            value = sat,
            valueRange = 0f..1f,
            onValueChange = { emitHsv(hue, it, value) },
        )
        LabeledSlider(
            label = "Brillo",
            valueText = "${(value * 100).roundToInt()}%",
            value = value,
            valueRange = 0.03f..1f,
            onValueChange = { emitHsv(hue, sat, it) },
        )
    }
}

@Composable
fun ColorSwatchPickerRow(
    label: String,
    selectedHex: String,
    onSelectHex: (String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = KoriPalette.TextSecondary,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StarterCosmeticsCatalog.swatches.forEach { hex ->
                val color = parseHexColorOrFallback(hex, presetTheme.primaryAccent)
                val selected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onSelectHex(hex) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (selected) 36.dp else 30.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) KoriPalette.TextPrimary else presetTheme.glassBorder,
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = KoriPalette.TextSecondary,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = presetTheme.primaryAccent,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = presetTheme.primaryAccent,
                activeTrackColor = presetTheme.primaryAccent,
                inactiveTrackColor = presetTheme.glassSurfaceElevated,
            ),
        )
    }
}

@Composable
fun StorePurchaseConfirmationDialog(
    item: StoreCosmeticItem,
    availablePoints: Int,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val remaining = (availablePoints - item.pricePoints).coerceAtLeast(0)
    com.example.ui.theme.StyledAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                text = "Confirmar desbloqueo",
                style = MaterialTheme.typography.titleLarge,
                color = KoriPalette.TextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.testTag("confirm_purchase_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${item.category.singularLabel}: ${item.title}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = presetTheme.primaryAccent,
                )
                if (item.description.isNotBlank()) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = KoriPalette.TextSecondary,
                    )
                }
                com.example.ui.theme.StyledDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Costo", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextSecondary)
                    Text("${item.pricePoints} pts", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = KoriPalette.BadgeAmber)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Saldo actual", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextSecondary)
                    Text("$availablePoints pts", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Saldo restante", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextSecondary)
                    Text("$remaining pts", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = KoriPalette.BadgeEmerald)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !busy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_purchase_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = presetTheme.primaryAccent,
                    contentColor = presetTheme.onPrimaryAccent,
                ),
            ) {
                Text("Desbloquear", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, presetTheme.glassBorder),
            ) {
                Text("Cancelar", color = KoriPalette.TextSecondary)
            }
        },
    )
}
