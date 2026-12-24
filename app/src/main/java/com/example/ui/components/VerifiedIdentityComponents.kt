package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AdminIdentityCatalog
import com.example.domain.model.AdminIdentityStyle
import com.example.domain.model.CardBorderStyle
import com.example.domain.model.NameColorMode
import com.example.domain.model.PresenceStyle
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StaffTitleStyle
import com.example.domain.model.VerifiedAnimationStyle
import com.example.domain.model.VerifiedContainerStyle
import com.example.domain.model.VerifiedIconId
import com.example.ui.theme.KoriPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun parseIdentityHex(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return fallback
    return runCatching { Color(0xFF000000.toInt() or clean.toInt(16)) }.getOrDefault(fallback)
}

@Composable
fun VerifiedIdentityName(
    text: String,
    profile: PublicUserProfile?,
    modifier: Modifier = Modifier,
    styleOverride: AdminIdentityStyle? = null,
    isKnownAdmin: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    defaultColor: Color = KoriPalette.TextPrimary,
    fontWeight: FontWeight = FontWeight.SemiBold,
    badgeSize: Dp = 15.dp,
    badgeSpacing: Dp = 4.dp,
    animateBadge: Boolean = true,
    showPresenceDot: Boolean = false,
    maxLines: Int = 1,
) {
    val identity = remember(profile, styleOverride, isKnownAdmin) {
        styleOverride ?: AdminIdentityCatalog.resolveEffective(profile, isKnownAdmin)
    }
    val primaryHexColor = remember(identity.namePrimaryHex, defaultColor) {
        parseIdentityHex(identity.namePrimaryHex, defaultColor)
    }
    val secondaryHexColor = remember(identity.nameSecondaryHex, primaryHexColor) {
        parseIdentityHex(identity.nameSecondaryHex, primaryHexColor)
    }
    val shadowEffect = remember(identity.nameGlowStrength, primaryHexColor) {
        if (identity.nameGlowStrength > 0.02f) {
            Shadow(
                color = primaryHexColor.copy(alpha = (0.28f + identity.nameGlowStrength * 0.55f).coerceAtMost(0.85f)),
                offset = Offset.Zero,
                blurRadius = 4f + identity.nameGlowStrength * 14f,
            )
        } else {
            null
        }
    }
    val resolvedStyle = remember(textStyle, fontWeight, identity.nameColorMode, identity.nameBoldBoost, primaryHexColor, secondaryHexColor, shadowEffect) {
        val baseWeight = if (identity.nameBoldBoost) FontWeight.ExtraBold else fontWeight
        when (identity.resolvedNameMode) {
            NameColorMode.DEFAULT -> textStyle.copy(
                color = defaultColor,
                fontWeight = baseWeight,
                shadow = shadowEffect,
            )
            NameColorMode.SOLID -> textStyle.copy(
                color = primaryHexColor,
                fontWeight = baseWeight,
                shadow = shadowEffect,
            )
            NameColorMode.GRADIENT -> textStyle.copy(
                brush = Brush.horizontalGradient(listOf(primaryHexColor, secondaryHexColor)),
                fontWeight = baseWeight,
                shadow = shadowEffect,
            )
        }
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(badgeSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showPresenceDot && identity.resolvedPresence != PresenceStyle.OFF) {
            AdminPresenceDot(
                style = identity,
                size = 7.dp,
                animate = animateBadge,
            )
        }
        Text(
            text = text,
            style = resolvedStyle,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        VerifiedBadgeGlyph(
            style = identity,
            size = badgeSize,
            animate = animateBadge,
        )
    }
}

@Composable
fun VerifiedBadgeGlyph(
    style: AdminIdentityStyle,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    animate: Boolean = true,
) {
    val primary = remember(style.iconPrimaryHex) {
        parseIdentityHex(style.iconPrimaryHex, Color(0xFF38BDF8))
    }
    val secondary = remember(style.iconSecondaryHex, primary) {
        parseIdentityHex(style.iconSecondaryHex, primary)
    }
    val scaledSize = remember(size, style.iconScale) {
        (size.value * style.iconScale.coerceIn(0.80f, 1.40f)).dp
    }
    val anim = style.resolvedAnimation
    val reducedMotion = com.example.ui.theme.LocalAppDesign.current.reducedMotion
    val shouldAnimate = animate && !reducedMotion && anim != VerifiedAnimationStyle.STATIC

    val infinite = if (shouldAnimate) rememberInfiniteTransition(label = "verified_badge_anim") else null
    val progress by if (infinite != null) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (anim) {
                        VerifiedAnimationStyle.SLOW_SPIN -> 6500
                        VerifiedAnimationStyle.DOUBLE_BEAT -> 1600
                        VerifiedAnimationStyle.SHIMMER_SWEEP -> 2200
                        VerifiedAnimationStyle.BREATHING_GLOW -> 2400
                        VerifiedAnimationStyle.SOFT_PULSE -> 1800
                        VerifiedAnimationStyle.STATIC -> 1000
                    },
                    easing = if (anim == VerifiedAnimationStyle.SLOW_SPIN || anim == VerifiedAnimationStyle.SHIMMER_SWEEP) {
                        LinearEasing
                    } else {
                        FastOutSlowInEasing
                    },
                ),
                repeatMode = if (anim == VerifiedAnimationStyle.SLOW_SPIN || anim == VerifiedAnimationStyle.SHIMMER_SWEEP || anim == VerifiedAnimationStyle.DOUBLE_BEAT) {
                    RepeatMode.Restart
                } else {
                    RepeatMode.Reverse
                },
            ),
            label = "verified_badge_phase",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    val scaleMod = when {
        !shouldAnimate -> 1f
        anim == VerifiedAnimationStyle.SOFT_PULSE -> 0.92f + 0.14f * progress
        anim == VerifiedAnimationStyle.DOUBLE_BEAT -> {
            when {
                progress < 0.12f -> 1f + 0.18f * (progress / 0.12f)
                progress < 0.24f -> 1.18f - 0.18f * ((progress - 0.12f) / 0.12f)
                progress < 0.36f -> 1f + 0.14f * ((progress - 0.24f) / 0.12f)
                progress < 0.50f -> 1.14f - 0.14f * ((progress - 0.36f) / 0.14f)
                else -> 1f
            }
        }
        else -> 1f
    }
    val rotationDeg = if (shouldAnimate && anim == VerifiedAnimationStyle.SLOW_SPIN) progress * 360f else 0f
    val glowAlpha = if (shouldAnimate && anim == VerifiedAnimationStyle.BREATHING_GLOW) 0.22f + 0.48f * progress else 0.30f

    val container = style.resolvedContainer
    val outerSize = when (container) {
        VerifiedContainerStyle.NONE -> scaledSize
        VerifiedContainerStyle.SOLID_DISC,
        VerifiedContainerStyle.OUTLINE_RING,
        VerifiedContainerStyle.GLOW_HALO,
        VerifiedContainerStyle.DIAMOND_BADGE,
        VerifiedContainerStyle.PILL_SEAL -> scaledSize + 6.dp
    }
    val glyphSize = if (container == VerifiedContainerStyle.NONE) scaledSize else (scaledSize.value - 1f).coerceAtLeast(10f).dp
    val badgeBrush = if (style.iconUseGradient) {
        Brush.linearGradient(listOf(primary, secondary))
    } else {
        Brush.linearGradient(listOf(primary, primary))
    }
    val description = if (style.isAdminIdentity) "Insignia de administración" else "Cuenta verificada"

    val containerShape = when (container) {
        VerifiedContainerStyle.DIAMOND_BADGE -> RoundedCornerShape(4.dp)
        VerifiedContainerStyle.PILL_SEAL -> RoundedCornerShape(5.dp)
        else -> CircleShape
    }

    Box(
        modifier = modifier
            .size(outerSize)
            .semantics { contentDescription = description }
            .scale(scaleMod)
            .then(
                when (container) {
                    VerifiedContainerStyle.SOLID_DISC -> Modifier
                        .clip(CircleShape)
                        .background(primary.copy(alpha = 0.20f))
                        .border(0.75.dp, badgeBrush, CircleShape)
                    VerifiedContainerStyle.OUTLINE_RING -> Modifier
                        .clip(CircleShape)
                        .border(1.dp, badgeBrush, CircleShape)
                    VerifiedContainerStyle.GLOW_HALO -> Modifier
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(primary.copy(alpha = glowAlpha), Color.Transparent),
                            ),
                        )
                        .border(0.75.dp, primary.copy(alpha = glowAlpha + 0.2f), CircleShape)
                    VerifiedContainerStyle.DIAMOND_BADGE -> Modifier
                        .rotate(45f)
                        .clip(containerShape)
                        .background(primary.copy(alpha = 0.18f))
                        .border(0.85.dp, badgeBrush, containerShape)
                    VerifiedContainerStyle.PILL_SEAL -> Modifier
                        .clip(containerShape)
                        .background(primary.copy(alpha = 0.18f))
                        .border(0.85.dp, badgeBrush, containerShape)
                    VerifiedContainerStyle.NONE -> Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val innerModifier = Modifier
            .size(glyphSize)
            .then(if (container == VerifiedContainerStyle.DIAMOND_BADGE) Modifier.rotate(-45f) else Modifier)
            .then(if (rotationDeg != 0f) Modifier.rotate(rotationDeg) else Modifier)
            .then(
                if (style.iconUseGradient || (shouldAnimate && anim == VerifiedAnimationStyle.SHIMMER_SWEEP)) {
                    Modifier
                        .graphicsLayer(alpha = 0.99f)
                        .drawWithCache {
                            val drawW = this.size.width
                            val drawH = this.size.height
                            val brush = if (shouldAnimate && anim == VerifiedAnimationStyle.SHIMMER_SWEEP) {
                                val startX = -drawW + progress * (drawW * 3f)
                                Brush.linearGradient(
                                    colors = listOf(primary, secondary, Color.White, secondary, primary),
                                    start = Offset(startX, 0f),
                                    end = Offset(startX + drawW * 0.9f, drawH),
                                )
                            } else {
                                Brush.linearGradient(listOf(primary, secondary))
                            }
                            onDrawWithContent {
                                drawContent()
                                drawRect(brush = brush, blendMode = BlendMode.SrcAtop)
                            }
                        }
                } else {
                    Modifier
                },
            )

        VerifiedVectorGlyph(
            iconId = style.resolvedIcon,
            tint = primary,
            modifier = innerModifier,
        )
    }
}

