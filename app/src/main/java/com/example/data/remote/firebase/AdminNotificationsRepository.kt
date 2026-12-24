package com.example.data.remote.firebase

import androidx.annotation.Keep
import com.example.core.concurrency.AppDispatchers
import com.example.core.network.UrlSecurity
import com.example.domain.model.AdminAccessPolicy
import com.example.domain.model.NotificationAudience
import com.example.domain.model.NotificationCtaType
import com.example.domain.model.NotificationStylePreset
import com.example.domain.model.RemoteNotificationCampaign
import com.example.domain.model.RemoteNotificationSeverity
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class RemoteNotificationCampaignDoc(
    val notificationId: String = "",
    val title: String = "",
    val message: String = "",
    val updateDetails: String = "",
    val severity: String = RemoteNotificationSeverity.INFO.name,
    val stylePreset: String = NotificationStylePreset.THEME_DEFAULT.name,
    val audience: String = NotificationAudience.ALL.name,
    val targetUserId: String = "",
    val targetUserHandle: String = "",
    val durationMs: Long = 4_500L,
    val persistent: Boolean = false,
    val allowInFullscreenPlayer: Boolean = false,
    val repeatCount: Long = 1L,
    val repeatIntervalMs: Long = 5_000L,
    val ctaType: String = NotificationCtaType.NONE.name,
    val ctaLabel: String = "",
    val ctaTarget: String = "",
    val targetVersionName: String = "",
    val targetVersionCode: Long = 0L,
    val hideIfUpToDate: Boolean = true,
    val active: Boolean = true,
    val stopped: Boolean = false,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val createdBy: String = AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): RemoteNotificationCampaign = RemoteNotificationCampaign(
        notificationId = notificationId,
        title = title.trim(),
        message = message.trim(),
        updateDetails = updateDetails.trim(),
        severity = RemoteNotificationSeverity.fromRaw(severity),
        stylePreset = NotificationStylePreset.fromRaw(stylePreset),
        audience = NotificationAudience.fromRaw(audience),
        targetUserId = targetUserId.trim(),
        targetUserHandle = targetUserHandle.trim(),
        durationMs = durationMs.coerceIn(
            RemoteNotificationCampaign.MIN_DURATION_MS,
            RemoteNotificationCampaign.MAX_DURATION_MS,
        ),
        persistent = persistent,
        allowInFullscreenPlayer = allowInFullscreenPlayer,
        repeatCount = repeatCount.toInt().coerceIn(1, RemoteNotificationCampaign.MAX_REPEAT_COUNT),
        repeatIntervalMs = repeatIntervalMs.coerceIn(
            RemoteNotificationCampaign.MIN_REPEAT_INTERVAL_MS,
            RemoteNotificationCampaign.MAX_REPEAT_INTERVAL_MS,
        ),
        ctaType = NotificationCtaType.fromRaw(ctaType),
        ctaLabel = ctaLabel.trim(),
        ctaTarget = ctaTarget.trim(),
        targetVersionName = targetVersionName.trim(),
        targetVersionCode = targetVersionCode.toInt().coerceIn(0, 1_000_000),
        hideIfUpToDate = hideIfUpToDate,
        active = active,
        stopped = stopped,
        startsAtMs = startsAtMs.coerceAtLeast(0L),
        endsAtMs = endsAtMs.coerceAtLeast(0L),
        createdBy = createdBy,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    fun toCreateMap(docId: String, adminEmail: String): Map<String, Any> {
        val now = System.currentTimeMillis()
        val safeEnd = if (endsAtMs > 0L && endsAtMs > startsAtMs) endsAtMs else 0L
        return mapOf(
            "notificationId" to docId,
            "title" to title.trim().take(80),
            "message" to message.trim().take(300),
            "updateDetails" to updateDetails.trim().take(280),
            "severity" to RemoteNotificationSeverity.fromRaw(severity).name,
            "stylePreset" to NotificationStylePreset.fromRaw(stylePreset).name,
            "audience" to NotificationAudience.fromRaw(audience).name,
            "targetUserId" to targetUserId.trim().take(128),
            "targetUserHandle" to targetUserHandle.trim().take(40),
            "durationMs" to durationMs.coerceIn(
                RemoteNotificationCampaign.MIN_DURATION_MS,
                RemoteNotificationCampaign.MAX_DURATION_MS,
            ),
            "persistent" to persistent,
            "allowInFullscreenPlayer" to allowInFullscreenPlayer,
            "repeatCount" to repeatCount.coerceIn(1L, RemoteNotificationCampaign.MAX_REPEAT_COUNT.toLong()),
            "repeatIntervalMs" to repeatIntervalMs.coerceIn(
                RemoteNotificationCampaign.MIN_REPEAT_INTERVAL_MS,
                RemoteNotificationCampaign.MAX_REPEAT_INTERVAL_MS,
            ),
            "ctaType" to NotificationCtaType.fromRaw(ctaType).name,
            "ctaLabel" to ctaLabel.trim().take(28),
            "ctaTarget" to ctaTarget.trim().take(400),
            "targetVersionName" to targetVersionName.trim().take(24),
            "targetVersionCode" to targetVersionCode.coerceIn(0L, 1_000_000L),
            "hideIfUpToDate" to hideIfUpToDate,
            "active" to active,
            "stopped" to stopped,
            "startsAtMs" to startsAtMs.coerceAtLeast(0L),
            "endsAtMs" to safeEnd,
            "createdBy" to adminEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
            "createdAtMs" to now,
            "updatedAtMs" to now,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }

    companion object {
        fun fromDomain(
            campaign: RemoteNotificationCampaign,
            docId: String,
            adminEmail: String,
        ): RemoteNotificationCampaignDoc {
            val now = System.currentTimeMillis()
            return RemoteNotificationCampaignDoc(
                notificationId = docId,
                title = campaign.title.trim().take(80),
                message = campaign.message.trim().take(300),
                updateDetails = campaign.updateDetails.trim().take(280),
                severity = campaign.severity.name,
                stylePreset = campaign.stylePreset.name,
                audience = campaign.audience.name,
                targetUserId = campaign.targetUserId.trim().take(128),
                targetUserHandle = campaign.targetUserHandle.trim().take(40),
                durationMs = campaign.durationMs.coerceIn(
                    RemoteNotificationCampaign.MIN_DURATION_MS,
                    RemoteNotificationCampaign.MAX_DURATION_MS,
                ),
                persistent = campaign.persistent,
                allowInFullscreenPlayer = campaign.allowInFullscreenPlayer,
                repeatCount = campaign.repeatCount.toLong()
                    .coerceIn(1L, RemoteNotificationCampaign.MAX_REPEAT_COUNT.toLong()),
                repeatIntervalMs = campaign.repeatIntervalMs.coerceIn(
                    RemoteNotificationCampaign.MIN_REPEAT_INTERVAL_MS,
                    RemoteNotificationCampaign.MAX_REPEAT_INTERVAL_MS,
                ),
                ctaType = campaign.ctaType.name,
                ctaLabel = campaign.ctaLabel.trim().take(28),
                ctaTarget = campaign.ctaTarget.trim().take(400),
                targetVersionName = campaign.targetVersionName.trim().take(24),
                targetVersionCode = campaign.targetVersionCode.toLong().coerceIn(0L, 1_000_000L),
                hideIfUpToDate = campaign.hideIfUpToDate,
                active = campaign.active,
                stopped = campaign.stopped,
                startsAtMs = campaign.startsAtMs.coerceAtLeast(0L),
                endsAtMs = campaign.endsAtMs.coerceAtLeast(0L),
                createdBy = adminEmail.take(128).ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL },
                createdAtMs = now,
                updatedAtMs = now,
            )
        }
    }
}

