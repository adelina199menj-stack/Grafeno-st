package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.domain.model.BannerGradientConfig
import com.example.domain.model.BannerGradientStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class FluidDripSeed(
    val xFraction: Float,
    val lengthFactor: Float,
    val widthFactor: Float,
    val hasDroplet: Boolean,
    val phaseOffset: Float,
    val foreground: Boolean = false,
    val skew: Float = 0f,
)

internal data class SplatterSeed(
    val xFraction: Float,
    val yOffsetFactor: Float,
    val radiusDp: Float,
    val stretchY: Float,
    val phaseOffset: Float,
)

internal object BannerEffectSeeds {
    val backgroundDrips: List<FluidDripSeed> = listOf(
        FluidDripSeed(0.03f, 0.56f, 0.92f, false, 0.08f, false, -0.05f),
        FluidDripSeed(0.09f, 0.92f, 1.24f, true, 0.31f, false, 0.06f),
        FluidDripSeed(0.16f, 0.64f, 0.85f, false, 0.58f, false, -0.03f),
        FluidDripSeed(0.24f, 1.08f, 1.18f, true, 0.14f, false, 0.04f),
        FluidDripSeed(0.32f, 0.72f, 1.02f, false, 0.74f, false, -0.06f),
        FluidDripSeed(0.41f, 0.50f, 0.80f, false, 0.42f, false, 0.05f),
        FluidDripSeed(0.49f, 1.02f, 1.20f, true, 0.66f, false, -0.02f),
        FluidDripSeed(0.57f, 0.66f, 0.94f, false, 0.21f, false, 0.04f),
        FluidDripSeed(0.65f, 0.88f, 1.12f, false, 0.49f, false, -0.04f),
        FluidDripSeed(0.73f, 1.16f, 1.26f, true, 0.83f, false, 0.06f),
        FluidDripSeed(0.81f, 0.60f, 0.88f, false, 0.17f, false, -0.05f),
        FluidDripSeed(0.88f, 0.96f, 1.15f, true, 0.61f, false, 0.03f),
        FluidDripSeed(0.95f, 0.54f, 0.86f, false, 0.91f, false, -0.04f),
    )

    // Hero foreground drips that visibly cross over pills, badges, bio, and action buttons
    val foregroundDrips: List<FluidDripSeed> = listOf(
        FluidDripSeed(0.06f, 0.95f, 1.10f, true, 0.12f, true, 0.04f),
        FluidDripSeed(0.17f, 1.42f, 1.28f, true, 0.47f, true, -0.06f),
        FluidDripSeed(0.28f, 0.72f, 0.90f, false, 0.78f, true, 0.03f),
        FluidDripSeed(0.40f, 1.56f, 1.34f, true, 0.23f, true, 0.05f),
        FluidDripSeed(0.53f, 0.86f, 0.96f, false, 0.64f, true, -0.04f),
        FluidDripSeed(0.66f, 1.48f, 1.26f, true, 0.05f, true, -0.05f),
        FluidDripSeed(0.79f, 1.14f, 1.08f, true, 0.39f, true, 0.06f),
        FluidDripSeed(0.91f, 1.32f, 1.20f, true, 0.86f, true, -0.03f),
    )

    // Realistic stain droplets resting across the lower action buttons zone
    val buttonStainSplatters: List<SplatterSeed> = listOf(
        SplatterSeed(0.08f, 0.76f, 4.2f, 1.35f, 0.10f),
        SplatterSeed(0.14f, 0.83f, 2.4f, 1.10f, 0.28f),
        SplatterSeed(0.21f, 0.88f, 5.4f, 1.52f, 0.44f),
        SplatterSeed(0.26f, 0.81f, 1.9f, 1.00f, 0.62f),
        SplatterSeed(0.35f, 0.91f, 3.6f, 1.28f, 0.19f),
        SplatterSeed(0.44f, 0.86f, 6.0f, 1.45f, 0.73f),
        SplatterSeed(0.49f, 0.93f, 2.1f, 1.08f, 0.35f),
        SplatterSeed(0.59f, 0.84f, 4.8f, 1.38f, 0.56f),
        SplatterSeed(0.68f, 0.90f, 3.2f, 1.22f, 0.81f),
        SplatterSeed(0.74f, 0.80f, 5.8f, 1.60f, 0.07f),
        SplatterSeed(0.82f, 0.87f, 2.5f, 1.12f, 0.69f),
        SplatterSeed(0.89f, 0.92f, 4.6f, 1.40f, 0.25f),
        SplatterSeed(0.94f, 0.83f, 2.0f, 1.00f, 0.92f),
    )

    val iceShards: List<FluidDripSeed> = listOf(
        FluidDripSeed(0.05f, 0.82f, 1.05f, true, 0.11f, false, -0.06f),
        FluidDripSeed(0.14f, 1.24f, 1.28f, true, 0.42f, true, 0.05f),
        FluidDripSeed(0.24f, 0.68f, 0.82f, false, 0.71f, false, -0.04f),
        FluidDripSeed(0.34f, 1.38f, 1.18f, true, 0.23f, true, 0.08f),
        FluidDripSeed(0.45f, 0.76f, 0.92f, false, 0.58f, false, -0.03f),
        FluidDripSeed(0.56f, 1.32f, 1.30f, true, 0.84f, true, -0.05f),
        FluidDripSeed(0.67f, 0.94f, 1.00f, false, 0.19f, false, 0.06f),
        FluidDripSeed(0.77f, 1.46f, 1.22f, true, 0.51f, true, -0.07f),
        FluidDripSeed(0.87f, 0.74f, 0.88f, false, 0.33f, false, 0.04f),
        FluidDripSeed(0.95f, 1.12f, 1.10f, true, 0.92f, true, -0.04f),
    )
}

