package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Adapts arbitrary container rounded shapes to the active style's geometry
 * while preserving explicit token shapes and CircleShape for avatars/icon buttons.
 */
@Composable
fun adaptShapeForStyle(shape: Shape): Shape {
    val tokens = LocalAppDesign.current
    if (shape === CircleShape) return CircleShape
    val s = tokens.shapes
    // Keep explicit token instances untouched
    if (
        shape === s.card ||
        shape === s.cardCompact ||
        shape === s.panel ||
        shape === s.sheet ||
        shape === s.dialog ||
        shape === s.notification ||
        shape === s.dropdown ||
        shape === s.input ||
        shape === s.badge ||
        shape === s.dock ||
        shape === s.dockItem ||
        shape === s.pill ||
        shape === s.button ||
        shape === s.chip
    ) {
        return shape
    }
    return when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> if (shape is RoundedCornerShape) s.card else shape
        else -> shape
    }
}

@Composable
fun styleBorderBrush(
    baseColor: Color,
    isSelected: Boolean = false,
): Brush {
    val tokens = LocalAppDesign.current
    return remember(
        tokens.style,
        tokens.isDark,
        tokens.colors.specularTop,
        tokens.colors.specularBottom,
        tokens.colors.primaryAccent,
        tokens.colors.secondaryAccent,
        baseColor,
        isSelected,
    ) {
        when {
            tokens.elevation.useIridescentBorder -> buildIridescentBorderBrush(
                primary = if (isSelected) baseColor else tokens.colors.primaryAccent,
                secondary = tokens.colors.secondaryAccent,
                specular = tokens.colors.specularTop,
                isDark = tokens.isDark,
                emphasized = isSelected,
            )
            tokens.elevation.useMetallicMaterial -> buildMetallicBorderBrush(
                specular = tokens.colors.specularTop,
                border = baseColor,
                bottom = tokens.colors.specularBottom,
                accent = if (isSelected) baseColor else tokens.colors.primaryAccent,
                isDark = tokens.isDark,
                emphasized = isSelected,
            )
            tokens.elevation.useSpecularBorder -> {
                val topAlpha = if (isSelected) 0.96f else if (tokens.isDark) 0.58f else 0.96f
                val bottomAlpha = if (isSelected) 0.42f else if (tokens.isDark) 0.16f else 0.22f
                Brush.linearGradient(
                    colors = listOf(
                        if (isSelected) baseColor.copy(alpha = topAlpha) else tokens.colors.specularTop.copy(alpha = topAlpha),
                        baseColor.copy(alpha = if (isSelected) 0.58f else 0.30f),
                        tokens.colors.specularBottom.copy(alpha = bottomAlpha),
                    ),
                )
            }
            else -> Brush.linearGradient(listOf(baseColor, baseColor))
        }
    }
}

