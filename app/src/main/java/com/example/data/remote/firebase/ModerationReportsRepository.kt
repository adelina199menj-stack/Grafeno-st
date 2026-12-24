package com.example.data.remote.firebase

import android.util.Log
import com.example.domain.model.ModerationReport
import com.example.domain.model.ReportPriority
import com.example.domain.model.ReportReason
import com.example.domain.model.ReportStatus
import com.example.domain.model.ReportType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ModerationReportsRepository(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private val unifiedCollection = firestore.collection(COLLECTION_MODERATION_REPORTS)
    private val legacyCommentCollection = firestore.collection(COLLECTION_LEGACY_COMMENT_REPORTS)
    private val commentsCollection = firestore.collection(COLLECTION_EPISODE_COMMENTS)

    fun observeUnifiedReports(): Flow<List<ModerationReport>> =
        combine(observeNewReports(), observeLegacyCommentReports()) { modern, legacy ->
            val merged = (modern + legacy).sortedWith(
                compareByDescending<ModerationReport> { it.status == ReportStatus.OPEN || it.status == ReportStatus.IN_REVIEW }
                    .thenByDescending { it.priority.weight }
                    .thenByDescending { it.createdAtMs },
            )
            merged
        }

    private fun observeNewReports(): Flow<List<ModerationReport>> = callbackFlow {
        val registration = unifiedCollection
            .orderBy("createdAtMs", Query.Direction.DESCENDING)
            .limit(200)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Failed listening to moderation_reports: ${error.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    runCatching { doc.toObject(ModerationReportDoc::class.java)?.copy(reportId = doc.id)?.toDomain() }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    private fun observeLegacyCommentReports(): Flow<List<ModerationReport>> = callbackFlow {
        val registration = legacyCommentCollection
            .orderBy("createdAtMs", Query.Direction.DESCENDING)
            .limit(120)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Failed listening to legacy comment_reports: ${error.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    runCatching {
                        val commentId = doc.getString("commentId").orEmpty()
                        val episodeKey = doc.getString("episodeKey").orEmpty()
                        val reporterId = doc.getString("reporterId").orEmpty()
                        val reasonRaw = doc.getString("reason").orEmpty()
                        val details = doc.getString("details").orEmpty()
                        val statusRaw = doc.getString("status").orEmpty()
                        val createdAtMs = doc.getLong("createdAtMs") ?: 0L
                        ModerationReport(
                            reportId = doc.id,
                            reportType = ReportType.COMMENT,
                            targetId = commentId.ifBlank { doc.id },
                            targetLabel = "Comentario · $episodeKey",
                            episodeKey = episodeKey,
                            reporterId = reporterId,
                            reason = ReportReason.fromRaw(reasonRaw),
                            details = details,
                            priority = if (reasonRaw.equals("HARASSMENT", true) || reasonRaw.equals("INJECTION", true)) {
                                ReportPriority.HIGH
                            } else {
                                ReportPriority.NORMAL
                            },
                            status = ReportStatus.fromRaw(statusRaw),
                            createdAtMs = createdAtMs,
                            isLegacyCommentReport = true,
                        )
                    }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    suspend fun submitReport(
        reportType: ReportType,
        targetId: String,
        targetLabel: String = "",
        targetUserId: String = "",
        episodeKey: String = "",
        serverName: String = "",
        reporterHandle: String = "",
        reason: ReportReason,
        details: String,
        priority: ReportPriority = defaultPriorityFor(reportType, reason),
    ): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Inicia sesión con Google para enviar un reporte."))
        val safeTarget = sanitizeFirestoreDocId(targetId.ifBlank { "general" }).take(80)
        val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
        val reportId = sanitizeFirestoreDocId("rep_${reportType.name.lowercase()}_${System.currentTimeMillis()}_$suffix")
        val doc = ModerationReportDoc(
            reportId = reportId,
            reportType = reportType.name,
            targetId = targetId.trim().take(180).ifBlank { safeTarget },
            targetLabel = targetLabel.trim().take(120),
            targetUserId = targetUserId.trim().take(128),
            episodeKey = episodeKey.trim().take(180),
            serverName = serverName.trim().take(80),
            reporterId = uid,
            reporterHandle = reporterHandle.trim().take(40),
            reason = reason.name,
            details = details.trim().take(500),
            priority = priority.name,
            status = ReportStatus.OPEN.name,
            createdAtMs = System.currentTimeMillis(),
        )
        return try {
            unifiedCollection.document(reportId).set(doc.toCreateMap()).await()
            Result.success(reportId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$COLLECTION_MODERATION_REPORTS/$reportId")
            Result.failure(e)
        }
    }

    suspend fun updateReportStatus(
        report: ModerationReport,
        newStatus: ReportStatus,
        newPriority: ReportPriority = report.priority,
        resolutionNote: String = "",
    ): Result<Unit> {
        val actorEmail = auth.currentUser?.email?.lowercase().orEmpty()
            .ifBlank { auth.currentUser?.uid.orEmpty() }
        return try {
            if (report.isLegacyCommentReport) {
                val legacyStatus = when (newStatus) {
                    ReportStatus.OPEN, ReportStatus.IN_REVIEW -> "OPEN"
                    ReportStatus.RESOLVED -> "REVIEWED"
                    ReportStatus.DISMISSED -> "DISMISSED"
                }
                legacyCommentCollection.document(report.reportId)
                    .update(
                        mapOf(
                            "status" to legacyStatus,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    .await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "status" to newStatus.name,
                    "priority" to newPriority.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                val cleanNote = resolutionNote.trim().take(300)
                if (cleanNote.isNotEmpty() || report.resolutionNote.isNotEmpty()) {
                    updates["resolutionNote"] = cleanNote
                }
                if (newStatus == ReportStatus.RESOLVED || newStatus == ReportStatus.DISMISSED) {
                    updates["resolvedBy"] = actorEmail.take(128)
                    updates["resolvedAtMs"] = System.currentTimeMillis()
                }
                unifiedCollection.document(report.reportId).update(updates).await()
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val col = if (report.isLegacyCommentReport) COLLECTION_LEGACY_COMMENT_REPORTS else COLLECTION_MODERATION_REPORTS
            handleFirestoreError(e, OperationType.UPDATE, "$col/${report.reportId}")
            Result.failure(e)
        }
    }

    suspend fun softDeleteReportedComment(commentId: String): Result<Unit> {
        if (commentId.isBlank()) return Result.failure(IllegalArgumentException("ID de comentario inválido."))
        return try {
            commentsCollection.document(commentId)
                .update(
                    mapOf(
                        "body" to "",
                        "spoiler" to false,
                        "deleted" to true,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COLLECTION_EPISODE_COMMENTS/$commentId")
            Result.failure(e)
        }
    }

    suspend fun deleteReport(report: ModerationReport): Result<Unit> {
        val col = if (report.isLegacyCommentReport) legacyCommentCollection else unifiedCollection
        val colName = if (report.isLegacyCommentReport) COLLECTION_LEGACY_COMMENT_REPORTS else COLLECTION_MODERATION_REPORTS
        return try {
            col.document(report.reportId).delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$colName/${report.reportId}")
            Result.failure(e)
        }
    }

    private fun defaultPriorityFor(type: ReportType, reason: ReportReason): ReportPriority = when {
        reason == ReportReason.INJECTION || reason == ReportReason.HARASSMENT -> ReportPriority.HIGH
        reason == ReportReason.IMPERSONATION || reason == ReportReason.BROKEN_LINK -> ReportPriority.NORMAL
        type == ReportType.SUPPORT && reason == ReportReason.ACCOUNT_ISSUE -> ReportPriority.HIGH
        else -> ReportPriority.NORMAL
    }

    companion object {
        private const val TAG = "ModerationReportsRepo"
        const val COLLECTION_MODERATION_REPORTS = "moderation_reports"
        const val COLLECTION_LEGACY_COMMENT_REPORTS = "comment_reports"
        const val COLLECTION_EPISODE_COMMENTS = "episode_comments"
    }
}
