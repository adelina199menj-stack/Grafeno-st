package com.example.domain.model.economy

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Admin-bounded macroeconomics policy governing automatic inflation response,
 * reward damping, and burn fees. Pure domain config (zero framework imports).
 */
data class MacroPolicyConfig(
    val autoStabilizationEnabled: Boolean = true,
    val targetBurnRatio: Float = 0.38f,
    val minPriceMultiplier: Float = 0.90f,
    val maxPriceMultiplier: Float = 1.35f,
    val minRewardMultiplier: Float = 0.70f,
    val maxRewardMultiplier: Float = 1.15f,
    val baseP2pFeeRate: Float = 0.06f,
    val baseAuctionFeeRate: Float = 0.05f,
    val starterPriceProtection: Boolean = true,
) {
    fun normalized(): MacroPolicyConfig {
        val safeMinPrice = minPriceMultiplier.coerceIn(0.75f, 1.05f)
        val safeMaxPrice = maxPriceMultiplier.coerceIn(maxOf(1.00f, safeMinPrice), 1.75f)
        val safeMinReward = minRewardMultiplier.coerceIn(0.50f, 1.00f)
        val safeMaxReward = maxRewardMultiplier.coerceIn(maxOf(1.00f, safeMinReward), 1.50f)
        return copy(
            targetBurnRatio = targetBurnRatio.coerceIn(0.15f, 0.70f),
            minPriceMultiplier = safeMinPrice,
            maxPriceMultiplier = safeMaxPrice,
            minRewardMultiplier = safeMinReward,
            maxRewardMultiplier = safeMaxReward,
            baseP2pFeeRate = baseP2pFeeRate.coerceIn(0f, 0.20f),
            baseAuctionFeeRate = baseAuctionFeeRate.coerceIn(0f, 0.15f),
        )
    }
}

/**
 * Deterministic snapshot of live market conditions derived from supply, burn ratio,
 * wealth concentration (Gini), and monetary velocity.
 */
data class MarketEconomyState(
    val health: InflationHealth = InflationHealth.BALANCED,
    val autoStabilizationActive: Boolean = true,
    val priceIndexMultiplier: Float = 1.0f,
    val rewardDampingMultiplier: Float = 1.0f,
    val p2pTransferFeeRate: Float = 0.06f,
    val auctionBuyerFeeRate: Float = 0.05f,
    val burnRatio: Float = 0f,
    val targetBurnRatio: Float = 0.38f,
    val giniCoefficient: Float = 0f,
    val topHolderShare: Float = 0f,
    val velocityEstimate: Float = 0f,
    val netEmissionPressure: Float = 0f,
    val userSummary: String = "Mercado equilibrado con precios y recompensas estándar.",
    val adminDiagnosis: String = "Datos iniciales insuficientes para activar ajustes agresivos.",
) {
    val cpiIndexPoints: Int get() = (priceIndexMultiplier * 100f).roundToInt()
    val priceDeltaPercent: Int get() = ((priceIndexMultiplier - 1.0f) * 100f).roundToInt()
    val rewardDeltaPercent: Int get() = ((rewardDampingMultiplier - 1.0f) * 100f).roundToInt()
    val isInflationary: Boolean get() = priceIndexMultiplier > 1.01f
    val isDeflationary: Boolean get() = priceIndexMultiplier < 0.99f
}

/**
 * Single transparent price breakdown rendered consistently across Store, Gifts,
 * Clubs, and Auctions.
 */
data class EffectivePriceQuote(
    val basePrice: Int,
    val marketAdjustedPrice: Int,
    val marketAdjustment: Int,
    val rankDiscount: Int,
    val feeBurned: Int,
    val finalCost: Int,
    val recipientNet: Int,
    val priceMultiplierApplied: Float,
    val discountRateApplied: Float,
    val feeRateApplied: Float,
    val protectedByStarterRule: Boolean = false,
)

/**
 * Result of a deterministic multi-day macroeconomic simulation.
 */
data class MacroSimulationResult(
    val days: Int,
    val finalCirculating: Long,
    val finalEmitted: Long,
    val finalBurned: Long,
    val finalBurnRatio: Float,
    val finalPriceMultiplier: Float,
    val finalHealth: InflationHealth,
)

object MacroEconomyEngine {
    const val MIN_EMITTED_FOR_AUTO_ADJUST = 2_000L
    const val STARTER_PROTECTION_MAX_PRICE = 120
    const val MIN_ACTIVE_FEE_RATE = 0.01f

