package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Root atmospheric backdrop adapting to the active style using `drawWithCache`
 * so gradient brushes are allocated only on size or token changes (never per frame).
 *
 * - Glassmorphism: multi-stop optical gradient with soft ambient radial orbs.
 * - Neobrutalismo: clean flat editorial canvas with crisp graphic contrast.
 * - Material Design 3: refined neutral tonal wash.
 * - Holographic UI: deep iridescent ambient mesh with subtle chromatic orbs.
 * - Obsidian UI: matte graphite base with a subtle overhead metallic sheen.
 */
@Composable
fun ArcticBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val useAmbientMesh = tokens.elevation.useAmbientMesh
    val isHolo = tokens.style == AppVisualStyle.HOLOGRAPHIC
    val isObsidian = tokens.style == AppVisualStyle.OBSIDIAN
    val isDark = tokens.isDark
    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .drawWithCache {
                val baseBrush = Brush.verticalGradient(
                    colors = listOf(c.bgTop, c.bgMid, c.bgBottom),
                )
                val orb1Alpha = when {
                    isHolo -> if (isDark) 0.28f else 0.36f
                    else -> if (isDark) 0.34f else 0.44f
                }
                val orb2Alpha = when {
                    isHolo -> if (isDark) 0.22f else 0.28f
                    else -> if (isDark) 0.24f else 0.32f
                }
                val orb1Center = if (isHolo) Offset(size.width * 0.10f, size.height * 0.08f) else Offset(size.width * 0.16f, size.height * 0.14f)
                val orb1Radius = size.minDimension * (if (isHolo) 0.72f else 0.85f)
                val orb2Center = if (isHolo) Offset(size.width * 0.94f, size.height * 0.32f) else Offset(size.width * 0.88f, size.height * 0.38f)
                val orb2Radius = size.minDimension * (if (isHolo) 0.68f else 0.78f)
                val orb3Center = if (isHolo) Offset(size.width * 0.42f, size.height * 0.94f) else Offset(size.width * 0.50f, size.height * 0.90f)
                val orb3Radius = size.minDimension * (if (isHolo) 0.66f else 0.75f)

                val orb1Brush = if (useAmbientMesh) {
                    Brush.radialGradient(
                        colors = listOf(c.ambientGlowPrimary.copy(alpha = orb1Alpha), Color.Transparent),
                        center = orb1Center,
                        radius = orb1Radius,
                    )
                } else {
                    null
                }
                val orb2Brush = if (useAmbientMesh) {
                    Brush.radialGradient(
                        colors = listOf(c.ambientGlowSecondary.copy(alpha = orb2Alpha), Color.Transparent),
                        center = orb2Center,
                        radius = orb2Radius,
                    )
                } else {
                    null
                }
                val orb3Brush = if (useAmbientMesh) {
                    Brush.radialGradient(
                        colors = listOf(c.ambientGlowPrimary.copy(alpha = orb1Alpha * 0.62f), Color.Transparent),
                        center = orb3Center,
                        radius = orb3Radius,
                    )
                } else {
                    null
                }

                val obsidianTopLight = if (isObsidian) {
                    Brush.radialGradient(
                        colors = listOf(
                            c.specularTop.copy(alpha = if (isDark) 0.08f else 0.34f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.50f, -size.height * 0.04f),
                        radius = size.minDimension * 0.95f,
                    )
                } else {
                    null
                }

                onDrawBehind {
                    drawRect(brush = baseBrush)
                    if (obsidianTopLight != null) {
                        drawRect(brush = obsidianTopLight)
                    }
                    if (orb1Brush != null) {
                        drawCircle(brush = orb1Brush, center = orb1Center, radius = orb1Radius)
                    }
                    if (orb2Brush != null) {
                        drawCircle(brush = orb2Brush, center = orb2Center, radius = orb2Radius)
                    }
                    if (orb3Brush != null) {
                        drawCircle(brush = orb3Brush, center = orb3Center, radius = orb3Radius)
                    }
                }
            },
        content = content,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = LocalAppDesign.current.shapes.card,
    containerColor: Color? = null,
    borderColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    StyledCard(
        modifier = modifier,
        shape = shape,
        containerColor = containerColor,
        borderColor = borderColor,
        contentPadding = contentPadding,
        onClick = onClick,
        content = content,
    )
}

