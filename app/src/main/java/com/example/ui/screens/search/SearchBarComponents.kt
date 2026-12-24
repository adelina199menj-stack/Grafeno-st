package com.example.ui.screens.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.BackdropCaptureState
import com.example.ui.theme.FrostedBackdropOverlay
import com.example.ui.theme.LocalAppDesign

private val SearchBarHeight: Dp = 52.dp

/**
 * Search bar input adapted to all 3 visual styles:
 * - Glassmorphism: true see-through frosted glass pill (CircleShape) with real-time backdrop blur.
 * - Neobrutalism: crisp low-radius bar with thick border and hard offset shadow.
 * - Material 3: clean tonal pill with subtle elevation and focus accent border.
 */
@Composable
fun AdaptiveSearchPillBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    placeholder: String,
    backdropCapture: BackdropCaptureState?,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    var originInWindow by remember { mutableStateOf(Offset.Unspecified) }

    val shape: Shape = when (tokens.style) {
        AppVisualStyle.GLASSMORPHISM -> CircleShape
        AppVisualStyle.NEOBRUTALISM -> tokens.shapes.input
        AppVisualStyle.MATERIAL_3 -> CircleShape
        AppVisualStyle.HOLOGRAPHIC -> tokens.shapes.input
        AppVisualStyle.OBSIDIAN -> tokens.shapes.input
    }

    val borderColor by animateColorAsState(
        targetValue = when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> if (isFocused) c.primaryAccent else c.floatingGlassBorderTop
            AppVisualStyle.NEOBRUTALISM -> if (isFocused) c.primaryAccent else c.border
            AppVisualStyle.MATERIAL_3 -> if (isFocused) c.primaryAccent else c.border.copy(alpha = 0.72f)
            AppVisualStyle.HOLOGRAPHIC -> if (isFocused) c.primaryAccent else c.border
            AppVisualStyle.OBSIDIAN -> if (isFocused) c.primaryAccent else c.border
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "search_pill_border",
    )

    val borderWidth = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> if (isFocused) tokens.elevation.borderWidthSelected else tokens.elevation.borderWidth
        AppVisualStyle.GLASSMORPHISM -> if (isFocused) 1.5.dp else 1.dp
        AppVisualStyle.MATERIAL_3 -> if (isFocused) 1.5.dp else 1.dp
        AppVisualStyle.HOLOGRAPHIC -> if (isFocused) tokens.elevation.borderWidthSelected else tokens.elevation.borderWidth
        AppVisualStyle.OBSIDIAN -> if (isFocused) tokens.elevation.borderWidthSelected else tokens.elevation.borderWidth
    }

    val hasRealtimeBlur = backdropCapture?.layer != null
    val glassTint = c.floatingGlassTint.copy(
        alpha = if (hasRealtimeBlur) {
            if (tokens.isDark) 0.56f else 0.62f
        } else {
            if (tokens.isDark) 0.84f else 0.90f
        },
    )

    val glassSheen = remember(tokens.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (tokens.isDark) 0.16f else 0.54f),
                Color.Transparent,
                Color.Black.copy(alpha = if (tokens.isDark) 0.12f else 0.03f),
            ),
        )
    }

    val glassBorderBrush = remember(isFocused, borderColor, c.floatingGlassBorderBottom, c.primaryAccent, tokens.isDark) {
        if (isFocused) {
            Brush.verticalGradient(
                colors = listOf(
                    c.primaryAccent.copy(alpha = 0.92f),
                    c.primaryAccent.copy(alpha = 0.45f),
                ),
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    c.floatingGlassBorderTop.copy(alpha = if (tokens.isDark) 0.62f else 0.95f),
                    c.floatingGlassBorderBottom.copy(alpha = if (tokens.isDark) 0.22f else 0.45f),
                ),
            )
        }
    }

    val iconTint by animateColorAsState(
        targetValue = if (isFocused || query.isNotEmpty()) c.primaryAccent else c.textSecondary,
        animationSpec = tokens.motion.colorEffectSpec,
        label = "search_icon_tint",
    )

    val neoShadowOffset = 3.dp
    val shadowModifier = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> Modifier
            .padding(end = neoShadowOffset, bottom = neoShadowOffset)
            .drawBehind {
                val r = 4.dp.toPx()
                drawRoundRect(
                    color = c.shadowColor,
                    topLeft = Offset(neoShadowOffset.toPx(), neoShadowOffset.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(r, r),
                )
            }
        AppVisualStyle.GLASSMORPHISM -> Modifier.shadow(
            elevation = if (isFocused) 14.dp else 9.dp,
            shape = shape,
            ambientColor = if (isFocused) c.primaryAccent.copy(alpha = 0.35f) else c.shadowColor,
            spotColor = if (isFocused) c.primaryAccent.copy(alpha = 0.32f) else c.shadowColor,
            clip = false,
        )
        AppVisualStyle.MATERIAL_3 -> Modifier.shadow(
            elevation = if (isFocused) 4.dp else 1.5.dp,
            shape = shape,
            ambientColor = c.shadowColor,
            spotColor = c.shadowColor,
            clip = false,
        )
        AppVisualStyle.HOLOGRAPHIC -> Modifier.shadow(
            elevation = if (isFocused) 12.dp else 5.dp,
            shape = shape,
            ambientColor = if (isFocused) c.primaryAccent.copy(alpha = 0.42f) else c.shadowColor,
            spotColor = if (isFocused) c.secondaryAccent.copy(alpha = 0.34f) else c.shadowColor,
            clip = false,
        )
        AppVisualStyle.OBSIDIAN -> Modifier.shadow(
            elevation = if (isFocused) 6.dp else 3.dp,
            shape = shape,
            ambientColor = c.shadowColor,
            spotColor = c.shadowColor,
            clip = false,
        )
    }

    Box(
        modifier = modifier
            .height(SearchBarHeight + if (tokens.style == AppVisualStyle.NEOBRUTALISM) neoShadowOffset else 0.dp)
            .then(shadowModifier)
            .onGloballyPositioned { coords ->
                if (tokens.elevation.useOpticalBlur) {
                    val pos = coords.positionInWindow()
                    if (originInWindow != pos) originInWindow = pos
                }
            }
            .clip(shape),
    ) {
        when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> {
                FrostedBackdropOverlay(
                    backdropLayer = backdropCapture?.layer,
                    rootOriginInWindow = backdropCapture?.rootOriginProvider ?: { Offset.Unspecified },
                    targetOriginInWindow = { originInWindow },
                    tintColor = glassTint,
                    borderBrush = glassBorderBrush,
                    borderWidth = borderWidth,
                    shape = shape,
                    extraOverlay = glassSheen,
                )
            }
            AppVisualStyle.NEOBRUTALISM -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(c.surfaceElevated, shape)
                        .border(borderWidth, borderColor, shape),
                )
            }
            AppVisualStyle.MATERIAL_3 -> {
                val containerBg by animateColorAsState(
                    targetValue = if (isFocused) c.surfaceElevated else c.surfaceContainerHigh,
                    animationSpec = tokens.motion.colorEffectSpec,
                    label = "search_m3_bg",
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(containerBg, shape)
                        .border(borderWidth, borderColor, shape),
                )
            }
            AppVisualStyle.HOLOGRAPHIC -> {
                val holoBorder = com.example.ui.theme.rememberIridescentBorderBrush(
                    isFocused = isFocused,
                )
                val holoSheen = com.example.ui.theme.rememberHolographicSheenBrush(
                    subtle = !isFocused,
                )
                val containerBg by animateColorAsState(
                    targetValue = if (isFocused) c.surfaceElevated else c.surface,
                    animationSpec = tokens.motion.colorEffectSpec,
                    label = "search_holo_bg",
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(containerBg, shape)
                        .background(holoSheen, shape)
                        .border(borderWidth, holoBorder, shape),
                )
            }
            AppVisualStyle.OBSIDIAN -> {
                val metallicBorder = com.example.ui.theme.rememberMetallicBorderBrush(
                    isFocused = isFocused,
                )
                val obsidianSheen = com.example.ui.theme.rememberObsidianSurfaceSheenBrush(
                    elevated = isFocused,
                )
                val containerBg by animateColorAsState(
                    targetValue = if (isFocused) c.surfaceElevated else c.surface,
                    animationSpec = tokens.motion.colorEffectSpec,
                    label = "search_obsidian_bg",
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(containerBg, shape)
                        .background(obsidianSheen, shape)
                        .border(borderWidth, metallicBorder, shape),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary.copy(
                            alpha = if (tokens.style == AppVisualStyle.GLASSMORPHISM) 0.88f else 0.92f,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input"),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = c.textPrimary,
                        fontWeight = if (tokens.style == AppVisualStyle.NEOBRUTALISM) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    cursorBrush = SolidColor(c.primaryAccent),
                    interactionSource = interactionSource,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                )
            }

            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn() + scaleIn(initialScale = 0.72f),
                exit = fadeOut() + scaleOut(targetScale = 0.72f),
            ) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("search_clear_query"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Limpiar texto",
                        tint = c.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Filter drawer toggle button styled cohesively with the search bar in all 3 visual modes.
 * Keeps a clear filter glyph (Tune) that transitions to Close when expanded and displays
 * a crisp active filter count badge.
 */
@Composable
fun AdaptiveFilterToggleButton(
    isExpanded: Boolean,
    activeFilterCount: Int,
    onClick: () -> Unit,
    backdropCapture: BackdropCaptureState?,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val isActive = isExpanded || activeFilterCount > 0
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var originInWindow by remember { mutableStateOf(Offset.Unspecified) }

    val shape: Shape = when (tokens.style) {
        AppVisualStyle.GLASSMORPHISM -> CircleShape
        AppVisualStyle.NEOBRUTALISM -> tokens.shapes.input
        AppVisualStyle.MATERIAL_3 -> CircleShape
        AppVisualStyle.HOLOGRAPHIC -> tokens.shapes.input
        AppVisualStyle.OBSIDIAN -> tokens.shapes.input
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) tokens.motion.pressScale else 1f,
        animationSpec = tokens.motion.spatialFastSpec,
        label = "filter_btn_scale",
    )

    val neoShadowOffset = 3.dp
    val neoPressOffset by animateDpAsState(
        targetValue = if (isPressed && tokens.style == AppVisualStyle.NEOBRUTALISM) neoShadowOffset else 0.dp,
        animationSpec = tokens.motion.spatialDefaultDpSpec,
        label = "filter_btn_neo_offset",
    )

    val hasRealtimeBlur = backdropCapture?.layer != null
    val tintBg by animateColorAsState(
        targetValue = when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> when {
                isExpanded -> c.primaryAccent.copy(alpha = if (tokens.isDark) 0.28f else 0.24f)
                activeFilterCount > 0 -> c.primaryAccent.copy(alpha = if (tokens.isDark) 0.20f else 0.16f)
                tokens.isDark -> c.floatingGlassTint.copy(alpha = if (hasRealtimeBlur) 0.56f else 0.84f)
                else -> c.floatingGlassTint.copy(alpha = if (hasRealtimeBlur) 0.62f else 0.90f)
            }
            AppVisualStyle.NEOBRUTALISM -> when {
                isExpanded -> c.primaryAccent
                activeFilterCount > 0 -> c.activePillBg
                else -> c.surfaceElevated
            }
            AppVisualStyle.MATERIAL_3 -> when {
                isExpanded -> c.primaryAccent
                activeFilterCount > 0 -> c.activePillBg
                else -> c.surfaceContainerHigh
            }
            AppVisualStyle.HOLOGRAPHIC -> when {
                isExpanded -> c.primaryAccent
                activeFilterCount > 0 -> c.activePillBg
                else -> c.surface
            }
            AppVisualStyle.OBSIDIAN -> when {
                isExpanded -> c.primaryAccent
                activeFilterCount > 0 -> c.activePillBg
                else -> c.surface
            }
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "filter_btn_bg",
    )

    val iconTint by animateColorAsState(
        targetValue = when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> if (isActive) c.primaryAccent else c.textPrimary
            AppVisualStyle.NEOBRUTALISM -> if (isExpanded) c.onPrimaryAccent else c.textPrimary
            AppVisualStyle.MATERIAL_3 -> if (isExpanded) c.onPrimaryAccent else if (activeFilterCount > 0) c.primaryAccent else c.textPrimary
            AppVisualStyle.HOLOGRAPHIC -> if (isExpanded) c.onPrimaryAccent else if (activeFilterCount > 0) c.accentText else c.textPrimary
            AppVisualStyle.OBSIDIAN -> if (isExpanded) c.onPrimaryAccent else if (activeFilterCount > 0) c.accentText else c.textPrimary
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "filter_btn_icon_tint",
    )

    val borderBrush = remember(tokens.style, tokens.isDark, isActive, isExpanded, c) {
        when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> if (isActive) {
                Brush.verticalGradient(
                    colors = listOf(
                        c.primaryAccent.copy(alpha = 0.90f),
                        c.primaryAccent.copy(alpha = 0.40f),
                    ),
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        c.floatingGlassBorderTop.copy(alpha = if (tokens.isDark) 0.62f else 0.95f),
                        c.floatingGlassBorderBottom.copy(alpha = if (tokens.isDark) 0.22f else 0.45f),
                    ),
                )
            }
            AppVisualStyle.NEOBRUTALISM -> SolidColor(c.border)
            AppVisualStyle.MATERIAL_3 -> SolidColor(
                if (isExpanded) Color.Transparent
                else if (activeFilterCount > 0) c.primaryAccent.copy(alpha = 0.48f)
                else c.border.copy(alpha = 0.5f),
            )
            AppVisualStyle.HOLOGRAPHIC -> com.example.ui.theme.buildIridescentBorderBrush(
                primary = c.primaryAccent,
                secondary = c.secondaryAccent,
                specular = c.specularTop,
                isDark = tokens.isDark,
                emphasized = isActive,
            )
            AppVisualStyle.OBSIDIAN -> com.example.ui.theme.buildMetallicBorderBrush(
                specular = c.specularTop,
                border = c.border,
                bottom = c.specularBottom,
                accent = c.primaryAccent,
                isDark = tokens.isDark,
                emphasized = isActive,
            )
        }
    }

    val accessibilityLabel = buildString {
        append(if (isExpanded) "Ocultar filtros del catálogo" else "Mostrar filtros del catálogo")
        if (activeFilterCount > 0) append(" ($activeFilterCount activos)")
    }

    val badgeShape: Shape = if (tokens.style == AppVisualStyle.NEOBRUTALISM) RoundedCornerShape(4.dp) else CircleShape
    val showBadge = activeFilterCount > 0 && !isExpanded

    Box(
        modifier = modifier
            .size(
                width = SearchBarHeight + if (tokens.style == AppVisualStyle.NEOBRUTALISM) neoShadowOffset else 0.dp,
                height = SearchBarHeight + if (tokens.style == AppVisualStyle.NEOBRUTALISM) neoShadowOffset else 0.dp,
            ),
    ) {
        val shadowDraw = when (tokens.style) {
            AppVisualStyle.NEOBRUTALISM -> Modifier.drawBehind {
                val r = 4.dp.toPx()
                drawRoundRect(
                    color = c.shadowColor,
                    topLeft = Offset(neoShadowOffset.toPx(), neoShadowOffset.toPx()),
                    size = androidx.compose.ui.geometry.Size(
                        SearchBarHeight.toPx(),
                        SearchBarHeight.toPx(),
                    ),
                    cornerRadius = CornerRadius(r, r),
                )
            }
            AppVisualStyle.GLASSMORPHISM -> Modifier.shadow(
                elevation = if (isActive) 12.dp else 9.dp,
                shape = shape,
                ambientColor = if (isActive) c.primaryAccent.copy(alpha = 0.30f) else c.shadowColor,
                spotColor = if (isActive) c.primaryAccent.copy(alpha = 0.30f) else c.shadowColor,
                clip = false,
            )
            AppVisualStyle.MATERIAL_3 -> Modifier.shadow(
                elevation = if (isExpanded) 4.dp else 1.5.dp,
                shape = shape,
                ambientColor = c.shadowColor,
                spotColor = c.shadowColor,
                clip = false,
            )
            AppVisualStyle.HOLOGRAPHIC -> Modifier.shadow(
                elevation = if (isActive) 10.dp else 5.dp,
                shape = shape,
                ambientColor = if (isActive) c.primaryAccent.copy(alpha = 0.34f) else c.shadowColor,
                spotColor = if (isActive) c.secondaryAccent.copy(alpha = 0.28f) else c.shadowColor,
                clip = false,
            )
            AppVisualStyle.OBSIDIAN -> Modifier.shadow(
                elevation = if (isActive) 5.dp else 3.dp,
                shape = shape,
                ambientColor = c.shadowColor,
                spotColor = c.shadowColor,
                clip = false,
            )
        }

        Box(
            modifier = Modifier
                .size(SearchBarHeight)
                .then(shadowDraw)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .offset(x = neoPressOffset, y = neoPressOffset)
                .onGloballyPositioned { coords ->
                    if (tokens.elevation.useOpticalBlur) {
                        val pos = coords.positionInWindow()
                        if (originInWindow != pos) originInWindow = pos
                    }
                }
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = if (tokens.motion.useRipple) ripple() else null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = accessibilityLabel }
                .testTag("search_filters_toggle"),
            contentAlignment = Alignment.Center,
        ) {
            when (tokens.style) {
                AppVisualStyle.GLASSMORPHISM -> {
                    FrostedBackdropOverlay(
                        backdropLayer = backdropCapture?.layer,
                        rootOriginInWindow = backdropCapture?.rootOriginProvider ?: { Offset.Unspecified },
                        targetOriginInWindow = { originInWindow },
                        tintColor = tintBg,
                        borderBrush = borderBrush,
                        borderWidth = if (isActive) 1.5.dp else 1.dp,
                        shape = shape,
                        extraOverlay = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (tokens.isDark) 0.16f else 0.52f),
                                Color.Transparent,
                            ),
                        ),
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(tintBg, shape)
                            .border(
                                width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) tokens.elevation.borderWidth else 1.dp,
                                brush = borderBrush,
                                shape = shape,
                            ),
                    )
                }
            }

            AnimatedContent(
                targetState = isExpanded,
                transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.72f))
                        .togetherWith(fadeOut() + scaleOut(targetScale = 0.72f))
                },
                label = "filter_btn_glyph",
            ) { expanded ->
                Icon(
                    imageVector = if (expanded) Icons.Rounded.Close else Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = showBadge,
            enter = fadeIn() + scaleIn(initialScale = 0.6f),
            exit = fadeOut() + scaleOut(targetScale = 0.6f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(
                    x = if (tokens.style == AppVisualStyle.NEOBRUTALISM) (-neoShadowOffset + 2.dp) else 2.dp,
                    y = (-2).dp,
                ),
        ) {
            Box(
                modifier = Modifier
                    .background(c.primaryAccent, badgeShape)
                    .border(
                        width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 1.5.dp else 1.5.dp,
                        color = if (tokens.style == AppVisualStyle.NEOBRUTALISM) c.border else c.bgTop,
                        shape = badgeShape,
                    )
                    .padding(horizontal = 5.5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = activeFilterCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                    color = c.onPrimaryAccent,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Collapsible filter drawer container adapted to all 3 visual styles with real-time
 * frosted optical blur under Glassmorphism.
 */
@Composable
fun SearchFilterPanelContainer(
    backdropCapture: BackdropCaptureState?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    var originInWindow by remember { mutableStateOf(Offset.Unspecified) }
    val shape: Shape = when (tokens.style) {
        AppVisualStyle.GLASSMORPHISM -> RoundedCornerShape(24.dp)
        AppVisualStyle.NEOBRUTALISM -> tokens.shapes.panel
        AppVisualStyle.MATERIAL_3 -> tokens.shapes.panel
        AppVisualStyle.HOLOGRAPHIC -> tokens.shapes.panel
        AppVisualStyle.OBSIDIAN -> tokens.shapes.panel
    }

    val neoShadow = 4.dp
    val outerModifier = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> modifier
            .padding(end = neoShadow, bottom = neoShadow)
            .drawBehind {
                val r = 6.dp.toPx()
                drawRoundRect(
                    color = c.shadowColor,
                    topLeft = Offset(neoShadow.toPx(), neoShadow.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(r, r),
                )
            }
        AppVisualStyle.GLASSMORPHISM -> modifier.shadow(
            elevation = 12.dp,
            shape = shape,
            ambientColor = c.shadowColor,
            spotColor = c.shadowColor,
            clip = false,
        )
        AppVisualStyle.MATERIAL_3 -> modifier.shadow(
            elevation = 2.dp,
            shape = shape,
            ambientColor = c.shadowColor,
            spotColor = c.shadowColor,
            clip = false,
        )
        AppVisualStyle.HOLOGRAPHIC -> modifier.shadow(
            elevation = 10.dp,
            shape = shape,
            ambientColor = c.primaryAccent.copy(alpha = 0.20f),
            spotColor = c.secondaryAccent.copy(alpha = 0.18f),
            clip = false,
        )
        AppVisualStyle.OBSIDIAN -> modifier.shadow(
            elevation = 5.dp,
            shape = shape,
            ambientColor = c.shadowColor,
            spotColor = c.shadowColor,
            clip = false,
        )
    }

    Box(
        modifier = outerModifier
            .onGloballyPositioned { coords ->
                if (tokens.elevation.useOpticalBlur) {
                    val pos = coords.positionInWindow()
                    if (originInWindow != pos) originInWindow = pos
                }
            }
            .clip(shape),
    ) {
        when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> {
                val hasRealtimeBlur = backdropCapture?.layer != null
                FrostedBackdropOverlay(
                    backdropLayer = backdropCapture?.layer,
                    rootOriginInWindow = backdropCapture?.rootOriginProvider ?: { Offset.Unspecified },
                    targetOriginInWindow = { originInWindow },
                    tintColor = c.surfaceElevated.copy(
                        alpha = if (hasRealtimeBlur) {
                            if (tokens.isDark) 0.66f else 0.72f
                        } else {
                            if (tokens.isDark) 0.92f else 0.94f
                        },
                    ),
                    borderBrush = Brush.verticalGradient(
                        colors = listOf(
                            c.floatingGlassBorderTop.copy(alpha = if (tokens.isDark) 0.56f else 0.92f),
                            c.floatingGlassBorderBottom.copy(alpha = if (tokens.isDark) 0.18f else 0.36f),
                        ),
                    ),
                    borderWidth = 1.dp,
                    shape = shape,
                    extraOverlay = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (tokens.isDark) 0.10f else 0.38f),
                            Color.Transparent,
                        ),
                    ),
                )
            }
            AppVisualStyle.NEOBRUTALISM -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(c.surface, shape)
                        .border(tokens.elevation.borderWidth, c.border, shape),
                )
            }
            AppVisualStyle.MATERIAL_3 -> {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(c.surfaceElevated, shape)
                        .border(tokens.elevation.borderWidth, c.border.copy(alpha = 0.55f), shape),
                )
            }
            AppVisualStyle.HOLOGRAPHIC -> {
                val holoBorder = com.example.ui.theme.rememberIridescentBorderBrush(isSelected = true)
                val holoSheen = com.example.ui.theme.rememberHolographicSheenBrush(subtle = true)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(c.surfaceElevated.copy(alpha = if (tokens.isDark) 0.94f else 0.96f), shape)
                        .background(holoSheen, shape)
                        .border(tokens.elevation.borderWidth, holoBorder, shape),
                )
            }
            AppVisualStyle.OBSIDIAN -> {
                val metallicBorder = com.example.ui.theme.rememberMetallicBorderBrush(isSelected = false)
                val obsidianSheen = com.example.ui.theme.rememberObsidianSurfaceSheenBrush(elevated = true)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(c.surfaceElevated, shape)
                        .background(obsidianSheen, shape)
                        .border(tokens.elevation.borderWidth, metallicBorder, shape),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            content = content,
        )
    }
}
