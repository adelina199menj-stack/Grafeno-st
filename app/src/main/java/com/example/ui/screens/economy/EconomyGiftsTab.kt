package com.example.ui.screens.economy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EconomyPricingEngine
import com.example.domain.model.economy.GiftBadgeType
import com.example.domain.model.economy.GiftDailyLimitState
import com.example.domain.model.economy.GiftLimitPolicy
import com.example.domain.model.economy.MarketEconomyState
import com.example.domain.model.economy.PointGiftRecord
import com.example.ui.components.economy.EconomyAnimatedProgressBar
import com.example.ui.components.economy.EconomyEmptyState
import com.example.ui.components.economy.formatEconomyDate
import com.example.ui.components.economy.formatEconomyPoints
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledButton
import com.example.ui.theme.StyledCard
import com.example.ui.theme.StyledDivider
import com.example.ui.theme.StyledPill
import com.example.ui.theme.TintedIconBadge

@Composable
fun EconomyGiftsTab(
    currentUserId: String,
    isSignedIn: Boolean,
    availableBalance: Int,
    policy: GiftLimitPolicy,
    marketState: MarketEconomyState = MarketEconomyState(),
    userRank: EconomicRank = EconomicRank.BRONCE,
    lifetimePoints: Int = userRank.minLifetimePoints,
    dailyLimit: GiftDailyLimitState?,
    communityProfiles: List<PublicUserProfile>,
    receivedGifts: List<PointGiftRecord>,
    sentGifts: List<PointGiftRecord>,
    isBusy: Boolean,
    reduceMotion: Boolean,
    contentPadding: PaddingValues,
    onSendGift: (
        receiver: PublicUserProfile,
        amount: Int,
        badge: GiftBadgeType,
        message: String,
        onResult: (Boolean) -> Unit,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    val candidates = remember(communityProfiles, currentUserId) {
        communityProfiles.filter { it.userId != currentUserId && it.userId.isNotBlank() }.take(30)
    }
    var selectedBadge by remember { mutableStateOf(GiftBadgeType.RECOGNITION) }
    var selectedRecipientId by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf(selectedBadge.suggestedPoints.toString()) }
    var messageText by remember { mutableStateOf("") }
    var recipientQuery by remember { mutableStateOf("") }

    val filteredCandidates = remember(candidates, recipientQuery) {
        val q = recipientQuery.trim().lowercase()
        if (q.isBlank()) candidates else candidates.filter {
            it.username.lowercase().contains(q) || it.handleLower.contains(q)
        }
    }
    // Explicit selection only — never silently switch recipient while typing search.
    val recipient = remember(candidates, selectedRecipientId) {
        candidates.firstOrNull { it.userId == selectedRecipientId }
    }

    val usedToday = dailyLimit?.sentPointsToday ?: 0
    val dailyFraction = if (policy.dailySendCap > 0) {
        (usedToday.toFloat() / policy.dailySendCap.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val remainingToday = (policy.dailySendCap - usedToday).coerceAtLeast(0)

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "gifts_header") {
            Column(
                modifier = Modifier.padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Regalos y reconocimientos",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = design.colors.textPrimary,
                )
                Text(
                    text = "Reconoce aportes de la comunidad con límites diarios y protección antifraude.",
                    style = MaterialTheme.typography.bodySmall,
                    color = design.colors.textSecondary,
                )
            }
        }

        item(key = "gifts_limits") {
            StyledCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TintedIconBadge(
                            icon = Icons.Rounded.Shield,
                            tint = design.colors.primaryAccent,
                            contentDescription = "Límites antifraude",
                            size = 38.dp,
                            cornerRadius = 11.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cupo diario protegido",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = design.colors.textPrimary,
                            )
                            Text(
                                text = "Disponible hoy: ${formatEconomyPoints(remainingToday)} pts · Máx. envío: ${formatEconomyPoints(policy.maxSingleGift)} pts",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = design.colors.textSecondary,
                            )
                        }
                    }
                    EconomyAnimatedProgressBar(
                        progress = dailyFraction,
                        color = if (dailyFraction >= 0.85f) design.colors.badgeAmber else design.colors.primaryAccent,
                        reduceMotion = reduceMotion,
                        height = 6.dp,
                    )
                    Text(
                        text = "Usado hoy: ${formatEconomyPoints(usedToday)} / ${formatEconomyPoints(policy.dailySendCap)} pts",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = design.colors.textMuted,
                    )
                }
            }
        }

        item(key = "gifts_composer") {
            StyledCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Enviar reconocimiento",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = design.colors.textPrimary,
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(GiftBadgeType.entries, key = { it.name }) { badge ->
                            StyledPill(
                                label = badge.label,
                                selected = selectedBadge == badge,
                                onClick = {
                                    selectedBadge = badge
                                    amountText = badge.suggestedPoints.toString()
                                },
                                accentColor = design.colors.secondaryAccent,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = recipientQuery,
                        onValueChange = { recipientQuery = it },
                        label = { Text("Buscar usuario (@handle o nombre)") },
                        singleLine = true,
                        shape = design.shapes.input,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("econ_gift_search_input"),
                    )

                    if (filteredCandidates.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filteredCandidates.take(12), key = { it.userId }) { user ->
                                StyledPill(
                                    label = user.displayIdentity,
                                    selected = selectedRecipientId == user.userId,
                                    onClick = {
                                        selectedRecipientId = if (selectedRecipientId == user.userId) "" else user.userId
                                    },
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (candidates.isEmpty()) {
                                "Aún no hay otros perfiles públicos disponibles para recibir regalos."
                            } else {
                                "No se encontraron usuarios que coincidan con tu búsqueda."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = design.colors.textSecondary,
                        )
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw -> amountText = raw.filter { it.isDigit() }.take(5) },
                        label = { Text("Cantidad (pts) · Disponible: ${formatEconomyPoints(availableBalance)}") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = design.shapes.input,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("econ_gift_amount_input"),
                    )

                    OutlinedTextField(
                        value = messageText,
                        onValueChange = { messageText = it.take(160) },
                        label = { Text("Nota de reconocimiento (opcional)") },
                        singleLine = true,
                        shape = design.shapes.input,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("econ_gift_message_input"),
                    )

                    val parsedAmount = amountText.toIntOrNull() ?: 0
                    val quote = remember(parsedAmount, marketState, userRank, lifetimePoints) {
                        EconomyPricingEngine.quoteGift(
                            grossAmount = parsedAmount,
                            market = marketState,
                            rank = userRank,
                            lifetimePoints = lifetimePoints,
                        )
                    }
                    val exceedsSingle = parsedAmount > policy.maxSingleGift
                    val exceedsBalance = parsedAmount > availableBalance
                    if (parsedAmount > 0 && !exceedsSingle && !exceedsBalance) {
                        val feePct = (quote.feeRateApplied * 100f).toInt()
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Envías ${formatEconomyPoints(parsedAmount)} pts · Comisión quemada: ${formatEconomyPoints(quote.feeBurned)} pts ($feePct%) · Recibe neto: ${formatEconomyPoints(quote.recipientNet)} pts",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = design.colors.textSecondary,
                            )
                            if (quote.rankDiscount > 0) {
                                Text(
                                    text = "Ahorro por rango ${userRank.displayName}: -${formatEconomyPoints(quote.rankDiscount)} pts en comisión.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = design.colors.badgeEmerald,
                                )
                            }
                            if (parsedAmount >= policy.anomalyAlertThreshold) {
                                Text(
                                    text = "Aviso: los envíos desde ${formatEconomyPoints(policy.anomalyAlertThreshold)} pts se marcan para revisión automática antifraude.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = design.colors.badgeAmber,
                                )
                            }
                        }
                    } else if (parsedAmount > 0) {
                        Text(
                            text = if (exceedsBalance) {
                                "La cantidad supera tu saldo disponible (${formatEconomyPoints(availableBalance)} pts)."
                            } else {
                                "El máximo por envío es ${formatEconomyPoints(policy.maxSingleGift)} pts."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = design.colors.errorRed,
                        )
                    }

                    StyledButton(
                        onClick = {
                            if (recipient != null) {
                                onSendGift(recipient, parsedAmount, selectedBadge, messageText) { ok ->
                                    if (ok) messageText = ""
                                }
                            }
                        },
                        enabled = isSignedIn && !isBusy && recipient != null && parsedAmount > 0 && !exceedsSingle && !exceedsBalance,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("econ_gift_send_button"),
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = when {
                                recipient == null -> "Selecciona un destinatario"
                                parsedAmount <= 0 -> "Ingresa una cantidad válida"
                                else -> "Enviar ${formatEconomyPoints(parsedAmount)} pts (neto ${formatEconomyPoints(quote.recipientNet)})"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        item(key = "gifts_received_header") {
            Text(
                text = "Regalos recibidos (${receivedGifts.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = design.colors.textPrimary,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }

        if (receivedGifts.isEmpty()) {
            item(key = "gifts_received_empty") {
                EconomyEmptyState(
                    icon = Icons.Rounded.CardGiftcard,
                    title = "Aún no recibes regalos",
                    subtitle = "Los reconocimientos de otros miembros aparecerán en tu vitrina y perfil público.",
                )
            }
        } else {
            item(key = "gifts_received_list") {
                val slice = receivedGifts.take(15)
                StyledCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        slice.forEachIndexed { idx, gift ->
                            val netReceived = if (gift.netAmountPoints > 0) gift.netAmountPoints else gift.amountPoints
                            val feeMeta = if (gift.feeBurned > 0) " · comisión ${formatEconomyPoints(gift.feeBurned)} quemada" else ""
                            GiftHistoryRow(
                                headline = "De ${gift.senderName} · ${gift.badgeType.label}",
                                message = gift.message,
                                dateLabel = formatEconomyDate(gift.createdAtMs) + feeMeta,
                                amountLabel = "+${formatEconomyPoints(netReceived)}",
                                accent = design.colors.badgeEmerald,
                            )
                            if (idx < slice.lastIndex) {
                                StyledDivider(color = design.colors.dividerSubtle.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }
        }

        if (sentGifts.isNotEmpty()) {
            item(key = "gifts_sent_header") {
                Text(
                    text = "Enviados (${sentGifts.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = design.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
            item(key = "gifts_sent_list") {
                val slice = sentGifts.take(10)
                StyledCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        slice.forEachIndexed { idx, gift ->
                            val feeMeta = if (gift.feeBurned > 0) " · neto ${formatEconomyPoints(gift.netAmountPoints)} · comisión ${formatEconomyPoints(gift.feeBurned)}" else ""
                            GiftHistoryRow(
                                headline = "Para ${gift.receiverName} · ${gift.badgeType.label}",
                                message = gift.message,
                                dateLabel = formatEconomyDate(gift.createdAtMs) + feeMeta,
                                amountLabel = "-${formatEconomyPoints(gift.amountPoints)}",
                                accent = design.colors.badgeAmber,
                            )
                            if (idx < slice.lastIndex) {
                                StyledDivider(color = design.colors.dividerSubtle.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GiftHistoryRow(
    headline: String,
    message: String,
    dateLabel: String,
    amountLabel: String,
    accent: Color,
) {
    val design = LocalAppDesign.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = headline,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = design.colors.textPrimary,
            )
            if (message.isNotBlank()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = design.colors.textSecondary,
                )
            }
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = design.colors.textMuted,
            )
        }
        Text(
            text = amountLabel,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
            ),
            color = accent,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