@Composable
fun TintedIconBadge(
    icon: ImageVector,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    cornerRadius: Dp = 12.dp,
) {
    val tokens = LocalAppDesign.current
    val resolvedShape = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> tokens.shapes.badge
        AppVisualStyle.GLASSMORPHISM -> RoundedCornerShape(cornerRadius + 2.dp)
        AppVisualStyle.MATERIAL_3 -> RoundedCornerShape(cornerRadius)
        AppVisualStyle.HOLOGRAPHIC -> tokens.shapes.badge
        AppVisualStyle.OBSIDIAN -> tokens.shapes.badge
    }
    val bg = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> tint.copy(alpha = if (tokens.isDark) 0.28f else 0.22f)
        AppVisualStyle.GLASSMORPHISM -> tint.copy(alpha = if (tokens.isDark) 0.18f else 0.14f)
        AppVisualStyle.MATERIAL_3 -> tint.copy(alpha = if (tokens.isDark) 0.16f else 0.12f)
        AppVisualStyle.HOLOGRAPHIC -> tint.copy(alpha = if (tokens.isDark) 0.18f else 0.13f)
        AppVisualStyle.OBSIDIAN -> tint.copy(alpha = if (tokens.isDark) 0.13f else 0.10f)
    }
    val borderColor = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> tokens.colors.border
        AppVisualStyle.GLASSMORPHISM -> tint.copy(alpha = if (tokens.isDark) 0.36f else 0.28f)
        AppVisualStyle.MATERIAL_3 -> Color.Transparent
        AppVisualStyle.HOLOGRAPHIC -> tint.copy(alpha = if (tokens.isDark) 0.62f else 0.48f)
        AppVisualStyle.OBSIDIAN -> tokens.colors.borderStrong.copy(alpha = if (tokens.isDark) 0.72f else 0.55f)
    }
    val borderWidth = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> 2.dp
        AppVisualStyle.GLASSMORPHISM -> 1.dp
        AppVisualStyle.MATERIAL_3 -> 0.dp
        AppVisualStyle.HOLOGRAPHIC -> 1.15.dp
        AppVisualStyle.OBSIDIAN -> 1.dp
    }

    val shadowMod = if (tokens.style == AppVisualStyle.NEOBRUTALISM) {
        Modifier.drawBehind {
            val offsetPx = 2.dp.toPx()
            val radiusPx = 4.dp.toPx()
            drawRoundRect(
                color = tokens.colors.shadowColor,
                topLeft = Offset(offsetPx, offsetPx),
                size = this.size,
                cornerRadius = CornerRadius(radiusPx, radiusPx),
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(shadowMod)
            .clip(resolvedShape)
            .background(bg, resolvedShape)
            .then(
                if (borderWidth > 0.dp) {
                    Modifier.border(borderWidth, borderColor, resolvedShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun BoxScope.FrostedBackdropOverlay(
    backdropLayer: GraphicsLayer?,
    rootOriginInWindow: () -> Offset,
    targetOriginInWindow: () -> Offset,
    tintColor: Color,
    borderBrush: Brush,
    borderWidth: Dp = 1.dp,
    shape: Shape = CircleShape,
    extraOverlay: Brush? = null,
) {
    val tokens = LocalAppDesign.current
    val resolvedShape = adaptShapeForStyle(shape)
    val shouldBlur = tokens.elevation.useOpticalBlur &&
        !tokens.reducedMotion &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        backdropLayer != null

    if (shouldBlur) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .blur(
                    radius = tokens.elevation.opticalBlurRadius,
                    edgeTreatment = BlurredEdgeTreatment.Rectangle,
                )
                .drawBehind {
                    val root = rootOriginInWindow()
                    val target = targetOriginInWindow()
                    if (!root.isSpecified || !target.isSpecified) return@drawBehind
                    val dx = target.x - root.x
                    val dy = target.y - root.y
                    translate(left = -dx, top = -dy) {
                        drawLayer(backdropLayer!!)
                    }
                },
        )
    }
    val effectiveTint = if (
        !shouldBlur &&
        tokens.style == AppVisualStyle.GLASSMORPHISM &&
        tintColor.alpha < 0.88f
    ) {
        tintColor.copy(alpha = if (tokens.isDark) 0.92f else 0.95f)
    } else {
        tintColor
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(effectiveTint, resolvedShape)
            .then(if (extraOverlay != null) Modifier.background(extraOverlay, resolvedShape) else Modifier)
            .border(
                width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) tokens.elevation.borderWidth else borderWidth,
                brush = borderBrush,
                shape = resolvedShape,
            ),
    )
}
