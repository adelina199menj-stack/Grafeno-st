package com.example.domain.model.economy

import kotlin.math.roundToInt

/**
 * Tangible economic benefits unlocked permanently by historical lifetime rank.
 * Spending available points never lowers rank or revokes perks.
 */
data class RankPerks(
    val rank: EconomicRank,
    val tierLabel: String,
    val storeDiscountRate: Float,
    val feeDiscountFactor: Float,
    val missionBonusMultiplier: Float,
    val dailyGiftCapBonusPercent: Int,
    val exclusiveAccessLabel: String,
) {
    val storeDiscountPercent: Int get() = (storeDiscountRate * 100f).roundToInt()
    val feeDiscountPercent: Int get() = (feeDiscountFactor * 100f).roundToInt()
    val missionBonusPercent: Int get() = ((missionBonusMultiplier - 1.0f) * 100f).roundToInt()

    val shortSummary: String
        get() = buildList {
            if (storeDiscountPercent > 0) add("-$storeDiscountPercent% tienda")
            if (feeDiscountPercent > 0) add("-$feeDiscountPercent% comisiones")
            if (missionBonusPercent > 0) add("+$missionBonusPercent% misiones")
            if (isEmpty()) add("Acceso estándar")
        }.joinToString(" · ")
}

object RankPerksCatalog {
    fun forTier(rank: EconomicRank): RankPerks = when (rank) {
        EconomicRank.BRONCE -> RankPerks(
            rank = EconomicRank.BRONCE,
            tierLabel = "Bronce",
            storeDiscountRate = 0.00f,
            feeDiscountFactor = 0.00f,
            missionBonusMultiplier = 1.00f,
            dailyGiftCapBonusPercent = 0,
            exclusiveAccessLabel = "Eventos y subastas abiertas",
        )
        EconomicRank.PLATA -> RankPerks(
            rank = EconomicRank.PLATA,
            tierLabel = "Plata",
            storeDiscountRate = 0.03f,
            feeDiscountFactor = 0.12f,
            missionBonusMultiplier = 1.02f,
            dailyGiftCapBonusPercent = 10,
            exclusiveAccessLabel = "Eventos y misiones Plata",
        )
        EconomicRank.ORO -> RankPerks(
            rank = EconomicRank.ORO,
            tierLabel = "Oro",
            storeDiscountRate = 0.06f,
            feeDiscountFactor = 0.25f,
            missionBonusMultiplier = 1.05f,
            dailyGiftCapBonusPercent = 20,
            exclusiveAccessLabel = "Subastas raras y copas Oro",
        )
        EconomicRank.PLATINO -> RankPerks(
            rank = EconomicRank.PLATINO,
            tierLabel = "Platino",
            storeDiscountRate = 0.10f,
            feeDiscountFactor = 0.40f,
            missionBonusMultiplier = 1.08f,
            dailyGiftCapBonusPercent = 35,
            exclusiveAccessLabel = "Subastas Platino y contratos",
        )
        EconomicRank.ELITE -> RankPerks(
            rank = EconomicRank.ELITE,
            tierLabel = "Élite I",
            storeDiscountRate = 0.13f,
            feeDiscountFactor = 0.48f,
            missionBonusMultiplier = 1.10f,
            dailyGiftCapBonusPercent = 50,
            exclusiveAccessLabel = "Acceso total de prestigio",
        )
    }

    fun forRank(rank: EconomicRank, lifetimePoints: Int = rank.minLifetimePoints): RankPerks {
        if (rank != EconomicRank.ELITE) return forTier(rank)
        return when {
            lifetimePoints >= RankCalculator.ELITE_III_MIN -> RankPerks(
                rank = EconomicRank.ELITE,
                tierLabel = "Élite III",
                storeDiscountRate = 0.18f,
                feeDiscountFactor = 0.60f,
                missionBonusMultiplier = 1.15f,
                dailyGiftCapBonusPercent = 80,
                exclusiveAccessLabel = "Salón Élite III y máxima prioridad",
            )
            lifetimePoints >= RankCalculator.ELITE_II_MIN -> RankPerks(
                rank = EconomicRank.ELITE,
                tierLabel = "Élite II",
                storeDiscountRate = 0.15f,
                feeDiscountFactor = 0.54f,
                missionBonusMultiplier = 1.12f,
                dailyGiftCapBonusPercent = 65,
                exclusiveAccessLabel = "Subastas y contratos Élite",
            )
            else -> forTier(EconomicRank.ELITE)
        }
    }

    fun effectiveDailyGiftCap(baseDailySendCap: Int, rank: EconomicRank, lifetimePoints: Int): Int {
        val perks = forRank(rank, lifetimePoints)
        val bonus = (baseDailySendCap * perks.dailyGiftCapBonusPercent) / 100
        return (baseDailySendCap + bonus).coerceIn(10, 25_000)
    }
}

object RankGateValidator {
    fun canAccess(userRank: EconomicRank, requiredRank: EconomicRank): Boolean =
        userRank.ordinal >= requiredRank.ordinal

    fun missingPointsLabel(lifetimePoints: Int, requiredRank: EconomicRank): Int =
        (requiredRank.minLifetimePoints - lifetimePoints.coerceAtLeast(0)).coerceAtLeast(0)
}