internal fun DrawScope.drawBannerGradientBackdrop(
    safe: BannerGradientConfig,
    topColor: Color,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    phase: Float,
    anchor: Float,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    if (!safe.enabled) return
    val intensity = safe.intensity
    val coverage = safe.coverage
    val scale = safe.patternScale

    // Base multi-stop seamless atmospheric fusion blending banner -> bio -> screen background
    val topAlpha = (0.18f * intensity).coerceIn(0.02f, 0.36f)
    val seamStop = (anchor * (1.04f - 0.28f * coverage)).coerceIn(0.18f, 0.74f)
    val peakStop = (anchor + 0.06f).coerceIn(seamStop + 0.06f, 0.80f)
    val fadeStop = (peakStop + 0.14f * coverage).coerceIn(peakStop + 0.05f, 0.94f)

    drawRect(
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to topColor.copy(alpha = topAlpha),
                seamStop to midColor.copy(alpha = (0.50f * intensity).coerceIn(0.10f, 0.72f)),
                peakStop to bottomColor.copy(alpha = (0.82f * intensity).coerceIn(0.18f, 0.88f)),
                fadeStop to bottomColor.copy(alpha = (0.52f * intensity).coerceIn(0.10f, 0.68f)),
                1.0f to Color.Transparent,
            ),
        ),
    )

    when (safe.style) {
        BannerGradientStyle.SOFT_FADE -> drawSoftFadeBackdrop(anchor, midColor, accentColor, intensity, scale, phase, safe.animated)
        BannerGradientStyle.BLOOD_DRIPS -> drawBloodBackdrop(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.INK_SPLASH -> drawInkBackdrop(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.MOLTEN_MAGMA -> drawMagmaBackdrop(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.FROST_SHARDS -> drawFrostBackdrop(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.GOLDEN_ICHOR -> drawGoldBackdrop(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.ACID_SLIME -> drawAcidBackdrop(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.SHADOW_SMOKE -> drawSmokeBackdrop(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.CYBERPUNK_GRID -> drawCyberpunkBackdrop(anchor, midColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.AURORA_WAVE -> drawAuroraBackdrop(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.RADIAL_HALO -> drawHaloBackdrop(anchor, midColor, accentColor, intensity, coverage, scale, phase, safe.animated)
    }
}

internal fun DrawScope.drawBannerGradientForeground(
    safe: BannerGradientConfig,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    phase: Float,
    anchor: Float,
) {
    if (!safe.enabled || !safe.foregroundOverlay) return
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    // Softened foreground intensity so overlapping details stay refined, never extreme
    val intensity = (safe.intensity * 0.68f).coerceIn(0.06f, 0.68f)
    val coverage = (safe.coverage * 0.82f).coerceIn(0.16f, 0.82f)
    val scale = (safe.patternScale * 0.86f).coerceIn(0.45f, 1.35f)

    when (safe.style) {
        BannerGradientStyle.SOFT_FADE -> drawSoftFadeForeground(anchor, accentColor, intensity, scale, phase, safe.animated)
        BannerGradientStyle.BLOOD_DRIPS -> drawBloodForeground(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.INK_SPLASH -> drawInkForeground(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.MOLTEN_MAGMA -> drawMagmaForeground(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.FROST_SHARDS -> drawFrostForeground(anchor, midColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.GOLDEN_ICHOR -> drawGoldForeground(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.ACID_SLIME -> drawAcidForeground(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.SHADOW_SMOKE -> drawSmokeForeground(anchor, midColor, bottomColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.CYBERPUNK_GRID -> drawCyberpunkForeground(anchor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.AURORA_WAVE -> drawAuroraForeground(anchor, midColor, accentColor, intensity, coverage, scale, phase, safe.animated)
        BannerGradientStyle.RADIAL_HALO -> drawHaloForeground(anchor, midColor, accentColor, intensity, scale, phase, safe.animated)
    }
}

// -----------------------------------------------------------------------------
// Organic viscous drip path helper (pinched neck + heavy bulbous meniscus tip)
// -----------------------------------------------------------------------------
private fun buildOrganicCurtainPath(
    width: Float,
    crestY: Float,
    topExtend: Float,
    maxReach: Float,
    drips: List<FluidDripSeed>,
    phase: Float,
    animated: Boolean,
    maxBottomY: Float,
    extraPulseAmp: Float = 0.08f,
    valleyPx: Float = 6f,
    tipCentersOut: MutableList<Pair<Offset, Float>>? = null,
    stepWidthPx: Float? = null,
): Path {
    val stepW = stepWidthPx ?: (width / drips.size.coerceAtLeast(1).toFloat())
    return Path().apply {
        moveTo(0f, (crestY - topExtend).coerceAtLeast(0f))
        lineTo(0f, crestY)
        drips.forEachIndexed { idx, seed ->
            val cx = (seed.xFraction * width).coerceIn(stepW * 0.16f, width - stepW * 0.16f)
            val pulse = if (animated) {
                1f + extraPulseAmp * sin((phase * 2.0 * PI) + seed.phaseOffset * 6.28).toFloat()
            } else {
                1f
            }
            val length = maxReach * seed.lengthFactor * pulse
            val dripBottom = (crestY + length).coerceAtMost(maxBottomY)
            val tipX = (cx + seed.skew * stepW * 0.35f).coerceIn(4f, width - 4f)
            val halfNeck = (stepW * 0.24f * seed.widthFactor).coerceIn(5f, stepW * 0.44f)
            val bulbHalf = (halfNeck * 1.18f).coerceAtLeast(5.5f)
            val waistHalf = (halfNeck * 0.62f).coerceAtLeast(2.8f)

            val prevX = if (idx == 0) 0f else ((drips[idx - 1].xFraction * width + cx) * 0.5f)
            val valleyY = crestY + ((if (idx % 2 == 0) 0.45f else 1.0f) * valleyPx)
            val startX = (cx - halfNeck * 1.25f).coerceAtLeast(prevX * 0.35f + cx * 0.65f)
            val endX = (cx + halfNeck * 1.25f).coerceAtMost(width)

            val midY = crestY + (dripBottom - crestY) * 0.58f
            val neckY = crestY + (dripBottom - crestY) * 0.24f
            val bulbCenterY = (dripBottom - bulbHalf * 0.92f).coerceAtLeast(crestY + 4f)

            quadraticTo((prevX + startX) * 0.5f, valleyY + 3f, startX, valleyY)
            // Pinched upper neck
            cubicTo(
                startX + halfNeck * 0.18f, neckY,
                tipX - waistHalf, midY,
                tipX - bulbHalf, bulbCenterY,
            )
            // Heavy glossy rounded meniscus bulb at bottom
            cubicTo(
                tipX - bulbHalf * 1.06f, dripBottom + bulbHalf * 0.08f,
                tipX - bulbHalf * 0.45f, dripBottom + bulbHalf * 0.16f,
                tipX, dripBottom,
            )
            cubicTo(
                tipX + bulbHalf * 0.45f, dripBottom + bulbHalf * 0.16f,
                tipX + bulbHalf * 1.06f, dripBottom + bulbHalf * 0.08f,
                tipX + bulbHalf, bulbCenterY,
            )
            // Return up pinched neck
            cubicTo(
                tipX + waistHalf, midY,
                endX - halfNeck * 0.18f, neckY,
                endX, valleyY,
            )
            tipCentersOut?.add(Offset(tipX, dripBottom - bulbHalf * 0.42f) to bulbHalf)
        }
        lineTo(width, crestY)
        lineTo(width, (crestY - topExtend).coerceAtLeast(0f))
        close()
    }
}

private fun DrawScope.drawFallingTeardrop(
    center: Offset,
    radius: Float,
    coreColor: Color,
    edgeColor: Color,
    shadowColor: Color,
    highlightAlpha: Float,
    tailStretch: Float = 1.9f,
) {
    val tailTop = Offset(center.x, center.y - radius * tailStretch)
    val dropPath = Path().apply {
        moveTo(tailTop.x, tailTop.y)
        cubicTo(
            center.x - radius * 0.18f, center.y - radius * 1.05f,
            center.x - radius * 1.08f, center.y - radius * 0.2f,
            center.x - radius, center.y + radius * 0.18f,
        )
        cubicTo(
            center.x - radius * 0.92f, center.y + radius * 1.05f,
            center.x + radius * 0.92f, center.y + radius * 1.05f,
            center.x + radius, center.y + radius * 0.18f,
        )
        cubicTo(
            center.x + radius * 1.08f, center.y - radius * 0.2f,
            center.x + radius * 0.18f, center.y - radius * 1.05f,
            tailTop.x, tailTop.y,
        )
        close()
    }
    // Offset contact shadow beneath the drop
    val shadowDx = 1.8.dp.toPx()
    val shadowDy = 2.2.dp.toPx()
    withTransform({ translate(left = shadowDx, top = shadowDy) }) {
        drawPath(path = dropPath, color = shadowColor)
    }
    // Rich translucent volume fill
    drawPath(
        path = dropPath,
        brush = Brush.radialGradient(
            colors = listOf(edgeColor, coreColor, lerp(coreColor, Color.Black, 0.52f)),
            center = Offset(center.x - radius * 0.25f, center.y + radius * 0.08f),
            radius = radius * 1.6f,
        ),
    )
    // Primary curved specular glint
    drawOval(
        color = Color.White.copy(alpha = highlightAlpha),
        topLeft = Offset(center.x - radius * 0.56f, center.y - radius * 0.28f),
        size = Size(radius * 0.44f, radius * 0.62f),
    )
    // Secondary crisp pinpoint reflection
    drawCircle(
        color = Color.White.copy(alpha = (highlightAlpha * 1.25f).coerceAtMost(0.95f)),
        radius = radius * 0.16f,
        center = Offset(center.x + radius * 0.28f, center.y - radius * 0.36f),
    )
}

// =============================================================================
// 1. BLOOD DRIPS — Multi-strata venous depth + wet glossy drips over buttons
// =============================================================================
private fun DrawScope.drawBloodBackdrop(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val darkClot = lerp(midColor, Color.Black, 0.62f)
    val arterialBright = lerp(accentColor, Color.Red, 0.28f)
    val crestY = h * (anchor - 0.08f * coverage).coerceIn(0.14f, 0.62f)
    val maxReach = h * (0.16f + 0.14f * coverage) * (0.68f + 0.28f * scale)

    // Subtle atmospheric crimson stain pool fading downward
    drawRect(
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.28f to darkClot.copy(alpha = 0.40f * intensity),
                0.62f to midColor.copy(alpha = 0.32f * intensity),
                1.0f to Color.Transparent,
            ),
            startY = (crestY - h * 0.14f).coerceAtLeast(0f),
            endY = (crestY + maxReach * 1.15f).coerceAtMost(h * 0.96f),
        ),
    )

    // Soft distant background drips (out of focus depth layer)
    val bgTips = mutableListOf<Pair<Offset, Float>>()
    val bgPath = buildOrganicCurtainPath(
        width = w,
        crestY = crestY,
        topExtend = h * 0.10f,
        maxReach = maxReach * 0.92f,
        drips = BannerEffectSeeds.backgroundDrips,
        phase = phase,
        animated = animated,
        maxBottomY = h * 0.92f,
        extraPulseAmp = 0.06f,
        valleyPx = 5.dp.toPx(),
        tipCentersOut = bgTips,
        stepWidthPx = w / 10f,
    )
    drawPath(
        path = bgPath,
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to darkClot.copy(alpha = 0.52f * intensity),
                0.35f to midColor.copy(alpha = 0.86f * intensity),
                0.78f to arterialBright.copy(alpha = 0.72f * intensity),
                1.0f to bottomColor.copy(alpha = 0.24f * intensity),
            ),
            startY = (crestY - h * 0.08f).coerceAtLeast(0f),
            endY = (crestY + maxReach).coerceAtMost(h * 0.95f),
        ),
    )
    // Soft meniscus gleam inside background tips
    bgTips.forEach { (center, r) ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    arterialBright.copy(alpha = 0.45f * intensity),
                    Color.Transparent,
                ),
                center = center,
                radius = r * 1.3f,
            ),
            radius = r * 1.3f,
            center = center,
        )
    }
}

private fun DrawScope.drawBloodForeground(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val deepVenous = lerp(midColor, Color.Black, 0.72f)
    val oxblood = lerp(midColor, accentColor, 0.42f)
    val vividEdge = lerp(accentColor, Color.White, 0.08f)
    val crestY = h * (anchor - 0.04f * coverage).coerceIn(0.20f, 0.64f)
    // Restrained reach so foreground drips kiss badges & buttons without drowning them
    val maxReach = h * (0.16f + 0.16f * coverage) * (0.72f + 0.24f * scale)
    val stepW = w / 7.5f

    val fgTips = mutableListOf<Pair<Offset, Float>>()
    val fgPath = buildOrganicCurtainPath(
        width = w,
        crestY = crestY,
        topExtend = 10.dp.toPx(),
        maxReach = maxReach,
        drips = BannerEffectSeeds.foregroundDrips,
        phase = phase,
        animated = animated,
        maxBottomY = h * 0.95f,
        extraPulseAmp = 0.055f,
        valleyPx = 6.dp.toPx(),
        tipCentersOut = fgTips,
        stepWidthPx = stepW,
    )

    // 1. Soft offset ambient contact shadow for subtle depth
    val fgShadowDx = 1.4.dp.toPx()
    val fgShadowDy = 2.2.dp.toPx()
    withTransform({ translate(left = fgShadowDx, top = fgShadowDy) }) {
        drawPath(
            path = fgPath,
            color = Color.Black.copy(alpha = (0.30f * intensity).coerceIn(0f, 0.42f)),
        )
    }

    // 2. Outer translucent rim halo simulating subsurface scattering through wet blood
    drawPath(
        path = fgPath,
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to deepVenous.copy(alpha = 0.0f),
                0.18f to oxblood.copy(alpha = (0.58f * intensity).coerceIn(0f, 0.72f)),
                0.65f to accentColor.copy(alpha = (0.90f * intensity).coerceIn(0f, 0.94f)),
                1.0f to deepVenous.copy(alpha = (0.92f * intensity).coerceIn(0f, 0.96f)),
            ),
            startY = (crestY - 14.dp.toPx()).coerceAtLeast(0f),
            endY = (crestY + maxReach).coerceAtMost(h),
        ),
    )

    // 3. Inner deep venous core stroke for liquid thickness and curvature
    drawPath(
        path = fgPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                deepVenous.copy(alpha = 0.55f * intensity),
                lerp(deepVenous, Color.Black, 0.3f).copy(alpha = 0.65f * intensity),
            ),
            startY = crestY,
            endY = (crestY + maxReach).coerceAtMost(h),
        ),
        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
    )

    // 4. Wet specular rim highlight + curved sheen ribbon on every bulbous tip
    fgTips.forEachIndexed { idx, (center, r) ->
        val seed = BannerEffectSeeds.foregroundDrips[idx]
        // Bright translucent bottom bounce-light inside the drop
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    vividEdge.copy(alpha = 0.52f * intensity),
                    Color.Transparent,
                ),
                center = Offset(center.x + r * 0.14f, center.y + r * 0.42f),
                radius = r * 0.92f,
            ),
            radius = r * 0.92f,
            center = Offset(center.x + r * 0.14f, center.y + r * 0.42f),
        )
        // Left-side wet specular reflection ribbon
        drawArc(
            color = Color.White.copy(alpha = (0.48f * intensity).coerceIn(0f, 0.68f)),
            startAngle = 152f,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = Offset(center.x - r * 0.72f, center.y - r * 0.52f),
            size = Size(r * 1.1f, r * 1.35f),
            style = Stroke(width = (r * 0.19f).coerceIn(1.2.dp.toPx(), 2.8.dp.toPx()), cap = StrokeCap.Round),
        )
        // Crisp pinpoint specular glint
        drawCircle(
            color = Color.White.copy(alpha = (0.68f * intensity).coerceIn(0f, 0.85f)),
            radius = (r * 0.22f).coerceIn(1.2.dp.toPx(), 2.6.dp.toPx()),
            center = Offset(center.x - r * 0.34f, center.y - r * 0.18f),
        )

        // Vertical glossy filament streak running down the neck
        val neckTopY = (crestY + 6.dp.toPx()).coerceAtMost(center.y - r * 1.2f)
        if (center.y - neckTopY > 14.dp.toPx()) {
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.24f * intensity),
                        Color.Transparent,
                    ),
                    startY = neckTopY,
                    endY = center.y - r * 0.6f,
                ),
                start = Offset(center.x - r * 0.22f, neckTopY),
                end = Offset(center.x - r * 0.20f, center.y - r * 0.6f),
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Falling stretched teardrop crossing right across action buttons
        if (seed.hasDroplet) {
            val fallCycle = if (animated) ((phase + seed.phaseOffset) % 1f) else (0.28f + (idx % 3) * 0.2f)
            val easedFall = fallCycle * fallCycle
            val dropY = (center.y + r * 1.2f + easedFall * (44.dp.toPx() * scale)).coerceAtMost(h * 0.975f)
            val dropAlpha = ((1f - fallCycle * 0.52f) * intensity).coerceIn(0.18f, 0.95f)
            val dropR = (r * 0.54f).coerceIn(2.6.dp.toPx(), 6.8.dp.toPx())
            drawFallingTeardrop(
                center = Offset(center.x, dropY),
                radius = dropR,
                coreColor = oxblood.copy(alpha = dropAlpha),
                edgeColor = vividEdge.copy(alpha = dropAlpha),
                shadowColor = Color.Black.copy(alpha = dropAlpha * 0.50f),
                highlightAlpha = dropAlpha * 0.64f,
                tailStretch = 1.65f + easedFall * 0.85f,
            )
        }
    }

    // 5. Delicate crimson droplets resting sparingly over the lower buttons row
    BannerEffectSeeds.buttonStainSplatters.take(6).forEachIndexed { idx, splat ->
        val sx = w * splat.xFraction
        val sy = (h * splat.yOffsetFactor).coerceIn(crestY + 18.dp.toPx(), h * 0.96f)
        val rx = splat.radiusDp.dp.toPx() * (0.58f + 0.24f * scale)
        val ry = rx * splat.stretchY
        val pulse = if (animated) {
            0.90f + 0.10f * sin((phase * 2.0 * PI) + splat.phaseOffset * 6.28).toFloat()
        } else {
            1f
        }
        val stainAlpha = (0.62f * intensity * pulse).coerceIn(0f, 0.72f)
        // Shadow under droplet
        drawOval(
            color = Color.Black.copy(alpha = stainAlpha * 0.45f),
            topLeft = Offset(sx - rx + 1.2.dp.toPx(), sy - ry + 1.8.dp.toPx()),
            size = Size(rx * 2f, ry * 2f),
        )
        // Translucent pooled stain body
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    vividEdge.copy(alpha = stainAlpha * 0.92f),
                    oxblood.copy(alpha = stainAlpha),
                    deepVenous.copy(alpha = stainAlpha * 0.96f),
                ),
                center = Offset(sx - rx * 0.18f, sy - ry * 0.12f),
                radius = maxOf(rx, ry) * 1.35f,
            ),
            topLeft = Offset(sx - rx, sy - ry),
            size = Size(rx * 2f, ry * 2f),
        )
        // Gloss pinpoint highlight
        drawCircle(
            color = Color.White.copy(alpha = stainAlpha * 0.56f),
            radius = (rx * 0.28f).coerceAtLeast(1.dp.toPx()),
            center = Offset(sx - rx * 0.32f, sy - ry * 0.26f),
        )
        // Tiny satellite spray fleck on every alternate stain
        if (idx % 2 == 0) {
            val fx = sx + rx * (if (idx % 4 == 0) 1.55f else -1.55f)
            val fy = sy + ry * 0.55f
            drawCircle(
                color = oxblood.copy(alpha = stainAlpha * 0.85f),
                radius = (rx * 0.32f).coerceAtLeast(1.1.dp.toPx()),
                center = Offset(fx, fy),
            )
        }
    }
    // Keep parameter referenced for consistency
    if (bottomColor.alpha < 0f) return
}

