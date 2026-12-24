package com.example.data.remote.firebase

import com.example.domain.model.CommentReportReason
import com.example.domain.model.CommentSanitizer
import com.example.domain.model.EpisodeComment
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.SanitizedCommentResult
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.UUID

class EpisodeCommentsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private data class CachedProfile(
        val profile: PublicUserProfile?,
        val fetchedAtMs: Long,
    )

    private val profileCacheMutex = Mutex()
    private val profileCache = LinkedHashMap<String, CachedProfile>(64, 0.75f, true)
    private val cacheTtlMs = 5 * 60 * 1000L
    private val maxCacheEntries = 120

    fun buildEpisodeKey(slug: String, episodeNumber: Int): String {
        val raw = "${slug.trim().lowercase()}_ep_${episodeNumber.coerceAtLeast(0)}"
        return sanitizeFirestoreDocId(raw).take(180)
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Inicia sesión con Google para participar en los comentarios.")
    }

    fun observeEpisodeComments(
        episodeKey: String,
        limitCount: Long = 150L,
    ): Flow<CommunityLoadState<List<EpisodeComment>>> = flow {
        if (episodeKey.isBlank()) {
            emit(CommunityLoadState.Success(emptyList()))
            return@flow
        }
        val query = db.collection("episode_comments")
            .whereEqualTo("episodeKey", episodeKey)
            .limit(limitCount)

        emitAll(
            query.snapshots()
                .map<com.google.firebase.firestore.QuerySnapshot, CommunityLoadState<List<EpisodeComment>>> { snap ->
                    val comments = snap.toObjects(
                        EpisodeCommentDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                    CommunityLoadState.Success(comments)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error, OperationType.LIST, "episode_comments")
                    emit(
                        CommunityLoadState.Error(
                            mapFriendlyError(firestoreError, "No se pudieron cargar los comentarios."),
                        ),
                    )
                },
        )
    }

    suspend fun hydrateProfiles(authorIds: Set<String>): Map<String, PublicUserProfile> {
        val now = System.currentTimeMillis()
        val result = linkedMapOf<String, PublicUserProfile>()
        val missingIds = mutableListOf<String>()

        profileCacheMutex.withLock {
            authorIds.forEach { rawId ->
                val uid = rawId.trim()
                if (uid.isEmpty()) return@forEach
                val cached = profileCache[uid]
                if (cached != null && now - cached.fetchedAtMs < cacheTtlMs) {
                    cached.profile?.let { result[uid] = it }
                } else {
                    missingIds.add(uid)
                }
            }
        }

        if (missingIds.isEmpty()) return result

        val fetchedPairs = coroutineScope {
            missingIds.take(40).map { uid ->
                async {
                    try {
                        val docId = sanitizeFirestoreDocId(uid)
                        val snap = db.collection("public_profiles")
                            .document(docId)
                            .get()
                            .await()
                        val profile = snapshotToPublicUserProfile(snap)
                        uid to profile
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll()
        }

        profileCacheMutex.withLock {
            val stamp = System.currentTimeMillis()
            fetchedPairs.filterNotNull().forEach { (uid, profile) ->
                profileCache[uid] = CachedProfile(profile = profile, fetchedAtMs = stamp)
                if (profile != null) {
                    result[uid] = profile
                }
            }
            while (profileCache.size > maxCacheEntries) {
                val oldestKey = profileCache.entries.firstOrNull()?.key ?: break
                profileCache.remove(oldestKey)
            }
        }

        return result
    }

    suspend fun getMyLikedCommentIds(commentIds: List<String>, uid: String): Set<String> {
        if (uid.isBlank() || uid == "guest" || commentIds.isEmpty()) return emptySet()
        val safeUid = sanitizeFirestoreDocId(uid)
        return try {
            coroutineScope {
                commentIds.take(60).map { commentId ->
                    async {
                        runCatching {
                            val snap = db.collection("episode_comments")
                                .document(sanitizeFirestoreDocId(commentId))
                                .collection("likes")
                                .document(safeUid)
                                .get()
                                .await()
                            if (snap.exists()) commentId else null
                        }.getOrNull()
                    }
                }.awaitAll().filterNotNull().toSet()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptySet()
        }
    }

    suspend fun getActiveCommentRestriction(uid: String): com.example.domain.model.UserBanRecord? {
        if (uid.isBlank() || uid == "guest") return null
        return try {
            val snap = db.collection("user_bans")
                .document(sanitizeFirestoreDocId(uid))
                .get()
                .await()
            if (!snap.exists()) return null
            val doc = snap.toObject(
                UserBanRecordDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: return null
            val ban = doc.toDomain()
            if (ban.isActiveAt(System.currentTimeMillis()) && ban.blocksComments) ban else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun isUserBanned(uid: String): Boolean =
        getActiveCommentRestriction(uid) != null

    suspend fun invalidateProfileCache(userId: String) {
        val uid = userId.trim()
        if (uid.isEmpty()) return
        profileCacheMutex.withLock {
            profileCache.remove(uid)
        }
    }

    suspend fun canCurrentUserModerate(): Boolean {
        val state = resolveAdminAccessState(db, auth)
        return state.canModerateUsers
    }

    suspend fun isCurrentUserAnyAdmin(): Boolean {
        val state = resolveAdminAccessState(db, auth)
        return state.hasAnyAccess
    }

    suspend fun postComment(
        slug: String,
        episodeNumber: Int,
        rawBody: String,
        spoiler: Boolean,
        parentCommentId: String = "",
        authorName: String,
        authorHandle: String,
    ): Result<EpisodeComment> {
        return try {
            val uid = requireUserId()
            val sanitized = when (val res = CommentSanitizer.validate(rawBody)) {
                is SanitizedCommentResult.Valid -> res.text
                is SanitizedCommentResult.Invalid -> return Result.failure(IllegalArgumentException(res.reason))
            }
            val episodeKey = buildEpisodeKey(slug, episodeNumber)
            val safeParentId = if (parentCommentId.isBlank()) "" else sanitizeFirestoreDocId(parentCommentId)
            val commentId = sanitizeFirestoreDocId("cmt_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}")
            val nowMs = System.currentTimeMillis()
            val cleanName = authorName.trim().take(40).ifBlank {
                auth.currentUser?.displayName?.trim()?.take(40).orEmpty().ifBlank { "Usuario" }
            }
            val cleanHandle = authorHandle.trim().removePrefix("@").lowercase().take(24)

            val doc = EpisodeCommentDoc(
                commentId = commentId,
                episodeKey = episodeKey,
                slug = slug.trim().take(160),
                episodeNumber = episodeNumber.coerceIn(0, 10_000),
                parentCommentId = safeParentId,
                authorId = uid,
                authorNameSnapshot = cleanName,
                authorHandleSnapshot = cleanHandle,
                body = sanitized,
                spoiler = spoiler,
                edited = false,
                deleted = false,
                likesCount = 0,
                repliesCount = 0,
                createdAtMs = nowMs,
            )

            val rateLimitRef = db.collection("comment_rate_limits").document(sanitizeFirestoreDocId(uid))
            val commentRef = db.collection("episode_comments").document(commentId)
            val batch = db.batch()
            batch.set(
                rateLimitRef,
                mapOf(
                    "userId" to uid,
                    "lastPostedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(commentRef, doc.toCreateMap())
            if (safeParentId.isNotEmpty()) {
                val parentRef = db.collection("episode_comments").document(safeParentId)
                batch.update(
                    parentRef,
                    mapOf(
                        "repliesCount" to FieldValue.increment(1L),
                        "lastReplyId" to commentId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.commit().await()
            Result.success(doc.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "episode_comments")
            Result.failure(Exception(mapFriendlyError(e, "No se pudo publicar el comentario.")))
        }
    }

    suspend fun editComment(
        commentId: String,
        rawBody: String,
        spoiler: Boolean,
    ): Result<Unit> {
        return try {
            requireUserId()
            val sanitized = when (val res = CommentSanitizer.validate(rawBody)) {
                is SanitizedCommentResult.Valid -> res.text
                is SanitizedCommentResult.Invalid -> return Result.failure(IllegalArgumentException(res.reason))
            }
            val safeId = sanitizeFirestoreDocId(commentId)
            db.collection("episode_comments").document(safeId).update(
                mapOf(
                    "body" to sanitized,
                    "spoiler" to spoiler,
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "episode_comments/$commentId")
            Result.failure(Exception(mapFriendlyError(e, "No se pudo editar el comentario.")))
        }
    }

    suspend fun deleteComment(comment: EpisodeComment): Result<Unit> {
        return try {
            requireUserId()
            val safeId = sanitizeFirestoreDocId(comment.commentId)
            val commentRef = db.collection("episode_comments").document(safeId)
            db.runTransaction { tx ->
                val snap = tx.get(commentRef)
                if (!snap.exists()) return@runTransaction
                val liveParentId = snap.getString("parentCommentId").orEmpty()
                val liveRepliesCount = (snap.getLong("repliesCount") ?: 0L).coerceAtLeast(0L)
                if (liveParentId.isBlank() && liveRepliesCount > 0L) {
                    // Keep thread structure intact when live replies exist
                    tx.update(
                        commentRef,
                        mapOf(
                            "body" to "",
                            "spoiler" to false,
                            "deleted" to true,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                } else {
                    val parentRef = if (liveParentId.isNotBlank()) {
                        db.collection("episode_comments").document(sanitizeFirestoreDocId(liveParentId))
                    } else {
                        null
                    }
                    val parentSnap = parentRef?.let { tx.get(it) }
                    tx.delete(commentRef)
                    if (parentRef != null && parentSnap?.exists() == true) {
                        tx.update(
                            parentRef,
                            mapOf(
                                "repliesCount" to FieldValue.increment(-1L),
                                "lastReplyId" to safeId,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "episode_comments/${comment.commentId}")
            Result.failure(Exception(mapFriendlyError(e, "No se pudo eliminar el comentario.")))
        }
    }

    suspend fun toggleLike(
        commentId: String,
        currentlyLiked: Boolean,
    ): Result<Boolean> {
        return try {
            val uid = requireUserId()
            val safeCommentId = sanitizeFirestoreDocId(commentId)
            val safeUid = sanitizeFirestoreDocId(uid)
            val commentRef = db.collection("episode_comments").document(safeCommentId)
            val likeRef = commentRef.collection("likes").document(safeUid)

            val nextLiked = db.runTransaction { tx ->
                val commentSnap = tx.get(commentRef)
                if (!commentSnap.exists()) return@runTransaction currentlyLiked
                val likeSnap = tx.get(likeRef)
                val isCurrentlyLiked = likeSnap.exists()
                val liveLikes = (commentSnap.getLong("likesCount") ?: 0L).coerceAtLeast(0L)
                if (isCurrentlyLiked) {
                    tx.delete(likeRef)
                    tx.update(
                        commentRef,
                        mapOf(
                            "likesCount" to (liveLikes - 1L).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    false
                } else {
                    tx.set(
                        likeRef,
                        mapOf(
                            "userId" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    tx.update(
                        commentRef,
                        mapOf(
                            "likesCount" to (liveLikes + 1L),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    true
                }
            }.await()
            Result.success(nextLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "episode_comments/$commentId/likes")
            Result.failure(Exception(mapFriendlyError(e, "No se pudo actualizar tu me gusta.")))
        }
    }

    suspend fun submitReport(
        commentId: String,
        episodeKey: String,
        reason: CommentReportReason,
        rawDetails: String,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val safeCommentId = sanitizeFirestoreDocId(commentId)
            val reportId = sanitizeFirestoreDocId("${safeCommentId}_$uid").take(128)
            val cleanDetails = CommentSanitizer.sanitizeReportDetails(rawDetails)
            val doc = CommentReportDoc(
                reportId = reportId,
                commentId = safeCommentId,
                episodeKey = episodeKey.take(180),
                reporterId = uid,
                reason = reason.name,
                details = cleanDetails,
                status = "OPEN",
                createdAtMs = System.currentTimeMillis(),
            )
            db.collection("comment_reports").document(reportId).set(doc.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "comment_reports")
            Result.failure(Exception(mapFriendlyError(e, "No se pudo enviar el reporte.")))
        }
    }

    private fun unwrapFirestoreError(
        error: Throwable,
        op: OperationType,
        path: String,
    ): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val target = firestoreError ?: (error as? Exception) ?: error
        if (target is Exception) {
            handleFirestoreError(target, op, path)
        }
        return target
    }

    private fun mapFriendlyError(error: Throwable, fallback: String): String {
        val code = (error as? FirebaseFirestoreException)?.code
        return when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Acción no permitida. Verifica tu sesión o espera unos segundos antes de publicar."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Sin conexión con el servidor. Intenta de nuevo."
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                "Demasiadas solicitudes en este momento. Intenta más tarde."
            else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
        }
    }
}
