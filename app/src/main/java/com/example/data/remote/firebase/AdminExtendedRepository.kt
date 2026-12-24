package com.example.data.remote.firebase

import android.util.Log
import com.example.domain.model.AccountPointsBreakdown
import com.example.domain.model.AdminAccessPolicy
import com.example.domain.model.AdminRoleTemplate
import com.example.domain.model.AdminSecurityAlert
import com.example.domain.model.AlertSeverity
import com.example.domain.model.CodeRedemption
import com.example.domain.model.EconomyConfig
import com.example.domain.model.ModerationNoteKind
import com.example.domain.model.RedeemCode
import com.example.domain.model.SecurityAlertCategory
import com.example.domain.model.UserWarningRecord
import com.example.domain.model.WarningSeverity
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
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AdminExtendedRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    // -------------------------------------------------------------------------
    // Role Templates (Super Admin only)
    // -------------------------------------------------------------------------

    fun observeRoleTemplates(): Flow<List<AdminRoleTemplate>> = callbackFlow {
        val reg = db.collection("admin_role_templates")
            .orderBy("updatedAtMs", Query.Direction.DESCENDING)
            .limit(60)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Role templates listen error: ${error.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(AdminRoleTemplateDoc::class.java)?.copy(templateId = doc.id)?.toDomain()
                    }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun upsertRoleTemplate(template: AdminRoleTemplate): Result<AdminRoleTemplate> {
        val rawId = template.templateId.ifBlank {
            "tpl_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
        }
        val docId = sanitizeFirestoreDocId(rawId)
        val docRef = db.collection("admin_role_templates").document(docId)
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (!access.isSuperAdmin) {
                return Result.failure(SecurityException("Solo el Super Admin puede gestionar plantillas de rol."))
            }
            val actor = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }
            val exists = docRef.get().await().exists()
            val doc = AdminRoleTemplateDoc.fromDomain(template, docId, actor)
            if (exists) {
                docRef.update(doc.toWriteMap(actor, isCreate = false)).await()
            } else {
                docRef.set(doc.toWriteMap(actor, isCreate = true)).await()
            }
            writeAdminAuditLog(db, auth, "ROLE_TEMPLATE_UPSERT", docId, "Plantilla '${doc.name}' guardada.")
            Result.success(doc.toDomain())
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteRoleTemplate(templateId: String): Result<Unit> {
        val docId = sanitizeFirestoreDocId(templateId)
        val docRef = db.collection("admin_role_templates").document(docId)
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (!access.isSuperAdmin) {
                return Result.failure(SecurityException("Solo el Super Admin puede eliminar plantillas de rol."))
            }
            docRef.delete().await()
            writeAdminAuditLog(db, auth, "ROLE_TEMPLATE_DELETE", docId, "Plantilla eliminada.")
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // User Warnings & Internal Staff Notes
    // -------------------------------------------------------------------------

    fun observeAllUserWarnings(): Flow<List<UserWarningRecord>> = callbackFlow {
        val reg = db.collection("user_warnings")
            .orderBy("createdAtMs", Query.Direction.DESCENDING)
            .limit(200)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Warnings listen error: ${error.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(UserWarningDoc::class.java)?.copy(warningId = doc.id)?.toDomain()
                    }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createUserWarningOrNote(
        targetUserId: String,
        kind: ModerationNoteKind,
        severity: WarningSeverity,
        message: String,
    ): Result<UserWarningRecord> {
        val uid = sanitizeFirestoreDocId(targetUserId.trim())
        if (uid.isBlank() || uid == "guest") {
            return Result.failure(IllegalArgumentException("UID de usuario inválido."))
        }
        val cleanMessage = message.trim()
        if (cleanMessage.length < 2) {
            return Result.failure(IllegalArgumentException("Escribe un mensaje descriptivo."))
        }
        val docId = sanitizeFirestoreDocId("wrn_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(6)}")
        val docRef = db.collection("user_warnings").document(docId)
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (!access.canModerateUsers) {
                return Result.failure(SecurityException("Sin permisos para emitir advertencias o notas."))
            }
            if (!access.isSuperAdmin && uid == auth.currentUser?.uid) {
                return Result.failure(SecurityException("No puedes emitir advertencias sobre tu propia cuenta."))
            }
            if (!access.isSuperAdmin) {
                val targetRoleSnap = runCatching { db.collection("admin_roles").document(uid).get().await() }.getOrNull()
                val targetRole = if (targetRoleSnap?.exists() == true) {
                    targetRoleSnap.toObject(AdminRoleDoc::class.java)?.copy(userId = targetRoleSnap.id)?.toDomain()
                } else {
                    null
                }
                if (!access.canModerateTarget(targetRole = targetRole)) {
                    return Result.failure(SecurityException("Tu rango no puede advertir a una cuenta de rango igual o superior."))
                }
            }
            val actor = access.actorEmail.ifBlank { auth.currentUser?.uid.orEmpty() }
            val doc = UserWarningDoc(
                warningId = docId,
                targetUserId = uid,
                kind = kind.name,
                severity = severity.name,
                message = cleanMessage.take(400),
                createdBy = actor,
                active = true,
                createdAtMs = System.currentTimeMillis(),
            )
            docRef.set(doc.toCreateMap(actor)).await()
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = if (kind == ModerationNoteKind.WARNING) "USER_WARNING" else "USER_INTERNAL_NOTE",
                targetId = uid,
                summary = "${kind.label} (${severity.label}): ${cleanMessage.take(120)}",
            )
            Result.success(doc.toDomain())
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun setWarningActive(warningId: String, active: Boolean): Result<Unit> {
        val docId = sanitizeFirestoreDocId(warningId)
        val docRef = db.collection("user_warnings").document(docId)
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (!access.canModerateUsers) {
                return Result.failure(SecurityException("Sin permisos para actualizar advertencias."))
            }
            if (!access.isSuperAdmin) {
                val warnSnap = docRef.get().await()
                val targetUid = warnSnap.getString("targetUserId").orEmpty()
                if (targetUid.isNotBlank()) {
                    val targetRoleSnap = runCatching { db.collection("admin_roles").document(targetUid).get().await() }.getOrNull()
                    val targetRole = if (targetRoleSnap?.exists() == true) {
                        targetRoleSnap.toObject(AdminRoleDoc::class.java)?.copy(userId = targetRoleSnap.id)?.toDomain()
                    } else {
                        null
                    }
                    if (!access.canModerateTarget(targetRole = targetRole, isTargetSelf = targetUid == auth.currentUser?.uid)) {
                        return Result.failure(SecurityException("Tu rango no puede modificar advertencias de una cuenta igual o superior."))
                    }
                }
            }
            docRef.update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            writeAdminAuditLog(db, auth, "USER_WARNING_STATE", docId, if (active) "Advertencia reactivada." else "Advertencia archivada.")
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Redeem Codes & Atomic User Redemption
    // -------------------------------------------------------------------------

    fun observeRedeemCodes(): Flow<List<RedeemCode>> = callbackFlow {
        val reg = db.collection("redeem_codes")
            .orderBy("updatedAtMs", Query.Direction.DESCENDING)
            .limit(120)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Redeem codes listen error: ${error.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(RedeemCodeDoc::class.java)?.copy(code = doc.id)?.toDomain()
                    }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeRecentRedemptions(): Flow<List<CodeRedemption>> = callbackFlow {
        val reg = db.collection("code_redemptions")
            .orderBy("redeemedAtMs", Query.Direction.DESCENDING)
            .limit(150)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Code redemptions listen error: ${error.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(CodeRedemptionDoc::class.java)?.copy(redemptionId = doc.id)?.toDomain()
                    }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeOwnRedemptions(userId: String): Flow<List<CodeRedemption>> = callbackFlow {
        if (userId.isBlank() || userId == "guest") {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("code_redemptions")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Own redemptions listen error: ${error.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(CodeRedemptionDoc::class.java)?.copy(redemptionId = doc.id)?.toDomain()
                    }.getOrNull()
                }.orEmpty().sortedByDescending { it.redeemedAtMs }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun upsertRedeemCode(codeModel: RedeemCode): Result<RedeemCode> {
        val normalized = normalizeRedeemCode(codeModel.code)
        if (normalized.length < 4) {
            return Result.failure(IllegalArgumentException("El código debe tener al menos 4 caracteres (A-Z, 0-9, - o _)."))
        }
        val docRef = db.collection("redeem_codes").document(normalized)
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (!access.canGrantRewards) {
                return Result.failure(SecurityException("Sin permisos para gestionar códigos de canje."))
            }
            val actor = access.actorEmail.ifBlank { auth.currentUser?.uid.orEmpty() }
            val exists = docRef.get().await().exists()
            val doc = RedeemCodeDoc(
                code = normalized,
                label = codeModel.label.ifBlank { normalized },
                bonusPoints = codeModel.bonusPoints.toLong().coerceIn(0L, 100_000L),
                itemIds = codeModel.itemIds.filter { it.isNotBlank() }.distinct().take(20),
                maxUses = codeModel.maxUses.toLong().coerceIn(0L, 1_000_000L),
                usedCount = codeModel.usedCount.toLong().coerceAtLeast(0L),
                expiresAtMs = codeModel.expiresAtMs.coerceAtLeast(0L),
                active = codeModel.active,
                createdBy = actor,
                updatedAtMs = System.currentTimeMillis(),
            )
            if (exists) {
                docRef.update(doc.toUpdateMap()).await()
            } else {
                docRef.set(doc.toCreateMap(actor)).await()
            }
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = if (exists) "REDEEM_CODE_UPDATE" else "REDEEM_CODE_CREATE",
                targetId = normalized,
                summary = "Código $normalized: +${doc.bonusPoints} pts, ${doc.itemIds.size} ítems, límite=${doc.maxUses}.",
            )
            Result.success(doc.toDomain())
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteRedeemCode(code: String): Result<Unit> {
        val normalized = normalizeRedeemCode(code)
        val docRef = db.collection("redeem_codes").document(normalized)
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (!access.canGrantRewards) {
                return Result.failure(SecurityException("Sin permisos para eliminar códigos de canje."))
            }
            docRef.delete().await()
            writeAdminAuditLog(db, auth, "REDEEM_CODE_DELETE", normalized, "Código $normalized eliminado.")
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun redeemCodeTransaction(
        rawCode: String,
        userHandle: String = "",
    ): Result<CodeRedemption> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Inicia sesión con Google para canjear códigos."))
        val uid = user.uid
        val code = normalizeRedeemCode(rawCode)
        if (code.length < 4) {
            return Result.failure(IllegalArgumentException("Ingresa un código válido (mínimo 4 caracteres)."))
        }
        val codeRef = db.collection("redeem_codes").document(code)
        val redemptionId = "${code}_${uid}"
        val redemptionRef = db.collection("code_redemptions").document(redemptionId)
        val walletRef = db.collection("users").document(uid).collection("store_wallet").document("state")
        return try {
            val redemption = db.runTransaction { tx ->
                val codeSnap = tx.get(codeRef)
                if (!codeSnap.exists()) {
                    throw IllegalArgumentException("El código '$code' no existe.")
                }
                val alreadyUsedSnap = tx.get(redemptionRef)
                if (alreadyUsedSnap.exists()) {
                    throw IllegalStateException("Ya canjeaste este código anteriormente.")
                }
                val codeDoc = codeSnap.toObject(RedeemCodeDoc::class.java)
                    ?: throw IllegalArgumentException("No se pudo leer el código.")
                val nowMs = System.currentTimeMillis()
                if (!codeDoc.active) {
                    throw IllegalStateException("Este código está pausado actualmente.")
                }
                if (codeDoc.expiresAtMs > 0L && nowMs >= codeDoc.expiresAtMs) {
                    throw IllegalStateException("Este código ya expiró.")
                }
                if (codeDoc.maxUses > 0L && codeDoc.usedCount >= codeDoc.maxUses) {
                    throw IllegalStateException("Este código alcanzó el límite máximo de usos.")
                }
                val walletSnap = if (codeDoc.itemIds.isNotEmpty()) tx.get(walletRef) else null
                val cleanItems = codeDoc.itemIds.filter { it.isNotBlank() }.distinct().take(20)
                val redemptionMap = mutableMapOf<String, Any>(
                    "redemptionId" to redemptionId,
                    "code" to code,
                    "userId" to uid,
                    "bonusPoints" to codeDoc.bonusPoints.coerceIn(0L, 100_000L),
                    "itemIds" to cleanItems,
                    "redeemedAtMs" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (userHandle.isNotBlank()) {
                    redemptionMap["userHandle"] = userHandle.trim().take(40)
                }
                tx.set(redemptionRef, redemptionMap)
                tx.update(
                    codeRef,
                    mapOf(
                        "usedCount" to (codeDoc.usedCount + 1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                if (cleanItems.isNotEmpty()) {
                    if (walletSnap?.exists() == true) {
                        @Suppress("UNCHECKED_CAST")
                        val existingOwned = (walletSnap.get("ownedItemIds") as? List<String>).orEmpty()
                        val mergedOwned = (existingOwned + cleanItems).distinct().take(300)
                        tx.update(
                            walletRef,
                            mapOf(
                                "ownedItemIds" to mergedOwned,
                                "updatedAtMs" to nowMs,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    } else {
                        tx.set(
                            walletRef,
                            mapOf(
                                "userId" to uid,
                                "ownedItemIds" to cleanItems,
                                "spentPoints" to 0L,
                                "updatedAtMs" to nowMs,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                }
                CodeRedemption(
                    redemptionId = redemptionId,
                    code = code,
                    userId = uid,
                    userHandle = userHandle,
                    bonusPoints = codeDoc.bonusPoints.toInt().coerceIn(0, 100_000),
                    itemIds = cleanItems,
                    redeemedAtMs = nowMs,
                )
            }.await()
            Result.success(redemption)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: IllegalStateException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, redemptionRef.path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Security Alerts & Account Points Breakdown
    // -------------------------------------------------------------------------

    fun observeSecurityAlerts(): Flow<List<AdminSecurityAlert>> = callbackFlow {
        val reg = db.collection("admin_security_alerts")
            .orderBy("createdAtMs", Query.Direction.DESCENDING)
            .limit(150)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Security alerts listen error: ${error.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(AdminSecurityAlertDoc::class.java)?.copy(alertId = doc.id)?.toDomain()
                    }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun acknowledgeSecurityAlert(alertId: String, acknowledged: Boolean = true): Result<Unit> {
        val docId = sanitizeFirestoreDocId(alertId)
        val docRef = db.collection("admin_security_alerts").document(docId)
        return try {
            val access = resolveAdminAccessState(db, auth)
            if (!access.canViewAuditLogs) {
                return Result.failure(SecurityException("Sin permisos para gestionar alertas de seguridad."))
            }
            val actor = access.actorEmail.ifBlank { auth.currentUser?.uid.orEmpty() }
            docRef.update(
                mapOf(
                    "acknowledged" to acknowledged,
                    "acknowledgedBy" to actor.take(128),
                    "acknowledgedAtMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun emitSecurityAlert(
        category: SecurityAlertCategory,
        severity: AlertSeverity,
        title: String,
        summary: String,
        targetId: String = "",
    ) {
        writeSecurityAlert(db, auth, category, severity, title, summary, targetId)
    }

    suspend fun fetchAccountPointsBreakdown(
        targetUserId: String,
        economyConfig: EconomyConfig,
    ): AccountPointsBreakdown {
        val uid = sanitizeFirestoreDocId(targetUserId.trim())
        if (uid.isBlank() || uid == "guest") {
            return AccountPointsBreakdown(userId = uid, errorMessage = "Cuenta sin UID sincronizado.")
        }
        return try {
            val readErrors = mutableListOf<String>()
            val walletSnap = try {
                db.collection("users").document(uid).collection("store_wallet").document("state").get().await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                readErrors.add("billetera")
                Log.w(TAG, "Breakdown wallet read failed for $uid: ${e.message}")
                null
            }
            val claimsSnap = try {
                db.collection("users").document(uid).collection("point_claims").document("state").get().await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                readErrors.add("actividad")
                Log.w(TAG, "Breakdown claims read failed for $uid: ${e.message}")
                null
            }
            val grantSnap = try {
                db.collection("admin_grants").document(uid).get().await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                readErrors.add("ajustes admin")
                Log.w(TAG, "Breakdown grants read failed for $uid: ${e.message}")
                null
            }
            val redemptionsSnap = try {
                db.collection("code_redemptions").whereEqualTo("userId", uid).get().await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                readErrors.add("códigos")
                Log.w(TAG, "Breakdown redemptions read failed for $uid: ${e.message}")
                null
            }

            val spent = walletSnap?.getLong("spentPoints")?.toInt()?.coerceAtLeast(0) ?: 0
            @Suppress("UNCHECKED_CAST")
            val ownedCount = (walletSnap?.get("ownedItemIds") as? List<String>)?.size ?: 0
            val activity = claimsSnap?.let { snap ->
                val life = snap.getLong("lifetimeEarnedPoints")?.toInt() ?: 0
                if (life > 0) {
                    life
                } else {
                    val eps = (snap.get("claimedEpisodeKeys") as? List<*>)?.size ?: 0
                    val comps = (snap.get("claimedCompletedSlugs") as? List<*>)?.size ?: 0
                    val saves = (snap.get("claimedSavedSlugs") as? List<*>)?.size ?: 0
                    eps * economyConfig.pointsPerEpisode +
                        comps * economyConfig.pointsPerCompletedTitle +
                        saves * economyConfig.pointsPerSavedTitle
                }
            } ?: 0
            val bonus = grantSnap?.getLong("bonusPoints")?.toInt()?.coerceAtLeast(0) ?: 0
            val penalty = grantSnap?.getLong("penaltyPoints")?.toInt()?.coerceAtLeast(0) ?: 0
            @Suppress("UNCHECKED_CAST")
            val gifted = (grantSnap?.get("giftedItemIds") as? List<String>)?.filter { it.isNotBlank() }?.toSet().orEmpty()
            val redeemedPts = redemptionsSnap?.documents?.sumOf {
                (it.getLong("bonusPoints") ?: 0L).coerceAtLeast(0L)
            }?.toInt() ?: 0

            val partialWarning = if (readErrors.isNotEmpty()) {
                "Lectura incompleta (${readErrors.joinToString(", ")})."
            } else {
                null
            }

            AccountPointsBreakdown(
                userId = uid,
                welcomeBonus = economyConfig.welcomeBonus.coerceAtLeast(0),
                activityEarned = activity.coerceAtLeast(0),
                adminBonusPoints = bonus,
                redeemedBonusPoints = redeemedPts,
                spentPoints = spent,
                penaltyPoints = penalty,
                ownedItemsCount = ownedCount,
                giftedItemIds = gifted,
                isLoading = false,
                errorMessage = partialWarning,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            AccountPointsBreakdown(
                userId = uid,
                welcomeBonus = economyConfig.welcomeBonus.coerceAtLeast(0),
                isLoading = false,
                errorMessage = e.localizedMessage ?: "No se pudo leer el saldo completo.",
            )
        }
    }

    companion object {
        private const val TAG = "AdminExtendedRepo"
    }
}
