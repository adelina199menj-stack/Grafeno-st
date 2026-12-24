package com.example.domain.model.economy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EconomyCalculatorsTest {

    @Test
    fun rankCalculator_respectsAllThresholdsAndEliteDivisions() {
        assertEquals(EconomicRank.BRONCE, RankCalculator.computeRank(0))
        assertEquals(EconomicRank.BRONCE, RankCalculator.computeRank(999))
        assertEquals(EconomicRank.PLATA, RankCalculator.computeRank(1_000))
        assertEquals(EconomicRank.ORO, RankCalculator.computeRank(5_000))
        assertEquals(EconomicRank.PLATINO, RankCalculator.computeRank(15_000))
        assertEquals(EconomicRank.ELITE, RankCalculator.computeRank(40_000))

        val elite1 = RankCalculator.computeProgress(lifetimePoints = 40_000)
        assertEquals("Élite I", elite1.fullLabel)
        val elite2 = RankCalculator.computeProgress(lifetimePoints = 70_000)
        assertEquals("Élite II", elite2.fullLabel)
        val elite3 = RankCalculator.computeProgress(lifetimePoints = 120_000)
        assertEquals("Élite III", elite3.fullLabel)
        assertTrue(elite3.isMaxTier)
    }

    @Test
    fun rankCalculator_spendingDoesNotDropLifetimeRank() {
        val beforeSpend = RankCalculator.computeProgress(lifetimePoints = 16_000, badgesCount = 2)
        val afterSpend = RankCalculator.computeProgress(lifetimePoints = 16_000, badgesCount = 2)
        assertEquals(beforeSpend.rank, afterSpend.rank)
        assertEquals(EconomicRank.PLATINO, afterSpend.rank)
        assertTrue(afterSpend.prestigeScore > 0)
    }

    @Test
    fun seasonLevelCalculator_progressClampsAndAdvances() {
        val lvl1 = SeasonLevelCalculator.compute(0)
        assertEquals(1, lvl1.level)
        assertEquals(0f, lvl1.progressFraction, 0.001f)

        val lvlMid = SeasonLevelCalculator.compute(1_250)
        assertTrue(lvlMid.level >= 2)
        assertTrue(lvlMid.progressFraction in 0f..1f)
    }

    @Test
    fun giftAntiFraudValidator_blocksInvalidAndFlagsAnomalies() {
        val policy = GiftLimitPolicy(
            maxSingleGift = 500,
            dailySendCap = 1_000,
            dailyReceiveCap = 1_500,
            cooldownSeconds = 60,
            anomalyAlertThreshold = 300,
        )
        val now = 1_000_000L
        val dayKey = "2026-01-15"

        val selfGift = GiftAntiFraudValidator.validate(
            senderId = "u1",
            receiverId = "u1",
            amountPoints = 50,
            senderAvailableBalance = 500,
            senderIsSanctioned = false,
            senderLimitState = null,
            receiverLimitState = null,
            policy = policy,
            nowMs = now,
            dayKey = dayKey,
        )
        assertTrue(selfGift is GiftValidationResult.Rejected)

        val blocked = GiftAntiFraudValidator.validate(
            senderId = "u1",
            receiverId = "u2",
            amountPoints = 50,
            senderAvailableBalance = 500,
            senderIsSanctioned = true,
            senderLimitState = null,
            receiverLimitState = null,
            policy = policy,
            nowMs = now,
            dayKey = dayKey,
        )
        assertTrue(blocked is GiftValidationResult.Rejected)

        val cooldown = GiftAntiFraudValidator.validate(
            senderId = "u1",
            receiverId = "u2",
            amountPoints = 50,
            senderAvailableBalance = 500,
            senderIsSanctioned = false,
            senderLimitState = GiftDailyLimitState(dayKey = dayKey, lastSentAtMs = now - 10_000L),
            receiverLimitState = null,
            policy = policy,
            nowMs = now,
            dayKey = dayKey,
        )
        assertTrue(cooldown is GiftValidationResult.Rejected)

        val dailyCap = GiftAntiFraudValidator.validate(
            senderId = "u1",
            receiverId = "u2",
            amountPoints = 200,
            senderAvailableBalance = 1_000,
            senderIsSanctioned = false,
            senderLimitState = GiftDailyLimitState(dayKey = dayKey, sentPointsToday = 900, lastSentAtMs = 0L),
            receiverLimitState = null,
            policy = policy,
            nowMs = now,
            dayKey = dayKey,
        )
        assertTrue(dailyCap is GiftValidationResult.Rejected)

        val anomaly = GiftAntiFraudValidator.validate(
            senderId = "u1",
            receiverId = "u2",
            amountPoints = 350,
            senderAvailableBalance = 1_000,
            senderIsSanctioned = false,
            senderLimitState = null,
            receiverLimitState = null,
            policy = policy,
            nowMs = now,
            dayKey = dayKey,
        )
        assertTrue(anomaly is GiftValidationResult.Allowed)
        assertTrue((anomaly as GiftValidationResult.Allowed).flagAnomaly)
    }

    @Test
    fun auctionBidValidator_enforcesStatusBalanceMinimumAndSelfOutbid() {
        val now = 2_000_000L
        val activeAuction = AuctionListing(
            auctionId = "a1",
            title = "Marco Especial",
            startingBid = 500,
            currentBid = 600,
            minIncrement = 50,
            highestBidderId = "leader",
            bidsCount = 2,
            status = AuctionStatus.ACTIVE,
            startsAtMs = now - 10_000L,
            endsAtMs = now + 60_000L,
        )

        val minNext = AuctionBidValidator.computeMinNextBid(activeAuction)
        assertEquals(650, minNext)

        val tooLow = AuctionBidValidator.validate(activeAuction, "u2", 620, 1_000, false, now)
        assertTrue(tooLow is AuctionBidValidationResult.Rejected)

        val selfOutbid = AuctionBidValidator.validate(activeAuction, "leader", 700, 1_000, false, now)
        assertTrue(selfOutbid is AuctionBidValidationResult.Rejected)

        val expired = AuctionBidValidator.validate(activeAuction.copy(endsAtMs = now - 1L), "u2", 700, 1_000, false, now)
        assertTrue(expired is AuctionBidValidationResult.Rejected)

        val notStarted = AuctionBidValidator.validate(activeAuction.copy(startsAtMs = now + 10_000L), "u2", 700, 1_000, false, now)
        assertTrue(notStarted is AuctionBidValidationResult.Rejected)

        val valid = AuctionBidValidator.validate(activeAuction, "u2", 700, 1_000, false, now)
        assertTrue(valid is AuctionBidValidationResult.Valid)
        assertEquals("leader", (valid as AuctionBidValidationResult.Valid).displacedBidderId)
        assertEquals(600, valid.refundAmount)
    }

    @Test
    fun auctionBidValidator_appliesMinIncrementPercentWhenHigherThanFixed() {
        val now = 2_000_000L
        val auction = AuctionListing(
            auctionId = "a_pct",
            title = "Emblema",
            startingBid = 1_000,
            currentBid = 1_000,
            minIncrement = 50,
            highestBidderId = "leader",
            bidsCount = 1,
            status = AuctionStatus.ACTIVE,
            startsAtMs = now - 5_000L,
            endsAtMs = now + 60_000L,
        )
        // 10% (0.10f) of 1000 = 100 > fixed 50
        assertEquals(1_100, AuctionBidValidator.computeMinNextBid(auction, minIncrementPercent = 0.10f))
        assertTrue(AuctionBidValidator.validate(auction, "u2", 1_090, 2_000, false, now, minIncrementPercent = 0.10f) is AuctionBidValidationResult.Rejected)
        assertTrue(AuctionBidValidator.validate(auction, "u2", 1_100, 2_000, false, now, minIncrementPercent = 0.10f) is AuctionBidValidationResult.Valid)
    }

    @Test
    fun missionEvaluator_capsProgressAndMarksClaimedIdempotently() {
        val mission = MissionDefinition(
            missionId = "m_ep_week",
            title = "Ver 3 episodios",
            period = MissionPeriod.WEEKLY,
            triggerType = MissionTriggerType.EPISODES_WATCHED,
            targetCount = 3,
            rewardPoints = 100,
            seasonId = "s1",
        )
        val pKey = MissionEvaluator.periodKeyFor(mission.period, "2026-01-15", "2026-W03", "s1")
        val claimId = MissionEvaluator.claimDocId(mission.missionId, pKey)
        val snap = MissionProgressSnapshot(episodesWatched = 10)

        val readyList = MissionEvaluator.evaluateAll(listOf(mission), snap, emptySet(), "2026-01-15", "2026-W03")
        assertEquals(3, readyList.first().currentProgress)
        assertTrue(readyList.first().canClaim)

        val claimedList = MissionEvaluator.evaluateAll(listOf(mission), snap, setOf(claimId), "2026-01-15", "2026-W03")
        assertTrue(claimedList.first().claimed)
        assertFalse(claimedList.first().canClaim)
    }

    @Test
    fun inflationAnalyzer_classifiesHealthCorrectly() {
        val balanced = InflationAnalyzer.analyze(
            leaderboards = listOf(
                EconomyLeaderboardEntry(userId = "u1", lifetimeEarned = 1_000, availableBalance = 650),
                EconomyLeaderboardEntry(userId = "u2", lifetimeEarned = 1_000, availableBalance = 650),
            ),
            adjustments = emptyList(),
        )
        assertEquals(InflationHealth.BALANCED, balanced.health)

        val highInflation = InflationAnalyzer.analyze(
            leaderboards = listOf(
                EconomyLeaderboardEntry(userId = "u1", lifetimeEarned = 2_000, availableBalance = 1_900),
            ),
            adjustments = emptyList(),
        )
        assertEquals(InflationHealth.HIGH_INFLATION, highInflation.health)
    }
}
