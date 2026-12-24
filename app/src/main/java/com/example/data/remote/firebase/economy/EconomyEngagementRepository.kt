package com.example.data.remote.firebase.economy

import com.example.data.remote.firebase.FirestoreErrorHandler
import com.example.domain.model.economy.CommunityPoll
import com.example.domain.model.economy.EconomicRank
import com.example.domain.model.economy.EconomyLedgerEntry
import com.example.domain.model.economy.EconomyLedgerType
import com.example.domain.model.economy.EconomySeason
import com.example.domain.model.economy.EconomyWalletExt
import com.example.domain.model.economy.EventEntryRecord
import com.example.domain.model.economy.ExclusiveEvent
import com.example.domain.model.economy.MissionClaimRecord
import com.example.domain.model.economy.MissionDefinition
import com.example.domain.model.economy.MissionEvaluator
import com.example.domain.model.economy.PollVoteRecord
import com.example.domain.model.economy.StarterEconomyCatalog
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Handles seasons, missions with idempotent claiming, capped community polls,
 * and exclusive event registrations.
 */
class EconomyEngagementRepository(
    private val db: FirebaseFirestore,
) {
    private fun walletExtRef(userId: String) =
        db.collection(EconomyDocKeys.USERS)
            .document(userId)
            .collection(EconomyDocKeys.WALLET_EXT)
            .document(EconomyWalletExt.DOC_ID)

    private fun ledgerRef(userId: String, entryId: String) =
        db.collection(EconomyDocKeys.USERS)
            .document(userId)
            .collection(EconomyDocKeys.LEDGER)
            .document(entryId)

    fun observeSeasons(): Flow<List<EconomySeason>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.SEASONS)
            .limit(30)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(listOf(StarterEconomyCatalog.starterSeason))
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(EconomySeasonDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows.ifEmpty { listOf(StarterEconomyCatalog.starterSeason) })
            }
        awaitClose { listener.remove() }
    }

    fun observeMissions(): Flow<List<MissionDefinition>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.MISSIONS)
            .limit(60)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(StarterEconomyCatalog.starterMissions)
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(MissionDefinitionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows.ifEmpty { StarterEconomyCatalog.starterMissions })
            }
        awaitClose { listener.remove() }
    }

    fun observeMissionClaims(userId: String): Flow<List<MissionClaimRecord>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection(EconomyDocKeys.USERS)
            .document(userId)
            .collection(EconomyDocKeys.MISSION_CLAIMS)
            .limit(150)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(MissionClaimDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows)
            }
        awaitClose { listener.remove() }
    }

    fun observePolls(): Flow<List<CommunityPoll>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.POLLS)
            .limit(30)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(StarterEconomyCatalog.starterPolls)
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(CommunityPollDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows.ifEmpty { StarterEconomyCatalog.starterPolls })
            }
        awaitClose { listener.remove() }
    }

    fun observeUserVotes(userId: String): Flow<Map<String, PollVoteRecord>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }
        val listener = db.collection(EconomyDocKeys.POLL_VOTES)
            .whereEqualTo("userId", userId)
            .limit(60)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(PollVoteDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }.associateBy { it.pollId }
                trySend(map)
            }
        awaitClose { listener.remove() }
    }

    fun observeEvents(): Flow<List<ExclusiveEvent>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.EVENTS)
            .limit(40)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(StarterEconomyCatalog.starterEvents)
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(ExclusiveEventDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows.ifEmpty { StarterEconomyCatalog.starterEvents })
            }
        awaitClose { listener.remove() }
    }

    fun observeUserEventEntries(userId: String): Flow<Map<String, EventEntryRecord>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }
        val listener = db.collection(EconomyDocKeys.EVENT_ENTRIES)
            .whereEqualTo("userId", userId)
            .limit(60)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(EventEntryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }.associateBy { it.eventId }
                trySend(map)
            }
        awaitClose { listener.remove() }
    }

    suspend fun claimMission(
        userId: String,
        mission: MissionDefinition,
        periodKey: String,
        currentAvailableBalance: Int,
        currentLifetimePoints: Int,
        userRank: EconomicRank = EconomicRank.BRONCE,
        effectiveRewardOverride: Int? = null,
        effectiveSeasonRewardOverride: Int? = null,
    ): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Inicia sesión para reclamar misiones."))
        if (mission.isPreview) {
            return Result.failure(IllegalStateException("Esta misión está en vista previa y aún no está publicada en el servidor."))
        }
        val claimId = MissionEvaluator.claimDocId(mission.missionId, periodKey)
        val missionRef = db.collection(EconomyDocKeys.MISSIONS).document(mission.missionId)
        val claimRef = db.collection(EconomyDocKeys.USERS)
            .document(userId)
            .collection(EconomyDocKeys.MISSION_CLAIMS)
            .document(claimId)
        val wRef = walletExtRef(userId)
        val entryId = EconomyDocKeys.safeId("led_mis_${UUID.randomUUID().toString().take(12)}")
        val lRef = ledgerRef(userId, entryId)
        val nowMs = System.currentTimeMillis()

        return try {
            db.runTransaction { tx ->
                if (tx.get(claimRef).exists()) {
                    throw IllegalStateException("Ya reclamaste esta misión en este período.")
                }
                val missionSnap = tx.get(missionRef)
                if (!missionSnap.exists()) {
                    throw IllegalStateException("Esta misión está en vista previa y aún no está publicada en el servidor.")
                }
                val liveMission = missionSnap
                    .toObject(MissionDefinitionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()
                    ?: throw IllegalStateException("No se pudo leer la misión.")
                if (!liveMission.active) {
                    throw IllegalStateException("Esta misión ya no está activa.")
                }
                if (userRank.ordinal < liveMission.minRankRequired.ordinal) {
                    throw IllegalStateException("Requiere rango ${liveMission.minRankRequired.displayName} o superior.")
                }
                val wSnap = tx.get(wRef)
                val current = wSnap
                    .toObject(EconomyWalletExtDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()
                    ?: EconomyWalletExt(userId = userId, seasonId = liveMission.seasonId)

                val reward = (effectiveRewardOverride ?: liveMission.rewardPoints).coerceIn(0, 10_000)
                val seasonReward = (effectiveSeasonRewardOverride ?: liveMission.seasonPointsReward).coerceIn(0, 10_000)
                val nextWallet = current.copy(
                    userId = userId,
                    extraEarnedPoints = current.extraEarnedPoints + reward,
                    lifetimeFromMissionsEvents = current.lifetimeFromMissionsEvents + reward,
                    seasonId = liveMission.seasonId.ifBlank { current.seasonId },
                    seasonPoints = current.seasonPoints + seasonReward,
                    updatedAtMs = nowMs,
                )
                tx.set(
                    claimRef,
                    mapOf(
                        "claimId" to claimId,
                        "userId" to userId,
                        "missionId" to liveMission.missionId,
                        "periodKey" to periodKey,
                        "rewardPoints" to reward.toLong(),
                        "seasonPointsReward" to seasonReward.toLong(),
                        "createdAtMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(wRef, EconomyWalletExtDoc.toFullMap(nextWallet, includeCreatedAt = !wSnap.exists()))
                tx.set(
                    lRef,
                    EconomyLedgerDoc.toCreateMap(
                        EconomyLedgerEntry(
                            entryId = entryId,
                            userId = userId,
                            type = EconomyLedgerType.MISSION_REWARD,
                            amountDelta = reward,
                            balanceAfter = (currentAvailableBalance + reward).coerceAtLeast(0),
                            lifetimeAfter = (currentLifetimePoints + reward).coerceAtLeast(0),
                            referenceId = liveMission.missionId,
                            note = "Misión: ${liveMission.title}".take(180),
                            seasonId = liveMission.seasonId,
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

    suspend fun votePoll(
        userId: String,
        poll: CommunityPoll,
        optionId: String,
        votesToAdd: Int = 1,
        availableBalance: Int,
        currentLifetimePoints: Int = 0,
        seasonId: String,
        expectedWalletExtNetDelta: Int = Int.MIN_VALUE,
    ): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Inicia sesión para votar."))
        val safeVotes = votesToAdd.coerceIn(1, poll.maxVotesPerUser.coerceAtLeast(1))
        val totalCost = safeVotes * poll.costPerVote.coerceAtLeast(0)
        if (totalCost > availableBalance) {
            return Result.failure(IllegalStateException("Saldo insuficiente ($availableBalance pts disponibles)."))
        }
        val nowMs = System.currentTimeMillis()
        if (!poll.isOpenAt(nowMs)) {
            return Result.failure(IllegalStateException("Esta votación está cerrada."))
        }
        val voteId = PollVoteRecord.docId(poll.pollId, userId)
        val pollRef = db.collection(EconomyDocKeys.POLLS).document(poll.pollId)
        val voteRef = db.collection(EconomyDocKeys.POLL_VOTES).document(voteId)
        val wRef = walletExtRef(userId)
        val entryId = EconomyDocKeys.safeId("led_vote_${UUID.randomUUID().toString().take(12)}")
        val lRef = ledgerRef(userId, entryId)

        return try {
            db.runTransaction { tx ->
                val pollSnap = tx.get(pollRef)
                if (!pollSnap.exists()) {
                    throw IllegalStateException("Esta votación es de vista previa y aún no está publicada en el servidor.")
                }
                val voteSnap = tx.get(voteRef)
                val wSnap = tx.get(wRef)

                val livePoll = pollSnap
                    .toObject(CommunityPollDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()
                    ?: throw IllegalStateException("No se pudo leer la votación.")
                if (!livePoll.isOpenAt(System.currentTimeMillis())) {
                    throw IllegalStateException("Esta votación ya cerró.")
                }
                if (livePoll.options.none { it.optionId == optionId }) {
                    throw IllegalStateException("Opción de voto inválida.")
                }
                val existingVotes = voteSnap.getLong("votesCast")?.toInt() ?: 0
                if (existingVotes + safeVotes > livePoll.maxVotesPerUser) {
                    val left = (livePoll.maxVotesPerUser - existingVotes).coerceAtLeast(0)
                    throw IllegalStateException("Límite alcanzado. Te quedan $left votos en esta encuesta.")
                }
                val liveCost = safeVotes * livePoll.costPerVote.coerceAtLeast(0)
                val currentWallet = wSnap
                    .toObject(EconomyWalletExtDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()
                    ?: EconomyWalletExt(userId = userId, seasonId = seasonId)
                val liveAvailable = if (expectedWalletExtNetDelta != Int.MIN_VALUE) {
                    (availableBalance + (currentWallet.netAvailableDelta - expectedWalletExtNetDelta)).coerceAtLeast(0)
                } else {
                    availableBalance
                }
                if (liveCost > liveAvailable) {
                    throw IllegalStateException("Saldo insuficiente ($liveAvailable pts disponibles).")
                }

                val updatedOptions = livePoll.options.map { opt ->
                    mapOf<String, Any>(
                        "optionId" to opt.optionId,
                        "label" to opt.label,
                        "description" to opt.description,
                        "votesCount" to (opt.votesCount + if (opt.optionId == optionId) safeVotes else 0).toLong(),
                    )
                }
                val txNowMs = System.currentTimeMillis()
                tx.update(
                    pollRef,
                    mapOf(
                        "options" to updatedOptions,
                        "totalVotes" to (livePoll.totalVotes + safeVotes).toLong(),
                        "updatedAtMs" to txNowMs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                val existingSpent = voteSnap.getLong("pointsSpent")?.toInt() ?: 0
                val voteMap = mutableMapOf<String, Any>(
                    "voteId" to voteId,
                    "pollId" to livePoll.pollId,
                    "userId" to userId,
                    "optionId" to optionId,
                    "votesCast" to (existingVotes + safeVotes).toLong(),
                    "pointsSpent" to (existingSpent + liveCost).toLong(),
                    "updatedAtMs" to txNowMs,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!voteSnap.exists()) {
                    voteMap["createdAt"] = FieldValue.serverTimestamp()
                }
                tx.set(voteRef, voteMap, com.google.firebase.firestore.SetOptions.merge())

                val nextWallet = currentWallet.copy(
                    userId = userId,
                    extraSpentPoints = currentWallet.extraSpentPoints + liveCost,
                    seasonPoints = currentWallet.seasonPoints + (safeVotes * 10),
                    updatedAtMs = txNowMs,
                )
                tx.set(wRef, EconomyWalletExtDoc.toFullMap(nextWallet, includeCreatedAt = !wSnap.exists()))
                if (liveCost > 0) {
                    tx.set(
                        lRef,
                        EconomyLedgerDoc.toCreateMap(
                            EconomyLedgerEntry(
                                entryId = entryId,
                                userId = userId,
                                type = EconomyLedgerType.POLL_VOTE,
                                amountDelta = -liveCost,
                                balanceAfter = (liveAvailable - liveCost).coerceAtLeast(0),
                                lifetimeAfter = currentLifetimePoints.coerceAtLeast(0),
                                referenceId = livePoll.pollId,
                                note = "Voto ($safeVotes): ${livePoll.title}".take(180),
                                seasonId = seasonId,
                                createdAtMs = txNowMs,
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

    suspend fun joinEvent(
        userId: String,
        userName: String,
        userRank: EconomicRank,
        event: ExclusiveEvent,
        predictionNote: String,
        availableBalance: Int,
        currentLifetimePoints: Int = 0,
        seasonId: String,
        expectedWalletExtNetDelta: Int = Int.MIN_VALUE,
    ): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Inicia sesión para inscribirte."))
        if (userRank.ordinal < event.minRankRequired.ordinal) {
            return Result.failure(IllegalStateException("Requiere rango ${event.minRankRequired.displayName} o superior."))
        }
        val cost = event.entryCostPoints.coerceAtLeast(0)
        if (cost > availableBalance) {
            return Result.failure(IllegalStateException("Saldo insuficiente ($availableBalance pts disponibles)."))
        }
        val entryId = EventEntryRecord.docId(event.eventId, userId)
        val entryRef = db.collection(EconomyDocKeys.EVENT_ENTRIES).document(entryId)
        val eventRef = db.collection(EconomyDocKeys.EVENTS).document(event.eventId)
        val wRef = walletExtRef(userId)
        val ledId = EconomyDocKeys.safeId("led_evt_${UUID.randomUUID().toString().take(12)}")
        val lRef = ledgerRef(userId, ledId)

        return try {
            db.runTransaction { tx ->
                if (tx.get(entryRef).exists()) {
                    throw IllegalStateException("Ya estás inscrito en este evento.")
                }
                val evtSnap = tx.get(eventRef)
                if (!evtSnap.exists()) {
                    throw IllegalStateException("Este evento es de vista previa y aún no está publicado en el servidor.")
                }
                val liveEvent = evtSnap
                    .toObject(ExclusiveEventDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()
                    ?: throw IllegalStateException("No se pudo leer el evento.")
                val txNowMs = System.currentTimeMillis()
                if (!liveEvent.isOpenAt(txNowMs)) {
                    throw IllegalStateException("Este evento no está disponible actualmente.")
                }
                if (userRank.ordinal < liveEvent.minRankRequired.ordinal) {
                    throw IllegalStateException("Requiere rango ${liveEvent.minRankRequired.displayName} o superior.")
                }
                val wSnap = tx.get(wRef)
                val liveCost = liveEvent.entryCostPoints.coerceAtLeast(0)
                val currentWallet = wSnap
                    .toObject(EconomyWalletExtDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()
                    ?: EconomyWalletExt(userId = userId, seasonId = seasonId)
                val liveAvailable = if (expectedWalletExtNetDelta != Int.MIN_VALUE) {
                    (availableBalance + (currentWallet.netAvailableDelta - expectedWalletExtNetDelta)).coerceAtLeast(0)
                } else {
                    availableBalance
                }
                if (liveCost > liveAvailable) {
                    throw IllegalStateException("Saldo insuficiente ($liveAvailable pts disponibles).")
                }
                if (liveEvent.maxParticipants > 0 && liveEvent.participantsCount >= liveEvent.maxParticipants) {
                    throw IllegalStateException("Este evento alcanzó su cupo máximo.")
                }
                tx.update(
                    eventRef,
                    mapOf(
                        "participantsCount" to (liveEvent.participantsCount + 1).toLong(),
                        "updatedAtMs" to txNowMs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    entryRef,
                    mapOf(
                        "entryId" to entryId,
                        "eventId" to liveEvent.eventId,
                        "userId" to userId,
                        "userName" to userName.trim().take(40).ifBlank { "Explorador" },
                        "entryCostPaid" to liveCost.toLong(),
                        "rewardClaimed" to false,
                        "predictionNote" to predictionNote.trim().take(200),
                        "createdAtMs" to txNowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                val nextWallet = currentWallet.copy(
                    userId = userId,
                    extraSpentPoints = currentWallet.extraSpentPoints + liveCost,
                    seasonPoints = currentWallet.seasonPoints + 40,
                    updatedAtMs = txNowMs,
                )
                tx.set(wRef, EconomyWalletExtDoc.toFullMap(nextWallet, includeCreatedAt = !wSnap.exists()))
                if (liveCost > 0) {
                    tx.set(
                        lRef,
                        EconomyLedgerDoc.toCreateMap(
                            EconomyLedgerEntry(
                                entryId = ledId,
                                userId = userId,
                                type = EconomyLedgerType.EVENT_ENTRY,
                                amountDelta = -liveCost,
                                balanceAfter = (liveAvailable - liveCost).coerceAtLeast(0),
                                lifetimeAfter = currentLifetimePoints.coerceAtLeast(0),
                                referenceId = liveEvent.eventId,
                                note = "Entrada: ${liveEvent.title}".take(180),
                                seasonId = seasonId,
                                createdAtMs = txNowMs,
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