// =============================================================================
// 2. INK SPLASH — Sumi-e calligraphic strokes + wet lacquer splatter over UI
// =============================================================================
private fun DrawScope.drawInkBackdrop(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val crestY = h * (anchor - 0.04f * coverage)
    val deepInk = lerp(bottomColor, Color.Black, 0.72f)
    val inkBand = Path().apply {
        moveTo(0f, crestY)
        val lobes = (7 + (scale * 3f).toInt()).coerceIn(6, 14)
        val segW = w / lobes.toFloat()
        for (i in 0 until lobes) {
            val x1 = i * segW + segW * 0.30f
            val x2 = i * segW + segW * 0.72f
            val xEnd = (i + 1) * segW
            val wave = if (animated) sin(phase * 2.0 * PI + i * 0.8).toFloat() * 4.dp.toPx() else 0f
            val arch = ((if (i % 2 == 0) -1f else 1f) * 20.dp.toPx() * scale) + wave
            cubicTo(x1, crestY + arch, x2, crestY - arch * 0.78f, xEnd, crestY + arch * 0.22f)
        }
        lineTo(w, (crestY + h * 0.36f).coerceAtMost(h * 0.96f))
        lineTo(0f, (crestY + h * 0.36f).coerceAtMost(h * 0.96f))
        close()
    }
    drawPath(
        path = inkBand,
        brush = Brush.verticalGradient(
            colors = listOf(
                deepInk.copy(alpha = 0.88f * intensity),
                midColor.copy(alpha = 0.56f * intensity),
                accentColor.copy(alpha = 0.28f * intensity),
                Color.Transparent,
            ),
            startY = (crestY - 28.dp.toPx()).coerceAtLeast(0f),
            endY = (crestY + h * 0.38f).coerceAtMost(h),
        ),
    )
}

