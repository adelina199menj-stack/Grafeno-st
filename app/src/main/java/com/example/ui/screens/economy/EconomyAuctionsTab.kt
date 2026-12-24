package com.example.ui.screens.economy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.economy.AuctionBidRecord
import com.example.domain.model.economy.AuctionBidValidator
import com.example.domain.model.economy.AuctionListing
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EconomyPricingEngine
import com.example.domain.model.economy.MarketEconomyState
import com.example.domain.model.economy.RankGateValidator
import com.example.ui.components.economy.EconomyCountdownChip
import com.example.ui.components.economy.EconomyEmptyState
import com.example.ui.components.economy.formatEconomyDate
import com.example.ui.components.economy.formatEconomyPoints
import com.example.ui.components.economy.parseEconomyHex
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledButton
import com.example.ui.theme.StyledCard
import com.example.ui.theme.StyledDivider
import com.example.ui.theme.StyledOutlinedButton
import com.example.ui.theme.StyledPill
import kotlinx.coroutines.delay

@Composable
fun EconomyAuctionsTab(
    auctions: List<AuctionListing>,
    selectedAuctionBids: List<AuctionBidRecord>,
    selectedAuctionId: String,
    currentUserId: String,
    availableBalance: Int,
    minIncrementPercent: Float,
    marketState: MarketEconomyState = MarketEconomyState(),
    userRank: EconomicRank = EconomicRank.BRONCE,
    lifetimePoints: Int = userRank.minLifetimePoints,
    isSignedIn: Boolean,
    isBusy: Boolean,
    reduceMotion: Boolean,
    contentPadding: PaddingValues,
    onToggleBids: (String) -> Unit,
    onPlaceBid: (AuctionListing, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val hasUrgentAuction = remember(auctions, nowMs) {
        auctions.any { it.isOpenAt(nowMs) && it.remainingMs(nowMs) in 1L..60_000L }
    }
    LaunchedEffect(hasUrgentAuction) {
        val intervalMs = if (hasUrgentAuction) 1_000L else 15_000L
        while (true) {
            delay(intervalMs)
            nowMs = System.currentTimeMillis()
        }
    }

    val animDuration = if (reduceMotion) 0 else 200

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "auctions_header") {
            Column(
                modifier = Modifier.padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Subastas de edición limitada",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = design.colors.textPrimary,
                )
                Text(
                    text = "Si otra cuenta supera tu oferta, tus puntos en garantía se reembolsan automáticamente.",
                    style = MaterialTheme.typography.bodySmall,
                    color = design.colors.textSecondary,
                )
            }
        }

        if (auctions.isEmpty()) {
            item(key = "auctions_empty") {
                EconomyEmptyState(
                    icon = Icons.Rounded.Gavel,
                    title = "No hay subastas activas",
                    subtitle = "Las próximas subastas de cosméticos exclusivos aparecerán aquí.",
                )
            }
        } else {
            items(auctions, key = { it.auctionId }) { auction ->
                val accent = remember(auction.accentColorHex, design.colors.badgePurple) {
                    parseEconomyHex(auction.accentColorHex, design.colors.badgePurple)
                }
                val minNextBid = remember(auction, minIncrementPercent) {
                    AuctionBidValidator.computeMinNextBid(auction, minIncrementPercent)
                }
                var bidText by remember(auction.auctionId, minNextBid) {
                    mutableStateOf(minNextBid.toString())
                }
                val isLeading = auction.bidsCount > 0 && auction.highestBidderId == currentUserId
                val isRankLocked = !RankGateValidator.canAccess(userRank, auction.minRankRequired)
                val open = auction.isOpenAt(nowMs)
                val expanded = selectedAuctionId == auction.auctionId

                StyledCard(
                    modifier = Modifier.fillMaxWidth(),
                    selected = isLeading && open,
                    borderColor = when {
                        design.style == AppVisualStyle.NEOBRUTALISM -> design.colors.border
                        isLeading && open -> design.colors.badgeEmerald.copy(alpha = 0.65f)
                        isRankLocked -> design.colors.badgeAmber.copy(alpha = 0.45f)
                        else -> accent.copy(alpha = 0.36f)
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
                            verticalAlignment = Alignment.CenterVertically,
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
                                        text = "${auction.rarityLabel} · ${auction.status.label}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                                if (auction.minRankRequired != EconomicRank.BRONCE) {
                                    Surface(
                                        shape = design.shapes.badge,
                                        color = if (isRankLocked) {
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
                                            if (isRankLocked) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lock,
                                                    contentDescription = "Rango requerido",
                                                    tint = design.colors.badgeAmber,
                                                    modifier = Modifier.size(11.dp),
                                                )
                                            }
                                            Text(
                                                text = "${auction.minRankRequired.displayName}+",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isRankLocked) design.colors.badgeAmber else design.colors.badgePurple,
                                            )
                                        }
                                    }
                                }
                            }
                            if (auction.endsAtMs > 0L) {
                                EconomyCountdownChip(remainingMs = auction.remainingMs(nowMs))
                            }
                        }

                        Text(
                            text = auction.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = design.colors.textPrimary,
                        )
                        Text(
                            text = auction.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = design.colors.textSecondary,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = if (auction.bidsCount == 0) "Precio inicial" else "Oferta actual",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = design.colors.textSecondary,
                                )
                                Text(
                                    text = "${formatEconomyPoints(auction.currentBid)} pts",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = accent,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Mínima siguiente",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = design.colors.textSecondary,
                                )
                                Text(
                                    text = "${formatEconomyPoints(minNextBid)} pts",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = design.colors.textPrimary,
                                )
                            }
                        }

                        if (auction.bidsCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StyledPill(
                                    label = if (isLeading) "Vas ganando" else "Líder: ${auction.highestBidderName}",
                                    selected = isLeading,
                                    accentColor = if (isLeading) design.colors.badgeEmerald else accent,
                                )
                                Text(
                                    text = if (auction.bidsCount == 1) "1 oferta" else "${auction.bidsCount} ofertas",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = design.colors.textSecondary,
                                )
                            }
                        }

                        if (open && !isLeading) {
                            if (isRankLocked) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Subasta exclusiva",
                                        tint = design.colors.badgeAmber,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Subasta exclusiva para rango ${auction.minRankRequired.displayName} o superior (${formatEconomyPoints(auction.minRankRequired.minLifetimePoints)} pts históricos).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = design.colors.badgeAmber,
                                    )
                                }
                            } else {
                                val parsed = bidText.toIntOrNull() ?: 0
                                val bidQuote = remember(parsed, marketState, userRank, lifetimePoints) {
                                    EconomyPricingEngine.quoteAuctionBid(
                                        bidAmount = parsed,
                                        market = marketState,
                                        rank = userRank,
                                        lifetimePoints = lifetimePoints,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = bidText,
                                        onValueChange = { raw -> bidText = raw.filter { it.isDigit() }.take(7) },
                                        label = { Text("Tu oferta (mín. ${formatEconomyPoints(minNextBid)})") },
                                        singleLine = true,
                                        shape = design.shapes.input,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("econ_bid_input_${auction.auctionId}"),
                                    )
                                    StyledButton(
                                        onClick = { onPlaceBid(auction, parsed) },
                                        enabled = isSignedIn && !isBusy && parsed >= minNextBid && parsed <= availableBalance,
                                        modifier = Modifier.testTag("econ_bid_btn_${auction.auctionId}"),
                                    ) {
                                        Text("Ofertar", fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (bidQuote.feeBurned > 0 && parsed >= minNextBid) {
                                    val feePct = (bidQuote.feeRateApplied * 100f).toInt()
                                    val savings = if (bidQuote.rankDiscount > 0) " · ahorro rango -${formatEconomyPoints(bidQuote.rankDiscount)} pts" else ""
                                    Text(
                                        text = "Tasa de quema estimada al cierre: ~${formatEconomyPoints(bidQuote.feeBurned)} pts ($feePct%)$savings",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = design.colors.textSecondary,
                                    )
                                }
                                if (parsed > availableBalance) {
                                    Text(
                                        text = "Saldo insuficiente (${formatEconomyPoints(availableBalance)} pts disponibles).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = design.colors.errorRed,
                                    )
                                } else if (bidText != minNextBid.toString()) {
                                    StyledPill(
                                        label = "Usar mínima (${formatEconomyPoints(minNextBid)} pts)",
                                        selected = false,
                                        onClick = { bidText = minNextBid.toString() },
                                    )
                                }
                            }
                        }

                        StyledOutlinedButton(
                            onClick = { onToggleBids(auction.auctionId) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (expanded) "Ocultar historial de ofertas" else "Ver historial de ofertas",
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        AnimatedVisibility(
                            visible = expanded,
                            enter = fadeIn(tween(animDuration)) + expandVertically(tween(animDuration)),
                            exit = fadeOut(tween(animDuration)) + shrinkVertically(tween(animDuration)),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (selectedAuctionBids.isEmpty()) {
                                    Text(
                                        text = "Aún no hay ofertas registradas.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = design.colors.textSecondary,
                                    )
                                } else {
                                    val slice = selectedAuctionBids.take(10)
                                    slice.forEachIndexed { idx, bid ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "${bid.bidderName} · ${formatEconomyDate(bid.createdAtMs)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = design.colors.textSecondary,
                                            )
                                            Text(
                                                text = "${formatEconomyPoints(bid.amount)} pts",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = design.colors.textPrimary,
                                            )
                                        }
                                        if (idx < slice.lastIndex) {
                                            StyledDivider(color = design.colors.dividerSubtle.copy(alpha = 0.4f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
