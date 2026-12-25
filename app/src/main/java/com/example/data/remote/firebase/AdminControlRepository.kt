package com.example.data.remote.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.domain.model.AdminAccessPolicy
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AdminAuditLogEntry
import com.example.domain.model.AdminIdentityCatalog
import com.example.domain.model.AdminIdentityStyle
import com.example.domain.model.AdminRoleRecord
import com.example.domain.model.AlertSeverity
import com.example.domain.model.BanDurationOption
import com.example.core.network.UrlSecurity
import com.example.domain.model.EconomyConfig
import com.example.domain.model.EventCtaType
import com.example.domain.model.EventType
import com.example.domain.model.GlobalEventAnnouncement
import com.example.domain.model.HandleValidator
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.SanctionLevel
import com.example.domain.model.SecurityAlertCategory
import com.example.domain.model.StaffRoleLevel
import com.example.domain.model.StoreCatalogConfig
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.UserAdminGrant
import com.example.domain.model.UserBanRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.example.core.concurrency.AppDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await

internal suspend fun resolveAdminAccessState(
    db: FirebaseFirestore,
    auth: FirebaseAuth,
): AdminAccessState {
    val user = auth.currentUser ?: return AdminAccessState()
    val email = user.email.orEmpty()
    val isSuper = AdminAccessPolicy.isDeveloperAdmin(email, user.isEmailVerified)
    if (isSuper) {
        return AdminAccessState(
            isSuperAdmin = true,
            delegatedRole = null,
            actorEmail = email,
        )
    }
    val roleSnap = try {
        db.collection("admin_roles").document(sanitizeFirestoreDocId(user.uid)).get().await()
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.w("AdminAccess", "Failed to read admin role for ${user.uid}: ${e.message}")
        null
    }
    val role = if (roleSnap?.exists() == true) {
        roleSnap.toObject(
            AdminRoleDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )?.toDomain()
    } else {
        null
    }
    return AdminAccessState(
        isSuperAdmin = false,
        delegatedRole = role,
        actorEmail = email.ifBlank { user.uid },
    )
}

internal suspend fun writeAdminAuditLog(
    db: FirebaseFirestore,
    auth: FirebaseAuth,
    action: String,
    targetId: String,
    summary: String,
) {
    val user = auth.currentUser ?: return
    val now = System.currentTimeMillis()
    val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
    val docId = sanitizeFirestoreDocId("log_${now}_${action.lowercase()}_$suffix")
    val entry = AdminAuditLogDoc(
        logId = docId,
        actorUid = user.uid,
        actorEmail = user.email.orEmpty().ifBlank { user.uid },
        action = action.take(40),
        targetId = targetId.take(128),
        summary = summary.take(240),
        createdAtMs = now,
    )
    try {
        db.collection("admin_audit_logs").document(docId).set(entry.toCreateMap(docId)).await()
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.w("AdminAudit", "Failed to write audit log ($action): ${e.message}")
    }
}

internal suspend fun writeSecurityAlert(
    db: FirebaseFirestore,
    auth: FirebaseAuth,
    category: SecurityAlertCategory,
    severity: AlertSeverity,
    title: String,
    summary: String,
    targetId: String = "",
) {
    val user = auth.currentUser ?: return
    val now = System.currentTimeMillis()
    val suffix = UUID.randomUUID().toString().replace("-", "").take(8)
    val docId = sanitizeFirestoreDocId("alt_${now}_$suffix")
    val doc = AdminSecurityAlertDoc(
        alertId = docId,
        category = category.name,
        severity = severity.name,
        title = title.take(80),
        summary = summary.take(280),
        actorUid = user.uid,
        targetId = targetId.take(128),
        acknowledged = false,
        createdAtMs = now,
    )
    try {
        db.collection("admin_security_alerts").document(docId).set(doc.toCreateMap()).await()
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Log.w("AdminAlerts", "Failed to write security alert (${category.name}): ${e.message}")
    }
}

class AdminControlRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private suspend fun requireCapability(
        deniedMessage: String,
        predicate: (AdminAccessState) -> Boolean,
    ): AdminAccessState {
        if (auth.currentUser == null) {
            throw IllegalStateException("Inicia sesión con una cuenta autorizada.")
        }
        val state = resolveAdminAccessState(db, auth)
        if (!predicate(state)) {
            throw SecurityException(deniedMessage)
        }
        return state
    }

    fun observeOwnAdminAccessState(userId: String): Flow<AdminAccessState> = flow {
        val currentUser = auth.currentUser
        if (userId.isBlank() || userId == "guest" || currentUser == null) {
            emit(AdminAccessState())
            return@flow
        }
        val email = currentUser.email.orEmpty()
        if (AdminAccessPolicy.isDeveloperAdmin(email, currentUser.isEmailVerified)) {
            emit(AdminAccessState(isSuperAdmin = true, actorEmail = email))
            return@flow
        }
        val docRef = db.collection("admin_roles").document(sanitizeFirestoreDocId(userId))
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    val role = if (snap.exists()) {
                        snap.toObject(
                            AdminRoleDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )?.toDomain()
                    } else {
                        null
                    }
                    AdminAccessState(
                        isSuperAdmin = false,
                        delegatedRole = role,
                        actorEmail = email.ifBlank { userId },
                    )
                }
                .catch {
                    emit(AdminAccessState(isSuperAdmin = false, delegatedRole = null, actorEmail = email))
                },
        )
    }

    fun observeStoreCatalogConfig(): Flow<CommunityLoadState<StoreCatalogConfig>> = flow {
        val docRef = db.collection("store_config").document(StoreCatalogConfig.CONFIG_DOC_ID)
        emitAll(
            docRef.snapshots()
                .map<DocumentSnapshot, CommunityLoadState<StoreCatalogConfig>> { snap ->
                    val cfg = if (snap.exists()) {
                        snap.toObject(
                            StoreCatalogConfigDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )?.toDomain() ?: StoreCatalogConfig()
                    } else {
                        StoreCatalogConfig()
                    }
                    CommunityLoadState.Success(cfg)
                }
                .catch { error ->
                    val fe = unwrapFirestoreError(error, OperationType.GET, docRef.path)
                    emit(CommunityLoadState.Error(fe.localizedMessage ?: "Error al cargar configuración de tienda."))
                },
        )
    }

    private val sharedStreamScope = CoroutineScope(SupervisorJob() + AppDispatchers.io)

    private val sharedEconomyConfigFlow: Flow<CommunityLoadState<EconomyConfig>> by lazy {
        flow {
            val docRef = db.collection("app_config").document(EconomyConfig.DOC_ID)
            emitAll(
                docRef.snapshots()
                    .map<DocumentSnapshot, CommunityLoadState<EconomyConfig>> { snap ->
                        val cfg = if (snap.exists()) {
                            snap.toObject(
                                EconomyConfigDoc::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                            )?.toDomain() ?: EconomyConfig()
                        } else {
                            EconomyConfig()
                        }
                        CommunityLoadState.Success(cfg)
                    }
                    .catch { error ->
                        val fe = unwrapFirestoreError(error, OperationType.GET, docRef.path)
                        emit(CommunityLoadState.Error(fe.localizedMessage ?: "Error al cargar configuración de economía."))
                    },
            )
        }.shareIn(
            scope = sharedStreamScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
            replay = 1,
        )
    }

    fun observeEconomyConfig(): Flow<CommunityLoadState<EconomyConfig>> = sharedEconomyConfigFlow

    suspend fun saveEconomyConfig(config: EconomyConfig): Result<EconomyConfig> {
        val docRef = db.collection("app_config").document(EconomyConfig.DOC_ID)
        return try {
            val access = requireCapability("No tienes permiso para modificar parámetros de economía.") {
                it.canManageEconomy
            }
            val actor = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }
            val snap = docRef.get().await()
            val doc = EconomyConfigDoc.fromDomain(config, actor)
            if (snap.exists()) {
                docRef.update(doc.toUpdateMap(actor)).await()
            } else {
                docRef.set(doc.toCreateMap(actor)).await()
            }
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = "ECONOMY_UPDATE",
                targetId = EconomyConfig.DOC_ID,
                summary = "Economía actualizada: ep=${doc.pointsPerEpisode}, comp=${doc.pointsPerCompletedTitle}, cap=${doc.dailyEarnedCap}/día.",
            )
            Result.success(doc.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    private val sharedGlobalEventsFlow: Flow<CommunityLoadState<List<GlobalEventAnnouncement>>> by lazy {
        flow {
            val query = db.collection("global_events")
                .orderBy("updatedAtMs", Query.Direction.DESCENDING)
                .limit(60L)
            emitAll(
                query.snapshots()
                    .map<com.google.firebase.firestore.QuerySnapshot, CommunityLoadState<List<GlobalEventAnnouncement>>> { snap ->
                        val items = snap.toObjects(
                            GlobalEventAnnouncementDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ).map { it.toDomain() }
                        CommunityLoadState.Success(items)
                    }
                    .catch { error ->
                        val fe = unwrapFirestoreError(error, OperationType.LIST, "global_events")
                        emit(CommunityLoadState.Error(fe.localizedMessage ?: "No se pudieron cargar los eventos globales."))
                    },
            )
        }.shareIn(
            scope = sharedStreamScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
            replay = 1,
        )
    }

    fun observeGlobalEvents(limitCount: Long = 50L): Flow<CommunityLoadState<List<GlobalEventAnnouncement>>> =
        sharedGlobalEventsFlow.map { state ->
            if (state is CommunityLoadState.Success) {
                CommunityLoadState.Success(state.data.take(limitCount.toInt().coerceAtLeast(1)))
            } else {
                state
            }
        }

    fun observeOwnAdminGrant(userId: String): Flow<CommunityLoadState<UserAdminGrant?>> = flow {
        if (userId.isBlank() || userId == "guest") {
            emit(CommunityLoadState.Success(null))
            return@flow
        }
        val uid = sanitizeFirestoreDocId(userId)
        val docRef = db.collection("admin_grants").document(uid)
        emitAll(
            docRef.snapshots()
                .map<DocumentSnapshot, CommunityLoadState<UserAdminGrant?>> { snap ->
                    val grant = if (snap.exists()) {
                        snap.toObject(
                            UserAdminGrantDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )?.toDomain()
                    } else {
                        null
                    }
                    CommunityLoadState.Success(grant)
                }
                .catch { error ->
                    val fe = unwrapFirestoreError(error, OperationType.GET, docRef.path)
                    emit(CommunityLoadState.Error(fe.localizedMessage ?: "No se pudieron leer las recompensas."))
                },
        )
    }

    fun observeAllAdminGrants(limitCount: Long = 100L): Flow<CommunityLoadState<List<UserAdminGrant>>> = flow {
        val query = db.collection("admin_grants")
            .orderBy("updatedAtMs", Query.Direction.DESCENDING)
            .limit(limitCount)
        emitAll(
            query.snapshots()
                .map<com.google.firebase.firestore.QuerySnapshot, CommunityLoadState<List<UserAdminGrant>>> { snap ->
                    val items = snap.toObjects(
                        UserAdminGrantDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                    CommunityLoadState.Success(items)
                }
                .catch { error ->
                    val fe = unwrapFirestoreError(error, OperationType.LIST, "admin_grants")
                    emit(CommunityLoadState.Error(fe.localizedMessage ?: "No se pudieron cargar los regalos."))
                },
        )
    }

    fun observeOwnBanRecord(userId: String): Flow<CommunityLoadState<UserBanRecord?>> = flow {
        if (userId.isBlank() || userId == "guest") {
            emit(CommunityLoadState.Success(null))
            return@flow
        }
        val uid = sanitizeFirestoreDocId(userId)
        val docRef = db.collection("user_bans").document(uid)
        emitAll(
            docRef.snapshots()
                .map<DocumentSnapshot, CommunityLoadState<UserBanRecord?>> { snap ->
                    val ban = if (snap.exists()) {
                        snap.toObject(
                            UserBanRecordDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )?.toDomain()
                    } else {
                        null
                    }
                    CommunityLoadState.Success(ban)
                }
                .catch { error ->
                    val fe = unwrapFirestoreError(error, OperationType.GET, docRef.path)
                    emit(CommunityLoadState.Error(fe.localizedMessage ?: "No se pudo verificar estado de cuenta."))
                },
        )
    }

    fun observeAllBanRecords(limitCount: Long = 100L): Flow<CommunityLoadState<List<UserBanRecord>>> = flow {
        val query = db.collection("user_bans")
            .orderBy("updatedAtMs", Query.Direction.DESCENDING)
            .limit(limitCount)
        emitAll(
            query.snapshots()
                .map<com.google.firebase.firestore.QuerySnapshot, CommunityLoadState<List<UserBanRecord>>> { snap ->
                    val items = snap.toObjects(
                        UserBanRecordDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                    CommunityLoadState.Success(items)
                }
                .catch { error ->
                    val fe = unwrapFirestoreError(error, OperationType.LIST, "user_bans")
                    emit(CommunityLoadState.Error(fe.localizedMessage ?: "No se pudo cargar la lista de moderación."))
                },
        )
    }

    fun observeAllAdminRoles(limitCount: Long = 100L): Flow<CommunityLoadState<List<AdminRoleRecord>>> = flow {
        val query = db.collection("admin_roles")
            .orderBy("updatedAtMs", Query.Direction.DESCENDING)
            .limit(limitCount)
        emitAll(
            query.snapshots()
                .map<com.google.firebase.firestore.QuerySnapshot, CommunityLoadState<List<AdminRoleRecord>>> { snap ->
                    val items = snap.toObjects(
                        AdminRoleDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                    CommunityLoadState.Success(items)
                }
                .catch { error ->
                    val fe = unwrapFirestoreError(error, OperationType.LIST, "admin_roles")
                    emit(CommunityLoadState.Error(fe.localizedMessage ?: "No se pudieron cargar los roles."))
                },
        )
    }

    fun observeAuditLogs(limitCount: Long = 80L): Flow<CommunityLoadState<List<AdminAuditLogEntry>>> = flow {
        val query = db.collection("admin_audit_logs")
            .orderBy("createdAtMs", Query.Direction.DESCENDING)
            .limit(limitCount)
        emitAll(
            query.snapshots()
                .map<com.google.firebase.firestore.QuerySnapshot, CommunityLoadState<List<AdminAuditLogEntry>>> { snap ->
                    val items = snap.toObjects(
                        AdminAuditLogDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                    CommunityLoadState.Success(items)
                }
                .catch { error ->
                    val fe = unwrapFirestoreError(error, OperationType.LIST, "admin_audit_logs")
                    emit(CommunityLoadState.Error(fe.localizedMessage ?: "No se pudo cargar el registro de auditoría."))
                },
        )
    }

    suspend fun upsertAdminRole(role: AdminRoleRecord): Result<AdminRoleRecord> {
        val uid = sanitizeFirestoreDocId(role.userId.trim())
        if (role.userId.isBlank() || role.userId == "guest") {
            return Result.failure(IllegalArgumentException("Ingresa un UID de usuario válido."))
        }
        val docRef = db.collection("admin_roles").document(uid)
        return try {
            val access = requireCapability("Solo el Super Admin puede gestionar roles.") { it.canManageRoles }
            if (uid == auth.currentUser?.uid) {
                return Result.failure(IllegalArgumentException("No puedes modificar los permisos del Super Admin."))
            }
            val snap = docRef.get().await()
            val granter = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }
            val normalizedLevel = StaffRoleLevel.normalizeDelegated(role.roleLevel)
            val doc = AdminRoleDoc.fromDomain(role.copy(userId = uid, roleLevel = normalizedLevel), granter)
            if (snap.exists()) {
                docRef.update(doc.toUpdateMap(granter)).await()
            } else {
                docRef.set(doc.toCreateMap(uid, granter)).await()
            }
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = "ROLE_UPSERT",
                targetId = uid,
                summary = "Rol ${doc.displayLabel} (Nv. $normalizedLevel) actualizado (activo=${doc.active}).",
            )
            Result.success(doc.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun revokeAdminRole(targetUserId: String): Result<Unit> {
        val uid = sanitizeFirestoreDocId(targetUserId.trim())
        val docRef = db.collection("admin_roles").document(uid)
        return try {
            requireCapability("Solo el Super Admin puede revocar roles.") { it.canManageRoles }
            docRef.delete().await()
            writeAdminAuditLog(db, auth, "ROLE_REVOKE", uid, "Permisos de administrador delegados revocados.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteAnyStoreItem(itemId: String, isStarterItem: Boolean): Result<Unit> {
        val docId = sanitizeFirestoreDocId(itemId)
        var path = "store_cosmetics/$docId"
        return try {
            val access = requireCapability("Sin permisos para editar el catálogo.") { it.canManageCatalog }
            val adminEmail = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }
            val itemRef = db.collection("store_cosmetics").document(docId)
            if (itemRef.get().await().exists()) {
                itemRef.delete().await()
            }
            if (isStarterItem) {
                val cfgRef = db.collection("store_config").document(StoreCatalogConfig.CONFIG_DOC_ID)
                path = cfgRef.path
                val snap = cfgRef.get().await()
                val currentDeleted = if (snap.exists()) {
                    snap.toObject(StoreCatalogConfigDoc::class.java)?.deletedItemIds.orEmpty()
                } else {
                    emptyList()
                }
                val nextDeleted = (currentDeleted + docId).distinct().take(300)
                val cfgDoc = StoreCatalogConfigDoc(deletedItemIds = nextDeleted, updatedBy = adminEmail)
                if (snap.exists()) {
                    cfgRef.update(cfgDoc.toUpdateMap(adminEmail)).await()
                } else {
                    cfgRef.set(cfgDoc.toCreateMap(adminEmail)).await()
                }
            }
            writeAdminAuditLog(db, auth, "CATALOG_DELETE", docId, "Artículo eliminado del catálogo.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun restoreStarterItems(itemIdsToRestore: Set<String>? = null): Result<Unit> {
        val cfgRef = db.collection("store_config").document(StoreCatalogConfig.CONFIG_DOC_ID)
        return try {
            val access = requireCapability("Sin permisos para restaurar artículos.") { it.canManageCatalog }
            val adminEmail = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }
            val snap = cfgRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val currentDeleted = snap.toObject(StoreCatalogConfigDoc::class.java)?.deletedItemIds.orEmpty()
            val nextDeleted = if (itemIdsToRestore == null) {
                emptyList()
            } else {
                currentDeleted.filterNot { it in itemIdsToRestore }
            }
            val cfgDoc = StoreCatalogConfigDoc(deletedItemIds = nextDeleted, updatedBy = adminEmail)
            cfgRef.update(cfgDoc.toUpdateMap(adminEmail)).await()
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = "CATALOG_RESTORE",
                targetId = StoreCatalogConfig.CONFIG_DOC_ID,
                summary = if (itemIdsToRestore == null) "Restaurados todos los artículos base." else "Restaurado artículo base.",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, cfgRef.path)
            Result.failure(e)
        }
    }

    suspend fun publishBatchStoreCosmetics(items: List<StoreCosmeticItem>): Result<Int> {
        if (items.isEmpty()) return Result.success(0)
        return try {
            val access = requireCapability("Sin permisos para publicar en lote.") { it.canManageCatalog }
            val adminEmail = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }
            val batch = db.batch()
            items.take(15).forEach { item ->
                val rawId = item.itemId.ifBlank {
                    "store_${item.category.name.lowercase()}_${System.currentTimeMillis()}"
                }
                val docId = sanitizeFirestoreDocId(rawId)
                val docRef = db.collection("store_cosmetics").document(docId)
                val doc = StoreCosmeticDoc.fromDomain(item.copy(itemId = docId), adminEmail)
                batch.set(docRef, doc.toCreateMap(adminEmail))
            }
            batch.commit().await()
            val count = items.take(15).size
            writeAdminAuditLog(db, auth, "CATALOG_BATCH", "store_cosmetics", "Publicados $count artículos en lote.")
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "store_cosmetics")
            Result.failure(e)
        }
    }

    suspend fun upsertGlobalEvent(event: GlobalEventAnnouncement): Result<GlobalEventAnnouncement> {
        val rawId = event.eventId.ifBlank { "evt_${System.currentTimeMillis()}" }
        val docId = sanitizeFirestoreDocId(rawId)
        val path = "global_events/$docId"
        return try {
            val access = requireCapability("Sin permisos para gestionar eventos.") { it.canManageEvents }
            val adminEmail = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }
            require(event.title.trim().length >= 2) { "El título del evento debe tener al menos 2 caracteres." }
            require(event.message.trim().isNotEmpty()) { "Escribe un mensaje para el evento." }
            val safeCtaTarget = when (event.ctaType) {
                EventCtaType.EXTERNAL_URL -> UrlSecurity.validatePublicHttpsUrl(event.ctaTarget)
                    ?: throw IllegalArgumentException("El enlace CTA debe ser una URL pública https:// válida.")
                EventCtaType.ANIME -> UrlSecurity.sanitizeSlug(event.ctaTarget)
                    ?: throw IllegalArgumentException("Indica un slug de anime válido.")
                else -> event.ctaTarget.trim().take(160)
            }
            val safeGithubUrl = if (event.githubUrl.isNotBlank()) {
                UrlSecurity.validatePublicHttpsUrl(event.githubUrl)
                    ?: throw IllegalArgumentException("El enlace de GitHub debe comenzar con https:// y ser público.")
            } else ""
            val safeSecondaryUrl = if (event.secondaryCtaUrl.isNotBlank()) {
                UrlSecurity.validatePublicHttpsUrl(event.secondaryCtaUrl)
                    ?: throw IllegalArgumentException("El segundo enlace de descarga debe comenzar con https:// y ser público.")
            } else ""
            if (event.eventType == EventType.UPDATE && safeGithubUrl.isBlank() && safeSecondaryUrl.isBlank()) {
                throw IllegalArgumentException("Agrega al menos un enlace HTTPS (GitHub o descarga alternativa).")
            }
            val sanitizedEvent = event.copy(
                ctaTarget = safeCtaTarget.take(400),
                githubUrl = safeGithubUrl.take(400),
                secondaryCtaUrl = safeSecondaryUrl.take(400),
                secondaryCtaLabel = event.secondaryCtaLabel.trim().ifBlank { "MediaFire" }.take(24),
                targetVersionName = event.targetVersionName.trim().take(24),
                targetVersionCode = event.targetVersionCode.coerceIn(0, 1_000_000),
                displayLocations = event.effectiveLocations(),
            )
            val docRef = db.collection("global_events").document(docId)
            val exists = docRef.get().await().exists()
            val doc = GlobalEventAnnouncementDoc.fromDomain(sanitizedEvent, docId, adminEmail)
            if (exists) {
                docRef.update(doc.toUpdateMap()).await()
            } else {
                docRef.set(doc.toCreateMap(adminEmail)).await()
            }
            writeAdminAuditLog(db, auth, "EVENT_UPSERT", docId, "Evento \"${doc.title}\" (${doc.eventType}) guardado.")
            Result.success(doc.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun publishBatchGlobalEvents(events: List<GlobalEventAnnouncement>): Result<Int> {
        if (events.isEmpty()) return Result.success(0)
        return try {
            val access = requireCapability("Sin permisos para publicar eventos en lote.") { it.canManageEvents }
            val adminEmail = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }
            val batch = db.batch()
            events.take(10).forEachIndexed { idx, event ->
                val rawId = event.eventId.ifBlank { "evt_${System.currentTimeMillis()}_$idx" }
                val docId = sanitizeFirestoreDocId(rawId)
                val docRef = db.collection("global_events").document(docId)
                val doc = GlobalEventAnnouncementDoc.fromDomain(event, docId, adminEmail)
                batch.set(docRef, doc.toCreateMap(adminEmail))
            }
            batch.commit().await()
            val count = events.take(10).size
            writeAdminAuditLog(db, auth, "EVENT_BATCH", "global_events", "Publicados $count eventos globales.")
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "global_events")
            Result.failure(e)
        }
    }

    suspend fun deleteGlobalEvent(eventId: String): Result<Unit> {
        val docId = sanitizeFirestoreDocId(eventId)
        val path = "global_events/$docId"
        return try {
            requireCapability("Sin permisos para eliminar eventos.") { it.canManageEvents }
            db.collection("global_events").document(docId).delete().await()
            writeAdminAuditLog(db, auth, "EVENT_DELETE", docId, "Evento global eliminado.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun grantUserCoinsAndItems(
        targetUserId: String,
        pointsDelta: Int,
        resetBonusPoints: Boolean = false,
        addItemIds: Set<String> = emptySet(),
        removeItemIds: Set<String> = emptySet(),
        note: String = "",
    ): Result<UserAdminGrant> {
        val uid = sanitizeFirestoreDocId(targetUserId.trim())
        if (targetUserId.isBlank() || targetUserId == "guest") {
            return Result.failure(IllegalArgumentException("Selecciona un usuario válido con cuenta sincronizada."))
        }
        val docRef = db.collection("admin_grants").document(uid)
        val econRef = db.collection("app_config").document(EconomyConfig.DOC_ID)
        return try {
            val access = requireCapability("Sin permisos para gestionar recompensas o puntos.") {
                it.canGrantRewards
            }
            if (!access.isSuperAdmin && uid == auth.currentUser?.uid) {
                return Result.failure(SecurityException("No puedes enviarte regalos ni puntos a tu propia cuenta."))
            }
            verifyHierarchy(access, uid, "gestionar recompensas de")
            val adminEmail = access.actorEmail.ifBlank { auth.currentUser?.uid.orEmpty() }
            val resultDomain = db.runTransaction { tx ->
                val econSnap = tx.get(econRef)
                val maxDelegatedGift = if (econSnap.exists()) {
                    econSnap.getLong("delegatedMaxSingleGift")?.toInt()
                        ?: EconomyConfig.DEFAULT_DELEGATED_MAX_GIFT
                } else {
                    EconomyConfig.DEFAULT_DELEGATED_MAX_GIFT
                }
                val snap = tx.get(docRef)
                val current = if (snap.exists()) {
                    snap.toObject(UserAdminGrantDoc::class.java)?.toDomain() ?: UserAdminGrant(userId = uid)
                } else {
                    UserAdminGrant(userId = uid)
                }
                val nextPoints = if (resetBonusPoints) {
                    pointsDelta.coerceIn(0, 10_000_000)
                } else {
                    (current.bonusPoints + pointsDelta).coerceIn(0, 10_000_000)
                }
                val effectiveIncrease = nextPoints - current.bonusPoints
                if (!access.isSuperAdmin && effectiveIncrease > maxDelegatedGift) {
                    throw SecurityException(
                        "El límite máximo por entrega delegada es de $maxDelegatedGift puntos.",
                    )
                }
                val nextItems = ((current.giftedItemIds + addItemIds) - removeItemIds)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(300)
                val doc = UserAdminGrantDoc(
                    userId = uid,
                    bonusPoints = nextPoints.toLong(),
                    penaltyPoints = current.penaltyPoints.toLong().coerceIn(0L, 10_000_000L),
                    giftedItemIds = nextItems,
                    lastGiftNote = note.trim().take(160).ifBlank { current.lastGiftNote },
                    updatedBy = adminEmail,
                    updatedAtMs = System.currentTimeMillis(),
                )
                if (snap.exists()) {
                    tx.update(docRef, doc.toUpdateMap(adminEmail))
                } else {
                    tx.set(docRef, doc.toCreateMap(uid, adminEmail))
                }
                doc.toDomain()
            }.await()
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = if (removeItemIds.isNotEmpty() && addItemIds.isEmpty() && pointsDelta == 0) "REVOKE_GIFT" else "GIFT_USER",
                targetId = uid,
                summary = "Bonus=${resultDomain.bonusPoints} pts (delta=$pointsDelta), +${addItemIds.size}/-${removeItemIds.size} ítems.",
            )
            if (pointsDelta >= 1000) {
                writeSecurityAlert(
                    db = db,
                    auth = auth,
                    category = SecurityAlertCategory.GIFT_SPIKE,
                    severity = AlertSeverity.WARNING,
                    title = "Entrega elevada de puntos",
                    summary = "Se entregaron $pointsDelta pts a $uid por $adminEmail.",
                    targetId = uid,
                )
            }
            Result.success(resultDomain)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun grantAllCommunityUsersPaginated(
        pointsDelta: Int,
        addItemIds: Set<String>,
        note: String,
        targetUidsOverride: Set<String>? = null,
        maxBatchSize: Int = MAX_MASS_GIFT_BATCH,
    ): Result<Int> {
        return try {
            val access = requireCapability("Sin permisos para enviar recompensas globales.") { it.canGrantRewards }
            val safeLimit = maxBatchSize.coerceIn(1, MAX_MASS_GIFT_BATCH)
            val allUids = linkedSetOf<String>()
            if (targetUidsOverride != null) {
                targetUidsOverride.forEach { raw ->
                    val uid = raw.trim()
                    if (uid.isNotEmpty() && uid != "guest" && (access.isSuperAdmin || uid != auth.currentUser?.uid)) {
                        allUids.add(uid)
                    }
                }
            } else {
                var lastDoc: DocumentSnapshot? = null
                while (allUids.size < safeLimit) {
                    var query = db.collection("public_profiles")
                        .orderBy("updatedAtMs", Query.Direction.DESCENDING)
                        .limit(100L)
                    if (lastDoc != null) {
                        query = query.startAfter(lastDoc)
                    }
                    val snap = query.get().await()
                    if (snap.isEmpty) break
                    snap.documents.forEach { doc ->
                        val uid = doc.id.trim()
                        if (uid.isNotEmpty() && uid != "guest" && (access.isSuperAdmin || uid != auth.currentUser?.uid)) {
                            if (allUids.size < safeLimit) allUids.add(uid)
                        }
                    }
                    if (snap.size() < 100) break
                    lastDoc = snap.documents.lastOrNull()
                }
            }
            if (allUids.isEmpty()) {
                return Result.failure(IllegalArgumentException("No hay cuentas válidas para recibir el envío."))
            }
            val bounded = allUids.take(safeLimit)
            var succeeded = 0
            var failed = 0
            bounded.forEach { uid ->
                val res = grantUserCoinsAndItems(
                    targetUserId = uid,
                    pointsDelta = pointsDelta,
                    addItemIds = addItemIds,
                    note = note,
                )
                if (res.isSuccess) {
                    succeeded++
                } else {
                    failed++
                    Log.w(TAG, "Mass grant failed for $uid: ${res.exceptionOrNull()?.message}")
                }
            }
            if (succeeded == 0) {
                return Result.failure(IllegalStateException("No se pudo enviar la recompensa a ninguna cuenta ($failed fallos)."))
            }
            val failNote = if (failed > 0) ", $failed fallos" else ""
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = "GIFT_BATCH",
                targetId = if (targetUidsOverride != null) "segmented_users" else "community_batch",
                summary = "Recompensa enviada a $succeeded/${bounded.size} cuentas (delta=$pointsDelta pts, +${addItemIds.size} ítems$failNote).",
            )
            if (succeeded >= 5 || pointsDelta * succeeded >= 2500) {
                writeSecurityAlert(
                    db = db,
                    auth = auth,
                    category = SecurityAlertCategory.GIFT_SPIKE,
                    severity = AlertSeverity.WARNING,
                    title = "Envío masivo de recompensas",
                    summary = "$succeeded cuentas recibieron +$pointsDelta pts y ${addItemIds.size} ítems.",
                    targetId = "community_batch",
                )
            }
            Result.success(succeeded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admin_grants")
            Result.failure(e)
        }
    }

    suspend fun forceRenameUserHandle(
        targetUserId: String,
        newRawHandle: String,
        reason: String,
    ): Result<String> {
        val uid = sanitizeFirestoreDocId(targetUserId.trim())
        if (targetUserId.isBlank() || targetUserId == "guest") {
            return Result.failure(IllegalArgumentException("UID de usuario inválido."))
        }
        val normalizedNew = HandleValidator.normalize(newRawHandle)
        val validationError = HandleValidator.validateFormat(normalizedNew)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        val profileRef = db.collection("public_profiles").document(uid)
        val newHandleRef = db.collection("usernames").document(normalizedNew)
        return try {
            val access = requireCapability("Sin permisos para renombrar usuarios.") { it.canModerateUsers }
            if (uid == auth.currentUser?.uid) {
                return Result.failure(SecurityException("No puedes forzar el cambio de tu propio alias desde moderación."))
            }
            verifyHierarchy(access, uid, "modificar el alias de")
            db.runTransaction { tx ->
                val profileSnap = tx.get(profileRef)
                val targetHandleSnap = tx.get(newHandleRef)
                val oldHandle = if (profileSnap.exists()) {
                    HandleValidator.normalize(
                        profileSnap.getString("handleLower").orEmpty()
                            .ifBlank { profileSnap.getString("handle").orEmpty() },
                    )
                } else {
                    ""
                }
                val oldHandleRef = if (oldHandle.isNotBlank() && oldHandle != normalizedNew) {
                    db.collection("usernames").document(oldHandle)
                } else {
                    null
                }
                val oldHandleSnap = oldHandleRef?.let { tx.get(it) }

                if (targetHandleSnap.exists() && targetHandleSnap.getString("userId") != uid) {
                    throw HandleAlreadyTakenException(normalizedNew)
                }
                if (oldHandleRef != null && oldHandleSnap?.exists() == true &&
                    oldHandleSnap.getString("userId") == uid
                ) {
                    tx.delete(oldHandleRef)
                }
                val handleDoc = UsernameReservationDoc(
                    handle = normalizedNew,
                    handleLower = normalizedNew,
                    userId = uid,
                )
                if (targetHandleSnap.exists()) {
                    tx.update(newHandleRef, handleDoc.toUpdateMap(uid, normalizedNew))
                } else {
                    tx.set(newHandleRef, handleDoc.toCreateMap(uid, normalizedNew))
                }
                if (profileSnap.exists()) {
                    tx.update(
                        profileRef,
                        mapOf(
                            "handle" to normalizedNew,
                            "handleLower" to normalizedNew,
                            "updatedAtMs" to System.currentTimeMillis(),
                            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }.await()
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = "RENAME_HANDLE",
                targetId = uid,
                summary = "Alias cambiado a @$normalizedNew. Motivo: ${reason.trim().take(120)}",
            )
            Result.success(normalizedNew)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HandleAlreadyTakenException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profileRef.path)
            Result.failure(e)
        }
    }

    private suspend fun verifyHierarchy(
        access: AdminAccessState,
        targetUid: String,
        actionVerb: String,
    ) {
        if (access.isSuperAdmin) return
        if (targetUid == auth.currentUser?.uid) {
            throw SecurityException("No puedes $actionVerb tu propia cuenta.")
        }
        val targetRoleSnap = try {
            db.collection("admin_roles").document(targetUid).get().await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            throw IllegalStateException("No se pudo verificar el rango del usuario objetivo.", e)
        }
        val targetRole = if (targetRoleSnap?.exists() == true) {
            targetRoleSnap.toObject(AdminRoleDoc::class.java)?.copy(userId = targetRoleSnap.id)?.toDomain()
        } else {
            null
        }
        if (!access.canModerateTarget(targetRole = targetRole, isTargetSuperAdmin = false, isTargetSelf = false)) {
            val targetRank = targetRole?.staffLevel?.label ?: "Staff"
            throw SecurityException("Tu rango (${access.actorStaffLevel.label}) no puede $actionVerb una cuenta de rango igual o superior ($targetRank).")
        }
    }

    suspend fun setUserBanStatus(
        targetUserId: String,
        username: String,
        banned: Boolean,
        reason: String,
        duration: BanDurationOption = BanDurationOption.PERMANENT,
        sanctionLevel: SanctionLevel = if (banned) SanctionLevel.HIGH else SanctionLevel.NONE,
        blockAppAccess: Boolean = sanctionLevel.defaultBlockAppAccess,
        blockComments: Boolean = sanctionLevel.defaultBlockComments,
        hidePublicProfile: Boolean = sanctionLevel.defaultHidePublicProfile,
        blockPointEarning: Boolean = sanctionLevel.defaultBlockPointEarning,
        blockStoreAccess: Boolean = sanctionLevel.defaultBlockStoreAccess,
        penaltyPointsDelta: Int = 0,
        purgePublicProfile: Boolean = hidePublicProfile,
    ): Result<UserBanRecord> {
        val uid = sanitizeFirestoreDocId(targetUserId.trim())
        if (targetUserId.isBlank() || targetUserId == "guest") {
            return Result.failure(IllegalArgumentException("Ingresa un UID de usuario válido."))
        }
        if (uid == auth.currentUser?.uid) {
            return Result.failure(IllegalArgumentException("No puedes suspender tu propia cuenta."))
        }
        val docRef = db.collection("user_bans").document(uid)
        val grantRef = db.collection("admin_grants").document(uid)
        return try {
            val access = requireCapability("Sin permisos para moderar cuentas.") { it.canModerateUsers }
            val adminEmail = access.actorEmail.ifBlank { AdminAccessPolicy.DEVELOPER_ADMIN_EMAIL }

            verifyHierarchy(access, uid, "sancionar o levantar restricciones a")

            val effectivePenalty = if (banned) penaltyPointsDelta.coerceIn(0, 10_000_000) else 0
            val legacyFullBan = banned &&
                sanctionLevel == SanctionLevel.NONE &&
                !blockAppAccess &&
                !blockComments &&
                !hidePublicProfile &&
                !blockPointEarning &&
                !blockStoreAccess
            val effectiveHidePublicProfile = banned && (hidePublicProfile || legacyFullBan)
            val cleanReason = if (banned) {
                reason.trim().ifBlank { "Sanción ${sanctionLevel.label} aplicada por moderación." }.take(240)
            } else {
                reason.trim().take(240)
            }
            val now = System.currentTimeMillis()
            val expiresAtMs = if (banned && duration.durationMs > 0L) now + duration.durationMs else 0L
            val doc = UserBanRecordDoc(
                userId = uid,
                username = username.trim().take(40),
                banned = banned,
                sanctionLevel = if (banned) sanctionLevel.name else SanctionLevel.NONE.name,
                blockAppAccess = banned && blockAppAccess,
                blockComments = banned && blockComments,
                hidePublicProfile = effectiveHidePublicProfile,
                blockPointEarning = banned && blockPointEarning,
                blockStoreAccess = banned && blockStoreAccess,
                penaltyPoints = effectivePenalty.toLong(),
                reason = cleanReason,
                bannedBy = adminEmail,
                expiresAtMs = expiresAtMs,
                updatedAtMs = now,
            )
            db.runTransaction { tx ->
                val bSnap = tx.get(docRef)
                val publicRef = db.collection("public_profiles").document(uid)
                val publicSnap = tx.get(publicRef)
                val gSnap = if (banned && effectivePenalty > 0) tx.get(grantRef) else null

                val previousAppliedPenalty = if (bSnap.exists() && bSnap.getBoolean("banned") == true) {
                    (bSnap.getLong("penaltyPoints") ?: 0L).coerceAtLeast(0L)
                } else {
                    0L
                }
                val penaltyDelta = (effectivePenalty.toLong() - previousAppliedPenalty).coerceAtLeast(0L)

                if (bSnap.exists()) {
                    tx.update(docRef, doc.toUpdateMap(adminEmail))
                } else {
                    tx.set(docRef, doc.toCreateMap(uid, adminEmail))
                }

                if (publicSnap.exists()) {
                    val shouldBeVisible = !effectiveHidePublicProfile
                    if (publicSnap.getBoolean("publicVisible") != shouldBeVisible) {
                        tx.update(
                            publicRef,
                            mapOf(
                                "publicVisible" to shouldBeVisible,
                                "updatedAtMs" to now,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                }

                if (banned && penaltyDelta > 0L && gSnap != null) {
                    val note = "Penalización (${sanctionLevel.label}): -$penaltyDelta pts"
                    if (gSnap.exists()) {
                        val existingPenalty = (gSnap.getLong("penaltyPoints") ?: 0L).coerceAtLeast(0L)
                        val nextPenalty = (existingPenalty + penaltyDelta).coerceIn(0L, 10_000_000L)
                        tx.update(
                            grantRef,
                            mapOf(
                                "penaltyPoints" to nextPenalty,
                                "lastGiftNote" to note.take(160),
                                "updatedBy" to adminEmail,
                                "updatedAtMs" to now,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    } else {
                        val newGrant = UserAdminGrantDoc(
                            userId = uid,
                            bonusPoints = 0L,
                            penaltyPoints = penaltyDelta,
                            giftedItemIds = emptyList(),
                            lastGiftNote = note,
                            updatedBy = adminEmail,
                            updatedAtMs = now,
                        )
                        tx.set(grantRef, newGrant.toCreateMap(uid, adminEmail))
                    }
                }
            }.await()

            if (effectiveHidePublicProfile && purgePublicProfile) {
                val publicRef = db.collection("public_profiles").document(uid)
                val publicSnap = publicRef.get().await()
                if (publicSnap.exists()) {
                    val oldHandle = HandleValidator.normalize(
                        publicSnap.getString("handleLower").orEmpty()
                            .ifBlank { publicSnap.getString("handle").orEmpty() },
                    )
                    val libDocs = publicRef.collection("public_library").get().await().documents
                    libDocs.chunked(400).forEach { chunk ->
                        val batch = db.batch()
                        chunk.forEach { batch.delete(it.reference) }
                        batch.commit().await()
                    }
                    publicRef.delete().await()
                    if (oldHandle.isNotBlank()) {
                        val handleRef = db.collection("usernames").document(oldHandle)
                        val handleSnap = handleRef.get().await()
                        if (handleSnap.exists() && handleSnap.getString("userId") == uid) {
                            handleRef.delete().await()
                        }
                    }
                }
            }
            val penaltyTag = if (effectivePenalty > 0) " • -$effectivePenalty pts" else ""
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = if (banned) "SANCTION_${sanctionLevel.name}" else "UNBAN_USER",
                targetId = uid,
                summary = if (banned) {
                    "Sanción ${sanctionLevel.label} (${duration.label}$penaltyTag): $cleanReason"
                } else {
                    "Restricciones levantadas."
                },
            )
            Result.success(doc.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateAdminIdentityStyle(
        targetUserId: String,
        style: AdminIdentityStyle,
        resetToGoldDefault: Boolean = false,
    ): Result<AdminIdentityStyle> {
        val uid = sanitizeFirestoreDocId(targetUserId.trim())
        if (targetUserId.isBlank() || targetUserId == "guest") {
            return Result.failure(IllegalArgumentException("Selecciona una cuenta válida."))
        }
        val docRef = db.collection("public_profiles").document(uid)
        return try {
            val access = requireCapability(
                deniedMessage = "No tienes permiso para personalizar la identidad administrativa.",
            ) { it.canCustomizeIdentity }
            if (!access.isSuperAdmin && uid != auth.currentUser?.uid) {
                return Result.failure(
                    SecurityException("Solo el Super Admin puede modificar el estilo de otra cuenta administrativa."),
                )
            }
            val effective = if (resetToGoldDefault) {
                AdminIdentityCatalog.goldDefault()
            } else {
                style.sanitized(forceAdminFlag = true).copy(enabled = true)
            }
            val snap = docRef.get().await()
            if (!snap.exists()) {
                if (uid == auth.currentUser?.uid) {
                    val user = auth.currentUser
                    val fallbackName = user?.displayName?.trim()?.take(40)?.ifBlank { "Admin" } ?: "Admin"
                    val fallbackHandle = HandleValidator.generateFallbackBase(fallbackName, uid)
                    val seedProfile = PublicUserProfile(
                        userId = uid,
                        username = fallbackName,
                        usernameLower = fallbackName.lowercase(),
                        handle = fallbackHandle,
                        handleLower = fallbackHandle,
                        adminIdentity = effective,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    val seedDoc = PublicUserProfileDoc.fromDomain(seedProfile, uid)
                    docRef.set(seedDoc.toCreateMap(uid)).await()
                } else {
                    return Result.failure(
                        IllegalStateException("El perfil público del objetivo aún no existe."),
                    )
                }
            } else {
                docRef.update(
                    mapOf(
                        "adminIdentity" to effective.toFirestoreMap(),
                        "updatedAtMs" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            writeAdminAuditLog(
                db = db,
                auth = auth,
                action = if (resetToGoldDefault) "IDENTITY_RESET" else "IDENTITY_CUSTOMIZE",
                targetId = uid,
                summary = if (resetToGoldDefault) {
                    "Identidad restaurada al emblema dorado predeterminado."
                } else {
                    "Identidad actualizada (icono=${effective.iconId}, anim=${effective.iconAnimation}, borde=${effective.cardBorderStyle})."
                },
            )
            Result.success(effective)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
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

    companion object {
        private const val TAG = "AdminControlRepo"
        const val MAX_MASS_GIFT_BATCH = 200
    }
}