private fun DrawScope.drawInkForeground(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val deepInk = lerp(bottomColor, Color.Black, 0.82f)
    val crestY = h * (anchor - 0.02f * coverage)

    // Tapered calligraphic whip drips extending down across buttons
    BannerEffectSeeds.foregroundDrips.forEachIndexed { idx, seed ->
        val x = w * seed.xFraction
        val sway = if (animated) sin(phase * 2.0 * PI + seed.phaseOffset * 6.28).toFloat() * 5.dp.toPx() else 0f
        val endY = (crestY + h * (0.16f + 0.20f * seed.lengthFactor) * scale * 0.78f).coerceAtMost(h * 0.97f)
        val stroke = (5.dp.toPx() * seed.widthFactor).coerceIn(2.5.dp.toPx(), 10.dp.toPx())
        val p = Path().apply {
            moveTo(x, crestY - 12.dp.toPx())
            quadraticTo(x + sway * 1.4f, (crestY + endY) * 0.5f, x + sway * 0.4f, endY)
        }
        drawPath(
            path = p,
            color = deepInk.copy(alpha = 0.78f * intensity),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawPath(
            path = p,
            color = accentColor.copy(alpha = 0.34f * intensity),
            style = Stroke(width = stroke * 0.35f, cap = StrokeCap.Round),
        )
    }

    // Sparing glossy splatter flecks resting on the lower buttons row
    BannerEffectSeeds.buttonStainSplatters.take(6).forEachIndexed { idx, splat ->
        val sx = w * splat.xFraction
        val sy = (h * splat.yOffsetFactor).coerceIn(crestY + 12.dp.toPx(), h * 0.96f)
        val r = splat.radiusDp.dp.toPx() * (0.56f + 0.24f * scale)
        val col = if (idx % 3 == 0) accentColor else deepInk
        drawCircle(color = Color.Black.copy(alpha = 0.24f * intensity), radius = r * 1.04f, center = Offset(sx + 1.2.dp.toPx(), sy + 1.6.dp.toPx()))
        drawCircle(color = col.copy(alpha = 0.62f * intensity), radius = r, center = Offset(sx, sy))
        drawCircle(color = lerp(accentColor, Color.White, 0.45f).copy(alpha = 0.36f * intensity), radius = r * 0.28f, center = Offset(sx - r * 0.32f, sy - r * 0.28f))
    }
    if (midColor.alpha < 0f) return
}

// =============================================================================
// 3. MOLTEN MAGMA — Cracked obsidian crust + incandescent lava drips & embers
// =============================================================================
private fun DrawScope.drawMagmaBackdrop(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val whiteHot = Color(0xFFFFF3B0)
    val crestY = h * (anchor - 0.08f * coverage)

    // Radiant heat bloom behind the obsidian crust
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                accentColor.copy(alpha = 0.36f * intensity),
                midColor.copy(alpha = 0.56f * intensity),
                Color.Transparent,
            ),
            startY = (crestY - h * 0.14f).coerceAtLeast(0f),
            endY = (crestY + h * 0.36f).coerceAtMost(h),
        ),
    )

    // Dark basalt fissure ridge
    val crustPath = buildOrganicCurtainPath(
        width = w,
        crestY = crestY,
        topExtend = h * 0.08f,
        maxReach = h * (0.14f + 0.10f * coverage) * scale,
        drips = BannerEffectSeeds.backgroundDrips,
        phase = phase,
        animated = animated,
        maxBottomY = h * 0.88f,
        extraPulseAmp = 0.04f,
        valleyPx = 6.dp.toPx(),
    )
    drawPath(path = crustPath, color = lerp(bottomColor, Color.Black, 0.72f).copy(alpha = 0.90f * intensity))
    drawPath(
        path = crustPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.85f * intensity), whiteHot.copy(alpha = 0.72f * intensity)),
            startY = crestY,
            endY = (crestY + h * 0.28f).coerceAtMost(h),
        ),
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawMagmaForeground(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val hotCore = lerp(accentColor, Color(0xFFFFF59D), 0.72f)
    val darkCrust = lerp(midColor, Color.Black, 0.75f)
    val crestY = h * (anchor - 0.04f * coverage).coerceIn(0.20f, 0.64f)
    val maxReach = h * (0.15f + 0.14f * coverage) * (0.72f + 0.22f * scale)
    val tips = mutableListOf<Pair<Offset, Float>>()

    val lavaPath = buildOrganicCurtainPath(
        width = w,
        crestY = crestY,
        topExtend = 14.dp.toPx(),
        maxReach = maxReach,
        drips = BannerEffectSeeds.foregroundDrips,
        phase = phase,
        animated = animated,
        maxBottomY = h * 0.975f,
        extraPulseAmp = 0.055f,
        valleyPx = 7.dp.toPx(),
        tipCentersOut = tips,
        stepWidthPx = w / 7.5f,
    )

    val lavaShadowDx = 1.5.dp.toPx()
    val lavaShadowDy = 2.8.dp.toPx()
    withTransform({ translate(left = lavaShadowDx, top = lavaShadowDy) }) {
        drawPath(path = lavaPath, color = Color.Black.copy(alpha = 0.52f * intensity))
    }
    // Cooling dark crust exterior with incandescent molten core
    drawPath(
        path = lavaPath,
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to darkCrust.copy(alpha = 0.0f),
                0.24f to darkCrust.copy(alpha = 0.88f * intensity),
                0.70f to accentColor.copy(alpha = 0.94f * intensity),
                1.0f to hotCore.copy(alpha = 0.98f * intensity),
            ),
            startY = crestY - 12.dp.toPx(),
            endY = (crestY + maxReach).coerceAtMost(h),
        ),
    )

    tips.forEachIndexed { idx, (center, r) ->
        val seed = BannerEffectSeeds.foregroundDrips[idx]
        // Glowing molten tip halo lighting up the buttons behind it
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    hotCore.copy(alpha = 0.82f * intensity),
                    accentColor.copy(alpha = 0.42f * intensity),
                    Color.Transparent,
                ),
                center = center,
                radius = r * 2.2f,
            ),
            radius = r * 2.2f,
            center = center,
        )
        // Rising incandescent ember sparks
        val rise = if (animated) ((phase + seed.phaseOffset) % 1f) else (0.3f + (idx % 3) * 0.22f)
        val ex = center.x + sin(rise * 6.28 + idx).toFloat() * 10.dp.toPx()
        val ey = (h * 0.92f - rise * h * 0.46f).coerceIn(h * 0.2f, h * 0.96f)
        val er = (1.6.dp.toPx() + (idx % 3) * 0.7.dp.toPx()) * (1f - rise * 0.4f)
        drawCircle(color = hotCore.copy(alpha = (1f - rise) * 0.9f * intensity), radius = er, center = Offset(ex, ey))
    }

    // Subtle molten glowing drops overlapping the button row
    BannerEffectSeeds.buttonStainSplatters.take(5).forEachIndexed { idx, splat ->
        val sx = w * splat.xFraction
        val sy = (h * splat.yOffsetFactor).coerceIn(crestY + 14.dp.toPx(), h * 0.96f)
        val r = splat.radiusDp.dp.toPx() * (0.52f + 0.20f * scale)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(hotCore.copy(alpha = 0.68f * intensity), accentColor.copy(alpha = 0.48f * intensity), darkCrust.copy(alpha = 0.72f * intensity), Color.Transparent),
                center = Offset(sx, sy),
                radius = r * 1.35f,
            ),
            radius = r * 1.35f,
            center = Offset(sx, sy),
        )
        if (idx % 2 == 0) {
            drawCircle(color = Color.White.copy(alpha = 0.36f * intensity), radius = r * 0.22f, center = Offset(sx - r * 0.18f, sy - r * 0.18f))
        }
    }
    if (bottomColor.alpha < 0f) return
}

