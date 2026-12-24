package com.example.ui.screens.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.CategoryDistributionItem
import com.example.domain.model.DailyActivityBar
import com.example.domain.model.DayPeriodSlot
import com.example.domain.model.StatsTimeRange
import com.example.domain.model.TelemetryCategory
import com.example.domain.model.TimeSlotMetric
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import kotlin.math.abs

@Composable
internal fun CategoryDistributionCard(
    selectedRange: StatsTimeRange,
    totalWatchedMs: Long,
    items: List<CategoryDistributionItem>,
    inspectedCategory: TelemetryCategory?,
    onSelectCategory: (TelemetryCategory) -> Unit,
) {
    val preset = LocalArcticTheme.current
    val inspectedItem = items.firstOrNull { it.category == inspectedCategory }

    // Precompute non-overlapping normalized sweep angles summing to <= 360f
    val activeCount = items.count { it.watchedMs > 0L }
    val gapDeg = if (activeCount > 1) 3.0f else 0f
    val availableDeg = (360f - gapDeg * activeCount).coerceAtLeast(1f)
    val rawSweeps = items.map { item ->
        if (totalWatchedMs > 0L && item.watchedMs > 0L) {
            (item.watchedMs.toFloat() / totalWatchedMs.toFloat()) * availableDeg
        } else {
            0f
        }
    }

    val design = com.example.ui.theme.LocalAppDesign.current
    val animatedSweeps = items.mapIndexed { idx, _ ->
        animateFloatAsState(
            targetValue = rawSweeps[idx],
            animationSpec = if (design.reducedMotion) {
                androidx.compose.animation.core.snap()
            } else {
                spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.85f)
            },
            label = "donut_sweep_$idx",
        ).value
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Distribución por tipo",
                        style = MaterialTheme.typography.titleLarge,
                        color = KoriPalette.TextPrimary,
                    )
                    Text(
                        text = if (inspectedItem != null) {
                            "${inspectedItem.category.label}: ${formatDurationCompact(inspectedItem.watchedMs)} · ${inspectedItem.completedEpisodes} comp."
                        } else {
                            "Toca una categoría para filtrar el ranking"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (inspectedItem != null) categoryColor(inspectedItem.category) else KoriPalette.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                AnimatedVisibility(visible = inspectedItem != null) {
                    Surface(
                        onClick = { inspectedItem?.let { onSelectCategory(it.category) } },
                        shape = RoundedCornerShape(10.dp),
                        color = preset.glassSurfaceElevated,
                        border = BorderStroke(1.dp, preset.glassBorder),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Quitar filtro",
                                tint = KoriPalette.TextSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Limpiar",
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextSecondary,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(134.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val emptyRingColor = preset.glassBorder.copy(alpha = 0.42f)
                    val resolvedCategoryColors = items.map { categoryColor(it.category) }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 17.dp.toPx()
                        val diameter = size.minDimension - strokePx - 6.dp.toPx()
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                        val arcSize = Size(diameter, diameter)

                        if (totalWatchedMs <= 0L) {
                            drawArc(
                                color = emptyRingColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx),
                            )
                        } else {
                            var startAngle = -90f
                            items.forEachIndexed { idx, item ->
                                val sweep = animatedSweeps[idx]
                                if (sweep > 0.3f) {
                                    val isFocused = inspectedCategory == null || inspectedCategory == item.category
                                    val isExact = inspectedCategory == item.category
                                    val baseColor = resolvedCategoryColors[idx]
                                    val color = baseColor.copy(alpha = if (isFocused) 1f else 0.25f)
                                    val width = if (isExact) strokePx + 3.5.dp.toPx() else strokePx
                                    drawArc(
                                        color = color,
                                        startAngle = startAngle,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = width, cap = StrokeCap.Butt),
                                    )
                                    startAngle += sweep + gapDeg
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = (inspectedItem?.category?.shortLabel ?: selectedRange.label) to
                            formatDurationCompact(inspectedItem?.watchedMs ?: totalWatchedMs),
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        },
                        label = "donut_center",
                    ) { (topLabel, bottomValue) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = topLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = inspectedItem?.let { categoryColor(it.category) } ?: KoriPalette.TextMuted,
                                fontWeight = if (inspectedItem != null) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            Text(
                                text = bottomValue,
                                style = MaterialTheme.typography.titleMedium,
                                color = KoriPalette.TextPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items.forEach { item ->
                        val catColor = categoryColor(item.category)
                        val isInspected = inspectedCategory == item.category
                        val bgColor by animateColorAsState(
                            targetValue = if (isInspected) preset.activePillBg else preset.glassSurfaceElevated,
                            animationSpec = tween(180),
                            label = "cat_bg_${item.category.name}",
                        )
                        val borderColor by animateColorAsState(
                            targetValue = if (isInspected) catColor else preset.glassBorder,
                            animationSpec = tween(180),
                            label = "cat_border_${item.category.name}",
                        )
                        Surface(
                            onClick = { onSelectCategory(item.category) },
                            shape = RoundedCornerShape(14.dp),
                            color = bgColor,
                            border = BorderStroke(if (isInspected) 1.5.dp else 1.dp, borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("stats_category_${item.category.name}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(catColor),
                                    )
                                    Column {
                                        Text(
                                            text = item.category.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = KoriPalette.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${item.completedEpisodes} comp.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = KoriPalette.TextMuted,
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatDurationCompact(item.watchedMs),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = KoriPalette.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${item.percentage}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = catColor,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PeriodActivityChartCard(
    title: String,
    subtitle: String,
    selectedRange: StatsTimeRange,
    dailyGoalMinutes: Int,
    bars: List<DailyActivityBar>,
    selectedBarKey: Int?,
    onSelectBar: (Int) -> Unit,
) {
    val preset = LocalArcticTheme.current
    val goalMs = dailyGoalMinutes.coerceAtLeast(15) * 60_000L
    val rawMaxMs = bars.maxOfOrNull { it.totalMs } ?: 0L
    val showGoalLine = selectedRange == StatsTimeRange.SEVEN_DAYS &&
        rawMaxMs > 0L &&
        goalMs <= (rawMaxMs * 1.35f).toLong()
    val maxScaleMs = when {
        showGoalLine -> maxOf(rawMaxMs, goalMs).coerceAtLeast(60_000L)
        else -> rawMaxMs.coerceAtLeast(60_000L)
    }
    val selectedBar = bars.firstOrNull { it.dayKey == selectedBarKey }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                AnimatedContent(
                    targetState = title to subtitle,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "chart_title",
                    modifier = Modifier.weight(1f),
                ) { (t, s) ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = t,
                            style = MaterialTheme.typography.titleLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        Text(
                            text = s,
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextMuted,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    LegendDot("Peli", KoriPalette.BadgeCyan)
                    LegendDot("Serie", KoriPalette.BadgeAmber)
                    LegendDot("OVA", KoriPalette.BadgePurple)
                }
            }

            // Expandable detail tooltip for tapped bar
            AnimatedVisibility(
                visible = selectedBar != null,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                selectedBar?.let { bar ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = preset.activePillBg,
                        border = BorderStroke(1.dp, preset.primaryAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stats_bar_detail_pill"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = bar.rangeHint.ifBlank { bar.dayLabel },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = KoriPalette.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${formatDurationCompact(bar.totalMs)} · ${bar.sessionsCount} ses.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = preset.primaryAccent,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            if (bar.totalMs > 0L) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (bar.moviesMs > 0L) MiniBreakdownText("Peli", bar.moviesMs, KoriPalette.BadgeCyan)
                                    if (bar.seriesMs > 0L) MiniBreakdownText("Serie", bar.seriesMs, KoriPalette.BadgeAmber)
                                    if (bar.ovasMs > 0L) MiniBreakdownText("OVA", bar.ovasMs, KoriPalette.BadgePurple)
                                }
                            } else {
                                Text(
                                    text = "Sin reproducción registrada en este bloque",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KoriPalette.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp),
            ) {
                if (showGoalLine) {
                    val goalRatio = (goalMs.toFloat() / maxScaleMs.toFloat()).coerceIn(0.08f, 0.96f)
                    val goalLineColor = preset.primaryAccent.copy(alpha = 0.48f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .align(Alignment.TopCenter),
                    ) {
                        val y = size.height * (1f - goalRatio)
                        drawLine(
                            color = goalLineColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                        )
                    }
                    Text(
                        text = "Meta ${dailyGoalMinutes}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = preset.primaryAccent.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(RoundedCornerShape(6.dp))
                            .background(preset.glassSurfaceElevated.copy(alpha = 0.9f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    bars.forEachIndexed { idx, bar ->
                        val isSelected = selectedBarKey == bar.dayKey
                        val targetFraction = if (bar.totalMs > 0L) {
                            (bar.totalMs.toFloat() / maxScaleMs.toFloat()).coerceIn(0.07f, 1f)
                        } else {
                            0f
                        }
                        val animatedFraction by animateFloatAsState(
                            targetValue = targetFraction,
                            animationSpec = spring(
                                stiffness = Spring.StiffnessMediumLow - (idx * 18f).coerceAtLeast(0f),
                                dampingRatio = 0.78f,
                            ),
                            label = "activity_bar_$idx",
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectBar(bar.dayKey) }
                                .padding(vertical = 2.dp)
                                .testTag("stats_bar_${bar.dayKey}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(if (bars.size <= 6) 26.dp else 22.dp)
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        if (isSelected) preset.activePillBg
                                        else preset.glassSurfaceElevated,
                                    ),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                if (animatedFraction > 0.005f && bar.totalMs > 0L) {
                                    val totalF = bar.totalMs.toFloat()
                                    val moviesW = if (bar.moviesMs > 0L) (bar.moviesMs / totalF).coerceAtLeast(0.08f) else 0f
                                    val seriesW = if (bar.seriesMs > 0L) (bar.seriesMs / totalF).coerceAtLeast(0.08f) else 0f
                                    val ovasW = if (bar.ovasMs > 0L) (bar.ovasMs / totalF).coerceAtLeast(0.08f) else 0f
                                    val alphaFactor = if (selectedBarKey == null || isSelected) 1f else 0.42f

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(animatedFraction.coerceIn(0.01f, 1f)),
                                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
                                    ) {
                                        if (ovasW > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(ovasW)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(KoriPalette.BadgePurple.copy(alpha = alphaFactor)),
                                            )
                                        }
                                        if (seriesW > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(seriesW)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(KoriPalette.BadgeAmber.copy(alpha = alphaFactor)),
                                            )
                                        }
                                        if (moviesW > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(moviesW)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(KoriPalette.BadgeCyan.copy(alpha = alphaFactor)),
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = bar.dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isSelected -> KoriPalette.TextPrimary
                                    bar.isHighlighted -> preset.primaryAccent
                                    else -> KoriPalette.TextMuted
                                },
                                fontWeight = if (bar.isHighlighted || isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniBreakdownText(label: String, durationMs: Long, color: Color) {
    Text(
        text = "$label ${formatDurationCompact(durationMs)}",
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = KoriPalette.TextMuted,
        )
    }
}

@Composable
internal fun PaceAndTimeOfDayCard(
    averageSpeed: Float,
    dominantSlot: DayPeriodSlot?,
    timeSlots: List<TimeSlotMetric>,
    periodSessionsCount: Int,
) {
    val preset = LocalArcticTheme.current
    val maxSlotMs = timeSlots.maxOfOrNull { it.watchedMs }?.coerceAtLeast(1L) ?: 1L
    val speedLabel = if (abs((averageSpeed * 100).toInt() % 10) != 0) {
        String.format("%.2fx", averageSpeed)
    } else {
        String.format("%.1fx", averageSpeed)
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Ritmo y horario",
                    style = MaterialTheme.typography.titleLarge,
                    color = KoriPalette.TextPrimary,
                )
                Text(
                    text = "$periodSessionsCount ${if (periodSessionsCount == 1) "sesión" else "sesiones"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = KoriPalette.TextMuted,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = preset.glassSurfaceElevated,
                    border = BorderStroke(1.dp, preset.glassBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(preset.primaryAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = preset.primaryAccent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column {
                            Text(
                                text = speedLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = KoriPalette.TextPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Ritmo medio",
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextMuted,
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = preset.glassSurfaceElevated,
                    border = BorderStroke(1.dp, preset.glassBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(KoriPalette.BadgeAmber.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = KoriPalette.BadgeAmber,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column {
                            Text(
                                text = dominantSlot?.label ?: "Sin datos",
                                style = MaterialTheme.typography.titleMedium,
                                color = KoriPalette.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = dominantSlot?.rangeLabel ?: "00-24h",
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextMuted,
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                timeSlots.forEach { metric ->
                    val isDominant = dominantSlot == metric.slot && metric.watchedMs > 0L
                    val targetFraction = if (metric.watchedMs > 0L) {
                        (metric.watchedMs.toFloat() / maxSlotMs.toFloat()).coerceIn(0.04f, 1f)
                    } else {
                        0f
                    }
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.82f),
                        label = "slot_bar_${metric.slot.name}",
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = metric.slot.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isDominant) KoriPalette.TextPrimary else KoriPalette.TextSecondary,
                            fontWeight = if (isDominant) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.width(78.dp),
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(preset.glassSurfaceElevated),
                        ) {
                            if (animatedFraction > 0.005f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedFraction)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (isDominant) KoriPalette.BadgeAmber else preset.primaryAccent),
                                )
                            }
                        }
                        Text(
                            text = if (metric.watchedMs > 0L) "${metric.percentage}%" else "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDominant) KoriPalette.BadgeAmber else KoriPalette.TextMuted,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(34.dp),
                        )
                        Text(
                            text = formatDurationCompact(metric.watchedMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = KoriPalette.TextPrimary,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(54.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun categoryColor(category: TelemetryCategory): Color = when (category) {
    TelemetryCategory.MOVIES -> KoriPalette.BadgeCyan
    TelemetryCategory.SERIES -> KoriPalette.BadgeAmber
    TelemetryCategory.OVAS_SPECIALS -> KoriPalette.BadgePurple
}

internal fun formatDurationCompact(ms: Long): String {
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
