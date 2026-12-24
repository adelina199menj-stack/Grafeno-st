package com.example.data.remote.firebase.economy

import com.example.data.remote.firebase.FirestoreErrorHandler
import com.example.domain.model.economy.EconomyLeaderboardEntry
import com.example.domain.model.economy.EconomyLedgerEntry
import com.example.domain.model.economy.EconomyLedgerType
import com.example.domain.model.economy.EconomyWalletExt
import com.example.domain.model.economy.LeaderboardCategory
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Manages the immutable user economy ledger, extended wallet counters,
 * public leaderboard projections, and equipped identity flair.
 */
class EconomyLedgerRepository(
    private val db: FirebaseFirestore,
) {
    private fun walletExtRef(userId: String) =
        db.collection(EconomyDocKeys.USERS)
            .document(userId)
            .collection(EconomyDocKeys.WALLET_EXT)
            .document(EconomyWalletExt.DOC_ID)

    private fun ledgerCol(userId: String) =
        db.collection(EconomyDocKeys.USERS)
            .document(userId)
            .collection(EconomyDocKeys.LEDGER)

    private fun leaderboardRef(userId: String) =
        db.collection(EconomyDocKeys.LEADERBOARDS).document(userId)

    fun observeWalletExt(userId: String): Flow<EconomyWalletExt> = callbackFlow {
        if (userId.isBlank()) {
            trySend(EconomyWalletExt())
            close()
            return@callbackFlow
        }
        val listener = walletExtRef(userId).addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(EconomyWalletExt(userId = userId))
                return@addSnapshotListener
            }
            val model = snap
                ?.toObject(EconomyWalletExtDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDomain()
                ?: EconomyWalletExt(userId = userId)
            trySend(model)
        }
        awaitClose { listener.remove() }
    }

    fun observeLedger(userId: String, limit: Long = 60L): Flow<List<EconomyLedgerEntry>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = ledgerCol(userId)
            .orderBy("createdAtMs", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(1L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(EconomyLedgerDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows)
            }
        awaitClose { listener.remove() }
    }

    fun observeLeaderboard(
        category: LeaderboardCategory,
        limit: Long = 50L,
    ): Flow<List<EconomyLeaderboardEntry>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.LEADERBOARDS)
            .orderBy(category.orderField, Query.Direction.DESCENDING)
            .limit(limit.coerceIn(1L, 100L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(EconomyLeaderboardDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }
                trySend(rows)
            }
        awaitClose { listener.remove() }
    }

    fun observeUserLeaderboard(userId: String): Flow<EconomyLeaderboardEntry?> = callbackFlow {
        if (userId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = leaderboardRef(userId).addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(null)
                return@addSnapshotListener
            }
            val model = snap
                ?.toObject(EconomyLeaderboardDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDomain()
            trySend(model)
        }
        awaitClose { listener.remove() }
    }

    fun observeAllLeaderboardsMap(limit: Long = 100L): Flow<Map<String, EconomyLeaderboardEntry>> = callbackFlow {
        val listener = db.collection(EconomyDocKeys.LEADERBOARDS)
            .orderBy("lifetimeEarned", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(1L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(EconomyLeaderboardDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDomain()
                }.associateBy { it.userId }
                trySend(map)
            }
        awaitClose { listener.remove() }
    }

    suspend fun syncLeaderboardEntry(entry: EconomyLeaderboardEntry): Result<Unit> {
        if (entry.userId.isBlank() || entry.userId == "guest") {
            return Result.failure(IllegalArgumentException("Usuario inválido."))
        }
        return try {
            val ref = leaderboardRef(entry.userId)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                tx.set(
                    ref,
                    EconomyLeaderboardDoc.toMap(entry, includeCreatedAt = !snap.exists()),
                    com.google.firebase.firestore.SetOptions.merge(),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun recordLedgerEntry(
        userId: String,
        type: EconomyLedgerType,
        amountDelta: Int,
        balanceAfter: Int,
        lifetimeAfter: Int,
        referenceId: String = "",
        note: String = "",
        seasonId: String = EconomyWalletExt.DEFAULT_SEASON_ID,
    ): Result<Unit> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Usuario inválido."))
        return try {
            val entryId = EconomyDocKeys.safeId("led_${type.name.lowercase()}_${UUID.randomUUID().toString().take(12)}")
            val entry = EconomyLedgerEntry(
                entryId = entryId,
                userId = userId,
                type = type,
                amountDelta = amountDelta,
                balanceAfter = balanceAfter.coerceAtLeast(0),
                lifetimeAfter = lifetimeAfter.coerceAtLeast(0),
                referenceId = referenceId,
                note = note,
                seasonId = seasonId,
                createdAtMs = System.currentTimeMillis(),
            )
            ledgerCol(userId).document(entryId).set(EconomyLedgerDoc.toCreateMap(entry)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun updateEquippedFlair(
        userId: String,
        equippedTitle: String? = null,
        equippedNameColorHex: String? = null,
        equippedCardStyleId: String? = null,
    ): Result<EconomyWalletExt> {
        if (userId.isBlank()) return Result.failure(IllegalArgumentException("Inicia sesión para equipar cosméticos."))
        return try {
            val ref = walletExtRef(userId)
            val result = db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap
                    .toObject(EconomyWalletExtDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()
                    ?: EconomyWalletExt(userId = userId)
                val next = current.copy(
                    userId = userId,
                    equippedTitle = equippedTitle ?: current.equippedTitle,
                    equippedNameColorHex = equippedNameColorHex ?: current.equippedNameColorHex,
                    equippedCardStyleId = equippedCardStyleId ?: current.equippedCardStyleId,
                    updatedAtMs = System.currentTimeMillis(),
                )
                tx.set(ref, EconomyWalletExtDoc.toFullMap(next, includeCreatedAt = !snap.exists()))
                next
            }.await()
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }

    suspend fun recordStorePurchaseVolume(
        userId: String,
        itemId: String,
        itemTitle: String,
        pricePoints: Int,
        balanceAfter: Int,
        lifetimeAfter: Int,
        seasonId: String,
    ): Result<Unit> {
        if (userId.isBlank() || pricePoints <= 0) return Result.success(Unit)
        return try {
            val wRef = walletExtRef(userId)
            val entryId = EconomyDocKeys.safeId("led_store_${UUID.randomUUID().toString().take(12)}")
            val lRef = ledgerCol(userId).document(entryId)
            db.runTransaction { tx ->
                val wSnap = tx.get(wRef)
                val current = wSnap
                    .toObject(EconomyWalletExtDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()
                    ?: EconomyWalletExt(userId = userId)
                val next = current.copy(
                    userId = userId,
                    tradeVolumePoints = current.tradeVolumePoints + pricePoints,
                    updatedAtMs = System.currentTimeMillis(),
                )
                tx.set(wRef, EconomyWalletExtDoc.toFullMap(next, includeCreatedAt = !wSnap.exists()))
                val ledger = EconomyLedgerEntry(
                    entryId = entryId,
                    userId = userId,
                    type = EconomyLedgerType.STORE_PURCHASE,
                    amountDelta = -pricePoints,
                    balanceAfter = balanceAfter.coerceAtLeast(0),
                    lifetimeAfter = lifetimeAfter.coerceAtLeast(0),
                    referenceId = itemId,
                    note = "Compra: $itemTitle".take(180),
                    seasonId = seasonId,
                    createdAtMs = System.currentTimeMillis(),
                )
                tx.set(lRef, EconomyLedgerDoc.toCreateMap(ledger))
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(FirestoreErrorHandler.toUserMessage(e), e))
        }
    }
}