    /**
     * Exact Gini coefficient in [0, 1] for non-negative balances.
     * 0 = perfect equality, 1 = complete concentration in one account.
     */
    fun computeGini(balances: List<Int>): Float {
        val clean = balances.filter { it > 0 }.sorted()
        val n = clean.size
        if (n <= 1) return 0f
        val total = clean.sumOf { it.toLong() }.toDouble()
        if (total <= 0.0) return 0f
        var weightedSum = 0.0
        for (i in 0 until n) {
            weightedSum += (2.0 * (i + 1) - n - 1.0) * clean[i].toDouble()
        }
        return (weightedSum / (n.toDouble() * total)).toFloat().coerceIn(0f, 1f)
    }

    fun evaluateMarket(
        totalLifetimeEmitted: Long,
        totalCirculatingBalance: Long,
        totalBurnedEstimated: Long,
        totalTradeVolume: Long,
        totalGiftsTransferred: Long,
        balances: List<Int>,
        policy: MacroPolicyConfig = MacroPolicyConfig(),
    ): MarketEconomyState {
        val cfg = policy.normalized()
        val emitted = totalLifetimeEmitted.coerceAtLeast(0L)
        val circulating = totalCirculatingBalance.coerceAtLeast(0L)
        val burned = totalBurnedEstimated.coerceAtLeast(0L)
        val burnRatio = if (emitted > 0L) (burned.toFloat() / emitted.toFloat()).coerceIn(0f, 1f) else 0f
        val gini = computeGini(balances)
        val topHolder = balances.maxOrNull()?.coerceAtLeast(0)?.toLong() ?: 0L
        val topShare = if (circulating > 0L) (topHolder.toFloat() / circulating.toFloat()).coerceIn(0f, 1f) else 0f
        val activity = (totalTradeVolume.coerceAtLeast(0L) + totalGiftsTransferred.coerceAtLeast(0L)).toFloat()
        val velocity = if (circulating > 0L) (activity / circulating.toFloat()).coerceIn(0f, 10f) else 0f

        // Positive pressure = too much circulating supply vs target burn; negative = strong absorption.
        val rawGap = cfg.targetBurnRatio - burnRatio
        val concentrationPressure = if (balances.size >= 3 && gini > 0.55f) ((gini - 0.55f) * 0.25f) else 0f
        val velocityPressure = if (velocity > 1.8f) ((velocity - 1.8f) * 0.04f).coerceAtMost(0.10f) else 0f
        val netPressure = (rawGap + concentrationPressure + velocityPressure).coerceIn(-0.6f, 0.6f)

        val health = when {
            emitted < 1_000L -> InflationHealth.BALANCED
            burnRatio < 0.15f -> InflationHealth.HIGH_INFLATION
            burnRatio < 0.30f -> InflationHealth.EXPANSIVE
            burnRatio > 0.72f -> InflationHealth.DEFLATIONARY
            else -> InflationHealth.BALANCED
        }

        val hasEnoughVolume = emitted >= MIN_EMITTED_FOR_AUTO_ADJUST
        if (!cfg.autoStabilizationEnabled || !hasEnoughVolume) {
            val diag = if (!cfg.autoStabilizationEnabled) {
                "Estabilización automática desactivada por administración. Se aplican precios 1.00x y comisiones base."
            } else {
                "Masa histórica aún baja (${emitted} pts < $MIN_EMITTED_FOR_AUTO_ADJUST pts). Ajustes dinámicos en espera."
            }
            return MarketEconomyState(
                health = health,
                autoStabilizationActive = false,
                priceIndexMultiplier = 1.0f,
                rewardDampingMultiplier = 1.0f,
                p2pTransferFeeRate = cfg.baseP2pFeeRate,
                auctionBuyerFeeRate = cfg.baseAuctionFeeRate,
                burnRatio = burnRatio,
                targetBurnRatio = cfg.targetBurnRatio,
                giniCoefficient = gini,
                topHolderShare = topShare,
                velocityEstimate = velocity,
                netEmissionPressure = netPressure,
                userSummary = "Mercado estable (1.00x) · Tarifas base activas.",
                adminDiagnosis = diag,
            )
        }

        // Smooth bounded adjustment around 1.0x using netPressure.
        val rawPriceMult = 1.0f + (netPressure * 0.90f)
        val priceMult = rawPriceMult.coerceIn(cfg.minPriceMultiplier, cfg.maxPriceMultiplier)

        val rawRewardMult = 1.0f - (netPressure * 0.72f)
        val rewardMult = rawRewardMult.coerceIn(cfg.minRewardMultiplier, cfg.maxRewardMultiplier)

        // Increase P2P/auction burn fees mildly under inflation, ease mildly under high absorption.
        val p2pFee = if (cfg.baseP2pFeeRate <= 0f) {
            0f
        } else {
            (cfg.baseP2pFeeRate + (netPressure * 0.12f)).coerceIn(MIN_ACTIVE_FEE_RATE, 0.20f)
        }
        val auctionFee = if (cfg.baseAuctionFeeRate <= 0f) {
            0f
        } else {
            (cfg.baseAuctionFeeRate + (netPressure * 0.08f)).coerceIn(MIN_ACTIVE_FEE_RATE, 0.15f)
        }

        val priceRounded = (priceMult * 100f).roundToInt() / 100f
        val rewardRounded = (rewardMult * 100f).roundToInt() / 100f
        val userSummary = when (health) {
            InflationHealth.HIGH_INFLATION ->
                "Inflación alta: precios ${priceRounded}x y recompensas ajustadas para proteger el valor de tus puntos."
            InflationHealth.EXPANSIVE ->
                "Expansión moderada: ajuste leve de precios (${priceRounded}x) y comisiones para mantener equilibrio."
            InflationHealth.DEFLATIONARY ->
                "Alta absorción: descuentos de mercado (${priceRounded}x) e incentivo temporal en recompensas."
            InflationHealth.BALANCED ->
                "Mercado equilibrado (${priceRounded}x). Precios, comisiones y recompensas en rango saludable."
        }
        val adminDiagnosis = buildString {
            append("Burn ${(burnRatio * 100f).roundToInt()}% (obj. ${(cfg.targetBurnRatio * 100f).roundToInt()}%) · ")
            append("Gini ${"%.2f".format(gini)} · ")
            append("Vel. ${"%.2f".format(velocity)}x · ")
            append("CPI ${(priceRounded * 100f).roundToInt()} · ")
            append("Recompensas ${rewardRounded}x")
        }

        return MarketEconomyState(
            health = health,
            autoStabilizationActive = true,
            priceIndexMultiplier = priceRounded,
            rewardDampingMultiplier = rewardRounded,
            p2pTransferFeeRate = p2pFee,
            auctionBuyerFeeRate = auctionFee,
            burnRatio = burnRatio,
            targetBurnRatio = cfg.targetBurnRatio,
            giniCoefficient = gini,
            topHolderShare = topShare,
            velocityEstimate = velocity,
            netEmissionPressure = netPressure,
            userSummary = userSummary,
            adminDiagnosis = adminDiagnosis,
        )
    }