@Composable
private fun VerifiedVectorGlyph(
    iconId: VerifiedIconId,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val materialIcon: ImageVector? = when (iconId) {
        VerifiedIconId.CHECK_SEAL -> Icons.Rounded.Verified
        VerifiedIconId.CHECK_CIRCLE -> Icons.Rounded.CheckCircle
        VerifiedIconId.CHECK_DOUBLE -> Icons.Rounded.DoneAll
        VerifiedIconId.SHIELD_CHECK -> Icons.Rounded.VerifiedUser
        VerifiedIconId.TROPHY -> Icons.Rounded.EmojiEvents
        VerifiedIconId.SPARKLE -> Icons.Rounded.AutoAwesome
        VerifiedIconId.FLAME -> Icons.Rounded.LocalFireDepartment
        VerifiedIconId.BOLT -> Icons.Rounded.Bolt
        VerifiedIconId.SAKURA -> Icons.Rounded.Spa
        VerifiedIconId.CRESCENT -> Icons.Rounded.NightsStay
        VerifiedIconId.WAVE -> Icons.Rounded.Waves
        VerifiedIconId.TERMINAL -> Icons.Rounded.Code
        VerifiedIconId.COMPASS -> Icons.Rounded.Explore
        VerifiedIconId.INFINITY -> Icons.Rounded.AllInclusive
        VerifiedIconId.CRYSTAL -> Icons.Rounded.Diamond
        VerifiedIconId.HEART_GEM -> Icons.Rounded.Favorite
        VerifiedIconId.KEY_MASTER -> Icons.Rounded.Key
        VerifiedIconId.SHIELD_STAR,
        VerifiedIconId.SHIELD_BOLT -> null
        else -> null
    }

    if (materialIcon != null) {
        Icon(
            imageVector = materialIcon,
            contentDescription = null,
            tint = tint,
            modifier = modifier,
        )
    } else {
        Canvas(modifier = modifier) {
            drawCustomVerifiedIcon(iconId, tint)
        }
    }
}