@Composable
fun StyledCard(
    modifier: Modifier = Modifier,
    shape: Shape = LocalAppDesign.current.shapes.card,
    containerColor: Color? = null,
    borderColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    selected: Boolean = false,
    useHardShadow: Boolean = LocalAppDesign.current.elevation.useHardShadow,
    shadowOffset: Dp = LocalAppDesign.current.elevation.hardShadowOffsetX,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val tokens = LocalAppDesign.current
    val resolvedShape = adaptShapeForStyle(shape)
    val resolvedBg = containerColor ?: tokens.colors.surface
    val resolvedBorder = borderColor ?: when {
        selected -> if (tokens.style == AppVisualStyle.NEOBRUTALISM) tokens.colors.border else tokens.colors.primaryAccent
        else -> tokens.colors.border
    }
    val borderWidth = if (selected) tokens.elevation.borderWidthSelected else tokens.elevation.borderWidth
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed && !tokens.reducedMotion) tokens.motion.pressScale else 1f,
        animationSpec = tokens.motion.spatialFastSpec,
        label = "card_press_scale",
    )
    val neoOffsetX by animateDpAsState(
        targetValue = if (onClick != null && isPressed && useHardShadow && !tokens.reducedMotion) shadowOffset else 0.dp,
        animationSpec = tokens.motion.spatialDefaultDpSpec,
        label = "card_neo_x",
    )
    val neoOffsetY by animateDpAsState(
        targetValue = if (onClick != null && isPressed && useHardShadow && !tokens.reducedMotion) shadowOffset else 0.dp,
        animationSpec = tokens.motion.spatialDefaultDpSpec,
        label = "card_neo_y",
    )
    val density = LocalDensity.current
    val cornerPx = with(density) { 6.dp.toPx() }
    val borderBrush = styleBorderBrush(resolvedBorder, isSelected = selected)

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = if (tokens.motion.useRipple) ripple() else null,
            onClick = onClick,
        )
    } else {
        Modifier
    }

    if (useHardShadow && tokens.style == AppVisualStyle.NEOBRUTALISM) {
        val sx = shadowOffset
        val sy = shadowOffset
        val isCircularShadow = resolvedShape === CircleShape
        Box(
            modifier = modifier
                .padding(end = sx, bottom = sy)
                .drawBehind {
                    val radiusPx = if (isCircularShadow) size.minDimension / 2f else cornerPx
                    drawRoundRect(
                        color = tokens.colors.shadowColor,
                        topLeft = Offset(sx.toPx(), sy.toPx()),
                        size = size,
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(x = neoOffsetX, y = neoOffsetY)
                    .clip(resolvedShape)
                    .background(resolvedBg, resolvedShape)
                    .border(borderWidth, resolvedBorder, resolvedShape)
                    .then(clickModifier)
                    .padding(contentPadding),
                content = content,
            )
        }
    } else {
        val elevationModifier = if (tokens.elevation.cardShadowElevation > 0.dp) {
            Modifier.shadow(
                elevation = tokens.elevation.cardShadowElevation,
                shape = resolvedShape,
                ambientColor = tokens.colors.shadowColor,
                spotColor = tokens.colors.shadowColor,
                clip = false,
            )
        } else {
            Modifier
        }

        val specularSheen = remember(
            tokens.elevation.useSpecularBorder,
            tokens.elevation.useIridescentBorder,
            tokens.elevation.useMetallicMaterial,
            tokens.colors.primaryAccent,
            tokens.colors.secondaryAccent,
            tokens.colors.specularTop,
            tokens.isDark,
            selected,
        ) {
            when {
                tokens.elevation.useIridescentBorder -> buildHolographicSheenBrush(
                    primary = tokens.colors.primaryAccent,
                    secondary = tokens.colors.secondaryAccent,
                    isDark = tokens.isDark,
                    subtle = !selected,
                )
                tokens.elevation.useMetallicMaterial -> buildObsidianSurfaceSheenBrush(
                    highlight = tokens.colors.specularTop,
                    isDark = tokens.isDark,
                    elevated = selected,
                )
                tokens.elevation.useSpecularBorder -> Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (tokens.isDark) 0.11f else 0.44f),
                        Color.Transparent,
                    ),
                )
                else -> null
            }
        }

        Box(
            modifier = modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .then(elevationModifier)
                .clip(resolvedShape)
                .background(resolvedBg, resolvedShape)
                .then(
                    if (specularSheen != null) {
                        Modifier.background(brush = specularSheen, shape = resolvedShape)
                    } else {
                        Modifier
                    },
                )
                .border(width = borderWidth, brush = borderBrush, shape = resolvedShape)
                .then(clickModifier)
                .padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun StyledButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color? = null,
    contentColor: Color? = null,
    borderColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = LocalAppDesign.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val bg = (containerColor ?: tokens.colors.primaryAccent).let {
        if (enabled) it else it.copy(alpha = 0.42f)
    }
    val fg = (contentColor ?: tokens.colors.onPrimaryAccent).let {
        if (enabled) it else it.copy(alpha = 0.65f)
    }
    val resolvedBorder = borderColor ?: when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> tokens.colors.border
        AppVisualStyle.GLASSMORPHISM -> tokens.colors.specularTop.copy(alpha = if (tokens.isDark) 0.48f else 0.85f)
        AppVisualStyle.MATERIAL_3 -> Color.Transparent
        AppVisualStyle.HOLOGRAPHIC -> tokens.colors.specularTop.copy(alpha = if (tokens.isDark) 0.72f else 0.90f)
        AppVisualStyle.OBSIDIAN -> tokens.colors.specularTop.copy(alpha = if (tokens.isDark) 0.45f else 0.70f)
    }
    val shape = tokens.shapes.button
    val shadowOff = tokens.elevation.buttonShadowOffset
    val pressScale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !tokens.reducedMotion) tokens.motion.pressScale else 1f,
        animationSpec = tokens.motion.spatialFastSpec,
        label = "btn_scale",
    )
    val neoX by animateDpAsState(
        targetValue = if (enabled && isPressed && tokens.elevation.useHardShadow && !tokens.reducedMotion) shadowOff else 0.dp,
        animationSpec = tokens.motion.spatialDefaultDpSpec,
        label = "btn_neo_x",
    )
    val neoY by animateDpAsState(
        targetValue = if (enabled && isPressed && tokens.elevation.useHardShadow && !tokens.reducedMotion) shadowOff else 0.dp,
        animationSpec = tokens.motion.spatialDefaultDpSpec,
        label = "btn_neo_y",
    )
    val density = LocalDensity.current
    val cornerPx = with(density) { 4.dp.toPx() }

    if (tokens.elevation.useHardShadow) {
        Box(
            modifier = modifier
                .padding(end = shadowOff, bottom = shadowOff)
                .drawBehind {
                    drawRoundRect(
                        color = if (enabled) tokens.colors.shadowColor else tokens.colors.shadowColor.copy(alpha = 0.35f),
                        topLeft = Offset(shadowOff.toPx(), shadowOff.toPx()),
                        size = size,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                    )
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .offset(x = neoX, y = neoY)
                    .clip(shape)
                    .background(bg, shape)
                    .border(tokens.elevation.borderWidth, resolvedBorder, shape)
                    .clickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    )
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalContentColor provides fg) {
                    content()
                }
            }
        }
    } else {
        val specularTop = remember(
            tokens.style,
            tokens.isDark,
            tokens.colors.primaryAccent,
            tokens.colors.secondaryAccent,
            tokens.colors.specularTop,
        ) {
            when (tokens.style) {
                AppVisualStyle.GLASSMORPHISM -> Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (tokens.isDark) 0.18f else 0.32f),
                        Color.Transparent,
                    ),
                )
                AppVisualStyle.HOLOGRAPHIC -> buildHolographicSheenBrush(
                    primary = tokens.colors.primaryAccent,
                    secondary = tokens.colors.secondaryAccent,
                    isDark = tokens.isDark,
                    subtle = false,
                )
                AppVisualStyle.OBSIDIAN -> buildObsidianSurfaceSheenBrush(
                    highlight = tokens.colors.specularTop,
                    isDark = tokens.isDark,
                    elevated = true,
                )
                else -> null
            }
        }
        val holoBtnBorder = when {
            borderColor != null -> null
            tokens.style == AppVisualStyle.HOLOGRAPHIC -> rememberIridescentBorderBrush(isSelected = enabled)
            tokens.style == AppVisualStyle.OBSIDIAN -> rememberMetallicBorderBrush(isSelected = enabled)
            else -> null
        }
        Row(
            modifier = modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .heightIn(min = 48.dp)
                .clip(shape)
                .background(bg, shape)
                .then(
                    if (specularTop != null) Modifier.background(specularTop, shape) else Modifier,
                )
                .then(
                    when {
                        holoBtnBorder != null -> Modifier.border(tokens.elevation.borderWidth, holoBtnBorder, shape)
                        resolvedBorder != Color.Transparent -> Modifier.border(tokens.elevation.borderWidth, resolvedBorder, shape)
                        else -> Modifier
                    },
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = if (tokens.motion.useRipple) ripple() else null,
                    onClick = onClick,
                )
                .padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides fg) {
                content()
            }
        }
    }
}

