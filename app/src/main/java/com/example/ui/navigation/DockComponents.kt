package com.example.ui.navigation

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AppDesignTokens
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.buildIridescentBorderBrush
import com.example.ui.theme.buildMetallicBorderBrush
import com.example.ui.theme.navigationLabelFontForStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interruptible dual-spring liquid indicator state shared by both bottom dock and vertical rail.
 * Values are expressed in normalized tab indices `[0 .. tabCount - 1]`.
 */
@Stable
internal class LiquidIndicatorState(initialIndex: Int) {
    val startEdge = Animatable(initialIndex.toFloat())
    val endEdge = Animatable(initialIndex.toFloat())

    var isScrubbing by mutableFloatStateOf(0f)
        private set
    var hoveredIndex by mutableIntStateOf(initialIndex)
        private set

    private var activeJobs: List<Job> = emptyList()

    fun scrubTo(rawIndex: Float, maxIndex: Int) {
        activeJobs.forEach { it.cancel() }
        val clamped = rawIndex.coerceIn(0f, maxIndex.toFloat())
        isScrubbing = 1f
        hoveredIndex = clamped.roundToInt().coerceIn(0, maxIndex)
    }

    suspend fun snapToFraction(rawIndex: Float, maxIndex: Int) {
        val clamped = rawIndex.coerceIn(0f, maxIndex.toFloat())
        startEdge.snapTo(clamped)
        endEdge.snapTo(clamped)
    }

    fun endScrub() {
        isScrubbing = 0f
    }

    suspend fun animateToIndex(
        targetIndex: Int,
        tokens: AppDesignTokens,
    ) {
        val target = targetIndex.toFloat()
        hoveredIndex = targetIndex
        isScrubbing = 0f
        if (tokens.reducedMotion) {
            startEdge.snapTo(target)
            endEdge.snapTo(target)
            return
        }
        val movingForward = target >= (startEdge.value + endEdge.value) * 0.5f
        val leadSpec = tokens.motion.indicatorLeadSpec
        val trailSpec = tokens.motion.indicatorTrailSpec

        activeJobs.forEach { it.cancel() }
        coroutineScope {
            val leadJob = launch {
                if (movingForward) {
                    endEdge.animateTo(target, leadSpec)
                } else {
                    startEdge.animateTo(target, leadSpec)
                }
            }
            val trailJob = launch {
                if (movingForward) {
                    startEdge.animateTo(target, trailSpec)
                } else {
                    endEdge.animateTo(target, trailSpec)
                }
            }
            activeJobs = listOf(leadJob, trailJob)
        }
    }
}

@Immutable
internal data class DockVisualBrushes(
    val outerBorder: Brush,
    val activeIndicatorBorder: Brush,
    val glassTopSheen: Brush,
)

@Composable
internal fun rememberDockVisualBrushes(tokens: AppDesignTokens): DockVisualBrushes {
    return remember(
        tokens.style,
        tokens.isDark,
        tokens.colors.floatingGlassBorderTop,
        tokens.colors.floatingGlassBorderBottom,
        tokens.colors.activePillBorder,
        tokens.colors.primaryAccent,
        tokens.colors.secondaryAccent,
        tokens.colors.specularTop,
        tokens.colors.specularBottom,
        tokens.colors.border,
        tokens.colors.borderStrong,
    ) {
        val outer = when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> Brush.linearGradient(
                colors = listOf(
                    tokens.colors.floatingGlassBorderTop,
                    tokens.colors.floatingGlassBorderBottom,
                ),
            )
            AppVisualStyle.HOLOGRAPHIC -> buildIridescentBorderBrush(
                primary = tokens.colors.primaryAccent,
                secondary = tokens.colors.secondaryAccent,
                specular = tokens.colors.specularTop,
                isDark = tokens.isDark,
                emphasized = false,
            )
            AppVisualStyle.OBSIDIAN -> buildMetallicBorderBrush(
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
        val activeBorder = when (tokens.style) {
            AppVisualStyle.GLASSMORPHISM -> Brush.linearGradient(
                colors = listOf(
                    tokens.colors.activePillBorder,
                    tokens.colors.primaryAccent.copy(alpha = 0.24f),
                ),
            )
            AppVisualStyle.HOLOGRAPHIC -> buildIridescentBorderBrush(
                primary = tokens.colors.primaryAccent,
                secondary = tokens.colors.secondaryAccent,
                specular = tokens.colors.specularTop,
                isDark = tokens.isDark,
                emphasized = true,
            )
            AppVisualStyle.OBSIDIAN -> buildMetallicBorderBrush(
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
        val sheen = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (tokens.isDark) 0.12f else 0.40f),
                Color.Transparent,
            ),
        )
        DockVisualBrushes(
            outerBorder = outer,
            activeIndicatorBorder = activeBorder,
            glassTopSheen = sheen,
        )
    }
}

