package com.example.ui.screens.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.concurrency.AppDispatchers
import com.example.data.local.PlaybackSessionEntity
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.repository.AnimeRepository
import com.example.domain.model.CategoryDistributionItem
import com.example.domain.model.DailyActivityBar
import com.example.domain.model.DayPeriodSlot
import com.example.domain.model.StatsTimeRange
import com.example.domain.model.TelemetryCategory
import com.example.domain.model.TimeSlotMetric
import com.example.domain.model.TopTitleMetric
import com.example.domain.model.WatchStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.roundToInt

data class StatsUiState(
    val selectedRange: StatsTimeRange = StatsTimeRange.SEVEN_DAYS,
    val inspectedCategory: TelemetryCategory? = null,
    val selectedBarKey: Int? = null,
    val showLibraryBreakdown: Boolean = false,
    val dailyGoalMinutes: Int = 60,
    val todayWatchedMs: Long = 0L,
    val dailyGoalPercent: Int = 0,
    val dailyGoalFraction: Float = 0f,
    val dailyGoalReached: Boolean = false,
    val periodWatchedMs: Long = 0L,
    val previousPeriodWatchedMs: Long = 0L,
    val periodDeltaPercent: Int? = null,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val activeDaysCount: Int = 0,
    val periodSessionsCount: Int = 0,
    val avgPerActiveDayMs: Long = 0L,
    val periodCompletedEpisodes: Int = 0,
    val periodTotalEpisodes: Int = 0,
    val periodRangeSubtitle: String = "",
    val categoryDistribution: List<CategoryDistributionItem> = emptyList(),
    val activityBars: List<DailyActivityBar> = emptyList(),
    val activityChartTitle: String = "Actividad de 7 días",
    val activityChartSubtitle: String = "",
    val averageSpeed: Float = 1.0f,
    val dominantSlot: DayPeriodSlot? = null,
    val timeSlots: List<TimeSlotMetric> = emptyList(),
    val topTitles: List<TopTitleMetric> = emptyList(),
    val totalPeriodTitlesCount: Int = 0,
    val libraryStats: WatchStats = WatchStats(),
    val cacheSizeMb: Double = 0.0,
)

private data class StatsControls(
    val range: StatsTimeRange = StatsTimeRange.SEVEN_DAYS,
    val inspectedCategory: TelemetryCategory? = null,
    val selectedBarKey: Int? = null,
    val showLibraryBreakdown: Boolean = false,
    val cacheSizeMb: Double = 0.0,
    val clockRefreshToken: Long = 0L,
)

private data class NormalizedSession(
    val raw: PlaybackSessionEntity,
    val categoryId: Int,
    val category: TelemetryCategory,
    val dayKey: Int,
    val epochDay: Long,
    val hourOfDay: Int,
    val durationMs: Long,
    val speed: Float,
)

private data class StatsRawSnapshot(
    val sessions: List<PlaybackSessionEntity>,
    val history: List<WatchHistoryEntity>,
    val saved: List<SavedAnimeEntity>,
    val libraryStats: WatchStats,
)