// =============================================================================
// 4. FROST SHARDS — Faceted translucent icicles + rime crystals over buttons
// =============================================================================
private fun DrawScope.drawFrostBackdrop(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val crestY = h * (anchor - 0.08f * coverage)
    val iceTint = lerp(accentColor, Color.White, 0.35f)

    // Cold glacial mist sheet
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                iceTint.copy(alpha = 0.24f * intensity),
                midColor.copy(alpha = 0.42f * intensity),
                Color.Transparent,
            ),
            startY = (crestY - h * 0.10f).coerceAtLeast(0f),
            endY = (crestY + h * 0.36f).coerceAtMost(h),
        ),
    )
    // Back-layer softer ice teeth
    BannerEffectSeeds.iceShards.filter { !it.foreground }.forEach { seed ->
        val cx = w * seed.xFraction
        val halfW = (11.dp.toPx() * seed.widthFactor * scale)
        val tipY = (crestY + h * (0.14f + 0.10f * seed.lengthFactor) * coverage * scale).coerceAtMost(h * 0.90f)
        val shard = Path().apply {
            moveTo(cx - halfW, crestY - 4.dp.toPx())
            lineTo(cx + seed.skew * 18.dp.toPx(), tipY)
            lineTo(cx + halfW, crestY - 4.dp.toPx())
            close()
        }
        drawPath(
            path = shard,
            brush = Brush.verticalGradient(
                colors = listOf(iceTint.copy(alpha = 0.48f * intensity), midColor.copy(alpha = 0.26f * intensity)),
                startY = crestY,
                endY = tipY,
            ),
        )
    }
    if (bottomColor.alpha < 0f && phase < 0f && animated) return
}

private fun DrawScope.drawFrostForeground(
    anchor: Float,
    midColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val crestY = h * (anchor - 0.06f * coverage).coerceIn(0.18f, 0.62f)
    val iceWhite = lerp(accentColor, Color.White, 0.72f)
    val deepIce = lerp(midColor, accentColor, 0.35f)

    // Sharp faceted foreground icicles hanging right across badges & buttons
    BannerEffectSeeds.iceShards.filter { it.foreground }.forEach { seed ->
        val cx = w * seed.xFraction
        val halfW = (13.dp.toPx() * seed.widthFactor * scale)
        val tipX = cx + seed.skew * 22.dp.toPx()
        val tipY = (crestY + h * (0.20f + 0.20f * seed.lengthFactor) * coverage * scale).coerceAtMost(h * 0.96f)

        val leftFacet = Path().apply {
            moveTo(cx - halfW, crestY - 6.dp.toPx())
            lineTo(tipX, tipY)
            lineTo(cx + seed.skew * 4.dp.toPx(), crestY - 6.dp.toPx())
            close()
        }
        val rightFacet = Path().apply {
            moveTo(cx + seed.skew * 4.dp.toPx(), crestY - 6.dp.toPx())
            lineTo(tipX, tipY)
            lineTo(cx + halfW, crestY - 6.dp.toPx())
            close()
        }
        // Soft drop shadow
        val shardShadowDx = 1.6.dp.toPx()
        val shardShadowDy = 2.6.dp.toPx()
        withTransform({ translate(left = shardShadowDx, top = shardShadowDy) }) {
            drawPath(path = leftFacet, color = Color.Black.copy(alpha = 0.28f * intensity))
            drawPath(path = rightFacet, color = Color.Black.copy(alpha = 0.28f * intensity))
        }
        // Lit vs shadow refraction planes
        drawPath(
            path = leftFacet,
            brush = Brush.verticalGradient(
                colors = listOf(iceWhite.copy(alpha = 0.72f * intensity), accentColor.copy(alpha = 0.42f * intensity)),
                startY = crestY,
                endY = tipY,
            ),
        )
        drawPath(
            path = rightFacet,
            brush = Brush.verticalGradient(
                colors = listOf(accentColor.copy(alpha = 0.56f * intensity), deepIce.copy(alpha = 0.34f * intensity)),
                startY = crestY,
                endY = tipY,
            ),
        )
        // Specular ridge edge
        drawLine(
            color = Color.White.copy(alpha = 0.78f * intensity),
            start = Offset(cx - halfW * 0.2f, crestY - 2.dp.toPx()),
            end = Offset(tipX, tipY),
            strokeWidth = 1.1.dp.toPx(),
        )
    }

    // Gently drifting foreground snow crystals overlapping buttons
    BannerEffectSeeds.buttonStainSplatters.forEachIndexed { idx, s ->
        val fall = if (animated) ((phase + s.phaseOffset) % 1f) else (0.25f + (idx % 4) * 0.18f)
        val drift = sin(fall * 6.28 + idx).toFloat() * 10.dp.toPx()
        val x = (w * s.xFraction + drift).coerceIn(4f, w - 4f)
        val y = (crestY + fall * (h - crestY)).coerceIn(0f, h * 0.98f)
        val r = (1.6.dp.toPx() + (idx % 3) * 1.1.dp.toPx()) * (0.75f + 0.25f * scale)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.85f * intensity), accentColor.copy(alpha = 0.25f * intensity), Color.Transparent),
                center = Offset(x, y),
                radius = r * 2.1f,
            ),
            radius = r * 2.1f,
            center = Offset(x, y),
        )
    }
}

