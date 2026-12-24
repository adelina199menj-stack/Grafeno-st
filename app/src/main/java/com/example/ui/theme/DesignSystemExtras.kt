package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared style-aware top bar respecting density, border, shadow, and material tokens
 * across all 5 visual styles.
 */
@Composable
fun StyledTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    containerColor: Color? = null,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val bg = containerColor ?: when (tokens.style) {
        AppVisualStyle.GLASSMORPHISM -> c.floatingGlassTint.copy(
            alpha = if (tokens.isDark) tokens.lighting.noBlurSurfaceAlphaDark else tokens.lighting.noBlurSurfaceAlphaLight,
        )
        AppVisualStyle.NEOBRUTALISM -> c.surface
        AppVisualStyle.MATERIAL_3 -> c.bgTop
        AppVisualStyle.HOLOGRAPHIC -> c.floatingGlassTint
        AppVisualStyle.OBSIDIAN -> c.bgTop
    }
    val bottomStrokeColor = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> c.border
        AppVisualStyle.OBSIDIAN -> c.dividerSubtle
        AppVisualStyle.HOLOGRAPHIC -> c.primaryAccent.copy(alpha = 0.40f)
        AppVisualStyle.GLASSMORPHISM -> c.dividerSubtle
        AppVisualStyle.MATERIAL_3 -> Color.Transparent
    }
    val bottomStrokeWidth = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> tokens.elevation.borderWidth
        AppVisualStyle.MATERIAL_3 -> 0.dp
        else -> tokens.elevation.dividerThickness
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.spacing.topBarHeight)
            .background(bg)
            .drawBehind {
                if (bottomStrokeWidth > 0.dp) {
                    val strokePx = bottomStrokeWidth.toPx()
                    drawLine(
                        color = bottomStrokeColor,
                        start = Offset(0f, size.height - strokePx * 0.5f),
                        end = Offset(size.width, size.height - strokePx * 0.5f),
                        strokeWidth = strokePx,
                    )
                }
            }
            .padding(horizontal = tokens.spacing.screenHorizontal, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (navigationIcon != null) {
            navigationIcon()
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (tokens.style == AppVisualStyle.NEOBRUTALISM) FontWeight.Bold else FontWeight.SemiBold,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = actions,
        )
    }
}

/**
 * Larger structural surface panel matching the active style's geometry, padding, and sheen.
 */
@Composable
fun StyledPanel(
    modifier: Modifier = Modifier,
    shape: Shape = LocalAppDesign.current.shapes.panel,
    containerColor: Color? = null,
    borderColor: Color? = null,
    contentPadding: PaddingValues? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val tokens = LocalAppDesign.current
    StyledCard(
        modifier = modifier,
        shape = shape,
        containerColor = containerColor ?: when (tokens.style) {
            AppVisualStyle.MATERIAL_3 -> tokens.colors.surfaceContainerLow
            AppVisualStyle.OBSIDIAN -> tokens.colors.surface
            else -> tokens.colors.surfaceElevated
        },
        borderColor = borderColor,
        contentPadding = contentPadding ?: PaddingValues(tokens.spacing.panelPadding),
        selected = selected,
        onClick = onClick,
        content = content,
    )
}

/**
 * Accessible list row with leading/trailing slots, optional editorial bottom divider,
 * and minimum 48 dp touch target.
 */
@Composable
fun StyledListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showDivider: Boolean = LocalAppDesign.current.layout.showEditorialDividers,
    onClick: (() -> Unit)? = null,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = if (tokens.motion.useRipple) ripple() else null,
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .then(clickMod)
                .padding(
                    horizontal = tokens.spacing.listRowHorizontal,
                    vertical = tokens.spacing.listRowVertical,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (leading != null) {
                CompositionLocalProvider(LocalContentColor provides c.accentText) {
                    leading()
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                trailing()
            }
        }
        if (showDivider) {
            StyledDivider()
        }
    }
}

/**
 * Style-aware search field with clear button, keyboard submit support, and WCAG contrast.
 */
