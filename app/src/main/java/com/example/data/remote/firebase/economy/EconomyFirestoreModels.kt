package com.example.data.remote.firebase.economy

import androidx.annotation.Keep
import com.example.domain.model.economy.AuctionBidRecord
import com.example.domain.model.economy.AuctionListing
import com.example.domain.model.economy.AuctionStatus
import com.example.domain.model.economy.ClubMembership
import com.example.domain.model.economy.ClubRole
import com.example.domain.model.economy.CommunityClub
import com.example.domain.model.economy.CommunityPoll
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EconomyAdjustmentAction
import com.example.domain.model.economy.EconomyAdjustmentRecord
import com.example.domain.model.economy.EconomyLeaderboardEntry
import com.example.domain.model.economy.EconomyLedgerEntry
import com.example.domain.model.economy.EconomyLedgerType
import com.example.domain.model.economy.EconomySeason
import com.example.domain.model.economy.EconomySeasonStatus
import com.example.domain.model.economy.EconomyWalletExt
import com.example.domain.model.economy.EventEntryRecord
import com.example.domain.model.economy.ExclusiveEvent
import com.example.domain.model.economy.ExclusiveEventType
import com.example.domain.model.economy.GiftBadgeType
import com.example.domain.model.economy.GiftDailyLimitState
import com.example.domain.model.economy.MissionClaimRecord
import com.example.domain.model.economy.MissionDefinition
import com.example.domain.model.economy.MissionPeriod
import com.example.domain.model.economy.MissionTriggerType
import com.example.domain.model.economy.PointGiftRecord
import com.example.domain.model.economy.PollCategory
import com.example.domain.model.economy.PollOption
import com.example.domain.model.economy.PollVoteRecord
import com.example.domain.model.normalizeHexColor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object EconomyDocKeys {
    const val USERS = "users"
    const val LEDGER = "economy_ledger"
    const val WALLET_EXT = "economy_wallet_ext"
    const val MISSION_CLAIMS = "mission_claims"
    const val GIFT_LIMITS = "gift_limits"
    const val LEADERBOARDS = "economy_leaderboards"
    const val SEASONS = "economy_seasons"
    const val MISSIONS = "economy_missions"
    const val GIFTS = "point_gifts"
    const val POLLS = "community_polls"
    const val POLL_VOTES = "poll_votes"
    const val EVENTS = "exclusive_events"
    const val EVENT_ENTRIES = "event_entries"
    const val CLUBS = "community_clubs"
    const val CLUB_MEMBERSHIPS = "club_memberships"
    const val AUCTIONS = "auctions"
    const val AUCTION_BIDS = "auction_bids"
    const val ADJUSTMENTS = "economy_adjustments"
    const val SECURITY_ALERTS = "admin_security_alerts"
    const val AUDIT_LOGS = "admin_audit_logs"

    fun todayKeyUtc(nowMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(nowMs))
    }

    fun weekKeyUtc(nowMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-'W'ww", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(nowMs))
    }

    fun safeId(raw: String, maxLen: Int = 96): String =
        raw.trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(maxLen)
            .ifBlank { "id_${System.currentTimeMillis()}" }
}

internal fun DocumentSnapshot.tsMillis(field: String, fallbackField: String = ""): Long {
    val ts = getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    if (ts != null) return ts.toDate().time
    if (fallbackField.isNotBlank()) return getLong(fallbackField) ?: 0L
    return 0L
}

