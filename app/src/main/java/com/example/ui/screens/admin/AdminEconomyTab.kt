package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material3.FilterChip
import com.example.domain.model.EconomyConfig
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.economy.AuctionListing
import com.example.domain.model.economy.AuctionStatus
import com.example.domain.model.economy.CommunityClub
import com.example.domain.model.economy.CommunityPoll
import com.example.domain.model.economy.EconomyAdjustmentAction
import com.example.domain.model.economy.EconomyAdjustmentRecord
import com.example.domain.model.economy.EconomyInflationMetrics
import com.example.domain.model.economy.EconomySeason
import com.example.domain.model.economy.ExclusiveEvent
import com.example.domain.model.economy.MacroEconomyEngine
import com.example.domain.model.economy.MissionDefinition
import com.example.domain.model.economy.PointGiftRecord
import com.example.ui.screens.admin.economy.AdminEconomyAdjustSection
import com.example.ui.screens.admin.economy.AdminEconomyContentSection
import com.example.ui.screens.admin.economy.AdminEconomyMetricsSection
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import java.util.Locale
import kotlin.math.roundToInt

enum class AdminEconomySubTab(val label: String) {
    PARAMS("Parámetros"),
    HEALTH("Inflación"),
    ADJUST("Ajustes"),
    CONTENT("Contenido"),
}

fun LazyListScope.adminEconomyTabItems(
    economyConfig: EconomyConfig,
    busy: Boolean,
    selectedSubTab: AdminEconomySubTab = AdminEconomySubTab.PARAMS,
    onSelectSubTab: (AdminEconomySubTab) -> Unit = {},
    inflationMetrics: EconomyInflationMetrics = EconomyInflationMetrics(),
    flaggedGifts: List<PointGiftRecord> = emptyList(),
    adjustments: List<EconomyAdjustmentRecord> = emptyList(),
    users: List<PublicUserProfile> = emptyList(),
    canAdjust: Boolean = false,
    seasons: List<EconomySeason> = emptyList(),
    missions: List<MissionDefinition> = emptyList(),
    polls: List<CommunityPoll> = emptyList(),
    events: List<ExclusiveEvent> = emptyList(),
    clubs: List<CommunityClub> = emptyList(),
    auctions: List<AuctionListing> = emptyList(),
    onSaveEconomy: (EconomyConfig) -> Unit,
    onSubmitAdjustment: (String, String, EconomyAdjustmentAction, Int, String) -> Unit = { _, _, _, _, _ -> },
    onSaveSeason: (EconomySeason) -> Unit = {},
    onSaveMission: (MissionDefinition) -> Unit = {},
    onDeleteMission: (String) -> Unit = {},
    onSavePoll: (CommunityPoll) -> Unit = {},
    onDeletePoll: (String) -> Unit = {},
    onSaveEvent: (ExclusiveEvent) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {},
    onDeleteClub: (String) -> Unit = {},
    onSaveAuction: (AuctionListing) -> Unit = {},
    onSetAuctionStatus: (AuctionListing, AuctionStatus) -> Unit = { _, _ -> },
) {
    item(key = "admin_economy_subtabs") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AdminEconomySubTab.entries.forEach { tab ->
                FilterChip(
                    selected = selectedSubTab == tab,
                    onClick = { onSelectSubTab(tab) },
                    label = { Text(tab.label) },
                    modifier = Modifier.testTag("admin_econ_subtab_${tab.name.lowercase()}"),
                )
            }
        }
    }

    when (selectedSubTab) {
        AdminEconomySubTab.PARAMS -> {
            item(key = "admin_economy_card") {
                AdminEconomyConfigCard(
                    currentConfig = economyConfig,
                    busy = busy,
                    onSaveEconomy = onSaveEconomy,
                )
            }
        }
        AdminEconomySubTab.HEALTH -> {
            item(key = "admin_economy_health") {
                AdminEconomyMetricsSection(
                    metrics = inflationMetrics,
                    flaggedGifts = flaggedGifts,
                    adjustments = adjustments,
                )
            }
        }
        AdminEconomySubTab.ADJUST -> {
            item(key = "admin_economy_adjust") {
                AdminEconomyAdjustSection(
                    users = users,
                    busy = busy,
                    canAdjust = canAdjust,
                    onSubmitAdjustment = onSubmitAdjustment,
                )
            }
        }
        AdminEconomySubTab.CONTENT -> {
            item(key = "admin_economy_content") {
                AdminEconomyContentSection(
                    seasons = seasons,
                    missions = missions,
                    polls = polls,
                    events = events,
                    clubs = clubs,
                    auctions = auctions,
                    activeSeasonId = economyConfig.activeSeasonId,
                    busy = busy,
                    onSaveSeason = onSaveSeason,
                    onSaveMission = onSaveMission,
                    onDeleteMission = onDeleteMission,
                    onSavePoll = onSavePoll,
                    onDeletePoll = onDeletePoll,
                    onSaveEvent = onSaveEvent,
                    onDeleteEvent = onDeleteEvent,
                    onDeleteClub = onDeleteClub,
                    onSaveAuction = onSaveAuction,
                    onSetAuctionStatus = onSetAuctionStatus,
                )
            }
        }
    }
}