@Composable
fun StyledSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    leadingIcon: ImageVector = Icons.Rounded.Search,
    trailing: (@Composable () -> Unit)? = null,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val shape = tokens.shapes.input
    val borderBrush = styleBorderBrush(
        baseColor = if (tokens.style == AppVisualStyle.NEOBRUTALISM) c.border else c.borderStrong,
        isSelected = query.isNotBlank(),
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(shape)
            .background(c.surfaceElevated, shape)
            .border(tokens.elevation.borderWidth, borderBrush, shape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = if (query.isNotBlank()) c.accentText else c.textMuted,
            modifier = Modifier.size(20.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary),
                cursorBrush = SolidColor(c.accentText),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = {
                    onQueryChange("")
                    onClear?.invoke()
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Limpiar búsqueda",
                    tint = c.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * Style-aware segmented/scrollable tab bar using active pill/block/line/chamfer treatments.
 */
@Composable
fun StyledTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val rowMod = if (scrollable) {
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    } else {
        modifier.fillMaxWidth()
    }
    val containerShape = tokens.shapes.pill
    Row(
        modifier = rowMod
            .clip(containerShape)
            .background(
                when (tokens.style) {
                    AppVisualStyle.OBSIDIAN -> c.bgBottom
                    AppVisualStyle.NEOBRUTALISM -> c.surface
                    else -> c.surfaceContainerLow
                },
                containerShape,
            )
            .border(
                width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) tokens.elevation.borderWidth else 1.dp,
                color = if (tokens.style == AppVisualStyle.NEOBRUTALISM) c.border else c.dividerSubtle,
                shape = containerShape,
            )
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, label ->
            val isSelected = index == selectedIndex
            val bg by animateColorAsState(
                targetValue = when {
                    isSelected && tokens.style == AppVisualStyle.NEOBRUTALISM -> c.primaryAccent
                    isSelected -> c.activePillBg
                    else -> Color.Transparent
                },
                animationSpec = tokens.motion.colorEffectSpec,
                label = "styled_tab_bg_$index",
            )
            val fg by animateColorAsState(
                targetValue = when {
                    isSelected && tokens.style == AppVisualStyle.NEOBRUTALISM -> c.onPrimaryAccent
                    isSelected -> c.onActivePill
                    else -> c.textSecondary
                },
                animationSpec = tokens.motion.colorEffectSpec,
                label = "styled_tab_fg_$index",
            )
            val itemShape = tokens.shapes.chip
            val itemMod = if (scrollable) Modifier else Modifier.weight(1f)
            Box(
                modifier = itemMod
                    .heightIn(min = 48.dp)
                    .clip(itemShape)
                    .background(bg, itemShape)
                    .then(
                        if (isSelected && tokens.style == AppVisualStyle.NEOBRUTALISM) {
                            Modifier.border(2.dp, c.border, itemShape)
                        } else if (isSelected && tokens.style == AppVisualStyle.OBSIDIAN) {
                            Modifier.drawBehind {
                                val h = 2.dp.toPx()
                                drawRect(
                                    color = c.primaryAccent,
                                    topLeft = Offset(size.width * 0.16f, size.height - h),
                                    size = Size(size.width * 0.68f, h),
                                )
                            }
                        } else {
                            Modifier
                        },
                    )
                    .semantics {
                        role = Role.Tab
                        selected = isSelected
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = if (tokens.motion.useRipple) ripple() else null,
                        onClick = { onSelectTab(index) },
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = navigationLabelFontForStyle(tokens.style),
                    ),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Interactive filter/action chip conforming to the active visual style with >= 48 dp touch target.
 */
@Composable
fun StyledChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    accentColor: Color? = null,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val resolvedAccent = accentColor ?: c.primaryAccent
    val shape = tokens.shapes.chip
    val bg by animateColorAsState(
        targetValue = when {
            selected && tokens.style == AppVisualStyle.NEOBRUTALISM -> resolvedAccent
            selected -> resolvedAccent.copy(alpha = if (tokens.isDark) 0.24f else 0.16f)
            tokens.style == AppVisualStyle.NEOBRUTALISM -> c.surface
            else -> c.surfaceContainerLow
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "chip_bg",
    )
    val fg by animateColorAsState(
        targetValue = when {
            selected && tokens.style == AppVisualStyle.NEOBRUTALISM -> DesignContrast.bestOnColor(resolvedAccent)
            selected -> DesignContrast.ensureReadableAccentOn(resolvedAccent, c.surface)
            else -> c.textSecondary
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "chip_fg",
    )
    val borderBrush = styleBorderBrush(
        baseColor = when {
            tokens.style == AppVisualStyle.NEOBRUTALISM -> c.border
            selected -> resolvedAccent
            else -> c.border
        },
        isSelected = selected,
    )

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(bg, shape)
            .border(
                width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 1.dp,
                brush = borderBrush,
                shape = shape,
            )
            .semantics {
                role = Role.Checkbox
                this.selected = selected
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = if (tokens.motion.useRipple) ripple() else null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = navigationLabelFontForStyle(tokens.style),
            ),
            fontWeight = if (selected || tokens.style == AppVisualStyle.NEOBRUTALISM) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Style-aware linear progress bar adapting track shape, border, and fill brush.
 */
@Composable
fun StyledProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    accentColor: Color? = null,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tokens.motion.spatialFastSpec,
        label = "styled_progress",
    )
    val shape = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> RoundedCornerShape(2.dp)
        AppVisualStyle.OBSIDIAN -> RoundedCornerShape(2.dp)
        else -> CircleShape
    }
    val fillBrush = remember(tokens.style, accentColor, c.primaryAccent, c.secondaryAccent) {
        val primary = accentColor ?: c.primaryAccent
        when (tokens.style) {
            AppVisualStyle.HOLOGRAPHIC -> Brush.horizontalGradient(listOf(primary, c.secondaryAccent))
            else -> Brush.horizontalGradient(listOf(primary, primary))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(c.surfaceContainerHigh, shape)
            .then(
                if (tokens.style == AppVisualStyle.NEOBRUTALISM) {
                    Modifier.border(1.5.dp, c.border, shape)
                } else {
                    Modifier
                },
            ),
    ) {
        if (animated > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(fillBrush, shape),
            )
        }
    }
}

/**
 * Style-aware circular progress ring (determinate or indeterminate).
 */
@Composable
fun StyledProgressRing(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    size: Dp = 36.dp,
    strokeWidth: Dp = 3.5.dp,
    accentColor: Color? = null,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val activeColor = accentColor ?: c.primaryAccent
    val trackColor = c.surfaceContainerHigh
    val sweepAngle = if (progress != null) {
        progress.coerceIn(0f, 1f) * 360f
    } else {
        110f
    }
    val animatedAngleState: State<Float>? = if (progress != null || tokens.reducedMotion) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "progress_ring")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ring_angle",
        )
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Cargando" },
    ) {
        val strokePx = strokeWidth.toPx()
        val cap = if (tokens.style == AppVisualStyle.NEOBRUTALISM) StrokeCap.Square else StrokeCap.Round
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = strokePx, cap = cap),
        )
        drawArc(
            color = activeColor,
            startAngle = animatedAngleState?.value ?: -90f,
            sweepAngle = sweepAngle,
            useCenter = false,
            style = Stroke(width = strokePx, cap = cap),
        )
    }
}

