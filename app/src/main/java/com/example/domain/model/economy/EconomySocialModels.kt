package com.example.domain.model.economy

/**
 * Virtual gift badge categories users can send together with points.
 */
enum class GiftBadgeType(
    val label: String,
    val defaultNote: String,
    val accentHex: String,
    val suggestedPoints: Int,
) {
    RECOGNITION("Reconocimiento", "Gracias por aportar a la comunidad", "#38BDF8", 50),
    CHEER("Aplauso", "Excelente recomendación", "#22C55E", 25),
    COLLECTOR_SEAL("Sello coleccionista", "Gran colección de temporada", "#A78BFA", 100),
    EVENT_MEDAL("Medalla de evento", "Destacado en la actividad", "#F59E0B", 150);

    companion object {
        fun fromName(raw: String?): GiftBadgeType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: RECOGNITION
    }
}

data class PointGiftRecord(
    val giftId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderHandle: String = "",
    val receiverId: String = "",
    val receiverName: String = "",
    val receiverHandle: String = "",
    val amountPoints: Int = 0,
    val feeBurned: Int = 0,
    val netAmountPoints: Int = amountPoints,
    val badgeType: GiftBadgeType = GiftBadgeType.RECOGNITION,
    val message: String = "",
    val dayKey: String = "",
    val flaggedAnomaly: Boolean = false,
    val anomalyReason: String = "",
    val createdAtMs: Long = 0L,
)