@Composable
private fun AdminEconomyConfigCard(
    currentConfig: EconomyConfig,
    busy: Boolean,
    onSaveEconomy: (EconomyConfig) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var welcomeText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.welcomeBonus.toString()) }
    var episodeText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.pointsPerEpisode.toString()) }
    var completedText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.pointsPerCompletedTitle.toString()) }
    var savedText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.pointsPerSavedTitle.toString()) }
    var dailyCapText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.dailyEarnedCap.toString()) }
    var commentPtsText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.pointsPerComment.toString()) }
    var commentCapText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.dailyCommentRewardCap.toString()) }
    var streak3Text by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.streak3DayBonus.toString()) }
    var streak7Text by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.streak7DayBonus.toString()) }
    var minWatchMinutesText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.minWatchMinutesForReward.toString()) }
    var handleCostText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.handleChangeCost.toString()) }
    var delegatedGiftCapText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.delegatedMaxSingleGift.toString()) }
    var giftMaxSingleText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.giftMaxSingleAmount.toString()) }
    var giftDailySendText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.giftDailySendCap.toString()) }
    var giftDailyReceiveText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.giftDailyReceiveCap.toString()) }
    var giftCooldownText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.giftCooldownSeconds.toString()) }
    var giftAnomalyText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.giftAnomalyThreshold.toString()) }
    var pollMaxVotesText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.pollDefaultMaxVotes.toString()) }
    var clubCreateCostText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.clubCreateCost.toString()) }
    var clubExpandCostText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.clubExpandSlotCost.toString()) }
    var auctionIncPctText by remember(currentConfig.updatedAtMs) {
        mutableStateOf((currentConfig.auctionMinIncrementPercent * 100f).roundToInt().coerceIn(1, 50).toString())
    }
    var activeSeasonIdText by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.activeSeasonId) }
    var multiplierActive by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.multiplierActive) }
    var multiplierValue by remember(currentConfig.updatedAtMs) { mutableFloatStateOf(currentConfig.globalMultiplier.coerceIn(1.0f, 3.0f)) }

    // Macroeconomy policy state
    var autoStabilizationEnabled by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.autoStabilizationEnabled) }
    var starterPriceProtection by remember(currentConfig.updatedAtMs) { mutableStateOf(currentConfig.starterPriceProtection) }
    var targetBurnPctText by remember(currentConfig.updatedAtMs) {
        mutableStateOf((currentConfig.targetBurnRatio * 100f).roundToInt().coerceIn(15, 70).toString())
    }
    var minPriceMultText by remember(currentConfig.updatedAtMs) {
        mutableStateOf(String.format(Locale.US, "%.2f", currentConfig.minPriceMultiplier))
    }
    var maxPriceMultText by remember(currentConfig.updatedAtMs) {
        mutableStateOf(String.format(Locale.US, "%.2f", currentConfig.maxPriceMultiplier))
    }
    var minRewardMultText by remember(currentConfig.updatedAtMs) {
        mutableStateOf(String.format(Locale.US, "%.2f", currentConfig.minRewardMultiplier))
    }
    var maxRewardMultText by remember(currentConfig.updatedAtMs) {
        mutableStateOf(String.format(Locale.US, "%.2f", currentConfig.maxRewardMultiplier))
    }
    var baseP2pFeePctText by remember(currentConfig.updatedAtMs) {
        mutableStateOf((currentConfig.baseP2pFeeRate * 100f).roundToInt().coerceIn(0, 20).toString())
    }
    var baseAuctionFeePctText by remember(currentConfig.updatedAtMs) {
        mutableStateOf((currentConfig.baseAuctionFeeRate * 100f).roundToInt().coerceIn(0, 15).toString())
    }

    var simEpisodesPerDay by remember { mutableFloatStateOf(3f) }
    var simBurnPct by remember { mutableFloatStateOf(20f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val draftConfig = remember(
        welcomeText, episodeText, completedText, savedText, dailyCapText,
        commentPtsText, commentCapText, streak3Text, streak7Text,
        minWatchMinutesText, handleCostText, delegatedGiftCapText,
        giftMaxSingleText, giftDailySendText, giftDailyReceiveText,
        giftCooldownText, giftAnomalyText, pollMaxVotesText,
        clubCreateCostText, clubExpandCostText, auctionIncPctText, activeSeasonIdText,
        multiplierActive, multiplierValue,
        autoStabilizationEnabled, starterPriceProtection, targetBurnPctText,
        minPriceMultText, maxPriceMultText, minRewardMultText, maxRewardMultText,
        baseP2pFeePctText, baseAuctionFeePctText,
    ) {
        val minP = minPriceMultText.replace(',', '.').toFloatOrNull()?.coerceIn(0.75f, 1.05f) ?: currentConfig.minPriceMultiplier
        val maxP = maxPriceMultText.replace(',', '.').toFloatOrNull()?.coerceIn(maxOf(1.00f, minP), 1.75f) ?: currentConfig.maxPriceMultiplier
        val minR = minRewardMultText.replace(',', '.').toFloatOrNull()?.coerceIn(0.50f, 1.00f) ?: currentConfig.minRewardMultiplier
        val maxR = maxRewardMultText.replace(',', '.').toFloatOrNull()?.coerceIn(maxOf(1.00f, minR), 1.50f) ?: currentConfig.maxRewardMultiplier
        EconomyConfig(
            welcomeBonus = welcomeText.toIntOrNull()?.coerceIn(0, 5_000) ?: currentConfig.welcomeBonus,
            pointsPerEpisode = episodeText.toIntOrNull()?.coerceIn(0, 500) ?: currentConfig.pointsPerEpisode,
            pointsPerCompletedTitle = completedText.toIntOrNull()?.coerceIn(0, 1_000) ?: currentConfig.pointsPerCompletedTitle,
            pointsPerSavedTitle = savedText.toIntOrNull()?.coerceIn(0, 500) ?: currentConfig.pointsPerSavedTitle,
            dailyEarnedCap = dailyCapText.toIntOrNull()?.coerceIn(0, 10_000) ?: currentConfig.dailyEarnedCap,
            pointsPerComment = commentPtsText.toIntOrNull()?.coerceIn(0, 100) ?: currentConfig.pointsPerComment,
            dailyCommentRewardCap = commentCapText.toIntOrNull()?.coerceIn(0, 500) ?: currentConfig.dailyCommentRewardCap,
            streak3DayBonus = streak3Text.toIntOrNull()?.coerceIn(0, 1_000) ?: currentConfig.streak3DayBonus,
            streak7DayBonus = streak7Text.toIntOrNull()?.coerceIn(0, 2_000) ?: currentConfig.streak7DayBonus,
            globalMultiplier = multiplierValue.coerceIn(1.0f, 3.0f),
            multiplierActive = multiplierActive,
            minWatchMinutesForReward = minWatchMinutesText.toIntOrNull()?.coerceIn(1, 60) ?: currentConfig.minWatchMinutesForReward,
            handleChangeCost = handleCostText.toIntOrNull()?.coerceIn(0, 5_000) ?: currentConfig.handleChangeCost,
            delegatedMaxSingleGift = delegatedGiftCapText.toIntOrNull()?.coerceIn(0, 50_000) ?: currentConfig.delegatedMaxSingleGift,
            giftMaxSingleAmount = giftMaxSingleText.toIntOrNull()?.coerceIn(10, 10_000) ?: currentConfig.giftMaxSingleAmount,
            giftDailySendCap = giftDailySendText.toIntOrNull()?.coerceIn(10, 25_000) ?: currentConfig.giftDailySendCap,
            giftDailyReceiveCap = giftDailyReceiveText.toIntOrNull()?.coerceIn(10, 50_000) ?: currentConfig.giftDailyReceiveCap,
            giftCooldownSeconds = giftCooldownText.toIntOrNull()?.coerceIn(0, 3_600) ?: currentConfig.giftCooldownSeconds,
            giftAnomalyThreshold = giftAnomalyText.toIntOrNull()?.coerceIn(50, 50_000) ?: currentConfig.giftAnomalyThreshold,
            pollDefaultMaxVotes = pollMaxVotesText.toIntOrNull()?.coerceIn(1, 20) ?: currentConfig.pollDefaultMaxVotes,
            clubCreateCost = clubCreateCostText.toIntOrNull()?.coerceIn(0, 50_000) ?: currentConfig.clubCreateCost,
            clubExpandSlotCost = clubExpandCostText.toIntOrNull()?.coerceIn(0, 20_000) ?: currentConfig.clubExpandSlotCost,
            auctionMinIncrementPercent = auctionIncPctText.toIntOrNull()?.let { (it / 100f).coerceIn(0.01f, 0.50f) } ?: currentConfig.auctionMinIncrementPercent,
            activeSeasonId = activeSeasonIdText.trim().ifBlank { currentConfig.activeSeasonId },
            autoStabilizationEnabled = autoStabilizationEnabled,
            targetBurnRatio = targetBurnPctText.toIntOrNull()?.let { (it / 100f).coerceIn(0.15f, 0.70f) } ?: currentConfig.targetBurnRatio,
            minPriceMultiplier = minP,
            maxPriceMultiplier = maxP,
            minRewardMultiplier = minR,
            maxRewardMultiplier = maxR,
            baseP2pFeeRate = baseP2pFeePctText.toIntOrNull()?.let { (it / 100f).coerceIn(0f, 0.20f) } ?: currentConfig.baseP2pFeeRate,
            baseAuctionFeeRate = baseAuctionFeePctText.toIntOrNull()?.let { (it / 100f).coerceIn(0f, 0.15f) } ?: currentConfig.baseAuctionFeeRate,
            starterPriceProtection = starterPriceProtection,
        )
    }

    val epsPerDayInt = simEpisodesPerDay.toInt().coerceIn(1, 12)
    val epsToReachCap = if (draftConfig.dailyEarnedCap > 0 && draftConfig.effectiveEpisodeReward > 0) {
        (draftConfig.dailyEarnedCap + draftConfig.effectiveEpisodeReward - 1) / draftConfig.effectiveEpisodeReward
    } else 0

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().testTag("admin_economy_card"),
            shape = RoundedCornerShape(22.dp),
            borderColor = KoriPalette.BadgeAmber.copy(alpha = 0.45f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Savings, contentDescription = null, tint = KoriPalette.BadgeAmber)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Parámetros de Economía y Seguridad",
                            style = MaterialTheme.typography.titleMedium,
                            color = KoriPalette.TextPrimary,
                        )
                        Text(
                            text = "Ajusta recompensas base, rachas, comentarios y límites de delegación.",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                }

                // Quick economy presets
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "Equilibrado" to EconomyConfig(
                            welcomeBonus = 150, pointsPerEpisode = 15, pointsPerCompletedTitle = 60,
                            pointsPerSavedTitle = 10, dailyEarnedCap = 180, pointsPerComment = 5,
                            dailyCommentRewardCap = 25, streak3DayBonus = 35, streak7DayBonus = 100,
                            minWatchMinutesForReward = 5, handleChangeCost = 200, delegatedMaxSingleGift = 1000,
                        ),
                        "Generoso" to EconomyConfig(
                            welcomeBonus = 250, pointsPerEpisode = 25, pointsPerCompletedTitle = 100,
                            pointsPerSavedTitle = 15, dailyEarnedCap = 350, pointsPerComment = 8,
                            dailyCommentRewardCap = 40, streak3DayBonus = 60, streak7DayBonus = 160,
                            minWatchMinutesForReward = 3, handleChangeCost = 100, delegatedMaxSingleGift = 2000,
                        ),
                        "Estricto" to EconomyConfig(
                            welcomeBonus = 100, pointsPerEpisode = 10, pointsPerCompletedTitle = 40,
                            pointsPerSavedTitle = 5, dailyEarnedCap = 100, pointsPerComment = 3,
                            dailyCommentRewardCap = 15, streak3DayBonus = 20, streak7DayBonus = 60,
                            minWatchMinutesForReward = 8, handleChangeCost = 350, delegatedMaxSingleGift = 500,
                        ),
                    ).forEach { (label, preset) ->
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    welcomeText = preset.welcomeBonus.toString()
                                    episodeText = preset.pointsPerEpisode.toString()
                                    completedText = preset.pointsPerCompletedTitle.toString()
                                    savedText = preset.pointsPerSavedTitle.toString()
                                    dailyCapText = preset.dailyEarnedCap.toString()
                                    commentPtsText = preset.pointsPerComment.toString()
                                    commentCapText = preset.dailyCommentRewardCap.toString()
                                    streak3Text = preset.streak3DayBonus.toString()
                                    streak7Text = preset.streak7DayBonus.toString()
                                    minWatchMinutesText = preset.minWatchMinutesForReward.toString()
                                    handleCostText = preset.handleChangeCost.toString()
                                    delegatedGiftCapText = preset.delegatedMaxSingleGift.toString()
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = presetTheme.glassSurfaceElevated,
                            border = BorderStroke(1.dp, presetTheme.glassBorder),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = presetTheme.primaryAccent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                SectionLabel("Recompensas principales")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Bono inicial", welcomeText, { if (it.length <= 4) welcomeText = it }, Modifier.weight(1f).testTag("admin_econ_welcome_input"))
                    NumericInput("Tope diario", dailyCapText, { if (it.length <= 5) dailyCapText = it }, Modifier.weight(1f).testTag("admin_econ_cap_input"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Por episodio", episodeText, { if (it.length <= 3) episodeText = it }, Modifier.weight(1f).testTag("admin_econ_episode_input"))
                    NumericInput("Serie completa", completedText, { if (it.length <= 4) completedText = it }, Modifier.weight(1f).testTag("admin_econ_completed_input"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Por guardar serie", savedText, { if (it.length <= 3) savedText = it }, Modifier.weight(1f).testTag("admin_econ_saved_input"))
                    NumericInput("Min. reproducción", minWatchMinutesText, { if (it.length <= 2) minWatchMinutesText = it }, Modifier.weight(1f))
                }

                SectionLabel("Comentarios y rachas")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Por comentario", commentPtsText, { if (it.length <= 3) commentPtsText = it }, Modifier.weight(1f))
                    NumericInput("Tope comentarios/día", commentCapText, { if (it.length <= 3) commentCapText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Racha 3 días", streak3Text, { if (it.length <= 4) streak3Text = it }, Modifier.weight(1f))
                    NumericInput("Racha 7 días", streak7Text, { if (it.length <= 4) streak7Text = it }, Modifier.weight(1f))
                }

                SectionLabel("Gobernanza y límites")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Costo cambio @", handleCostText, { if (it.length <= 4) handleCostText = it }, Modifier.weight(1f))
                    NumericInput("Tope regalo delegado", delegatedGiftCapText, { if (it.length <= 5) delegatedGiftCapText = it }, Modifier.weight(1f).testTag("admin_econ_delegated_cap_input"))
                }

                SectionLabel("Regalos P2P y antifraude")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Máx. por regalo", giftMaxSingleText, { if (it.length <= 5) giftMaxSingleText = it }, Modifier.weight(1f))
                    NumericInput("Envío diario", giftDailySendText, { if (it.length <= 5) giftDailySendText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Recepción diaria", giftDailyReceiveText, { if (it.length <= 5) giftDailyReceiveText = it }, Modifier.weight(1f))
                    NumericInput("Cooldown (seg)", giftCooldownText, { if (it.length <= 4) giftCooldownText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Umbral anomalía", giftAnomalyText, { if (it.length <= 5) giftAnomalyText = it }, Modifier.weight(1f))
                    NumericInput("Votos/usuario", pollMaxVotesText, { if (it.length <= 2) pollMaxVotesText = it }, Modifier.weight(1f))
                }

                SectionLabel("Clubes, subastas y temporada")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Crear club", clubCreateCostText, { if (it.length <= 5) clubCreateCostText = it }, Modifier.weight(1f))
                    NumericInput("Ampliar cupo", clubExpandCostText, { if (it.length <= 5) clubExpandCostText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Inc. subasta (%)", auctionIncPctText, { if (it.length <= 2) auctionIncPctText = it }, Modifier.weight(1f))
                    OutlinedTextField(
                        value = activeSeasonIdText,
                        onValueChange = { if (it.length <= 48) activeSeasonIdText = it },
                        label = { Text("ID Temporada") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(14.dp),
                        colors = adminInputColors(),
                    )
                }

                SectionLabel("Estabilización macroeconómica")
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = presetTheme.glassSurfaceElevated,
                    border = BorderStroke(1.dp, presetTheme.glassBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Índices dinámicos automáticos",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = KoriPalette.TextPrimary,
                                )
                                Text(
                                    text = "Ajusta CPI, comisiones y recompensas dentro de tus límites.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KoriPalette.TextSecondary,
                                )
                            }
                            com.example.ui.theme.StyledSwitch(
                                checked = autoStabilizationEnabled,
                                onCheckedChange = { autoStabilizationEnabled = it },
                                modifier = Modifier.testTag("admin_econ_auto_stab_switch"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Proteger ítems iniciales (≤120 pts)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KoriPalette.TextPrimary,
                                )
                                Text(
                                    text = "Evita encarecer cosméticos de entrada durante inflación.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KoriPalette.TextSecondary,
                                )
                            }
                            com.example.ui.theme.StyledSwitch(
                                checked = starterPriceProtection,
                                onCheckedChange = { starterPriceProtection = it },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericInput("Meta quema (%)", targetBurnPctText, { if (it.length <= 2) targetBurnPctText = it }, Modifier.weight(1f))
                    NumericInput("Fee P2P (%)", baseP2pFeePctText, { if (it.length <= 2) baseP2pFeePctText = it }, Modifier.weight(1f))
                    NumericInput("Fee sub. (%)", baseAuctionFeePctText, { if (it.length <= 2) baseAuctionFeePctText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInput("Precio mín (x)", minPriceMultText, { if (it.length <= 4) minPriceMultText = it }, Modifier.weight(1f))
                    DecimalInput("Precio máx (x)", maxPriceMultText, { if (it.length <= 4) maxPriceMultText = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInput("Recomp. mín (x)", minRewardMultText, { if (it.length <= 4) minRewardMultText = it }, Modifier.weight(1f))
                    DecimalInput("Recomp. máx (x)", maxRewardMultText, { if (it.length <= 4) maxRewardMultText = it }, Modifier.weight(1f))
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = presetTheme.glassSurfaceElevated,
                    border = BorderStroke(1.dp, if (multiplierActive) KoriPalette.BadgeAmber.copy(alpha = 0.6f) else presetTheme.glassBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Multiplicador global (${String.format(Locale.US, "%.1fx", multiplierValue)})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (multiplierActive) KoriPalette.BadgeAmber else KoriPalette.TextPrimary,
                                )
                                Text(
                                    text = if (multiplierActive) "Activo: cada episodio otorga ${draftConfig.effectiveEpisodeReward} pts." else "Desactivado (1.0x estándar).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KoriPalette.TextSecondary,
                                )
                            }
                            com.example.ui.theme.StyledSwitch(
                                checked = multiplierActive,
                                onCheckedChange = { multiplierActive = it },
                            )
                        }
                        if (multiplierActive) {
                            Slider(
                                value = multiplierValue,
                                onValueChange = { multiplierValue = (Math.round(it * 10f) / 10f).coerceIn(1.0f, 3.0f) },
                                valueRange = 1.0f..3.0f,
                                steps = 19,
                                colors = SliderDefaults.colors(
                                    thumbColor = KoriPalette.BadgeAmber,
                                    activeTrackColor = KoriPalette.BadgeAmber,
                                ),
                            )
                        }
                    }
                }

                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed)
                }

                Button(
                    onClick = {
                        val fields = listOf(welcomeText, episodeText, completedText, savedText, dailyCapText, commentPtsText, commentCapText, streak3Text, streak7Text, minWatchMinutesText, handleCostText, delegatedGiftCapText)
                        if (fields.any { it.toIntOrNull() == null }) {
                            errorMsg = "Completa todos los campos con números válidos."
                            return@Button
                        }
                        errorMsg = null
                        onSaveEconomy(draftConfig)
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("admin_save_economy_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KoriPalette.BadgeAmber,
                        contentColor = presetTheme.onPrimaryAccent,
                    ),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Guardar reglas de economía", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Live progression simulator
        GlassCard(
            modifier = Modifier.fillMaxWidth().testTag("admin_economy_simulator_card"),
            shape = RoundedCornerShape(20.dp),
            borderColor = presetTheme.primaryAccent.copy(alpha = 0.4f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoGraph, contentDescription = null, tint = presetTheme.primaryAccent)
                    Text(
                        text = "Simulador de progresión",
                        style = MaterialTheme.typography.titleMedium,
                        color = KoriPalette.TextPrimary,
                    )
                }
                Text(
                    text = "Ritmo estimado: $epsPerDayInt episodios/día (${draftConfig.effectiveEpisodeReward} pts/ep)" +
                        if (draftConfig.dailyEarnedCap > 0) " • Tope diario en ~$epsToReachCap eps" else " • Sin tope diario",
                    style = MaterialTheme.typography.labelMedium,
                    color = KoriPalette.TextSecondary,
                )
                Slider(
                    value = simEpisodesPerDay,
                    onValueChange = { simEpisodesPerDay = it },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = presetTheme.primaryAccent,
                        activeTrackColor = presetTheme.primaryAccent,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SimTierCard("Esencial", 90, draftConfig, epsPerDayInt, KoriPalette.BadgeCyan, Modifier.weight(1f))
                    SimTierCard("Destacado", 180, draftConfig, epsPerDayInt, KoriPalette.BadgePurple, Modifier.weight(1f))
                    SimTierCard("Limitado", 320, draftConfig, epsPerDayInt, KoriPalette.BadgeAmber, Modifier.weight(1f))
                }
                val simDailyEmit = (epsPerDayInt * draftConfig.effectiveEpisodeReward)
                    .coerceAtMost(draftConfig.dailyEarnedCap.coerceAtLeast(draftConfig.effectiveEpisodeReward))
                val simDailyBurn = (simDailyEmit * (simBurnPct / 100f)).roundToInt()
                val simAuto = remember(draftConfig, simDailyEmit, simDailyBurn) {
                    MacroEconomyEngine.simulateCycles(
                        days = 30,
                        activeUsers = 50,
                        dailyBaseEmitPerUser = simDailyEmit,
                        dailyBaseBurnPerUser = simDailyBurn,
                        policy = draftConfig.toMacroPolicy().copy(autoStabilizationEnabled = true),
                    )
                }
                val simStatic = remember(draftConfig, simDailyEmit, simDailyBurn) {
                    MacroEconomyEngine.simulateCycles(
                        days = 30,
                        activeUsers = 50,
                        dailyBaseEmitPerUser = simDailyEmit,
                        dailyBaseBurnPerUser = simDailyBurn,
                        policy = draftConfig.toMacroPolicy().copy(autoStabilizationEnabled = false),
                    )
                }
                Text(
                    text = "Estrés a 30 días (quema base ${simBurnPct.roundToInt()}%)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = KoriPalette.TextPrimary,
                )
                Slider(
                    value = simBurnPct,
                    onValueChange = { simBurnPct = it },
                    valueRange = 5f..80f,
                    steps = 14,
                    colors = SliderDefaults.colors(
                        thumbColor = KoriPalette.BadgeAmber,
                        activeTrackColor = KoriPalette.BadgeAmber,
                    ),
                )
                Text(
                    text = "Estático: quema ${(simStatic.finalBurnRatio * 100f).roundToInt()}% · ${simStatic.finalHealth.label} (${simStatic.finalCirculating} pts)\n" +
                        "Auto-estabilizado: quema ${(simAuto.finalBurnRatio * 100f).roundToInt()}% · CPI ${(simAuto.finalPriceMultiplier * 100f).roundToInt()} · ${simAuto.finalHealth.label} (${simAuto.finalCirculating} pts)",
                    style = MaterialTheme.typography.labelSmall,
                    color = KoriPalette.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = KoriPalette.TextPrimary,
    )
}

@Composable
private fun NumericInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> if (raw.all { it.isDigit() }) onChange(raw) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = adminInputColors(),
    )
}

@Composable
private fun DecimalInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val cleaned = raw.replace(',', '.')
            if (cleaned.all { it.isDigit() || it == '.' } && cleaned.count { it == '.' } <= 1) {
                onChange(cleaned)
            }
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = adminInputColors(),
    )
}

@Composable
private fun SimTierCard(
    label: String,
    cost: Int,
    config: EconomyConfig,
    episodesPerDay: Int,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    val days = config.simulateDaysToAfford(cost, episodesPerDay)
    val eps = config.simulateEpisodesToAfford(cost)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = presetTheme.glassSurfaceElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
            Text("$cost pts", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary, fontWeight = FontWeight.ExtraBold)
            Text(
                text = if (days == 0) "Bono inicial" else "$days d · ~$eps eps",
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
            )
        }
    }
}
