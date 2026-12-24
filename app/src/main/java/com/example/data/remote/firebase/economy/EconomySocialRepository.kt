package com.example.data.remote.firebase.economy

import com.example.data.remote.firebase.FirestoreErrorHandler
import com.example.domain.model.economy.AuctionBidRecord
import com.example.domain.model.economy.AuctionBidValidationResult
import com.example.domain.model.economy.AuctionBidValidator
import com.example.domain.model.economy.AuctionListing
import com.example.domain.model.economy.ClubMembership
import com.example.domain.model.economy.ClubRole
import com.example.domain.model.economy.CommunityClub
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EconomyLedgerEntry
import com.example.domain.model.economy.EconomyLedgerType
import com.example.domain.model.economy.EconomyWalletExt
import com.example.domain.model.economy.GiftAntiFraudValidator
import com.example.domain.model.economy.GiftBadgeType
import com.example.domain.model.economy.GiftDailyLimitState
import com.example.domain.model.economy.GiftLimitPolicy
import com.example.domain.model.economy.GiftValidationResult
import com.example.domain.model.economy.PointGiftRecord
import com.example.domain.model.economy.StarterEconomyCatalog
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
 * Handles social economy features: P2P gifts with anti-fraud caps & spike alerts,
 * community clubs, and auctions with atomic escrow & displaced bidder refunds.
 */