/**
 * Draws the theme-matched outer shadow WITHOUT darkening the interior of translucent glass.
 * - Neobrutalism: crisp hard offset outline derived directly from [shape].
 * - Glassmorphism: hollow outer ambient halo so the frosted center stays luminous.
 * - Others: subtle elevation outline halo following [shape].
 */
internal fun Modifier.themeDockShadow(
    tokens: AppDesignTokens,
    shape: Shape,
    density: Density,
): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, density)
    when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> {
            val ox = tokens.elevation.hardShadowOffsetX.toPx()
            val oy = tokens.elevation.hardShadowOffsetY.toPx()
            translate(left = ox, top = oy) {
                drawOutline(outline = outline, color = tokens.colors.shadowColor)
            }
        }
        AppVisualStyle.GLASSMORPHISM -> {
            // Clip out the interior silhouette so soft outer shadows never muddy the frosted glass.
            val innerPath = outlineToPath(outline)
            val outerClip = Path().apply {
                addRect(Rect(-40.dp.toPx(), -40.dp.toPx(), size.width + 40.dp.toPx(), size.height + 40.dp.toPx()))
                op(this, innerPath, PathOperation.Difference)
            }
            val maxAlpha = if (tokens.isDark) 0.28f else 0.16f
            clipPath(outerClip) {
                val layers = listOf(14.dp to 0.28f, 8.dp to 0.42f, 3.dp to 0.56f)
                layers.forEach { (strokeDp, factor) ->
                    translate(top = (strokeDp * 0.35f).toPx()) {
                        drawOutline(
                            outline = outline,
                            color = tokens.colors.shadowColor.copy(alpha = maxAlpha * factor),
                            style = Stroke(width = strokeDp.toPx()),
                        )
                    }
                }
            }
        }
        else -> {
            val elevPx = tokens.elevation.dockShadowElevation.toPx().coerceAtLeast(0f)
            if (elevPx > 0f) {
                val innerPath = outlineToPath(outline)
                val outerClip = Path().apply {
                    addRect(Rect(-32.dp.toPx(), -32.dp.toPx(), size.width + 32.dp.toPx(), size.height + 32.dp.toPx()))
                    op(this, innerPath, PathOperation.Difference)
                }
                val baseAlpha = if (tokens.isDark) 0.36f else 0.18f
                clipPath(outerClip) {
                    translate(top = (elevPx * 0.28f).coerceAtMost(6.dp.toPx())) {
                        drawOutline(
                            outline = outline,
                            color = tokens.colors.shadowColor.copy(alpha = baseAlpha * 0.55f),
                            style = Stroke(width = (elevPx * 1.15f).coerceAtMost(18.dp.toPx())),
                        )
                    }
                }
            }
        }
    }
}

private fun outlineToPath(outline: Outline): Path = Path().apply {
    when (outline) {
        is Outline.Rectangle -> addRect(outline.rect)
        is Outline.Rounded -> addRoundRect(outline.roundRect)
        is Outline.Generic -> addPath(outline.path)
    }
}

/**
 * Draws the single sliding liquid indicator inside the dock or vertical rail track.
 * Reads animated [LiquidIndicatorState] values exclusively inside the draw phase.
 */