// =============================================================================
// 5. GOLDEN ICHOR — Liquid metallic gold drips with champagne specular sheen
// =============================================================================
private fun DrawScope.drawGoldBackdrop(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val crestY = h * (anchor - 0.10f * coverage)
    val maxReach = h * (0.22f + 0.18f * coverage) * (0.74f + 0.28f * scale)
    val bronze = lerp(midColor, Color.Black, 0.45f)

    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.26f * intensity), bronze.copy(alpha = 0.42f * intensity), Color.Transparent),
            startY = (crestY - h * 0.12f).coerceAtLeast(0f),
            endY = (crestY + maxReach).coerceAtMost(h),
        ),
    )
    val bgPath = buildOrganicCurtainPath(
        width = w,
        crestY = crestY,
        topExtend = h * 0.08f,
        maxReach = maxReach * 0.85f,
        drips = BannerEffectSeeds.backgroundDrips,
        phase = phase,
        animated = animated,
        maxBottomY = h * 0.90f,
        extraPulseAmp = 0.05f,
        valleyPx = 5.dp.toPx(),
    )
    drawPath(
        path = bgPath,
        brush = Brush.verticalGradient(
            colors = listOf(bronze.copy(alpha = 0.50f * intensity), accentColor.copy(alpha = 0.78f * intensity), bottomColor.copy(alpha = 0.22f * intensity)),
            startY = crestY,
            endY = (crestY + maxReach).coerceAtMost(h),
        ),
    )
}

private fun DrawScope.drawGoldForeground(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val champagne = lerp(accentColor, Color.White, 0.65f)
    val bronze = lerp(midColor, Color.Black, 0.52f)
    val crestY = h * (anchor - 0.04f * coverage).coerceIn(0.20f, 0.64f)
    val maxReach = h * (0.16f + 0.15f * coverage) * (0.72f + 0.22f * scale)
    val tips = mutableListOf<Pair<Offset, Float>>()

    val goldPath = buildOrganicCurtainPath(
        width = w,
        crestY = crestY,
        topExtend = 16.dp.toPx(),
        maxReach = maxReach,
        drips = BannerEffectSeeds.foregroundDrips,
        phase = phase,
        animated = animated,
        maxBottomY = h * 0.98f,
        extraPulseAmp = 0.06f,
        valleyPx = 7.dp.toPx(),
        tipCentersOut = tips,
        stepWidthPx = w / 7.5f,
    )

    val goldShadowDx = 1.8.dp.toPx()
    val goldShadowDy = 2.8.dp.toPx()
    withTransform({ translate(left = goldShadowDx, top = goldShadowDy) }) {
        drawPath(path = goldPath, color = Color.Black.copy(alpha = 0.44f * intensity))
    }
    drawPath(
        path = goldPath,
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to bronze.copy(alpha = 0.85f * intensity),
                0.35f to accentColor.copy(alpha = 0.96f * intensity),
                0.55f to champagne.copy(alpha = 0.98f * intensity),
                0.78f to accentColor.copy(alpha = 0.94f * intensity),
                1.0f to bronze.copy(alpha = 0.90f * intensity),
            ),
            start = Offset(0f, crestY),
            end = Offset(w, crestY + maxReach * 0.65f),
        ),
    )

    tips.forEachIndexed { idx, (center, r) ->
        val seed = BannerEffectSeeds.foregroundDrips[idx]
        drawArc(
            color = champagne.copy(alpha = 0.86f * intensity),
            startAngle = 148f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = Offset(center.x - r * 0.72f, center.y - r * 0.56f),
            size = Size(r * 1.15f, r * 1.35f),
            style = Stroke(width = (r * 0.22f).coerceIn(1.3.dp.toPx(), 2.8.dp.toPx()), cap = StrokeCap.Round),
        )
        if (seed.hasDroplet) {
            val fall = if (animated) ((phase + seed.phaseOffset) % 1f) else (0.32f + (idx % 3) * 0.2f)
            val dropY = (center.y + r * 1.2f + fall * fall * 40.dp.toPx() * scale).coerceAtMost(h * 0.97f)
            drawFallingTeardrop(
                center = Offset(center.x, dropY),
                radius = (r * 0.52f).coerceIn(2.6.dp.toPx(), 6.2.dp.toPx()),
                coreColor = accentColor.copy(alpha = 0.92f * intensity),
                edgeColor = champagne.copy(alpha = 0.95f * intensity),
                shadowColor = Color.Black.copy(alpha = 0.42f * intensity),
                highlightAlpha = 0.78f * intensity,
                tailStretch = 1.6f + fall * 0.6f,
            )
        }
    }

    BannerEffectSeeds.buttonStainSplatters.take(5).forEach { splat ->
        val sx = w * splat.xFraction
        val sy = (h * splat.yOffsetFactor).coerceIn(crestY + 14.dp.toPx(), h * 0.96f)
        val r = splat.radiusDp.dp.toPx() * (0.52f + 0.20f * scale)
        drawCircle(color = Color.Black.copy(alpha = 0.24f * intensity), radius = r, center = Offset(sx + 1.dp.toPx(), sy + 1.4.dp.toPx()))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(champagne.copy(alpha = 0.80f * intensity), accentColor.copy(alpha = 0.72f * intensity), bronze.copy(alpha = 0.78f * intensity)),
                center = Offset(sx - r * 0.22f, sy - r * 0.22f),
                radius = r * 1.28f,
            ),
            radius = r,
            center = Offset(sx, sy),
        )
    }
    if (bottomColor.alpha < 0f) return
}

// =============================================================================
// 6. ACID SLIME — Bioluminescent translucent goo with rising internal bubbles
// =============================================================================
private fun DrawScope.drawAcidBackdrop(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val crestY = h * (anchor - 0.09f * coverage)
    val maxReach = h * (0.24f + 0.18f * coverage) * scale
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.26f * intensity), midColor.copy(alpha = 0.45f * intensity), Color.Transparent),
            startY = (crestY - h * 0.12f).coerceAtLeast(0f),
            endY = (crestY + maxReach).coerceAtMost(h),
        ),
    )
    if (bottomColor.alpha < 0f && phase < 0f && animated) return
}

