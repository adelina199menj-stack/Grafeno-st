package com.example.ui.screens.player

import kotlin.math.abs

enum class SideGestureKind {
    NONE,
    BRIGHTNESS,
    VOLUME,
}

data class SideGestureConfig(
    val edgeExclusionPx: Float = 0f,
    val topDeadZonePx: Float = 0f,
    val bottomDeadZonePx: Float = 0f,
    val centerNeutralFraction: Float = 0.16f,
    val touchSlopPx: Float = 16f,
    val verticalDominanceRatio: Float = 1.35f,
    val fullSwipeHeightFraction: Float = 0.65f,
)

/**
 * Pure policy for deciding when a touch drag over the video viewport qualifies
 * as an intentional vertical brightness (left) or volume (right) gesture.
 */
object SideGesturePolicy {

    fun evaluateGestureStart(
        startX: Float,
        startY: Float,
        containerWidth: Float,
        containerHeight: Float,
        totalDx: Float,
        totalDy: Float,
        config: SideGestureConfig,
    ): SideGestureKind {
        if (containerWidth <= 0f || containerHeight <= 0f) return SideGestureKind.NONE

        val absDx = abs(totalDx)
        val absDy = abs(totalDy)
        if (absDy < config.touchSlopPx) return SideGestureKind.NONE
        if (absDy <= absDx * config.verticalDominanceRatio) return SideGestureKind.NONE

        // Respect system edge-back zone, top status bar zone, and bottom seekbar zone
        if (startX < config.edgeExclusionPx || startX > containerWidth - config.edgeExclusionPx) {
            return SideGestureKind.NONE
        }
        if (startY < config.topDeadZonePx || startY > containerHeight - config.bottomDeadZonePx) {
            return SideGestureKind.NONE
        }

        val halfWidth = containerWidth * 0.5f
        val halfNeutral = (containerWidth * config.centerNeutralFraction.coerceIn(0f, 0.5f)) * 0.5f
        return when {
            startX < halfWidth - halfNeutral -> SideGestureKind.BRIGHTNESS
            startX > halfWidth + halfNeutral -> SideGestureKind.VOLUME
            else -> SideGestureKind.NONE
        }
    }

    fun computeUpdatedValue(
        initialValue: Float,
        totalDeltaY: Float,
        containerHeight: Float,
        minValue: Float = 0f,
        maxValue: Float = 1f,
        fullSwipeHeightFraction: Float = 0.65f,
    ): Float {
        if (containerHeight <= 0f) return initialValue.coerceIn(minValue, maxValue)
        val travelDistance = (containerHeight * fullSwipeHeightFraction.coerceIn(0.25f, 1f)).coerceAtLeast(1f)
        // Dragging up gives negative deltaY -> increase value.
        val normalizedDelta = -totalDeltaY / travelDistance
        val range = (maxValue - minValue).coerceAtLeast(0f)
        return (initialValue + normalizedDelta * range).coerceIn(minValue, maxValue)
    }
}
