package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.EconomyConfig
import com.example.domain.model.PointsEconomySummary
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

@Composable
fun PointsProgressDialog(
    economy: PointsEconomySummary,
    economyConfig: EconomyConfig,
    ownedCount: Int,
    totalCount: Int,
    onDismiss: () -> Unit,
    onOpenStore: (() -> Unit)? = null,
    onOpenEconomyHub: (() -> Unit)? = null,
) {
    val presetTheme = LocalArcticTheme.current
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    val targetDailyFraction = if (economy.dailyEarnedCap > 0) {
        (economy.dailyEarnedPoints.toFloat() / economy.dailyEarnedCap.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedBalance by animateIntAsState(
        targetValue = if (revealed) economy.availablePoints else 0,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "points_popup_balance",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = if (revealed) targetDailyFraction else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "points_popup_daily_progress",
    )

    val activityEarned = maxOf(
        economy.lifetimeActivityEarned,
        economy.earnedFromEpisodes + economy.earnedFromCompleted + economy.earnedFromSaved,
    )
    val dailyComplete = economy.dailyEarnedCap > 0 && economy.dailyEarnedPoints >= economy.dailyEarnedCap
    val accentBarColor = if (dailyComplete) KoriPalette.BadgeAmber else presetTheme.primaryAccent
    val cardShape = RoundedCornerShape(28.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .testTag("points_progress_dialog"),
                shape = cardShape,
                color = presetTheme.glassSurfaceElevated.copy(alpha = 0.96f),
                border = BorderStroke(
                    1.2.dp,
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.24f),
                            KoriPalette.BadgeAmber.copy(alpha = 0.36f),
                            presetTheme.glassBorder.copy(alpha = 0.55f),
                        ),
                    ),
                ),
                shadowElevation = 24.dp,
            ) {
                val badgeAmber = KoriPalette.BadgeAmber
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        badgeAmber.copy(alpha = 0.16f),
                                        Color.Transparent,
                                    ),
                                    center = Offset(size.width * 0.5f, 0f),
                                    radius = size.width * 0.72f,
                                ),
                                center = Offset(size.width * 0.5f, 0f),
                                radius = size.width * 0.72f,
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        presetTheme.primaryAccent.copy(alpha = 0.10f),
                                        Color.Transparent,
                                    ),
                                    center = Offset(size.width * 0.9f, size.height * 0.95f),
                                    radius = size.width * 0.65f,
                                ),
                                center = Offset(size.width * 0.9f, size.height * 0.95f),
                                radius = size.width * 0.65f,
                            )
                        }
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "RESUMEN DE PUNTOS",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                                fontWeight = FontWeight.Bold,
                                color = KoriPalette.BadgeAmber,
                            )
                            Text(
                                text = "Balance y progreso",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = KoriPalette.TextPrimary,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = presetTheme.primaryAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.34f)),
                            ) {
                                Text(
                                    text = "$ownedCount/$totalCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = presetTheme.primaryAccent,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("points_popup_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar resumen de puntos",
                                    tint = KoriPalette.TextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    // Hero balance centerpiece
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        KoriPalette.BadgeAmber.copy(alpha = 0.14f),
                                        presetTheme.glassSurface.copy(alpha = 0.58f),
                                        presetTheme.primaryAccent.copy(alpha = 0.10f),
                                    ),
                                ),
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        KoriPalette.BadgeAmber.copy(alpha = 0.42f),
                                        Color.White.copy(alpha = 0.14f),
                                        presetTheme.primaryAccent.copy(alpha = 0.30f),
                                    ),
                                ),
                                shape = RoundedCornerShape(22.dp),
                            )
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    KoriPalette.BadgeAmber.copy(alpha = 0.32f),
                                                    KoriPalette.BadgeAmber.copy(alpha = 0.08f),
                                                ),
                                            ),
                                        )
                                        .border(
                                            width = 1.2.dp,
                                            color = KoriPalette.BadgeAmber.copy(alpha = 0.58f),
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stars,
                                        contentDescription = null,
                                        tint = KoriPalette.BadgeAmber,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    val isNegative = animatedBalance < 0
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "$animatedBalance",
                                            style = MaterialTheme.typography.headlineLarge.copy(
                                                fontSize = 36.sp,
                                                lineHeight = 38.sp,
                                            ),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isNegative) KoriPalette.ErrorRed else KoriPalette.TextPrimary,
                                        )
                                        Text(
                                            text = "pts",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isNegative) KoriPalette.ErrorRed else KoriPalette.BadgeAmber,
                                            modifier = Modifier.padding(bottom = 4.dp),
                                        )
                                    }
                                    if (economy.penaltyPoints > 0) {
                                        Text(
                                            text = "Penalización aplicada: -${economy.penaltyPoints} pts",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = KoriPalette.ErrorRed,
                                        )
                                    }
                                    Text(
                                        text = "Disponibles para la tienda",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.TextSecondary,
                                    )
                                }
                            }

                            if (economyConfig.multiplierActive && economyConfig.effectiveMultiplier > 1.0f) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = KoriPalette.BadgeEmerald.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, KoriPalette.BadgeEmerald.copy(alpha = 0.45f)),
                                ) {
                                    Text(
                                        text = "x${String.format("%.1f", economyConfig.effectiveMultiplier)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = KoriPalette.BadgeEmerald,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Daily limit progress block
                    if (economy.dailyEarnedCap > 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(presetTheme.glassSurface.copy(alpha = 0.56f))
                                .border(1.dp, presetTheme.glassBorder.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TrendingUp,
                                        contentDescription = null,
                                        tint = accentBarColor,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Progreso de hoy",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = KoriPalette.TextPrimary,
                                    )
                                }
                                Text(
                                    text = "${economy.dailyEarnedPoints} / ${economy.dailyEarnedCap} pts",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accentBarColor,
                                    modifier = Modifier.testTag("points_popup_daily_label"),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(presetTheme.glassSurfaceElevated),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animatedProgress)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = if (dailyComplete) {
                                                    listOf(KoriPalette.BadgeAmber, KoriPalette.BadgeEmerald)
                                                } else {
                                                    listOf(presetTheme.primaryAccent, KoriPalette.BadgePurple)
                                                },
                                            ),
                                        ),
                                )
                            }

                            Text(
                                text = if (dailyComplete) {
                                    "Límite diario completado. Vuelve mañana para seguir sumando."
                                } else {
                                    "Aún puedes ganar ${economy.dailyRemainingPoints} pts hoy con actividad."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextSecondary,
                            )
                        }
                    }

                    // Breakdown grid
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Desglose de cuenta",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = KoriPalette.TextSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PointsMetricTile(
                                icon = Icons.Rounded.PlayCircleOutline,
                                label = "Actividad",
                                value = "+$activityEarned",
                                accent = presetTheme.primaryAccent,
                                modifier = Modifier.weight(1f),
                            )
                            PointsMetricTile(
                                icon = Icons.Rounded.Stars,
                                label = "Bienvenida",
                                value = "+${economy.welcomeBonus}",
                                accent = KoriPalette.BadgeCyan,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PointsMetricTile(
                                icon = Icons.Rounded.CardGiftcard,
                                label = "Bonus",
                                value = "+${economy.bonusPoints}",
                                accent = KoriPalette.BadgeAmber,
                                modifier = Modifier.weight(1f),
                            )
                            PointsMetricTile(
                                icon = Icons.Rounded.ConfirmationNumber,
                                label = "Canjes",
                                value = "+${economy.redeemedBonusPoints}",
                                accent = KoriPalette.BadgePurple,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PointsMetricTile(
                                icon = Icons.Rounded.TrendingUp,
                                label = "Total ganado",
                                value = "${economy.totalEarned}",
                                accent = KoriPalette.BadgeEmerald,
                                modifier = Modifier.weight(1f),
                            )
                            PointsMetricTile(
                                icon = Icons.Rounded.ShoppingBag,
                                label = "Gastado",
                                value = if (economy.spentPoints > 0) "-${economy.spentPoints}" else "0",
                                accent = if (economy.spentPoints > 0) KoriPalette.ErrorRed else KoriPalette.TextMuted,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Earn rates pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EarnRatePill(
                            icon = Icons.Rounded.PlayCircleOutline,
                            text = "+${economyConfig.effectiveEpisodeReward}/ep",
                            modifier = Modifier.weight(1f),
                        )
                        EarnRatePill(
                            icon = Icons.Rounded.TaskAlt,
                            text = "+${economyConfig.pointsPerCompletedTitle}/serie",
                            modifier = Modifier.weight(1f),
                        )
                        EarnRatePill(
                            icon = Icons.Rounded.BookmarkAdded,
                            text = "+${economyConfig.pointsPerSavedTitle}/lista",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Footer actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .then(if (onOpenStore == null) Modifier.fillMaxWidth() else Modifier)
                                .testTag("points_popup_dismiss_button"),
                        ) {
                            Text(
                                text = "Cerrar",
                                color = KoriPalette.TextSecondary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        if (onOpenEconomyHub != null) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = onOpenEconomyHub,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("points_popup_open_economy_button"),
                            ) {
                                Text(
                                    text = "Prestigio",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (onOpenStore != null) {
                            Button(
                                onClick = onOpenStore,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = presetTheme.primaryAccent,
                                    contentColor = presetTheme.onPrimaryAccent,
                                ),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("points_popup_open_store_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Storefront,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = "Tienda",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PointsMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(presetTheme.glassSurface.copy(alpha = 0.52f))
            .border(1.dp, presetTheme.glassBorder.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = KoriPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = KoriPalette.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EarnRatePill(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = presetTheme.glassSurface.copy(alpha = 0.44f),
        border = BorderStroke(1.dp, presetTheme.glassBorder.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = presetTheme.primaryAccent,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.SemiBold,
                color = KoriPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