@Keep
@IgnoreExtraProperties
data class EconomyLedgerDoc(
    val entryId: String = "",
    val userId: String = "",
    val type: String = EconomyLedgerType.EPISODE_REWARD.name,
    val amountDelta: Long = 0L,
    val balanceAfter: Long = 0L,
    val lifetimeAfter: Long = 0L,
    val referenceId: String = "",
    val note: String = "",
    val seasonId: String = EconomyWalletExt.DEFAULT_SEASON_ID,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): EconomyLedgerEntry = EconomyLedgerEntry(
        entryId = entryId,
        userId = userId,
        type = EconomyLedgerType.fromName(type),
        amountDelta = amountDelta.toInt(),
        balanceAfter = balanceAfter.toInt().coerceAtLeast(0),
        lifetimeAfter = lifetimeAfter.toInt().coerceAtLeast(0),
        referenceId = referenceId,
        note = note,
        seasonId = seasonId,
        createdAtMs = createdAt?.toDate()?.time ?: createdAtMs,
    )

    companion object {
        fun toCreateMap(entry: EconomyLedgerEntry): Map<String, Any> = mapOf(
            "entryId" to EconomyDocKeys.safeId(entry.entryId, 120),
            "userId" to entry.userId,
            "type" to entry.type.name,
            "amountDelta" to entry.amountDelta.toLong().coerceIn(-1_000_000L, 1_000_000L),
            "balanceAfter" to entry.balanceAfter.toLong().coerceIn(0L, 10_000_000L),
            "lifetimeAfter" to entry.lifetimeAfter.toLong().coerceIn(0L, 10_000_000L),
            "referenceId" to entry.referenceId.take(140),
            "note" to entry.note.take(200),
            "seasonId" to entry.seasonId.take(80),
            "createdAtMs" to entry.createdAtMs.coerceAtLeast(System.currentTimeMillis()),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class EconomyWalletExtDoc(
    val userId: String = "",
    val extraEarnedPoints: Long = 0L,
    val extraSpentPoints: Long = 0L,
    val lifetimeFromMissionsEvents: Long = 0L,
    val giftsReceivedPoints: Long = 0L,
    val giftsSentPoints: Long = 0L,
    val receivedGiftsCount: Long = 0L,
    val auctionRefundPoints: Long = 0L,
    val auctionEscrowPoints: Long = 0L,
    val tradeVolumePoints: Long = 0L,
    val adminEmitPoints: Long = 0L,
    val adminBurnPoints: Long = 0L,
    val seasonId: String = EconomyWalletExt.DEFAULT_SEASON_ID,
    val seasonPoints: Long = 0L,
    val equippedTitle: String = "",
    val equippedNameColorHex: String = "",
    val equippedCardStyleId: String = "",
    val activeClubId: String = "",
    val activeClubName: String = "",
    val activeClubBadge: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): EconomyWalletExt = EconomyWalletExt(
        userId = userId,
        extraEarnedPoints = extraEarnedPoints.toInt().coerceAtLeast(0),
        extraSpentPoints = extraSpentPoints.toInt().coerceAtLeast(0),
        lifetimeFromMissionsEvents = lifetimeFromMissionsEvents.toInt().coerceAtLeast(0),
        giftsReceivedPoints = giftsReceivedPoints.toInt().coerceAtLeast(0),
        giftsSentPoints = giftsSentPoints.toInt().coerceAtLeast(0),
        receivedGiftsCount = receivedGiftsCount.toInt().coerceAtLeast(0),
        auctionRefundPoints = auctionRefundPoints.toInt().coerceAtLeast(0),
        auctionEscrowPoints = auctionEscrowPoints.toInt().coerceAtLeast(0),
        tradeVolumePoints = tradeVolumePoints.toInt().coerceAtLeast(0),
        adminEmitPoints = adminEmitPoints.toInt().coerceAtLeast(0),
        adminBurnPoints = adminBurnPoints.toInt().coerceAtLeast(0),
        seasonId = seasonId.ifBlank { EconomyWalletExt.DEFAULT_SEASON_ID },
        seasonPoints = seasonPoints.toInt().coerceAtLeast(0),
        equippedTitle = equippedTitle.take(40),
        equippedNameColorHex = if (equippedNameColorHex.isBlank()) "" else normalizeHexColor(equippedNameColorHex, ""),
        equippedCardStyleId = equippedCardStyleId.take(40),
        activeClubId = activeClubId.take(80),
        activeClubName = activeClubName.take(60),
        activeClubBadge = activeClubBadge.take(16),
        updatedAtMs = updatedAtMs,
    )

    companion object {
        fun toFullMap(w: EconomyWalletExt, includeCreatedAt: Boolean): Map<String, Any> {
            val m = mutableMapOf<String, Any>(
                "userId" to w.userId,
                "extraEarnedPoints" to w.extraEarnedPoints.toLong().coerceIn(0L, 10_000_000L),
                "extraSpentPoints" to w.extraSpentPoints.toLong().coerceIn(0L, 10_000_000L),
                "lifetimeFromMissionsEvents" to w.lifetimeFromMissionsEvents.toLong().coerceIn(0L, 10_000_000L),
                "giftsReceivedPoints" to w.giftsReceivedPoints.toLong().coerceIn(0L, 10_000_000L),
                "giftsSentPoints" to w.giftsSentPoints.toLong().coerceIn(0L, 10_000_000L),
                "receivedGiftsCount" to w.receivedGiftsCount.toLong().coerceIn(0L, 100_000L),
                "auctionRefundPoints" to w.auctionRefundPoints.toLong().coerceIn(0L, 10_000_000L),
                "auctionEscrowPoints" to w.auctionEscrowPoints.toLong().coerceIn(0L, 10_000_000L),
                "tradeVolumePoints" to w.tradeVolumePoints.toLong().coerceIn(0L, 50_000_000L),
                "adminEmitPoints" to w.adminEmitPoints.toLong().coerceIn(0L, 10_000_000L),
                "adminBurnPoints" to w.adminBurnPoints.toLong().coerceIn(0L, 10_000_000L),
                "seasonId" to w.seasonId.take(80).ifBlank { EconomyWalletExt.DEFAULT_SEASON_ID },
                "seasonPoints" to w.seasonPoints.toLong().coerceIn(0L, 10_000_000L),
                "equippedTitle" to w.equippedTitle.take(40),
                "equippedNameColorHex" to if (w.equippedNameColorHex.isBlank()) "" else normalizeHexColor(w.equippedNameColorHex, ""),
                "equippedCardStyleId" to w.equippedCardStyleId.take(40),
                "activeClubId" to w.activeClubId.take(80),
                "activeClubName" to w.activeClubName.take(60),
                "activeClubBadge" to w.activeClubBadge.take(16),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
            return m
        }
    }
}

@Keep
@IgnoreExtraProperties
data class EconomyLeaderboardDoc(
    val userId: String = "",
    val displayName: String = "Explorador",
    val handle: String = "",
    val avatarType: String = "PRESET",
    val avatarValue: String = "",
    val rank: String = EconomicRank.BRONCE.name,
    val rankLabel: String = "Bronce",
    val lifetimeEarned: Long = 0L,
    val availableBalance: Long = 0L,
    val publicBalanceSort: Long = 0L,
    val showBalancePublicly: Boolean = true,
    val prestigeScore: Long = 0L,
    val seasonId: String = EconomyWalletExt.DEFAULT_SEASON_ID,
    val seasonPoints: Long = 0L,
    val collectiblesCount: Long = 0L,
    val giftedPointsTotal: Long = 0L,
    val receivedGiftsCount: Long = 0L,
    val tradeVolumePoints: Long = 0L,
    val equippedTitle: String = "",
    val equippedNameColorHex: String = "",
    val equippedCardStyleId: String = "",
    val activeClubId: String = "",
    val activeClubName: String = "",
    val activeClubBadge: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): EconomyLeaderboardEntry = EconomyLeaderboardEntry(
        userId = userId,
        displayName = displayName.ifBlank { "Explorador" },
        handle = handle,
        avatarType = avatarType,
        avatarValue = avatarValue,
        rank = EconomicRank.fromName(rank),
        rankLabel = rankLabel.ifBlank { "Bronce" },
        lifetimeEarned = lifetimeEarned.toInt().coerceAtLeast(0),
        availableBalance = availableBalance.toInt().coerceAtLeast(0),
        publicBalanceSort = publicBalanceSort.toInt().coerceAtLeast(0),
        showBalancePublicly = showBalancePublicly,
        prestigeScore = prestigeScore.toInt().coerceAtLeast(0),
        seasonId = seasonId,
        seasonPoints = seasonPoints.toInt().coerceAtLeast(0),
        collectiblesCount = collectiblesCount.toInt().coerceAtLeast(0),
        giftedPointsTotal = giftedPointsTotal.toInt().coerceAtLeast(0),
        receivedGiftsCount = receivedGiftsCount.toInt().coerceAtLeast(0),
        tradeVolumePoints = tradeVolumePoints.toInt().coerceAtLeast(0),
        equippedTitle = equippedTitle,
        equippedNameColorHex = equippedNameColorHex,
        equippedCardStyleId = equippedCardStyleId,
        activeClubId = activeClubId,
        activeClubName = activeClubName,
        activeClubBadge = activeClubBadge,
        updatedAtMs = updatedAtMs,
    )

    companion object {
        fun toMap(entry: EconomyLeaderboardEntry, includeCreatedAt: Boolean): Map<String, Any> {
            val safeBalance = entry.availableBalance.coerceAtLeast(0)
            val m = mutableMapOf<String, Any>(
                "userId" to entry.userId,
                "displayName" to entry.displayName.trim().ifBlank { "Explorador" }.take(40),
                "handle" to entry.handle.trim().take(24),
                "avatarType" to entry.avatarType.take(24),
                "avatarValue" to entry.avatarValue.take(400_000),
                "rank" to entry.rank.name,
                "rankLabel" to entry.rankLabel.ifBlank { entry.rank.displayName }.take(24),
                "lifetimeEarned" to entry.lifetimeEarned.toLong().coerceIn(0L, 10_000_000L),
                "availableBalance" to safeBalance.toLong().coerceIn(0L, 10_000_000L),
                "publicBalanceSort" to (if (entry.showBalancePublicly) safeBalance.toLong() else 0L).coerceIn(0L, 10_000_000L),
                "showBalancePublicly" to entry.showBalancePublicly,
                "prestigeScore" to entry.prestigeScore.toLong().coerceIn(0L, 50_000_000L),
                "seasonId" to entry.seasonId.take(80),
                "seasonPoints" to entry.seasonPoints.toLong().coerceIn(0L, 10_000_000L),
                "collectiblesCount" to entry.collectiblesCount.toLong().coerceIn(0L, 5_000L),
                "giftedPointsTotal" to entry.giftedPointsTotal.toLong().coerceIn(0L, 10_000_000L),
                "receivedGiftsCount" to entry.receivedGiftsCount.toLong().coerceIn(0L, 100_000L),
                "tradeVolumePoints" to entry.tradeVolumePoints.toLong().coerceIn(0L, 50_000_000L),
                "equippedTitle" to entry.equippedTitle.take(40),
                "equippedNameColorHex" to if (entry.equippedNameColorHex.isBlank()) "" else normalizeHexColor(entry.equippedNameColorHex, ""),
                "equippedCardStyleId" to entry.equippedCardStyleId.take(40),
                "activeClubId" to entry.activeClubId.take(80),
                "activeClubName" to entry.activeClubName.take(60),
                "activeClubBadge" to entry.activeClubBadge.take(16),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
            return m
        }
    }
}

@Keep
@IgnoreExtraProperties
data class EconomySeasonDoc(
    val seasonId: String = "",
    val name: String = "",
    val description: String = "",
    val themeAccentHex: String = "#38BDF8",
    val bonusMultiplier: Double = 1.0,
    val targetPoints: Long = 5_000L,
    val status: String = EconomySeasonStatus.ACTIVE.name,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): EconomySeason = EconomySeason(
        seasonId = seasonId,
        name = name,
        description = description,
        themeAccentHex = normalizeHexColor(themeAccentHex, "#38BDF8"),
        bonusMultiplier = bonusMultiplier.toFloat().coerceIn(1.0f, 3.0f),
        targetPoints = targetPoints.toInt().coerceAtLeast(100),
        status = EconomySeasonStatus.fromName(status),
        startsAtMs = startsAtMs,
        endsAtMs = endsAtMs,
        updatedBy = updatedBy,
        updatedAtMs = updatedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class MissionDefinitionDoc(
    val missionId: String = "",
    val title: String = "",
    val description: String = "",
    val period: String = MissionPeriod.WEEKLY.name,
    val triggerType: String = MissionTriggerType.EPISODES_WATCHED.name,
    val targetCount: Long = 1L,
    val rewardPoints: Long = 50L,
    val seasonPointsReward: Long = 50L,
    val badgeRewardLabel: String = "",
    val active: Boolean = true,
    val seasonId: String = EconomyWalletExt.DEFAULT_SEASON_ID,
    val minRankRequired: String = EconomicRank.BRONCE.name,
    val createdBy: String = "catalog_core",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): MissionDefinition = MissionDefinition(
        missionId = missionId,
        title = title,
        description = description,
        period = MissionPeriod.fromName(period),
        triggerType = MissionTriggerType.fromName(triggerType),
        targetCount = targetCount.toInt().coerceAtLeast(1),
        rewardPoints = rewardPoints.toInt().coerceAtLeast(0),
        seasonPointsReward = seasonPointsReward.toInt().coerceAtLeast(0),
        badgeRewardLabel = badgeRewardLabel,
        active = active,
        seasonId = seasonId,
        minRankRequired = EconomicRank.fromName(minRankRequired),
        isPreview = false,
        createdBy = createdBy,
        updatedAtMs = updatedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class MissionClaimDoc(
    val claimId: String = "",
    val userId: String = "",
    val missionId: String = "",
    val periodKey: String = "",
    val rewardPoints: Long = 0L,
    val seasonPointsReward: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): MissionClaimRecord = MissionClaimRecord(
        claimId = claimId,
        userId = userId,
        missionId = missionId,
        periodKey = periodKey,
        rewardPoints = rewardPoints.toInt().coerceAtLeast(0),
        seasonPointsReward = seasonPointsReward.toInt().coerceAtLeast(0),
        createdAtMs = createdAt?.toDate()?.time ?: createdAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class PointGiftDoc(
    val giftId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderHandle: String = "",
    val receiverId: String = "",
    val receiverName: String = "",
    val receiverHandle: String = "",
    val amountPoints: Long = 0L,
    val feeBurned: Long = 0L,
    val netAmountPoints: Long = -1L,
    val badgeType: String = GiftBadgeType.RECOGNITION.name,
    val message: String = "",
    val dayKey: String = "",
    val flaggedAnomaly: Boolean = false,
    val anomalyReason: String = "",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): PointGiftRecord {
        val gross = amountPoints.toInt().coerceAtLeast(0)
        val fee = feeBurned.toInt().coerceIn(0, gross)
        val net = if (netAmountPoints >= 0L) netAmountPoints.toInt().coerceIn(0, gross) else (gross - fee).coerceAtLeast(0)
        return PointGiftRecord(
            giftId = giftId,
            senderId = senderId,
            senderName = senderName,
            senderHandle = senderHandle,
            receiverId = receiverId,
            receiverName = receiverName,
            receiverHandle = receiverHandle,
            amountPoints = gross,
            feeBurned = fee,
            netAmountPoints = net,
            badgeType = GiftBadgeType.fromName(badgeType),
            message = message,
            dayKey = dayKey,
            flaggedAnomaly = flaggedAnomaly,
            anomalyReason = anomalyReason,
            createdAtMs = createdAt?.toDate()?.time ?: createdAtMs,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class GiftDailyLimitDoc(
    val userId: String = "",
    val dayKey: String = "",
    val sentPointsToday: Long = 0L,
    val sentCountToday: Long = 0L,
    val receivedPointsToday: Long = 0L,
    val lastSentAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): GiftDailyLimitState = GiftDailyLimitState(
        userId = userId,
        dayKey = dayKey,
        sentPointsToday = sentPointsToday.toInt().coerceAtLeast(0),
        sentCountToday = sentCountToday.toInt().coerceAtLeast(0),
        receivedPointsToday = receivedPointsToday.toInt().coerceAtLeast(0),
        lastSentAtMs = lastSentAtMs,
        updatedAtMs = updatedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class CommunityPollDoc(
    val pollId: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = PollCategory.EVENT.name,
    val costPerVote: Long = 25L,
    val maxVotesPerUser: Long = 3L,
    val totalVotes: Long = 0L,
    val options: List<Map<String, Any>> = emptyList(),
    val active: Boolean = true,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val createdBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): CommunityPoll = CommunityPoll(
        pollId = pollId,
        title = title,
        description = description,
        category = PollCategory.fromName(category),
        costPerVote = costPerVote.toInt().coerceAtLeast(0),
        maxVotesPerUser = maxVotesPerUser.toInt().coerceIn(1, 20),
        totalVotes = totalVotes.toInt().coerceAtLeast(0),
        options = options.mapIndexed { idx, raw ->
            val votesNum = raw["votesCount"] as? Number
            PollOption(
                optionId = (raw["optionId"] as? String).orEmpty().ifBlank { "opt_$idx" },
                label = (raw["label"] as? String).orEmpty(),
                description = (raw["description"] as? String).orEmpty(),
                votesCount = votesNum?.toInt()?.coerceAtLeast(0) ?: 0,
            )
        },
        active = active,
        startsAtMs = startsAtMs,
        endsAtMs = endsAtMs,
        createdBy = createdBy,
        updatedAtMs = updatedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class PollVoteDoc(
    val voteId: String = "",
    val pollId: String = "",
    val userId: String = "",
    val optionId: String = "",
    val votesCast: Long = 1L,
    val pointsSpent: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): PollVoteRecord = PollVoteRecord(
        voteId = voteId,
        pollId = pollId,
        userId = userId,
        optionId = optionId,
        votesCast = votesCast.toInt().coerceAtLeast(0),
        pointsSpent = pointsSpent.toInt().coerceAtLeast(0),
        updatedAtMs = updatedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class ExclusiveEventDoc(
    val eventId: String = "",
    val title: String = "",
    val description: String = "",
    val type: String = ExclusiveEventType.SEASONAL.name,
    val entryCostPoints: Long = 0L,
    val rewardPointsHint: Long = 150L,
    val rewardBadgeLabel: String = "",
    val maxParticipants: Long = 0L,
    val participantsCount: Long = 0L,
    val accentColorHex: String = "#38BDF8",
    val minRankRequired: String = EconomicRank.BRONCE.name,
    val active: Boolean = true,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val createdBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): ExclusiveEvent = ExclusiveEvent(
        eventId = eventId,
        title = title,
        description = description,
        type = ExclusiveEventType.fromName(type),
        entryCostPoints = entryCostPoints.toInt().coerceAtLeast(0),
        rewardPointsHint = rewardPointsHint.toInt().coerceAtLeast(0),
        rewardBadgeLabel = rewardBadgeLabel,
        maxParticipants = maxParticipants.toInt().coerceAtLeast(0),
        participantsCount = participantsCount.toInt().coerceAtLeast(0),
        accentColorHex = normalizeHexColor(accentColorHex, "#38BDF8"),
        minRankRequired = EconomicRank.fromName(minRankRequired),
        active = active,
        startsAtMs = startsAtMs,
        endsAtMs = endsAtMs,
        createdBy = createdBy,
        updatedAtMs = updatedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class EventEntryDoc(
    val entryId: String = "",
    val eventId: String = "",
    val userId: String = "",
    val userName: String = "",
    val entryCostPaid: Long = 0L,
    val rewardClaimed: Boolean = false,
    val predictionNote: String = "",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): EventEntryRecord = EventEntryRecord(
        entryId = entryId,
        eventId = eventId,
        userId = userId,
        userName = userName,
        entryCostPaid = entryCostPaid.toInt().coerceAtLeast(0),
        rewardClaimed = rewardClaimed,
        predictionNote = predictionNote,
        createdAtMs = createdAt?.toDate()?.time ?: createdAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class CommunityClubDoc(
    val clubId: String = "",
    val name: String = "",
    val description: String = "",
    val badgeLabel: String = "CL",
    val accentColorHex: String = "#38BDF8",
    val ownerId: String = "",
    val ownerName: String = "",
    val membersCount: Long = 1L,
    val maxMembers: Long = 25L,
    val creationCostPaid: Long = 0L,
    val active: Boolean = true,
    val internalEventNote: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): CommunityClub = CommunityClub(
        clubId = clubId,
        name = name,
        description = description,
        badgeLabel = badgeLabel.ifBlank { "CL" },
        accentColorHex = normalizeHexColor(accentColorHex, "#38BDF8"),
        ownerId = ownerId,
        ownerName = ownerName,
        membersCount = membersCount.toInt().coerceAtLeast(0),
        maxMembers = maxMembers.toInt().coerceAtLeast(5),
        creationCostPaid = creationCostPaid.toInt().coerceAtLeast(0),
        active = active,
        internalEventNote = internalEventNote,
        updatedAtMs = updatedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class ClubMembershipDoc(
    val membershipId: String = "",
    val clubId: String = "",
    val clubName: String = "",
    val clubBadge: String = "",
    val userId: String = "",
    val userName: String = "",
    val role: String = ClubRole.MEMBER.name,
    val joinedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): ClubMembership = ClubMembership(
        membershipId = membershipId,
        clubId = clubId,
        clubName = clubName,
        clubBadge = clubBadge,
        userId = userId,
        userName = userName,
        role = ClubRole.fromName(role),
        joinedAtMs = createdAt?.toDate()?.time ?: joinedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class AuctionListingDoc(
    val auctionId: String = "",
    val title: String = "",
    val description: String = "",
    val itemCategory: String = "FRAME",
    val itemRewardId: String = "",
    val rarityLabel: String = "Edición Limitada",
    val accentColorHex: String = "#A78BFA",
    val startingBid: Long = 500L,
    val currentBid: Long = 500L,
    val minIncrement: Long = 50L,
    val highestBidderId: String = "",
    val highestBidderName: String = "",
    val bidsCount: Long = 0L,
    val status: String = AuctionStatus.ACTIVE.name,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val sellerId: String = "system",
    val minRankRequired: String = EconomicRank.BRONCE.name,
    val createdBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): AuctionListing = AuctionListing(
        auctionId = auctionId,
        title = title,
        description = description,
        itemCategory = itemCategory,
        itemRewardId = itemRewardId,
        rarityLabel = rarityLabel,
        accentColorHex = normalizeHexColor(accentColorHex, "#A78BFA"),
        startingBid = startingBid.toInt().coerceAtLeast(1),
        currentBid = currentBid.toInt().coerceAtLeast(1),
        minIncrement = minIncrement.toInt().coerceAtLeast(1),
        highestBidderId = highestBidderId,
        highestBidderName = highestBidderName,
        bidsCount = bidsCount.toInt().coerceAtLeast(0),
        status = AuctionStatus.fromName(status),
        startsAtMs = startsAtMs,
        endsAtMs = endsAtMs,
        sellerId = sellerId,
        minRankRequired = EconomicRank.fromName(minRankRequired),
        createdBy = createdBy,
        updatedAtMs = updatedAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class AuctionBidDoc(
    val bidId: String = "",
    val auctionId: String = "",
    val bidderId: String = "",
    val bidderName: String = "",
    val amount: Long = 0L,
    val previousBidderId: String = "",
    val previousBidRefunded: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): AuctionBidRecord = AuctionBidRecord(
        bidId = bidId,
        auctionId = auctionId,
        bidderId = bidderId,
        bidderName = bidderName,
        amount = amount.toInt().coerceAtLeast(0),
        previousBidderId = previousBidderId,
        previousBidRefunded = previousBidRefunded.toInt().coerceAtLeast(0),
        createdAtMs = createdAt?.toDate()?.time ?: createdAtMs,
    )
}

@Keep
@IgnoreExtraProperties
data class EconomyAdjustmentDoc(
    val adjustmentId: String = "",
    val targetUserId: String = "",
    val targetLabel: String = "",
    val action: String = EconomyAdjustmentAction.EMIT.name,
    val amount: Long = 0L,
    val reason: String = "",
    val actorUid: String = "",
    val actorLabel: String = "",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): EconomyAdjustmentRecord = EconomyAdjustmentRecord(
        adjustmentId = adjustmentId,
        targetUserId = targetUserId,
        targetLabel = targetLabel,
        action = EconomyAdjustmentAction.fromName(action),
        amount = amount.toInt().coerceAtLeast(0),
        reason = reason,
        actorUid = actorUid,
        actorLabel = actorLabel,
        createdAtMs = createdAt?.toDate()?.time ?: createdAtMs,
    )
}
