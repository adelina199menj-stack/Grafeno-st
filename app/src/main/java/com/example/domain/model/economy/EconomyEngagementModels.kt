package com.example.domain.model.economy

/**
 * Periodicity for missions and contracts.
 */
enum class MissionPeriod(val label: String) {
    DAILY("Diaria"),
    WEEKLY("Semanal"),
    CONTRACT("Contrato");

    companion object {
        fun fromName(raw: String?): MissionPeriod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WEEKLY
    }
}

/**
 * Mission progress triggers. Intentionally excludes comment-count triggers
 * to prevent spam incentives.
 */
enum class MissionTriggerType(val label: String, val unitLabel: String) {
    EPISODES_WATCHED("Ver episodios", "episodios"),
    SERIES_COMPLETED("Completar series", "series"),
    COLLECTION_SIZE("Completar colección", "títulos"),
    EVENT_PARTICIPATED("Participar en evento", "eventos"),
    BADGES_EARNED("Conseguir insignias", "insignias"),
    GIFTS_SENT("Enviar reconocimiento", "regalos"),
    CLUB_JOINED("Unirse a un club", "clubes");

    companion object {
        fun fromName(raw: String?): MissionTriggerType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EPISODES_WATCHED
    }
}

data class MissionDefinition(
    val missionId: String = "",
    val title: String = "",
    val description: String = "",
    val period: MissionPeriod = MissionPeriod.WEEKLY,
    val triggerType: MissionTriggerType = MissionTriggerType.EPISODES_WATCHED,
    val targetCount: Int = 1,
    val rewardPoints: Int = 50,
    val seasonPointsReward: Int = 50,
    val badgeRewardLabel: String = "",
    val active: Boolean = true,
    val seasonId: String = EconomyWalletExt.DEFAULT_SEASON_ID,
    val minRankRequired: EconomicRank = EconomicRank.BRONCE,
    val isPreview: Boolean = false,
    val createdBy: String = "catalog_core",
    val updatedAtMs: Long = 0L,
)

data class MissionClaimRecord(
    val claimId: String = "",
    val userId: String = "",
    val missionId: String = "",
    val periodKey: String = "",
    val rewardPoints: Int = 0,
    val seasonPointsReward: Int = 0,
    val createdAtMs: Long = 0L,
)

data class MissionProgressSnapshot(
    val episodesWatched: Int = 0,
    val seriesCompleted: Int = 0,
    val collectionSize: Int = 0,
    val eventsParticipated: Int = 0,
    val badgesEarned: Int = 0,
    val giftsSent: Int = 0,
    val clubsJoined: Int = 0,
) {
    fun countFor(trigger: MissionTriggerType): Int = when (trigger) {
        MissionTriggerType.EPISODES_WATCHED -> episodesWatched
        MissionTriggerType.SERIES_COMPLETED -> seriesCompleted
        MissionTriggerType.COLLECTION_SIZE -> collectionSize
        MissionTriggerType.EVENT_PARTICIPATED -> eventsParticipated
        MissionTriggerType.BADGES_EARNED -> badgesEarned
        MissionTriggerType.GIFTS_SENT -> giftsSent
        MissionTriggerType.CLUB_JOINED -> clubsJoined
    }.coerceAtLeast(0)
}

data class EvaluatedMission(
    val definition: MissionDefinition,
    val currentProgress: Int,
    val targetCount: Int,
    val periodKey: String,
    val claimed: Boolean,
    val isLockedByRank: Boolean = false,
    val effectiveRewardPoints: Int = definition.rewardPoints,
    val effectiveSeasonPoints: Int = definition.seasonPointsReward,
) {
    val progressFraction: Float
        get() = if (targetCount <= 0) 1f else (currentProgress.toFloat() / targetCount.toFloat()).coerceIn(0f, 1f)

    val isCompleted: Boolean
        get() = currentProgress >= targetCount.coerceAtLeast(1)

    val canClaim: Boolean
        get() = definition.active && !isLockedByRank && !definition.isPreview && isCompleted && !claimed
}

object MissionEvaluator {
    fun periodKeyFor(period: MissionPeriod, dayKey: String, weekKey: String, seasonId: String): String =
        when (period) {
            MissionPeriod.DAILY -> "d_${dayKey.ifBlank { "0" }}"
            MissionPeriod.WEEKLY -> "w_${weekKey.ifBlank { "0" }}"
            MissionPeriod.CONTRACT -> "c_${seasonId.ifBlank { "global" }}"
        }

    fun claimDocId(missionId: String, periodKey: String): String =
        "${missionId.take(64)}__${periodKey.take(32)}"
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")

