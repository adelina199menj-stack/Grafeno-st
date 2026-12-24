package com.example.ui.screens.admin.economy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.economy.EconomyAdjustmentAction
import com.example.domain.model.economy.EconomyAdjustmentRecord
import com.example.domain.model.economy.EconomyInflationMetrics
import com.example.domain.model.economy.InflationHealth
import com.example.domain.model.economy.PointGiftRecord
import com.example.ui.components.economy.formatEconomyDate
import com.example.ui.components.economy.formatEconomyPoints
import com.example.ui.theme.GlassCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalAppDesign

@Composable
fun AdminEconomyMetricsSection(
    metrics: EconomyInflationMetrics,
    flaggedGifts: List<PointGiftRecord>,
    adjustments: List<EconomyAdjustmentRecord>,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val healthColor = when (metrics.health) {
        InflationHealth.BALANCED -> Color(0xFF22C55E)
        InflationHealth.EXPANSIVE -> Color(0xFFF59E0B)
        InflationHealth.HIGH_INFLATION -> Color(0xFFEF4444)
        InflationHealth.DEFLATIONARY -> Color(0xFF38BDF8)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            borderColor = healthColor.copy(alpha = 0.45f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Analytics,
                            contentDescription = "Salud económica",
                            tint = healthColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Salud e inflación",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = design.colors.textPrimary,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = healthColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, healthColor.copy(alpha = 0.55f)),
                    ) {
                        Text(
                            text = metrics.health.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = healthColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricBox("Emitidos", formatEconomyPoints(metrics.totalLifetimeEmitted.toInt()), Color(0xFF38BDF8), Modifier.weight(1f))
                    MetricBox("Circulante", formatEconomyPoints(metrics.totalCirculatingBalance.toInt()), Color(0xFFA78BFA), Modifier.weight(1f))
                    MetricBox("Quemados", formatEconomyPoints(metrics.totalBurnedEstimated.toInt()), Color(0xFFF59E0B), Modifier.weight(1f))
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Tasa de quema (salidas / emisión)",
                            style = MaterialTheme.typography.labelSmall,
                            color = design.colors.textSecondary,
                        )
                        Text(
                            text = "${(metrics.burnRatio * 100f).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = healthColor,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { metrics.burnRatio.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp)),
                        color = healthColor,
                        trackColor = design.colors.dividerSubtle.copy(alpha = 0.4f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Cuentas activas: ${metrics.totalUsersTracked}",
                        style = MaterialTheme.typography.labelSmall,
                        color = design.colors.textSecondary,
                    )
                    val avgLifetime = if (metrics.totalUsersTracked > 0) {
                        (metrics.totalLifetimeEmitted / metrics.totalUsersTracked).toInt()
                    } else 0
                    Text(
                        text = "Prom. histórico: ${formatEconomyPoints(avgLifetime)} pts",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = design.colors.textSecondary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricBox("CPI", "${metrics.marketState.cpiIndexPoints}", healthColor, Modifier.weight(1f))
                    MetricBox("Gini", String.format("%.2f", metrics.giniCoefficient), Color(0xFF38BDF8), Modifier.weight(1f))
                    MetricBox("Velocidad", String.format("%.2fx", metrics.velocityEstimate), Color(0xFFA78BFA), Modifier.weight(1f))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricBox("Top cuenta", "${(metrics.topHolderShare * 100f).toInt()}%", Color(0xFFF59E0B), Modifier.weight(1f))
                    MetricBox("Recomp.", String.format("%.2fx", metrics.marketState.rewardDampingMultiplier), Color(0xFF22C55E), Modifier.weight(1f))
                    MetricBox("P2P / Sub.", "${(metrics.marketState.p2pTransferFeeRate * 100f).toInt()}% / ${(metrics.marketState.auctionBuyerFeeRate * 100f).toInt()}%", Color(0xFF60A5FA), Modifier.weight(1f))
                }

                Text(
                    text = metrics.marketState.adminDiagnosis,
                    style = MaterialTheme.typography.labelSmall,
                    color = design.colors.textSecondary,
                )

                if (metrics.riskFlags.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = design.colors.errorRed.copy(alpha = 0.12f),
                        border = BorderStroke(0.75.dp, design.colors.errorRed.copy(alpha = 0.45f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Alertas de riesgo (${metrics.riskFlags.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = design.colors.errorRed,
                            )
                            metrics.riskFlags.forEach { flag ->
                                Text(
                                    text = "• $flag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = design.colors.textPrimary,
                                )
                            }
                        }
                    }
                }

                if (flaggedGifts.isNotEmpty()) {
                    Text(
                        text = "${flaggedGifts.size} regalo(s) marcado(s) por monto anómalo",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = design.colors.errorRed,
                    )
                }
            }
        }

        // Flagged P2P Gifts
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            borderColor = if (flaggedGifts.isNotEmpty()) design.colors.errorRed.copy(alpha = 0.45f) else design.colors.border,
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ReportProblem,
                        contentDescription = "Alertas antifraude",
                        tint = if (flaggedGifts.isNotEmpty()) design.colors.errorRed else design.colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Alertas de regalos P2P (${flaggedGifts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = design.colors.textPrimary,
                    )
                }
                if (flaggedGifts.isEmpty()) {
                    Text(
                        text = "Sin transferencias marcadas como anómalas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = design.colors.textSecondary,
                    )
                } else {
                    flaggedGifts.take(15).forEachIndexed { idx, gift ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${gift.senderName} → ${gift.receiverName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = design.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${gift.badgeType.label} · ${formatEconomyDate(gift.createdAtMs)}" +
                                        if (gift.feeBurned > 0) " · fee ${gift.feeBurned}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = design.colors.textSecondary,
                                )
                                if (gift.anomalyReason.isNotBlank()) {
                                    Text(
                                        text = gift.anomalyReason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = design.colors.errorRed,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Text(
                                text = "${formatEconomyPoints(gift.amountPoints)} pts",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = design.colors.errorRed,
                            )
                        }
                        if (idx < flaggedGifts.take(15).lastIndex) {
                            com.example.ui.theme.StyledDivider(color = design.colors.dividerSubtle.copy(alpha = 0.35f))
                        }
                    }
                }
            }
        }

        // Recent manual adjustments
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = "Historial de ajustes",
                        tint = design.colors.primaryAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Ajustes manuales recientes (${adjustments.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = design.colors.textPrimary,
                    )
                }
                if (adjustments.isEmpty()) {
                    Text(
                        text = "Aún no se han registrado emisiones ni quemas manuales.",
                        style = MaterialTheme.typography.bodySmall,
                        color = design.colors.textSecondary,
                    )
                } else {
                    adjustments.take(15).forEachIndexed { idx, adj ->
                        val isEmit = adj.action == EconomyAdjustmentAction.EMIT
                        val tint = if (isEmit) Color(0xFF22C55E) else design.colors.errorRed
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${adj.action.label} · ${adj.targetLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = design.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${adj.reason} · ${adj.actorLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = design.colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${if (isEmit) "+" else "-"}${formatEconomyPoints(adj.amount)} pts",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = tint,
                            )
                        }
                        if (idx < adjustments.take(15).lastIndex) {
                            com.example.ui.theme.StyledDivider(color = design.colors.dividerSubtle.copy(alpha = 0.35f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = design.colors.surfaceElevated.copy(alpha = 0.72f),
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = design.colors.textSecondary,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
                maxLines = 1,
            )
        }
    }
}
