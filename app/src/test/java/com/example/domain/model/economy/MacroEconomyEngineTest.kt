package com.example.domain.model.economy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroEconomyEngineTest {

    @Test
    fun computeGini_handlesEmptySingleEqualAndSkewedDistributions() {
        assertEquals(0f, MacroEconomyEngine.computeGini(emptyList()), 0.001f)
        assertEquals(0f, MacroEconomyEngine.computeGini(listOf(500)), 0.001f)
        assertEquals(0f, MacroEconomyEngine.computeGini(listOf(100, 100, 100, 100)), 0.001f)

        val skewed = MacroEconomyEngine.computeGini(listOf(10, 10, 10, 10, 10_000))
        assertTrue("Expected high Gini for skewed balances, got $skewed", skewed > 0.70f)
    }

    @Test
    fun evaluateMarket_waitsForMinimumVolumeAndRespectsAdminDisable() {
        val lowVolume = MacroEconomyEngine.evaluateMarket(
            totalLifetimeEmitted = 1_500L,
            totalCirculatingBalance = 1_450L,
            totalBurnedEstimated = 50L,
            totalTradeVolume = 50L,
            totalGiftsTransferred = 0L,
            balances = listOf(500, 500, 450),
            policy = MacroPolicyConfig(autoStabilizationEnabled = true),
        )
        assertFalse(lowVolume.autoStabilizationActive)
        assertEquals(1.0f, lowVolume.priceIndexMultiplier, 0.001f)
        assertEquals(1.0f, lowVolume.rewardDampingMultiplier, 0.001f)

        val disabled = MacroEconomyEngine.evaluateMarket(
            totalLifetimeEmitted = 50_000L,
            totalCirculatingBalance = 48_000L,
            totalBurnedEstimated = 2_000L,
            totalTradeVolume = 2_000L,
            totalGiftsTransferred = 1_000L,
            balances = listOf(20_000, 20_000, 8_000),
            policy = MacroPolicyConfig(autoStabilizationEnabled = false, baseP2pFeeRate = 0.06f),
        )
        assertFalse(disabled.autoStabilizationActive)
        assertEquals(1.0f, disabled.priceIndexMultiplier, 0.001f)
        assertEquals(0.06f, disabled.p2pTransferFeeRate, 0.001f)
    }

    @Test
    fun evaluateMarket_raisesPricesAndDampsRewardsUnderHighInflationWithHardClamps() {
        val policy = MacroPolicyConfig(
            autoStabilizationEnabled = true,
            targetBurnRatio = 0.40f,
            minPriceMultiplier = 0.90f,
            maxPriceMultiplier = 1.25f,
            minRewardMultiplier = 0.75f,
            maxRewardMultiplier = 1.15f,
            baseP2pFeeRate = 0.06f,
            baseAuctionFeeRate = 0.05f,
        )
        val inflated = MacroEconomyEngine.evaluateMarket(
            totalLifetimeEmitted = 100_000L,
            totalCirculatingBalance = 95_000L,
            totalBurnedEstimated = 5_000L,
            totalTradeVolume = 5_000L,
            totalGiftsTransferred = 10_000L,
            balances = listOf(80_000, 5_000, 5_000, 5_000),
            policy = policy,
        )
        assertTrue(inflated.autoStabilizationActive)
        assertEquals(InflationHealth.HIGH_INFLATION, inflated.health)
        assertTrue(inflated.priceIndexMultiplier > 1.0f)
        assertTrue(inflated.priceIndexMultiplier <= 1.25f)
        assertTrue(inflated.rewardDampingMultiplier < 1.0f)
        assertTrue(inflated.rewardDampingMultiplier >= 0.75f)
        assertTrue(inflated.p2pTransferFeeRate > policy.baseP2pFeeRate)
        assertTrue(inflated.auctionBuyerFeeRate > policy.baseAuctionFeeRate)
        assertTrue(inflated.giniCoefficient > 0.55f)
    }

    @Test
    fun evaluateMarket_discountsPricesAndBoostsRewardsUnderDeflation() {
        val policy = MacroPolicyConfig(autoStabilizationEnabled = true, targetBurnRatio = 0.38f)
        val deflation = MacroEconomyEngine.evaluateMarket(
            totalLifetimeEmitted = 80_000L,
            totalCirculatingBalance = 16_000L,
            totalBurnedEstimated = 64_000L,
            totalTradeVolume = 64_000L,
            totalGiftsTransferred = 2_000L,
            balances = listOf(4_000, 4_000, 4_000, 4_000),
            policy = policy,
        )
        assertEquals(InflationHealth.DEFLATIONARY, deflation.health)
        assertTrue(deflation.priceIndexMultiplier < 1.0f)
        assertTrue(deflation.rewardDampingMultiplier > 1.0f)
    }

    @Test
    fun simulateCycles_autoStabilizationImprovesBurnRatioComparedToStatic() {
        val basePolicy = MacroPolicyConfig(
            targetBurnRatio = 0.40f,
            minPriceMultiplier = 0.90f,
            maxPriceMultiplier = 1.35f,
            minRewardMultiplier = 0.70f,
            maxRewardMultiplier = 1.15f,
        )
        val staticResult = MacroEconomyEngine.simulateCycles(
            days = 30,
            activeUsers = 50,
            dailyBaseEmitPerUser = 100,
            dailyBaseBurnPerUser = 20,
            policy = basePolicy.copy(autoStabilizationEnabled = false),
        )
        val autoResult = MacroEconomyEngine.simulateCycles(
            days = 30,
            activeUsers = 50,
            dailyBaseEmitPerUser = 100,
            dailyBaseBurnPerUser = 20,
            policy = basePolicy.copy(autoStabilizationEnabled = true),
        )
        assertTrue(
            "Auto burn ratio (${autoResult.finalBurnRatio}) should exceed static (${staticResult.finalBurnRatio})",
            autoResult.finalBurnRatio > staticResult.finalBurnRatio,
        )
        assertTrue(
            "Auto circulating (${autoResult.finalCirculating}) should be below static (${staticResult.finalCirculating})",
            autoResult.finalCirculating < staticResult.finalCirculating,
        )
    }

    @Test
    fun pricingEngine_protectsStarterItemsAppliesRankDiscountsAndKeepsFeeFloor() {
        val hotMarket = MarketEconomyState(
            health = InflationHealth.HIGH_INFLATION,
            autoStabilizationActive = true,
            priceIndexMultiplier = 1.30f,
            rewardDampingMultiplier = 0.80f,
            p2pTransferFeeRate = 0.08f,
            auctionBuyerFeeRate = 0.06f,
        )

        val starterQuote = EconomyPricingEngine.quotePurchase(
            basePrice = 100,
            isFreeStarter = false,
            market = hotMarket,
            rank = EconomicRank.BRONCE,
            starterPriceProtection = true,
        )
        assertTrue(starterQuote.protectedByStarterRule)
        assertEquals(100, starterQuote.finalCost)

        val premiumEliteQuote = EconomyPricingEngine.quotePurchase(
            basePrice = 500,
            isFreeStarter = false,
            market = hotMarket,
            rank = EconomicRank.ELITE,
            lifetimePoints = RankCalculator.ELITE_III_MIN,
            starterPriceProtection = true,
        )
        assertFalse(premiumEliteQuote.protectedByStarterRule)
        // 500 * 1.30 = 650; Élite III discount = 18% -> 117 off -> 533
        assertEquals(650, premiumEliteQuote.marketAdjustedPrice)
        assertEquals(533, premiumEliteQuote.finalCost)

        val giftBronze = EconomyPricingEngine.quoteGift(100, hotMarket, EconomicRank.BRONCE)
        assertEquals(8, giftBronze.feeBurned)
        assertEquals(92, giftBronze.recipientNet)

        val giftEliteLowFeeMarket = EconomyPricingEngine.quoteGift(
            grossAmount = 200,
            market = hotMarket.copy(p2pTransferFeeRate = 0.02f),
            rank = EconomicRank.ELITE,
            lifetimePoints = RankCalculator.ELITE_III_MIN,
        )
        // Floor is 1% when p2p fees are enabled -> 2 pts burned.
        assertEquals(0.01f, giftEliteLowFeeMarket.feeRateApplied, 0.0001f)
        assertEquals(2, giftEliteLowFeeMarket.feeBurned)
        assertEquals(198, giftEliteLowFeeMarket.recipientNet)

        val capElite3 = RankPerksCatalog.effectiveDailyGiftCap(1_000, EconomicRank.ELITE, RankCalculator.ELITE_III_MIN)
        assertEquals(1_800, capElite3)
    }

    @Test
    fun missionEvaluator_enforcesRankGatePreviewGuardAndEffectiveReward() {
        val market = MarketEconomyState(rewardDampingMultiplier = 0.80f, autoStabilizationActive = true)
        val lockedMission = MissionDefinition(
            missionId = "m_gold",
            title = "Contrato Oro",
            period = MissionPeriod.WEEKLY,
            triggerType = MissionTriggerType.EPISODES_WATCHED,
            targetCount = 2,
            rewardPoints = 100,
            seasonPointsReward = 100,
            minRankRequired = EconomicRank.ORO,
            isPreview = false,
        )
        val previewMission = lockedMission.copy(
            missionId = "m_prev",
            minRankRequired = EconomicRank.BRONCE,
            isPreview = true,
        )
        val snapshot = MissionProgressSnapshot(episodesWatched = 5)

        val bronzeEval = MissionEvaluator.evaluateAll(
            definitions = listOf(lockedMission, previewMission),
            snapshot = snapshot,
            claimedIds = emptySet(),
            dayKey = "2026-01-15",
            weekKey = "2026-W03",
            userRank = EconomicRank.BRONCE,
            marketState = market,
        )
        val goldForBronze = bronzeEval.first { it.definition.missionId == "m_gold" }
        assertTrue(goldForBronze.isLockedByRank)
        assertFalse(goldForBronze.canClaim)
        assertEquals(80, goldForBronze.effectiveRewardPoints)

        val previewForBronze = bronzeEval.first { it.definition.missionId == "m_prev" }
        assertFalse(previewForBronze.canClaim)

        val goldEval = MissionEvaluator.evaluateAll(
            definitions = listOf(lockedMission),
            snapshot = snapshot,
            claimedIds = emptySet(),
            dayKey = "2026-01-15",
            weekKey = "2026-W03",
            userRank = EconomicRank.ORO,
            lifetimePoints = EconomicRank.ORO.minLifetimePoints,
            marketState = market,
        ).first()
        assertFalse(goldEval.isLockedByRank)
        assertTrue(goldEval.canClaim)
        // 100 * 0.80 (market) * 1.05 (Oro bonus) = 84
        assertEquals(84, goldEval.effectiveRewardPoints)
    }

    @Test
    fun auctionBidValidator_enforcesMinimumRankRequired() {
        val now = 2_000_000L
        val rareAuction = AuctionListing(
            auctionId = "a_rare",
            title = "Emblema Élite",
            startingBid = 500,
            currentBid = 0,
            minIncrement = 50,
            status = AuctionStatus.ACTIVE,
            minRankRequired = EconomicRank.ORO,
            startsAtMs = now - 5_000L,
            endsAtMs = now + 60_000L,
        )
        val rejected = AuctionBidValidator.validate(
            listing = rareAuction,
            bidderId = "u_bronze",
            bidAmount = 600,
            bidderAvailableBalance = 2_000,
            isSanctioned = false,
            nowMs = now,
            bidderRank = EconomicRank.PLATA,
        )
        assertTrue(rejected is AuctionBidValidationResult.Rejected)

        val allowed = AuctionBidValidator.validate(
            listing = rareAuction,
            bidderId = "u_gold",
            bidAmount = 600,
            bidderAvailableBalance = 2_000,
            isSanctioned = false,
            nowMs = now,
            bidderRank = EconomicRank.ORO,
        )
        assertTrue(allowed is AuctionBidValidationResult.Valid)
    }
}