internal fun DrawScope.drawLiquidIndicator(
    indicator: LiquidIndicatorState,
    tabCount: Int,
    vertical: Boolean,
    tokens: AppDesignTokens,
    itemShape: Shape,
    activeBorderBrush: Brush,
    density: Density,
    layoutDirection: LayoutDirection,
) {
    if (tabCount <= 0) return
    val rawStart = minOf(indicator.startEdge.value, indicator.endEdge.value)
    val rawEnd = maxOf(indicator.startEdge.value, indicator.endEdge.value)
    val span = (rawEnd - rawStart).coerceAtLeast(0f)
    // Cap stretch gently so very fast multi-tab jumps stay refined
    val visualStart = rawStart
    val visualEnd = rawStart + span.coerceAtMost(1.85f)

    val slotLength = if (vertical) size.height / tabCount else size.width / tabCount
    val startPx = visualStart * slotLength
    val endPx = (visualEnd + 1f) * slotLength
    val pillLength = (endPx - startPx).coerceAtLeast(slotLength * 0.85f)

    val pillSize = if (vertical) {
        Size(width = size.width, height = pillLength)
    } else {
        Size(width = pillLength, height = size.height)
    }
    val offsetX = if (vertical) 0f else startPx
    val offsetY = if (vertical) startPx else 0f

    val bg = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> tokens.colors.primaryAccent
        else -> tokens.colors.activePillBg
    }

    // Obsidian horizontal bar: crisp 2 dp top indicator line across the active tab slot
    if (tokens.style == AppVisualStyle.OBSIDIAN && !vertical) {
        val barH = 2.dp.toPx()
        val inset = (pillSize.width * 0.18f).coerceAtMost(14.dp.toPx())
        drawRect(
            color = tokens.colors.primaryAccent,
            topLeft = Offset(offsetX + inset, 0f),
            size = Size((pillSize.width - inset * 2f).coerceAtLeast(12.dp.toPx()), barH),
        )
        drawRect(
            color = tokens.colors.primaryAccent.copy(alpha = if (tokens.isDark) 0.10f else 0.08f),
            topLeft = Offset(offsetX, barH),
            size = Size(pillSize.width, (pillSize.height - barH).coerceAtLeast(0f)),
        )
        return
    }

    // Material 3 horizontal bar: compact 64x32 dp capsule pill indicator centered directly on the icon
    if (tokens.style == AppVisualStyle.MATERIAL_3 && !vertical) {
        val m3W = (pillSize.width * 0.80f).coerceIn(48.dp.toPx(), 64.dp.toPx())
        val m3H = 32.dp.toPx().coerceAtMost(size.height * 0.65f)
        val cx = offsetX + (pillSize.width - m3W) * 0.5f
        val labelLines = if (density.fontScale > 1.3f) 2 else 1
        val labelHeightPx = with(density) { (13.sp * labelLines).toPx() }
        val columnHeightPx = 20.dp.toPx() + 2.dp.toPx() + labelHeightPx
        val iconCenterY = (size.height - columnHeightPx) * 0.5f + 10.dp.toPx()
        val topY = (iconCenterY - m3H * 0.5f).coerceIn(0f, (size.height - m3H).coerceAtLeast(0f))
        val m3Outline = CircleShape.createOutline(Size(m3W, m3H), layoutDirection, density)
        translate(left = cx, top = topY) {
            drawOutline(outline = m3Outline, color = bg)
        }
        return
    }

    val outline = itemShape.createOutline(pillSize, layoutDirection, density)

    // Holographic style (vertical rail): soft radial glow tracking the indicator's live center
    if (tokens.style == AppVisualStyle.HOLOGRAPHIC) {
        val center = Offset(offsetX + pillSize.width * 0.5f, offsetY + pillSize.height * 0.5f)
        val radius = maxOf(pillSize.width, pillSize.height) * 1.15f
        val glowBrush = Brush.radialGradient(
            colors = listOf(
                tokens.colors.primaryAccent.copy(alpha = if (tokens.isDark) 0.24f else 0.16f),
                tokens.colors.secondaryAccent.copy(alpha = if (tokens.isDark) 0.14f else 0.08f),
                Color.Transparent,
            ),
            center = center,
            radius = radius,
        )
        drawRect(brush = glowBrush)
    }

    translate(left = offsetX, top = offsetY) {
        drawOutline(outline = outline, color = bg)
        if (tokens.style == AppVisualStyle.GLASSMORPHISM) {
            drawOutline(
                outline = outline,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (tokens.isDark) 0.18f else 0.45f),
                        Color.Transparent,
                    ),
                ),
            )
        } else if (tokens.style == AppVisualStyle.OBSIDIAN) {
            drawOutline(
                outline = outline,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        tokens.colors.specularTop.copy(alpha = if (tokens.isDark) 0.16f else 0.42f),
                        Color.Transparent,
                    ),
                ),
            )
        }
        val borderWidth = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 2.dp.toPx() else 1.dp.toPx()
        if (tokens.style != AppVisualStyle.MATERIAL_3) {
            drawOutline(
                outline = outline,
                brush = activeBorderBrush,
                style = Stroke(width = borderWidth),
            )
        }
    }
}

