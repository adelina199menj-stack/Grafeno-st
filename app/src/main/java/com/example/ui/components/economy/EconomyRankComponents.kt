package com.example.ui.components.economy

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EconomyLedgerEntry
import com.example.domain.model.economy.RankProgress
import com.example.domain.model.economy.SeasonLevelProgress
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledCard
import com.example.ui.theme.TintedIconBadge
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun parseEconomyHex(hex: String, fallback: Color = Color(0xFF38BDF8)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

private val pointFormatterLocal: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
    NumberFormat.getIntegerInstance(Locale("es", "ES"))
}

fun formatEconomyPoints(value: Int): String =
    pointFormatterLocal.get()?.format(value.toLong()) ?: value.toString()

fun formatEconomyDate(timeMs: Long): String {
    if (timeMs <= 0L) return "Reciente"
    val fmt = SimpleDateFormat("dd MMM · HH:mm", Locale("es", "ES"))
    return fmt.format(Date(timeMs))
}

fun formatCountdown(remainingMs: Long): String {
    if (remainingMs <= 0L) return "Finalizada"
    val totalSec = remainingMs / 1_000L
    val days = totalSec / 86_400L
    val hours = (totalSec % 86_400L) / 3_600L
    val mins = (totalSec % 3_600L) / 60L
    return when {
        days > 0L -> "${days}d ${hours}h"
        hours > 0L -> "${hours}h ${mins}m"
        else -> "${mins}m ${totalSec % 60L}s"
    }
}

/**
 * Resolves semantic accent color for an [EconomicRank] with WCAG-friendly contrast
 * across Light/Dark modes and all three visual styles.
 */
@Composable
fun rankAccentColor(rank: EconomicRank): Color {
    val c = LocalAppDesign.current.colors
    return when (rank) {
        EconomicRank.BRONCE -> if (LocalAppDesign.current.isDark) Color(0xFFE09F63) else Color(0xFF9A5518)
        EconomicRank.PLATA -> if (LocalAppDesign.current.isDark) Color(0xFFCBD5E1) else Color(0xFF475569)
        EconomicRank.ORO -> c.badgeAmber
        EconomicRank.PLATINO -> c.badgeCyan
        EconomicRank.ELITE -> c.badgePurple
    }
}

@Composable
fun EconomyAnimatedProgressBar(
    progress: Float,
    color: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 7.dp,
) {
    val design = LocalAppDesign.current
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "economy_progress_bar",
    )
    val barShape = if (design.style == AppVisualStyle.NEOBRUTALISM) RoundedCornerShape(3.dp) else CircleShape
    val trackColor = if (design.style == AppVisualStyle.NEOBRUTALISM) {
        design.colors.surfaceContainerHigh
    } else {
        design.colors.dividerSubtle.copy(alpha = if (design.isDark) 0.55f else 0.7f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(barShape)
            .background(trackColor, barShape)
            .then(
                if (design.style == AppVisualStyle.NEOBRUTALISM) {
                    Modifier.border(1.5.dp, design.colors.border, barShape)
                } else {
                    Modifier
                },
            ),
    ) {
        if (animated > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .height(height)
                    .clip(barShape)
                    .background(color, barShape),
            )
        }
    }
}

