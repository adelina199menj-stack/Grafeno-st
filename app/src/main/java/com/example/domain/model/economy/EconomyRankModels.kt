package com.example.domain.model.economy

/**
 * Economic rank tiers computed strictly from historical lifetime points earned,
 * never from current spendable balance. Spending points never reduces prestige.
 */
enum class EconomicRank(
    val displayName: String,
    val minLifetimePoints: Int,
    val maxLifetimePoints: Int?,
    val accentHex: String,
    val secondaryHex: String,
    val badgeShort: String,
) {
    BRONCE(
        displayName = "Bronce",
        minLifetimePoints = 0,
        maxLifetimePoints = 999,
        accentHex = "#CD7F32",
        secondaryHex = "#8B5A2B",
        badgeShort = "BR",
    ),
    PLATA(
        displayName = "Plata",
        minLifetimePoints = 1_000,
        maxLifetimePoints = 4_999,
        accentHex = "#94A3B8",
        secondaryHex = "#64748B",
        badgeShort = "PL",
    ),
    ORO(
        displayName = "Oro",
        minLifetimePoints = 5_000,
        maxLifetimePoints = 14_999,
        accentHex = "#F59E0B",
        secondaryHex = "#B45309",
        badgeShort = "OR",
    ),
    PLATINO(
        displayName = "Platino",
        minLifetimePoints = 15_000,
        maxLifetimePoints = 39_999,
        accentHex = "#38BDF8",
        secondaryHex = "#0284C7",
        badgeShort = "PT",
    ),
    ELITE(
        displayName = "Élite",
        minLifetimePoints = 40_000,
        maxLifetimePoints = null,
        accentHex = "#A78BFA",
        secondaryHex = "#6D28D9",
        badgeShort = "EL",
    );

    companion object {
        fun fromName(raw: String?): EconomicRank =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BRONCE
    }
}

data class RankProgress(
    val rank: EconomicRank,
    val divisionLabel: String,
    val fullLabel: String,
    val lifetimePoints: Int,
    val prestigeScore: Int,
    val currentTierFloor: Int,
    val nextTierTarget: Int?,
    val progressFraction: Float,
    val pointsToNextTier: Int,
) {
    val isMaxTier: Boolean get() = nextTierTarget == null
}

object RankCalculator {
    const val ELITE_I_MIN = 40_000
    const val ELITE_II_MIN = 70_000
    const val ELITE_III_MIN = 120_000

    fun computeRank(lifetimePoints: Int): EconomicRank {
        val safe = lifetimePoints.coerceAtLeast(0)
        return when {
            safe >= EconomicRank.ELITE.minLifetimePoints -> EconomicRank.ELITE
            safe >= EconomicRank.PLATINO.minLifetimePoints -> EconomicRank.PLATINO
            safe >= EconomicRank.ORO.minLifetimePoints -> EconomicRank.ORO
            safe >= EconomicRank.PLATA.minLifetimePoints -> EconomicRank.PLATA
            else -> EconomicRank.BRONCE
        }
    }

    fun computeEliteDivision(lifetimePoints: Int): String = when {
        lifetimePoints >= ELITE_III_MIN -> "III"
        lifetimePoints >= ELITE_II_MIN -> "II"
        lifetimePoints >= ELITE_I_MIN -> "I"
        else -> ""
    }

    /**
     * Computes a composite prestige score reflecting trajectory, collection depth,
     * generosity and season participation without penalizing purchases.
     */
    fun computePrestigeScore(
        lifetimePoints: Int,
        collectiblesCount: Int = 0,
        badgesCount: Int = 0,
        seasonPoints: Int = 0,
        giftedPointsTotal: Int = 0,
    ): Int {
        val safeLifetime = lifetimePoints.coerceAtLeast(0)
        val fromCollectibles = collectiblesCount.coerceAtLeast(0) * 120
        val fromBadges = badgesCount.coerceAtLeast(0) * 180
        val fromSeason = seasonPoints.coerceAtLeast(0) / 2
        val fromGenerosity = (giftedPointsTotal.coerceAtLeast(0) / 5).coerceAtMost(5_000)
        return safeLifetime + fromCollectibles + fromBadges + fromSeason + fromGenerosity
    }

