package com.example.ui.screens.player

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppDesign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val HOLD_TO_UNLOCK_DURATION_MS = 1_200

@Composable
internal fun rememberReducedMotion(): Boolean =
    com.example.core.device.rememberPrefersReducedMotion()

/**
 * Hold-to-unlock pill requiring a continuous 1.2s single-finger press with an animated
 * circular progress ring and staged haptic feedback to prevent accidental unlocks.
 */
@Composable
internal fun HoldToUnlockPill(
    isReducedMotion: Boolean,
    onHoldingChanged: (Boolean) -> Unit,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val accent = design.colors.primaryAccent
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val progressAnim = remember { Animatable(0f) }
    var isHolding by remember { mutableStateOf(false) }

    val currentOnHoldingChanged by rememberUpdatedState(onHoldingChanged)
    val currentOnUnlocked by rememberUpdatedState(onUnlocked)

    Surface(
        shape = design.shapes.pill,
        color = Color(0xE0111216),
        border = BorderStroke(
            width = 1.dp,
            color = if (isHolding) accent.copy(alpha = 0.85f) else Color(0x55FFFFFF),
        ),
        shadowElevation = 8.dp,
        modifier = modifier
            .semantics {
                contentDescription = "Mantén pulsado 1.2 segundos para desbloquear la pantalla"
            }
            .pointerInput(Unit) {
                val maxSlop = viewConfiguration.touchSlop * 2.5f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val startPos = down.position

                    isHolding = true
                    currentOnHoldingChanged(true)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                    var triggeredMidHaptic = false
                    var completed = false

                    val holdJob = scope.launch {
                        progressAnim.stop()
                        val remaining = (1f - progressAnim.value).coerceIn(0f, 1f)
                        val duration = (HOLD_TO_UNLOCK_DURATION_MS * remaining).roundToInt().coerceAtLeast(1)
                        try {
                            progressAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = duration, easing = LinearEasing),
                            ) {
                                if (!triggeredMidHaptic && value >= 0.5f) {
                                    triggeredMidHaptic = true
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            completed = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnUnlocked()
                        } catch (_: CancellationException) {
                            // Released or cancelled before 1.2s completed.
                        }
                    }

                    try {
                        while (!completed) {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.filter { it.pressed }
                            // Reject accidental multi-touch or pointer lift
                            if (activePointers.size != 1 || activePointers.first().id != pointerId) {
                                break
                            }
                            val move = activePointers.first()
                            val movedFar = (move.position - startPos).getDistance() > maxSlop
                            if (movedFar) {
                                break
                            }
                            move.consume()
                        }
                    } finally {
                        if (!completed) {
                            holdJob.cancel()
                            scope.launch {
                                if (isReducedMotion) {
                                    progressAnim.snapTo(0f)
                                } else {
                                    progressAnim.animateTo(0f, animationSpec = tween(160))
                                }
                            }
                        } else {
                            scope.launch { progressAnim.snapTo(0f) }
                        }
                        isHolding = false
                        currentOnHoldingChanged(false)
                    }
                }
            }
            .testTag("player_unlock_button"),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(34.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 2.8.dp.toPx()
                    val inset = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    drawArc(
                        color = Color(0x40FFFFFF),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                    val sweep = (progressAnim.value * 360f).coerceIn(0f, 360f)
                    if (sweep > 0f) {
                        drawArc(
                            color = accent,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        )
                    }
                }
                Icon(
                    imageVector = if (progressAnim.value > 0.92f) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (isHolding) accent else Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column {
                Text(
                    text = if (isHolding) "Desbloqueando…" else "Pantalla bloqueada",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Mantén pulsado para desbloquear",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color(0xCCFFFFFF),
                )
            }
        }
    }
}

/**
 * Frosted-glass capsule indicator with a wide gradient-filled track, specular edge highlight,
 * meniscus sheen, and subtle spring bounce on reaching min/max bounds.
 */
