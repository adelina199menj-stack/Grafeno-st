package com.example.data.remote.firebase

import androidx.annotation.Keep
import com.example.domain.model.AdminAccessPolicy
import com.example.domain.model.AdminAuditLogEntry
import com.example.domain.model.AdminRoleRecord
import com.example.domain.model.EconomyConfig
import com.example.domain.model.EventCtaType
import com.example.domain.model.EventTargetAudience
import com.example.domain.model.GlobalEventAnnouncement
import com.example.domain.model.PointsEconomySummary
import com.example.domain.model.SanctionLevel
import com.example.domain.model.StaffRoleLevel
import com.example.domain.model.StoreCatalogConfig
import com.example.domain.model.UserAdminGrant
import com.example.domain.model.UserBanRecord
import com.example.domain.model.normalizeHexColor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class StoreCatalogConfigDoc(
    val docId: String = StoreCatalogConfig.CONFIG_DOC_ID,
    val deletedItemIds: List<String> = emptyList(),
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): StoreCatalogConfig = StoreCatalogConfig(
        docId = docId.ifBlank { StoreCatalogConfig.CONFIG_DOC_ID },
        deletedItemIds = deletedItemIds.filter { it.isNotBlank() }.toSet(),
        updatedBy = updatedBy,
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(adminEmail: String): Map<String, Any> = mapOf(
        "docId" to StoreCatalogConfig.CONFIG_DOC_ID,
        "deletedItemIds" to deletedItemIds.filter { it.isNotBlank() }.distinct().take(300),
        "updatedBy" to adminEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
        "updatedAtMs" to System.currentTimeMillis(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(adminEmail: String): Map<String, Any> = mapOf(
        "deletedItemIds" to deletedItemIds.filter { it.isNotBlank() }.distinct().take(300),
        "updatedBy" to adminEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
        "updatedAtMs" to System.currentTimeMillis(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class GlobalEventAnnouncementDoc(
    val eventId: String = "",
    val title: String = "",
    val message: String = "",
    val badgeLabel: String = "Evento",
    val accentColorHex: String = "#33C9FF",
    val bonusPointsHint: Long = 0L,
    val active: Boolean = true,
    val pinned: Boolean = false,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val priority: Long = 0L,
    val targetAudience: String = EventTargetAudience.ALL.name,
    val ctaType: String = EventCtaType.NONE.name,
    val ctaTarget: String = "",
    val eventType: String = com.example.domain.model.EventType.ANNOUNCEMENT.name,
    val displayLocations: List<String> = com.example.domain.model.EventDisplayLocation.defaultLocations.map { it.name },
    val targetVersionName: String = "",
    val targetVersionCode: Long = 0L,
    val hideIfUpToDate: Boolean = true,
    val githubUrl: String = "",
    val secondaryCtaLabel: String = "MediaFire",
    val secondaryCtaUrl: String = "",
    val createdBy: String = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): GlobalEventAnnouncement = GlobalEventAnnouncement(
        eventId = eventId,
        title = title.ifBlank { "Anuncio" },
        message = message,
        badgeLabel = badgeLabel.ifBlank { "Evento" },
        accentColorHex = normalizeHexColor(accentColorHex, "#33C9FF"),
        bonusPointsHint = bonusPointsHint.toInt().coerceIn(0, 100_000),
        active = active,
        pinned = pinned,
        startsAtMs = startsAtMs.coerceAtLeast(0L),
        endsAtMs = endsAtMs.coerceAtLeast(0L),
        priority = priority.toInt().coerceIn(0, 100),
        targetAudience = EventTargetAudience.fromRaw(targetAudience),
        ctaType = EventCtaType.fromRaw(ctaType),
        ctaTarget = ctaTarget,
        eventType = com.example.domain.model.EventType.fromRaw(eventType),
        displayLocations = com.example.domain.model.EventDisplayLocation.parseList(displayLocations),
        targetVersionName = targetVersionName.trim().take(24),
        targetVersionCode = targetVersionCode.toInt().coerceIn(0, 1_000_000),
        hideIfUpToDate = hideIfUpToDate,
        githubUrl = githubUrl.trim().take(400),
        secondaryCtaLabel = secondaryCtaLabel.trim().ifBlank { "MediaFire" }.take(24),
        secondaryCtaUrl = secondaryCtaUrl.trim().take(400),
        createdBy = createdBy,
        updatedAtMs = updatedAtMs,
    )

    private fun normalizedLocations(): List<String> =
        com.example.domain.model.EventDisplayLocation.parseList(displayLocations)
            .map { it.name }
            .distinct()
            .take(6)

    fun toCreateMap(adminEmail: String): Map<String, Any> {
        val cleanTitle = title.trim().ifBlank { "Evento Global" }.let {
            if (it.length < 2) it.padEnd(2, '_') else it.take(80)
        }
        val cleanMsg = message.trim().ifBlank { "Novedades disponibles en la plataforma." }.take(280)
        val cleanBadge = badgeLabel.trim().ifBlank { "Evento" }.take(24)
        val safeEnd = if (endsAtMs > 0L && endsAtMs > startsAtMs) endsAtMs else 0L
        return mapOf(
            "eventId" to sanitizeFirestoreDocId(eventId),
            "title" to cleanTitle,
            "message" to cleanMsg,
            "badgeLabel" to cleanBadge,
            "accentColorHex" to normalizeHexColor(accentColorHex, "#33C9FF"),
            "bonusPointsHint" to bonusPointsHint.coerceIn(0L, 100_000L),
            "active" to active,
            "pinned" to pinned,
            "startsAtMs" to startsAtMs.coerceAtLeast(0L),
            "endsAtMs" to safeEnd,
            "priority" to priority.coerceIn(0L, 100L),
            "targetAudience" to EventTargetAudience.fromRaw(targetAudience).name,
            "ctaType" to EventCtaType.fromRaw(ctaType).name,
            "ctaTarget" to ctaTarget.trim().take(400),
            "eventType" to com.example.domain.model.EventType.fromRaw(eventType).name,
            "displayLocations" to normalizedLocations(),
            "targetVersionName" to targetVersionName.trim().take(24),
            "targetVersionCode" to targetVersionCode.coerceIn(0L, 1_000_000L),
            "hideIfUpToDate" to hideIfUpToDate,
            "githubUrl" to githubUrl.trim().take(400),
            "secondaryCtaLabel" to secondaryCtaLabel.trim().ifBlank { "MediaFire" }.take(24),
            "secondaryCtaUrl" to secondaryCtaUrl.trim().take(400),
            "createdBy" to adminEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
            "updatedAtMs" to updatedAtMs.coerceAtLeast(System.currentTimeMillis()),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }

    fun toUpdateMap(): Map<String, Any> {
        val cleanTitle = title.trim().ifBlank { "Evento Global" }.let {
            if (it.length < 2) it.padEnd(2, '_') else it.take(80)
        }
        val cleanMsg = message.trim().ifBlank { "Novedades disponibles en la plataforma." }.take(280)
        val cleanBadge = badgeLabel.trim().ifBlank { "Evento" }.take(24)
        val safeEnd = if (endsAtMs > 0L && endsAtMs > startsAtMs) endsAtMs else 0L
        return mapOf(
            "title" to cleanTitle,
            "message" to cleanMsg,
            "badgeLabel" to cleanBadge,
            "accentColorHex" to normalizeHexColor(accentColorHex, "#33C9FF"),
            "bonusPointsHint" to bonusPointsHint.coerceIn(0L, 100_000L),
            "active" to active,
            "pinned" to pinned,
            "startsAtMs" to startsAtMs.coerceAtLeast(0L),
            "endsAtMs" to safeEnd,
            "priority" to priority.coerceIn(0L, 100L),
            "targetAudience" to EventTargetAudience.fromRaw(targetAudience).name,
            "ctaType" to EventCtaType.fromRaw(ctaType).name,
            "ctaTarget" to ctaTarget.trim().take(400),
            "eventType" to com.example.domain.model.EventType.fromRaw(eventType).name,
            "displayLocations" to normalizedLocations(),
            "targetVersionName" to targetVersionName.trim().take(24),
            "targetVersionCode" to targetVersionCode.coerceIn(0L, 1_000_000L),
            "hideIfUpToDate" to hideIfUpToDate,
            "githubUrl" to githubUrl.trim().take(400),
            "secondaryCtaLabel" to secondaryCtaLabel.trim().ifBlank { "MediaFire" }.take(24),
            "secondaryCtaUrl" to secondaryCtaUrl.trim().take(400),
            "updatedAtMs" to System.currentTimeMillis(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }

    companion object {
        fun fromDomain(event: GlobalEventAnnouncement, docId: String, creator: String): GlobalEventAnnouncementDoc =
            GlobalEventAnnouncementDoc(
                eventId = docId,
                title = event.title,
                message = event.message,
                badgeLabel = event.badgeLabel,
                accentColorHex = event.accentColorHex,
                bonusPointsHint = event.bonusPointsHint.toLong().coerceIn(0L, 100_000L),
                active = event.active,
                pinned = event.pinned,
                startsAtMs = event.startsAtMs.coerceAtLeast(0L),
                endsAtMs = event.endsAtMs.coerceAtLeast(0L),
                priority = event.priority.toLong().coerceIn(0L, 100L),
                targetAudience = event.targetAudience.name,
                ctaType = event.ctaType.name,
                ctaTarget = event.ctaTarget.trim().take(400),
                eventType = event.eventType.name,
                displayLocations = event.effectiveLocations().map { it.name },
                targetVersionName = event.targetVersionName.trim().take(24),
                targetVersionCode = event.targetVersionCode.toLong().coerceIn(0L, 1_000_000L),
                hideIfUpToDate = event.hideIfUpToDate,
                githubUrl = event.githubUrl.trim().take(400),
                secondaryCtaLabel = event.secondaryCtaLabel.trim().ifBlank { "MediaFire" }.take(24),
                secondaryCtaUrl = event.secondaryCtaUrl.trim().take(400),
                createdBy = creator.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
                updatedAtMs = System.currentTimeMillis(),
            )
    }
}

@Keep
@IgnoreExtraProperties
data class UserAdminGrantDoc(
    val userId: String = "",
    val bonusPoints: Long = 0L,
    val penaltyPoints: Long = 0L,
    val giftedItemIds: List<String> = emptyList(),
    val lastGiftNote: String = "",
    val updatedBy: String = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): UserAdminGrant = UserAdminGrant(
        userId = userId,
        bonusPoints = bonusPoints.toInt().coerceIn(0, 10_000_000),
        penaltyPoints = penaltyPoints.toInt().coerceIn(0, 10_000_000),
        giftedItemIds = giftedItemIds.filter { it.isNotBlank() }.toSet(),
        lastGiftNote = lastGiftNote,
        updatedBy = updatedBy,
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(targetUid: String, adminEmail: String): Map<String, Any> = mapOf(
        "userId" to targetUid,
        "bonusPoints" to bonusPoints.coerceIn(0L, 10_000_000L),
        "penaltyPoints" to penaltyPoints.coerceIn(0L, 10_000_000L),
        "giftedItemIds" to giftedItemIds.filter { it.isNotBlank() }.distinct().take(300),
        "lastGiftNote" to lastGiftNote.trim().take(160),
        "updatedBy" to adminEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
        "updatedAtMs" to System.currentTimeMillis(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(adminEmail: String): Map<String, Any> = mapOf(
        "bonusPoints" to bonusPoints.coerceIn(0L, 10_000_000L),
        "penaltyPoints" to penaltyPoints.coerceIn(0L, 10_000_000L),
        "giftedItemIds" to giftedItemIds.filter { it.isNotBlank() }.distinct().take(300),
        "lastGiftNote" to lastGiftNote.trim().take(160),
        "updatedBy" to adminEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
        "updatedAtMs" to System.currentTimeMillis(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class UserBanRecordDoc(
    val userId: String = "",
    val username: String = "",
    val banned: Boolean = true,
    val sanctionLevel: String = SanctionLevel.NONE.name,
    val blockAppAccess: Boolean = false,
    val blockComments: Boolean = false,
    val hidePublicProfile: Boolean = false,
    val blockPointEarning: Boolean = false,
    val blockStoreAccess: Boolean = false,
    val penaltyPoints: Long = 0L,
    val reason: String = "",
    val bannedBy: String = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
    val expiresAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): UserBanRecord = UserBanRecord(
        userId = userId,
        username = username,
        banned = banned,
        sanctionLevel = SanctionLevel.fromRaw(sanctionLevel),
        blockAppAccess = blockAppAccess,
        blockComments = blockComments,
        hidePublicProfile = hidePublicProfile,
        blockPointEarning = blockPointEarning,
        blockStoreAccess = blockStoreAccess,
        penaltyPoints = penaltyPoints.toInt().coerceIn(0, 10_000_000),
        reason = reason,
        bannedBy = bannedBy,
        expiresAtMs = expiresAtMs,
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(targetUid: String, adminEmail: String): Map<String, Any> = mapOf(
        "userId" to targetUid,
        "username" to username.trim().take(40),
        "banned" to banned,
        "sanctionLevel" to SanctionLevel.fromRaw(sanctionLevel).name,
        "blockAppAccess" to blockAppAccess,
        "blockComments" to blockComments,
        "hidePublicProfile" to hidePublicProfile,
        "blockPointEarning" to blockPointEarning,
        "blockStoreAccess" to blockStoreAccess,
        "penaltyPoints" to penaltyPoints.coerceIn(0L, 10_000_000L),
        "reason" to reason.trim().take(240),
        "bannedBy" to adminEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
        "expiresAtMs" to expiresAtMs.coerceAtLeast(0L),
        "updatedAtMs" to System.currentTimeMillis(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(adminEmail: String): Map<String, Any> = mapOf(
        "username" to username.trim().take(40),
        "banned" to banned,
        "sanctionLevel" to SanctionLevel.fromRaw(sanctionLevel).name,
        "blockAppAccess" to blockAppAccess,
        "blockComments" to blockComments,
        "hidePublicProfile" to hidePublicProfile,
        "blockPointEarning" to blockPointEarning,
        "blockStoreAccess" to blockStoreAccess,
        "penaltyPoints" to penaltyPoints.coerceIn(0L, 10_000_000L),
        "reason" to reason.trim().take(240),
        "bannedBy" to adminEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
        "expiresAtMs" to expiresAtMs.coerceAtLeast(0L),
        "updatedAtMs" to System.currentTimeMillis(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class EconomyConfigDoc(
    val docId: String = EconomyConfig.DOC_ID,
    val welcomeBonus: Long = PointsEconomySummary.WELCOME_BONUS.toLong(),
    val pointsPerEpisode: Long = PointsEconomySummary.POINTS_PER_EPISODE.toLong(),
    val pointsPerCompletedTitle: Long = PointsEconomySummary.POINTS_PER_COMPLETED_TITLE.toLong(),
    val pointsPerSavedTitle: Long = PointsEconomySummary.POINTS_PER_SAVED_TITLE.toLong(),
    val dailyEarnedCap: Long = EconomyConfig.DEFAULT_DAILY_CAP.toLong(),
    val pointsPerComment: Long = 5L,
    val dailyCommentRewardCap: Long = 25L,
    val streak3DayBonus: Long = 35L,
    val streak7DayBonus: Long = 100L,
    val globalMultiplier: Double = 1.0,
    val multiplierActive: Boolean = false,
    val minWatchMinutesForReward: Long = 5L,
    val handleChangeCost: Long = 200L,
    val delegatedMaxSingleGift: Long = EconomyConfig.DEFAULT_DELEGATED_MAX_GIFT.toLong(),
    val giftMaxSingleAmount: Long = EconomyConfig.DEFAULT_GIFT_MAX_SINGLE.toLong(),
    val giftDailySendCap: Long = EconomyConfig.DEFAULT_GIFT_DAILY_SEND_CAP.toLong(),
    val giftDailyReceiveCap: Long = EconomyConfig.DEFAULT_GIFT_DAILY_RECEIVE_CAP.toLong(),
    val giftCooldownSeconds: Long = EconomyConfig.DEFAULT_GIFT_COOLDOWN_SEC.toLong(),
    val giftAnomalyThreshold: Long = EconomyConfig.DEFAULT_GIFT_ANOMALY_THRESHOLD.toLong(),
    val pollDefaultMaxVotes: Long = EconomyConfig.DEFAULT_POLL_MAX_VOTES.toLong(),
    val clubCreateCost: Long = EconomyConfig.DEFAULT_CLUB_CREATE_COST.toLong(),
    val clubExpandSlotCost: Long = EconomyConfig.DEFAULT_CLUB_EXPAND_COST.toLong(),
    val auctionMinIncrementPercent: Double = EconomyConfig.DEFAULT_AUCTION_MIN_INCREMENT_PCT.toDouble(),
    val activeSeasonId: String = EconomyConfig.DEFAULT_SEASON_ID,
    val autoStabilizationEnabled: Boolean = true,
    val targetBurnRatio: Double = EconomyConfig.DEFAULT_TARGET_BURN_RATIO.toDouble(),
    val minPriceMultiplier: Double = EconomyConfig.DEFAULT_MIN_PRICE_MULT.toDouble(),
    val maxPriceMultiplier: Double = EconomyConfig.DEFAULT_MAX_PRICE_MULT.toDouble(),
    val minRewardMultiplier: Double = EconomyConfig.DEFAULT_MIN_REWARD_MULT.toDouble(),
    val maxRewardMultiplier: Double = EconomyConfig.DEFAULT_MAX_REWARD_MULT.toDouble(),
    val baseP2pFeeRate: Double = EconomyConfig.DEFAULT_BASE_P2P_FEE_RATE.toDouble(),
    val baseAuctionFeeRate: Double = EconomyConfig.DEFAULT_BASE_AUCTION_FEE_RATE.toDouble(),
    val starterPriceProtection: Boolean = true,
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): EconomyConfig = EconomyConfig(
        docId = docId.ifBlank { EconomyConfig.DOC_ID },
        welcomeBonus = welcomeBonus.toInt().coerceIn(0, 5_000),
        pointsPerEpisode = pointsPerEpisode.toInt().coerceIn(0, 500),
        pointsPerCompletedTitle = pointsPerCompletedTitle.toInt().coerceIn(0, 1_000),
        pointsPerSavedTitle = pointsPerSavedTitle.toInt().coerceIn(0, 500),
        dailyEarnedCap = dailyEarnedCap.toInt().coerceIn(0, 10_000),
        pointsPerComment = pointsPerComment.toInt().coerceIn(0, 100),
        dailyCommentRewardCap = dailyCommentRewardCap.toInt().coerceIn(0, 2_000),
        streak3DayBonus = streak3DayBonus.toInt().coerceIn(0, 2_000),
        streak7DayBonus = streak7DayBonus.toInt().coerceIn(0, 5_000),
        globalMultiplier = globalMultiplier.toFloat().coerceIn(1.0f, 3.0f),
        multiplierActive = multiplierActive,
        minWatchMinutesForReward = minWatchMinutesForReward.toInt().coerceIn(0, 120),
        handleChangeCost = handleChangeCost.toInt().coerceIn(0, 10_000),
        delegatedMaxSingleGift = delegatedMaxSingleGift.toInt().coerceIn(0, 50_000),
        giftMaxSingleAmount = giftMaxSingleAmount.toInt().coerceIn(10, 10_000),
        giftDailySendCap = giftDailySendCap.toInt().coerceIn(10, 25_000),
        giftDailyReceiveCap = giftDailyReceiveCap.toInt().coerceIn(10, 50_000),
        giftCooldownSeconds = giftCooldownSeconds.toInt().coerceIn(0, 3_600),
        giftAnomalyThreshold = giftAnomalyThreshold.toInt().coerceIn(50, 25_000),
        pollDefaultMaxVotes = pollDefaultMaxVotes.toInt().coerceIn(1, 20),
        clubCreateCost = clubCreateCost.toInt().coerceIn(0, 50_000),
        clubExpandSlotCost = clubExpandSlotCost.toInt().coerceIn(0, 25_000),
        auctionMinIncrementPercent = auctionMinIncrementPercent.toFloat().coerceIn(0.01f, 0.50f),
        activeSeasonId = activeSeasonId.ifBlank { EconomyConfig.DEFAULT_SEASON_ID },
        autoStabilizationEnabled = autoStabilizationEnabled,
        targetBurnRatio = targetBurnRatio.toFloat().coerceIn(0.15f, 0.70f),
        minPriceMultiplier = minPriceMultiplier.toFloat().coerceIn(0.75f, 1.05f),
        maxPriceMultiplier = maxPriceMultiplier.toFloat().coerceIn(1.00f, 1.75f),
        minRewardMultiplier = minRewardMultiplier.toFloat().coerceIn(0.50f, 1.00f),
        maxRewardMultiplier = maxRewardMultiplier.toFloat().coerceIn(1.00f, 1.50f),
        baseP2pFeeRate = baseP2pFeeRate.toFloat().coerceIn(0f, 0.20f),
        baseAuctionFeeRate = baseAuctionFeeRate.toFloat().coerceIn(0f, 0.15f),
        starterPriceProtection = starterPriceProtection,
        updatedBy = updatedBy,
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(adminEmail: String): Map<String, Any> = mapOf(
        "docId" to EconomyConfig.DOC_ID,
        "welcomeBonus" to welcomeBonus.coerceIn(0L, 5_000L),
        "pointsPerEpisode" to pointsPerEpisode.coerceIn(0L, 500L),
        "pointsPerCompletedTitle" to pointsPerCompletedTitle.coerceIn(0L, 1_000L),
        "pointsPerSavedTitle" to pointsPerSavedTitle.coerceIn(0L, 500L),
        "dailyEarnedCap" to dailyEarnedCap.coerceIn(0L, 10_000L),
        "pointsPerComment" to pointsPerComment.coerceIn(0L, 100L),
        "dailyCommentRewardCap" to dailyCommentRewardCap.coerceIn(0L, 2_000L),
        "streak3DayBonus" to streak3DayBonus.coerceIn(0L, 2_000L),
        "streak7DayBonus" to streak7DayBonus.coerceIn(0L, 5_000L),
        "globalMultiplier" to globalMultiplier.coerceIn(1.0, 3.0),
        "multiplierActive" to multiplierActive,
        "minWatchMinutesForReward" to minWatchMinutesForReward.coerceIn(0L, 120L),
        "handleChangeCost" to handleChangeCost.coerceIn(0L, 10_000L),
        "delegatedMaxSingleGift" to delegatedMaxSingleGift.coerceIn(0L, 50_000L),
        "giftMaxSingleAmount" to giftMaxSingleAmount.coerceIn(10L, 10_000L),
        "giftDailySendCap" to giftDailySendCap.coerceIn(10L, 25_000L),
        "giftDailyReceiveCap" to giftDailyReceiveCap.coerceIn(10L, 50_000L),
        "giftCooldownSeconds" to giftCooldownSeconds.coerceIn(0L, 3_600L),
        "giftAnomalyThreshold" to giftAnomalyThreshold.coerceIn(50L, 25_000L),
        "pollDefaultMaxVotes" to pollDefaultMaxVotes.coerceIn(1L, 20L),
        "clubCreateCost" to clubCreateCost.coerceIn(0L, 50_000L),
        "clubExpandSlotCost" to clubExpandSlotCost.coerceIn(0L, 25_000L),
        "auctionMinIncrementPercent" to auctionMinIncrementPercent.coerceIn(0.01, 0.50),
        "activeSeasonId" to activeSeasonId.trim().take(80).ifBlank { EconomyConfig.DEFAULT_SEASON_ID },
        "autoStabilizationEnabled" to autoStabilizationEnabled,
        "targetBurnRatio" to targetBurnRatio.coerceIn(0.15, 0.70),
        "minPriceMultiplier" to minPriceMultiplier.coerceIn(0.75, 1.05),
        "maxPriceMultiplier" to maxPriceMultiplier.coerceIn(1.00, 1.75),
        "minRewardMultiplier" to minRewardMultiplier.coerceIn(0.50, 1.00),
        "maxRewardMultiplier" to maxRewardMultiplier.coerceIn(1.00, 1.50),
        "baseP2pFeeRate" to baseP2pFeeRate.coerceIn(0.0, 0.20),
        "baseAuctionFeeRate" to baseAuctionFeeRate.coerceIn(0.0, 0.15),
        "starterPriceProtection" to starterPriceProtection,
        "updatedBy" to adminEmail.take(128),
        "updatedAtMs" to System.currentTimeMillis(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(adminEmail: String): Map<String, Any> = mapOf(
        "welcomeBonus" to welcomeBonus.coerceIn(0L, 5_000L),
        "pointsPerEpisode" to pointsPerEpisode.coerceIn(0L, 500L),
        "pointsPerCompletedTitle" to pointsPerCompletedTitle.coerceIn(0L, 1_000L),
        "pointsPerSavedTitle" to pointsPerSavedTitle.coerceIn(0L, 500L),
        "dailyEarnedCap" to dailyEarnedCap.coerceIn(0L, 10_000L),
        "pointsPerComment" to pointsPerComment.coerceIn(0L, 100L),
        "dailyCommentRewardCap" to dailyCommentRewardCap.coerceIn(0L, 2_000L),
        "streak3DayBonus" to streak3DayBonus.coerceIn(0L, 2_000L),
        "streak7DayBonus" to streak7DayBonus.coerceIn(0L, 5_000L),
        "globalMultiplier" to globalMultiplier.coerceIn(1.0, 3.0),
        "multiplierActive" to multiplierActive,
        "minWatchMinutesForReward" to minWatchMinutesForReward.coerceIn(0L, 120L),
        "handleChangeCost" to handleChangeCost.coerceIn(0L, 10_000L),
        "delegatedMaxSingleGift" to delegatedMaxSingleGift.coerceIn(0L, 50_000L),
        "giftMaxSingleAmount" to giftMaxSingleAmount.coerceIn(10L, 10_000L),
        "giftDailySendCap" to giftDailySendCap.coerceIn(10L, 25_000L),
        "giftDailyReceiveCap" to giftDailyReceiveCap.coerceIn(10L, 50_000L),
        "giftCooldownSeconds" to giftCooldownSeconds.coerceIn(0L, 3_600L),
        "giftAnomalyThreshold" to giftAnomalyThreshold.coerceIn(50L, 25_000L),
        "pollDefaultMaxVotes" to pollDefaultMaxVotes.coerceIn(1L, 20L),
        "clubCreateCost" to clubCreateCost.coerceIn(0L, 50_000L),
        "clubExpandSlotCost" to clubExpandSlotCost.coerceIn(0L, 25_000L),
        "auctionMinIncrementPercent" to auctionMinIncrementPercent.coerceIn(0.01, 0.50),
        "activeSeasonId" to activeSeasonId.trim().take(80).ifBlank { EconomyConfig.DEFAULT_SEASON_ID },
        "autoStabilizationEnabled" to autoStabilizationEnabled,
        "targetBurnRatio" to targetBurnRatio.coerceIn(0.15, 0.70),
        "minPriceMultiplier" to minPriceMultiplier.coerceIn(0.75, 1.05),
        "maxPriceMultiplier" to maxPriceMultiplier.coerceIn(1.00, 1.75),
        "minRewardMultiplier" to minRewardMultiplier.coerceIn(0.50, 1.00),
        "maxRewardMultiplier" to maxRewardMultiplier.coerceIn(1.00, 1.50),
        "baseP2pFeeRate" to baseP2pFeeRate.coerceIn(0.0, 0.20),
        "baseAuctionFeeRate" to baseAuctionFeeRate.coerceIn(0.0, 0.15),
        "starterPriceProtection" to starterPriceProtection,
        "updatedBy" to adminEmail.take(128),
        "updatedAtMs" to System.currentTimeMillis(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    companion object {
        fun fromDomain(cfg: EconomyConfig, adminEmail: String): EconomyConfigDoc = EconomyConfigDoc(
            docId = EconomyConfig.DOC_ID,
            welcomeBonus = cfg.welcomeBonus.toLong().coerceIn(0L, 5_000L),
            pointsPerEpisode = cfg.pointsPerEpisode.toLong().coerceIn(0L, 500L),
            pointsPerCompletedTitle = cfg.pointsPerCompletedTitle.toLong().coerceIn(0L, 1_000L),
            pointsPerSavedTitle = cfg.pointsPerSavedTitle.toLong().coerceIn(0L, 500L),
            dailyEarnedCap = cfg.dailyEarnedCap.toLong().coerceIn(0L, 10_000L),
            pointsPerComment = cfg.pointsPerComment.toLong().coerceIn(0L, 100L),
            dailyCommentRewardCap = cfg.dailyCommentRewardCap.toLong().coerceIn(0L, 2_000L),
            streak3DayBonus = cfg.streak3DayBonus.toLong().coerceIn(0L, 2_000L),
            streak7DayBonus = cfg.streak7DayBonus.toLong().coerceIn(0L, 5_000L),
            globalMultiplier = cfg.globalMultiplier.toDouble().coerceIn(1.0, 3.0),
            multiplierActive = cfg.multiplierActive,
            minWatchMinutesForReward = cfg.minWatchMinutesForReward.toLong().coerceIn(0L, 120L),
            handleChangeCost = cfg.handleChangeCost.toLong().coerceIn(0L, 10_000L),
            delegatedMaxSingleGift = cfg.delegatedMaxSingleGift.toLong().coerceIn(0L, 50_000L),
            giftMaxSingleAmount = cfg.giftMaxSingleAmount.toLong().coerceIn(10L, 10_000L),
            giftDailySendCap = cfg.giftDailySendCap.toLong().coerceIn(10L, 25_000L),
            giftDailyReceiveCap = cfg.giftDailyReceiveCap.toLong().coerceIn(10L, 50_000L),
            giftCooldownSeconds = cfg.giftCooldownSeconds.toLong().coerceIn(0L, 3_600L),
            giftAnomalyThreshold = cfg.giftAnomalyThreshold.toLong().coerceIn(50L, 25_000L),
            pollDefaultMaxVotes = cfg.pollDefaultMaxVotes.toLong().coerceIn(1L, 20L),
            clubCreateCost = cfg.clubCreateCost.toLong().coerceIn(0L, 50_000L),
            clubExpandSlotCost = cfg.clubExpandSlotCost.toLong().coerceIn(0L, 25_000L),
            auctionMinIncrementPercent = cfg.auctionMinIncrementPercent.toDouble().coerceIn(0.01, 0.50),
            activeSeasonId = cfg.activeSeasonId.trim().take(80).ifBlank { EconomyConfig.DEFAULT_SEASON_ID },
            autoStabilizationEnabled = cfg.autoStabilizationEnabled,
            targetBurnRatio = cfg.targetBurnRatio.toDouble().coerceIn(0.15, 0.70),
            minPriceMultiplier = cfg.minPriceMultiplier.toDouble().coerceIn(0.75, 1.05),
            maxPriceMultiplier = cfg.maxPriceMultiplier.toDouble().coerceIn(1.00, 1.75),
            minRewardMultiplier = cfg.minRewardMultiplier.toDouble().coerceIn(0.50, 1.00),
            maxRewardMultiplier = cfg.maxRewardMultiplier.toDouble().coerceIn(1.00, 1.50),
            baseP2pFeeRate = cfg.baseP2pFeeRate.toDouble().coerceIn(0.0, 0.20),
            baseAuctionFeeRate = cfg.baseAuctionFeeRate.toDouble().coerceIn(0.0, 0.15),
            starterPriceProtection = cfg.starterPriceProtection,
            updatedBy = adminEmail.take(128),
            updatedAtMs = System.currentTimeMillis(),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class AdminRoleDoc(
    val userId: String = "",
    val email: String = "",
    val displayLabel: String = "",
    val roleLevel: Long = StaffRoleLevel.MODERATOR.level.toLong(),
    val canManageCatalog: Boolean = false,
    val canManageEvents: Boolean = false,
    val canManageEconomy: Boolean = false,
    val canGrantRewards: Boolean = false,
    val canModerateUsers: Boolean = false,
    val canManageReports: Boolean = false,
    val canCustomizeIdentity: Boolean = false,
    val canViewAuditLogs: Boolean = false,
    val templateId: String = "",
    val templateName: String = "",
    val active: Boolean = true,
    val grantedBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): AdminRoleRecord = AdminRoleRecord(
        userId = userId,
        email = email,
        displayLabel = displayLabel,
        roleLevel = StaffRoleLevel.normalizeDelegated(roleLevel.toInt()),
        canManageCatalog = canManageCatalog,
        canManageEvents = canManageEvents,
        canManageEconomy = canManageEconomy,
        canGrantRewards = canGrantRewards,
        canModerateUsers = canModerateUsers,
        canManageReports = canManageReports,
        canCustomizeIdentity = canCustomizeIdentity,
        canViewAuditLogs = canViewAuditLogs,
        templateId = templateId,
        templateName = templateName,
        active = active,
        grantedBy = grantedBy,
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(targetUid: String, granterEmail: String): Map<String, Any> = mapOf(
        "userId" to targetUid,
        "email" to email.trim().take(128),
        "displayLabel" to displayLabel.trim().ifBlank { "Admin Delegado" }.take(40),
        "roleLevel" to StaffRoleLevel.normalizeDelegated(roleLevel.toInt()).toLong(),
        "canManageCatalog" to canManageCatalog,
        "canManageEvents" to canManageEvents,
        "canManageEconomy" to canManageEconomy,
        "canGrantRewards" to canGrantRewards,
        "canModerateUsers" to canModerateUsers,
        "canManageReports" to canManageReports,
        "canCustomizeIdentity" to canCustomizeIdentity,
        "canViewAuditLogs" to canViewAuditLogs,
        "templateId" to templateId.trim().take(64),
        "templateName" to templateName.trim().take(40),
        "active" to active,
        "grantedBy" to granterEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
        "updatedAtMs" to System.currentTimeMillis(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(granterEmail: String): Map<String, Any> = mapOf(
        "email" to email.trim().take(128),
        "displayLabel" to displayLabel.trim().ifBlank { "Admin Delegado" }.take(40),
        "roleLevel" to StaffRoleLevel.normalizeDelegated(roleLevel.toInt()).toLong(),
        "canManageCatalog" to canManageCatalog,
        "canManageEvents" to canManageEvents,
        "canManageEconomy" to canManageEconomy,
        "canGrantRewards" to canGrantRewards,
        "canModerateUsers" to canModerateUsers,
        "canManageReports" to canManageReports,
        "canCustomizeIdentity" to canCustomizeIdentity,
        "canViewAuditLogs" to canViewAuditLogs,
        "templateId" to templateId.trim().take(64),
        "templateName" to templateName.trim().take(40),
        "active" to active,
        "grantedBy" to granterEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
        "updatedAtMs" to System.currentTimeMillis(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    companion object {
        fun fromDomain(role: AdminRoleRecord, granterEmail: String): AdminRoleDoc = AdminRoleDoc(
            userId = sanitizeFirestoreDocId(role.userId),
            email = role.email.trim().take(128),
            displayLabel = role.displayLabel.trim().ifBlank { "Admin Delegado" }.take(40),
            roleLevel = StaffRoleLevel.normalizeDelegated(role.roleLevel).toLong(),
            canManageCatalog = role.canManageCatalog,
            canManageEvents = role.canManageEvents,
            canManageEconomy = role.canManageEconomy,
            canGrantRewards = role.canGrantRewards,
            canModerateUsers = role.canModerateUsers,
            canManageReports = role.canManageReports,
            canCustomizeIdentity = role.canCustomizeIdentity,
            canViewAuditLogs = role.canViewAuditLogs,
            templateId = role.templateId.trim().take(64),
            templateName = role.templateName.trim().take(40),
            active = role.active,
            grantedBy = granterEmail.take(128),
            updatedAtMs = System.currentTimeMillis(),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class AdminAuditLogDoc(
    val logId: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetId: String = "",
    val summary: String = "",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): AdminAuditLogEntry = AdminAuditLogEntry(
        logId = logId,
        actorUid = actorUid,
        actorEmail = actorEmail,
        action = action,
        targetId = targetId,
        summary = summary,
        createdAtMs = createdAtMs,
    )

    fun toCreateMap(docId: String): Map<String, Any> = mapOf(
        "logId" to docId,
        "actorUid" to actorUid.take(128),
        "actorEmail" to actorEmail.take(128),
        "action" to action.take(40),
        "targetId" to targetId.take(128),
        "summary" to summary.take(240),
        "createdAtMs" to createdAtMs.coerceAtLeast(System.currentTimeMillis()),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}