private fun DrawScope.drawAcidForeground(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val glowLime = lerp(accentColor, Color.White, 0.38f)
    val darkWall = lerp(midColor, Color.Black, 0.55f)
    val crestY = h * (anchor - 0.04f * coverage).coerceIn(0.20f, 0.64f)
    val maxReach = h * (0.16f + 0.15f * coverage) * (0.72f + 0.22f * scale)
    val tips = mutableListOf<Pair<Offset, Float>>()

    val slimePath = buildOrganicCurtainPath(
        width = w,
        crestY = crestY,
        topExtend = 16.dp.toPx(),
        maxReach = maxReach,
        drips = BannerEffectSeeds.foregroundDrips,
        phase = phase,
        animated = animated,
        maxBottomY = h * 0.98f,
        extraPulseAmp = 0.09f,
        valleyPx = 8.dp.toPx(),
        tipCentersOut = tips,
        stepWidthPx = w / 7.5f,
    )

    val slimeShadowDx = 1.6.dp.toPx()
    val slimeShadowDy = 2.6.dp.toPx()
    withTransform({ translate(left = slimeShadowDx, top = slimeShadowDy) }) {
        drawPath(path = slimePath, color = Color.Black.copy(alpha = 0.38f * intensity))
    }
    drawPath(
        path = slimePath,
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, darkWall.copy(alpha = 0.68f * intensity), accentColor.copy(alpha = 0.88f * intensity), glowLime.copy(alpha = 0.92f * intensity)),
            startY = crestY - 12.dp.toPx(),
            endY = (crestY + maxReach).coerceAtMost(h),
        ),
    )

    // Suspended internal bubbles + wet specular sheen inside each slime bulb
    tips.forEachIndexed { idx, (center, r) ->
        val seed = BannerEffectSeeds.foregroundDrips[idx]
        val bubRise = if (animated) ((phase + seed.phaseOffset) % 1f) else 0.4f
        val bubY = center.y - r * (0.2f + bubRise * 1.4f)
        drawCircle(color = darkWall.copy(alpha = 0.45f * intensity), radius = r * 0.32f, center = Offset(center.x + r * 0.16f, bubY))
        drawCircle(color = Color.White.copy(alpha = 0.55f * intensity), radius = r * 0.12f, center = Offset(center.x + r * 0.08f, bubY - r * 0.08f))

        drawArc(
            color = Color.White.copy(alpha = 0.52f * intensity),
            startAngle = 152f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(center.x - r * 0.7f, center.y - r * 0.5f),
            size = Size(r * 1.05f, r * 1.3f),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
        )
        if (seed.hasDroplet) {
            val fall = if (animated) ((phase + seed.phaseOffset) % 1f) else 0.35f
            val dropY = (center.y + r * 1.25f + fall * fall * 42.dp.toPx() * scale).coerceAtMost(h * 0.97f)
            drawFallingTeardrop(
                center = Offset(center.x, dropY),
                radius = (r * 0.54f).coerceIn(2.6.dp.toPx(), 6.5.dp.toPx()),
                coreColor = accentColor.copy(alpha = 0.90f * intensity),
                edgeColor = glowLime.copy(alpha = 0.95f * intensity),
                shadowColor = Color.Black.copy(alpha = 0.36f * intensity),
                highlightAlpha = 0.70f * intensity,
                tailStretch = 1.85f + fall * 0.8f,
            )
        }
    }

    BannerEffectSeeds.buttonStainSplatters.take(5).forEach { splat ->
        val sx = w * splat.xFraction
        val sy = (h * splat.yOffsetFactor).coerceIn(crestY + 14.dp.toPx(), h * 0.96f)
        val r = splat.radiusDp.dp.toPx() * (0.54f + 0.22f * scale)
        drawCircle(color = accentColor.copy(alpha = 0.20f * intensity), radius = r * 1.38f, center = Offset(sx, sy))
        drawCircle(color = accentColor.copy(alpha = 0.68f * intensity), radius = r, center = Offset(sx, sy))
        drawCircle(color = Color.White.copy(alpha = 0.48f * intensity), radius = r * 0.26f, center = Offset(sx - r * 0.28f, sy - r * 0.26f))
    }
    if (bottomColor.alpha < 0f) return
}

// =============================================================================
// 7. SHADOW SMOKE — Volumetric billowing dark plumes with backlit rim light
// =============================================================================
private fun DrawScope.drawSmokeBackdrop(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val baseLine = h * anchor
    for (i in 0..5) {
        val t = i / 5f
        val drift = if (animated) sin(phase * 2.0 * PI + i * 1.2).toFloat() * 14.dp.toPx() else 0f
        val cx = w * (0.08f + t * 0.84f) + drift
        val cy = baseLine + (if (i % 2 == 0) -10.dp.toPx() else 16.dp.toPx())
        val r = (w * (0.24f + 0.06f * (i % 3)) * scale * (0.75f + 0.3f * coverage)).coerceAtLeast(36f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    midColor.copy(alpha = 0.62f * intensity),
                    bottomColor.copy(alpha = 0.48f * intensity),
                    Color.Transparent,
                ),
                center = Offset(cx, cy),
                radius = r,
            ),
            radius = r,
            center = Offset(cx, cy),
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accentColor.copy(alpha = 0.28f * intensity), Color.Transparent),
            center = Offset(w * 0.5f, baseLine),
            radius = (w * 0.58f * scale).coerceAtLeast(48f),
        ),
        radius = (w * 0.58f * scale).coerceAtLeast(48f),
        center = Offset(w * 0.5f, baseLine),
    )
}

private fun DrawScope.drawSmokeForeground(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val baseLine = h * (anchor + 0.06f * coverage)
    // Soft tendrils curling delicately over the avatar edge and action buttons
    for (i in 0..4) {
        val drift = if (animated) cos(phase * 2.0 * PI + i * 1.4).toFloat() * 16.dp.toPx() else 0f
        val cx = w * (0.10f + i * 0.20f) + drift
        val cy = (baseLine + (if (i % 2 == 0) 24.dp.toPx() else 44.dp.toPx())).coerceAtMost(h * 0.94f)
        val r = (w * 0.26f * scale).coerceAtLeast(36f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    midColor.copy(alpha = 0.28f * intensity),
                    accentColor.copy(alpha = 0.14f * intensity),
                    Color.Transparent,
                ),
                center = Offset(cx, cy),
                radius = r,
            ),
            radius = r,
            center = Offset(cx, cy),
        )
    }
    // Floating pale ash motes
    BannerEffectSeeds.buttonStainSplatters.take(8).forEachIndexed { idx, s ->
        val rise = if (animated) ((phase + s.phaseOffset) % 1f) else (0.2f + idx * 0.1f)
        val x = w * s.xFraction + sin(rise * 6.28 + idx).toFloat() * 12.dp.toPx()
        val y = (h * 0.95f - rise * h * 0.55f).coerceIn(0f, h)
        drawCircle(
            color = lerp(accentColor, Color.White, 0.5f).copy(alpha = (1f - rise) * 0.55f * intensity),
            radius = (1.6.dp.toPx() + (idx % 2) * 0.8.dp.toPx()),
            center = Offset(x, y),
        )
    }
    if (bottomColor.alpha < 0f) return
}

// =============================================================================
// 8. CYBERPUNK GRID — Deep perspective grid + foreground lens flare & HUD ticks
// =============================================================================
private fun DrawScope.drawCyberpunkBackdrop(
    anchor: Float,
    midColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val horizonY = h * anchor
    val gridBottomY = (horizonY + h * (0.26f + 0.18f * coverage)).coerceAtMost(h * 0.96f)
    val gridHeight = (gridBottomY - horizonY).coerceAtLeast(24f)

    val colCount = (10 + (scale * 6f).toInt()).coerceIn(8, 22)
    for (i in 0..colCount) {
        val t = i.toFloat() / colCount.toFloat()
        val topX = w * (0.12f + 0.76f * t)
        val bottomX = w * (-0.38f + 1.76f * t)
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(accentColor.copy(alpha = 0.62f * intensity), midColor.copy(alpha = 0.28f * intensity), Color.Transparent),
                startY = horizonY,
                endY = gridBottomY,
            ),
            start = Offset(topX, horizonY),
            end = Offset(bottomX, gridBottomY),
            strokeWidth = 1.dp.toPx(),
        )
    }

    val rowCount = (5 + (scale * 3f).toInt()).coerceIn(4, 10)
    val scrollShift = if (animated) phase else 0f
    for (r in 1..rowCount) {
        val raw = ((r.toFloat() / rowCount.toFloat()) + scrollShift * (1f / rowCount.toFloat())) % 1f
        val eased = raw * raw
        val y = horizonY + gridHeight * eased
        val lineAlpha = ((1f - raw * 0.85f) * 0.58f * intensity).coerceIn(0f, 0.82f)
        drawLine(color = accentColor.copy(alpha = lineAlpha), start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1.dp.toPx())
    }

    val bandH = 30.dp.toPx() * scale.coerceIn(0.7f, 1.4f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.48f * intensity), Color.Transparent),
            startY = horizonY - bandH / 2f,
            endY = horizonY + bandH / 2f,
        ),
        topLeft = Offset(0f, horizonY - bandH / 2f),
        size = Size(w, bandH),
    )
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.96f * intensity), Color.White.copy(alpha = 0.85f * intensity), accentColor.copy(alpha = 0.96f * intensity), Color.Transparent),
        ),
        start = Offset(0f, horizonY),
        end = Offset(w, horizonY),
        strokeWidth = 2.dp.toPx(),
    )
}

