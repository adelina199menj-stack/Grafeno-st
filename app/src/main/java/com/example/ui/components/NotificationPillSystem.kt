package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.graphics.RectangleShape
import com.example.ui.theme.NotificationLayoutMode
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import com.example.domain.model.NotificationStylePreset
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.FrostedBackdropOverlay
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.LocalBackdropCapture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.min

enum class NotificationSeverity(val priority: Int) {
    SUCCESS(1),
    INFO(0),
    WARNING(2),
    ERROR(3),
}

enum class NotificationPauseReason {
    PRESS,
    EXPANDED,
    BACKGROUND,
    PIP,
}

data class AppNotification(
    val id: String = UUID.randomUUID().toString(),
    val message: String,
    val title: String? = null,
    val severity: NotificationSeverity = NotificationSeverity.INFO,
    val durationMs: Long = defaultDurationFor(severity),
    val dedupKey: String = "${severity.name}:$message",
    val createdAtMs: Long = System.currentTimeMillis(),
    val remainingMs: Long = durationMs,
    val repeatCount: Int = 1,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val styleOverride: NotificationStylePreset = NotificationStylePreset.THEME_DEFAULT,
    val allowInFullscreenPlayer: Boolean = false,
    val persistentOverride: Boolean = false,
    val isUpdateNotice: Boolean = false,
    val updateDetails: String? = null,
    internal val totalDurationMs: Long = durationMs,
    internal val sequence: Long = 0L,
) {
    val hasAction: Boolean get() = !actionLabel.isNullOrBlank() && onAction != null

    /** Persistent when explicitly marked by admin or when an ERROR offers an interactive action. */
    val isPersistent: Boolean get() = persistentOverride || (severity == NotificationSeverity.ERROR && hasAction)

    companion object {
        fun defaultDurationFor(severity: NotificationSeverity): Long = when (severity) {
            NotificationSeverity.SUCCESS -> 3_000L
            NotificationSeverity.INFO -> 3_000L
            NotificationSeverity.WARNING -> 4_200L
            NotificationSeverity.ERROR -> 5_000L
        }

        fun maxQueueAgeMsFor(severity: NotificationSeverity): Long? = when (severity) {
            NotificationSeverity.SUCCESS, NotificationSeverity.INFO -> 10_000L
            NotificationSeverity.WARNING -> 20_000L
            NotificationSeverity.ERROR -> null
        }
    }
}

