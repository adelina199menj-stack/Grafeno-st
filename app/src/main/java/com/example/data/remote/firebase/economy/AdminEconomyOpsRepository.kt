package com.example.data.remote.firebase.economy

import com.example.data.remote.firebase.FirestoreErrorHandler
import com.example.domain.model.economy.AuctionListing
import com.example.domain.model.economy.AuctionStatus
import com.example.domain.model.economy.CommunityPoll
import com.example.domain.model.economy.EconomyAdjustmentAction
import com.example.domain.model.economy.EconomyAdjustmentRecord
import com.example.domain.model.economy.EconomyLedgerEntry
import com.example.domain.model.economy.EconomyLedgerType
import com.example.domain.model.economy.EconomySeason
import com.example.domain.model.economy.EconomyWalletExt
import com.example.domain.model.economy.ExclusiveEvent
import com.example.domain.model.economy.MissionDefinition
import com.example.domain.model.economy.PointGiftRecord
import com.example.domain.model.normalizeHexColor
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Administrative economy governance: manual emit/burn adjustments with audit log,
 * seasons, missions, polls, exclusive events, club moderation, auction lifecycle,
 * and anomalous P2P gift monitoring.
 */
class AdminEconomyOpsRepository(
    private val db: FirebaseFirestore,
) {
    fun observeAdjustments(limit: Long = 50L): Flow<List<EconomyAdjustmentRecord>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.ADJUSTMENTS)
            .orderBy("createdAtMs", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(1L, 120L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(EconomyAdjustmentDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows)
            }
        awaitClose { listener.remove() }
    }

    fun observeFlaggedGifts(limit: Long = 40L): Flow<List<PointGiftRecord>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.GIFTS)
            .whereEqualTo("flaggedAnomaly", true)
            .limit(limit.coerceIn(1L, 100L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(PointGiftDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }.sortedByDescending { it.createdAtMs }
                trySend(rows)
            }
        awaitClose { listener.remove() }
    }

    suspend fun applyManualAdjustment(
        actorUid: String,
        actorEmail: String,
        targetUserId: String,
        targetLabel: String,
        action: EconomyAdjustmentAction,
        amount: Int,
        reason: String,
        seasonId: String,
    ): Result<Unit> {
        val cleanReason = reason.trim()
        if (targetUserId.isBlank()) return Result.failure(IllegalArgumentException("Selecciona un usuario."))
        if (amount <= 0) return Result.failure(IllegalArgumentException("El monto debe ser mayor que cero."))
        if (cleanReason.length < 4) return Result.failure(IllegalArgumentException("Indica una razón de al menos 4 caracteres."))

        val adjId = EconomyDocKeys.safeId("adj_${UUID.randomUUID().toString().take(12)}")
        val adjRef = db.collection(EconomyDocKeys.ADJUSTMENTS).document(adjId)
        val wRef = db.collection(EconomyDocKeys.USERS)
            .document(targetUserId)
            .collection(EconomyDocKeys.WALLET_EXT)
            .document(EconomyWalletExt.DOC_ID)
        val ledId = EconomyDocKeys.safeId("led_adj_${UUID.randomUUID().toString().take(12)}")
        val lRef = db.collection(EconomyDocKeys.USERS)
            .document(targetUserId)
            .collection(EconomyDocKeys.LEDGER)
            .document(ledId)
        val auditId = EconomyDocKeys.safeId("aud_${UUID.randomUUID().toString().take(12)}")
        val auditRef = db.collection(EconomyDocKeys.AUDIT_LOGS).document(auditId)
        val nowMs = System.currentTimeMillis()

        return try {
            db.runTransaction { tx ->
                val wSnap = tx.get(wRef)
                val wallet = wSnap.toObject(EconomyWalletExtDoc::class.java)?.toDomain()
                    ?: EconomyWalletExt(userId = targetUserId, seasonId = seasonId)

                val nextEmit = if (action == EconomyAdjustmentAction.EMIT) {
                    wallet.adminEmitPoints + amount
                } else {
                    wallet.adminEmitPoints
                }
                val nextBurn = if (action == EconomyAdjustmentAction.BURN) {
                    wallet.adminBurnPoints + amount
                } else {
                    wallet.adminBurnPoints
                }

                if (wSnap.exists()) {
                    tx.update(
                        wRef,
                        mapOf(
                            "adminEmitPoints" to nextEmit.toLong(),
                            "adminBurnPoints" to nextBurn.toLong(),
                            "seasonPoints" to wallet.seasonPoints.toLong(),
                            "updatedAtMs" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                } else {
                    tx.set(
                        wRef,
                        EconomyWalletExtDoc.toFullMap(
                            wallet.copy(adminEmitPoints = nextEmit, adminBurnPoints = nextBurn, updatedAtMs = nowMs),
                            includeCreatedAt = true,
                        ),
                    )
                }

                tx.set(
                    adjRef,
                    mapOf(
                        "adjustmentId" to adjId,
                        "targetUserId" to targetUserId,
                        "targetLabel" to targetLabel.trim().take(40).ifBlank { targetUserId.take(12) },
                        "action" to action.name,
                        "amount" to amount.toLong(),
                        "reason" to cleanReason.take(240),
                        "actorUid" to actorUid,
                        "actorLabel" to actorEmail.take(128),
                        "createdAtMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                val delta = if (action == EconomyAdjustmentAction.EMIT) amount else -amount
                val projectedWalletExt = wallet.copy(
                    adminEmitPoints = nextEmit,
                    adminBurnPoints = nextBurn,
                )
                val projectedBalanceAfter = (projectedWalletExt.netAvailableDelta).coerceAtLeast(0)
                val projectedLifetimeAfter = (projectedWalletExt.netLifetimeDelta).coerceAtLeast(0)
                tx.set(
                    lRef,
                    EconomyLedgerDoc.toCreateMap(
                        EconomyLedgerEntry(
                            entryId = ledId,
                            userId = targetUserId,
                            type = if (action == EconomyAdjustmentAction.EMIT) EconomyLedgerType.ADMIN_EMIT else EconomyLedgerType.ADMIN_BURN,
                            amountDelta = delta,
                            balanceAfter = projectedBalanceAfter,
                            lifetimeAfter = projectedLifetimeAfter,
                            referenceId = adjId,
                            note = "${action.label}: $cleanReason".take(180),
                            seasonId = seasonId,
                            createdAtMs = nowMs,
                        ),
                    ),
                )

                tx.set(
                    auditRef,
                    mapOf(
                        "logId" to auditId,
                        "actorUid" to actorUid,
                        "actorEmail" to actorEmail.take(128),
                        "action" to if (action == EconomyAdjustmentAction.EMIT) "ECONOMY_EMIT" else "ECONOMY_BURN",
                        "targetId" to targetUserId,
                        "summary" to "${action.label} $amount pts a $targetLabel: $cleanReason".take(240),
                        "createdAtMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun saveSeason(season: EconomySeason, actorEmail: String): Result<Unit> {
        val docId = EconomyDocKeys.safeId(season.seasonId.ifBlank { "season_${System.currentTimeMillis()}" }, 64)
        val ref = db.collection(EconomyDocKeys.SEASONS).document(docId)
        return try {
            val exists = ref.get().await().exists()
            val map = mutableMapOf<String, Any>(
                "seasonId" to docId,
                "name" to season.name.trim().ifBlank { "Nueva Temporada" }.take(60),
                "description" to season.description.trim().take(220),
                "themeAccentHex" to normalizeHexColor(season.themeAccentHex, "#38BDF8"),
                "bonusMultiplier" to season.bonusMultiplier.toDouble().coerceIn(1.0, 3.0),
                "targetPoints" to season.targetPoints.toLong().coerceIn(100L, 1_000_000L),
                "status" to season.status.name,
                "startsAtMs" to season.startsAtMs.coerceAtLeast(0L),
                "endsAtMs" to season.endsAtMs.coerceAtLeast(0L),
                "updatedBy" to actorEmail.take(128),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!exists) map["createdAt"] = FieldValue.serverTimestamp()
            ref.set(map, com.google.firebase.firestore.SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun saveMission(mission: MissionDefinition, actorEmail: String): Result<Unit> {
        val docId = EconomyDocKeys.safeId(mission.missionId.ifBlank { "mission_${UUID.randomUUID().toString().take(8)}" }, 64)
        val ref = db.collection(EconomyDocKeys.MISSIONS).document(docId)
        return try {
            val exists = ref.get().await().exists()
            val map = mutableMapOf<String, Any>(
                "missionId" to docId,
                "title" to mission.title.trim().ifBlank { "Misión comunitaria" }.take(80),
                "description" to mission.description.trim().take(220),
                "period" to mission.period.name,
                "triggerType" to mission.triggerType.name,
                "targetCount" to mission.targetCount.toLong().coerceIn(1L, 1_000L),
                "rewardPoints" to mission.rewardPoints.toLong().coerceIn(0L, 5_000L),
                "seasonPointsReward" to mission.seasonPointsReward.toLong().coerceIn(0L, 5_000L),
                "badgeRewardLabel" to mission.badgeRewardLabel.trim().take(30),
                "active" to mission.active,
                "seasonId" to mission.seasonId.ifBlank { EconomyWalletExt.DEFAULT_SEASON_ID },
                "minRankRequired" to mission.minRankRequired.name,
                "createdBy" to actorEmail.take(128),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!exists) map["createdAt"] = FieldValue.serverTimestamp()
            ref.set(map, com.google.firebase.firestore.SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun deleteMission(missionId: String): Result<Unit> = try {
        db.collection(EconomyDocKeys.MISSIONS).document(missionId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun savePoll(poll: CommunityPoll, actorEmail: String): Result<Unit> {
        val docId = EconomyDocKeys.safeId(poll.pollId.ifBlank { "poll_${UUID.randomUUID().toString().take(8)}" }, 64)
        val ref = db.collection(EconomyDocKeys.POLLS).document(docId)
        return try {
            val exists = ref.get().await().exists()
            val optionsMaps = poll.options.mapIndexed { idx, opt ->
                mapOf<String, Any>(
                    "optionId" to opt.optionId.ifBlank { "opt_$idx" },
                    "label" to opt.label.trim().take(60),
                    "description" to opt.description.trim().take(120),
                    "votesCount" to opt.votesCount.toLong().coerceAtLeast(0L),
                )
            }
            val map = mutableMapOf<String, Any>(
                "pollId" to docId,
                "title" to poll.title.trim().ifBlank { "Votación comunitaria" }.take(100),
                "description" to poll.description.trim().take(240),
                "category" to poll.category.name,
                "costPerVote" to poll.costPerVote.toLong().coerceIn(0L, 5_000L),
                "maxVotesPerUser" to poll.maxVotesPerUser.toLong().coerceIn(1L, 20L),
                "totalVotes" to poll.totalVotes.toLong().coerceAtLeast(0L),
                "options" to optionsMaps,
                "active" to poll.active,
                "startsAtMs" to poll.startsAtMs.coerceAtLeast(0L),
                "endsAtMs" to poll.endsAtMs.coerceAtLeast(0L),
                "createdBy" to actorEmail.take(128),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!exists) map["createdAt"] = FieldValue.serverTimestamp()
            ref.set(map, com.google.firebase.firestore.SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun deletePoll(pollId: String): Result<Unit> = try {
        db.collection(EconomyDocKeys.POLLS).document(pollId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveEvent(event: ExclusiveEvent, actorEmail: String): Result<Unit> {
        val docId = EconomyDocKeys.safeId(event.eventId.ifBlank { "evt_${UUID.randomUUID().toString().take(8)}" }, 64)
        val ref = db.collection(EconomyDocKeys.EVENTS).document(docId)
        return try {
            val exists = ref.get().await().exists()
            val map = mutableMapOf<String, Any>(
                "eventId" to docId,
                "title" to event.title.trim().ifBlank { "Evento comunitario" }.take(100),
                "description" to event.description.trim().take(240),
                "type" to event.type.name,
                "entryCostPoints" to event.entryCostPoints.toLong().coerceIn(0L, 50_000L),
                "rewardPointsHint" to event.rewardPointsHint.toLong().coerceIn(0L, 50_000L),
                "rewardBadgeLabel" to event.rewardBadgeLabel.trim().take(40),
                "maxParticipants" to event.maxParticipants.toLong().coerceAtLeast(0L),
                "participantsCount" to event.participantsCount.toLong().coerceAtLeast(0L),
                "accentColorHex" to normalizeHexColor(event.accentColorHex, "#38BDF8"),
                "minRankRequired" to event.minRankRequired.name,
                "active" to event.active,
                "startsAtMs" to event.startsAtMs.coerceAtLeast(0L),
                "endsAtMs" to event.endsAtMs.coerceAtLeast(0L),
                "createdBy" to actorEmail.take(128),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!exists) map["createdAt"] = FieldValue.serverTimestamp()
            ref.set(map, com.google.firebase.firestore.SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun deleteEvent(eventId: String): Result<Unit> = try {
        db.collection(EconomyDocKeys.EVENTS).document(eventId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveAuction(auction: AuctionListing, actorEmail: String): Result<Unit> {
        val docId = EconomyDocKeys.safeId(auction.auctionId.ifBlank { "auc_${UUID.randomUUID().toString().take(8)}" }, 64)
        val ref = db.collection(EconomyDocKeys.AUCTIONS).document(docId)
        return try {
            val exists = ref.get().await().exists()
            val map = mutableMapOf<String, Any>(
                "auctionId" to docId,
                "title" to auction.title.trim().ifBlank { "Subasta especial" }.take(80),
                "description" to auction.description.trim().take(240),
                "itemCategory" to auction.itemCategory.take(30),
                "itemRewardId" to auction.itemRewardId.take(80),
                "rarityLabel" to auction.rarityLabel.take(30),
                "accentColorHex" to normalizeHexColor(auction.accentColorHex, "#A78BFA"),
                "startingBid" to auction.startingBid.toLong().coerceIn(1L, 500_000L),
                "currentBid" to auction.currentBid.toLong().coerceIn(0L, 500_000L),
                "minIncrement" to auction.minIncrement.toLong().coerceIn(1L, 50_000L),
                "highestBidderId" to auction.highestBidderId,
                "highestBidderName" to auction.highestBidderName,
                "bidsCount" to auction.bidsCount.toLong().coerceAtLeast(0L),
                "status" to auction.status.name,
                "startsAtMs" to auction.startsAtMs.coerceAtLeast(0L),
                "endsAtMs" to auction.endsAtMs.coerceAtLeast(0L),
                "sellerId" to auction.sellerId.ifBlank { "system" },
                "minRankRequired" to auction.minRankRequired.name,
                "createdBy" to actorEmail.take(128),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!exists) map["createdAt"] = FieldValue.serverTimestamp()
            ref.set(map, com.google.firebase.firestore.SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun setAuctionStatus(auction: AuctionListing, newStatus: AuctionStatus): Result<Unit> {
        val aRef = db.collection(EconomyDocKeys.AUCTIONS).document(auction.auctionId)
        val nowMs = System.currentTimeMillis()
        return try {
            db.runTransaction { tx ->
                val aSnap = tx.get(aRef)
                if (!aSnap.exists()) throw IllegalStateException("Subasta no encontrada.")
                val live = aSnap.toObject(AuctionListingDoc::class.java)?.toDomain() ?: auction
                val shouldRefund = newStatus == AuctionStatus.CANCELLED &&
                    live.bidsCount > 0 &&
                    live.highestBidderId.isNotBlank() &&
                    live.status != AuctionStatus.CANCELLED

                val wRef = if (shouldRefund) {
                    db.collection(EconomyDocKeys.USERS)
                        .document(live.highestBidderId)
                        .collection(EconomyDocKeys.WALLET_EXT)
                        .document(EconomyWalletExt.DOC_ID)
                } else {
                    null
                }
                val wSnap = wRef?.let { tx.get(it) }

                tx.update(
                    aRef,
                    mapOf(
                        "status" to newStatus.name,
                        "updatedAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                if (shouldRefund && wRef != null && wSnap != null) {
                    val wallet = wSnap.toObject(EconomyWalletExtDoc::class.java)?.toDomain()
                        ?: EconomyWalletExt(userId = live.highestBidderId)
                    if (wSnap.exists()) {
                        tx.update(
                            wRef,
                            mapOf(
                                "auctionRefundPoints" to (wallet.auctionRefundPoints + live.currentBid).toLong(),
                                "updatedAtMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    } else {
                        tx.set(
                            wRef,
                            EconomyWalletExtDoc.toFullMap(
                                wallet.copy(auctionRefundPoints = live.currentBid, updatedAtMs = nowMs),
                                includeCreatedAt = true,
                            ),
                        )
                    }
                    val ledId = EconomyDocKeys.safeId("led_acxl_${UUID.randomUUID().toString().take(12)}")
                    val refundedWallet = wallet.copy(auctionRefundPoints = wallet.auctionRefundPoints + live.currentBid)
                    tx.set(
                        db.collection(EconomyDocKeys.USERS)
                            .document(live.highestBidderId)
                            .collection(EconomyDocKeys.LEDGER)
                            .document(ledId),
                        EconomyLedgerDoc.toCreateMap(
                            EconomyLedgerEntry(
                                entryId = ledId,
                                userId = live.highestBidderId,
                                type = EconomyLedgerType.AUCTION_REFUND,
                                amountDelta = live.currentBid,
                                balanceAfter = refundedWallet.netAvailableDelta.coerceAtLeast(0),
                                lifetimeAfter = refundedWallet.netLifetimeDelta.coerceAtLeast(0),
                                referenceId = live.auctionId,
                                note = "Reembolso por subasta cancelada: ${live.title}".take(180),
                                seasonId = wallet.seasonId,
                                createdAtMs = nowMs,
                            ),
                        ),
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun deleteClubAsAdmin(clubId: String): Result<Unit> = try {
        db.collection(EconomyDocKeys.CLUBS).document(clubId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