private fun DrawScope.drawCustomVerifiedIcon(iconId: VerifiedIconId, color: Color) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val stroke = (w * 0.11f).coerceAtLeast(1.2f)

    when (iconId) {
        VerifiedIconId.CHECK_ROSETTE -> {
            val path = Path()
            val spikes = 10
            for (i in 0 until spikes * 2) {
                val r = if (i % 2 == 0) w * 0.48f else w * 0.36f
                val angle = (i * PI / spikes) - PI / 2.0
                val x = cx + (cos(angle) * r).toFloat()
                val y = cy + (sin(angle) * r).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color)
            drawCheckCutout(color = Color.Black.copy(alpha = 0.65f), stroke = stroke)
        }

        VerifiedIconId.CHECK_HEX -> {
            val path = polygonPath(cx, cy, w * 0.46f, 6, rotationOffsetDeg = -90f)
            drawPath(path, color)
            drawCheckCutout(color = Color.Black.copy(alpha = 0.65f), stroke = stroke)
        }

        VerifiedIconId.CHECK_DIAMOND -> {
            val path = polygonPath(cx, cy, w * 0.48f, 4, rotationOffsetDeg = -90f)
            drawPath(path, color)
            drawCheckCutout(color = Color.Black.copy(alpha = 0.65f), stroke = stroke)
        }

        VerifiedIconId.CROWN_CLASSIC -> {
            val p = Path().apply {
                moveTo(w * 0.12f, h * 0.72f)
                lineTo(w * 0.08f, h * 0.28f)
                lineTo(w * 0.32f, h * 0.48f)
                lineTo(cx, h * 0.16f)
                lineTo(w * 0.68f, h * 0.48f)
                lineTo(w * 0.92f, h * 0.28f)
                lineTo(w * 0.88f, h * 0.72f)
                close()
            }
            drawPath(p, color)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.14f, h * 0.76f),
                size = Size(w * 0.72f, h * 0.11f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            )
        }

        VerifiedIconId.CROWN_TRIPLE -> {
            val p = Path().apply {
                moveTo(w * 0.14f, h * 0.78f)
                lineTo(w * 0.10f, h * 0.38f)
                lineTo(w * 0.30f, h * 0.56f)
                lineTo(cx, h * 0.22f)
                lineTo(w * 0.70f, h * 0.56f)
                lineTo(w * 0.90f, h * 0.38f)
                lineTo(w * 0.86f, h * 0.78f)
                close()
            }
            drawPath(p, color)
            drawCircle(color, radius = w * 0.075f, center = Offset(w * 0.11f, h * 0.30f))
            drawCircle(color, radius = w * 0.085f, center = Offset(cx, h * 0.14f))
            drawCircle(color, radius = w * 0.075f, center = Offset(w * 0.89f, h * 0.30f))
        }

        VerifiedIconId.CROWN_TIARA -> {
            val p = Path().apply {
                moveTo(w * 0.10f, h * 0.72f)
                quadraticTo(w * 0.28f, h * 0.58f, cx, h * 0.20f)
                quadraticTo(w * 0.72f, h * 0.58f, w * 0.90f, h * 0.72f)
                quadraticTo(cx, h * 0.62f, w * 0.10f, h * 0.72f)
                close()
            }
            drawPath(p, color)
            drawCircle(color, radius = w * 0.08f, center = Offset(cx, h * 0.16f))
            drawLine(color, Offset(w * 0.14f, h * 0.80f), Offset(w * 0.86f, h * 0.80f), strokeWidth = stroke, cap = StrokeCap.Round)
        }

        VerifiedIconId.LAUREL -> {
            drawArc(
                color = color,
                startAngle = 115f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.10f, h * 0.12f),
                size = Size(w * 0.80f, h * 0.76f),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = color,
                startAngle = 285f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.10f, h * 0.12f),
                size = Size(w * 0.80f, h * 0.76f),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawPath(starPath(cx, cy, w * 0.24f, w * 0.11f, 5), color)
        }

        VerifiedIconId.SHIELD_STAR -> {
            val s = shieldPath(w, h)
            drawPath(s, color)
            drawPath(starPath(cx, cy * 0.96f, w * 0.22f, w * 0.10f, 5), Color.Black.copy(alpha = 0.62f))
        }

        VerifiedIconId.SHIELD_BOLT -> {
            val s = shieldPath(w, h)
            drawPath(s, color)
            val b = Path().apply {
                moveTo(w * 0.56f, h * 0.24f)
                lineTo(w * 0.34f, h * 0.52f)
                lineTo(w * 0.50f, h * 0.52f)
                lineTo(w * 0.44f, h * 0.76f)
                lineTo(w * 0.66f, h * 0.46f)
                lineTo(w * 0.50f, h * 0.46f)
                close()
            }
            drawPath(b, Color.Black.copy(alpha = 0.65f))
        }

        VerifiedIconId.BLADE -> {
            val blade = Path().apply {
                moveTo(w * 0.84f, h * 0.12f)
                lineTo(w * 0.70f, h * 0.14f)
                lineTo(w * 0.28f, h * 0.58f)
                lineTo(w * 0.42f, h * 0.72f)
                close()
            }
            drawPath(blade, color)
            drawLine(color, Offset(w * 0.20f, h * 0.52f), Offset(w * 0.48f, h * 0.80f), strokeWidth = stroke * 1.1f, cap = StrokeCap.Round)
            drawLine(color, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.32f, h * 0.68f), strokeWidth = stroke * 1.1f, cap = StrokeCap.Round)
        }

        VerifiedIconId.CREST -> {
            val p = Path().apply {
                moveTo(cx, h * 0.08f)
                lineTo(w * 0.86f, h * 0.26f)
                lineTo(w * 0.76f, h * 0.76f)
                lineTo(cx, h * 0.92f)
                lineTo(w * 0.24f, h * 0.76f)
                lineTo(w * 0.14f, h * 0.26f)
                close()
            }
            drawPath(p, color, style = Stroke(width = stroke, join = StrokeJoin.Round))
            drawPath(polygonPath(cx, cy, w * 0.22f, 4, -90f), color)
        }

        VerifiedIconId.NOVA -> {
            drawPath(starPath(cx, cy, w * 0.48f, w * 0.15f, 8), color)
        }

        VerifiedIconId.STAR_FOUR -> {
            drawPath(starPath(cx, cy, w * 0.49f, w * 0.13f, 4), color)
        }

        VerifiedIconId.COMET -> {
            drawLine(color.copy(alpha = 0.65f), Offset(w * 0.12f, h * 0.84f), Offset(w * 0.56f, h * 0.44f), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
            drawLine(color.copy(alpha = 0.45f), Offset(w * 0.18f, h * 0.62f), Offset(w * 0.48f, h * 0.36f), strokeWidth = stroke * 0.85f, cap = StrokeCap.Round)
            drawPath(starPath(w * 0.66f, h * 0.34f, w * 0.24f, w * 0.09f, 4), color)
        }

        VerifiedIconId.ECLIPSE -> {
            drawCircle(color, radius = w * 0.34f, center = Offset(cx, cy), style = Stroke(width = stroke))
            drawCircle(color, radius = w * 0.22f, center = Offset(w * 0.44f, h * 0.46f))
            drawCircle(color, radius = w * 0.08f, center = Offset(w * 0.78f, h * 0.20f))
        }

        VerifiedIconId.TORII -> {
            drawLine(color, Offset(w * 0.08f, h * 0.22f), Offset(w * 0.92f, h * 0.22f), strokeWidth = stroke * 1.25f, cap = StrokeCap.Round)
            drawLine(color, Offset(w * 0.16f, h * 0.40f), Offset(w * 0.84f, h * 0.40f), strokeWidth = stroke * 0.95f, cap = StrokeCap.Round)
            drawLine(color, Offset(w * 0.28f, h * 0.24f), Offset(w * 0.24f, h * 0.88f), strokeWidth = stroke * 1.15f, cap = StrokeCap.Round)
            drawLine(color, Offset(w * 0.72f, h * 0.24f), Offset(w * 0.76f, h * 0.88f), strokeWidth = stroke * 1.15f, cap = StrokeCap.Round)
            drawLine(color, Offset(cx, h * 0.22f), Offset(cx, h * 0.40f), strokeWidth = stroke * 0.9f)
        }

        VerifiedIconId.ATOM -> {
            drawCircle(color, radius = w * 0.11f, center = Offset(cx, cy))
            drawOval(color, Offset(w * 0.10f, h * 0.30f), Size(w * 0.80f, h * 0.40f), style = Stroke(width = stroke * 0.8f))
            drawOval(color, Offset(w * 0.30f, h * 0.10f), Size(w * 0.40f, h * 0.80f), style = Stroke(width = stroke * 0.8f))
        }

        VerifiedIconId.WING -> {
            val p = Path().apply {
                moveTo(w * 0.12f, h * 0.24f)
                quadraticTo(w * 0.62f, h * 0.18f, w * 0.90f, h * 0.56f)
                quadraticTo(w * 0.64f, h * 0.54f, w * 0.74f, h * 0.74f)
                quadraticTo(w * 0.42f, h * 0.68f, w * 0.48f, h * 0.88f)
                quadraticTo(w * 0.18f, h * 0.66f, w * 0.12f, h * 0.24f)
                close()
            }
            drawPath(p, color)
        }

        VerifiedIconId.PHOENIX -> {
            val p = Path().apply {
                moveTo(cx, h * 0.14f)
                lineTo(w * 0.62f, h * 0.38f)
                lineTo(w * 0.92f, h * 0.28f)
                lineTo(w * 0.72f, h * 0.60f)
                lineTo(cx, h * 0.90f)
                lineTo(w * 0.28f, h * 0.60f)
                lineTo(w * 0.08f, h * 0.28f)
                lineTo(w * 0.38f, h * 0.38f)
                close()
            }
            drawPath(p, color)
        }

        else -> {
            drawCircle(color, radius = w * 0.42f, center = Offset(cx, cy))
            drawCheckCutout(color = Color.Black.copy(alpha = 0.65f), stroke = stroke)
        }
    }
}