    fun evaluateAll(
        definitions: List<MissionDefinition>,
        snapshot: MissionProgressSnapshot,
        claimedIds: Set<String>,
        dayKey: String,
        weekKey: String,
        userRank: EconomicRank = EconomicRank.BRONCE,
        lifetimePoints: Int = userRank.minLifetimePoints,
        seasonMultiplier: Float = 1.0f,
        marketState: MarketEconomyState = MarketEconomyState(),
    ): List<EvaluatedMission> = definitions
        .filter { it.active }
        .map { def ->
            val pKey = periodKeyFor(def.period, dayKey, weekKey, def.seasonId)
            val claimId = claimDocId(def.missionId, pKey)
            val progress = snapshot.countFor(def.triggerType)
            val locked = !RankGateValidator.canAccess(userRank, def.minRankRequired)
            val effReward = EconomyPricingEngine.effectiveMissionReward(
                baseReward = def.rewardPoints,
                seasonMultiplier = seasonMultiplier,
                market = marketState,
                rank = userRank,
                lifetimePoints = lifetimePoints,
            )
            val effSeason = EconomyPricingEngine.effectiveMissionReward(
                baseReward = def.seasonPointsReward,
                seasonMultiplier = seasonMultiplier,
                market = MarketEconomyState(autoStabilizationActive = false, rewardDampingMultiplier = 1.0f),
                rank = userRank,
                lifetimePoints = lifetimePoints,
            )
            EvaluatedMission(
                definition = def,
                currentProgress = progress.coerceAtMost(def.targetCount.coerceAtLeast(1)),
                targetCount = def.targetCount.coerceAtLeast(1),
                periodKey = pKey,
                claimed = claimId in claimedIds,
                isLockedByRank = locked,
                effectiveRewardPoints = effReward,
                effectiveSeasonPoints = effSeason,
            )
        }
        .sortedWith(
            compareByDescending<EvaluatedMission> { it.canClaim }
                .thenBy { it.claimed }
                .thenBy { it.isLockedByRank }
                .thenBy { it.definition.period.ordinal }
                .thenByDescending { it.progressFraction },
        )
}

enum class PollCategory(val label: String) {
    EVENT("Próximo evento"),
    SEASON_FRAME("Marco de temporada"),
    FEATURED_SERIES("Serie destacada"),
    COMMUNITY_DESIGN("Diseño comunitario");

    companion object {
        fun fromName(raw: String?): PollCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EVENT
    }
}

data class PollOption(
    val optionId: String = "",
    val label: String = "",
    val description: String = "",
    val votesCount: Int = 0,
)

data class CommunityPoll(
    val pollId: String = "",
    val title: String = "",
    val description: String = "",
    val category: PollCategory = PollCategory.EVENT,
    val costPerVote: Int = 25,
    val maxVotesPerUser: Int = 3,
    val totalVotes: Int = 0,
    val options: List<PollOption> = emptyList(),
    val active: Boolean = true,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val createdBy: String = "",
    val updatedAtMs: Long = 0L,
) {
    fun isOpenAt(nowMs: Long): Boolean {
        if (!active) return false
        if (startsAtMs > 0L && nowMs < startsAtMs) return false
        if (endsAtMs > 0L && nowMs > endsAtMs) return false
        return true
    }

    fun voteShareFor(option: PollOption): Float {
        if (totalVotes <= 0) return 0f
        return (option.votesCount.toFloat() / totalVotes.toFloat()).coerceIn(0f, 1f)
    }
}

data class PollVoteRecord(
    val voteId: String = "",
    val pollId: String = "",
    val userId: String = "",
    val optionId: String = "",
    val votesCast: Int = 1,
    val pointsSpent: Int = 0,
    val updatedAtMs: Long = 0L,
) {
    companion object {
        fun docId(pollId: String, userId: String): String =
            "${pollId.take(64)}__${userId.take(64)}".replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }
}

enum class ExclusiveEventType(val label: String) {
    SEASONAL("Temporada"),
    COLLECTORS("Coleccionistas"),
    COMMUNITY_CHALLENGE("Desafío comunitario"),
    PREDICTION("Torneo de predicciones"),
    ANNIVERSARY("Aniversario");

    companion object {
        fun fromName(raw: String?): ExclusiveEventType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SEASONAL
    }
}

data class ExclusiveEvent(
    val eventId: String = "",
    val title: String = "",
    val description: String = "",
    val type: ExclusiveEventType = ExclusiveEventType.SEASONAL,
    val entryCostPoints: Int = 0,
    val rewardPointsHint: Int = 150,
    val rewardBadgeLabel: String = "",
    val maxParticipants: Int = 0,
    val participantsCount: Int = 0,
    val accentColorHex: String = "#38BDF8",
    val minRankRequired: EconomicRank = EconomicRank.BRONCE,
    val active: Boolean = true,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val createdBy: String = "",
    val updatedAtMs: Long = 0L,
) {
    val isFull: Boolean
        get() = maxParticipants > 0 && participantsCount >= maxParticipants

    fun isOpenAt(nowMs: Long): Boolean {
        if (!active || isFull) return false
        if (startsAtMs > 0L && nowMs < startsAtMs) return false
        if (endsAtMs > 0L && nowMs > endsAtMs) return false
        return true
    }

    fun statusLabel(nowMs: Long): String = when {
        !active -> "Finalizado"
        endsAtMs in 1..nowMs -> "Finalizado"
        startsAtMs > nowMs -> "Próximamente"
        isFull -> "Cupo completo"
        else -> "Abierto"
    }
}

data class EventEntryRecord(
    val entryId: String = "",
    val eventId: String = "",
    val userId: String = "",
    val userName: String = "",
    val entryCostPaid: Int = 0,
    val rewardClaimed: Boolean = false,
    val predictionNote: String = "",
    val createdAtMs: Long = 0L,
) {
    companion object {
        fun docId(eventId: String, userId: String): String =
            "${eventId.take(64)}__${userId.take(64)}".replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }
}