@Composable
fun StyledOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color? = null,
    contentColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = LocalAppDesign.current
    StyledButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        containerColor = when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> tokens.colors.surfaceElevated.copy(alpha = if (tokens.isDark) 0.58f else 0.78f)
            AppVisualStyle.NEOBRUTALISM -> tokens.colors.surface
            AppVisualStyle.MATERIAL_3 -> Color.Transparent
            AppVisualStyle.HOLOGRAPHIC -> tokens.colors.surfaceElevated.copy(alpha = if (tokens.isDark) 0.76f else 0.90f)
            AppVisualStyle.OBSIDIAN -> tokens.colors.surfaceElevated
        },
        contentColor = contentColor ?: tokens.colors.textPrimary,
        borderColor = borderColor ?: when (tokens.style) {
            AppVisualStyle.NEOBRUTALISM -> tokens.colors.border
            AppVisualStyle.GLASSMORPHISM -> tokens.colors.borderStrong
            AppVisualStyle.MATERIAL_3 -> tokens.colors.borderStrong
            AppVisualStyle.HOLOGRAPHIC -> tokens.colors.primaryAccent.copy(alpha = if (tokens.isDark) 0.70f else 0.58f)
            AppVisualStyle.OBSIDIAN -> tokens.colors.borderStrong
        },
        contentPadding = contentPadding,
        content = content,
    )
}