    fun computeProgress(
        lifetimePoints: Int,
        collectiblesCount: Int = 0,
        badgesCount: Int = 0,
        seasonPoints: Int = 0,
        giftedPointsTotal: Int = 0,
    ): RankProgress {
        val safe = lifetimePoints.coerceAtLeast(0)
        val rank = computeRank(safe)
        val prestige = computePrestigeScore(
            lifetimePoints = safe,
            collectiblesCount = collectiblesCount,
            badgesCount = badgesCount,
            seasonPoints = seasonPoints,
            giftedPointsTotal = giftedPointsTotal,
        )

        val (division, floor, nextTarget) = when (rank) {
            EconomicRank.BRONCE -> Triple("", 0, EconomicRank.PLATA.minLifetimePoints)
            EconomicRank.PLATA -> Triple("", EconomicRank.PLATA.minLifetimePoints, EconomicRank.ORO.minLifetimePoints)
            EconomicRank.ORO -> Triple("", EconomicRank.ORO.minLifetimePoints, EconomicRank.PLATINO.minLifetimePoints)
            EconomicRank.PLATINO -> Triple("", EconomicRank.PLATINO.minLifetimePoints, EconomicRank.ELITE.minLifetimePoints)
            EconomicRank.ELITE -> when {
                safe >= ELITE_III_MIN -> Triple("III", ELITE_III_MIN, null)
                safe >= ELITE_II_MIN -> Triple("II", ELITE_II_MIN, ELITE_III_MIN)
                else -> Triple("I", ELITE_I_MIN, ELITE_II_MIN)
            }
        }

        val fullLabel = if (division.isBlank()) rank.displayName else "${rank.displayName} $division"
        val fraction = if (nextTarget == null) {
            1f
        } else {
            val span = (nextTarget - floor).coerceAtLeast(1)
            ((safe - floor).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = if (nextTarget == null) 0 else (nextTarget - safe).coerceAtLeast(0)

        return RankProgress(
            rank = rank,
            divisionLabel = division,
            fullLabel = fullLabel,
            lifetimePoints = safe,
            prestigeScore = prestige,
            currentTierFloor = floor,
            nextTierTarget = nextTarget,
            progressFraction = fraction,
            pointsToNextTier = remaining,
        )
    }
}

data class SeasonLevelProgress(
    val level: Int,
    val seasonPoints: Int,
    val levelFloorPoints: Int,
    val nextLevelPoints: Int,
    val progressFraction: Float,
)

object SeasonLevelCalculator {
    const val POINTS_PER_LEVEL = 250
    const val MAX_LEVEL = 50

    fun compute(seasonPoints: Int): SeasonLevelProgress {
        val safe = seasonPoints.coerceAtLeast(0)
        val rawLevel = (safe / POINTS_PER_LEVEL) + 1
        val level = rawLevel.coerceAtMost(MAX_LEVEL)
        if (level >= MAX_LEVEL) {
            val floor = (MAX_LEVEL - 1) * POINTS_PER_LEVEL
            return SeasonLevelProgress(
                level = MAX_LEVEL,
                seasonPoints = safe,
                levelFloorPoints = floor,
                nextLevelPoints = floor + POINTS_PER_LEVEL,
                progressFraction = 1f,
            )
        }
        val floor = (level - 1) * POINTS_PER_LEVEL
        val next = level * POINTS_PER_LEVEL
        val fraction = ((safe - floor).toFloat() / POINTS_PER_LEVEL.toFloat()).coerceIn(0f, 1f)
        return SeasonLevelProgress(
            level = level,
            seasonPoints = safe,
            levelFloorPoints = floor,
            nextLevelPoints = next,
            progressFraction = fraction,
        )
    }
}

enum class LeaderboardCategory(
    val displayName: String,
    val shortName: String,
    val subtitle: String,
    val orderField: String,
    val metricUnit: String,
    val isPermanent: Boolean,
) {
    LIFETIME(
        displayName = "Acumuladores históricos",
        shortName = "Histórico",
        subtitle = "Trayectoria acumulada permanente",
        orderField = "lifetimeEarned",
        metricUnit = "pts",
        isPermanent = true,
    ),
    BALANCE(
        displayName = "Mayores saldos",
        shortName = "Saldos",
        subtitle = "Puntos disponibles visibles",
        orderField = "publicBalanceSort",
        metricUnit = "pts",
        isPermanent = false,
    ),
    COLLECTORS(
        displayName = "Coleccionistas",
        shortName = "Colección",
        subtitle = "Cosméticos, títulos e insignias",
        orderField = "collectiblesCount",
        metricUnit = "ítems",
        isPermanent = true,
    ),
    GENEROUS(
        displayName = "Más generosos",
        shortName = "Generosos",
        subtitle = "Puntos y regalos compartidos",
        orderField = "giftedPointsTotal",
        metricUnit = "pts",
        isPermanent = true,
    ),
    SEASON(
        displayName = "Campeones de temporada",
        shortName = "Temporada",
        subtitle = "Progreso de la temporada activa",
        orderField = "seasonPoints",
        metricUnit = "pts",
        isPermanent = false,
    ),
    MERCHANTS(
        displayName = "Mayores comerciantes",
        shortName = "Comercio",
        subtitle = "Volumen en tienda y subastas",
        orderField = "tradeVolumePoints",
        metricUnit = "pts",
        isPermanent = true,
    );

    companion object {
        fun fromName(raw: String?): LeaderboardCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LIFETIME
    }
}