class AppNotificationHub(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val timeSource: () -> Long = System::currentTimeMillis,
    private val tickIntervalMs: Long = DEFAULT_TICK_INTERVAL_MS,
) {
    private val stateLock = Any()
    private val pendingQueue = ArrayList<AppNotification>(MAX_QUEUE_SIZE)
    private val pauseReasons = LinkedHashSet<NotificationPauseReason>()

    private val _currentNotification = MutableStateFlow<AppNotification?>(null)
    val currentNotification: StateFlow<AppNotification?> = _currentNotification.asStateFlow()

    private val _queuedCount = MutableStateFlow(0)
    val queuedCount: StateFlow<Int> = _queuedCount.asStateFlow()

    private val _progress = MutableStateFlow(1f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _isInPipMode = MutableStateFlow(false)
    val isInPipMode: StateFlow<Boolean> = _isInPipMode.asStateFlow()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private var activeStartedAtMs: Long = 0L
    private var nextSequence: Long = 0L
    private var timerJob: Job? = null
    private var timeoutResolver: ((baseDurationMs: Long, hasControls: Boolean) -> Long)? = null

    fun setTimeoutResolver(resolver: ((baseDurationMs: Long, hasControls: Boolean) -> Long)?) {
        synchronized(stateLock) {
            timeoutResolver = resolver
        }
    }

    fun setPlaybackUiMode(isFullscreen: Boolean, isInPipMode: Boolean) {
        synchronized(stateLock) {
            _isFullscreen.value = isFullscreen
            _isInPipMode.value = isInPipMode
            setPausedLocked(NotificationPauseReason.PIP, isInPipMode)
            if (isFullscreen) {
                val now = timeSource()
                pruneExpiredQueueLocked(now)
                pendingQueue.removeAll { !it.allowInFullscreenPlayer && it.severity.isLowPriorityForFullscreen() }
                val active = _currentNotification.value
                if (active != null && !active.allowInFullscreenPlayer && active.severity.isLowPriorityForFullscreen()) {
                    dismissCurrentLocked(active.id)
                } else {
                    _queuedCount.value = pendingQueue.size
                }
            }
        }
    }

    suspend fun post(
        message: String,
        severity: NotificationSeverity = NotificationSeverity.INFO,
        title: String? = null,
        durationMs: Long = AppNotification.defaultDurationFor(severity),
        dedupKey: String? = null,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        styleOverride: NotificationStylePreset = NotificationStylePreset.THEME_DEFAULT,
        allowInFullscreenPlayer: Boolean = false,
        persistentOverride: Boolean = false,
        isUpdateNotice: Boolean = false,
        updateDetails: String? = null,
    ) {
        val cleanMessage = message.trim()
        if (cleanMessage.isEmpty()) return
        val clampedDuration = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        val cleanActionLabel = actionLabel?.trim()?.takeIf { it.isNotEmpty() && onAction != null }
        val resolvedAction = if (cleanActionLabel != null) onAction else null
        val cleanUpdateDetails = updateDetails?.trim()?.takeIf { it.isNotEmpty() }
        synchronized(stateLock) {
            if (_isFullscreen.value && !allowInFullscreenPlayer && severity.isLowPriorityForFullscreen()) {
                return
            }
            val now = timeSource()
            pruneExpiredQueueLocked(now)
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
            val resolvedKey = dedupKey?.trim()?.takeIf { it.isNotEmpty() } ?: "${severity.name}:$cleanMessage"
            val effectiveDuration = resolveEffectiveDurationLocked(
                clampedDuration,
                hasControls = cleanActionLabel != null,
            )

            val active = _currentNotification.value
            if (active != null && active.dedupKey == resolvedKey) {
                val isRepeat = active.message == cleanMessage &&
                    active.severity == severity &&
                    active.title == cleanTitle &&
                    active.actionLabel == cleanActionLabel
                val updated = active.copy(
                    message = cleanMessage,
                    title = cleanTitle,
                    severity = severity,
                    durationMs = clampedDuration,
                    totalDurationMs = effectiveDuration,
                    remainingMs = effectiveDuration,
                    repeatCount = if (isRepeat) active.repeatCount + 1 else 1,
                    actionLabel = cleanActionLabel,
                    onAction = resolvedAction,
                    styleOverride = styleOverride,
                    allowInFullscreenPlayer = allowInFullscreenPlayer,
                    persistentOverride = persistentOverride,
                    isUpdateNotice = isUpdateNotice,
                    updateDetails = cleanUpdateDetails,
                    createdAtMs = now,
                )
                activateLocked(updated, now)
                _queuedCount.value = pendingQueue.size
                return
            }

            val incoming = AppNotification(
                message = cleanMessage,
                title = cleanTitle,
                severity = severity,
                durationMs = clampedDuration,
                totalDurationMs = effectiveDuration,
                remainingMs = effectiveDuration,
                dedupKey = resolvedKey,
                createdAtMs = now,
                repeatCount = 1,
                actionLabel = cleanActionLabel,
                onAction = resolvedAction,
                styleOverride = styleOverride,
                allowInFullscreenPlayer = allowInFullscreenPlayer,
                persistentOverride = persistentOverride,
                isUpdateNotice = isUpdateNotice,
                updateDetails = cleanUpdateDetails,
                sequence = nextSequence++,
            )

            if (active == null) {
                activateLocked(incoming, now)
            } else if (
                incoming.severity == NotificationSeverity.ERROR &&
                active.severity.priority < NotificationSeverity.ERROR.priority
            ) {
                val pausedActive = snapshotActiveRemainingLocked(now)
                    .let { rem -> active.copy(remainingMs = rem.coerceAtLeast(MIN_REMAINING_ON_RESUME_MS)) }
                enqueueWithCapLocked(pausedActive, now)
                activateLocked(incoming, now)
            } else {
                enqueueWithCapLocked(incoming, now)
            }
            _queuedCount.value = pendingQueue.size
        }
    }

    suspend fun dismissCurrent(notificationId: String? = null) {
        synchronized(stateLock) {
            dismissCurrentLocked(notificationId)
        }
    }

    fun dismissByKey(key: String) {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return
        synchronized(stateLock) {
            val now = timeSource()
            pruneExpiredQueueLocked(now)
            pendingQueue.removeAll { it.dedupKey == cleanKey }
            val active = _currentNotification.value
            if (active != null && active.dedupKey == cleanKey) {
                dismissCurrentLocked(active.id)
            } else {
                _queuedCount.value = pendingQueue.size
            }
        }
    }

    suspend fun clearAll() {
        synchronized(stateLock) {
            cancelTimerLocked()
            pendingQueue.clear()
            activeStartedAtMs = 0L
            _currentNotification.value = null
            _queuedCount.value = 0
            _progress.value = 0f
        }
    }

    fun setPaused(reason: NotificationPauseReason, paused: Boolean) {
        synchronized(stateLock) {
            setPausedLocked(reason, paused)
        }
    }

    private fun setPausedLocked(reason: NotificationPauseReason, paused: Boolean) {
        val wasPaused = pauseReasons.isNotEmpty()
        val alreadyPresent = pauseReasons.contains(reason)
        if (paused == alreadyPresent) return
        val now = timeSource()
        val active = _currentNotification.value
        val remainingBeforeToggle = if (!wasPaused && paused && active != null && !active.isPersistent) {
            snapshotActiveRemainingLocked(now, currentlyPaused = false)
        } else {
            active?.remainingMs ?: 0L
        }
        if (paused) pauseReasons.add(reason) else pauseReasons.remove(reason)
        val nowPaused = pauseReasons.isNotEmpty()
        _isPaused.value = nowPaused
        if (active == null || active.isPersistent) return
        if (!wasPaused && nowPaused) {
            val updated = active.copy(remainingMs = remainingBeforeToggle)
            _currentNotification.value = updated
            _progress.value = progressRatioOf(updated)
            cancelTimerLocked()
        } else if (wasPaused && !nowPaused) {
            activeStartedAtMs = now
            scheduleTimerLocked(active.id)
        }
    }

    /** Internal snapshot for unit testing queue order and expiration. */
    internal fun pendingSnapshot(): List<AppNotification> = synchronized(stateLock) {
        pruneExpiredQueueLocked(timeSource())
        _queuedCount.value = pendingQueue.size
        pendingQueue.toList()
    }

    private fun NotificationSeverity.isLowPriorityForFullscreen(): Boolean =
        this == NotificationSeverity.SUCCESS || this == NotificationSeverity.INFO

    private fun dismissCurrentLocked(notificationId: String?) {
        val current = _currentNotification.value ?: return
        if (notificationId != null && current.id != notificationId) return
        val now = timeSource()
        pruneExpiredQueueLocked(now)
        cancelTimerLocked()
        val next = pollHighestPriorityLocked()
        if (next != null) {
            activateLocked(next, now)
        } else {
            activeStartedAtMs = 0L
            _currentNotification.value = null
            _progress.value = 0f
        }
        _queuedCount.value = pendingQueue.size
    }

    private fun activateLocked(item: AppNotification, now: Long) {
        _currentNotification.value = item
        activeStartedAtMs = now
        _progress.value = if (item.isPersistent) 1f else progressRatioOf(item)
        if (!item.isPersistent && pauseReasons.isEmpty()) {
            scheduleTimerLocked(item.id)
        } else {
            cancelTimerLocked()
        }
    }

    private fun scheduleTimerLocked(notificationId: String) {
        cancelTimerLocked()
        val active = _currentNotification.value ?: return
        if (active.id != notificationId || active.isPersistent) return
        if (active.remainingMs <= 0L) {
            dismissCurrentLocked(notificationId)
            return
        }
        timerJob = scope.launch {
            while (isActive) {
                val stepDelay = synchronized(stateLock) {
                    val now = timeSource()
                    pruneExpiredQueueLocked(now)
                    _queuedCount.value = pendingQueue.size
                    val current = _currentNotification.value
                    if (
                        current == null ||
                        current.id != notificationId ||
                        current.isPersistent ||
                        pauseReasons.isNotEmpty()
                    ) {
                        return@launch
                    }
                    val remaining = snapshotActiveRemainingLocked(now)
                    _progress.value = ratio(remaining, current.totalDurationMs)
                    if (remaining <= 0L) {
                        dismissCurrentLocked(notificationId)
                        return@launch
                    }
                    min(tickIntervalMs, remaining)
                }
                delay(stepDelay)
            }
        }
    }

    private fun cancelTimerLocked() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun pruneExpiredQueueLocked(now: Long) {
        pendingQueue.removeAll { item ->
            val maxAge = AppNotification.maxQueueAgeMsFor(item.severity) ?: return@removeAll false
            (now - item.createdAtMs) >= maxAge
        }
    }

    private fun snapshotActiveRemainingLocked(
        now: Long,
        currentlyPaused: Boolean = pauseReasons.isNotEmpty(),
    ): Long {
        val active = _currentNotification.value ?: return 0L
        if (active.isPersistent || currentlyPaused) return active.remainingMs.coerceAtLeast(0L)
        val elapsed = (now - activeStartedAtMs).coerceAtLeast(0L)
        return (active.remainingMs - elapsed).coerceAtLeast(0L)
    }

    private fun resolveEffectiveDurationLocked(baseDurationMs: Long, hasControls: Boolean): Long {
        val recommended = timeoutResolver?.invoke(baseDurationMs, hasControls) ?: baseDurationMs
        return recommended.coerceAtLeast(baseDurationMs)
    }

    private fun progressRatioOf(item: AppNotification): Float = ratio(item.remainingMs, item.totalDurationMs)

    private fun ratio(remainingMs: Long, totalMs: Long): Float {
        if (totalMs <= 0L) return 0f
        return (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    }

    private fun enqueueWithCapLocked(item: AppNotification, now: Long) {
        val existingIdx = pendingQueue.indexOfFirst { it.dedupKey == item.dedupKey }
        if (existingIdx >= 0) {
            val existing = pendingQueue[existingIdx]
            val isRepeat = existing.message == item.message &&
                existing.severity == item.severity &&
                existing.title == item.title &&
                existing.actionLabel == item.actionLabel
            pendingQueue[existingIdx] = if (isRepeat) {
                existing.copy(
                    durationMs = item.durationMs,
                    totalDurationMs = item.totalDurationMs,
                    remainingMs = item.remainingMs,
                    repeatCount = existing.repeatCount + 1,
                    actionLabel = item.actionLabel,
                    onAction = item.onAction,
                    createdAtMs = now,
                    sequence = item.sequence,
                )
            } else {
                item.copy(id = existing.id)
            }
            return
        }
        if (pendingQueue.size >= MAX_QUEUE_SIZE) {
            val victimIndex = findEvictionCandidateIndex()
            val victim = pendingQueue[victimIndex]
            val incomingLoses = item.severity.priority < victim.severity.priority ||
                (item.severity.priority == victim.severity.priority &&
                    compareAge(item, victim) < 0)
            if (incomingLoses) return
            pendingQueue.removeAt(victimIndex)
        }
        pendingQueue.add(item)
    }

    private fun findEvictionCandidateIndex(): Int {
        var bestIdx = 0
        var best = pendingQueue[0]
        for (i in 1 until pendingQueue.size) {
            val candidate = pendingQueue[i]
            val lowerPriority = candidate.severity.priority < best.severity.priority
            val samePriorityOlder = candidate.severity.priority == best.severity.priority &&
                compareAge(candidate, best) < 0
            if (lowerPriority || samePriorityOlder) {
                bestIdx = i
                best = candidate
            }
        }
        return bestIdx
    }

    private fun pollHighestPriorityLocked(): AppNotification? {
        if (pendingQueue.isEmpty()) return null
        var bestIdx = 0
        var best = pendingQueue[0]
        for (i in 1 until pendingQueue.size) {
            val candidate = pendingQueue[i]
            val higherPriority = candidate.severity.priority > best.severity.priority
            val samePriorityOlder = candidate.severity.priority == best.severity.priority &&
                compareAge(candidate, best) < 0
            if (higherPriority || samePriorityOlder) {
                bestIdx = i
                best = candidate
            }
        }
        return pendingQueue.removeAt(bestIdx)
    }

    private fun compareAge(a: AppNotification, b: AppNotification): Int {
        val ts = a.createdAtMs.compareTo(b.createdAtMs)
        return if (ts != 0) ts else a.sequence.compareTo(b.sequence)
    }

    companion object {
        const val MAX_QUEUE_SIZE = 4
        const val MIN_DURATION_MS = 1_800L
        const val MAX_DURATION_MS = 30_000L
        const val DEFAULT_TICK_INTERVAL_MS = 16L
        private const val MIN_REMAINING_ON_RESUME_MS = 500L
    }
}

fun resolveNotificationLayoutMode(
    preset: NotificationStylePreset,
    fallback: NotificationLayoutMode,
): NotificationLayoutMode = when (preset) {
    NotificationStylePreset.THEME_DEFAULT -> fallback
    NotificationStylePreset.TOP_ISLAND -> NotificationLayoutMode.TOP_ISLAND
    NotificationStylePreset.TOP_BANNER -> NotificationLayoutMode.TOP_BANNER
    NotificationStylePreset.BOTTOM_SNACKBAR -> NotificationLayoutMode.BOTTOM_SNACKBAR
    NotificationStylePreset.SIDE_PANEL -> NotificationLayoutMode.SIDE_PANEL
    NotificationStylePreset.TILTED_STICKER -> NotificationLayoutMode.TILTED_STICKER
}

@Composable
fun NotificationPillOverlay(
    hub: AppNotificationHub,
    modifier: Modifier = Modifier,
    bottomInsetPadding: Dp = 12.dp,
    applyBottomNavBarInsets: Boolean = true,
) {
    val tokens = LocalAppDesign.current
    val accessibilityManager = LocalAccessibilityManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activeNotification by hub.currentNotification.collectAsStateWithLifecycle()
    val queuedCount by hub.queuedCount.collectAsStateWithLifecycle()
    val isInPipMode by hub.isInPipMode.collectAsStateWithLifecycle()
    val progressState = hub.progress.collectAsStateWithLifecycle()

    DisposableEffect(hub, accessibilityManager) {
        hub.setTimeoutResolver { baseDurationMs, hasControls ->
            accessibilityManager?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = baseDurationMs,
                containsIcons = true,
                containsText = true,
                containsControls = hasControls,
            ) ?: baseDurationMs
        }
        onDispose { hub.setTimeoutResolver(null) }
    }

    DisposableEffect(hub, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    hub.setPaused(NotificationPauseReason.BACKGROUND, true)
                }
                Lifecycle.Event.ON_RESUME -> {
                    hub.setPaused(NotificationPauseReason.BACKGROUND, false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        val initiallyBackground = !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        hub.setPaused(NotificationPauseReason.BACKGROUND, initiallyBackground)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            hub.setPaused(NotificationPauseReason.BACKGROUND, false)
        }
    }

    // Keep the last non-null notification so AnimatedVisibility can finish its exit
    // animation instead of crossfading to an empty box.
    var lastNonNullNotification by remember { mutableStateOf<AppNotification?>(null) }
    if (activeNotification != null) {
        lastNonNullNotification = activeNotification
    }

    if (isInPipMode) {
        return
    }

    val displayNotification = activeNotification ?: lastNonNullNotification
    val mode = resolveNotificationLayoutMode(
        preset = displayNotification?.styleOverride ?: NotificationStylePreset.THEME_DEFAULT,
        fallback = tokens.layout.notificationMode,
    )
    val enterTransition = when {
        tokens.reducedMotion -> fadeIn(tween(tokens.motion.overlayDurationMs))
        mode == NotificationLayoutMode.BOTTOM_SNACKBAR -> slideInVertically(
            animationSpec = tween(tokens.motion.overlayDurationMs),
            initialOffsetY = { it },
        ) + fadeIn(tween(tokens.motion.overlayDurationMs))
        mode == NotificationLayoutMode.SIDE_PANEL -> slideInHorizontally(
            animationSpec = tween(tokens.motion.overlayDurationMs),
            initialOffsetX = { it },
        ) + fadeIn(tween(tokens.motion.overlayDurationMs))
        else -> slideInVertically(
            animationSpec = tween(tokens.motion.overlayDurationMs),
            initialOffsetY = { -it },
        ) + fadeIn(tween(tokens.motion.overlayDurationMs))
    }
    val exitTransition = when {
        tokens.reducedMotion -> fadeOut(tween(tokens.motion.overlayDurationMs))
        mode == NotificationLayoutMode.BOTTOM_SNACKBAR -> slideOutVertically(
            animationSpec = tween(tokens.motion.overlayDurationMs),
            targetOffsetY = { it },
        ) + fadeOut(tween(tokens.motion.overlayDurationMs))
        mode == NotificationLayoutMode.SIDE_PANEL -> slideOutHorizontally(
            animationSpec = tween(tokens.motion.overlayDurationMs),
            targetOffsetX = { it },
        ) + fadeOut(tween(tokens.motion.overlayDurationMs))
        else -> slideOutVertically(
            animationSpec = tween(tokens.motion.overlayDurationMs),
            targetOffsetY = { -it },
        ) + fadeOut(tween(tokens.motion.overlayDurationMs))
    }

    val containerModifier = when (mode) {
        NotificationLayoutMode.BOTTOM_SNACKBAR -> modifier
            .fillMaxWidth()
            .then(if (applyBottomNavBarInsets) Modifier.navigationBarsPadding() else Modifier)
            .padding(start = 16.dp, end = 16.dp, bottom = bottomInsetPadding)
        NotificationLayoutMode.TOP_BANNER -> modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(0.dp)
        NotificationLayoutMode.SIDE_PANEL -> modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 48.dp, end = 12.dp, top = 12.dp)
        else -> modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    }
    val contentAlignment = when (mode) {
        NotificationLayoutMode.BOTTOM_SNACKBAR -> Alignment.BottomCenter
        NotificationLayoutMode.SIDE_PANEL -> Alignment.TopEnd
        else -> Alignment.TopCenter
    }

    Box(
        modifier = containerModifier,
        contentAlignment = contentAlignment,
    ) {
        AnimatedVisibility(
            visible = activeNotification != null,
            enter = enterTransition,
            exit = exitTransition,
        ) {
            AnimatedContent(
                targetState = lastNonNullNotification,
                contentKey = { it?.id },
                transitionSpec = {
                    val contentTransform = if (tokens.reducedMotion) {
                        fadeIn(tween(110)).togetherWith(fadeOut(tween(90)))
                    } else if (mode == NotificationLayoutMode.SIDE_PANEL) {
                        (slideInHorizontally(initialOffsetX = { it / 2 }) + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally(targetOffsetX = { it / 2 }) + fadeOut(tween(140)))
                    } else if (mode == NotificationLayoutMode.BOTTOM_SNACKBAR) {
                        (slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(180)))
                            .togetherWith(slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(140)))
                    } else {
                        (slideInVertically(initialOffsetY = { -it / 2 }) + fadeIn(tween(180)))
                            .togetherWith(slideOutVertically(targetOffsetY = { -it / 2 }) + fadeOut(tween(140)))
                    }
                    contentTransform.using(SizeTransform(clip = false))
                },
                label = "notification_pill_content",
            ) { item ->
                if (item != null) {
                    NotificationPillCard(
                        notification = item,
                        queuedCount = queuedCount,
                        progressProvider = { progressState.value },
                        onSetPaused = hub::setPaused,
                        onDismiss = { hub.dismissCurrent(item.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationPillCard(
    notification: AppNotification,
    queuedCount: Int,
    progressProvider: () -> Float,
    onSetPaused: (NotificationPauseReason, Boolean) -> Unit,
    onDismiss: suspend () -> Unit,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val backdropCapture = LocalBackdropCapture.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 28.dp.toPx() }
    val flingVelocityPx = with(density) { 600.dp.toPx() }
    val offsetY = remember(notification.id) { Animatable(0f) }
    val cardOriginState = remember { mutableStateOf(Offset.Unspecified) }
    var isExpanded by remember(notification.id) { mutableStateOf(false) }

    val interactionSource = remember(notification.id) { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    LaunchedEffect(isPressed) {
        onSetPaused(NotificationPauseReason.PRESS, isPressed)
    }
    LaunchedEffect(isExpanded) {
        onSetPaused(NotificationPauseReason.EXPANDED, isExpanded)
    }
    DisposableEffect(notification.id) {
        onDispose {
            onSetPaused(NotificationPauseReason.PRESS, false)
            onSetPaused(NotificationPauseReason.EXPANDED, false)
        }
    }

    val (accentColor, icon, severityLabelRes) = when {
        notification.isUpdateNotice -> Triple(c.primaryAccent, Icons.Rounded.SystemUpdate, R.string.notification_severity_info)
        notification.severity == NotificationSeverity.SUCCESS -> Triple(c.badgeEmerald, Icons.Rounded.CheckCircle, R.string.notification_severity_success)
        notification.severity == NotificationSeverity.INFO -> Triple(c.accentText, Icons.Rounded.Info, R.string.notification_severity_info)
        notification.severity == NotificationSeverity.WARNING -> Triple(c.badgeAmber, Icons.Rounded.WarningAmber, R.string.notification_severity_warning)
        else -> Triple(c.errorRed, Icons.Rounded.ErrorOutline, R.string.notification_severity_error)
    }
    val severityLabel = stringResource(severityLabelRes)
    val stateDesc = stringResource(
        if (isExpanded) R.string.notification_state_expanded else R.string.notification_state_collapsed,
    )
    val expandActionLabel = stringResource(
        if (isExpanded) R.string.notification_action_collapse else R.string.notification_action_expand,
    )
    val closeDescription = stringResource(R.string.notification_close_description)
    val liveRegionMode = if (notification.severity == NotificationSeverity.ERROR) {
        LiveRegionMode.Assertive
    } else {
        LiveRegionMode.Polite
    }

    val notificationMode = resolveNotificationLayoutMode(
        preset = notification.styleOverride,
        fallback = tokens.layout.notificationMode,
    )
    val isGlass = tokens.style == AppVisualStyle.GLASSMORPHISM
    val isNeo = tokens.style == AppVisualStyle.NEOBRUTALISM
    val isM3 = tokens.style == AppVisualStyle.MATERIAL_3
    val isHolo = tokens.style == AppVisualStyle.HOLOGRAPHIC
    val isObsidian = tokens.style == AppVisualStyle.OBSIDIAN
    val pillShape = if (notificationMode == NotificationLayoutMode.TOP_BANNER) RectangleShape else tokens.shapes.notification
    val offsetX = remember(notification.id) { Animatable(0f) }

    val borderBrush = remember(tokens.style, tokens.isDark, accentColor, c.border, c.specularTop, c.specularBottom, c.secondaryAccent) {
        when (tokens.style) {
            AppVisualStyle.NEOBRUTALISM -> Brush.linearGradient(listOf(c.border, c.border))
            AppVisualStyle.GLASSMORPHISM -> Brush.linearGradient(
                listOf(
                    c.specularTop.copy(alpha = if (tokens.isDark) 0.65f else 0.96f),
                    accentColor.copy(alpha = 0.58f),
                ),
            )
            AppVisualStyle.MATERIAL_3 -> Brush.linearGradient(
                listOf(Color.Transparent, Color.Transparent),
            )
            AppVisualStyle.HOLOGRAPHIC -> com.example.ui.theme.buildIridescentBorderBrush(
                primary = accentColor,
                secondary = c.secondaryAccent,
                specular = c.specularTop,
                isDark = tokens.isDark,
                emphasized = true,
            )
            AppVisualStyle.OBSIDIAN -> com.example.ui.theme.buildMetallicBorderBrush(
                specular = c.specularTop,
                border = c.border,
                bottom = c.specularBottom,
                accent = accentColor,
                isDark = tokens.isDark,
                emphasized = true,
            )
        }
    }

    // M3 snackbar uses inverted high-contrast tonal colors for unmistakable identity
    val canUseOpticalBlur = isGlass &&
        tokens.elevation.useOpticalBlur &&
        !tokens.reducedMotion &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        backdropCapture?.layer != null
    val glassNoBlurAlpha = if (tokens.isDark) {
        tokens.lighting.noBlurSurfaceAlphaDark
    } else {
        tokens.lighting.noBlurSurfaceAlphaLight
    }
    val containerTint = when (tokens.style) {
        AppVisualStyle.GLASSMORPHISM -> c.surfaceElevated.copy(alpha = if (canUseOpticalBlur) 0.68f else glassNoBlurAlpha)
        AppVisualStyle.NEOBRUTALISM -> c.surface
        AppVisualStyle.MATERIAL_3 -> c.textPrimary
        AppVisualStyle.HOLOGRAPHIC -> c.surfaceContainerHigh.copy(alpha = if (tokens.isDark) 0.95f else 0.97f)
        AppVisualStyle.OBSIDIAN -> c.surfaceContainerHigh
    }
    val primaryTextColor = if (isM3) c.bgBottom else c.textPrimary
    val secondaryIconColor = if (isM3) c.bgBottom.copy(alpha = 0.80f) else c.textSecondary
    val resolvedAccentOnSurface = if (isM3) {
        com.example.ui.theme.DesignContrast.ensureReadableAccentOn(accentColor, containerTint)
    } else {
        accentColor
    }

    val neoShadowX = tokens.elevation.hardShadowOffsetX
    val neoShadowY = tokens.elevation.hardShadowOffsetY
    val shadowMod = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> Modifier
            .padding(end = neoShadowX, bottom = neoShadowY)
            .drawBehind {
                val outline = pillShape.createOutline(size, layoutDirection, this)
                translate(left = neoShadowX.toPx(), top = neoShadowY.toPx()) {
                    drawOutline(outline = outline, color = c.shadowColor)
                }
            }
        AppVisualStyle.GLASSMORPHISM -> Modifier.shadow(
            elevation = 14.dp,
            shape = pillShape,
            ambientColor = c.shadowColor,
            spotColor = c.shadowColor,
            clip = false,
        )
        AppVisualStyle.MATERIAL_3 -> Modifier.shadow(
            elevation = 6.dp,
            shape = pillShape,
            ambientColor = c.shadowColor,
            spotColor = c.shadowColor,
            clip = false,
        )
        AppVisualStyle.HOLOGRAPHIC -> Modifier.shadow(
            elevation = 12.dp,
            shape = pillShape,
            ambientColor = accentColor.copy(alpha = 0.30f),
            spotColor = c.secondaryAccent.copy(alpha = 0.24f),
            clip = false,
        )
        AppVisualStyle.OBSIDIAN -> Modifier
    }

    val maxCardWidth = when (notificationMode) {
        NotificationLayoutMode.SIDE_PANEL -> 360.dp
        NotificationLayoutMode.TOP_BANNER -> 1200.dp
        else -> 520.dp
    }
    val tiltDeg = when {
        tokens.reducedMotion -> 0f
        notification.styleOverride == NotificationStylePreset.TILTED_STICKER -> -1.6f
        notification.styleOverride != NotificationStylePreset.THEME_DEFAULT -> 0f
        else -> tokens.layout.notificationTiltDegrees
    }

    val dragGestureMod = if (notificationMode == NotificationLayoutMode.SIDE_PANEL) {
        Modifier.pointerInput(notification.id, tokens.reducedMotion) {
            val velocityTracker = VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = {
                    velocityTracker.resetTracking()
                    onSetPaused(NotificationPauseReason.PRESS, true)
                },
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val next = offsetX.value + if (dragAmount < 0f && offsetX.value <= 0f) dragAmount * 0.15f else dragAmount
                    scope.launch { offsetX.snapTo(next.coerceAtLeast(-dismissThresholdPx * 0.5f)) }
                },
                onDragCancel = {
                    onSetPaused(NotificationPauseReason.PRESS, false)
                    scope.launch { if (tokens.reducedMotion) offsetX.snapTo(0f) else offsetX.animateTo(0f, spring()) }
                },
                onDragEnd = {
                    val vx = velocityTracker.calculateVelocity().x
                    onSetPaused(NotificationPauseReason.PRESS, false)
                    if (offsetX.value >= dismissThresholdPx || vx >= flingVelocityPx) {
                        scope.launch { onDismiss() }
                    } else {
                        scope.launch { if (tokens.reducedMotion) offsetX.snapTo(0f) else offsetX.animateTo(0f, spring()) }
                    }
                },
            )
        }
    } else {
        val isBottomSnackbar = notificationMode == NotificationLayoutMode.BOTTOM_SNACKBAR
        Modifier.pointerInput(notification.id, tokens.reducedMotion, isBottomSnackbar) {
            val velocityTracker = VelocityTracker()
            detectVerticalDragGestures(
                onDragStart = {
                    velocityTracker.resetTracking()
                    onSetPaused(NotificationPauseReason.PRESS, true)
                },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val signedDrag = if (isBottomSnackbar) -dragAmount else dragAmount
                    val signedVal = if (isBottomSnackbar) -offsetY.value else offsetY.value
                    val next = signedVal + if (signedDrag > 0f && signedVal >= 0f) signedDrag * 0.15f else signedDrag
                    val clamped = next.coerceAtMost(dismissThresholdPx * 0.5f)
                    scope.launch { offsetY.snapTo(if (isBottomSnackbar) -clamped else clamped) }
                },
                onDragCancel = {
                    onSetPaused(NotificationPauseReason.PRESS, false)
                    scope.launch {
                        if (tokens.reducedMotion) {
                            offsetY.snapTo(0f)
                        } else {
                            offsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                        }
                    }
                },
                onDragEnd = {
                    val vy = velocityTracker.calculateVelocity().y
                    onSetPaused(NotificationPauseReason.PRESS, false)
                    val shouldDismiss = if (isBottomSnackbar) {
                        offsetY.value >= dismissThresholdPx || vy >= flingVelocityPx
                    } else {
                        offsetY.value <= -dismissThresholdPx || vy <= -flingVelocityPx
                    }
                    if (shouldDismiss) {
                        scope.launch { onDismiss() }
                    } else {
                        scope.launch {
                            if (tokens.reducedMotion) {
                                offsetY.snapTo(0f)
                            } else {
                                offsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                            }
                        }
                    }
                },
            )
        }
    }

    Box(
        modifier = Modifier
            .widthIn(max = maxCardWidth)
            .fillMaxWidth()
            .graphicsLayer {
                translationX = offsetX.value
                translationY = offsetY.value
                rotationZ = tiltDeg
            }
            .then(shadowMod)
            .onGloballyPositioned { coords ->
                if (isGlass) {
                    val pos = coords.positionInWindow()
                    if (cardOriginState.value != pos) cardOriginState.value = pos
                }
            }
            .clip(pillShape)
            .semantics {
                liveRegion = liveRegionMode
                stateDescription = stateDesc
            }
            .then(dragGestureMod)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = expandActionLabel,
                role = Role.Button,
                onClick = { isExpanded = !isExpanded },
            )
            .testTag("floating_notification_pill"),
    ) {
        if (isGlass) {
            FrostedBackdropOverlay(
                backdropLayer = backdropCapture?.layer,
                rootOriginInWindow = backdropCapture?.rootOriginProvider ?: { Offset.Unspecified },
                targetOriginInWindow = {
                    val base = cardOriginState.value
                    if (base == Offset.Unspecified) base else Offset(base.x + offsetX.value, base.y + offsetY.value)
                },
                tintColor = containerTint,
                borderBrush = borderBrush,
                borderWidth = 1.dp,
                shape = pillShape,
                extraOverlay = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (tokens.isDark) 0.14f else 0.42f),
                        Color.Transparent,
                    ),
                ),
            )
        } else if (isHolo) {
            val holoSheen = com.example.ui.theme.rememberHolographicSheenBrush(subtle = false)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(containerTint, pillShape)
                    .background(holoSheen, pillShape)
                    .border(tokens.elevation.borderWidth, borderBrush, pillShape),
            )
        } else if (isObsidian) {
            val obsidianSheen = com.example.ui.theme.rememberObsidianSurfaceSheenBrush(elevated = true)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(containerTint, pillShape)
                    .background(obsidianSheen, pillShape)
                    .drawBehind {
                        val linePx = 2.dp.toPx()
                        drawLine(
                            color = accentColor,
                            start = Offset(0f, size.height - linePx * 0.5f),
                            end = Offset(size.width, size.height - linePx * 0.5f),
                            strokeWidth = linePx,
                        )
                    },
            )
        } else {
            Surface(
                modifier = Modifier.matchParentSize(),
                shape = pillShape,
                color = containerTint,
                border = if (isM3) null else BorderStroke(tokens.elevation.borderWidth, borderBrush),
                content = {},
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = if (isNeo || isHolo || isObsidian) tokens.shapes.badge else CircleShape,
                    color = accentColor.copy(alpha = if (isNeo) 0.22f else if (isObsidian) 0.14f else 0.16f),
                    border = BorderStroke(
                        width = if (isNeo) 2.dp else 1.dp,
                        color = if (isNeo) c.border else accentColor.copy(alpha = if (isHolo) 0.65f else if (isObsidian) 0.48f else 0.38f),
                    ),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = severityLabel,
                        tint = resolvedAccentOnSurface,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(18.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    if (!notification.title.isNullOrBlank()) {
                        Text(
                            text = notification.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = resolvedAccentOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = notification.message,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isNeo) FontWeight.Bold else FontWeight.Medium,
                        color = primaryTextColor,
                        maxLines = if (isExpanded) 8 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!notification.updateDetails.isNullOrBlank()) {
                        Text(
                            text = notification.updateDetails,
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryIconColor,
                            maxLines = if (isExpanded) 6 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (notification.repeatCount > 1) {
                    val repeatDesc = stringResource(R.string.notification_repeat_description, notification.repeatCount)
                    NotificationCountBadge(
                        text = stringResource(R.string.notification_repeat_badge, notification.repeatCount),
                        description = repeatDesc,
                        accentColor = resolvedAccentOnSurface,
                        isNeo = isNeo,
                    )
                }

                if (queuedCount > 0) {
                    val queuedDesc = stringResource(R.string.notification_queued_description, queuedCount)
                    NotificationCountBadge(
                        text = stringResource(R.string.notification_queued_badge, queuedCount),
                        description = queuedDesc,
                        accentColor = secondaryIconColor,
                        isNeo = isNeo,
                    )
                }

                IconButton(
                    onClick = { scope.launch { onDismiss() } },
                    modifier = Modifier.testTag("dismiss_notification_pill"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = closeDescription,
                        tint = secondaryIconColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (notification.hasAction) {
                val actionLabel = notification.actionLabel.orEmpty()
                val actionCallback = notification.onAction
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp, end = 12.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = {
                            actionCallback?.invoke()
                            scope.launch { onDismiss() }
                        },
                        shape = tokens.shapes.button,
                        color = resolvedAccentOnSurface.copy(alpha = if (isNeo) 0.24f else 0.16f),
                        border = BorderStroke(
                            width = if (isNeo) 2.dp else 1.dp,
                            color = if (isNeo) c.border else resolvedAccentOnSurface.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("notification_pill_action"),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isNeo) c.textPrimary else resolvedAccentOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (!tokens.reducedMotion && !notification.isPersistent) {
                val barHeight = if (isNeo) 4.dp else 2.5.dp
                val barBrush = remember(isHolo, accentColor, c.secondaryAccent) {
                    if (isHolo) {
                        Brush.horizontalGradient(listOf(accentColor, c.secondaryAccent))
                    } else {
                        Brush.horizontalGradient(listOf(accentColor, accentColor))
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .background(c.dividerSubtle.copy(alpha = if (isNeo) 0.25f else 0.4f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(barHeight)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                scaleX = progressProvider().coerceIn(0f, 1f)
                            }
                            .background(barBrush),
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationCountBadge(
    text: String,
    description: String,
    accentColor: Color,
    isNeo: Boolean,
) {
    val tokens = LocalAppDesign.current
    Surface(
        shape = tokens.shapes.badge,
        color = accentColor.copy(alpha = if (isNeo) 0.20f else 0.14f),
        border = BorderStroke(
            width = if (isNeo) 1.5.dp else 1.dp,
            color = if (isNeo) tokens.colors.border else accentColor.copy(alpha = 0.40f),
        ),
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isNeo) tokens.colors.textPrimary else accentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