@Composable
fun StyledPill(
    label: String,
    selected: Boolean,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
) {
    val tokens = LocalAppDesign.current
    val resolvedAccent = accentColor ?: tokens.colors.primaryAccent
    val bg by animateColorAsState(
        targetValue = when {
            selected && tokens.style == AppVisualStyle.NEOBRUTALISM -> resolvedAccent
            selected -> resolvedAccent.copy(alpha = if (tokens.isDark) 0.24f else 0.16f)
            tokens.style == AppVisualStyle.NEOBRUTALISM -> tokens.colors.surface
            else -> tokens.colors.surfaceContainerLow
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "pill_bg",
    )
    val fg by animateColorAsState(
        targetValue = when {
            selected && tokens.style == AppVisualStyle.NEOBRUTALISM -> {
                if (accentColor != null) DesignContrast.bestOnColor(resolvedAccent) else tokens.colors.onPrimaryAccent
            }
            selected -> if (accentColor != null) {
                DesignContrast.ensureReadableAccentOn(accentColor, tokens.colors.surface)
            } else {
                tokens.colors.onActivePill
            }
            else -> tokens.colors.textSecondary
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "pill_fg",
    )
    val borderColor = when {
        tokens.style == AppVisualStyle.NEOBRUTALISM -> tokens.colors.border
        selected -> resolvedAccent.copy(alpha = if (tokens.style == AppVisualStyle.GLASSMORPHISM) 0.72f else 0.55f)
        else -> tokens.colors.border
    }
    val shape = tokens.shapes.pill
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed && !tokens.reducedMotion) tokens.motion.pressScale else 1f,
        animationSpec = tokens.motion.spatialFastSpec,
        label = "pill_scale",
    )
    val neoShift by animateDpAsState(
        targetValue = if (onClick != null && isPressed && tokens.elevation.useHardShadow && selected && !tokens.reducedMotion) {
            tokens.elevation.pillShadowOffset
        } else {
            0.dp
        },
        animationSpec = tokens.motion.spatialDefaultDpSpec,
        label = "pill_neo_shift",
    )

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = if (tokens.motion.useRipple) ripple() else null,
            onClick = onClick,
        )
    } else {
        Modifier
    }

    val shadowOff = tokens.elevation.pillShadowOffset
    val shadowMod = if (tokens.elevation.useHardShadow && selected) {
        Modifier
            .padding(end = shadowOff, bottom = shadowOff)
            .drawBehind {
                val r = 4.dp.toPx()
                drawRoundRect(
                    color = tokens.colors.shadowColor,
                    topLeft = Offset(shadowOff.toPx(), shadowOff.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(r, r),
                )
            }
    } else {
        Modifier
    }

    val holoPillBorderBrush = when (tokens.style) {
        AppVisualStyle.HOLOGRAPHIC -> rememberIridescentBorderBrush(
            isSelected = selected,
            accentOverride = resolvedAccent,
        )
        AppVisualStyle.OBSIDIAN -> rememberMetallicBorderBrush(
            isSelected = selected,
            accentOverride = resolvedAccent,
        )
        else -> null
    }

    Box(modifier = modifier.then(shadowMod)) {
        Box(
            modifier = Modifier
                .offset(x = neoShift, y = neoShift)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(if (onClick != null) Modifier.heightIn(min = 48.dp) else Modifier.heightIn(min = 32.dp))
                .clip(shape)
                .background(bg, shape)
                .then(
                    if (holoPillBorderBrush != null) {
                        Modifier.border(
                            width = if (selected) tokens.elevation.borderWidthSelected else 1.dp,
                            brush = holoPillBorderBrush,
                            shape = shape,
                        )
                    } else {
                        Modifier.border(
                            width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 1.dp,
                            color = borderColor,
                            shape = shape,
                        )
                    },
                )
                .then(clickMod)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected || tokens.style == AppVisualStyle.NEOBRUTALISM) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StyledSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tokens = LocalAppDesign.current
    val trackShape = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> RoundedCornerShape(4.dp)
        AppVisualStyle.HOLOGRAPHIC -> androidx.compose.foundation.shape.CutCornerShape(6.dp)
        AppVisualStyle.OBSIDIAN -> RoundedCornerShape(4.dp)
        else -> CircleShape
    }
    val thumbShape = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> RoundedCornerShape(2.dp)
        AppVisualStyle.HOLOGRAPHIC -> androidx.compose.foundation.shape.CutCornerShape(4.dp)
        AppVisualStyle.OBSIDIAN -> RoundedCornerShape(3.dp)
        else -> CircleShape
    }
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            tokens.colors.primaryAccent
        } else {
            tokens.colors.surfaceContainerHigh
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "switch_track",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) {
            tokens.colors.onPrimaryAccent
        } else {
            if (tokens.style == AppVisualStyle.NEOBRUTALISM) tokens.colors.border else tokens.colors.textPrimary
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "switch_thumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 4.dp,
        animationSpec = tokens.motion.spatialDefaultDpSpec,
        label = "switch_offset",
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = if (tokens.motion.useRipple) ripple(bounded = false, radius = 28.dp) else null,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(54.dp)
                .height(32.dp)
                .clip(trackShape)
                .background(trackColor, trackShape)
                .border(
                    width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 2.5.dp else 1.dp,
                    color = if (tokens.style == AppVisualStyle.NEOBRUTALISM) {
                        tokens.colors.border
                    } else if (checked) {
                        tokens.colors.primaryAccent.copy(alpha = 0.72f)
                    } else {
                        tokens.colors.border
                    },
                    shape = trackShape,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(if (tokens.style == AppVisualStyle.NEOBRUTALISM) 22.dp else 24.dp)
                    .then(
                        if (tokens.style == AppVisualStyle.NEOBRUTALISM) {
                            Modifier.border(2.dp, tokens.colors.border, thumbShape)
                        } else {
                            Modifier.shadow(2.dp, thumbShape, clip = false)
                        },
                    )
                    .clip(thumbShape)
                    .background(thumbColor, thumbShape),
            )
        }
    }
}

@Composable
fun StyledDivider(
    modifier: Modifier = Modifier,
    color: Color? = null,
) {
    val tokens = LocalAppDesign.current
    HorizontalDivider(
        modifier = modifier,
        thickness = tokens.elevation.dividerThickness,
        color = color ?: tokens.colors.dividerSubtle,
    )
}