/**
 * Shimmer loading skeleton that becomes static when system reduced motion is enabled.
 */
@Composable
fun StyledSkeleton(
    modifier: Modifier = Modifier,
    shape: Shape = LocalAppDesign.current.shapes.cardCompact,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val base = c.surfaceContainerHigh
    val highlight = if (tokens.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.55f)
    val resolvedShape = adaptShapeForStyle(shape)

    val offsetState: State<Float>? = if (tokens.reducedMotion) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "skeleton_shimmer")
        transition.animateFloat(
            initialValue = -1f,
            targetValue = 2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "skeleton_offset",
        )
    }
    val bandBrush = remember(highlight) {
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, highlight, Color.Transparent),
            startX = 0f,
            endX = 360f,
        )
    }

    Box(
        modifier = modifier
            .clip(resolvedShape)
            .background(base, resolvedShape)
            .drawBehind {
                val progress = offsetState?.value ?: return@drawBehind
                val bandWidth = 360f
                val dx = (size.width + bandWidth) * progress - bandWidth
                translate(left = dx) {
                    drawRect(
                        brush = bandBrush,
                        topLeft = Offset.Zero,
                        size = Size(width = bandWidth, height = size.height),
                    )
                }
            }
            .then(
                if (tokens.style == AppVisualStyle.NEOBRUTALISM) {
                    Modifier.border(tokens.elevation.borderWidth, c.border.copy(alpha = 0.45f), resolvedShape)
                } else {
                    Modifier
                },
            ),
    )
}

/**
 * Cohesive empty or error state card with icon, title, description, and optional real action.
 */
@Composable
fun StyledEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    accentColor: Color? = null,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val resolvedAccent = accentColor ?: c.primaryAccent

    StyledPanel(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TintedIconBadge(
                icon = icon,
                contentDescription = null,
                tint = resolvedAccent,
                size = 54.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                StyledButton(onClick = onAction) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
