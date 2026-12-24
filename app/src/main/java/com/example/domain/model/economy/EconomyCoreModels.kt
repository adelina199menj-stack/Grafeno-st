package com.example.domain.model.economy

/**
 * Classification for immutable economy ledger movements.
 */
enum class EconomyLedgerType(
    val displayName: String,
    val isInflow: Boolean,
    val affectsLifetime: Boolean,
) {
    WELCOME_BONUS("Bono de bienvenida", isInflow = true, affectsLifetime = true),
    EPISODE_REWARD("Episodio visto", isInflow = true, affectsLifetime = true),
    SERIES_COMPLETED("Serie completada", isInflow = true, affectsLifetime = true),
    SERIES_SAVED("Serie guardada", isInflow = true, affectsLifetime = true),
    REDEEM_CODE("Código canjeado", isInflow = true, affectsLifetime = true),
    MISSION_REWARD("Misión completada", isInflow = true, affectsLifetime = true),
    EVENT_REWARD("Premio de evento", isInflow = true, affectsLifetime = true),
    AUCTION_REFUND("Reembolso de subasta", isInflow = true, affectsLifetime = false),
    GIFT_RECEIVED("Regalo recibido", isInflow = true, affectsLifetime = false),
    ADMIN_EMIT("Emisión administrativa", isInflow = true, affectsLifetime = true),

    STORE_PURCHASE("Compra en tienda", isInflow = false, affectsLifetime = false),
    GIFT_SENT("Regalo enviado", isInflow = false, affectsLifetime = false),
    POLL_VOTE("Voto comunitario", isInflow = false, affectsLifetime = false),
    EVENT_ENTRY("Entrada a evento", isInflow = false, affectsLifetime = false),
    CLUB_CREATE("Creación de club", isInflow = false, affectsLifetime = false),
    CLUB_EXPAND("Expansión de club", isInflow = false, affectsLifetime = false),
    AUCTION_BID("Oferta en subasta", isInflow = false, affectsLifetime = false),
    AUCTION_WIN("Adjudicación de subasta", isInflow = false, affectsLifetime = false),
    HANDLE_CHANGE("Cambio de @usuario", isInflow = false, affectsLifetime = false),
    TRANSFER_FEE("Comisión de transferencia", isInflow = false, affectsLifetime = false),
    AUCTION_FEE("Comisión de subasta", isInflow = false, affectsLifetime = false),
    ADMIN_BURN("Ajuste/quema administrativa", isInflow = false, affectsLifetime = false);

    companion object {
        fun fromName(raw: String?): EconomyLedgerType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EPISODE_REWARD
    }
}

data class EconomyLedgerEntry(
    val entryId: String = "",
    val userId: String = "",
    val type: EconomyLedgerType = EconomyLedgerType.EPISODE_REWARD,
    val amountDelta: Int = 0,
    val balanceAfter: Int = 0,
    val lifetimeAfter: Int = 0,
    val referenceId: String = "",
    val note: String = "",
    val seasonId: String = "",
    val createdAtMs: Long = 0L,
) {
    val isCredit: Boolean get() = amountDelta >= 0
}

/**
 * Additional atomic counters stored separately from legacy store_wallet/point_claims
 * so older reads and receipts stay 100% intact.
 */
data class EconomyWalletExt(
    val userId: String = "",
    val extraEarnedPoints: Int = 0,
    val extraSpentPoints: Int = 0,
    val lifetimeFromMissionsEvents: Int = 0,
    val giftsReceivedPoints: Int = 0,
    val giftsSentPoints: Int = 0,
    val receivedGiftsCount: Int = 0,
    val auctionRefundPoints: Int = 0,
    val auctionEscrowPoints: Int = 0,
    val tradeVolumePoints: Int = 0,
    val adminEmitPoints: Int = 0,
    val adminBurnPoints: Int = 0,
    val seasonId: String = DEFAULT_SEASON_ID,
    val seasonPoints: Int = 0,
    val equippedTitle: String = "",
    val equippedNameColorHex: String = "",
    val equippedCardStyleId: String = "",
    val activeClubId: String = "",
    val activeClubName: String = "",
    val activeClubBadge: String = "",
    val updatedAtMs: Long = 0L,
) {
    val totalInflowDelta: Int
        get() = extraEarnedPoints + giftsReceivedPoints + auctionRefundPoints + adminEmitPoints

    val totalOutflowDelta: Int
        get() = extraSpentPoints + giftsSentPoints + auctionEscrowPoints + adminBurnPoints

    val netAvailableDelta: Int
        get() = totalInflowDelta - totalOutflowDelta

    val netLifetimeDelta: Int
        get() = lifetimeFromMissionsEvents + adminEmitPoints

    companion object {
        const val DOC_ID = "state"
        const val DEFAULT_SEASON_ID = "season_2025_q1"
    }
}