private fun DrawScope.drawCyberpunkForeground(
    anchor: Float,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val horizonY = h * anchor
    // Subtle translucent chromatic scanline sweep crossing over buttons
    if (animated) {
        val pulseX = w * phase
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.55f * intensity), accentColor.copy(alpha = 0.28f * intensity), Color.Transparent),
                center = Offset(pulseX, horizonY),
                radius = 30.dp.toPx() * scale.coerceIn(0.8f, 1.3f),
            ),
            radius = 30.dp.toPx() * scale.coerceIn(0.8f, 1.3f),
            center = Offset(pulseX, horizonY),
        )
        val scanY = horizonY + ((phase * 1.3f) % 1f) * (h * (0.28f + 0.14f * coverage))
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.34f * intensity), Color.White.copy(alpha = 0.28f * intensity), accentColor.copy(alpha = 0.34f * intensity), Color.Transparent),
            ),
            start = Offset(0f, scanY.coerceAtMost(h * 0.98f)),
            end = Offset(w, scanY.coerceAtMost(h * 0.98f)),
            strokeWidth = 1.4.dp.toPx(),
        )
    }
    // Fine foreground neon dust flecks across lower controls
    BannerEffectSeeds.buttonStainSplatters.take(7).forEachIndexed { idx, s ->
        val x = w * s.xFraction
        val y = (h * s.yOffsetFactor).coerceIn(horizonY, h * 0.96f)
        drawRect(
            color = accentColor.copy(alpha = 0.32f * intensity),
            topLeft = Offset(x, y),
            size = Size((8.dp.toPx() + (idx % 3) * 6.dp.toPx()), 1.4.dp.toPx()),
        )
    }
}

// =============================================================================
// 9. AURORA WAVE — Multi-layer curtain ribbons + iridescent veil over UI
// =============================================================================
private fun DrawScope.drawAuroraBackdrop(
    anchor: Float,
    midColor: Color,
    bottomColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val baseLineY = h * anchor
    val waveSpan = h * (0.12f + 0.08f * coverage)
    val shift = if (animated) phase * 2f * PI.toFloat() else 1.2f
    val segments = 26

    for (layer in 0..2) {
        val layerColor = when (layer) {
            0 -> accentColor
            1 -> lerp(accentColor, midColor, 0.5f)
            else -> midColor
        }
        val layerAlpha = (0.48f - layer * 0.10f) * intensity
        val offsetFactor = layer * 1.45f
        val ribbonPath = Path().apply {
            moveTo(0f, h * 0.96f)
            for (s in 0..segments) {
                val t = s.toFloat() / segments.toFloat()
                val x = w * t
                val wave = sin(t * 2.5f * PI.toFloat() * scale + shift + offsetFactor)
                val y = baseLineY + wave * waveSpan * 0.45f - (layer * 10.dp.toPx())
                lineTo(x, y)
            }
            lineTo(w, h * 0.96f)
            close()
        }
        drawPath(
            path = ribbonPath,
            brush = Brush.verticalGradient(
                colors = listOf(layerColor.copy(alpha = layerAlpha), bottomColor.copy(alpha = 0.24f * intensity), Color.Transparent),
                startY = baseLineY - waveSpan,
                endY = (baseLineY + h * 0.40f).coerceAtMost(h),
            ),
        )
    }
}

private fun DrawScope.drawAuroraForeground(
    anchor: Float,
    midColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val shift = if (animated) phase * 2f * PI.toFloat() else 1.2f
    val baseLineY = h * (anchor + 0.04f * coverage)
    val veilPath = Path().apply {
        moveTo(0f, baseLineY)
        val segs = 20
        for (i in 0..segs) {
            val t = i / segs.toFloat()
            val y = baseLineY + sin(t * 2.2f * PI.toFloat() * scale + shift).toFloat() * 14.dp.toPx()
            lineTo(w * t, y)
        }
        lineTo(w, (baseLineY + 26.dp.toPx()).coerceAtMost(h))
        lineTo(0f, (baseLineY + 26.dp.toPx()).coerceAtMost(h))
        close()
    }
    drawPath(
        path = veilPath,
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.16f * intensity), lerp(midColor, Color.White, 0.35f).copy(alpha = 0.14f * intensity), Color.Transparent),
        ),
    )
}

// =============================================================================
// 10. RADIAL HALO — Concentric atmospheric pulses + soft-focus bokeh orbs
// =============================================================================
private fun DrawScope.drawHaloBackdrop(
    anchor: Float,
    midColor: Color,
    accentColor: Color,
    intensity: Float,
    coverage: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val pulse = if (animated) (0.90f + 0.12f * sin(phase * 2.0 * PI).toFloat()) else 1f
    val r1 = (w * 0.64f * scale * (0.7f + 0.3f * coverage)) * pulse
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accentColor.copy(alpha = 0.48f * intensity), midColor.copy(alpha = 0.24f * intensity), Color.Transparent),
            center = Offset(w * 0.22f, h * anchor),
            radius = r1.coerceAtLeast(32f),
        ),
        radius = r1.coerceAtLeast(32f),
        center = Offset(w * 0.22f, h * anchor),
    )
    val r2 = (w * 0.50f * scale) * (2f - pulse)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(midColor.copy(alpha = 0.36f * intensity), Color.Transparent),
            center = Offset(w * 0.84f, h * (anchor * 0.72f)),
            radius = r2.coerceAtLeast(24f),
        ),
        radius = r2.coerceAtLeast(24f),
        center = Offset(w * 0.84f, h * (anchor * 0.72f)),
    )
}

private fun DrawScope.drawHaloForeground(
    anchor: Float,
    midColor: Color,
    accentColor: Color,
    intensity: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    BannerEffectSeeds.buttonStainSplatters.take(6).forEachIndexed { idx, s ->
        val drift = if (animated) sin(phase * 2.0 * PI + idx).toFloat() * 8.dp.toPx() else 0f
        val x = w * s.xFraction + drift
        val y = (h * (anchor + 0.12f + (idx % 3) * 0.11f)).coerceIn(0f, h * 0.96f)
        val r = (10.dp.toPx() + (idx % 3) * 5.dp.toPx()) * (0.75f + 0.25f * scale)
        val tint = if (idx % 2 == 0) accentColor else midColor
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tint.copy(alpha = 0.18f * intensity), Color.Transparent),
                center = Offset(x, y),
                radius = r,
            ),
            radius = r,
            center = Offset(x, y),
        )
    }
}

// =============================================================================
// 11. SOFT FADE — Subtle cinematic haze & fine ambient dust motes
// =============================================================================
private fun DrawScope.drawSoftFadeBackdrop(
    anchor: Float,
    midColor: Color,
    accentColor: Color,
    intensity: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    val drift = if (animated) sin(phase * 2.0 * PI).toFloat() * w * 0.05f else 0f
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(accentColor.copy(alpha = (0.20f * intensity).coerceIn(0f, 0.32f)), midColor.copy(alpha = 0.10f * intensity), Color.Transparent),
            center = Offset(w * 0.28f + drift, h * anchor),
            radius = (w * 0.80f * scale).coerceAtLeast(48f),
        ),
    )
}

private fun DrawScope.drawSoftFadeForeground(
    anchor: Float,
    accentColor: Color,
    intensity: Float,
    scale: Float,
    phase: Float,
    animated: Boolean,
) {
    val w = size.width
    val h = size.height
    BannerEffectSeeds.buttonStainSplatters.take(5).forEachIndexed { idx, s ->
        val drift = if (animated) cos(phase * 2.0 * PI + idx * 1.3).toFloat() * 6.dp.toPx() else 0f
        val x = w * s.xFraction + drift
        val y = (h * (anchor + 0.08f + (idx % 3) * 0.10f)).coerceIn(0f, h * 0.96f)
        drawCircle(
            color = Color.White.copy(alpha = 0.14f * intensity),
            radius = (1.6.dp.toPx() + (idx % 2) * 0.8.dp.toPx()) * scale.coerceIn(0.8f, 1.3f),
            center = Offset(x, y),
        )
    }
    if (accentColor.alpha < 0f) return
}