@Composable
fun EconomicRankBadge(
    rank: EconomicRank,
    label: String = rank.displayName,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val accent = rankAccentColor(rank)
    val badgeShape = design.shapes.chip
    val borderWidth = if (design.style == AppVisualStyle.NEOBRUTALISM) 1.8.dp else 1.dp
    val borderBrush = if (design.style == AppVisualStyle.NEOBRUTALISM) {
        Brush.linearGradient(listOf(design.colors.border, design.colors.border))
    } else {
        Brush.horizontalGradient(listOf(accent.copy(alpha = 0.72f), accent.copy(alpha = 0.42f)))
    }
    Surface(
        modifier = modifier,
        shape = badgeShape,
        color = accent.copy(alpha = if (design.isDark) 0.18f else 0.14f),
        border = BorderStroke(borderWidth, borderBrush),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = if (rank == EconomicRank.ELITE) Icons.Rounded.WorkspacePremium else Icons.Rounded.Shield,
                contentDescription = "Rango $label",
                tint = accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CompactRankChip(
    rank: EconomicRank,
    rankLabel: String = rank.displayName,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val accent = rankAccentColor(rank)
    val chipShape = design.shapes.badge
    Surface(
        modifier = modifier,
        shape = chipShape,
        color = accent.copy(alpha = if (design.isDark) 0.16f else 0.13f),
        border = BorderStroke(
            width = if (design.style == AppVisualStyle.NEOBRUTALISM) 1.5.dp else 0.75.dp,
            color = if (design.style == AppVisualStyle.NEOBRUTALISM) design.colors.border else accent.copy(alpha = 0.5f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MilitaryTech,
                contentDescription = "Rango $rankLabel",
                tint = accent,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = rankLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 12.sp,
                ),
                color = accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ThreeDimensionEconomyCard(
    availablePoints: Int,
    rankProgress: RankProgress,
    showBalance: Boolean = true,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val accent = rankAccentColor(rankProgress.rank)

    val animAvailable by animateIntAsState(
        targetValue = availablePoints.coerceAtLeast(0),
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "econ_available_pts",
    )
    val animLifetime by animateIntAsState(
        targetValue = rankProgress.lifetimePoints.coerceAtLeast(0),
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "econ_lifetime_pts",
    )
    val animPrestige by animateIntAsState(
        targetValue = rankProgress.prestigeScore.coerceAtLeast(0),
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "econ_prestige_pts",
    )

    StyledCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                        text = "Economía de prestigio",
                        style = MaterialTheme.typography.labelMedium,
                        color = design.colors.textSecondary,
                    )
                    Text(
                        text = rankProgress.fullLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = design.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                EconomicRankBadge(
                    rank = rankProgress.rank,
                    label = rankProgress.fullLabel,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DimensionMetricTile(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    label = "Disponibles",
                    value = if (showBalance) formatEconomyPoints(animAvailable) else "Privado",
                    accent = design.colors.badgeCyan,
                    modifier = Modifier.weight(1f),
                )
                DimensionMetricTile(
                    icon = Icons.Rounded.Timeline,
                    label = "Históricos",
                    value = formatEconomyPoints(animLifetime),
                    accent = accent,
                    modifier = Modifier.weight(1f),
                )
                DimensionMetricTile(
                    icon = Icons.Rounded.WorkspacePremium,
                    label = "Prestigio",
                    value = formatEconomyPoints(animPrestige),
                    accent = design.colors.badgePurple,
                    modifier = Modifier.weight(1f),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (rankProgress.isMaxTier) {
                            "Rango máximo alcanzado"
                        } else {
                            "Siguiente: ${formatEconomyPoints(rankProgress.nextTierTarget ?: 0)} pts históricos"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = design.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!rankProgress.isMaxTier) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Faltan ${formatEconomyPoints(rankProgress.pointsToNextTier)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = accent,
                            maxLines = 1,
                        )
                    }
                }
                EconomyAnimatedProgressBar(
                    progress = rankProgress.progressFraction,
                    color = accent,
                    reduceMotion = reduceMotion,
                    height = 7.dp,
                )
            }
        }
    }
}

@Composable
private fun DimensionMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val tileShape = design.shapes.cardCompact
    Surface(
        modifier = modifier,
        shape = tileShape,
        color = design.colors.surfaceElevated.copy(
            alpha = if (design.style == AppVisualStyle.GLASSMORPHISM) 0.65f else 1f,
        ),
        border = BorderStroke(
            width = if (design.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 0.75.dp,
            color = if (design.style == AppVisualStyle.NEOBRUTALISM) design.colors.border else design.colors.dividerSubtle,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = design.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = design.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SeasonProgressBanner(
    seasonName: String,
    seasonAccentHex: String,
    progress: SeasonLevelProgress,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val accent = remember(seasonAccentHex, design.colors.badgeCyan) {
        parseEconomyHex(seasonAccentHex, design.colors.badgeCyan)
    }
    val levelShape = if (design.style == AppVisualStyle.NEOBRUTALISM) design.shapes.badge else CircleShape
    StyledCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(levelShape)
                    .background(accent.copy(alpha = if (design.isDark) 0.18f else 0.14f))
                    .border(
                        width = if (design.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 1.5.dp,
                        color = if (design.style == AppVisualStyle.NEOBRUTALISM) design.colors.border else accent.copy(alpha = 0.65f),
                        shape = levelShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "N${progress.level}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = accent,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = seasonName,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = design.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${formatEconomyPoints(progress.seasonPoints)} / ${formatEconomyPoints(progress.nextLevelPoints)} pts",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = accent,
                        maxLines = 1,
                    )
                }
                EconomyAnimatedProgressBar(
                    progress = progress.progressFraction,
                    color = accent,
                    reduceMotion = reduceMotion,
                    height = 6.dp,
                )
            }
        }
    }
}

@Composable
fun LedgerEntryRow(
    entry: EconomyLedgerEntry,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val isCredit = entry.isCredit
    val tint = if (isCredit) design.colors.badgeEmerald else design.colors.badgeAmber
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TintedIconBadge(
            icon = if (isCredit) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
            tint = tint,
            contentDescription = if (isCredit) "Ingreso" else "Gasto",
            size = 38.dp,
            cornerRadius = 10.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.note.ifBlank { entry.type.displayName },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = design.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${entry.type.displayName} · ${formatEconomyDate(entry.createdAtMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = design.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = "${if (isCredit) "+" else ""}${formatEconomyPoints(entry.amountDelta)}",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
fun EconomyCountdownChip(
    remainingMs: Long,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val accent = when {
        remainingMs <= 0L -> design.colors.textMuted
        remainingMs < 3_600_000L -> design.colors.errorRed
        else -> design.colors.badgeCyan
    }
    Surface(
        modifier = modifier,
        shape = design.shapes.chip,
        color = accent.copy(alpha = if (design.isDark) 0.16f else 0.13f),
        border = if (design.style == AppVisualStyle.NEOBRUTALISM) {
            BorderStroke(1.5.dp, design.colors.border)
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = "Tiempo restante",
                tint = accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = formatCountdown(remainingMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun EconomyEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    StyledCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TintedIconBadge(
                icon = icon,
                tint = design.colors.textSecondary,
                contentDescription = null,
                size = 48.dp,
                cornerRadius = 14.dp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = design.colors.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = design.colors.textSecondary,
            )
        }
    }
}
