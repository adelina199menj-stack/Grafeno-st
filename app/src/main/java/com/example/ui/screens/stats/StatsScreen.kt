package com.example.ui.screens.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.StatsTimeRange
import com.example.domain.model.TelemetryCategory
import com.example.domain.model.TopTitleMetric
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.LocalArcticTheme
import kotlin.math.abs

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onPlayTitle: (TopTitleMetric) -> Unit,
    onOpenAnime: (String) -> Unit,
    contentBottomPadding: Dp,
    contentStartPadding: Dp = 0.dp,
    scrollToTopSignal: Int = 0,
    activeGlobalEvents: List<com.example.domain.model.GlobalEventAnnouncement> = emptyList(),
    isSignedIn: Boolean = true,
    onEventCtaClick: ((com.example.domain.model.GlobalEventAnnouncement) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val preset = LocalArcticTheme.current
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        viewModel.refreshNow()
        viewModel.refreshCacheSize()
    }
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            listState.animateScrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(start = contentStartPadding)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentBottomPadding + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (activeGlobalEvents.isNotEmpty()) {
            item(key = "stats_global_events") {
                com.example.ui.components.GlobalEventsBannerStrip(
                    events = activeGlobalEvents,
                    maxItems = 1,
                    isSignedIn = isSignedIn,
                    location = com.example.domain.model.EventDisplayLocation.STATS,
                    onEventCtaClick = onEventCtaClick,
                )
            }
        }
        // 0. Clean Header + Library Breakdown Toggle
        item(key = "stats_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Actividad",
                        style = MaterialTheme.typography.headlineSmall,
                        color = KoriPalette.TextPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    AnimatedContent(
                        targetState = state.selectedRange.fullLabel +
                            if (state.periodRangeSubtitle.isNotBlank()) " · ${state.periodRangeSubtitle}" else "",
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "stats_header_sub",
                    ) { subtitle ->
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = KoriPalette.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    color = if (state.showLibraryBreakdown) preset.primaryAccent else preset.activePillBg,
                    border = BorderStroke(
                        1.dp,
                        if (state.showLibraryBreakdown) preset.primaryAccent else preset.glassBorder,
                    ),
                ) {
                    IconButton(
                        onClick = { viewModel.toggleLibraryBreakdown() },
                        modifier = Modifier.testTag("stats_toggle_library_summary"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = "Alternar resumen de biblioteca",
                            tint = if (state.showLibraryBreakdown) preset.onPrimaryAccent else preset.primaryAccent,
                        )
                    }
                }
            }
        }

        // 1. Animated Sliding Segmented Period Filter (Hoy | 7D | 30D | Todo)
        item(key = "stats_range_bar") {
            SegmentedRangeBar(
                selectedRange = state.selectedRange,
                onSelectRange = { viewModel.selectRange(it) },
            )
        }

        // Optional Real Library Summary Drawer toggled by Top-Right Chart Button
        item(key = "stats_library_drawer") {
            AnimatedVisibility(visible = state.showLibraryBreakdown) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Resumen de biblioteca local",
                                style = MaterialTheme.typography.titleSmall,
                                color = KoriPalette.TextPrimary,
                            )
                            Text(
                                text = "${state.libraryStats.savedTitlesCount} guardados · ${String.format("%.1f", state.cacheSizeMb)} MB",
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextSecondary,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MiniLibraryChip("Viendo", state.libraryStats.watchingCount, preset.primaryAccent, Modifier.weight(1f))
                            MiniLibraryChip("Pendiente", state.libraryStats.planToWatchCount, KoriPalette.BadgeAmber, Modifier.weight(1f))
                            MiniLibraryChip("Completado", state.libraryStats.completedTitlesCount, KoriPalette.BadgeEmerald, Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 2. Daily Goal & Period Summary Hero Card
        item(key = "stats_goal_hero") {
            DailyGoalSummaryCard(
                state = state,
                onSelectDailyGoal = { minutes -> viewModel.setDailyGoalMinutes(minutes) },
            )
        }

        // 3. Automatic Category Distribution (Animated Donut + Interactive Filter Cards)
        item(key = "stats_category_dist") {
            CategoryDistributionCard(
                selectedRange = state.selectedRange,
                totalWatchedMs = state.periodWatchedMs,
                items = state.categoryDistribution,
                inspectedCategory = state.inspectedCategory,
                onSelectCategory = { viewModel.toggleInspectCategory(it) },
            )
        }

        // 4. Period-Adaptive Stacked Bar Chart (4h blocks / 7d / 30d / 6 months)
        item(key = "stats_period_chart") {
            PeriodActivityChartCard(
                title = state.activityChartTitle,
                subtitle = state.activityChartSubtitle,
                selectedRange = state.selectedRange,
                dailyGoalMinutes = state.dailyGoalMinutes,
                bars = state.activityBars,
                selectedBarKey = state.selectedBarKey,
                onSelectBar = { viewModel.selectBar(it) },
            )
        }

        // 5. Pace & Time-of-Day Distribution Card
        item(key = "stats_pace_slots") {
            PaceAndTimeOfDayCard(
                averageSpeed = state.averageSpeed,
                dominantSlot = state.dominantSlot,
                timeSlots = state.timeSlots,
                periodSessionsCount = state.periodSessionsCount,
            )
        }

        // 6. Top Titles of Selected Period (also filtered by inspectedCategory)
        item(key = "stats_top_titles") {
            TopTitlesPeriodCard(
                selectedRange = state.selectedRange,
                inspectedCategory = state.inspectedCategory,
                topTitles = state.topTitles,
                hasCompletedOnlyHistory = state.periodWatchedMs <= 0L && state.periodCompletedEpisodes > 0,
                onClearCategoryFilter = { viewModel.clearInspectedCategory() },
                onOpenAnime = onOpenAnime,
                onPlayTitle = onPlayTitle,
            )
        }
    }
}