    /**
     * Deterministic multi-day simulation proving how automatic stabilization contains
     * monetary drift compared to static pricing.
     */
    fun simulateCycles(
        days: Int,
        activeUsers: Int,
        dailyBaseEmitPerUser: Int,
        dailyBaseBurnPerUser: Int,
        policy: MacroPolicyConfig,
    ): MacroSimulationResult {
        val users = activeUsers.coerceAtLeast(1)
        val safeDays = days.coerceIn(1, 365)
        var emitted = users * 150L
        var circulating = emitted
        var lastMarket = evaluateMarket(
            totalLifetimeEmitted = emitted,
            totalCirculatingBalance = circulating,
            totalBurnedEstimated = 0L,
            totalTradeVolume = 0L,
            totalGiftsTransferred = 0L,
            balances = List(users) { 150 },
            policy = policy,
        )
        var totalVolume = 0L

        repeat(safeDays) {
            val dayEmit = (users.toDouble() * dailyBaseEmitPerUser.coerceAtLeast(0) * lastMarket.rewardDampingMultiplier)
                .roundToInt().toLong().coerceAtLeast(0L)
            val rawBurn = (users.toDouble() * dailyBaseBurnPerUser.coerceAtLeast(0) * lastMarket.priceIndexMultiplier)
                .roundToInt().toLong().coerceAtLeast(0L)
            val dayBurn = rawBurn.coerceAtMost(circulating + dayEmit)
            emitted += dayEmit
            circulating = (circulating + dayEmit - dayBurn).coerceAtLeast(0L)
            totalVolume += dayBurn
            val avgBalance = (circulating / users).coerceAtLeast(0L).toInt()
            lastMarket = evaluateMarket(
                totalLifetimeEmitted = emitted,
                totalCirculatingBalance = circulating,
                totalBurnedEstimated = (emitted - circulating).coerceAtLeast(0L),
                totalTradeVolume = totalVolume,
                totalGiftsTransferred = totalVolume / 5L,
                balances = List(users) { avgBalance },
                policy = policy,
            )
        }
        return MacroSimulationResult(
            days = safeDays,
            finalCirculating = circulating,
            finalEmitted = emitted,
            finalBurned = (emitted - circulating).coerceAtLeast(0L),
            finalBurnRatio = lastMarket.burnRatio,
            finalPriceMultiplier = lastMarket.priceIndexMultiplier,
            finalHealth = lastMarket.health,
        )
    }
}

