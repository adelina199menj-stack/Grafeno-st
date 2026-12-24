package com.example.modo_dex.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.modo_dex.core.DexProfile
import com.example.modo_dex.core.DexSessionMode
import com.example.modo_dex.core.SmartDexTransitionController
import com.example.modo_dex.core.SmartDexTransitionPhase

private object DexTransitionTokens {
    val BackdropBase = Color(0xFF07060D)
    val GlassSurface = Color(0xE0110F1D)
    val VioletCore = Color(0xFF8B5CF6)
    val VioletSoft = Color(0xFFA78BFA)
    val VioletDeep = Color(0xFF4C1D95)
    val BorderGlow = Color(0x47A78BFA)
    val TextPrimary = Color(0xFFF5F3FF)
    val TextSecondary = Color(0xFFC4B5FD)
    val TrackColor = Color(0x33A78BFA)
}

/**
 * Full-screen Dark Glass + subtle violet overlay displayed strictly during Smart DeX
 * bidirectional transitions (Mobile <-> Compact / DeX / TV), including orientation stabilization.
 * Respects reduced-motion and low-RAM device flags by disabling infinite ambient motion and shadows.
 */
@Composable
fun DexTransitionOverlay(
    phase: SmartDexTransitionPhase,
    reducedMotion: Boolean,
    allowAmbientMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val request = phase.activeRequest ?: return
    val subtitle = remember(phase, request.targetMode) {
        when (phase) {
            is SmartDexTransitionPhase.AwaitingOrientation -> if (request.targetIsDex) {
                "Ajustando orientación horizontal…"
            } else {
                "Restaurando orientación móvil…"
            }
            else -> SmartDexTransitionController.subtitleFor(request.targetMode)
        }
    }
    val targetIcon = when (request.targetMode) {
        DexSessionMode.MobilePortrait -> Icons.Rounded.Smartphone
        is DexSessionMode.Active -> when (request.targetProfile) {
            DexProfile.TV_10FT -> Icons.Rounded.Tv
            DexProfile.LANDSCAPE_COMPACT -> Icons.Rounded.ScreenRotation
            else -> Icons.Rounded.DesktopWindows
        }
    }

    val overlayTargetAlpha = when (phase) {
        SmartDexTransitionPhase.Idle -> 0f
        is SmartDexTransitionPhase.AwaitingOrientation -> 0.96f
        is SmartDexTransitionPhase.Exiting -> 0.98f
        is SmartDexTransitionPhase.Loading -> 1f
        is SmartDexTransitionPhase.Entering -> 0f
    }
    val cardTargetAlpha = when (phase) {
        SmartDexTransitionPhase.Idle -> 0f
        is SmartDexTransitionPhase.AwaitingOrientation -> 1f
        is SmartDexTransitionPhase.Exiting -> 0.96f
        is SmartDexTransitionPhase.Loading -> 1f
        is SmartDexTransitionPhase.Entering -> 0f
    }
    val cardTargetScale = when (phase) {
        SmartDexTransitionPhase.Idle -> 0.96f
        is SmartDexTransitionPhase.AwaitingOrientation -> 0.99f
        is SmartDexTransitionPhase.Exiting -> 0.98f
        is SmartDexTransitionPhase.Loading -> 1f
        is SmartDexTransitionPhase.Entering -> 1.02f
    }

    val fadeSpec = if (reducedMotion) {
        snap<Float>()
    } else {
        tween<Float>(
            durationMillis = when (phase) {
                is SmartDexTransitionPhase.AwaitingOrientation -> 160
                is SmartDexTransitionPhase.Exiting -> 200
                is SmartDexTransitionPhase.Entering -> 240
                else -> 160
            },
            easing = FastOutSlowInEasing,
        )
    }
    val overlayAlpha by animateFloatAsState(
        targetValue = overlayTargetAlpha,
        animationSpec = fadeSpec,
        label = "dex_transition_overlay_alpha",
    )
    val cardAlpha by animateFloatAsState(
        targetValue = cardTargetAlpha,
        animationSpec = fadeSpec,
        label = "dex_transition_card_alpha",
    )
    val cardScale by animateFloatAsState(
        targetValue = cardTargetScale,
        animationSpec = fadeSpec,
        label = "dex_transition_card_scale",
    )

    val useLoopMotion = allowAmbientMotion && !reducedMotion
    val pulseFraction: Float
    val sweepFraction: Float
    if (useLoopMotion) {
        val infinite = rememberInfiniteTransition(label = "dex_transition_ambient")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dex_transition_pulse",
        )
        val s by infinite.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dex_transition_sweep",
        )
        pulseFraction = p
        sweepFraction = s
    } else {
        pulseFraction = 0.5f
        sweepFraction = 0.3f
    }

    val consumeInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("dex_transition_overlay")
            .graphicsLayer { alpha = overlayAlpha }
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        DexTransitionTokens.VioletDeep.copy(alpha = 0.28f + 0.08f * pulseFraction),
                        DexTransitionTokens.BackdropBase.copy(alpha = 0.96f),
                        DexTransitionTokens.BackdropBase,
                    ),
                ),
            )
            .clickable(
                interactionSource = consumeInteraction,
                indication = null,
                onClick = {},
            )
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "Preparando tu espacio. $subtitle"
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 380.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = cardAlpha
                    scaleX = cardScale
                    scaleY = cardScale
                },
            shape = RoundedCornerShape(28.dp),
            color = if (useLoopMotion) DexTransitionTokens.GlassSurface else DexTransitionTokens.BackdropBase,
            border = BorderStroke(1.dp, DexTransitionTokens.BorderGlow),
            shadowElevation = if (useLoopMotion) 20.dp else 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                DexTransitionTokens.VioletCore.copy(alpha = 0.10f),
                                Color.Transparent,
                                DexTransitionTokens.VioletDeep.copy(alpha = 0.12f),
                            ),
                        ),
                    )
                    .padding(horizontal = 28.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier.size(64.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val s = 0.92f + 0.12f * pulseFraction
                                scaleX = s
                                scaleY = s
                            }
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        DexTransitionTokens.VioletCore.copy(alpha = 0.34f),
                                        Color.Transparent,
                                    ),
                                ),
                                shape = CircleShape,
                            ),
                    )
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = DexTransitionTokens.VioletCore.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, DexTransitionTokens.VioletSoft.copy(alpha = 0.40f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = targetIcon,
                                contentDescription = null,
                                tint = DexTransitionTokens.VioletSoft,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    text = "Preparando tu espacio",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                    ),
                    color = DexTransitionTokens.TextPrimary,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DexTransitionTokens.TextSecondary.copy(alpha = 0.86f),
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(22.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(DexTransitionTokens.TrackColor),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(3.dp)
                            .graphicsLayer {
                                translationX = size.width * (sweepFraction * 1.55f)
                            }
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        DexTransitionTokens.VioletCore,
                                        DexTransitionTokens.VioletSoft,
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                }
            }
        }
    }
}