data class GiftDailyLimitState(
    val userId: String = "",
    val dayKey: String = "",
    val sentPointsToday: Int = 0,
    val sentCountToday: Int = 0,
    val receivedPointsToday: Int = 0,
    val lastSentAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class GiftLimitPolicy(
    val maxSingleGift: Int = 500,
    val dailySendCap: Int = 1_000,
    val dailyReceiveCap: Int = 2_000,
    val cooldownSeconds: Int = 30,
    val anomalyAlertThreshold: Int = 400,
)

sealed interface GiftValidationResult {
    data class Allowed(val flagAnomaly: Boolean, val anomalyReason: String = "") : GiftValidationResult
    data class Rejected(val message: String) : GiftValidationResult
}

object GiftAntiFraudValidator {
    fun validate(
        senderId: String,
        receiverId: String,
        amountPoints: Int,
        senderAvailableBalance: Int,
        senderIsSanctioned: Boolean,
        senderLimitState: GiftDailyLimitState?,
        receiverLimitState: GiftDailyLimitState?,
        policy: GiftLimitPolicy,
        nowMs: Long,
        dayKey: String,
    ): GiftValidationResult {
        if (senderId.isBlank() || receiverId.isBlank()) {
            return GiftValidationResult.Rejected("Selecciona un destinatario válido.")
        }
        if (senderId == receiverId) {
            return GiftValidationResult.Rejected("No puedes enviarte regalos ni puntos a tu propia cuenta.")
        }
        if (senderIsSanctioned) {
            return GiftValidationResult.Rejected("Tu cuenta tiene una restricción activa para transferencias.")
        }
        if (amountPoints <= 0) {
            return GiftValidationResult.Rejected("La cantidad debe ser mayor que cero.")
        }
        if (amountPoints > policy.maxSingleGift) {
            return GiftValidationResult.Rejected("El máximo por transferencia es ${policy.maxSingleGift} pts.")
        }
        if (amountPoints > senderAvailableBalance) {
            return GiftValidationResult.Rejected("Saldo disponible insuficiente ($senderAvailableBalance pts).")
        }

        val senderToday = if (senderLimitState?.dayKey == dayKey) senderLimitState else null
        val receiverToday = if (receiverLimitState?.dayKey == dayKey) receiverLimitState else null

        if (senderToday != null && policy.cooldownSeconds > 0) {
            val elapsedMs = (nowMs - senderToday.lastSentAtMs).coerceAtLeast(0L)
            val requiredMs = policy.cooldownSeconds * 1_000L
            if (senderToday.lastSentAtMs > 0L && elapsedMs < requiredMs) {
                val waitSec = ((requiredMs - elapsedMs + 999L) / 1_000L).coerceAtLeast(1L)
                return GiftValidationResult.Rejected("Espera $waitSec s antes de enviar otro regalo.")
            }
        }

        val sentAfter = (senderToday?.sentPointsToday ?: 0) + amountPoints
        if (sentAfter > policy.dailySendCap) {
            val remaining = (policy.dailySendCap - (senderToday?.sentPointsToday ?: 0)).coerceAtLeast(0)
            return GiftValidationResult.Rejected(
                "Superas tu límite diario de envío (${policy.dailySendCap} pts). Te quedan $remaining pts hoy.",
            )
        }

        val receivedAfter = (receiverToday?.receivedPointsToday ?: 0) + amountPoints
        if (receivedAfter > policy.dailyReceiveCap) {
            return GiftValidationResult.Rejected("Esta cuenta alcanzó su límite diario de regalos recibidos.")
        }

        val isSpike = amountPoints >= policy.anomalyAlertThreshold ||
            (senderToday != null && senderToday.sentCountToday >= 5)
        val reason = when {
            amountPoints >= policy.anomalyAlertThreshold -> "Transferencia P2P elevada: $amountPoints pts."
            senderToday != null && senderToday.sentCountToday >= 5 -> "Alta frecuencia de transferencias (${senderToday.sentCountToday + 1} envíos hoy)."
            else -> ""
        }
        return GiftValidationResult.Allowed(flagAnomaly = isSpike, anomalyReason = reason)
    }
}

enum class ClubRole(val label: String) {
    OWNER("Fundador"),
    MODERATOR("Moderador"),
    MEMBER("Miembro");

    companion object {
        fun fromName(raw: String?): ClubRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEMBER
    }
}

data class CommunityClub(
    val clubId: String = "",
    val name: String = "",
    val description: String = "",
    val badgeLabel: String = "CL",
    val accentColorHex: String = "#38BDF8",
    val ownerId: String = "",
    val ownerName: String = "",
    val membersCount: Int = 1,
    val maxMembers: Int = 25,
    val creationCostPaid: Int = 0,
    val active: Boolean = true,
    val internalEventNote: String = "",
    val updatedAtMs: Long = 0L,
) {
    val hasOpenSlot: Boolean get() = membersCount < maxMembers
}

data class ClubMembership(
    val membershipId: String = "",
    val clubId: String = "",
    val clubName: String = "",
    val clubBadge: String = "",
    val userId: String = "",
    val userName: String = "",
    val role: ClubRole = ClubRole.MEMBER,
    val joinedAtMs: Long = 0L,
) {
    companion object {
        fun docId(clubId: String, userId: String): String =
            "${clubId.take(64)}__${userId.take(64)}".replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }
}

enum class AuctionStatus(val label: String) {
    ACTIVE("Activa"),
    PAUSED("Pausada"),
    ENDED("Finalizada"),
    CANCELLED("Cancelada");

    companion object {
        fun fromName(raw: String?): AuctionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

data class AuctionListing(
    val auctionId: String = "",
    val title: String = "",
    val description: String = "",
    val itemCategory: String = "FRAME",
    val itemRewardId: String = "",
    val rarityLabel: String = "Edición Limitada",
    val accentColorHex: String = "#A78BFA",
    val startingBid: Int = 500,
    val currentBid: Int = 500,
    val minIncrement: Int = 50,
    val highestBidderId: String = "",
    val highestBidderName: String = "",
    val bidsCount: Int = 0,
    val status: AuctionStatus = AuctionStatus.ACTIVE,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val sellerId: String = "system",
    val minRankRequired: EconomicRank = EconomicRank.BRONCE,
    val createdBy: String = "",
    val updatedAtMs: Long = 0L,
) {
    val nextMinimumBid: Int
        get() = if (bidsCount == 0) startingBid.coerceAtLeast(1) else currentBid + minIncrement.coerceAtLeast(1)

    fun isOpenAt(nowMs: Long): Boolean {
        if (status != AuctionStatus.ACTIVE) return false
        if (startsAtMs > 0L && nowMs < startsAtMs) return false
        if (endsAtMs > 0L && nowMs >= endsAtMs) return false
        return true
    }

    fun remainingMs(nowMs: Long): Long =
        if (endsAtMs <= 0L) 0L else (endsAtMs - nowMs).coerceAtLeast(0L)
}

data class AuctionBidRecord(
    val bidId: String = "",
    val auctionId: String = "",
    val bidderId: String = "",
    val bidderName: String = "",
    val amount: Int = 0,
    val previousBidderId: String = "",
    val previousBidRefunded: Int = 0,
    val createdAtMs: Long = 0L,
)

sealed interface AuctionBidValidationResult {
    data class Valid(val amount: Int, val displacedBidderId: String, val refundAmount: Int) : AuctionBidValidationResult
    data class Rejected(val message: String) : AuctionBidValidationResult
}

object AuctionBidValidator {
    fun computeMinNextBid(listing: AuctionListing, minIncrementPercent: Float = 0.05f): Int {
        if (listing.bidsCount == 0) return listing.startingBid.coerceAtLeast(1)
        val percentStep = (listing.currentBid * minIncrementPercent).toInt().coerceAtLeast(1)
        val step = maxOf(listing.minIncrement.coerceAtLeast(1), percentStep)
        return listing.currentBid + step
    }

    fun validate(
        listing: AuctionListing,
        bidderId: String,
        bidAmount: Int,
        bidderAvailableBalance: Int,
        isSanctioned: Boolean,
        nowMs: Long,
        minIncrementPercent: Float = 0.05f,
        bidderRank: EconomicRank = EconomicRank.BRONCE,
    ): AuctionBidValidationResult {
        if (bidderId.isBlank()) {
            return AuctionBidValidationResult.Rejected("Inicia sesión para ofertar.")
        }
        if (isSanctioned) {
            return AuctionBidValidationResult.Rejected("Tu cuenta tiene restricciones activas para participar.")
        }
        if (!RankGateValidator.canAccess(bidderRank, listing.minRankRequired)) {
            return AuctionBidValidationResult.Rejected("Requiere rango ${listing.minRankRequired.displayName} o superior para ofertar.")
        }
        if (listing.status == AuctionStatus.PAUSED) {
            return AuctionBidValidationResult.Rejected("Esta subasta está pausada temporalmente.")
        }
        if (listing.status == AuctionStatus.ACTIVE && listing.startsAtMs > 0L && nowMs < listing.startsAtMs) {
            return AuctionBidValidationResult.Rejected("Esta subasta aún no ha comenzado.")
        }
        if (listing.status != AuctionStatus.ACTIVE || (listing.endsAtMs > 0L && nowMs >= listing.endsAtMs)) {
            return AuctionBidValidationResult.Rejected("Esta subasta ya cerró.")
        }
        if (listing.sellerId == bidderId) {
            return AuctionBidValidationResult.Rejected("No puedes ofertar en tu propia publicación.")
        }
        if (listing.highestBidderId == bidderId && listing.bidsCount > 0) {
            return AuctionBidValidationResult.Rejected("Ya lideras esta subasta con la oferta actual.")
        }
        val minBid = computeMinNextBid(listing, minIncrementPercent)
        if (bidAmount < minBid) {
            return AuctionBidValidationResult.Rejected("La oferta mínima siguiente es $minBid pts.")
        }
        if (bidAmount > bidderAvailableBalance) {
            return AuctionBidValidationResult.Rejected("Saldo insuficiente ($bidderAvailableBalance pts disponibles).")
        }
        val displaced = if (listing.bidsCount > 0 && listing.highestBidderId.isNotBlank()) {
            listing.highestBidderId
        } else {
            ""
        }
        val refund = if (displaced.isNotBlank()) listing.currentBid.coerceAtLeast(0) else 0
        return AuctionBidValidationResult.Valid(
            amount = bidAmount,
            displacedBidderId = displaced,
            refundAmount = refund,
        )
    }
}
