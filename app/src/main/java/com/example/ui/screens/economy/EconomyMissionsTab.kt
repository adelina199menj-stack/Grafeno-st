package com.example.ui.screens.economy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EvaluatedMission
import com.example.ui.components.economy.EconomyAnimatedProgressBar
import com.example.ui.components.economy.EconomyEmptyState
import com.example.ui.components.economy.formatEconomyPoints
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledButton
import com.example.ui.theme.StyledCard
import com.example.ui.theme.StyledPill

@Composable
fun EconomyMissionsTab(
    missions: List<EvaluatedMission>,
    isBusy: Boolean,
    isSignedIn: Boolean,
    reduceMotion: Boolean,
    contentPadding: PaddingValues,
    onClaim: (EvaluatedMission) -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val sortedMissions = remember(missions) {
        missions.sortedBy {
            when {
                it.canClaim -> 0
                !it.claimed -> 1
                else -> 2
            }
        }
    }
    val readyCount = remember(missions) { missions.count { it.canClaim } }
    val activeCount = remember(missions) { missions.count { !it.canClaim && !it.claimed } }
    val claimedCount = remember(missions) { missions.count { it.claimed } }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "missions_header") {
            Column(
                modifier = Modifier.padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Misiones y contratos",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = design.colors.textPrimary,
                )
                Text(
                    text = "Recompensas por participación real, colecciones y eventos. Sin incentivos de spam.",
                    style = MaterialTheme.typography.bodySmall,
                    color = design.colors.textSecondary,
                )
                if (missions.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        StyledPill(
                            label = if (readyCount == 1) "1 lista" else "$readyCount listas",
                            selected = readyCount > 0,
                            accentColor = design.colors.badgeEmerald,
                        )
                        StyledPill(
                            label = "$activeCount en curso",
                            selected = false,
                        )
                        StyledPill(
                            label = "$claimedCount hechas",
                            selected = false,
                        )
                    }
                }
            }
        }

        if (sortedMissions.isEmpty()) {
            item(key = "missions_empty") {
                EconomyEmptyState(
                    icon = Icons.Rounded.TaskAlt,
                    title = "No hay misiones activas",
                    subtitle = "Vuelve más tarde para nuevos contratos de temporada.",
                )
            }
        } else {
            items(sortedMissions, key = { "${it.definition.missionId}_${it.periodKey}" }) { item ->
                val def = item.definition
                val accent = when {
                    item.claimed -> design.colors.textMuted
                    item.canClaim -> design.colors.badgeEmerald
                    else -> design.colors.primaryAccent
                }
                StyledCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = when {
                        design.style == AppVisualStyle.NEOBRUTALISM -> design.colors.border
                        item.canClaim -> design.colors.badgeEmerald.copy(alpha = 0.58f)
                        else -> design.colors.border
                    },
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        shape = design.shapes.badge,
                                        color = accent.copy(alpha = if (design.isDark) 0.18f else 0.14f),
                                        border = if (design.style == AppVisualStyle.NEOBRUTALISM) {
                                            BorderStroke(1.5.dp, design.colors.border)
                                        } else {
                                            null
                                        },
                                    ) {
                                        Text(
                                            text = def.period.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = accent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                    if (def.minRankRequired != EconomicRank.BRONCE) {
                                        Surface(
                                            shape = design.shapes.badge,
                                            color = if (item.isLockedByRank) {
                                                design.colors.badgeAmber.copy(alpha = 0.18f)
                                            } else {
                                                design.colors.badgePurple.copy(alpha = 0.16f)
                                            },
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                if (item.isLockedByRank) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Lock,
                                                        contentDescription = "Rango requerido",
                                                        tint = design.colors.badgeAmber,
                                                        modifier = Modifier.size(11.dp),
                                                    )
                                                }
                                                Text(
                                                    text = "${def.minRankRequired.displayName}+",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (item.isLockedByRank) design.colors.badgeAmber else design.colors.badgePurple,
                                                )
                                            }
                                        }
                                    }
                                    if (def.isPreview) {
                                        Surface(
                                            shape = design.shapes.badge,
                                            color = design.colors.surfaceElevated,
                                        ) {
                                            Text(
                                                text = "Vista previa",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = design.colors.textSecondary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = def.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = design.colors.textPrimary,
                                )
                                Text(
                                    text = def.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = design.colors.textSecondary,
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.padding(start = 8.dp),
                            ) {
                                Text(
                                    text = "+${formatEconomyPoints(item.effectiveRewardPoints)} pts",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = design.colors.badgeEmerald,
                                )
                                if (item.effectiveRewardPoints != def.rewardPoints) {
                                    Text(
                                        text = "base ${formatEconomyPoints(def.rewardPoints)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            textDecoration = TextDecoration.LineThrough,
                                        ),
                                        color = design.colors.textMuted,
                                    )
                                }
                                if (item.effectiveSeasonPoints > 0) {
                                    Text(
                                        text = "+${item.effectiveSeasonPoints} temp.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = design.colors.textSecondary,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            EconomyAnimatedProgressBar(
                                progress = item.progressFraction,
                                color = accent,
                                reduceMotion = reduceMotion,
                                height = 6.dp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${item.currentProgress}/${item.targetCount}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = design.colors.textSecondary,
                            )
                        }

                        when {
                            item.claimed -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Reclamada",
                                        tint = design.colors.badgeEmerald,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Recompensa reclamada",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = design.colors.badgeEmerald,
                                    )
                                }
                            }
                            item.isLockedByRank -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Bloqueada por rango",
                                        tint = design.colors.badgeAmber,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Desbloquea al alcanzar rango ${def.minRankRequired.displayName} (${formatEconomyPoints(def.minRankRequired.minLifetimePoints)} pts históricos).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = design.colors.badgeAmber,
                                    )
                                }
                            }
                            def.isPreview -> {
                                Text(
                                    text = "Misión de ejemplo en vista previa · Pendiente de publicación por administración.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = design.colors.textMuted,
                                )
                            }
                            item.canClaim -> {
                                StyledButton(
                                    onClick = { onClaim(item) },
                                    enabled = !isBusy && isSignedIn,
                                    containerColor = design.colors.badgeEmerald,
                                    contentColor = if (design.isDark) design.colors.bgBottom else design.colors.onPrimaryAccent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("econ_claim_${def.missionId}"),
                                ) {
                                    Text(
                                        text = if (isSignedIn) "Reclamar +${formatEconomyPoints(item.effectiveRewardPoints)} pts" else "Inicia sesión para reclamar",
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            else -> {
                                Text(
                                    text = "Completa ${def.targetCount} ${def.triggerType.unitLabel} para desbloquear",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = design.colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