/**
 * Public, PII-free economy summary for Hall of Fame rankings, Profile headers,
 * Public Profiles, Community directory, and Episode Comments.
 */
data class EconomyLeaderboardEntry(
    val userId: String = "",
    val displayName: String = "Explorador",
    val handle: String = "",
    val avatarType: String = "PRESET",
    val avatarValue: String = "",
    val rank: EconomicRank = EconomicRank.BRONCE,
    val rankLabel: String = "Bronce",
    val lifetimeEarned: Int = 0,
    val availableBalance: Int = 0,
    val publicBalanceSort: Int = 0,
    val showBalancePublicly: Boolean = true,
    val prestigeScore: Int = 0,
    val seasonId: String = EconomyWalletExt.DEFAULT_SEASON_ID,
    val seasonPoints: Int = 0,
    val collectiblesCount: Int = 0,
    val giftedPointsTotal: Int = 0,
    val receivedGiftsCount: Int = 0,
    val tradeVolumePoints: Int = 0,
    val equippedTitle: String = "",
    val equippedNameColorHex: String = "",
    val equippedCardStyleId: String = "",
    val activeClubId: String = "",
    val activeClubName: String = "",
    val activeClubBadge: String = "",
    val updatedAtMs: Long = 0L,
) {
    val formattedHandle: String
        get() = handle.trim().trimStart('@').lowercase().let { if (it.isNotBlank()) "@$it" else "" }

    fun metricFor(category: LeaderboardCategory): Int = when (category) {
        LeaderboardCategory.LIFETIME -> lifetimeEarned
        LeaderboardCategory.BALANCE -> if (showBalancePublicly) availableBalance else 0
        LeaderboardCategory.COLLECTORS -> collectiblesCount
        LeaderboardCategory.GENEROUS -> giftedPointsTotal
        LeaderboardCategory.SEASON -> seasonPoints
        LeaderboardCategory.MERCHANTS -> tradeVolumePoints
    }
}

enum class EconomySeasonStatus(val label: String) {
    UPCOMING("Próxima"),
    ACTIVE("Activa"),
    CLOSED("Finalizada");

    companion object {
        fun fromName(raw: String?): EconomySeasonStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UPCOMING
    }
}

data class EconomySeason(
    val seasonId: String = "",
    val name: String = "",
    val description: String = "",
    val themeAccentHex: String = "#38BDF8",
    val bonusMultiplier: Float = 1.0f,
    val targetPoints: Int = 5_000,
    val status: EconomySeasonStatus = EconomySeasonStatus.ACTIVE,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L,
)

enum class EconomyAdjustmentAction(val label: String) {
    EMIT("Emitir puntos"),
    BURN("Quemar / descontar puntos");

    companion object {
        fun fromName(raw: String?): EconomyAdjustmentAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EMIT
    }
}

data class EconomyAdjustmentRecord(
    val adjustmentId: String = "",
    val targetUserId: String = "",
    val targetLabel: String = "",
    val action: EconomyAdjustmentAction = EconomyAdjustmentAction.EMIT,
    val amount: Int = 0,
    val reason: String = "",
    val actorUid: String = "",
    val actorLabel: String = "",
    val createdAtMs: Long = 0L,
)

enum class InflationHealth(val label: String, val accentHex: String) {
    BALANCED("Equilibrada", "#22C55E"),
    EXPANSIVE("Expansión moderada", "#F59E0B"),
    HIGH_INFLATION("Riesgo inflacionario", "#EF4444"),
    DEFLATIONARY("Alta absorción", "#38BDF8"),
}

data class EconomyInflationMetrics(
    val totalUsersTracked: Int = 0,
    val totalLifetimeEmitted: Long = 0L,
    val totalCirculatingBalance: Long = 0L,
    val totalBurnedEstimated: Long = 0L,
    val totalManualEmits: Long = 0L,
    val totalManualBurns: Long = 0L,
    val totalGiftsTransferred: Long = 0L,
    val totalTradeVolume: Long = 0L,
    val activeAuctionsCount: Int = 0,
    val activeMissionsCount: Int = 0,
    val activePollsCount: Int = 0,
    val activeEventsCount: Int = 0,
    val activeClubsCount: Int = 0,
    val health: InflationHealth = InflationHealth.BALANCED,
    val burnRatio: Float = 0f,
    val giniCoefficient: Float = 0f,
    val topHolderShare: Float = 0f,
    val velocityEstimate: Float = 0f,
    val netEmissionPressure: Float = 0f,
    val marketState: MarketEconomyState = MarketEconomyState(),
    val riskFlags: List<String> = emptyList(),
)

