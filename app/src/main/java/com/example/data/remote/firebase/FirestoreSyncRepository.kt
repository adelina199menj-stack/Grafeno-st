package com.example.data.remote.firebase

import android.content.Context
import com.example.R
import com.example.data.local.PlaybackSessionEntity
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.WatchHistoryEntity
import com.example.domain.model.AdminAccessPolicy
import com.example.domain.model.AppSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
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
     * Removes client-deletable account data and verifies each cleanup before returning success.
     * Firestore rules require protected user documents to be deleted atomically with users/{uid}.
     */
    suspend fun deleteAllUserCloudData(expectedUserId: String): Result<Unit> {
        var currentPath = "users/$expectedUserId"
        return try {
            val uid = requireUserId()
            require(uid == expectedUserId) { "Authenticated user mismatch during account deletion." }

            val userDocRef = db.collection("users").document(uid)
            val publicProfileRef = db.collection("public_profiles").document(uid)
            validateDeletionAccessAndModeration(uid)
            currentPath = "episode_comments/*/likes/$uid"
            deleteOwnCommentLikesAndVerify(uid)
            validateClientDeletableReferences(uid)

            // Delete collections that can be safely removed by their owner and verify every pass.
            for (subCol in listOf("saved_anime", "watch_history", "playback_sessions")) {
                currentPath = "users/$uid/$subCol"
                deleteQueryAndVerify(currentPath, userDocRef.collection(subCol))
            }

            currentPath = "public_profiles/$uid"
            val publicSnap = publicProfileRef.get().await()
            val handleLower = publicSnap?.getString("handleLower")
                ?.ifBlank { publicSnap.getString("handle") }
                ?.trim()
                ?.lowercase()
                .orEmpty()

            currentPath = "public_profiles/$uid/public_library"
            deleteQueryAndVerify(currentPath, publicProfileRef.collection("public_library"))

            if (handleLower.isNotBlank()) {
                currentPath = "usernames/$handleLower"
                val handleRef = db.collection("usernames").document(handleLower)
                val handleSnap = handleRef.get().await()
                if (handleSnap.exists() && handleSnap.getString("userId") == uid) {
                    handleRef.delete().await()
                    check(handleRef.get().await().getString("userId") != uid) {
                        "No se pudo verificar la liberación del @usuario."
                    }
                }
            }

            currentPath = "public_profiles/$uid"
            if (publicSnap?.exists() == true) {
                publicProfileRef.delete().await()
            }
            check(!publicProfileRef.get().await().exists()) {
                "No se pudo verificar la eliminación del perfil público."
            }

            currentPath = "community_cosmetics"
            deleteQueryAndVerify(
                currentPath,
                db.collection("community_cosmetics").whereEqualTo("authorId", uid),
                validatePage = { cosmetics ->
                    check(cosmetics.none { (it.getLong("usageCount") ?: 0L) > 0L }) {
                        "Hay cosméticos comunitarios en uso por otras personas. Solicita su transferencia o anonimización antes de eliminar la cuenta."
                    }
                },
                deletePage = { cosmetics ->
                    cosmetics.forEach { cosmetic ->
                        db.runTransaction { transaction ->
                            val current = transaction.get(cosmetic.reference)
                            if (!current.exists()) return@runTransaction
                            check((current.getLong("usageCount") ?: 0L) == 0L) {
                                "El cosmético ${cosmetic.id} empezó a ser usado por otras personas."
                            }
                            transaction.delete(cosmetic.reference)
                        }.await()
                    }
                },
            )

            currentPath = "episode_comments"
            deleteQueryAndVerify(
                currentPath,
                db.collection("episode_comments").whereEqualTo("authorId", uid),
                validatePage = { comments ->
                    check(comments.none {
                        (it.getLong("likesCount") ?: 0L) > 0L ||
                            (it.getLong("repliesCount") ?: 0L) > 0L
                    }) {
                        "Tus comentarios tienen respuestas o reacciones compartidas. Solicita su anonimización antes de eliminar la cuenta."
                    }
                },
                deletePage = { comments ->
                    comments.forEach { comment ->
                        db.runTransaction { transaction ->
                            val current = transaction.get(comment.reference)
                            if (!current.exists()) return@runTransaction
                            check((current.getLong("likesCount") ?: 0L) == 0L &&
                                (current.getLong("repliesCount") ?: 0L) == 0L
                            ) {
                                "El comentario ${comment.id} tiene respuestas o reacciones compartidas."
                            }
                            transaction.delete(comment.reference)
                        }.await()
                    }
                },
            )

            currentPath = "community_clubs"
            val ownedClubDocs = db.collection("community_clubs")
                .whereEqualTo("ownerId", uid)
                .get()
                .await()
                .documents
            ownedClubDocs.forEach { club ->
                val membershipRef = db.collection("club_memberships")
                    .document("${club.id}__$uid")
                db.runTransaction { transaction ->
                    val liveClub = transaction.get(club.reference)
                    if (!liveClub.exists()) return@runTransaction
                    val membership = transaction.get(membershipRef)
                    val membersCount = liveClub.getLong("membersCount")?.toInt()
                        ?: throw IllegalStateException("El club no tiene un contador de miembros válido.")
                    check(
                        (membership.exists() && membership.getString("userId") == uid && membersCount == 1) ||
                            (!membership.exists() && membersCount == 0)
                    ) {
                        "El club tiene miembros o datos compartidos. Transfiere o disuelve el club antes de eliminar la cuenta."
                    }
                    transaction.delete(liveClub.reference)
                    if (membership.exists()) transaction.delete(membershipRef)
                }.await()
            }
            deleteQueryAndVerify(
                currentPath,
                db.collection("community_clubs").whereEqualTo("ownerId", uid),
            )

            currentPath = "club_memberships"
            val membershipQuery = db.collection("club_memberships").whereEqualTo("userId", uid)
            val remainingMemberships = membershipQuery.get().await().documents
            val ownedClubIds = ownedClubDocs.mapTo(mutableSetOf()) { it.id }
            remainingMemberships
                .filterNot { it.getString("clubId").orEmpty() in ownedClubIds }
                .forEach { membership ->
                    val clubId = membership.getString("clubId").orEmpty()
                    require(clubId.isNotBlank()) { "No se pudo identificar el club de una membresía." }
                    val clubRef = db.collection("community_clubs").document(clubId)
                    db.runTransaction { transaction ->
                        val liveMembership = transaction.get(membership.reference)
                        if (!liveMembership.exists()) return@runTransaction
                        val club = transaction.get(clubRef)
                        if (club.exists()) {
                            check(club.getString("ownerId") != uid) {
                                "El club cambió de propietario durante la eliminación. Vuelve a intentarlo."
                            }
                            val membersCount = club.getLong("membersCount")?.toInt()
                                ?: throw IllegalStateException("El club no tiene un contador de miembros válido.")
                            check(membersCount > 1) {
                                "El contador del club no permite una salida segura. Vuelve a intentarlo."
                            }
                            transaction.update(
                                clubRef,
                                mapOf(
                                    "membersCount" to (membersCount - 1).toLong(),
                                    "updatedAtMs" to System.currentTimeMillis(),
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                ),
                            )
                        }
                        transaction.delete(membership.reference)
                    }.await()
                }
            deleteQueryAndVerify(
                currentPath,
                membershipQuery,
            )

            // Recheck protected records before the final atomic batch to catch concurrent changes.
            currentPath = "users/$uid/direct_notifications"
            check(userDocRef.collection("direct_notifications").limit(1).get().await().isEmpty) {
                "Hay notificaciones dirigidas que solo un administrador puede eliminar. Solicita su limpieza antes de continuar."
            }
            currentPath = "admin_roles/$uid"
            check(!db.collection("admin_roles").document(uid).get().await().exists()) {
                "Un superadministrador debe retirar el rol administrativo antes de eliminar esta cuenta."
            }

            currentPath = "users/$uid"
            val userSnap = userDocRef.get().await()
            val protectedCollections = listOf(
                "store_wallet",
                "point_claims",
                "purchase_receipts",
                "economy_ledger",
                "mission_claims",
                "gift_limits",
            )
            val protectedDocs = buildList {
                protectedCollections.forEach { subcollection ->
                    currentPath = "users/$uid/$subcollection"
                    addAll(userDocRef.collection(subcollection).get().await().documents.map { it.reference })
                }
                currentPath = "users/$uid/economy_wallet_ext/state"
                val economyWalletRef = userDocRef.collection("economy_wallet_ext").document("state")
                if (economyWalletRef.get().await().exists()) add(economyWalletRef)
            }
            currentPath = "comment_rate_limits/$uid"
            val rateLimitRef = db.collection("comment_rate_limits").document(uid)
            val rateLimitExists = rateLimitRef.get().await().exists()
            currentPath = "economy_leaderboards/$uid"
            val economyLeaderboardRef = db.collection("economy_leaderboards").document(uid)
            val economyLeaderboardExists = economyLeaderboardRef.get().await().exists()

            val refsToDelete = buildList {
                addAll(protectedDocs)
                if (rateLimitExists) add(rateLimitRef)
                if (economyLeaderboardExists) add(economyLeaderboardRef)
            }
            check(userSnap.exists() || refsToDelete.isEmpty()) {
                "Hay subcolecciones antiguas sin documento de usuario; se requiere limpieza administrativa."
            }

            if (userSnap.exists()) {
                check(refsToDelete.size < 500) {
                    "La cuenta tiene demasiados registros protegidos (${refsToDelete.size}) para borrarse en un solo lote. Se requiere limpieza administrativa."
                }
                currentPath = "users/$uid"
                val finalBatch = db.batch()
                refsToDelete.forEach { finalBatch.delete(it) }
                finalBatch.delete(userDocRef)
                finalBatch.commit().await()
            }

            currentPath = "users/$uid"
            check(!userDocRef.get().await().exists()) { "No se pudo verificar la eliminación del documento de usuario." }
            protectedCollections.forEach { subcollection ->
                currentPath = "users/$uid/$subcollection"
                check(userDocRef.collection(subcollection).limit(1).get().await().isEmpty) {
                    "No se pudo verificar la limpieza de $currentPath."
                }
            }
            currentPath = "users/$uid/economy_wallet_ext/state"
            check(!userDocRef.collection("economy_wallet_ext").document("state").get().await().exists()) {
                "No se pudo verificar la limpieza de $currentPath."
            }
            currentPath = "users/$uid/direct_notifications"
            check(userDocRef.collection("direct_notifications").limit(1).get().await().isEmpty) {
                "Quedaron notificaciones dirigidas en la cuenta."
            }
            currentPath = "comment_rate_limits/$uid"
            check(!rateLimitRef.get().await().exists()) { "No se pudo verificar la eliminación del límite de comentarios." }
            currentPath = "economy_leaderboards/$uid"
            check(!economyLeaderboardRef.get().await().exists()) { "No se pudo verificar la eliminación del perfil económico público." }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, currentPath)
            Result.failure(e)
        }
    }

    private suspend fun deleteQueryAndVerify(
        path: String,
        query: Query,
        validatePage: (List<DocumentSnapshot>) -> Unit = {},
        deletePage: suspend (List<DocumentSnapshot>) -> Unit = { documents ->
            val batch = db.batch()
            documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
        },
    ) {
        deleteQueryWithVerification(
            path = path,
            loadPage = { query.limit(400).get().await().documents },
            deleteBatch = { documents ->
                validatePage(documents)
                deletePage(documents)
            },
            hasRemaining = { query.limit(1).get().await().isEmpty.not() },
        )
    }

    private suspend fun validateClientDeletableReferences(uid: String) {
        val userRef = db.collection("users").document(uid)
        val protectedCollections = listOf(
            "store_wallet",
            "point_claims",
            "purchase_receipts",
            "economy_ledger",
            "mission_claims",
            "gift_limits",
        )
        val userExists = userRef.get().await().exists()
        var protectedCount = 0
        protectedCollections.forEach { subcollection ->
            protectedCount += userRef.collection(subcollection).get().await().size()
        }
        val economyWalletExists = userRef.collection("economy_wallet_ext")
            .document("state")
            .get()
            .await()
            .exists()
        if (economyWalletExists) protectedCount++
        val rateLimitRef = db.collection("comment_rate_limits").document(uid)
        val leaderboardRef = db.collection("economy_leaderboards").document(uid)
        protectedCount += if (rateLimitRef.get().await().exists()) 1 else 0
        protectedCount += if (leaderboardRef.get().await().exists()) 1 else 0
        check(userExists || protectedCount == 0) {
            "Hay subcolecciones antiguas sin documento de usuario; se requiere limpieza administrativa."
        }
        check(!userExists || protectedCount < 500) {
            "La cuenta tiene demasiados registros protegidos ($protectedCount) para borrarse en un solo lote. Se requiere limpieza administrativa."
        }

        val authoredComments = db.collection("episode_comments")
            .whereEqualTo("authorId", uid)
            .get()
            .await()
            .documents
        check(authoredComments.none {
            (it.getLong("likesCount") ?: 0L) > 0L ||
                (it.getLong("repliesCount") ?: 0L) > 0L
        }) {
            "Tus comentarios tienen respuestas o reacciones compartidas. Solicita su anonimización antes de eliminar la cuenta."
        }
        authoredComments.forEach { comment ->
            val replies = db.collection("episode_comments")
                .whereEqualTo("parentCommentId", comment.id)
                .limit(1)
                .get()
                .await()
            check(replies.isEmpty) {
                "Tus comentarios tienen respuestas compartidas. Solicita su anonimización antes de eliminar la cuenta."
            }
        }

        val authoredCosmetics = db.collection("community_cosmetics")
            .whereEqualTo("authorId", uid)
            .get()
            .await()
            .documents
        check(authoredCosmetics.none { (it.getLong("usageCount") ?: 0L) > 0L }) {
            "Hay cosméticos comunitarios en uso por otras personas. Solicita su transferencia o anonimización antes de eliminar la cuenta."
        }

        val ownedClubs = db.collection("community_clubs")
            .whereEqualTo("ownerId", uid)
            .get()
            .await()
            .documents
        ownedClubs.forEach { club ->
            val members = db.collection("club_memberships")
                .whereEqualTo("clubId", club.id)
                .get()
                .await()
                .documents
            val memberIds = members.mapNotNull { it.getString("userId") }.toSet()
            val expectedCount = club.getLong("membersCount")?.toInt()
            check(
                members.all { it.getString("userId") == uid } &&
                    members.size <= 1 &&
                    memberIds.size == members.size &&
                    expectedCount == members.size
            ) {
                "El club «${club.getString("name").orEmpty()}» tiene miembros o datos compartidos. Transfiere o disuelve el club antes de eliminar la cuenta."
            }
        }
    }

    private suspend fun validateDeletionAccessAndModeration(uid: String) {
        val currentUser = auth.currentUser
            ?: throw IllegalStateException("La sesión expiró durante la eliminación de la cuenta.")
        check(currentUser.uid == uid) {
            "La identidad autenticada cambió durante la eliminación de la cuenta."
        }
        check(!AdminAccessPolicy.isDeveloperAdmin(currentUser.email, currentUser.isEmailVerified)) {
            "La cuenta de superadministrador requiere una eliminación coordinada por otro administrador."
        }

        val userRef = db.collection("users").document(uid)
        check(userRef.collection("direct_notifications").limit(1).get().await().isEmpty) {
            "Hay notificaciones dirigidas que solo un administrador puede eliminar. Solicita su limpieza antes de continuar."
        }

        val adminRole = db.collection("admin_roles").document(uid).get().await()
        check(!adminRole.exists()) {
            "Un superadministrador debe retirar el rol administrativo antes de eliminar esta cuenta."
        }

        val banRecord = db.collection("user_bans").document(uid).get().await()
        val expiresAtMs = banRecord.getLong("expiresAtMs") ?: 0L
        val isCurrentlySanctioned = banRecord.getBoolean("banned") == true &&
            (expiresAtMs == 0L || expiresAtMs > System.currentTimeMillis())
        check(!isCurrentlySanctioned) {
            "Una sanción activa requiere asistencia de moderación para eliminar la cuenta sin dejar datos incompletos."
        }
    }

    private suspend fun deleteOwnCommentLikesAndVerify(uid: String) {
        val comments = db.collection("episode_comments")
        val pageSize = 400L
        val maximumPages = 100
        var cursor: DocumentSnapshot? = null

        repeat(maximumPages) {
            val baseQuery = comments.orderBy(FieldPath.documentId())
            val pageQuery = cursor?.let(baseQuery::startAfter) ?: baseQuery
            val page = pageQuery.limit(pageSize).get().await().documents
            if (page.isEmpty()) return

            page.forEach { comment ->
                val likeRef = comment.reference.collection("likes").document(uid)
                db.runTransaction { transaction ->
                    val like = transaction.get(likeRef)
                    if (!like.exists()) return@runTransaction

                    val liveComment = transaction.get(comment.reference)
                    if (liveComment.exists()) {
                        val likesCount = liveComment.getLong("likesCount")
                            ?: throw IllegalStateException(
                                "El comentario ${comment.id} no tiene un contador de reacciones válido.",
                            )
                        check(likesCount > 0L) {
                            "El comentario ${comment.id} tiene un contador de reacciones inconsistente."
                        }
                        transaction.update(
                            comment.reference,
                            mapOf(
                                "likesCount" to likesCount - 1L,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                    transaction.delete(likeRef)
                }.await()
                check(!likeRef.get().await().exists()) {
                    "No se pudo verificar la eliminación de la reacción propia en ${likeRef.path}."
                }
            }

            if (page.size < pageSize) return
            cursor = page.last()
        }

        val hasMoreComments = cursor?.let {
            comments.orderBy(FieldPath.documentId()).startAfter(it).limit(1).get().await().isEmpty.not()
        } ?: false
        check(!hasMoreComments) {
            "La verificación de reacciones superó el límite seguro de comentarios. Solicita asistencia antes de continuar."
        }
    }
}