@Composable
internal fun SideGestureIndicatorPill(
    kind: SideGestureKind,
    value: Float,
    boundaryBounceNonce: Int = 0,
    isReducedMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val accentTop = design.colors.primaryAccent
    val accentBottom = design.colors.secondaryAccent
    val clamped = value.coerceIn(0f, 1f)
    val scaleAnim = remember { Animatable(1f) }

    LaunchedEffect(boundaryBounceNonce, isReducedMotion) {
        if (boundaryBounceNonce > 0 && !isReducedMotion) {
            scaleAnim.snapTo(1f)
            scaleAnim.animateTo(
                targetValue = 1.07f,
                animationSpec = tween(durationMillis = 80, easing = FastOutSlowInEasing),
            )
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
    }

    val icon = when (kind) {
        SideGestureKind.BRIGHTNESS -> when {
            clamped < 0.34f -> Icons.Rounded.BrightnessLow
            clamped < 0.72f -> Icons.Rounded.BrightnessMedium
            else -> Icons.Rounded.BrightnessHigh
        }
        SideGestureKind.VOLUME -> when {
            clamped <= 0.01f -> Icons.AutoMirrored.Rounded.VolumeOff
            clamped < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
            else -> Icons.AutoMirrored.Rounded.VolumeUp
        }
        SideGestureKind.NONE -> Icons.Rounded.BrightnessMedium
    }

    val capsuleShape = RoundedCornerShape(28.dp)
    val specularBorder = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.44f),
            Color.White.copy(alpha = 0.14f),
            Color.White.copy(alpha = 0.26f),
        ),
    )

    Surface(
        shape = capsuleShape,
        color = Color(0xB8111319),
        border = BorderStroke(1.dp, specularBorder),
        shadowElevation = 12.dp,
        modifier = modifier
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            }
            .testTag("player_side_gesture_indicator"),
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.12f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.18f),
                        ),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier
                    .width(56.dp)
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (kind == SideGestureKind.BRIGHTNESS) "Brillo" else "Volumen",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Canvas(
                    modifier = Modifier
                        .width(18.dp)
                        .height(94.dp),
                ) {
                    val corner = CornerRadius(size.width / 2f, size.width / 2f)
                    val trackPath = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                rect = Rect(Offset.Zero, size),
                                cornerRadius = corner,
                            ),
                        )
                    }

                    // Soft recessed glass trough
                    drawPath(path = trackPath, color = Color.White.copy(alpha = 0.14f))

                    val fillH = (size.height * clamped).coerceIn(0f, size.height)
                    if (fillH > 0f) {
                        clipPath(trackPath) {
                            val topY = size.height - fillH
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(accentTop, accentBottom),
                                    startY = topY,
                                    endY = size.height,
                                ),
                                topLeft = Offset(0f, topY),
                                size = Size(size.width, fillH),
                            )
                            // Luminous horizontal sheen at the liquid meniscus
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.55f),
                                        Color.Transparent,
                                    ),
                                    startY = topY,
                                    endY = topY + 6.dp.toPx(),
                                ),
                                topLeft = Offset(0f, topY),
                                size = Size(size.width, 6.dp.toPx()),
                            )
                        }
                    }

                    // Hairline inner rim
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                        style = Stroke(width = 0.8.dp.toPx()),
                    )
                }
                Text(
                    text = "${(clamped * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                    ),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Lateral arc overlay for double-tap seek showing a clipped radial ripple at the touch origin,
 * 3 staggered directional chevrons, and a popping accumulated seconds counter.
 * Never obscures the center of the anime.
 */
@Composable
internal fun DoubleTapSeekRippleOverlay(
    isForward: Boolean,
    accumulatedSeconds: Int,
    tapOrigin: Offset,
    pulseNonce: Int,
    isReducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAppDesign.current.colors.primaryAccent
    val rippleProgress = remember { Animatable(0f) }
    val waveProgress = remember { Animatable(0f) }
    val textScale = remember { Animatable(1f) }

    LaunchedEffect(pulseNonce, isReducedMotion) {
        if (pulseNonce <= 0) return@LaunchedEffect
        if (isReducedMotion) {
            rippleProgress.snapTo(1f)
            waveProgress.snapTo(0.5f)
            textScale.snapTo(1f)
            return@LaunchedEffect
        }
        launch {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            )
        }
        launch {
            waveProgress.snapTo(0f)
            waveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = LinearEasing),
            )
        }
        launch {
            textScale.snapTo(0.88f)
            textScale.animateTo(
                targetValue = 1.12f,
                animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
            )
            textScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.42f)
            .testTag(if (isForward) "player_double_tap_forward" else "player_double_tap_rewind"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val arcPath = Path().apply {
                val ovalRect = if (isForward) {
                    Rect(left = w * 0.08f, top = -h * 0.25f, right = w * 1.92f, bottom = h * 1.25f)
                } else {
                    Rect(left = -w * 0.92f, top = -h * 0.25f, right = w * 0.92f, bottom = h * 1.25f)
                }
                addOval(ovalRect)
            }

            clipPath(arcPath) {
                // Soft curved veil framing the tapped side
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = if (isForward) {
                            listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.34f))
                        } else {
                            listOf(Color.Black.copy(alpha = 0.34f), Color.Black.copy(alpha = 0.08f))
                        },
                    ),
                )
                // Expanding radial ripple anchored near the user's finger
                val r = rippleProgress.value
                val localX = if (tapOrigin == Offset.Zero) {
                    w * 0.5f
                } else {
                    tapOrigin.x.coerceIn(0f, w)
                }
                val localY = if (tapOrigin == Offset.Zero) {
                    h * 0.5f
                } else {
                    tapOrigin.y.coerceIn(0f, h)
                }
                val maxRadius = (w.coerceAtLeast(h) * 0.95f)
                drawCircle(
                    color = accent.copy(alpha = (1f - r) * 0.26f),
                    radius = maxRadius * (0.18f + r * 0.82f),
                    center = Offset(localX, localY),
                )
                drawCircle(
                    color = Color.White.copy(alpha = (1f - r) * 0.20f),
                    radius = maxRadius * (0.12f + r * 0.58f),
                    center = Offset(localX, localY),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy((-8).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val chevronIcon = if (isForward) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft
                for (i in 0..2) {
                    // Cascade order matches seek momentum
                    val orderedIdx = if (isForward) i else (2 - i)
                    val wavePos = waveProgress.value * 1.45f
                    val dist = kotlin.math.abs(wavePos - (orderedIdx * 0.32f + 0.16f))
                    val alpha = if (isReducedMotion) {
                        0.85f
                    } else {
                        (1f - (dist / 0.42f)).coerceIn(0.24f, 1f)
                    }
                    Icon(
                        imageVector = chevronIcon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = alpha),
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Text(
                text = if (accumulatedSeconds > 0) "+${accumulatedSeconds}s" else "${accumulatedSeconds}s",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                ),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.graphicsLayer {
                    scaleX = textScale.value
                    scaleY = textScale.value
                },
            )
        }
    }
}