object InflationAnalyzer {
    fun analyze(
        leaderboards: List<EconomyLeaderboardEntry>,
        adjustments: List<EconomyAdjustmentRecord>,
        activeAuctionsCount: Int = 0,
        activeMissionsCount: Int = 0,
        activePollsCount: Int = 0,
        activeEventsCount: Int = 0,
        activeClubsCount: Int = 0,
        macroPolicy: MacroPolicyConfig = MacroPolicyConfig(),
    ): EconomyInflationMetrics {
        val emitted = leaderboards.sumOf { it.lifetimeEarned.coerceAtLeast(0).toLong() }
        val circulating = leaderboards.sumOf { it.availableBalance.coerceAtLeast(0).toLong() }
        val burned = (emitted - circulating).coerceAtLeast(0L)
        val gifted = leaderboards.sumOf { it.giftedPointsTotal.coerceAtLeast(0).toLong() }
        val volume = leaderboards.sumOf { it.tradeVolumePoints.coerceAtLeast(0).toLong() }
        val balances = leaderboards.map { it.availableBalance.coerceAtLeast(0) }
        val manualEmits = adjustments
            .filter { it.action == EconomyAdjustmentAction.EMIT }
            .sumOf { it.amount.coerceAtLeast(0).toLong() }
        val manualBurns = adjustments
            .filter { it.action == EconomyAdjustmentAction.BURN }
            .sumOf { it.amount.coerceAtLeast(0).toLong() }

        val market = MacroEconomyEngine.evaluateMarket(
            totalLifetimeEmitted = emitted,
            totalCirculatingBalance = circulating,
            totalBurnedEstimated = burned,
            totalTradeVolume = volume,
            totalGiftsTransferred = gifted,
            balances = balances,
            policy = macroPolicy,
        )

        val ratio = market.burnRatio
        val flags = buildList {
            if (emitted >= 10_000L && ratio < 0.15f) {
                add("Baja absorción: menos del 15% de los puntos emitidos se ha consumido.")
            }
            if (emitted > 0L && manualEmits > emitted / 5L) {
                add("Emisión manual elevada: supera el 20% de los puntos históricos totales.")
            }
            if (circulating >= 5_000L && market.topHolderShare > 0.55f) {
                add("Alta concentración: una sola cuenta concentra más del 55% del saldo.")
            }
            if (balances.size >= 3 && market.giniCoefficient > 0.65f) {
                add("Desigualdad alta (Gini ${"%.2f".format(market.giniCoefficient)}): evalúa sumideros progresivos.")
            }
            if (market.velocityEstimate > 2.5f) {
                add("Velocidad monetaria alta (${"%.2f".format(market.velocityEstimate)}x): vigila transferencias P2P.")
            }
            if (activeAuctionsCount == 0 && emitted >= 25_000L) {
                add("Sin subastas activas para absorber saldos altos.")
            }
            if (macroPolicy.autoStabilizationEnabled && market.autoStabilizationActive && market.priceIndexMultiplier >= macroPolicy.normalized().maxPriceMultiplier) {
                add("Índice de precios en su techo configurado (${market.priceIndexMultiplier}x).")
            }
        }

        return EconomyInflationMetrics(
            totalUsersTracked = leaderboards.size,
            totalLifetimeEmitted = emitted,
            totalCirculatingBalance = circulating,
            totalBurnedEstimated = burned,
            totalManualEmits = manualEmits,
            totalManualBurns = manualBurns,
            totalGiftsTransferred = gifted,
            totalTradeVolume = volume,
            activeAuctionsCount = activeAuctionsCount,
            activeMissionsCount = activeMissionsCount,
            activePollsCount = activePollsCount,
            activeEventsCount = activeEventsCount,
            activeClubsCount = activeClubsCount,
            health = market.health,
            burnRatio = ratio,
            giniCoefficient = market.giniCoefficient,
            topHolderShare = market.topHolderShare,
            velocityEstimate = market.velocityEstimate,
            netEmissionPressure = market.netEmissionPressure,
            marketState = market,
            riskFlags = flags,
        )
    }
}

/**
 * Unified snapshot combining legacy claims/wallet/admin grants with the new economy extensions.
 */
data class UnifiedEconomySnapshot(
    val welcomeBonus: Int = 150,
    val baseAvailablePoints: Int = 0,
    val baseLifetimePoints: Int = 0,
    val walletExt: EconomyWalletExt = EconomyWalletExt(),
    val collectiblesCount: Int = 0,
    val badgesCount: Int = 0,
) {
    val availablePoints: Int
        get() = (baseAvailablePoints + walletExt.netAvailableDelta).coerceAtLeast(0)

    val lifetimeEarnedPoints: Int
        get() = (baseLifetimePoints + walletExt.netLifetimeDelta).coerceAtLeast(0)

    val rankProgress: RankProgress
        get() = RankCalculator.computeProgress(
            lifetimePoints = lifetimeEarnedPoints,
            collectiblesCount = collectiblesCount,
            badgesCount = badgesCount,
            seasonPoints = walletExt.seasonPoints,
            giftedPointsTotal = walletExt.giftsSentPoints,
        )

    val seasonLevel: SeasonLevelProgress
        get() = SeasonLevelCalculator.compute(walletExt.seasonPoints)
}