class StatsViewModel(
    private val repository: AnimeRepository,
) : ViewModel() {

    private val controls = MutableStateFlow(StatsControls())

    private val dataSnapshotFlow = combine(
        repository.playbackSessionsFlow,
        repository.watchHistoryFlow,
        repository.savedAnimeFlow,
        repository.watchStatsFlow,
    ) { sessions, history, saved, libraryStats ->
        StatsRawSnapshot(
            sessions = sessions,
            history = history,
            saved = saved,
            libraryStats = libraryStats,
        )
    }

    val uiState: StateFlow<StatsUiState> = combine(
        controls,
        dataSnapshotFlow,
        repository.settingsFlow,
    ) { ctrl, snapshot, settings ->
        computeStatsState(
            controls = ctrl,
            sessions = snapshot.sessions,
            history = snapshot.history,
            saved = snapshot.saved,
            dailyGoalMinutes = settings.dailyGoalMinutes,
            libraryStats = snapshot.libraryStats,
        )
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = StatsUiState(),
        )

    fun refreshNow() {
        val nowMs = System.currentTimeMillis()
        controls.update { it.copy(clockRefreshToken = nowMs) }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val sizeMb = repository.getCacheSizeMb()
            controls.update { it.copy(cacheSizeMb = sizeMb) }
        }
    }

    fun selectRange(range: StatsTimeRange) {
        controls.update { current ->
            if (current.range == range) current
            else current.copy(range = range, selectedBarKey = null)
        }
    }

    fun selectBar(barKey: Int) {
        controls.update { current ->
            val next = if (current.selectedBarKey == barKey) null else barKey
            current.copy(selectedBarKey = next)
        }
    }

    fun toggleInspectCategory(category: TelemetryCategory) {
        controls.update { current ->
            val next = if (current.inspectedCategory == category) null else category
            current.copy(inspectedCategory = next)
        }
    }

    fun clearInspectedCategory() {
        controls.update { it.copy(inspectedCategory = null) }
    }

    fun toggleLibraryBreakdown() {
        controls.update { it.copy(showLibraryBreakdown = !it.showLibraryBreakdown) }
    }

    fun setDailyGoalMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.updateDailyGoalMinutes(minutes)
        }
    }

    private fun computeStatsState(
        controls: StatsControls,
        sessions: List<PlaybackSessionEntity>,
        history: List<WatchHistoryEntity>,
        saved: List<SavedAnimeEntity>,
        dailyGoalMinutes: Int,
        libraryStats: WatchStats,
    ): StatsUiState {
        val nowCal = Calendar.getInstance()
        val todayKey = dayKeyFromCalendar(nowCal)
        val todayEpochDay = dayKeyToEpochDay(todayKey)
        val currentHour = nowCal.get(Calendar.HOUR_OF_DAY)

        val endOfTodayCal = startOfDayCalendar(nowCal).apply {
            add(Calendar.DAY_OF_YEAR, 1)
            add(Calendar.MILLISECOND, -1)
        }
        val endOfTodayMs = endOfTodayCal.timeInMillis

        // Resolve most authoritative category per slug (saved library -> history -> session)
        val savedCategoryBySlug = saved.associate { it.slug to it.categoryId }
        val historyCategoryBySlug = history
            .sortedByDescending { it.watchedAt }
            .associate { it.slug to it.categoryId }

        fun resolveCategoryId(slug: String, fallback: Int): Int {
            return savedCategoryBySlug[slug]
                ?: historyCategoryBySlug[slug]
                ?: fallback
        }

        // Normalize sessions strictly in local timezone to avoid dayKey drift across timezones or cloud sync
        val normalizedSessions = sessions.mapNotNull { session ->
            val duration = session.watchedDurationMs.coerceIn(0L, MAX_SESSION_MS)
            if (duration <= 0L) return@mapNotNull null

            val resolvedDayKey = if (session.startedAtMs > 0L) {
                val cal = Calendar.getInstance().apply { timeInMillis = session.startedAtMs }
                dayKeyFromCalendar(cal)
            } else {
                session.dayKey.takeIf { it in 19700101..29991231 } ?: return@mapNotNull null
            }

            val resolvedHour = if (session.startedAtMs > 0L) {
                Calendar.getInstance().apply { timeInMillis = session.startedAtMs }
                    .get(Calendar.HOUR_OF_DAY)
            } else {
                session.hourOfDay.coerceIn(0, 23)
            }

            val resolvedCatId = resolveCategoryId(session.slug, session.categoryId)
            NormalizedSession(
                raw = session,
                categoryId = resolvedCatId,
                category = TelemetryCategory.fromCategoryId(resolvedCatId),
                dayKey = resolvedDayKey,
                epochDay = dayKeyToEpochDay(resolvedDayKey),
                hourOfDay = resolvedHour,
                durationMs = duration,
                speed = session.playbackSpeed.takeIf { it.isFinite() && it in 0.25f..4.0f } ?: 1.0f,
            )
        }

        // Period bounds
        val windowStartCal = controls.range.daysBack?.let { days ->
            startOfDayCalendar(nowCal).apply {
                add(Calendar.DAY_OF_YEAR, -(days - 1))
            }
        }
        val minDayKey = windowStartCal?.let { dayKeyFromCalendar(it) }
        val minTimestampMs = windowStartCal?.timeInMillis ?: Long.MIN_VALUE

        val periodSessions = if (minDayKey != null) {
            normalizedSessions.filter { it.dayKey in minDayKey..todayKey }
        } else {
            normalizedSessions
        }

        val periodHistory = if (windowStartCal != null) {
            history.filter { it.watchedAt in minTimestampMs..endOfTodayMs }
        } else {
            history
        }

        // Previous equivalent window for trend delta
        val previousPeriodWatchedMs = controls.range.daysBack?.let { days ->
            val prevEndCal = startOfDayCalendar(windowStartCal ?: nowCal).apply {
                add(Calendar.DAY_OF_YEAR, -1)
            }
            val prevStartCal = startOfDayCalendar(prevEndCal).apply {
                add(Calendar.DAY_OF_YEAR, -(days - 1))
            }
            val prevMinKey = dayKeyFromCalendar(prevStartCal)
            val prevMaxKey = dayKeyFromCalendar(prevEndCal)
            normalizedSessions
                .filter { it.dayKey in prevMinKey..prevMaxKey }
                .sumOf { it.durationMs }
        } ?: 0L

        val todayWatchedMs = normalizedSessions
            .filter { it.dayKey == todayKey }
            .sumOf { it.durationMs }

        val periodWatchedMs = periodSessions.sumOf { it.durationMs }
        val deltaPercent = if (controls.range.comparisonLabel != null && previousPeriodWatchedMs > 0L) {
            (((periodWatchedMs - previousPeriodWatchedMs).toDouble() / previousPeriodWatchedMs.toDouble()) * 100.0)
                .roundToInt()
        } else {
            null
        }

        val goalMs = (dailyGoalMinutes.coerceAtLeast(15) * 60_000L).toDouble()
        val goalFraction = (todayWatchedMs.toDouble() / goalMs).toFloat().coerceIn(0f, 1f)
        val goalPercent = ((todayWatchedMs.toDouble() / goalMs) * 100.0).roundToInt().coerceAtLeast(0)
        val goalReached = todayWatchedMs >= goalMs.toLong()

        val (currentStreak, bestStreak) = computeStreaks(normalizedSessions, todayEpochDay)
        val activeDaysCount = periodSessions.map { it.dayKey }.toSet().size
        val avgPerActiveDayMs = if (activeDaysCount > 0) periodWatchedMs / activeDaysCount else 0L

        val periodRangeSubtitle = when (controls.range) {
            StatsTimeRange.TODAY -> formatDayMonth(nowCal)
            StatsTimeRange.SEVEN_DAYS -> {
                val start = windowStartCal ?: nowCal
                "${formatDayMonth(start)} – ${formatDayMonth(nowCal)}"
            }
            StatsTimeRange.THIRTY_DAYS -> {
                val start = windowStartCal ?: nowCal
                "${formatDayMonth(start)} – ${formatDayMonth(nowCal)}"
            }
            StatsTimeRange.ALL -> {
                val earliestEpoch = normalizedSessions.minOfOrNull { it.epochDay }
                if (earliestEpoch != null) {
                    val cal = calendarFromEpochDay(earliestEpoch)
                    "Desde ${formatMonthYear(cal)}"
                } else {
                    "Todo el historial"
                }
            }
        }

        // Category Distribution with Largest Remainder percentages (always sum to 100%)
        val categoriesOrder = listOf(
            TelemetryCategory.MOVIES,
            TelemetryCategory.SERIES,
            TelemetryCategory.OVAS_SPECIALS,
        )
        val rawCategoryDurations = categoriesOrder.map { cat ->
            periodSessions.filter { it.category == cat }.sumOf { it.durationMs }
        }
        val categoryPercentages = largestRemainderPercentages(rawCategoryDurations)
        val categoryDistribution = categoriesOrder.mapIndexed { idx, cat ->
            val completedCount = periodHistory.count {
                it.completed && TelemetryCategory.fromCategoryId(resolveCategoryId(it.slug, it.categoryId)) == cat
            }
            CategoryDistributionItem(
                category = cat,
                watchedMs = rawCategoryDurations[idx],
                completedEpisodes = completedCount,
                percentage = categoryPercentages[idx],
            )
        }

        // Adaptive activity chart bars matching the selected time range
        val chartSpec = buildActivityBars(
            range = controls.range,
            nowCal = nowCal,
            todayKey = todayKey,
            currentHour = currentHour,
            allSessions = normalizedSessions,
            periodSessions = periodSessions,
        )

        // Time-weighted Average Playback Speed
        val weightedSpeedSum = periodSessions.sumOf {
            it.durationMs.toDouble() * it.speed.toDouble()
        }
        val avgSpeed = if (periodWatchedMs > 0L) {
            (weightedSpeedSum / periodWatchedMs.toDouble()).toFloat()
        } else {
            1.0f
        }

        // Time-of-Day Distribution with Largest Remainder percentages
        val slotDurations = DayPeriodSlot.entries.map { slot ->
            periodSessions.filter { DayPeriodSlot.fromHour(it.hourOfDay) == slot }.sumOf { it.durationMs }
        }
        val slotPercentages = largestRemainderPercentages(slotDurations)
        val timeSlots = DayPeriodSlot.entries.mapIndexed { idx, slot ->
            TimeSlotMetric(
                slot = slot,
                watchedMs = slotDurations[idx],
                percentage = slotPercentages[idx],
                sessionsCount = periodSessions.count { DayPeriodSlot.fromHour(it.hourOfDay) == slot },
            )
        }
        val dominantSlot = timeSlots.maxByOrNull { it.watchedMs }?.takeIf { it.watchedMs > 0L }?.slot

        // Top Titles in Selected Period (respecting inspectedCategory filter)
        val historyBySlug = history.groupBy { it.slug }
        val periodHistoryBySlug = periodHistory.groupBy { it.slug }
        val allPeriodTitles = periodSessions
            .groupBy { it.raw.slug }
            .map { (slug, list) ->
                val latestSession = list.maxByOrNull { it.raw.endedAtMs }!!
                val latestHistoryEp = historyBySlug[slug]?.maxByOrNull { it.watchedAt }?.episodeNumber
                val completedInPeriod = periodHistoryBySlug[slug]?.count { it.completed } ?: 0
                val totalTitleMs = list.sumOf { it.durationMs }
                val sharePct = if (periodWatchedMs > 0L) {
                    ((totalTitleMs.toDouble() / periodWatchedMs.toDouble()) * 100.0).roundToInt()
                } else {
                    0
                }
                TopTitleMetric(
                    slug = slug,
                    title = latestSession.raw.animeTitle.ifBlank { slug },
                    posterUrl = latestSession.raw.posterUrl,
                    category = latestSession.category,
                    categoryId = latestSession.categoryId,
                    watchedMs = totalTitleMs,
                    lastEpisodeNumber = (latestHistoryEp ?: latestSession.raw.episodeNumber).coerceAtLeast(1),
                    completedEpisodes = completedInPeriod,
                    sessionsCount = list.size,
                    sharePercent = sharePct,
                )
            }
            .sortedByDescending { it.watchedMs }

        val filteredTopTitles = controls.inspectedCategory?.let { cat ->
            allPeriodTitles.filter { it.category == cat }
        } ?: allPeriodTitles

        val validSelectedBarKey = controls.selectedBarKey?.takeIf { key ->
            chartSpec.bars.any { it.dayKey == key }
        }

        return StatsUiState(
            selectedRange = controls.range,
            inspectedCategory = controls.inspectedCategory,
            selectedBarKey = validSelectedBarKey,
            showLibraryBreakdown = controls.showLibraryBreakdown,
            dailyGoalMinutes = dailyGoalMinutes,
            todayWatchedMs = todayWatchedMs,
            dailyGoalPercent = goalPercent,
            dailyGoalFraction = goalFraction,
            dailyGoalReached = goalReached,
            periodWatchedMs = periodWatchedMs,
            previousPeriodWatchedMs = previousPeriodWatchedMs,
            periodDeltaPercent = deltaPercent,
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            activeDaysCount = activeDaysCount,
            periodSessionsCount = periodSessions.size,
            avgPerActiveDayMs = avgPerActiveDayMs,
            periodCompletedEpisodes = periodHistory.count { it.completed },
            periodTotalEpisodes = periodHistory.size,
            periodRangeSubtitle = periodRangeSubtitle,
            categoryDistribution = categoryDistribution,
            activityBars = chartSpec.bars,
            activityChartTitle = chartSpec.title,
            activityChartSubtitle = chartSpec.subtitle,
            averageSpeed = avgSpeed,
            dominantSlot = dominantSlot,
            timeSlots = timeSlots,
            topTitles = filteredTopTitles.take(6),
            totalPeriodTitlesCount = allPeriodTitles.size,
            libraryStats = libraryStats,
            cacheSizeMb = controls.cacheSizeMb,
        )
    }

    private data class ActivityChartSpec(
        val title: String,
        val subtitle: String,
        val bars: List<DailyActivityBar>,
    )

    private fun buildActivityBars(
        range: StatsTimeRange,
        nowCal: Calendar,
        todayKey: Int,
        currentHour: Int,
        allSessions: List<NormalizedSession>,
        periodSessions: List<NormalizedSession>,
    ): ActivityChartSpec = when (range) {
        StatsTimeRange.TODAY -> {
            val todaySessions = allSessions.filter { it.dayKey == todayKey }
            val currentBlock = currentHour / 4
            val bars = (0..5).map { blockIndex ->
                val startH = blockIndex * 4
                val endH = startH + 3
                val bucket = todaySessions.filter { it.hourOfDay in startH..endH }
                DailyActivityBar(
                    dayKey = blockIndex,
                    dayLabel = "${startH.toString().padStart(2, '0')}h",
                    moviesMs = bucket.filter { it.category == TelemetryCategory.MOVIES }.sumOf { it.durationMs },
                    seriesMs = bucket.filter { it.category == TelemetryCategory.SERIES }.sumOf { it.durationMs },
                    ovasMs = bucket.filter { it.category == TelemetryCategory.OVAS_SPECIALS }.sumOf { it.durationMs },
                    rangeHint = "${startH.toString().padStart(2, '0')}:00–${endH.toString().padStart(2, '0')}:59",
                    sessionsCount = bucket.size,
                    isHighlighted = blockIndex == currentBlock,
                )
            }
            ActivityChartSpec(
                title = "Ritmo de hoy",
                subtitle = "Bloques de 4 horas",
                bars = bars,
            )
        }

        StatsTimeRange.SEVEN_DAYS -> {
            val byDay = allSessions.groupBy { it.dayKey }
            val bars = (6 downTo 0).map { daysAgo ->
                val dayCal = startOfDayCalendar(nowCal).apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
                val key = dayKeyFromCalendar(dayCal)
                val bucket = byDay[key].orEmpty()
                DailyActivityBar(
                    dayKey = key,
                    dayLabel = if (daysAgo == 0) "Hoy" else shortDayLabel(dayCal),
                    moviesMs = bucket.filter { it.category == TelemetryCategory.MOVIES }.sumOf { it.durationMs },
                    seriesMs = bucket.filter { it.category == TelemetryCategory.SERIES }.sumOf { it.durationMs },
                    ovasMs = bucket.filter { it.category == TelemetryCategory.OVAS_SPECIALS }.sumOf { it.durationMs },
                    rangeHint = if (daysAgo == 0) "Hoy · ${formatDayMonth(dayCal)}" else "${fullDayLabel(dayCal)} ${formatDayMonth(dayCal)}",
                    sessionsCount = bucket.size,
                    isHighlighted = daysAgo == 0,
                )
            }
            ActivityChartSpec(
                title = "Actividad de 7 días",
                subtitle = "Toca una barra para ver el detalle",
                bars = bars,
            )
        }

        StatsTimeRange.THIRTY_DAYS -> {
            // 6 contiguous 5-day windows covering the exact last 30 calendar days
            val bars = (5 downTo 0).map { bucketOffset ->
                val endDaysAgo = bucketOffset * 5
                val startDaysAgo = endDaysAgo + 4
                val startCal = startOfDayCalendar(nowCal).apply { add(Calendar.DAY_OF_YEAR, -startDaysAgo) }
                val endCal = startOfDayCalendar(nowCal).apply { add(Calendar.DAY_OF_YEAR, -endDaysAgo) }
                val startKey = dayKeyFromCalendar(startCal)
                val endKey = dayKeyFromCalendar(endCal)
                val bucket = periodSessions.filter { it.dayKey in startKey..endKey }
                val shortRange = if (bucketOffset == 0) {
                    "Hoy"
                } else {
                    "${endCal.get(Calendar.DAY_OF_MONTH)} ${shortMonthLabel(endCal)}"
                }
                DailyActivityBar(
                    dayKey = endKey,
                    dayLabel = shortRange,
                    moviesMs = bucket.filter { it.category == TelemetryCategory.MOVIES }.sumOf { it.durationMs },
                    seriesMs = bucket.filter { it.category == TelemetryCategory.SERIES }.sumOf { it.durationMs },
                    ovasMs = bucket.filter { it.category == TelemetryCategory.OVAS_SPECIALS }.sumOf { it.durationMs },
                    rangeHint = "${formatDayMonth(startCal)} – ${formatDayMonth(endCal)}",
                    sessionsCount = bucket.size,
                    isHighlighted = bucketOffset == 0,
                )
            }
            ActivityChartSpec(
                title = "Tendencia de 30 días",
                subtitle = "Bloques de 5 días",
                bars = bars,
            )
        }

        StatsTimeRange.ALL -> {
            // Last 6 calendar months ending this month
            val currentMonthKey = nowCal.get(Calendar.YEAR) * 100 + (nowCal.get(Calendar.MONTH) + 1)
            val byMonth = allSessions.groupBy { it.dayKey / 100 }
            val bars = (5 downTo 0).map { monthsAgo ->
                val cal = startOfDayCalendar(nowCal).apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, -monthsAgo)
                }
                val monthKey = cal.get(Calendar.YEAR) * 100 + (cal.get(Calendar.MONTH) + 1)
                val bucket = byMonth[monthKey].orEmpty()
                DailyActivityBar(
                    dayKey = monthKey,
                    dayLabel = shortMonthLabel(cal).replaceFirstChar { it.uppercase() },
                    moviesMs = bucket.filter { it.category == TelemetryCategory.MOVIES }.sumOf { it.durationMs },
                    seriesMs = bucket.filter { it.category == TelemetryCategory.SERIES }.sumOf { it.durationMs },
                    ovasMs = bucket.filter { it.category == TelemetryCategory.OVAS_SPECIALS }.sumOf { it.durationMs },
                    rangeHint = formatMonthYear(cal),
                    sessionsCount = bucket.size,
                    isHighlighted = monthKey == currentMonthKey,
                )
            }
            ActivityChartSpec(
                title = "Evolución mensual",
                subtitle = "Últimos 6 meses",
                bars = bars,
            )
        }
    }

    private fun largestRemainderPercentages(values: List<Long>): List<Int> {
        val total = values.sum()
        if (total <= 0L || values.isEmpty()) return List(values.size) { 0 }
        val exact = values.map { (it.toDouble() / total.toDouble()) * 100.0 }
        val floored = exact.map { floor(it).toInt() }.toMutableList()
        var remainder = 100 - floored.sum()
        val indicesByFraction = exact.indices
            .filter { values[it] > 0L }
            .sortedByDescending { exact[it] - floor(exact[it]) }
        var idx = 0
        while (remainder > 0 && indicesByFraction.isNotEmpty()) {
            floored[indicesByFraction[idx % indicesByFraction.size]]++
            remainder--
            idx++
        }
        return floored
    }

    private fun computeStreaks(
        sessions: List<NormalizedSession>,
        todayEpochDay: Long,
    ): Pair<Int, Int> {
        val activeEpochDays = sessions
            .filter { it.durationMs > 0L && it.epochDay <= todayEpochDay }
            .map { it.epochDay }
            .toSet()
        if (activeEpochDays.isEmpty()) return 0 to 0

        var currentStreak = 0
        var checkDay = if (todayEpochDay in activeEpochDays) todayEpochDay else todayEpochDay - 1L
        while (checkDay in activeEpochDays) {
            currentStreak++
            checkDay--
        }

        val sortedEpochDays = activeEpochDays.sorted()
        var best = 1
        var run = 1
        for (i in 1 until sortedEpochDays.size) {
            if (sortedEpochDays[i] == sortedEpochDays[i - 1] + 1L) {
                run++
                if (run > best) best = run
            } else {
                run = 1
            }
        }
        return currentStreak to maxOf(best, currentStreak)
    }

    private fun startOfDayCalendar(source: Calendar): Calendar = (source.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    internal fun dayKeyToEpochDay(dayKey: Int): Long {
        val year = dayKey / 10000
        val month = ((dayKey / 100) % 100) - 1
        val day = dayKey % 100
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month, day, 0, 0, 0)
        }
        return cal.timeInMillis / 86_400_000L
    }

    private fun calendarFromEpochDay(epochDay: Long): Calendar =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * 86_400_000L
        }

    private fun dayKeyFromCalendar(cal: Calendar): Int {
        return cal.get(Calendar.YEAR) * 10000 +
            (cal.get(Calendar.MONTH) + 1) * 100 +
            cal.get(Calendar.DAY_OF_MONTH)
    }

    private fun shortDayLabel(cal: Calendar): String = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SUNDAY -> "Dom"
        Calendar.MONDAY -> "Lun"
        Calendar.TUESDAY -> "Mar"
        Calendar.WEDNESDAY -> "Mié"
        Calendar.THURSDAY -> "Jue"
        Calendar.FRIDAY -> "Vie"
        Calendar.SATURDAY -> "Sáb"
        else -> ""
    }

    private fun fullDayLabel(cal: Calendar): String = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SUNDAY -> "Domingo"
        Calendar.MONDAY -> "Lunes"
        Calendar.TUESDAY -> "Martes"
        Calendar.WEDNESDAY -> "Miércoles"
        Calendar.THURSDAY -> "Jueves"
        Calendar.FRIDAY -> "Viernes"
        Calendar.SATURDAY -> "Sábado"
        else -> ""
    }

    private fun shortMonthLabel(cal: Calendar): String = when (cal.get(Calendar.MONTH)) {
        Calendar.JANUARY -> "ene"
        Calendar.FEBRUARY -> "feb"
        Calendar.MARCH -> "mar"
        Calendar.APRIL -> "abr"
        Calendar.MAY -> "may"
        Calendar.JUNE -> "jun"
        Calendar.JULY -> "jul"
        Calendar.AUGUST -> "ago"
        Calendar.SEPTEMBER -> "sep"
        Calendar.OCTOBER -> "oct"
        Calendar.NOVEMBER -> "nov"
        Calendar.DECEMBER -> "dic"
        else -> ""
    }

    private fun formatDayMonth(cal: Calendar): String =
        "${cal.get(Calendar.DAY_OF_MONTH)} ${shortMonthLabel(cal)}"

    private fun formatMonthYear(cal: Calendar): String =
        "${shortMonthLabel(cal).replaceFirstChar { it.uppercase() }} ${cal.get(Calendar.YEAR)}"

    companion object {
        private const val MAX_SESSION_MS = 86_400_000L

        fun factory(repository: AnimeRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StatsViewModel(repository) as T
                }
            }
    }
}