class EconomySocialRepository(
    private val db: FirebaseFirestore,
) {
    private fun walletExtRef(userId: String) =
        db.collection(EconomyDocKeys.USERS)
            .document(userId)
            .collection(EconomyDocKeys.WALLET_EXT)
            .document(EconomyWalletExt.DOC_ID)

    private fun limitRef(userId: String, dayKey: String) =
        db.collection(EconomyDocKeys.USERS)
            .document(userId)
            .collection(EconomyDocKeys.GIFT_LIMITS)
            .document(dayKey)

    private fun ledgerRef(userId: String, entryId: String) =
        db.collection(EconomyDocKeys.USERS)
            .document(userId)
            .collection(EconomyDocKeys.LEDGER)
            .document(entryId)

    fun observeReceivedGifts(userId: String, limit: Long = 30L): Flow<List<PointGiftRecord>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection(EconomyDocKeys.GIFTS)
            .whereEqualTo("receiverId", userId)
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

    fun observeSentGifts(userId: String, limit: Long = 30L): Flow<List<PointGiftRecord>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection(EconomyDocKeys.GIFTS)
            .whereEqualTo("senderId", userId)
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

    fun observeDailyLimit(userId: String): Flow<GiftDailyLimitState?> = callbackFlow {
        if (userId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val dayKey = EconomyDocKeys.todayKeyUtc()
        val listener = limitRef(userId, dayKey).addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(null)
                return@addSnapshotListener
            }
            trySend(
                snap?.toObject(GiftDailyLimitDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain(),
            )
        }
        awaitClose { listener.remove() }
    }

    suspend fun sendGift(
        senderId: String,
        senderName: String,
        senderHandle: String,
        receiverId: String,
        receiverName: String,
        receiverHandle: String,
        amountPoints: Int,
        badgeType: GiftBadgeType,
        message: String,
        senderAvailableBalance: Int,
        senderIsSanctioned: Boolean,
        policy: GiftLimitPolicy,
        seasonId: String,
        currentLifetimePoints: Int = 0,
        expectedWalletExtNetDelta: Int = Int.MIN_VALUE,
        feeBurned: Int = 0,
    ): Result<Boolean> {
        if (senderId.isBlank() || receiverId.isBlank()) {
            return Result.failure(IllegalArgumentException("Selecciona un destinatario válido."))
        }
        if (senderId == receiverId) {
            return Result.failure(IllegalArgumentException("No puedes enviarte regalos ni puntos a tu propia cuenta."))
        }
        if (amountPoints <= 0) {
            return Result.failure(IllegalArgumentException("La cantidad debe ser mayor que cero."))
        }
        val safeFee = feeBurned.coerceIn(0, (amountPoints - 1).coerceAtLeast(0))
        val netAmount = (amountPoints - safeFee).coerceAtLeast(1)
        val nowMs = System.currentTimeMillis()
        val dayKey = EconomyDocKeys.todayKeyUtc(nowMs)
        val giftId = EconomyDocKeys.safeId("gift_${UUID.randomUUID().toString().take(14)}")
        val giftRef = db.collection(EconomyDocKeys.GIFTS).document(giftId)
        val sWalletRef = walletExtRef(senderId)
        val rWalletRef = walletExtRef(receiverId)
        val sLimitRef = limitRef(senderId, dayKey)
        val rLimitRef = limitRef(receiverId, dayKey)
        val sLedId = EconomyDocKeys.safeId("led_gs_${UUID.randomUUID().toString().take(12)}")
        val sFeeLedId = EconomyDocKeys.safeId("led_gf_${UUID.randomUUID().toString().take(12)}")
        val rLedId = EconomyDocKeys.safeId("led_gr_${UUID.randomUUID().toString().take(12)}")

        return try {
            val wasFlagged = db.runTransaction { tx ->
                val sLimitSnap = tx.get(sLimitRef)
                val rLimitSnap = tx.get(rLimitRef)
                val sWalletSnap = tx.get(sWalletRef)
                val rWalletSnap = tx.get(rWalletRef)
                val sLimit = sLimitSnap.toObject(GiftDailyLimitDoc::class.java)?.toDomain()
                val rLimit = rLimitSnap.toObject(GiftDailyLimitDoc::class.java)?.toDomain()
                val sWallet = sWalletSnap.toObject(EconomyWalletExtDoc::class.java)?.toDomain()
                    ?: EconomyWalletExt(userId = senderId, seasonId = seasonId)
                val rWallet = rWalletSnap.toObject(EconomyWalletExtDoc::class.java)?.toDomain()
                    ?: EconomyWalletExt(userId = receiverId, seasonId = seasonId)
                val liveSenderBalance = if (expectedWalletExtNetDelta != Int.MIN_VALUE) {
                    (senderAvailableBalance + (sWallet.netAvailableDelta - expectedWalletExtNetDelta)).coerceAtLeast(0)
                } else {
                    senderAvailableBalance
                }

                val allowedCheck = when (val check = GiftAntiFraudValidator.validate(
                    senderId = senderId,
                    receiverId = receiverId,
                    amountPoints = amountPoints,
                    senderAvailableBalance = liveSenderBalance,
                    senderIsSanctioned = senderIsSanctioned,
                    senderLimitState = sLimit,
                    receiverLimitState = rLimit,
                    policy = policy,
                    nowMs = nowMs,
                    dayKey = dayKey,
                )) {
                    is GiftValidationResult.Rejected -> throw IllegalStateException(check.message)
                    is GiftValidationResult.Allowed -> check
                }

                tx.set(
                    giftRef,
                    mapOf(
                        "giftId" to giftId,
                        "senderId" to senderId,
                        "senderName" to senderName.trim().take(40).ifBlank { "Explorador" },
                        "senderHandle" to senderHandle.trim().take(24),
                        "receiverId" to receiverId,
                        "receiverName" to receiverName.trim().take(40).ifBlank { "Explorador" },
                        "receiverHandle" to receiverHandle.trim().take(24),
                        "amountPoints" to amountPoints.toLong(),
                        "feeBurned" to safeFee.toLong(),
                        "netAmountPoints" to netAmount.toLong(),
                        "badgeType" to badgeType.name,
                        "message" to message.trim().take(160).ifBlank { badgeType.defaultNote },
                        "dayKey" to dayKey,
                        "flaggedAnomaly" to allowedCheck.flagAnomaly,
                        "anomalyReason" to allowedCheck.anomalyReason.take(200),
                        "createdAtMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                val nextSender = sWallet.copy(
                    userId = senderId,
                    giftsSentPoints = sWallet.giftsSentPoints + netAmount,
                    extraSpentPoints = sWallet.extraSpentPoints + safeFee,
                    seasonPoints = sWallet.seasonPoints + (netAmount / 5).coerceAtLeast(5),
                    updatedAtMs = nowMs,
                )
                tx.set(sWalletRef, EconomyWalletExtDoc.toFullMap(nextSender, includeCreatedAt = !sWalletSnap.exists()))

                val nextReceiverNetTotal = rWallet.giftsReceivedPoints + netAmount
                if (rWalletSnap.exists()) {
                    tx.update(
                        rWalletRef,
                        mapOf(
                            "giftsReceivedPoints" to nextReceiverNetTotal.toLong(),
                            "receivedGiftsCount" to (rWallet.receivedGiftsCount + 1).toLong(),
                            "lastGiftId" to giftId,
                            "updatedAtMs" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                } else {
                    val nextReceiver = rWallet.copy(
                        userId = receiverId,
                        giftsReceivedPoints = netAmount,
                        receivedGiftsCount = 1,
                        updatedAtMs = nowMs,
                    )
                    tx.set(
                        rWalletRef,
                        EconomyWalletExtDoc.toFullMap(nextReceiver, includeCreatedAt = true).plus(
                            mapOf("lastGiftId" to giftId),
                        ),
                    )
                }

                val sLimitMap = mutableMapOf<String, Any>(
                    "userId" to senderId,
                    "dayKey" to dayKey,
                    "sentPointsToday" to ((sLimit?.sentPointsToday ?: 0) + amountPoints).toLong(),
                    "sentCountToday" to ((sLimit?.sentCountToday ?: 0) + 1).toLong(),
                    "receivedPointsToday" to (sLimit?.receivedPointsToday ?: 0).toLong(),
                    "lastSentAtMs" to nowMs,
                    "updatedAtMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!sLimitSnap.exists()) sLimitMap["createdAt"] = FieldValue.serverTimestamp()
                tx.set(sLimitRef, sLimitMap, com.google.firebase.firestore.SetOptions.merge())

                if (rLimitSnap.exists()) {
                    tx.update(
                        rLimitRef,
                        mapOf(
                            "receivedPointsToday" to ((rLimit?.receivedPointsToday ?: 0) + netAmount).toLong(),
                            "lastGiftId" to giftId,
                            "updatedAtMs" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                } else {
                    tx.set(
                        rLimitRef,
                        mapOf(
                            "userId" to receiverId,
                            "dayKey" to dayKey,
                            "sentPointsToday" to 0L,
                            "sentCountToday" to 0L,
                            "receivedPointsToday" to netAmount.toLong(),
                            "lastGiftId" to giftId,
                            "lastSentAtMs" to 0L,
                            "updatedAtMs" to nowMs,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }

                val senderAfterNet = (liveSenderBalance - netAmount).coerceAtLeast(0)
                val senderAfterAll = (liveSenderBalance - amountPoints).coerceAtLeast(0)
                tx.set(
                    ledgerRef(senderId, sLedId),
                    EconomyLedgerDoc.toCreateMap(
                        EconomyLedgerEntry(
                            entryId = sLedId,
                            userId = senderId,
                            type = EconomyLedgerType.GIFT_SENT,
                            amountDelta = -netAmount,
                            balanceAfter = senderAfterNet,
                            lifetimeAfter = currentLifetimePoints.coerceAtLeast(0),
                            referenceId = giftId,
                            note = "${badgeType.label} para $receiverName (neto $netAmount pts)".take(180),
                            seasonId = seasonId,
                            createdAtMs = nowMs,
                        ),
                    ),
                )
                if (safeFee > 0) {
                    tx.set(
                        ledgerRef(senderId, sFeeLedId),
                        EconomyLedgerDoc.toCreateMap(
                            EconomyLedgerEntry(
                                entryId = sFeeLedId,
                                userId = senderId,
                                type = EconomyLedgerType.TRANSFER_FEE,
                                amountDelta = -safeFee,
                                balanceAfter = senderAfterAll,
                                lifetimeAfter = currentLifetimePoints.coerceAtLeast(0),
                                referenceId = giftId,
                                note = "Comisión quemada de regalo a $receiverName".take(180),
                                seasonId = seasonId,
                                createdAtMs = nowMs,
                            ),
                        ),
                    )
                }
                val receiverProjected = rWallet.copy(giftsReceivedPoints = nextReceiverNetTotal)
                tx.set(
                    ledgerRef(receiverId, rLedId),
                    EconomyLedgerDoc.toCreateMap(
                        EconomyLedgerEntry(
                            entryId = rLedId,
                            userId = receiverId,
                            type = EconomyLedgerType.GIFT_RECEIVED,
                            amountDelta = netAmount,
                            balanceAfter = receiverProjected.netAvailableDelta.coerceAtLeast(0),
                            lifetimeAfter = receiverProjected.netLifetimeDelta.coerceAtLeast(0),
                            referenceId = giftId,
                            note = "${badgeType.label} de $senderName".take(180),
                            seasonId = seasonId,
                            createdAtMs = nowMs,
                        ),
                    ),
                )
                allowedCheck.flagAnomaly
            }.await()

            Result.success(wasFlagged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    fun observeClubs(): Flow<List<CommunityClub>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.CLUBS)
            .limit(50)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(StarterEconomyCatalog.starterClubs)
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(CommunityClubDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows.ifEmpty { StarterEconomyCatalog.starterClubs })
            }
        awaitClose { listener.remove() }
    }

    fun observeUserMemberships(userId: String): Flow<Map<String, ClubMembership>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }
        val listener = db.collection(EconomyDocKeys.CLUB_MEMBERSHIPS)
            .whereEqualTo("userId", userId)
            .limit(30)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(ClubMembershipDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }.associateBy { it.clubId }
                trySend(map)
            }
        awaitClose { listener.remove() }
    }

    suspend fun createClub(
        ownerId: String,
        ownerName: String,
        name: String,
        description: String,
        badgeLabel: String,
        accentColorHex: String,
        createCost: Int,
        availableBalance: Int,
        seasonId: String,
        currentLifetimePoints: Int = 0,
        expectedWalletExtNetDelta: Int = Int.MIN_VALUE,
    ): Result<String> {
        if (ownerId.isBlank()) return Result.failure(IllegalArgumentException("Inicia sesión para crear un club."))
        val cleanName = name.trim()
        if (cleanName.length < 3) return Result.failure(IllegalArgumentException("El nombre debe tener al menos 3 caracteres."))
        val safeCost = createCost.coerceAtLeast(0)
        if (safeCost > availableBalance) {
            return Result.failure(IllegalStateException("Necesitas $safeCost pts para fundar un club."))
        }
        val clubId = EconomyDocKeys.safeId("club_${UUID.randomUUID().toString().take(12)}")
        val membershipId = ClubMembership.docId(clubId, ownerId)
        val nowMs = System.currentTimeMillis()
        val clubRef = db.collection(EconomyDocKeys.CLUBS).document(clubId)
        val memRef = db.collection(EconomyDocKeys.CLUB_MEMBERSHIPS).document(membershipId)
        val wRef = walletExtRef(ownerId)
        val ledId = EconomyDocKeys.safeId("led_club_${UUID.randomUUID().toString().take(12)}")

        return try {
            db.runTransaction { tx ->
                val wSnap = tx.get(wRef)
                val wallet = wSnap.toObject(EconomyWalletExtDoc::class.java)?.toDomain()
                    ?: EconomyWalletExt(userId = ownerId, seasonId = seasonId)
                val liveAvailable = if (expectedWalletExtNetDelta != Int.MIN_VALUE) {
                    (availableBalance + (wallet.netAvailableDelta - expectedWalletExtNetDelta)).coerceAtLeast(0)
                } else {
                    availableBalance
                }
                if (safeCost > liveAvailable) {
                    throw IllegalStateException("Saldo insuficiente ($liveAvailable pts disponibles).")
                }
                val cleanBadge = badgeLabel.trim().uppercase().take(4).ifBlank { cleanName.take(2).uppercase() }

                tx.set(
                    clubRef,
                    mapOf(
                        "clubId" to clubId,
                        "name" to cleanName.take(50),
                        "description" to description.trim().take(220),
                        "badgeLabel" to cleanBadge,
                        "accentColorHex" to normalizeHexColor(accentColorHex, "#38BDF8"),
                        "ownerId" to ownerId,
                        "ownerName" to ownerName.trim().take(40).ifBlank { "Explorador" },
                        "membersCount" to 1L,
                        "maxMembers" to 25L,
                        "creationCostPaid" to safeCost.toLong(),
                        "active" to true,
                        "internalEventNote" to "",
                        "updatedAtMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    memRef,
                    mapOf(
                        "membershipId" to membershipId,
                        "clubId" to clubId,
                        "clubName" to cleanName.take(50),
                        "clubBadge" to cleanBadge,
                        "userId" to ownerId,
                        "userName" to ownerName.trim().take(40).ifBlank { "Explorador" },
                        "role" to ClubRole.OWNER.name,
                        "joinedAtMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                val nextWallet = wallet.copy(
                    userId = ownerId,
                    extraSpentPoints = wallet.extraSpentPoints + safeCost,
                    activeClubId = clubId,
                    activeClubName = cleanName.take(50),
                    activeClubBadge = cleanBadge,
                    updatedAtMs = nowMs,
                )
                tx.set(wRef, EconomyWalletExtDoc.toFullMap(nextWallet, includeCreatedAt = !wSnap.exists()))
                if (safeCost > 0) {
                    tx.set(
                        ledgerRef(ownerId, ledId),
                        EconomyLedgerDoc.toCreateMap(
                            EconomyLedgerEntry(
                                entryId = ledId,
                                userId = ownerId,
                                type = EconomyLedgerType.CLUB_CREATE,
                                amountDelta = -safeCost,
                                balanceAfter = (liveAvailable - safeCost).coerceAtLeast(0),
                                lifetimeAfter = currentLifetimePoints.coerceAtLeast(0),
                                referenceId = clubId,
                                note = "Creación: $cleanName".take(180),
                                seasonId = seasonId,
                                createdAtMs = nowMs,
                            ),
                        ),
                    )
                }
            }.await()
            Result.success(clubId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun joinClub(userId: String, userName: String, club: CommunityClub): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Inicia sesión para unirte."))
        val membershipId = ClubMembership.docId(club.clubId, userId)
        val memRef = db.collection(EconomyDocKeys.CLUB_MEMBERSHIPS).document(membershipId)
        val clubRef = db.collection(EconomyDocKeys.CLUBS).document(club.clubId)
        val wRef = walletExtRef(userId)
        val nowMs = System.currentTimeMillis()
        return try {
            db.runTransaction { tx ->
                if (tx.get(memRef).exists()) throw IllegalStateException("Ya formas parte de este club.")
                val cSnap = tx.get(clubRef)
                if (!cSnap.exists()) {
                    throw IllegalStateException("Este club es de vista previa y aún no está publicado en el servidor.")
                }
                val isActive = cSnap.getBoolean("active") ?: true
                if (!isActive) throw IllegalStateException("Este club no está activo.")
                val wSnap = tx.get(wRef)
                val count = cSnap.getLong("membersCount")?.toInt() ?: club.membersCount
                val max = cSnap.getLong("maxMembers")?.toInt() ?: club.maxMembers
                if (count >= max) throw IllegalStateException("Este club alcanzó su capacidad máxima.")
                tx.update(
                    clubRef,
                    mapOf(
                        "membersCount" to (count + 1).toLong(),
                        "updatedAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    memRef,
                    mapOf(
                        "membershipId" to membershipId,
                        "clubId" to club.clubId,
                        "clubName" to club.name.take(50),
                        "clubBadge" to club.badgeLabel.take(16),
                        "userId" to userId,
                        "userName" to userName.trim().take(40).ifBlank { "Explorador" },
                        "role" to ClubRole.MEMBER.name,
                        "joinedAtMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                val wallet = wSnap.toObject(EconomyWalletExtDoc::class.java)?.toDomain()
                    ?: EconomyWalletExt(userId = userId)
                tx.set(
                    wRef,
                    EconomyWalletExtDoc.toFullMap(
                        wallet.copy(
                            activeClubId = club.clubId,
                            activeClubName = club.name.take(50),
                            activeClubBadge = club.badgeLabel.take(16),
                            updatedAtMs = nowMs,
                        ),
                        includeCreatedAt = !wSnap.exists(),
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

    suspend fun leaveClub(userId: String, club: CommunityClub): Result<Unit> {
        val membershipId = ClubMembership.docId(club.clubId, userId)
        val memRef = db.collection(EconomyDocKeys.CLUB_MEMBERSHIPS).document(membershipId)
        val clubRef = db.collection(EconomyDocKeys.CLUBS).document(club.clubId)
        val wRef = walletExtRef(userId)
        val nowMs = System.currentTimeMillis()
        return try {
            db.runTransaction { tx ->
                if (!tx.get(memRef).exists()) return@runTransaction
                val cSnap = tx.get(clubRef)
                val wSnap = tx.get(wRef)
                if (cSnap.exists()) {
                    val count = cSnap.getLong("membersCount")?.toInt() ?: 1
                    if (count > 1) {
                        tx.update(
                            clubRef,
                            mapOf(
                                "membersCount" to (count - 1).toLong(),
                                "updatedAtMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                }
                if (wSnap.exists() && wSnap.getString("activeClubId") == club.clubId) {
                    tx.update(
                        wRef,
                        mapOf(
                            "activeClubId" to "",
                            "activeClubName" to "",
                            "activeClubBadge" to "",
                            "updatedAtMs" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                tx.delete(memRef)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun expandClubSlots(
        ownerId: String,
        club: CommunityClub,
        cost: Int,
        addedSlots: Int = 15,
        availableBalance: Int,
        seasonId: String,
        currentLifetimePoints: Int = 0,
        expectedWalletExtNetDelta: Int = Int.MIN_VALUE,
    ): Result<Unit> {
        if (cost > availableBalance) {
            return Result.failure(IllegalStateException("Saldo insuficiente ($availableBalance pts disponibles)."))
        }
        val clubRef = db.collection(EconomyDocKeys.CLUBS).document(club.clubId)
        val wRef = walletExtRef(ownerId)
        val ledId = EconomyDocKeys.safeId("led_cexp_${UUID.randomUUID().toString().take(12)}")
        val nowMs = System.currentTimeMillis()
        return try {
            db.runTransaction { tx ->
                val cSnap = tx.get(clubRef)
                val wSnap = tx.get(wRef)
                if (!cSnap.exists()) throw IllegalStateException("Club no encontrado.")
                val wallet = wSnap.toObject(EconomyWalletExtDoc::class.java)?.toDomain()
                    ?: EconomyWalletExt(userId = ownerId, seasonId = seasonId)
                val liveAvailable = if (expectedWalletExtNetDelta != Int.MIN_VALUE) {
                    (availableBalance + (wallet.netAvailableDelta - expectedWalletExtNetDelta)).coerceAtLeast(0)
                } else {
                    availableBalance
                }
                if (cost > liveAvailable) {
                    throw IllegalStateException("Saldo insuficiente ($liveAvailable pts disponibles).")
                }
                val max = (cSnap.getLong("maxMembers")?.toInt() ?: club.maxMembers) + addedSlots
                tx.update(
                    clubRef,
                    mapOf(
                        "maxMembers" to max.coerceAtMost(500).toLong(),
                        "updatedAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    wRef,
                    EconomyWalletExtDoc.toFullMap(
                        wallet.copy(extraSpentPoints = wallet.extraSpentPoints + cost, updatedAtMs = nowMs),
                        includeCreatedAt = !wSnap.exists(),
                    ),
                )
                tx.set(
                    ledgerRef(ownerId, ledId),
                    EconomyLedgerDoc.toCreateMap(
                        EconomyLedgerEntry(
                            entryId = ledId,
                            userId = ownerId,
                            type = EconomyLedgerType.CLUB_EXPAND,
                            amountDelta = -cost,
                            balanceAfter = (liveAvailable - cost).coerceAtLeast(0),
                            lifetimeAfter = currentLifetimePoints.coerceAtLeast(0),
                            referenceId = club.clubId,
                            note = "Expansión +$addedSlots cupos: ${club.name}".take(180),
                            seasonId = seasonId,
                            createdAtMs = nowMs,
                        ),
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

    suspend fun updateClubDetails(
        ownerId: String,
        clubId: String,
        name: String,
        description: String,
        badgeLabel: String,
        accentColorHex: String,
        internalEventNote: String,
    ): Result<Unit> {
        if (ownerId.isBlank() || clubId.isBlank()) {
            return Result.failure(IllegalArgumentException("Datos de club inválidos."))
        }
        val cleanName = name.trim()
        if (cleanName.length < 3) {
            return Result.failure(IllegalArgumentException("El nombre debe tener al menos 3 caracteres."))
        }
        val clubRef = db.collection(EconomyDocKeys.CLUBS).document(clubId)
        val nowMs = System.currentTimeMillis()
        return try {
            db.runTransaction { tx ->
                val cSnap = tx.get(clubRef)
                if (!cSnap.exists()) throw IllegalStateException("Club no encontrado.")
                if (cSnap.getString("ownerId") != ownerId) {
                    throw IllegalStateException("Solo el fundador puede editar este club.")
                }
                val cleanBadge = badgeLabel.trim().uppercase().take(4).ifBlank { cleanName.take(2).uppercase() }
                tx.update(
                    clubRef,
                    mapOf(
                        "name" to cleanName.take(50),
                        "description" to description.trim().take(220),
                        "badgeLabel" to cleanBadge,
                        "accentColorHex" to normalizeHexColor(accentColorHex, "#38BDF8"),
                        "internalEventNote" to internalEventNote.trim().take(200),
                        "updatedAtMs" to nowMs,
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

    fun observeAuctions(): Flow<List<AuctionListing>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.AUCTIONS)
            .orderBy("updatedAtMs", Query.Direction.DESCENDING)
            .limit(40)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(AuctionListingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows)
            }
        awaitClose { listener.remove() }
    }

    fun observeBidsForAuction(auctionId: String): Flow<List<AuctionBidRecord>> = callbackFlow {
        if (auctionId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection(EconomyDocKeys.AUCTION_BIDS)
            .whereEqualTo("auctionId", auctionId)
            .limit(30)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(AuctionBidDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }.sortedByDescending { it.amount }
                trySend(rows)
            }
        awaitClose { listener.remove() }
    }

    suspend fun placeBid(
        auctionId: String,
        bidderId: String,
        bidderName: String,
        bidAmount: Int,
        availableBalance: Int,
        isSanctioned: Boolean,
        minIncrementPercent: Float,
        seasonId: String,
        currentLifetimePoints: Int = 0,
        expectedWalletExtNetDelta: Int = Int.MIN_VALUE,
        bidderRank: EconomicRank = EconomicRank.BRONCE,
    ): Result<Unit> {
        if (auctionId.isBlank() || bidderId.isBlank()) {
            return Result.failure(IllegalArgumentException("Subasta o cuenta inválida."))
        }
        val aRef = db.collection(EconomyDocKeys.AUCTIONS).document(auctionId)
        val bidId = EconomyDocKeys.safeId("bid_${UUID.randomUUID().toString().take(14)}")
        val bRef = db.collection(EconomyDocKeys.AUCTION_BIDS).document(bidId)
        val myWalletRef = walletExtRef(bidderId)
        val myLedId = EconomyDocKeys.safeId("led_abid_${UUID.randomUUID().toString().take(12)}")
        val nowMs = System.currentTimeMillis()

        return try {
            db.runTransaction { tx ->
                val aSnap = tx.get(aRef)
                if (!aSnap.exists()) throw IllegalStateException("La subasta no existe.")
                val listing = aSnap.toObject(AuctionListingDoc::class.java)?.toDomain()
                    ?: throw IllegalStateException("No se pudo leer la subasta.")

                val myWalletSnap = tx.get(myWalletRef)
                val myWallet = myWalletSnap.toObject(EconomyWalletExtDoc::class.java)?.toDomain()
                    ?: EconomyWalletExt(userId = bidderId, seasonId = seasonId)
                val liveBidderBalance = if (expectedWalletExtNetDelta != Int.MIN_VALUE) {
                    (availableBalance + (myWallet.netAvailableDelta - expectedWalletExtNetDelta)).coerceAtLeast(0)
                } else {
                    availableBalance
                }

                val valid = when (val check = AuctionBidValidator.validate(
                    listing = listing,
                    bidderId = bidderId,
                    bidAmount = bidAmount,
                    bidderAvailableBalance = liveBidderBalance,
                    isSanctioned = isSanctioned,
                    nowMs = nowMs,
                    minIncrementPercent = minIncrementPercent,
                    bidderRank = bidderRank,
                )) {
                    is AuctionBidValidationResult.Rejected -> throw IllegalStateException(check.message)
                    is AuctionBidValidationResult.Valid -> check
                }

                val prevSnap = if (valid.displacedBidderId.isNotBlank() && valid.refundAmount > 0) {
                    tx.get(walletExtRef(valid.displacedBidderId))
                } else {
                    null
                }

                tx.update(
                    aRef,
                    mapOf(
                        "currentBid" to valid.amount.toLong(),
                        "highestBidderId" to bidderId,
                        "highestBidderName" to bidderName.trim().take(40).ifBlank { "Explorador" },
                        "bidsCount" to (listing.bidsCount + 1).toLong(),
                        "updatedAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                tx.set(
                    bRef,
                    mapOf(
                        "bidId" to bidId,
                        "auctionId" to auctionId,
                        "bidderId" to bidderId,
                        "bidderName" to bidderName.trim().take(40).ifBlank { "Explorador" },
                        "amount" to valid.amount.toLong(),
                        "previousBidderId" to valid.displacedBidderId,
                        "previousBidRefunded" to valid.refundAmount.toLong(),
                        "createdAtMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                val nextMyWallet = myWallet.copy(
                    userId = bidderId,
                    auctionEscrowPoints = myWallet.auctionEscrowPoints + valid.amount,
                    tradeVolumePoints = myWallet.tradeVolumePoints + valid.amount,
                    updatedAtMs = nowMs,
                )
                tx.set(myWalletRef, EconomyWalletExtDoc.toFullMap(nextMyWallet, includeCreatedAt = !myWalletSnap.exists()))
                tx.set(
                    ledgerRef(bidderId, myLedId),
                    EconomyLedgerDoc.toCreateMap(
                        EconomyLedgerEntry(
                            entryId = myLedId,
                            userId = bidderId,
                            type = EconomyLedgerType.AUCTION_BID,
                            amountDelta = -valid.amount,
                            balanceAfter = (liveBidderBalance - valid.amount).coerceAtLeast(0),
                            lifetimeAfter = currentLifetimePoints.coerceAtLeast(0),
                            referenceId = auctionId,
                            note = "Oferta en subasta: ${listing.title}".take(180),
                            seasonId = seasonId,
                            createdAtMs = nowMs,
                        ),
                    ),
                )

                if (valid.displacedBidderId.isNotBlank() && valid.refundAmount > 0 && prevSnap != null) {
                    val prevWalletRef = walletExtRef(valid.displacedBidderId)
                    val prevWallet = prevSnap.toObject(EconomyWalletExtDoc::class.java)?.toDomain()
                        ?: EconomyWalletExt(userId = valid.displacedBidderId)
                    if (prevSnap.exists()) {
                        tx.update(
                            prevWalletRef,
                            mapOf(
                                "auctionRefundPoints" to (prevWallet.auctionRefundPoints + valid.refundAmount).toLong(),
                                "lastAuctionId" to auctionId,
                                "updatedAtMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    } else {
                        tx.set(
                            prevWalletRef,
                            EconomyWalletExtDoc.toFullMap(
                                prevWallet.copy(auctionRefundPoints = valid.refundAmount, updatedAtMs = nowMs),
                                includeCreatedAt = true,
                            ).plus(mapOf("lastAuctionId" to auctionId)),
                        )
                    }
                    val refundLedId = EconomyDocKeys.safeId("led_aref_${UUID.randomUUID().toString().take(12)}")
                    val prevProjected = prevWallet.copy(auctionRefundPoints = prevWallet.auctionRefundPoints + valid.refundAmount)
                    tx.set(
                        ledgerRef(valid.displacedBidderId, refundLedId),
                        EconomyLedgerDoc.toCreateMap(
                            EconomyLedgerEntry(
                                entryId = refundLedId,
                                userId = valid.displacedBidderId,
                                type = EconomyLedgerType.AUCTION_REFUND,
                                amountDelta = valid.refundAmount,
                                balanceAfter = prevProjected.netAvailableDelta.coerceAtLeast(0),
                                lifetimeAfter = prevProjected.netLifetimeDelta.coerceAtLeast(0),
                                referenceId = auctionId,
                                note = "Reembolso oferta superada: ${listing.title}".take(180),
                                seasonId = seasonId,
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
}