@Composable
private fun SegmentedRangeBar(
    selectedRange: StatsTimeRange,
    onSelectRange: (StatsTimeRange) -> Unit,
) {
    val preset = LocalArcticTheme.current
    val ranges = StatsTimeRange.entries
    val selectedIndex = ranges.indexOf(selectedRange).coerceAtLeast(0)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = RoundedCornerShape(16.dp),
        color = preset.glassSurface,
        border = BorderStroke(1.dp, preset.glassBorder),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
        ) {
            val segmentWidth = maxWidth / ranges.size
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.84f),
                label = "stats_range_pill_offset",
            )

            // Sliding active pill
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(preset.primaryAccent),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                ranges.forEach { range ->
                    val selected = range == selectedRange
                    val textColor by animateColorAsState(
                        targetValue = if (selected) preset.onPrimaryAccent else KoriPalette.TextSecondary,
                        animationSpec = tween(160),
                        label = "stats_range_text_${range.name}",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectRange(range) }
                            .testTag("stats_range_${range.name}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = range.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = textColor,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniLibraryChip(
    label: String,
    count: Int,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val preset = LocalArcticTheme.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = preset.glassSurfaceElevated,
        border = BorderStroke(1.dp, preset.glassBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
                maxLines = 1,
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleMedium,
                color = tint,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DailyGoalSummaryCard(
    state: StatsUiState,
    onSelectDailyGoal: (Int) -> Unit,
) {
    val preset = LocalArcticTheme.current
    val goalOptions = listOf(30 to "30m", 60 to "1h", 120 to "2h", 180 to "3h")
    val animatedGoalFraction by animateFloatAsState(
        targetValue = state.dailyGoalFraction,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.85f),
        label = "goal_ring_fraction",
    )

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Circular Daily Goal Ring (always reflects today's goal progress)
                Box(
                    modifier = Modifier.size(104.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val trackColor = preset.glassBorder.copy(alpha = 0.45f)
                    val activeColor = if (state.dailyGoalReached) KoriPalette.BadgeEmerald else preset.primaryAccent
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 10.dp.toPx()
                        val diameter = size.minDimension - strokePx
                        val topLeft = Offset(strokePx / 2f, strokePx / 2f)
                        val arcSize = Size(diameter, diameter)
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )
                        if (animatedGoalFraction > 0.005f) {
                            drawArc(
                                color = activeColor,
                                startAngle = -90f,
                                sweepAngle = (360f * animatedGoalFraction).coerceAtLeast(6f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${state.dailyGoalPercent}%",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (state.dailyGoalReached) KoriPalette.BadgeEmerald else preset.primaryAccent,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (state.dailyGoalReached) "Meta hoy ✓" else "Meta hoy",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.dailyGoalReached) KoriPalette.BadgeEmerald else KoriPalette.TextSecondary,
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Explicit period label + trend delta pill so filter changes are immediately legible
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = preset.activePillBg,
                            border = BorderStroke(1.dp, preset.primaryAccent.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = state.selectedRange.fullLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = preset.primaryAccent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                maxLines = 1,
                            )
                        }

                        val delta = state.periodDeltaPercent
                        val compLabel = state.selectedRange.comparisonLabel
                        if (delta != null && compLabel != null) {
                            val positive = delta >= 0
                            val tint = if (positive) KoriPalette.BadgeEmerald else KoriPalette.ErrorRed
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = tint.copy(alpha = 0.14f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = if (positive) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = "${if (positive) "+" else "-"}${abs(delta)}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tint,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = formatDurationCompact(state.periodWatchedMs),
                        transitionSpec = {
                            (slideInVertically { it / 2 } + fadeIn(tween(180))) togetherWith
                                (slideOutVertically { -it / 2 } + fadeOut(tween(120)))
                        },
                        label = "hero_duration",
                    ) { value ->
                        Text(
                            text = value,
                            style = MaterialTheme.typography.displaySmall,
                            color = KoriPalette.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }

                    Text(
                        text = buildString {
                            append("Hoy: ${formatDurationCompact(state.todayWatchedMs)} / ${state.dailyGoalMinutes} min")
                            if (state.selectedRange != StatsTimeRange.TODAY && state.activeDaysCount > 0) {
                                append(" · Prom. ${formatDurationCompact(state.avgPerActiveDayMs)}/día")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Compact 3-column KPI strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroMiniKpi(
                    icon = Icons.Rounded.LocalFireDepartment,
                    tint = KoriPalette.BadgeAmber,
                    value = "${state.currentStreakDays}d",
                    label = "Racha · mejor ${state.bestStreakDays}d",
                    modifier = Modifier.weight(1f),
                )
                HeroMiniKpi(
                    icon = Icons.Rounded.CheckCircle,
                    tint = KoriPalette.BadgeEmerald,
                    value = "${state.periodCompletedEpisodes}/${state.periodTotalEpisodes}",
                    label = "Completados",
                    modifier = Modifier.weight(1f),
                )
                HeroMiniKpi(
                    icon = Icons.Rounded.CalendarToday,
                    tint = preset.primaryAccent,
                    value = "${state.activeDaysCount}",
                    label = if (state.activeDaysCount == 1) "Día activo" else "Días activos",
                    modifier = Modifier.weight(1f),
                )
            }

            // Daily Goal Selector Row (48.dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Meta diaria",
                    style = MaterialTheme.typography.labelMedium,
                    color = KoriPalette.TextMuted,
                    modifier = Modifier.padding(end = 4.dp),
                )
                goalOptions.forEach { (minutes, label) ->
                    val selected = state.dailyGoalMinutes == minutes
                    val bg by animateColorAsState(
                        targetValue = if (selected) preset.primaryAccent else preset.glassSurfaceElevated,
                        animationSpec = tween(160),
                        label = "goal_bg_$minutes",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) preset.onPrimaryAccent else KoriPalette.TextSecondary,
                        animationSpec = tween(160),
                        label = "goal_fg_$minutes",
                    )
                    Surface(
                        onClick = { onSelectDailyGoal(minutes) },
                        shape = RoundedCornerShape(12.dp),
                        color = bg,
                        border = BorderStroke(
                            1.dp,
                            if (selected) preset.primaryAccent else preset.glassBorder,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("stats_goal_$minutes"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = fg,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMiniKpi(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val preset = LocalArcticTheme.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = preset.glassSurfaceElevated,
        border = BorderStroke(1.dp, preset.glassBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    color = KoriPalette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TopTitlesPeriodCard(
    selectedRange: StatsTimeRange,
    inspectedCategory: TelemetryCategory?,
    topTitles: List<TopTitleMetric>,
    hasCompletedOnlyHistory: Boolean,
    onClearCategoryFilter: () -> Unit,
    onOpenAnime: (String) -> Unit,
    onPlayTitle: (TopTitleMetric) -> Unit,
) {
    val preset = LocalArcticTheme.current
    val maxTitleMs = topTitles.maxOfOrNull { it.watchedMs }?.coerceAtLeast(1L) ?: 1L

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = preset.primaryAccent,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "Top títulos · ${selectedRange.label}",
                            style = MaterialTheme.typography.titleLarge,
                            color = KoriPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                AnimatedVisibility(visible = inspectedCategory != null) {
                    inspectedCategory?.let { cat ->
                        val catColor = categoryColor(cat)
                        Surface(
                            onClick = onClearCategoryFilter,
                            shape = RoundedCornerShape(10.dp),
                            color = catColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, catColor.copy(alpha = 0.4f)),
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = cat.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = catColor,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Quitar filtro de categoría",
                                    tint = catColor,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (topTitles.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = preset.glassSurfaceElevated,
                    border = BorderStroke(1.dp, preset.glassBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleOutline,
                            contentDescription = null,
                            tint = preset.primaryAccent,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = when {
                                inspectedCategory != null -> "Sin títulos de ${inspectedCategory.label} en ${selectedRange.fullLabel.lowercase()}. Toca el filtro para ver todos."
                                hasCompletedOnlyHistory -> "Tienes episodios marcados como completados en ${selectedRange.fullLabel.lowercase()}, pero aún sin tiempo de reproducción registrado."
                                else -> "Sin sesiones en ${selectedRange.fullLabel.lowercase()}. Reproduce un episodio para ver tus métricas reales."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                }
            } else {
                topTitles.forEachIndexed { index, item ->
                    val catColor = categoryColor(item.category)
                    val targetFraction = (item.watchedMs.toFloat() / maxTitleMs.toFloat()).coerceIn(0.05f, 1f)
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
                        label = "top_title_bar_${item.slug}",
                    )

                    Surface(
                        onClick = { onOpenAnime(item.slug) },
                        shape = RoundedCornerShape(16.dp),
                        color = preset.glassSurfaceElevated,
                        border = BorderStroke(1.dp, preset.glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stats_top_title_${index + 1}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "#${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (index == 0) KoriPalette.BadgeAmber else KoriPalette.TextMuted,
                                fontWeight = FontWeight.Bold,
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = KoriPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = catColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, catColor.copy(alpha = 0.35f)),
                                    ) {
                                        Text(
                                            text = item.category.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = catColor,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(preset.glassBorder.copy(alpha = 0.4f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(animatedFraction)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(catColor),
                                    )
                                }

                                Text(
                                    text = buildString {
                                        append("${item.sharePercent}% del periodo")
                                        if (item.completedEpisodes > 0) {
                                            append(" · ${item.completedEpisodes} ep. comp.")
                                        } else {
                                            append(" · Ep. ${item.lastEpisodeNumber}")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KoriPalette.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = formatDurationCompact(item.watchedMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KoriPalette.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                IconButton(
                                    onClick = { onPlayTitle(item) },
                                    modifier = Modifier.testTag("stats_play_top_${index + 1}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Reproducir ${item.title}",
                                        tint = preset.primaryAccent,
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
fun StatPillCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val preset = LocalArcticTheme.current
    val design = LocalAppDesign.current
    GlassCard(
        modifier = modifier,
        shape = design.shapes.cardCompact,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = preset.primaryAccent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