/**
 * Frosted-glass timestamp pill floating above the seekbar thumb while scrubbing.
 * Displays the exact target time, a subtle relative delta (`+01:24` / `-00:35`),
 * and an edge-aware downward pointer aimed at the active thumb position.
 */
@Composable
internal fun SeekTimeIndicatorPill(
    positionMs: Long,
    deltaMs: Long,
    pointerShiftPx: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAppDesign.current.colors.primaryAccent
    val timestampText = formatHudDuration(positionMs)
    val showDelta = abs(deltaMs) >= 1_000L
    val deltaText = if (showDelta) {
        val sign = if (deltaMs > 0L) "+" else "-"
        "$sign${formatHudDuration(abs(deltaMs))}"
    } else {
        null
    }

    val specularBorder = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.42f),
            Color.White.copy(alpha = 0.14f),
            accent.copy(alpha = 0.36f),
        ),
    )

    Column(
        modifier = modifier.testTag("player_seek_time_indicator"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xDF101218),
            border = BorderStroke(1.dp, specularBorder),
            shadowElevation = 10.dp,
        ) {
            Row(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.10f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.14f),
                            ),
                        ),
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = timestampText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                    ),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
                if (deltaText != null) {
                    Text(
                        text = deltaText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                        ),
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        // Subtle downward caret tracking the thumb even when the pill clamps to screen edges
        Canvas(
            modifier = Modifier
                .size(width = 12.dp, height = 6.dp)
                .graphicsLayer { translationX = pointerShiftPx },
        ) {
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width / 2f, size.height)
                close()
            }
            drawPath(path = path, color = Color(0xDF101218))
            drawPath(
                path = path,
                color = accent.copy(alpha = 0.32f),
                style = Stroke(width = 0.9.dp.toPx()),
            )
        }
    }
}