private fun DrawScope.drawCheckCutout(color: Color, stroke: Float) {
    val w = size.width
    val h = size.height
    val check = Path().apply {
        moveTo(w * 0.28f, h * 0.52f)
        lineTo(w * 0.44f, h * 0.68f)
        lineTo(w * 0.73f, h * 0.35f)
    }
    drawPath(check, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun shieldPath(w: Float, h: Float): Path = Path().apply {
    moveTo(w * 0.50f, h * 0.08f)
    lineTo(w * 0.86f, h * 0.22f)
    lineTo(w * 0.82f, h * 0.56f)
    quadraticTo(w * 0.76f, h * 0.80f, w * 0.50f, h * 0.92f)
    quadraticTo(w * 0.24f, h * 0.80f, w * 0.18f, h * 0.56f)
    lineTo(w * 0.14f, h * 0.22f)
    close()
}

private fun polygonPath(
    cx: Float,
    cy: Float,
    radius: Float,
    sides: Int,
    rotationOffsetDeg: Float,
): Path {
    val path = Path()
    for (i in 0 until sides) {
        val rad = Math.toRadians((rotationOffsetDeg + i * (360f / sides)).toDouble())
        val x = cx + (cos(rad) * radius).toFloat()
        val y = cy + (sin(rad) * radius).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun starPath(
    cx: Float,
    cy: Float,
    outerR: Float,
    innerR: Float,
    points: Int,
): Path {
    val path = Path()
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = (i * PI / points) - PI / 2.0
        val x = cx + (cos(angle) * r).toFloat()
        val y = cy + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

@Composable
fun AdminPresenceDot(
    style: AdminIdentityStyle,
    modifier: Modifier = Modifier,
    size: Dp = 7.dp,
    animate: Boolean = true,
) {
    if (style.resolvedPresence == PresenceStyle.OFF) return
    val defaultEmerald = KoriPalette.BadgeEmerald
    val dotColor = remember(style.presenceColorHex, defaultEmerald) {
        parseIdentityHex(style.presenceColorHex, defaultEmerald)
    }
    val reducedMotion = com.example.ui.theme.LocalAppDesign.current.reducedMotion
    val pulsing = animate && !reducedMotion && style.resolvedPresence == PresenceStyle.PULSING_DOT
    val alphaAnim = if (pulsing) {
        val tr = rememberInfiniteTransition(label = "presence_pulse")
        tr.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "presence_alpha",
        ).value
    } else {
        1f
    }
    Box(
        modifier = modifier
            .size(size)
            .alpha(alphaAnim)
            .clip(CircleShape)
            .background(dotColor),
    )
}

@Composable
fun AdminStaffTitleChip(
    style: AdminIdentityStyle,
    modifier: Modifier = Modifier,
) {
    val text = style.staffTitle.trim()
    if (text.isEmpty()) return
    val defaultAmber = KoriPalette.BadgeAmber
    val accent = remember(style.staffTitleHex, defaultAmber) {
        parseIdentityHex(style.staffTitleHex, defaultAmber)
    }
    when (style.resolvedTitleStyle) {
        StaffTitleStyle.SOLID_PILL -> {
            Surface(
                modifier = modifier,
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.22f),
                border = BorderStroke(0.75.dp, accent.copy(alpha = 0.45f)),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        StaffTitleStyle.METALLIC_OUTLINE -> {
            Surface(
                modifier = modifier,
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.35f),
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.horizontalGradient(listOf(accent, Color.White.copy(alpha = 0.65f), accent)),
                ),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        StaffTitleStyle.MINIMAL_TEXT -> {
            Text(
                text = text.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.8.sp),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier,
            )
        }
    }
}

@Composable
fun resolveAdminCardBorderStroke(
    style: AdminIdentityStyle,
    defaultBorder: Color,
    defaultWidth: Dp = 0.75.dp,
): BorderStroke {
    val c1 = parseIdentityHex(style.cardBorderHex, KoriPalette.BadgeAmber)
    val c2 = parseIdentityHex(style.cardBorderSecondaryHex, Color(0xFF5BD5FF))
    return when (style.resolvedCardBorder) {
        CardBorderStyle.DEFAULT -> BorderStroke(defaultWidth, defaultBorder)
        CardBorderStyle.GOLD_METALLIC -> BorderStroke(
            width = 1.35.dp,
            brush = Brush.linearGradient(
                listOf(c1, Color(0xFFFFF3C4), c1, c1.copy(alpha = 0.55f)),
            ),
        )
        CardBorderStyle.PRISMATIC_GLASS -> BorderStroke(
            width = 1.25.dp,
            brush = Brush.linearGradient(
                listOf(c1, Color.White.copy(alpha = 0.75f), c2, c1.copy(alpha = 0.50f)),
            ),
        )
        CardBorderStyle.DUAL_GRADIENT -> BorderStroke(
            width = 1.35.dp,
            brush = Brush.horizontalGradient(listOf(c1, c2)),
        )
        CardBorderStyle.SUBTLE_NEON -> BorderStroke(
            width = 1.2.dp,
            color = c1.copy(alpha = 0.78f),
        )
        CardBorderStyle.DOUBLE_LINE -> BorderStroke(
            width = 1.8.dp,
            brush = Brush.verticalGradient(listOf(c1.copy(alpha = 0.85f), c2.copy(alpha = 0.45f))),
        )
    }
}
