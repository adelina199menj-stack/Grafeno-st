package com.example.ui.components.economy

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.screens.economy.EconomyTab
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.BackdropCaptureState
import com.example.ui.theme.FrostedBackdropOverlay
import com.example.ui.theme.LocalAppDesign

/**
 * Floating translucent top bar for Economía y Prestigio:
 * - Far left: back/exit circular pill (48.dp touch target)
 * - Right: floating pill containing a horizontal scrollable carousel of the 7 sections
 * Adapts to all 5 visual styles: Glassmorphism (optical blur with opaque fallback),
 * Neobrutalismo (flat + hard shadow), Material Design 3 (tonal elevation),
 * Holographic UI (iridescent border), and Obsidian UI (metallic sheen).
 */
@Composable
fun EconomyFloatingHeader(
    activeTab: EconomyTab,
    onSelectTab: (EconomyTab) -> Unit,
    onBack: () -> Unit,
    claimableMissionsCount: Int,
    activeAuctionsCount: Int,
    reduceMotion: Boolean,
    backdropCapture: BackdropCaptureState?,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val listState = rememberLazyListState()
    val tabs = EconomyTab.entries
    val selectedIndex = tabs.indexOf(activeTab).coerceAtLeast(0)

    LaunchedEffect(selectedIndex, reduceMotion) {
        if (reduceMotion) {
            listState.scrollToItem(index = selectedIndex, scrollOffset = -80)
        } else {
            listState.animateScrollToItem(index = selectedIndex, scrollOffset = -80)
        }
    }

    val barShape: Shape = tokens.shapes.dock
    val backShape: Shape = if (tokens.style == AppVisualStyle.NEOBRUTALISM) tokens.shapes.pill else CircleShape
    val itemShape: Shape = tokens.shapes.dockItem

    val outerBorderBrush = remember(
        tokens.style,
        tokens.isDark,
        tokens.colors.floatingGlassBorderTop,
        tokens.colors.floatingGlassBorderBottom,
        tokens.colors.primaryAccent,
        tokens.colors.secondaryAccent,
        tokens.colors.specularTop,
        tokens.colors.specularBottom,
        tokens.colors.border,
    ) {
        when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> Brush.linearGradient(
                colors = listOf(
                    tokens.colors.floatingGlassBorderTop,
                    tokens.colors.floatingGlassBorderBottom,
                ),
            )
            AppVisualStyle.HOLOGRAPHIC -> com.example.ui.theme.buildIridescentBorderBrush(
                primary = tokens.colors.primaryAccent,
                secondary = tokens.colors.secondaryAccent,
                specular = tokens.colors.specularTop,
                isDark = tokens.isDark,
                emphasized = false,
            )
            AppVisualStyle.OBSIDIAN -> com.example.ui.theme.buildMetallicBorderBrush(
                specular = tokens.colors.specularTop,
                border = tokens.colors.border,
                bottom = tokens.colors.specularBottom,
                accent = tokens.colors.primaryAccent,
                isDark = tokens.isDark,
                emphasized = false,
            )
            AppVisualStyle.NEOBRUTALISM, AppVisualStyle.MATERIAL_3 -> Brush.linearGradient(
                colors = listOf(tokens.colors.border, tokens.colors.border),
            )
        }
    }

    val glassSheenBrush = remember(tokens.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (tokens.isDark) 0.12f else 0.42f),
                Color.Transparent,
            ),
        )
    }

    val hasBlur = backdropCapture?.layer != null
    val containerTint = remember(tokens.style, tokens.isDark, tokens.colors.floatingGlassTint, hasBlur) {
        when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> tokens.colors.floatingGlassTint.copy(
                alpha = if (hasBlur) {
                    if (tokens.isDark) 0.62f else 0.68f
                } else {
                    if (tokens.isDark) 0.92f else 0.95f
                },
            )
            AppVisualStyle.NEOBRUTALISM -> tokens.colors.floatingGlassTint
            AppVisualStyle.MATERIAL_3 -> tokens.colors.floatingGlassTint.copy(alpha = 0.92f)
            AppVisualStyle.HOLOGRAPHIC -> tokens.colors.floatingGlassTint
            AppVisualStyle.OBSIDIAN -> tokens.colors.floatingGlassTint
        }
    }

    val activeBorderBrush = remember(
        tokens.style,
        tokens.isDark,
        tokens.colors.activePillBorder,
        tokens.colors.primaryAccent,
        tokens.colors.secondaryAccent,
        tokens.colors.specularTop,
        tokens.colors.specularBottom,
        tokens.colors.border,
    ) {
        when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> Brush.linearGradient(
                colors = listOf(
                    tokens.colors.activePillBorder,
                    tokens.colors.primaryAccent.copy(alpha = 0.25f),
                ),
            )
            AppVisualStyle.HOLOGRAPHIC -> com.example.ui.theme.buildIridescentBorderBrush(
                primary = tokens.colors.primaryAccent,
                secondary = tokens.colors.secondaryAccent,
                specular = tokens.colors.specularTop,
                isDark = tokens.isDark,
                emphasized = true,
            )
            AppVisualStyle.OBSIDIAN -> com.example.ui.theme.buildMetallicBorderBrush(
                specular = tokens.colors.specularTop,
                border = tokens.colors.borderStrong,
                bottom = tokens.colors.specularBottom,
                accent = tokens.colors.primaryAccent,
                isDark = tokens.isDark,
                emphasized = true,
            )
            AppVisualStyle.NEOBRUTALISM -> Brush.linearGradient(
                colors = listOf(tokens.colors.border, tokens.colors.border),
            )
            AppVisualStyle.MATERIAL_3 -> Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.Transparent),
            )
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = 760.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Left floating back/exit button
        FloatingBackButton(
            onClick = onBack,
            shape = backShape,
            tintColor = containerTint,
            borderBrush = outerBorderBrush,
            extraOverlay = glassSheenBrush,
            backdropCapture = backdropCapture,
            reduceMotion = reduceMotion,
        )

        // Right floating translucent carousel pill
        var pillOrigin by remember { mutableStateOf(Offset.Unspecified) }
        val pillShadowMod = remember(
            tokens.style,
            tokens.colors.shadowColor,
            tokens.elevation.dockShadowElevation,
            barShape,
        ) {
            when (tokens.style) {
                AppVisualStyle.NEOBRUTALISM -> Modifier
                    .padding(end = 3.dp, bottom = 3.dp)
                    .drawBehind {
                        drawRoundRect(
                            color = tokens.colors.shadowColor,
                            topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        )
                    }
                else -> Modifier.shadow(
                    elevation = tokens.elevation.dockShadowElevation,
                    shape = barShape,
                    ambientColor = tokens.colors.shadowColor,
                    spotColor = tokens.colors.shadowColor,
                    clip = false,
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .then(pillShadowMod)
                .onGloballyPositioned { coords ->
                    if (tokens.elevation.useOpticalBlur) {
                        val pos = coords.positionInWindow()
                        if (pillOrigin != pos) pillOrigin = pos
                    }
                }
                .clip(barShape),
        ) {
            if (tokens.style == AppVisualStyle.GLASSMORPHISM) {
                FrostedBackdropOverlay(
                    backdropLayer = backdropCapture?.layer,
                    rootOriginInWindow = backdropCapture?.rootOriginProvider ?: { Offset.Unspecified },
                    targetOriginInWindow = { pillOrigin },
                    tintColor = containerTint,
                    borderBrush = outerBorderBrush,
                    borderWidth = 1.dp,
                    shape = barShape,
                    extraOverlay = glassSheenBrush,
                )
            } else if (tokens.style == AppVisualStyle.HOLOGRAPHIC) {
                val holoSheen = com.example.ui.theme.rememberHolographicSheenBrush(subtle = true)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(containerTint, barShape)
                        .background(holoSheen, barShape)
                        .border(
                            width = tokens.elevation.borderWidth,
                            brush = outerBorderBrush,
                            shape = barShape,
                        ),
                )
            } else if (tokens.style == AppVisualStyle.OBSIDIAN) {
                val obsidianSheen = com.example.ui.theme.rememberObsidianSurfaceSheenBrush(elevated = true)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(containerTint, barShape)
                        .background(obsidianSheen, barShape)
                        .border(
                            width = tokens.elevation.borderWidth,
                            brush = outerBorderBrush,
                            shape = barShape,
                        ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(containerTint, barShape)
                        .border(
                            width = tokens.elevation.borderWidth,
                            brush = outerBorderBrush,
                            shape = barShape,
                        ),
                )
            }

            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("economy_floating_carousel"),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(tabs, key = { _, tab -> tab.name }) { _, tab ->
                    val isSelected = tab == activeTab
                    val badgeDot = when (tab) {
                        EconomyTab.MISSIONS -> claimableMissionsCount > 0
                        EconomyTab.AUCTIONS -> activeAuctionsCount > 0
                        else -> false
                    }
                    EconomyCarouselPillItem(
                        tab = tab,
                        isSelected = isSelected,
                        showBadgeDot = badgeDot,
                        shape = itemShape,
                        activeBorderBrush = activeBorderBrush,
                        reduceMotion = reduceMotion,
                        onClick = { onSelectTab(tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingBackButton(
    onClick: () -> Unit,
    shape: Shape,
    tintColor: Color,
    borderBrush: Brush,
    extraOverlay: Brush,
    backdropCapture: BackdropCaptureState?,
    reduceMotion: Boolean,
) {
    val tokens = LocalAppDesign.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var origin by remember { mutableStateOf(Offset.Unspecified) }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) tokens.motion.pressScale else 1f,
        animationSpec = if (reduceMotion) snap() else tokens.motion.spatialFastSpec,
        label = "econ_back_scale",
    )
    val neoShift by animateDpAsState(
        targetValue = if (isPressed && tokens.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 0.dp,
        animationSpec = if (reduceMotion) snap() else tokens.motion.spatialDefaultDpSpec,
        label = "econ_back_neo_shift",
    )

    val shadowMod = remember(
        tokens.style,
        tokens.colors.shadowColor,
        tokens.elevation.dockShadowElevation,
        shape,
    ) {
        when (tokens.style) {
            AppVisualStyle.NEOBRUTALISM -> Modifier
                .padding(end = 3.dp, bottom = 3.dp)
                .drawBehind {
                    drawRoundRect(
                        color = tokens.colors.shadowColor,
                        topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                        size = size,
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                }
            else -> Modifier.shadow(
                elevation = tokens.elevation.dockShadowElevation,
                shape = shape,
                ambientColor = tokens.colors.shadowColor,
                spotColor = tokens.colors.shadowColor,
                clip = false,
            )
        }
    }

    Box(
        modifier = Modifier
            .size(56.dp)
            .then(shadowMod)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .offset(x = neoShift, y = neoShift)
            .onGloballyPositioned { coords ->
                if (tokens.elevation.useOpticalBlur) {
                    val pos = coords.positionInWindow()
                    if (origin != pos) origin = pos
                }
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = if (tokens.motion.useRipple) ripple() else null,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag("economy_hub_back_button")
            .semantics { contentDescription = "Volver" },
        contentAlignment = Alignment.Center,
    ) {
        if (tokens.style == AppVisualStyle.GLASSMORPHISM) {
            FrostedBackdropOverlay(
                backdropLayer = backdropCapture?.layer,
                rootOriginInWindow = backdropCapture?.rootOriginProvider ?: { Offset.Unspecified },
                targetOriginInWindow = { origin },
                tintColor = tintColor,
                borderBrush = borderBrush,
                borderWidth = 1.dp,
                shape = shape,
                extraOverlay = extraOverlay,
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(tintColor, shape)
                    .border(
                        width = tokens.elevation.borderWidth,
                        brush = borderBrush,
                        shape = shape,
                    ),
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Volver",
            tint = tokens.colors.textPrimary,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun EconomyCarouselPillItem(
    tab: EconomyTab,
    isSelected: Boolean,
    showBadgeDot: Boolean,
    shape: Shape,
    activeBorderBrush: Brush,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalAppDesign.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val targetTint = when {
        isSelected && tokens.style == AppVisualStyle.NEOBRUTALISM -> tokens.colors.onPrimaryAccent
        isSelected -> tokens.colors.primaryAccent
        else -> tokens.colors.textSecondary
    }
    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 180),
        label = "econ_tab_tint",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) tokens.motion.pressScale else 1f,
        animationSpec = if (reduceMotion) snap() else tokens.motion.spatialFastSpec,
        label = "econ_tab_scale",
    )
    val selectedBg = if (tokens.style == AppVisualStyle.NEOBRUTALISM) {
        tokens.colors.primaryAccent
    } else {
        tokens.colors.activePillBg
    }

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .then(
                if (isSelected) {
                    Modifier
                        .background(selectedBg, shape)
                        .border(
                            width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 1.dp,
                            brush = activeBorderBrush,
                            shape = shape,
                        )
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = if (tokens.motion.useRipple) ripple() else null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { selected = isSelected }
            .testTag("economy_tab_${tab.name.lowercase()}")
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isSelected || tokens.style == AppVisualStyle.NEOBRUTALISM) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Medium
                    },
                ),
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected && tokens.style == AppVisualStyle.NEOBRUTALISM) {
                                tokens.colors.onPrimaryAccent
                            } else {
                                tokens.colors.badgeEmerald
                            },
                        ),
                )
            }
        }
    }
}