object EconomyPricingEngine {

    /**
     * Quotes a Store cosmetic purchase combining market CPI multiplier and Rank discount.
     * Starter items at or below [MacroEconomyEngine.STARTER_PROTECTION_MAX_PRICE] are shielded
     * from upward inflationary surges when starter protection is enabled.
     */
    fun quotePurchase(
        basePrice: Int,
        isFreeStarter: Boolean,
        market: MarketEconomyState,
        rank: EconomicRank,
        lifetimePoints: Int = rank.minLifetimePoints,
        starterPriceProtection: Boolean = true,
    ): EffectivePriceQuote {
        val safeBase = basePrice.coerceAtLeast(0)
        if (isFreeStarter || safeBase == 0) {
            return EffectivePriceQuote(0, 0, 0, 0, 0, 0, 0, 1.0f, 0f, 0f, true)
        }
        val protected = starterPriceProtection &&
            safeBase <= MacroEconomyEngine.STARTER_PROTECTION_MAX_PRICE &&
            market.priceIndexMultiplier > 1.0f
        val effectiveMult = if (protected) 1.0f else market.priceIndexMultiplier
        val marketAdjusted = (safeBase * effectiveMult).roundToInt().coerceAtLeast(1)
        val perks = RankPerksCatalog.forRank(rank, lifetimePoints)
        val discount = (marketAdjusted * perks.storeDiscountRate).roundToInt()
            .coerceIn(0, (marketAdjusted - 1).coerceAtLeast(0))
        val finalCost = (marketAdjusted - discount).coerceAtLeast(1)
        return EffectivePriceQuote(
            basePrice = safeBase,
            marketAdjustedPrice = marketAdjusted,
            marketAdjustment = marketAdjusted - safeBase,
            rankDiscount = discount,
            feeBurned = finalCost,
            finalCost = finalCost,
            recipientNet = 0,
            priceMultiplierApplied = effectiveMult,
            discountRateApplied = perks.storeDiscountRate,
            feeRateApplied = 0f,
            protectedByStarterRule = protected,
        )
    }

    fun quoteClubAction(
        baseCost: Int,
        market: MarketEconomyState,
        rank: EconomicRank,
        lifetimePoints: Int = rank.minLifetimePoints,
    ): EffectivePriceQuote {
        val safeBase = baseCost.coerceAtLeast(0)
        if (safeBase == 0) {
            return EffectivePriceQuote(0, 0, 0, 0, 0, 0, 0, 1.0f, 0f, 0f, false)
        }
        val adjusted = (safeBase * market.priceIndexMultiplier).roundToInt().coerceAtLeast(1)
        val perks = RankPerksCatalog.forRank(rank, lifetimePoints)
        val discount = (adjusted * perks.storeDiscountRate).roundToInt()
            .coerceIn(0, (adjusted - 1).coerceAtLeast(0))
        val finalCost = (adjusted - discount).coerceAtLeast(1)
        return EffectivePriceQuote(
            basePrice = safeBase,
            marketAdjustedPrice = adjusted,
            marketAdjustment = adjusted - safeBase,
            rankDiscount = discount,
            feeBurned = finalCost,
            finalCost = finalCost,
            recipientNet = 0,
            priceMultiplierApplied = market.priceIndexMultiplier,
            discountRateApplied = perks.storeDiscountRate,
            feeRateApplied = 0f,
        )
    }