/**
 * Individual floating chamfered dock island used exclusively by the Holographic UI theme.
 * Selected island elevates upward with an iridescent border and soft accent glow.
 */
@Composable
internal fun HolographicDockIsland(
    tab: TopLevelTab,
    isSelected: Boolean,
    isPressed: Boolean,
    badge: DockBadge?,
    tokens: AppDesignTokens,
    onSelect: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val elevationShift by animateFloatAsState(
        targetValue = when {
            tokens.reducedMotion -> 0f
            isPressed -> 1f
            isSelected -> -5f
            else -> 0f
        },
        animationSpec = tokens.motion.spatialFastSpec,
        label = "holo_island_shift_${tab.name}",
    )
    val islandShape = tokens.shapes.dockItem
    val borderBrush = remember(
        tokens.isDark,
        tokens.colors.primaryAccent,
        tokens.colors.secondaryAccent,
        tokens.colors.specularTop,
        isSelected,
    ) {
        buildIridescentBorderBrush(
            primary = tokens.colors.primaryAccent,
            secondary = tokens.colors.secondaryAccent,
            specular = tokens.colors.specularTop,
            isDark = tokens.isDark,
            emphasized = isSelected,
        )
    }
    val islandBg by animateColorAsState(
        targetValue = if (isSelected) {
            tokens.colors.activePillBg.copy(alpha = if (tokens.isDark) 0.96f else 0.98f)
        } else {
            tokens.colors.floatingGlassTint
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "holo_island_bg_${tab.name}",
    )
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = with(density) { elevationShift.dp.toPx() }
            }
            .clip(islandShape)
            .background(islandBg, islandShape)
            .drawBehind {
                if (isSelected) {
                    val glow = Brush.radialGradient(
                        colors = listOf(
                            tokens.colors.primaryAccent.copy(alpha = if (tokens.isDark) 0.34f else 0.22f),
                            tokens.colors.secondaryAccent.copy(alpha = if (tokens.isDark) 0.14f else 0.08f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = size.maxDimension * 0.85f,
                    )
                    drawRect(brush = glow)
                }
            }
            .border(
                width = if (isSelected) tokens.elevation.borderWidthSelected else tokens.elevation.borderWidth,
                brush = borderBrush,
                shape = islandShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        DockItem(
            tab = tab,
            isSelected = isSelected,
            isPressed = isPressed,
            badge = badge,
            compactVertical = false,
            tokens = tokens,
            onSelect = onSelect,
            onLongPress = onLongPress,
            modifier = Modifier.heightIn(min = 56.dp),
        )
    }
}

/**
 * Shared accessible navigation item used by both [FloatingBottomDock] and [FloatingNavigationRail].
 * Defers press/bounce/offset animations to layout and draw phases.
 */
@Composable
internal fun DockItem(
    tab: TopLevelTab,
    isSelected: Boolean,
    isPressed: Boolean,
    badge: DockBadge?,
    compactVertical: Boolean,
    tokens: AppDesignTokens,
    onSelect: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(tab.labelRes)
    val badgeStateDesc = when (badge) {
        is DockBadge.Count -> when {
            !badge.isVisible -> null
            badge.value > 9 -> stringResource(R.string.nav_badge_new_overflow)
            else -> stringResource(R.string.nav_badge_new_count, badge.value)
        }
        DockBadge.Dot -> stringResource(R.string.nav_badge_dot_description)
        null -> null
    }
    val targetTint = when {
        isSelected && tokens.style == AppVisualStyle.NEOBRUTALISM -> tokens.colors.onPrimaryAccent
        isSelected -> tokens.colors.onActivePill
        else -> tokens.colors.textSecondary
    }
    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = tokens.motion.colorEffectSpec,
        label = "dock_item_tint_${tab.name}",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !tokens.reducedMotion) tokens.motion.pressScale else 1f,
        animationSpec = tokens.motion.spatialFastSpec,
        label = "dock_item_press_${tab.name}",
    )
    val iconBounce by animateFloatAsState(
        targetValue = if (isSelected && !tokens.reducedMotion && tokens.style != AppVisualStyle.NEOBRUTALISM) 1.08f else 1f,
        animationSpec = tokens.motion.iconBounceSpec,
        label = "dock_item_bounce_${tab.name}",
    )
    val density = LocalDensity.current
    val neoShiftPx = with(density) { 2.dp.roundToPx() }
    val neoShiftProgress by animateFloatAsState(
        targetValue = if (isPressed && tokens.style == AppVisualStyle.NEOBRUTALISM && !tokens.reducedMotion) 1f else 0f,
        animationSpec = tokens.motion.spatialFastSpec,
        label = "dock_item_neo_${tab.name}",
    )
    val fontScale = density.fontScale
    val settingsActionLabel = stringResource(R.string.nav_settings)

    Box(
        modifier = modifier
            .heightIn(min = if (compactVertical) 48.dp else 52.dp)
            .widthIn(min = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .offset {
                val d = (neoShiftPx * neoShiftProgress).roundToInt()
                IntOffset(d, d)
            }
            .focusable()
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.Enter || event.key == Key.DirectionCenter || event.key == Key.Spacebar)
                ) {
                    onSelect()
                    true
                } else {
                    false
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                selected = isSelected
                if (badgeStateDesc != null) {
                    stateDescription = badgeStateDesc
                }
                onClick(label = label) {
                    onSelect()
                    true
                }
                if (onLongPress != null) {
                    onLongClick(label = settingsActionLabel) {
                        onLongPress()
                        true
                    }
                }
            }
            .testTag(tab.tag)
            .padding(horizontal = 3.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Crossfade(
                    targetState = isSelected,
                    animationSpec = if (tokens.reducedMotion) tween(0) else tween(140),
                    modifier = Modifier.graphicsLayer {
                        scaleX = iconBounce
                        scaleY = iconBounce
                    },
                    label = "dock_icon_crossfade_${tab.name}",
                ) { selectedIcon ->
                    Icon(
                        imageVector = if (selectedIcon) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DockBadgeVisual(badge = badge, tokens = tokens)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = navigationLabelFontForStyle(tokens.style),
                    fontSize = if (compactVertical) 10.sp else 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = (-0.1).sp,
                ),
                color = tint,
                maxLines = if (fontScale > 1.3f) 2 else 1,
                softWrap = fontScale > 1.3f,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DockBadgeVisual(
    badge: DockBadge?,
    tokens: AppDesignTokens,
) {
    when (badge) {
        is DockBadge.Count -> if (badge.isVisible) {
            Box(
                modifier = Modifier
                    .offset(x = 8.dp, y = (-5).dp)
                    .heightIn(min = 16.dp)
                    .widthIn(min = 16.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.primaryAccent, CircleShape)
                    .border(1.dp, tokens.colors.surface, CircleShape)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badge.formatted,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = tokens.colors.onPrimaryAccent,
                    maxLines = 1,
                )
            }
        }
        DockBadge.Dot -> {
            Box(
                modifier = Modifier
                    .offset(x = 4.dp, y = (-2).dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.primaryAccent, CircleShape)
                    .border(1.dp, tokens.colors.surface, CircleShape),
            )
        }
        null -> Unit
    }
}

/**
 * Unified pointer gesture handler supporting tap, drag-scrub across tabs with haptic ticks,
 * and long-press exclusively on [TopLevelTab.PROFILE] without conflicting with scrubbing.
 */
internal fun Modifier.dockPointerGestures(
    tabs: List<TopLevelTab>,
    vertical: Boolean,
    indicator: LiquidIndicatorState,
    selectedIndexState: State<Int>,
    tokensState: State<AppDesignTokens>,
    hapticState: State<HapticFeedback>,
    onPressedIndexChangedState: State<(Int?) -> Unit>,
    onSelectTabState: State<(TopLevelTab) -> Unit>,
    onLongPressProfileState: State<() -> Unit>,
    scope: CoroutineScope,
): Modifier = pointerInput(tabs, vertical) {
    val touchSlop = viewConfiguration.touchSlop
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
    val maxIndex = (tabs.size - 1).coerceAtLeast(0)

    fun indexForCoord(coordPx: Float): Float {
        val total = if (vertical) size.height.toFloat() else size.width.toFloat()
        if (total <= 0f || tabs.isEmpty()) return 0f
        val slot = total / tabs.size
        return ((coordPx - slot * 0.5f) / slot).coerceIn(0f, maxIndex.toFloat())
    }

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val downAxis = if (vertical) down.position.y else down.position.x
        val startIndex = indexForCoord(downAxis).roundToInt().coerceIn(0, maxIndex)
        onPressedIndexChangedState.value(startIndex)

        var dragging = false
        var longPressTriggered = false
        var lastTickIndex = startIndex
        var snapJob: Job? = null

        val longPressJob = if (tabs.getOrNull(startIndex) == TopLevelTab.PROFILE) {
            scope.launch {
                delay(longPressTimeout)
                if (!dragging) {
                    longPressTriggered = true
                    hapticState.value.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPressedIndexChangedState.value(null)
                    onLongPressProfileState.value()
                }
            }
        } else {
            null
        }

        try {
            var totalDrag = 0f
            var currentPos = down.position
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    break
                }
                val delta = change.positionChange()
                totalDrag += abs(if (vertical) delta.y else delta.x)
                currentPos = change.position

                if (!dragging && totalDrag > touchSlop) {
                    dragging = true
                    longPressJob?.cancel()
                    if (longPressTriggered) break
                }

                if (dragging && !longPressTriggered) {
                    change.consume()
                    val axis = if (vertical) currentPos.y else currentPos.x
                    val floatIdx = indexForCoord(axis)
                    val nearest = floatIdx.roundToInt().coerceIn(0, maxIndex)
                    indicator.scrubTo(floatIdx, maxIndex)
                    snapJob?.cancel()
                    snapJob = scope.launch { indicator.snapToFraction(floatIdx, maxIndex) }
                    onPressedIndexChangedState.value(nearest)
                    if (nearest != lastTickIndex) {
                        lastTickIndex = nearest
                        val tickType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            HapticFeedbackType.TextHandleMove
                        } else {
                            HapticFeedbackType.LongPress
                        }
                        hapticState.value.performHapticFeedback(tickType)
                    }
                }
            }

            if (!longPressTriggered) {
                snapJob?.cancel()
                val targetIndex = if (dragging) {
                    val axis = if (vertical) currentPos.y else currentPos.x
                    indexForCoord(axis).roundToInt().coerceIn(0, maxIndex)
                } else {
                    startIndex
                }
                indicator.endScrub()
                val currentTokens = tokensState.value
                val currentActiveIndex = selectedIndexState.value
                onSelectTabState.value(tabs[targetIndex])
                if (dragging) {
                    if (targetIndex == currentActiveIndex) {
                        // Released on the same tab after dragging past touchSlop: settle back to center.
                        scope.launch { indicator.animateToIndex(currentActiveIndex, currentTokens) }
                    } else {
                        // Wait briefly for navigation state to commit; if it didn't change, snap back
                        // so the indicator never stays stuck on a tab that isn't actually open.
                        scope.launch {
                            delay(120L)
                            if (indicator.isScrubbing == 0f && selectedIndexState.value != targetIndex) {
                                indicator.animateToIndex(selectedIndexState.value, tokensState.value)
                            }
                        }
                    }
                }
            }
        } catch (_: CancellationException) {
            indicator.endScrub()
        } finally {
            snapJob?.cancel()
            longPressJob?.cancel()
            indicator.endScrub()
            onPressedIndexChangedState.value(null)
        }
    }
}