/**
 * Real-time repository for admin-dispatched broadcast and direct in-app notifications.
 *
 * Security separation:
 * - Public broadcasts live in `/broadcast_notifications/{id}` (read: public, write: canManageEvents).
 * - Targeted direct notifications live in `/users/{uid}/direct_notifications/{id}` (read: owner or staff).
 * - Admin history mirrors metadata in `/admin_notification_log/{id}` (read/write: canManageEvents).
 */
class AdminNotificationsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private val sharedScope = CoroutineScope(SupervisorJob() + AppDispatchers.io)

    private fun parseCampaignSnapshot(snap: QuerySnapshot): List<RemoteNotificationCampaign> =
        snap.documents
            .mapNotNull { doc ->
                runCatching {
                    doc.toObject(
                        RemoteNotificationCampaignDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )?.toDomain()?.let { domain ->
                        if (domain.notificationId.isBlank()) {
                            domain.copy(notificationId = doc.id)
                        } else {
                            domain
                        }
                    }
                }.getOrNull()
            }
            .filter { it.notificationId.isNotBlank() }
            .distinctBy { it.notificationId }

    private val sharedBroadcastFlow: Flow<List<RemoteNotificationCampaign>> by lazy {
        flow {
            val query = db.collection(BROADCAST_COLLECTION)
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(25L)
            emitAll(
                query.snapshots()
                    .map(::parseCampaignSnapshot)
                    .catch { emit(emptyList()) },
            )
        }.shareIn(
            scope = sharedScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
            replay = 1,
        )
    }

    fun observeBroadcastNotifications(): Flow<List<RemoteNotificationCampaign>> = sharedBroadcastFlow

    fun observeDirectNotificationsForUser(userId: String): Flow<List<RemoteNotificationCampaign>> {
        val cleanUid = userId.trim()
        if (cleanUid.isEmpty() || cleanUid == "guest") return flowOf(emptyList())
        val safeUid = sanitizeFirestoreDocId(cleanUid)
        return flow {
            val query = db.collection("users")
                .document(safeUid)
                .collection(DIRECT_SUBCOLLECTION)
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(20L)
            emitAll(
                query.snapshots()
                    .map(::parseCampaignSnapshot)
                    .catch { emit(emptyList()) },
            )
        }
    }

    fun observeAdminNotificationLog(limitCount: Long = 50L): Flow<List<RemoteNotificationCampaign>> = flow {
        val query = db.collection(ADMIN_LOG_COLLECTION)
            .orderBy("createdAtMs", Query.Direction.DESCENDING)
            .limit(limitCount)
        emitAll(
            query.snapshots()
                .map(::parseCampaignSnapshot)
                .catch { emit(emptyList()) },
        )
    }

    suspend fun sendNotificationCampaign(campaign: RemoteNotificationCampaign): Result<RemoteNotificationCampaign> {
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (auth.currentUser == null || !access.canManageEvents) {
                return Result.failure(SecurityException("Sin permisos para enviar notificaciones."))
            }
            val cleanMsg = campaign.message.trim()
            require(cleanMsg.isNotEmpty()) { "Escribe el mensaje de la notificación." }
            val safeCtaTarget = when (campaign.ctaType) {
                NotificationCtaType.EXTERNAL_URL -> {
                    val valid = UrlSecurity.validatePublicHttpsUrl(campaign.ctaTarget)
                        ?: return Result.failure(IllegalArgumentException("El enlace debe ser una URL pública https:// válida."))
                    valid.take(400)
                }
                NotificationCtaType.ANIME -> {
                    val slug = UrlSecurity.sanitizeSlug(campaign.ctaTarget)
                        ?: return Result.failure(IllegalArgumentException("Indica un slug válido de anime."))
                    slug.take(160)
                }
                else -> ""
            }
            if (campaign.audience == NotificationAudience.SPECIFIC_USER) {
                val uid = campaign.targetUserId.trim()
                require(uid.isNotEmpty() && uid != "guest") {
                    "Selecciona un usuario registrado válido."
                }
            }
            if (campaign.endsAtMs > 0L && campaign.startsAtMs > 0L && campaign.endsAtMs <= campaign.startsAtMs) {
                return Result.failure(IllegalArgumentException("La expiración debe ser posterior al inicio."))
            }

            val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
            val docId = sanitizeFirestoreDocId("ntf_${System.currentTimeMillis()}_$suffix")
            val adminEmail = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }
            val normalized = campaign.copy(
                notificationId = docId,
                ctaTarget = safeCtaTarget,
                targetUserId = if (campaign.isDirect) sanitizeFirestoreDocId(campaign.targetUserId.trim()) else "",
                targetUserHandle = if (campaign.isDirect) campaign.targetUserHandle.trim().take(40) else "",
                active = true,
                stopped = false,
            )
            val doc = RemoteNotificationCampaignDoc.fromDomain(normalized, docId, adminEmail)
            val payload = doc.toCreateMap(docId, adminEmail)

            val batch = db.batch()
            if (normalized.isDirect) {
                val targetRef = db.collection("users")
                    .document(normalized.targetUserId)
                    .collection(DIRECT_SUBCOLLECTION)
                    .document(docId)
                batch.set(targetRef, payload)
            } else {
                val broadcastRef = db.collection(BROADCAST_COLLECTION).document(docId)
                batch.set(broadcastRef, payload)
            }
            val logRef = db.collection(ADMIN_LOG_COLLECTION).document(docId)
            batch.set(logRef, payload)
            batch.commit().await()

            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = if (normalized.isDirect) "NOTIF_DIRECT" else "NOTIF_BROADCAST",
                targetId = if (normalized.isDirect) normalized.targetUserId else normalized.audience.name,
                summary = "Notificación enviada (x${normalized.repeatCount}): ${normalized.title.ifBlank { normalized.message.take(40) }}",
            )
            Result.success(doc.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, BROADCAST_COLLECTION)
            Result.failure(e)
        }
    }

    suspend fun stopNotificationCampaign(campaign: RemoteNotificationCampaign): Result<Unit> {
        val docId = sanitizeFirestoreDocId(campaign.notificationId)
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (auth.currentUser == null || !access.canManageEvents) {
                return Result.failure(SecurityException("Sin permisos para detener notificaciones."))
            }
            val patch = mapOf(
                "active" to false,
                "stopped" to true,
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val batch = db.batch()
            if (campaign.isDirect && campaign.targetUserId.isNotBlank()) {
                val directRef = db.collection("users")
                    .document(sanitizeFirestoreDocId(campaign.targetUserId))
                    .collection(DIRECT_SUBCOLLECTION)
                    .document(docId)
                batch.update(directRef, patch)
            } else {
                val broadcastRef = db.collection(BROADCAST_COLLECTION).document(docId)
                batch.update(broadcastRef, patch)
            }
            val logRef = db.collection(ADMIN_LOG_COLLECTION).document(docId)
            batch.update(logRef, patch)
            batch.commit().await()
            writeAdminAuditLog(db, auth, "NOTIF_STOP", docId, "Campaña de notificación detenida.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$ADMIN_LOG_COLLECTION/$docId")
            Result.failure(e)
        }
    }

    suspend fun deleteNotificationCampaign(campaign: RemoteNotificationCampaign): Result<Unit> {
        val docId = sanitizeFirestoreDocId(campaign.notificationId)
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (auth.currentUser == null || !access.canManageEvents) {
                return Result.failure(SecurityException("Sin permisos para eliminar notificaciones."))
            }
            val batch = db.batch()
            if (campaign.isDirect && campaign.targetUserId.isNotBlank()) {
                val directRef = db.collection("users")
                    .document(sanitizeFirestoreDocId(campaign.targetUserId))
                    .collection(DIRECT_SUBCOLLECTION)
                    .document(docId)
                batch.delete(directRef)
            } else {
                val broadcastRef = db.collection(BROADCAST_COLLECTION).document(docId)
                batch.delete(broadcastRef)
            }
            val logRef = db.collection(ADMIN_LOG_COLLECTION).document(docId)
            batch.delete(logRef)
            batch.commit().await()
            writeAdminAuditLog(db, auth, "NOTIF_DELETE", docId, "Campaña de notificación eliminada.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$ADMIN_LOG_COLLECTION/$docId")
            Result.failure(e)
        }
    }

    companion object {
        const val BROADCAST_COLLECTION = "broadcast_notifications"
        const val DIRECT_SUBCOLLECTION = "direct_notifications"
        const val ADMIN_LOG_COLLECTION = "admin_notification_log"
    }
}
