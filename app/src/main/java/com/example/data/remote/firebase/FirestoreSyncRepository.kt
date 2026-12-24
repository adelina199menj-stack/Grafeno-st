package com.example.data.remote.firebase

import android.content.Context
import com.example.R
import com.example.data.local.PlaybackSessionEntity
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.domain.model.AppSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class RemoteCollectionDelta<T>(
    val isInitialSnapshot: Boolean,
    val upserts: List<T>,
    val removedKeys: List<String>,
    val totalSize: Int,
)

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfileDoc?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, docRef.path, userId)
                },
        )
    }

    fun observeSavedAnime(userId: String): Flow<List<SavedAnimeDoc>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val colRef = db.collection("users").document(userId).collection("saved_anime")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SavedAnimeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, colRef.path, userId)
                },
        )
    }

    fun observeWatchHistory(userId: String): Flow<List<WatchHistoryDoc>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val colRef = db.collection("users").document(userId).collection("watch_history")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WatchHistoryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, colRef.path, userId)
                },
        )
    }

    fun observePlaybackSessions(userId: String): Flow<List<PlaybackSessionDoc>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val colRef = db.collection("users").document(userId).collection("playback_sessions")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PlaybackSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, colRef.path, userId)
                },
        )
    }

    fun observeSavedAnimeChanges(userId: String): Flow<RemoteCollectionDelta<SavedAnimeDoc>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val colRef = db.collection("users").document(userId).collection("saved_anime")
        var isInitial = true
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    val upserts = mutableListOf<SavedAnimeDoc>()
                    val removed = mutableListOf<String>()
                    snapshot.documentChanges.forEach { change ->
                        val doc = change.document.toObject(
                            SavedAnimeDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                        if (change.type == DocumentChange.Type.REMOVED) {
                            if (doc.slug.isNotBlank()) removed.add(doc.slug)
                        } else {
                            upserts.add(doc)
                        }
                    }
                    val delta = RemoteCollectionDelta(
                        isInitialSnapshot = isInitial,
                        upserts = upserts,
                        removedKeys = removed,
                        totalSize = snapshot.size(),
                    )
                    isInitial = false
                    delta
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, colRef.path, userId)
                },
        )
    }

    fun observeWatchHistoryChanges(userId: String): Flow<RemoteCollectionDelta<WatchHistoryDoc>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val colRef = db.collection("users").document(userId).collection("watch_history")
        var isInitial = true
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    val upserts = mutableListOf<WatchHistoryDoc>()
                    val removed = mutableListOf<String>()
                    snapshot.documentChanges.forEach { change ->
                        val doc = change.document.toObject(
                            WatchHistoryDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                        if (change.type == DocumentChange.Type.REMOVED) {
                            if (doc.entryKey.isNotBlank()) removed.add(doc.entryKey)
                        } else {
                            upserts.add(doc)
                        }
                    }
                    val delta = RemoteCollectionDelta(
                        isInitialSnapshot = isInitial,
                        upserts = upserts,
                        removedKeys = removed,
                        totalSize = snapshot.size(),
                    )
                    isInitial = false
                    delta
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, colRef.path, userId)
                },
        )
    }

    fun observePlaybackSessionChanges(userId: String): Flow<RemoteCollectionDelta<PlaybackSessionDoc>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val colRef = db.collection("users").document(userId).collection("playback_sessions")
        var isInitial = true
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    val upserts = mutableListOf<PlaybackSessionDoc>()
                    snapshot.documentChanges.forEach { change ->
                        if (change.type != DocumentChange.Type.REMOVED) {
                            upserts.add(
                                change.document.toObject(
                                    PlaybackSessionDoc::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                                ),
                            )
                        }
                    }
                    val delta = RemoteCollectionDelta(
                        isInitialSnapshot = isInitial,
                        upserts = upserts,
                        removedKeys = emptyList(),
                        totalSize = snapshot.size(),
                    )
                    isInitial = false
                    delta
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, colRef.path, userId)
                },
        )
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String,
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw (firestoreError ?: error)
    }

    suspend fun getUserProfile(userId: String): Result<UserProfileDoc?> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
            val snap = db.collection("users").document(userId).get().await()
            val doc = if (snap.exists()) {
                snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun getSavedAnimeList(userId: String): Result<List<SavedAnimeDoc>> {
        val path = "users/$userId/saved_anime"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user list." }
            val snap = db.collection("users").document(userId).collection("saved_anime").get().await()
            val docs = snap.toObjects(SavedAnimeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(docs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun getWatchHistoryList(userId: String): Result<List<WatchHistoryDoc>> {
        val path = "users/$userId/watch_history"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user list." }
            val snap = db.collection("users").document(userId).collection("watch_history").get().await()
            val docs = snap.toObjects(WatchHistoryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(docs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun getPlaybackSessionsList(userId: String): Result<List<PlaybackSessionDoc>> {
        val path = "users/$userId/playback_sessions"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user list." }
            val snap = db.collection("users").document(userId).collection("playback_sessions").get().await()
            val docs = snap.toObjects(PlaybackSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(docs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun upsertUserProfile(
        user: FirebaseUser,
        settings: AppSettings,
        updatedAtMs: Long,
    ): Result<Unit> {
        val docPath = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Signed-in user changed; refusing cross-user write." }
            val docRef = db.collection("users").document(uid)
            val model = UserProfileDoc.fromSettings(
                uid = uid,
                displayName = user.displayName,
                email = user.email,
                photoUrl = user.photoUrl?.toString(),
                settings = settings,
                updatedAtMs = updatedAtMs,
            )
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    tx.update(docRef, model.toUpdateMap())
                } else {
                    tx.set(docRef, model.toCreateMap(uid))
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertSavedAnime(entity: SavedAnimeEntity): Result<Unit> {
        val docId = sanitizeFirestoreDocId(entity.slug)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/saved_anime/$docId"
        return try {
            val uid = requireUserId()
            require(entity.slug.isNotBlank()) { "Saved anime slug must not be blank" }
            val docRef = db.collection("users").document(uid).collection("saved_anime").document(docId)
            docPath = docRef.path
            val model = SavedAnimeDoc.fromRoomEntity(entity, uid)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(model.toUpdateMap()).await()
            } else {
                docRef.set(model.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedAnime(slug: String): Result<Unit> {
        val docId = sanitizeFirestoreDocId(slug)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/saved_anime/$docId"
        return try {
            val uid = requireUserId()
            require(slug.isNotBlank()) { "Saved anime slug must not be blank" }
            val docRef = db.collection("users").document(uid).collection("saved_anime").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearSavedAnime(): Result<Unit> {
        var colPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/saved_anime"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("saved_anime")
            colPath = colRef.path
            val docs = colRef.get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }

    suspend fun upsertWatchHistory(entity: WatchHistoryEntity): Result<Unit> {
        val docId = sanitizeFirestoreDocId(entity.key)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/watch_history/$docId"
        return try {
            val uid = requireUserId()
            require(entity.key.isNotBlank()) { "Watch history key must not be blank" }
            val docRef = db.collection("users").document(uid).collection("watch_history").document(docId)
            docPath = docRef.path
            val model = WatchHistoryDoc.fromRoomEntity(entity, uid)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(model.toUpdateMap()).await()
            } else {
                docRef.set(model.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWatchHistory(entryKey: String): Result<Unit> {
        val docId = sanitizeFirestoreDocId(entryKey)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/watch_history/$docId"
        return try {
            val uid = requireUserId()
            require(entryKey.isNotBlank()) { "Watch history key must not be blank" }
            val docRef = db.collection("users").document(uid).collection("watch_history").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearWatchHistoryAndSessions(): Result<Unit> {
        var colPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/watch_history"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            val historyDocs = userDoc.collection("watch_history").get().await().documents
            val sessionDocs = userDoc.collection("playback_sessions").get().await().documents
            (historyDocs + sessionDocs).chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }

    suspend fun upsertPlaybackSession(entity: PlaybackSessionEntity): Result<Unit> {
        if (entity.watchedDurationMs <= 0L) return Result.success(Unit)
        val sessionKey = PlaybackSessionDoc.deterministicSessionKey(
            slug = entity.slug,
            episodeNumber = entity.episodeNumber,
            startedAtMs = entity.startedAtMs,
        )
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/playback_sessions/$sessionKey"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("playback_sessions").document(sessionKey)
            docPath = docRef.path
            val model = PlaybackSessionDoc.fromRoomEntity(entity, uid)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(model.toUpdateMap()).await()
            } else {
                docRef.set(model.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Permanently deletes all Firestore data owned by the authenticated user.
     * Protected subcollections (store_wallet, point_claims, purchase_receipts, comment_rate_limits)
     * are deleted atomically in the same batch as users/{uid} to satisfy security rules.
     */
    suspend fun deleteAllUserCloudData(expectedUserId: String): Result<Unit> {
        var currentPath = "users/$expectedUserId"
        return try {
            val uid = requireUserId()
            require(uid == expectedUserId) { "Authenticated user mismatch during account deletion." }

            val userDocRef = db.collection("users").document(uid)
            val publicProfileRef = db.collection("public_profiles").document(uid)

            // 1. Delete private user activity subcollections
            for (subCol in listOf("saved_anime", "watch_history", "playback_sessions")) {
                currentPath = "users/$uid/$subCol"
                val docs = userDocRef.collection(subCol).get().await().documents
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            // 2. Delete public library, reserved handle, and public profile
            currentPath = "public_profiles/$uid"
            val publicSnap = runCatching { publicProfileRef.get().await() }.getOrNull()
            val handleLower = publicSnap?.getString("handleLower")
                ?.ifBlank { publicSnap.getString("handle") }
                ?.trim()
                ?.lowercase()
                .orEmpty()

            currentPath = "public_profiles/$uid/public_library"
            runCatching {
                val publicLibDocs = publicProfileRef.collection("public_library").get().await().documents
                publicLibDocs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            if (handleLower.isNotBlank()) {
                currentPath = "usernames/$handleLower"
                runCatching {
                    val handleRef = db.collection("usernames").document(handleLower)
                    val handleSnap = handleRef.get().await()
                    if (handleSnap.exists() && handleSnap.getString("userId") == uid) {
                        handleRef.delete().await()
                    }
                }
            }

            currentPath = "public_profiles/$uid"
            if (publicSnap?.exists() == true) {
                runCatching { publicProfileRef.delete().await() }
            }

            // 3. Best-effort cleanup of user-authored community presets, episode comments, club memberships & owned clubs
            currentPath = "community_cosmetics"
            runCatching {
                val cosmeticDocs = db.collection("community_cosmetics")
                    .whereEqualTo("authorId", uid)
                    .get()
                    .await()
                    .documents
                cosmeticDocs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            currentPath = "episode_comments"
            runCatching {
                val commentDocs = db.collection("episode_comments")
                    .whereEqualTo("authorId", uid)
                    .get()
                    .await()
                    .documents
                commentDocs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            currentPath = "club_memberships"
            runCatching {
                val membershipDocs = db.collection("club_memberships")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
                    .documents
                membershipDocs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            currentPath = "community_clubs"
            runCatching {
                val ownedClubDocs = db.collection("community_clubs")
                    .whereEqualTo("ownerId", uid)
                    .get()
                    .await()
                    .documents
                ownedClubDocs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            // 4. Atomic teardown batch: delete protected subcollections alongside users/{uid}.
            // Do not swallow read failures here: deleting users/{uid} while protected docs remain
            // leaves those docs permanently undeletable under the current security rules.
            currentPath = "users/$uid"
            val userSnap = userDocRef.get().await()
            if (userSnap.exists()) {
                currentPath = "users/$uid/store_wallet"
                val walletDocs = userDocRef.collection("store_wallet").get().await().documents
                currentPath = "users/$uid/point_claims"
                val claimDocs = userDocRef.collection("point_claims").get().await().documents
                currentPath = "users/$uid/purchase_receipts"
                val receiptDocs = userDocRef.collection("purchase_receipts").get().await().documents
                currentPath = "users/$uid/economy_ledger"
                val economyLedgerDocs = userDocRef.collection("economy_ledger").get().await().documents
                currentPath = "users/$uid/economy_wallet_ext"
                val economyWalletDocs = userDocRef.collection("economy_wallet_ext").get().await().documents
                currentPath = "users/$uid/mission_claims"
                val missionClaimDocs = userDocRef.collection("mission_claims").get().await().documents
                currentPath = "users/$uid/gift_limits"
                val giftLimitDocs = userDocRef.collection("gift_limits").get().await().documents
                currentPath = "comment_rate_limits/$uid"
                val rateLimitRef = db.collection("comment_rate_limits").document(uid)
                val rateLimitExists = rateLimitRef.get().await().exists()
                currentPath = "economy_leaderboards/$uid"
                val economyLeaderboardRef = db.collection("economy_leaderboards").document(uid)
                val economyLeaderboardExists = economyLeaderboardRef.get().await().exists()

                val refsToDelete = buildList {
                    walletDocs.forEach { add(it.reference) }
                    claimDocs.forEach { add(it.reference) }
                    receiptDocs.forEach { add(it.reference) }
                    economyLedgerDocs.forEach { add(it.reference) }
                    economyWalletDocs.forEach { add(it.reference) }
                    missionClaimDocs.forEach { add(it.reference) }
                    giftLimitDocs.forEach { add(it.reference) }
                    if (rateLimitExists) add(rateLimitRef)
                    if (economyLeaderboardExists) add(economyLeaderboardRef)
                }

                // Firestore batches allow at most 500 writes including users/{uid}.
                if (refsToDelete.size >= 500) {
                    throw IllegalStateException(
                        "La cuenta tiene demasiados registros protegidos (${refsToDelete.size}) para borrarse en un solo lote atómico. Requiere limpieza desde servidor."
                    )
                }

                currentPath = "users/$uid"
                val finalBatch = db.batch()
                refsToDelete.forEach { finalBatch.delete(it) }
                finalBatch.delete(userDocRef)
                finalBatch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, currentPath)
            Result.failure(e)
        }
    }
}