    /**
     * Quotes a P2P gift transfer. Fee is burned from the gross amount sent so gifts
     * stay clear and never exceed the user's entered amount. High ranks reduce fees
     * down to a 1% minimum floor when fees are enabled.
     */
    fun quoteGift(
        grossAmount: Int,
        market: MarketEconomyState,
        rank: EconomicRank,
        lifetimePoints: Int = rank.minLifetimePoints,
    ): EffectivePriceQuote {
        val safeGross = grossAmount.coerceAtLeast(0)
        if (safeGross == 0) {
            return EffectivePriceQuote(0, 0, 0, 0, 0, 0, 0, 1.0f, 0f, 0f)
        }
        val perks = RankPerksCatalog.forRank(rank, lifetimePoints)
        val effectiveRate = if (market.p2pTransferFeeRate <= 0f) {
            0f
        } else {
            (market.p2pTransferFeeRate * (1f - perks.feeDiscountFactor))
                .coerceIn(MacroEconomyEngine.MIN_ACTIVE_FEE_RATE, 0.20f)
        }
        val baseFee = (safeGross * market.p2pTransferFeeRate).roundToInt()
        val fee = if (effectiveRate <= 0f) 0 else (safeGross * effectiveRate).roundToInt().coerceIn(1, (safeGross - 1).coerceAtLeast(0))
        val feeDiscount = (baseFee - fee).coerceAtLeast(0)
        val net = (safeGross - fee).coerceAtLeast(1)
        return EffectivePriceQuote(
            basePrice = safeGross,
            marketAdjustedPrice = safeGross,
            marketAdjustment = 0,
            rankDiscount = feeDiscount,
            feeBurned = fee,
            finalCost = safeGross,
            recipientNet = net,
            priceMultiplierApplied = 1.0f,
            discountRateApplied = perks.feeDiscountFactor,
            feeRateApplied = effectiveRate,
        )
    }

    /**
     * Estimates the burn fee included on an auction bid so the bidder sees the exact
     * deflationary sink contribution before confirming.
     */
    fun quoteAuctionBid(
        bidAmount: Int,
        market: MarketEconomyState,
        rank: EconomicRank,
        lifetimePoints: Int = rank.minLifetimePoints,
    ): EffectivePriceQuote {
        val safeBid = bidAmount.coerceAtLeast(0)
        if (safeBid == 0) {
            return EffectivePriceQuote(0, 0, 0, 0, 0, 0, 0, 1.0f, 0f, 0f)
        }
        val perks = RankPerksCatalog.forRank(rank, lifetimePoints)
        val effectiveRate = if (market.auctionBuyerFeeRate <= 0f) {
            0f
        } else {
            (market.auctionBuyerFeeRate * (1f - perks.feeDiscountFactor))
                .coerceIn(MacroEconomyEngine.MIN_ACTIVE_FEE_RATE, 0.15f)
        }
        val baseFee = (safeBid * market.auctionBuyerFeeRate).roundToInt()
        val fee = if (effectiveRate <= 0f) 0 else (safeBid * effectiveRate).roundToInt().coerceAtLeast(1)
        return EffectivePriceQuote(
            basePrice = safeBid,
            marketAdjustedPrice = safeBid,
            marketAdjustment = 0,
            rankDiscount = (baseFee - fee).coerceAtLeast(0),
            feeBurned = fee,
            finalCost = safeBid + fee,
            recipientNet = 0,
            priceMultiplierApplied = 1.0f,
            discountRateApplied = perks.feeDiscountFactor,
            feeRateApplied = effectiveRate,
        )
    }

    /**
     * Computes effective reward points combining base reward, season bonus multiplier,
     * macro reward damping (controls inflation), and subtle rank prestige bonus.
     */
    fun effectiveMissionReward(
        baseReward: Int,
        seasonMultiplier: Float = 1.0f,
        market: MarketEconomyState = MarketEconomyState(),
        rank: EconomicRank = EconomicRank.BRONCE,
        lifetimePoints: Int = rank.minLifetimePoints,
    ): Int {
        val safeBase = baseReward.coerceAtLeast(0)
        if (safeBase == 0) return 0
        val perks = RankPerksCatalog.forRank(rank, lifetimePoints)
        val safeSeason = seasonMultiplier.coerceIn(1.0f, 3.0f)
        val raw = safeBase.toDouble() * safeSeason * market.rewardDampingMultiplier * perks.missionBonusMultiplier
        return abs(raw).roundToInt().coerceIn(1, 10_000)
    }
}
