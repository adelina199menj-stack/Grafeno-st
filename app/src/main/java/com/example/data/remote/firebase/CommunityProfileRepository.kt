package com.example.data.remote.firebase

import android.content.Context
import com.example.R
import com.example.data.local.SavedAnimeEntity
import com.example.domain.model.EconomyConfig
import com.example.domain.model.HandleValidator
import com.example.domain.model.PointClaimsState
import com.example.domain.model.PointsEconomySummary
import com.example.domain.model.PublicLibraryItem
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.StoreWalletState
import com.example.domain.model.UserAdminGrant
import com.example.domain.model.WatchStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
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

sealed interface CommunityLoadState<out T> {
    data object Loading : CommunityLoadState<Nothing>
    data class Success<T>(val data: T) : CommunityLoadState<T>
    data class Error(val message: String) : CommunityLoadState<Nothing>
}

class HandleAlreadyTakenException(val handle: String) :
    IllegalStateException("El @usuario \"$handle\" ya está en uso.")

class CommunityProfileRepository(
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
            ?: throw IllegalStateException("Inicia sesión con Google para sincronizar o publicar.")
    }

    private suspend fun requireCatalogAdminActor(): String {
        val state = resolveAdminAccessState(db, auth)
        if (!state.canManageCatalog) {
            throw SecurityException("Tu cuenta no tiene permisos para gestionar el catálogo.")
        }
        return state.actorEmail.ifBlank { auth.currentUser?.uid ?: "admin" }
    }

    fun observePublicProfiles(limitCount: Long? = null): Flow<CommunityLoadState<List<PublicUserProfile>>> = flow {
        val orderedQuery = db.collection("public_profiles")
            .orderBy("updatedAtMs", Query.Direction.DESCENDING)
        val query = if (limitCount == null) orderedQuery else orderedQuery.limit(limitCount)
        emitAll(
            query.snapshots()
                .map<com.google.firebase.firestore.QuerySnapshot, CommunityLoadState<List<PublicUserProfile>>> { snap ->
                    val profiles = snap.documents
                        .filter { it.getBoolean("publicVisible") != false }
                        .mapNotNull(::snapshotToPublicUserProfile)
                    CommunityLoadState.Success(profiles)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error, OperationType.LIST, "public_profiles")
                    emit(
                        CommunityLoadState.Error(
                            firestoreError.localizedMessage ?: "No se pudo cargar el directorio de usuarios.",
                        ),
                    )
                },
        )
    }

    suspend fun searchPublicProfiles(queryText: String, limitCount: Long = 30L): Result<List<PublicUserProfile>> {
        val clean = queryText.trim()
        if (clean.isEmpty()) return Result.success(emptyList())
        val lower = clean.lowercase()
        val handlePrefix = HandleValidator.normalize(clean)
        return try {
            val byUserMap = linkedMapOf<String, PublicUserProfile>()

            if (handlePrefix.isNotEmpty()) {
                val handleSnap = db.collection("public_profiles")
                    .orderBy("handleLower")
                    .startAt(handlePrefix)
                    .endAt("$handlePrefix\uf8ff")
                    .limit(limitCount)
                    .get()
                    .await()
                handleSnap.documents.forEach { docSnap ->
                    if (docSnap.getBoolean("publicVisible") == false) return@forEach
                    val domain = snapshotToPublicUserProfile(docSnap) ?: return@forEach
                    if (domain.userId.isNotBlank()) byUserMap[domain.userId] = domain
                }
            }

            if (!clean.startsWith("@")) {
                val nameSnap = db.collection("public_profiles")
                    .orderBy("usernameLower")
                    .startAt(lower)
                    .endAt("$lower\uf8ff")
                    .limit(limitCount)
                    .get()
                    .await()
                nameSnap.documents.forEach { docSnap ->
                    if (docSnap.getBoolean("publicVisible") == false) return@forEach
                    val domain = snapshotToPublicUserProfile(docSnap) ?: return@forEach
                    if (domain.userId.isNotBlank()) byUserMap.putIfAbsent(domain.userId, domain)
                }
            }

            Result.success(byUserMap.values.toList())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "public_profiles")
            Result.failure(e)
        }
    }

    fun observePublicProfile(userId: String): Flow<CommunityLoadState<PublicUserProfile?>> = flow {
        if (userId.isBlank()) {
            emit(CommunityLoadState.Success(null))
            return@flow
        }
        val docId = sanitizeFirestoreDocId(userId)
        val docRef = db.collection("public_profiles").document(docId)
        emitAll(
            docRef.snapshots()
                .map<DocumentSnapshot, CommunityLoadState<PublicUserProfile?>> { snap ->
                    val profile = snapshotToPublicUserProfile(snap)
                    CommunityLoadState.Success(profile)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error, OperationType.GET, docRef.path)
                    emit(
                        CommunityLoadState.Error(
                            firestoreError.localizedMessage ?: "No se pudo cargar el perfil público.",
                        ),
                    )
                },
        )
    }

    fun observePublicLibrary(userId: String): Flow<CommunityLoadState<List<PublicLibraryItem>>> = flow {
        if (userId.isBlank()) {
            emit(CommunityLoadState.Success(emptyList()))
            return@flow
        }
        val docId = sanitizeFirestoreDocId(userId)
        val colRef = db.collection("public_profiles")
            .document(docId)
            .collection("public_library")
        val query = colRef.orderBy("updatedAtMs", Query.Direction.DESCENDING)
        emitAll(
            query.snapshots()
                .map<com.google.firebase.firestore.QuerySnapshot, CommunityLoadState<List<PublicLibraryItem>>> { snap ->
                    val items = snap.toObjects(
                        PublicLibraryItemDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                    CommunityLoadState.Success(items)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error, OperationType.LIST, colRef.path)
                    emit(
                        CommunityLoadState.Error(
                            firestoreError.localizedMessage ?: "No se pudo cargar la biblioteca pública.",
                        ),
                    )
                },
        )
    }

    fun observeStoreCosmetics(limitCount: Long = 120L): Flow<CommunityLoadState<List<StoreCosmeticItem>>> = flow {
        val query = db.collection("store_cosmetics")
            .orderBy("updatedAtMs", Query.Direction.DESCENDING)
            .limit(limitCount)
        emitAll(
            query.snapshots()
                .map<com.google.firebase.firestore.QuerySnapshot, CommunityLoadState<List<StoreCosmeticItem>>> { snap ->
                    val items = snap.toObjects(
                        StoreCosmeticDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                    CommunityLoadState.Success(items)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error, OperationType.LIST, "store_cosmetics")
                    emit(
                        CommunityLoadState.Error(
                            firestoreError.localizedMessage ?: "No se pudo cargar la tienda global.",
                        ),
                    )
                },
        )
    }

    fun observeStoreWallet(userId: String): Flow<CommunityLoadState<StoreWalletState?>> = flow {
        if (userId.isBlank() || userId == "guest") {
            emit(CommunityLoadState.Success(null))
            return@flow
        }
        val uid = sanitizeFirestoreDocId(userId)
        val docRef = db.collection("users")
            .document(uid)
            .collection("store_wallet")
            .document(WALLET_DOC_ID)
        emitAll(
            docRef.snapshots()
                .map<DocumentSnapshot, CommunityLoadState<StoreWalletState?>> { snap ->
                    val wallet = if (snap.exists()) {
                        snap.toObject(
                            StoreWalletDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )?.toDomain()
                    } else {
                        null
                    }
                    CommunityLoadState.Success(wallet)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error, OperationType.GET, docRef.path)
                    emit(
                        CommunityLoadState.Error(
                            firestoreError.localizedMessage ?: "No se pudo cargar tu inventario.",
                        ),
                    )
                },
        )
    }

    fun observePointClaims(userId: String): Flow<CommunityLoadState<PointClaimsState?>> = flow {
        if (userId.isBlank() || userId == "guest") {
            emit(CommunityLoadState.Success(null))
            return@flow
        }
        val uid = sanitizeFirestoreDocId(userId)
        val docRef = db.collection("users")
            .document(uid)
            .collection("point_claims")
            .document(PointClaimsState.DOC_ID)
        emitAll(
            docRef.snapshots()
                .map<DocumentSnapshot, CommunityLoadState<PointClaimsState?>> { snap ->
                    val state = if (snap.exists()) {
                        snap.toObject(
                            PointClaimsDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )?.toDomain()
                    } else {
                        null
                    }
                    CommunityLoadState.Success(state)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error, OperationType.GET, docRef.path)
                    emit(
                        CommunityLoadState.Error(
                            firestoreError.localizedMessage ?: "No se pudo cargar el registro de puntos.",
                        ),
                    )
                },
        )
    }

    suspend fun getPointClaimsOnce(userId: String): Result<PointClaimsState?> {
        if (userId.isBlank() || userId == "guest") return Result.success(null)
        val uid = sanitizeFirestoreDocId(userId)
        val docRef = db.collection("users")
            .document(uid)
            .collection("point_claims")
            .document(PointClaimsState.DOC_ID)
        return try {
            val snap = docRef.get().await()
            val state = if (snap.exists()) {
                snap.toObject(
                    PointClaimsDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )?.toDomain()
            } else {
                null
            }
            Result.success(state)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun savePointClaims(userId: String, state: PointClaimsState): Result<PointClaimsState> {
        var path = "users/$userId/point_claims/${PointClaimsState.DOC_ID}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió; sincronización cancelada." }
            val docRef = db.collection("users")
                .document(uid)
                .collection("point_claims")
                .document(PointClaimsState.DOC_ID)
            path = docRef.path
            val doc = PointClaimsDoc.fromDomain(state, uid)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(doc.toUpdateMap()).await()
            } else {
                docRef.set(doc.toCreateMap(uid)).await()
            }
            Result.success(doc.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun checkHandleAvailability(rawHandle: String, excludeUid: String? = null): Result<Boolean> {
        val normalized = HandleValidator.normalize(rawHandle)
        val validationError = HandleValidator.validateFormat(normalized)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        val docRef = db.collection("usernames").document(normalized)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                Result.success(true)
            } else {
                val ownerUid = snap.getString("userId").orEmpty()
                Result.success(!excludeUid.isNullOrBlank() && ownerUid == excludeUid)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun suggestAvailableHandles(baseHandle: String, seedUid: String): Result<List<String>> {
        val candidates = HandleValidator.buildCandidates(baseHandle, seedUid)
        return try {
            val free = mutableListOf<String>()
            for (candidate in candidates) {
                val snap = db.collection("usernames").document(candidate).get().await()
                if (!snap.exists()) {
                    free.add(candidate)
                    if (free.size >= 4) break
                }
            }
            if (free.isEmpty()) {
                val fallback = HandleValidator.normalize("${baseHandle.take(16)}_${(System.currentTimeMillis() % 9000 + 1000)}")
                if (HandleValidator.validateFormat(fallback) == null) {
                    free.add(fallback)
                }
            }
            Result.success(free)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun claimProfileAndHandle(
        profile: PublicUserProfile,
        requestedHandle: String? = null,
    ): Result<PublicUserProfile> {
        var path = "public_profiles"
        return try {
            val uid = requireUserId()
            val candidateRaw = requestedHandle ?: profile.handleLower.ifBlank { profile.handle }
            val normalizedHandle = HandleValidator.normalize(candidateRaw)
            val validationError = HandleValidator.validateFormat(normalizedHandle)
            if (validationError != null) {
                return Result.failure(IllegalArgumentException(validationError))
            }

            val profileRef = db.collection("public_profiles").document(uid)
            val handleRef = db.collection("usernames").document(normalizedHandle)
            path = profileRef.path

            val finalProfile = db.runTransaction { tx ->
                val profileSnap = tx.get(profileRef)
                val targetHandleSnap = tx.get(handleRef)

                val existingOldHandle = if (profileSnap.exists()) {
                    HandleValidator.normalize(
                        profileSnap.getString("handleLower").orEmpty()
                            .ifBlank { profileSnap.getString("handle").orEmpty() },
                    )
                } else {
                    ""
                }

                val oldHandleRef = if (existingOldHandle.isNotBlank() && existingOldHandle != normalizedHandle) {
                    db.collection("usernames").document(existingOldHandle)
                } else {
                    null
                }
                val oldHandleSnap = oldHandleRef?.let { tx.get(it) }

                if (targetHandleSnap.exists()) {
                    val ownerUid = targetHandleSnap.getString("userId").orEmpty()
                    if (ownerUid != uid) {
                        throw HandleAlreadyTakenException(normalizedHandle)
                    }
                }

                val cleanProfile = profile.copy(
                    userId = uid,
                    handle = normalizedHandle,
                    handleLower = normalizedHandle,
                    usernameLower = profile.username.trim().ifBlank { "Explorador" }.lowercase(),
                    updatedAtMs = System.currentTimeMillis(),
                )
                val profileDoc = PublicUserProfileDoc.fromDomain(cleanProfile, uid)
                val handleDoc = UsernameReservationDoc(
                    handle = normalizedHandle,
                    handleLower = normalizedHandle,
                    userId = uid,
                )

                val profileMap = if (profileSnap.exists()) {
                    val baseMap = profileDoc.toUpdateMap().toMutableMap()
                    val hasIncomingIdentity = cleanProfile.adminIdentity.enabled || cleanProfile.adminIdentity.isAdminIdentity
                    if (!hasIncomingIdentity && profileSnap.contains("adminIdentity")) {
                        // Never wipe an existing staff identity during regular profile customization edits
                        baseMap.remove("adminIdentity")
                    }
                    baseMap
                } else {
                    profileDoc.toCreateMap(uid)
                }

                val estimatedBytes = estimateFirestoreMapBytes(profileMap)
                if (estimatedBytes > MAX_SAFE_PROFILE_PAYLOAD_BYTES) {
                    val sizeKb = estimatedBytes / 1024
                    throw IllegalStateException(
                        "Tu perfil pesa ~${sizeKb} KB y supera el límite seguro de 950 KB en la nube. Reduce el tamaño de tu avatar, banner, marco o audio.",
                    )
                }

                if (oldHandleRef != null && oldHandleSnap?.exists() == true &&
                    oldHandleSnap.getString("userId") == uid
                ) {
                    tx.delete(oldHandleRef)
                }

                if (targetHandleSnap.exists()) {
                    tx.update(handleRef, handleDoc.toUpdateMap(uid, normalizedHandle))
                } else {
                    tx.set(handleRef, handleDoc.toCreateMap(uid, normalizedHandle))
                }

                if (profileSnap.exists()) {
                    tx.update(profileRef, profileMap)
                } else {
                    tx.set(profileRef, profileMap)
                }

                if (profileSnap.exists() && !cleanProfile.adminIdentity.enabled && !cleanProfile.adminIdentity.isAdminIdentity) {
                    val serverIdentity = snapshotToPublicUserProfile(profileSnap)?.adminIdentity
                    if (serverIdentity != null && (serverIdentity.enabled || serverIdentity.isAdminIdentity)) {
                        profileDoc.toDomain().copy(adminIdentity = serverIdentity)
                    } else {
                        profileDoc.toDomain()
                    }
                } else {
                    profileDoc.toDomain()
                }
            }.await()

            Result.success(finalProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HandleAlreadyTakenException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertPublicProfile(profile: PublicUserProfile): Result<PublicUserProfile> {
        val currentHandle = HandleValidator.normalize(profile.handleLower.ifBlank { profile.handle })
        if (currentHandle.isNotBlank() && HandleValidator.validateFormat(currentHandle) == null) {
            return claimProfileAndHandle(profile, currentHandle)
        }
        var path = "public_profiles"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("public_profiles").document(uid)
            path = docRef.path
            val snap = docRef.get().await()
            val existingHandle = if (snap.exists()) {
                HandleValidator.normalize(
                    snap.getString("handleLower").orEmpty()
                        .ifBlank { snap.getString("handle").orEmpty() },
                )
            } else {
                ""
            }
            if (existingHandle.isNotBlank() && HandleValidator.validateFormat(existingHandle) == null) {
                return claimProfileAndHandle(
                    profile.copy(handle = existingHandle, handleLower = existingHandle),
                    existingHandle,
                )
            }
            val fallbackBase = HandleValidator.generateFallbackBase(profile.username, uid)
            val candidates = listOf(fallbackBase) + HandleValidator.buildCandidates(fallbackBase, uid)
            for (cand in candidates) {
                val res = claimProfileAndHandle(
                    profile.copy(handle = cand, handleLower = cand),
                    cand,
                )
                if (res.isSuccess) return res
                if (res.exceptionOrNull() !is HandleAlreadyTakenException) return res
            }
            val fallbackUnique = HandleValidator.normalize("user_${uid.take(8)}_${System.currentTimeMillis() % 1000}")
            claimProfileAndHandle(profile.copy(handle = fallbackUnique, handleLower = fallbackUnique), fallbackUnique)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun ensurePublicProfileProvisioned(
        profile: PublicUserProfile,
    ): Result<PublicUserProfile> {
        val uid = requireUserId()
        val profileRef = db.collection("public_profiles").document(sanitizeFirestoreDocId(uid))
        return try {
            val existingSnap = profileRef.get().await()
            if (!existingSnap.exists()) {
                val fallbackBase = HandleValidator.generateFallbackBase(profile.username, uid)
                val fallbackCandidates = listOf(fallbackBase) +
                    HandleValidator.buildCandidates(fallbackBase, uid)
                val requestedHandle = HandleValidator.normalize(
                    profile.handleLower.ifBlank { profile.handle },
                )
                val candidates = if (
                    requestedHandle.isNotBlank() &&
                    HandleValidator.validateFormat(requestedHandle) == null
                ) {
                    listOf(requestedHandle) + fallbackCandidates
                } else {
                    fallbackCandidates
                }.distinct()

                var lastError: Throwable? = null
                for (candidate in candidates) {
                    val candidateResult = ensureProfileAndHandleTransaction(
                        profile = profile.copy(userId = uid),
                        uid = uid,
                        handle = candidate,
                    )
                    if (candidateResult.isSuccess) return candidateResult
                    lastError = candidateResult.exceptionOrNull()
                    if (candidateResult.exceptionOrNull() !is HandleAlreadyTakenException) {
                        return candidateResult
                    }
                }
                Result.failure(
                    lastError ?: IllegalStateException("No hay un @usuario disponible para la provisión."),
                )
            } else {
                val existingProfile = snapshotToPublicUserProfile(existingSnap)
                    ?: PublicUserProfile(
                        userId = uid,
                        username = existingSnap.getString("username").orEmpty().ifBlank { "Explorador" }.take(40),
                        handle = existingSnap.getString("handleLower").orEmpty()
                            .ifBlank { existingSnap.getString("handle").orEmpty() },
                        handleLower = existingSnap.getString("handleLower").orEmpty()
                            .ifBlank { existingSnap.getString("handle").orEmpty() },
                        usernameLower = existingSnap.getString("usernameLower").orEmpty(),
                    )
                val normalizedHandle = HandleValidator.normalize(
                    existingProfile.handleLower.ifBlank { existingProfile.handle }
                        .ifBlank { profile.handleLower.ifBlank { profile.handle } },
                )
                if (normalizedHandle.isBlank()) {
                    val fallbackBase = HandleValidator.generateFallbackBase(existingProfile.username, uid)
                    val candidates = listOf(fallbackBase) +
                        HandleValidator.buildCandidates(fallbackBase, uid)
                    var lastError: Throwable? = null
                    for (candidate in candidates) {
                        val result = ensureProfileAndHandleTransaction(
                            profile = existingProfile,
                            uid = uid,
                            handle = candidate,
                        )
                        if (result.isSuccess) return result
                        lastError = result.exceptionOrNull()
                        if (result.exceptionOrNull() !is HandleAlreadyTakenException) return result
                    }
                    Result.failure(lastError ?: IllegalStateException("No hay un @usuario disponible."))
                } else {
                    ensureProfileAndHandleTransaction(
                        profile = existingProfile,
                        uid = uid,
                        handle = normalizedHandle,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HandleAlreadyTakenException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profileRef.path)
            Result.failure(e)
        }
    }

    private suspend fun ensureProfileAndHandleTransaction(
        profile: PublicUserProfile,
        uid: String,
        handle: String,
    ): Result<PublicUserProfile> {
        val normalizedHandle = HandleValidator.normalize(handle)
        val validationError = HandleValidator.validateFormat(normalizedHandle)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }

        val profileRef = db.collection("public_profiles").document(sanitizeFirestoreDocId(uid))
        val handleRef = db.collection("usernames").document(normalizedHandle)
        return try {
            val finalProfile = db.runTransaction { tx ->
                val profileSnap = tx.get(profileRef)
                val handleSnap = tx.get(handleRef)

                if (handleSnap.exists()) {
                    val ownerUid = handleSnap.getString("userId").orEmpty()
                    if (ownerUid != uid) {
                        throw HandleAlreadyTakenException(normalizedHandle)
                    }
                }

                if (profileSnap.exists()) {
                    val profileUid = profileSnap.getString("userId").orEmpty()
                        .ifBlank { profileSnap.id }
                    if (profileUid != uid) {
                        throw IllegalStateException("El perfil público no pertenece al UID autenticado.")
                    }
                    val existingProfile = snapshotToPublicUserProfile(profileSnap)
                        ?: profile.copy(
                            userId = uid,
                            handle = normalizedHandle,
                            handleLower = normalizedHandle,
                        )
                    val cleanName = existingProfile.username.trim().ifBlank { "Explorador" }.take(40)
                    val handleMap = mapOf(
                        "handle" to normalizedHandle,
                        "handleLower" to normalizedHandle,
                        "userId" to uid,
                        "updatedAtMs" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (handleSnap.exists()) {
                        tx.update(handleRef, handleMap)
                    } else {
                        tx.set(
                            handleRef,
                            UsernameReservationDoc(
                                handle = normalizedHandle,
                                handleLower = normalizedHandle,
                                userId = uid,
                            ).toCreateMap(uid, normalizedHandle),
                        )
                    }
                    tx.update(
                        profileRef,
                        existingProfile.copy(
                            userId = uid,
                            handle = normalizedHandle,
                            handleLower = normalizedHandle,
                            usernameLower = existingProfile.usernameLower
                                .ifBlank { cleanName.lowercase() },
                            updatedAtMs = System.currentTimeMillis(),
                        ).let { PublicUserProfileDoc.fromDomain(it, uid).toUpdateMap() },
                    )
                    existingProfile.copy(
                        userId = uid,
                        handle = normalizedHandle,
                        handleLower = normalizedHandle,
                        usernameLower = existingProfile.usernameLower
                            .ifBlank { cleanName.lowercase() },
                        updatedAtMs = System.currentTimeMillis(),
                    )
                } else {
                    val cleanProfile = profile.copy(
                        userId = uid,
                        handle = normalizedHandle,
                        handleLower = normalizedHandle,
                        usernameLower = profile.username.trim().ifBlank { "Explorador" }.lowercase(),
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    val profileDoc = PublicUserProfileDoc.fromDomain(cleanProfile, uid)
                    val profileMap = profileDoc.toCreateMap(uid)
                    val estimatedBytes = estimateFirestoreMapBytes(profileMap)
                    if (estimatedBytes > MAX_SAFE_PROFILE_PAYLOAD_BYTES) {
                        throw IllegalStateException(
                            "El perfil pesa ${estimatedBytes / 1024} KB y supera el límite seguro de 950 KB.",
                        )
                    }
                    if (handleSnap.exists()) {
                        tx.update(
                            handleRef,
                            mapOf(
                                "handle" to normalizedHandle,
                                "handleLower" to normalizedHandle,
                                "userId" to uid,
                                "updatedAtMs" to System.currentTimeMillis(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    } else {
                        tx.set(
                            handleRef,
                            UsernameReservationDoc(
                                handle = normalizedHandle,
                                handleLower = normalizedHandle,
                                userId = uid,
                            ).toCreateMap(uid, normalizedHandle),
                        )
                    }
                    tx.set(profileRef, profileMap)
                    profileDoc.toDomain()
                }
            }.await()
            Result.success(finalProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HandleAlreadyTakenException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profileRef.path)
            Result.failure(e)
        }
    }

    suspend fun getOwnPublicProfileOnce(): Result<PublicUserProfile?> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(null)
        val docRef = db.collection("public_profiles").document(sanitizeFirestoreDocId(uid))
        return try {
            val snap = docRef.get().await()
            val profile = if (snap.exists()) {
                snapshotToPublicUserProfile(snap)
            } else {
                null
            }
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updatePublicProfileFields(
        userId: String,
        fields: Map<String, Any>,
    ): Result<Unit> {
        val uid = sanitizeFirestoreDocId(userId.trim())
        if (uid.isBlank() || uid == "guest") {
            return Result.failure(IllegalArgumentException("UID inválido para actualización parcial."))
        }
        val authenticatedUid = auth.currentUser?.uid
        if (authenticatedUid != uid) {
            return Result.failure(SecurityException("No puedes modificar estadísticas públicas de otro usuario."))
        }
        val estimatedBytes = estimateFirestoreMapBytes(fields)
        if (estimatedBytes > MAX_SAFE_PROFILE_PAYLOAD_BYTES) {
            val sizeKb = estimatedBytes / 1024
            return Result.failure(
                IllegalStateException(
                    "Los datos a guardar pesan ~${sizeKb} KB y superan el límite de 950 KB en la nube.",
                ),
            )
        }
        val docRef = db.collection("public_profiles").document(uid)
        return try {
            val payload = fields.toMutableMap().apply {
                putIfAbsent("updatedAtMs", System.currentTimeMillis())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun restorePublicVisibilityIfAllowed(userId: String): Result<Boolean> {
        val uid = sanitizeFirestoreDocId(userId.trim())
        val authenticatedUid = auth.currentUser?.uid
        if (uid.isBlank() || uid == "guest" || authenticatedUid != uid) {
            return Result.failure(SecurityException("Solo puedes restaurar la visibilidad de tu propio perfil."))
        }
        val profileRef = db.collection("public_profiles").document(uid)
        return try {
            val banSnap = db.collection("user_bans").document(uid).get().await()
            val ban = banSnap.toObject(UserBanRecordDoc::class.java)?.toDomain()
            if (ban?.hidesPublicProfileAt() == true) {
                return Result.success(false)
            }

            val profileSnap = profileRef.get().await()
            if (!profileSnap.exists() || profileSnap.getBoolean("publicVisible") != false) {
                return Result.success(false)
            }

            val restoreResult = updatePublicProfileFields(uid, mapOf("publicVisible" to true))
            if (restoreResult.isFailure) {
                return Result.failure(
                    restoreResult.exceptionOrNull()
                        ?: IllegalStateException("No se pudo restaurar la visibilidad del perfil."),
                )
            }
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, profileRef.path)
            Result.failure(e)
        }
    }

    private fun estimateFirestoreMapBytes(value: Any?): Int = when (value) {
        null -> 1
        is String -> value.encodeToByteArray().size + 1
        is Number, is Boolean -> 8
        is Map<*, *> -> value.entries.sumOf { (k, v) ->
            (k?.toString()?.encodeToByteArray()?.size ?: 0) + estimateFirestoreMapBytes(v) + 2
        }
        is Collection<*> -> value.sumOf { estimateFirestoreMapBytes(it) + 1 }
        else -> 16
    }

    suspend fun purchaseStoreItemTransaction(
        item: StoreCosmeticItem,
        claimsState: PointClaimsState,
        economyConfig: EconomyConfig,
        adminGrant: UserAdminGrant?,
        redeemedBonusPoints: Int = 0,
        effectivePriceOverride: Int? = null,
        priceBreakdownNote: String = "",
    ): Result<StoreWalletState> {
        var path = "users/store_wallet/$WALLET_DOC_ID"
        return try {
            val uid = requireUserId()
            val walletRef = db.collection("users")
                .document(uid)
                .collection("store_wallet")
                .document(WALLET_DOC_ID)
            val now = System.currentTimeMillis()
            val receiptId = sanitizeFirestoreDocId("${item.itemId}_$now")
            val receiptRef = db.collection("users")
                .document(uid)
                .collection("purchase_receipts")
                .document(receiptId)
            val ledId = sanitizeFirestoreDocId("led_store_${item.itemId}_$now")
            val ledgerRef = db.collection("users")
                .document(uid)
                .collection("economy_ledger")
                .document(ledId)
            path = walletRef.path

            val walletDocRef = walletRef
            val claimsRef = db.collection("users").document(uid).collection("point_claims").document("state")
            val walletExtRef = db.collection("users").document(uid).collection("economy_wallet_ext").document("state")
            val grantRef = db.collection("admin_grants").document(uid)
            val cosmeticRef = db.collection("store_cosmetics").document(sanitizeFirestoreDocId(item.itemId))

            val resultWallet = db.runTransaction { tx ->
                val walletSnap = tx.get(walletDocRef)
                val claimsSnap = tx.get(claimsRef)
                val walletExtSnap = tx.get(walletExtRef)
                val grantSnap = tx.get(grantRef)
                val cosmeticSnap = tx.get(cosmeticRef)

                val currentWallet = if (walletSnap.exists()) {
                    walletSnap.toObject(
                        StoreWalletDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )?.toDomain() ?: StoreWalletState()
                } else {
                    StoreWalletState()
                }
                if (item.itemId in currentWallet.ownedItemIds) {
                    return@runTransaction currentWallet
                }

                if (cosmeticSnap.exists() && cosmeticSnap.getBoolean("active") == false) {
                    throw IllegalStateException("Este artículo ya no está disponible en la tienda.")
                }

                val liveClaims = if (claimsSnap.exists()) {
                    claimsSnap.toObject(
                        PointClaimsDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )?.toDomain() ?: claimsState
                } else {
                    claimsState
                }
                val liveBonus = if (grantSnap.exists()) {
                    (grantSnap.getLong("bonusPoints") ?: 0L).toInt().coerceAtLeast(0)
                } else {
                    (adminGrant?.bonusPoints ?: 0).coerceAtLeast(0)
                }
                val livePenalty = if (grantSnap.exists()) {
                    (grantSnap.getLong("penaltyPoints") ?: 0L).toInt().coerceAtLeast(0)
                } else {
                    (adminGrant?.penaltyPoints ?: 0).coerceAtLeast(0)
                }
                val liveExtInflow = if (walletExtSnap.exists()) {
                    ((walletExtSnap.getLong("extraEarnedPoints") ?: 0L) +
                        (walletExtSnap.getLong("giftsReceivedPoints") ?: 0L) +
                        (walletExtSnap.getLong("auctionRefundPoints") ?: 0L) +
                        (walletExtSnap.getLong("adminEmitPoints") ?: 0L)).toInt()
                } else {
                    0
                }
                val liveExtOutflow = if (walletExtSnap.exists()) {
                    ((walletExtSnap.getLong("extraSpentPoints") ?: 0L) +
                        (walletExtSnap.getLong("giftsSentPoints") ?: 0L) +
                        (walletExtSnap.getLong("auctionEscrowPoints") ?: 0L) +
                        (walletExtSnap.getLong("adminBurnPoints") ?: 0L)).toInt()
                } else {
                    0
                }
                val liveExtTradeVol = if (walletExtSnap.exists()) {
                    (walletExtSnap.getLong("tradeVolumePoints") ?: 0L).toInt().coerceAtLeast(0)
                } else {
                    0
                }
                val liveExtLifetime = if (walletExtSnap.exists()) {
                    ((walletExtSnap.getLong("lifetimeFromMissionsEvents") ?: 0L) +
                        (walletExtSnap.getLong("adminEmitPoints") ?: 0L)).toInt().coerceAtLeast(0)
                } else {
                    0
                }
                val summaryBase = PointsEconomySummary.fromClaimsAndEconomy(
                    claims = liveClaims,
                    economy = economyConfig,
                    bonusPoints = liveBonus,
                    spentPoints = currentWallet.spentPoints,
                    redeemedBonusPoints = redeemedBonusPoints,
                    penaltyPoints = livePenalty,
                )
                val available = (summaryBase.availablePoints + (liveExtInflow - liveExtOutflow)).coerceAtLeast(0)
                val basePrice = if (cosmeticSnap.exists()) {
                    (cosmeticSnap.getLong("pricePoints") ?: item.pricePoints.toLong()).toInt().coerceAtLeast(0)
                } else {
                    item.pricePoints.coerceAtLeast(0)
                }
                // Guard effective price override against unreasonable tampering (max 25% discount from rank/market).
                val minAllowedPrice = if (basePrice == 0 || item.isFreeStarter) 0 else (basePrice * 0.65f).toInt().coerceAtLeast(1)
                val price = if (effectivePriceOverride != null && effectivePriceOverride >= minAllowedPrice) {
                    effectivePriceOverride.coerceAtLeast(0)
                } else {
                    basePrice
                }
                if (available < price) {
                    val missing = price - available
                    throw IllegalStateException("Te faltan $missing pts para desbloquear \"${item.title}\".")
                }

                val nextOwned = (currentWallet.ownedItemIds + item.itemId).distinct().take(300)
                val nextSpent = (currentWallet.spentPoints + price).coerceAtLeast(0)
                val nextDoc = StoreWalletDoc(
                    userId = uid,
                    ownedItemIds = nextOwned,
                    spentPoints = nextSpent.toLong(),
                    updatedAtMs = now,
                )
                val receiptDoc = PurchaseReceiptDoc(
                    receiptId = receiptId,
                    userId = uid,
                    itemId = item.itemId,
                    itemTitle = item.title.take(60),
                    pricePoints = price.toLong(),
                    createdAtMs = now,
                )

                tx.set(receiptRef, receiptDoc.toCreateMap(uid))
                if (walletSnap.exists()) {
                    tx.update(walletDocRef, nextDoc.toUpdateMap())
                } else {
                    tx.set(walletDocRef, nextDoc.toCreateMap(uid))
                }
                if (price > 0) {
                    if (walletExtSnap.exists()) {
                        tx.update(
                            walletExtRef,
                            mapOf(
                                "tradeVolumePoints" to (liveExtTradeVol + price).toLong(),
                                "updatedAtMs" to now,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    } else {
                        tx.set(
                            walletExtRef,
                            com.example.data.remote.firebase.economy.EconomyWalletExtDoc.toFullMap(
                                com.example.domain.model.economy.EconomyWalletExt(
                                    userId = uid,
                                    tradeVolumePoints = price,
                                    seasonId = economyConfig.activeSeasonId,
                                    updatedAtMs = now,
                                ),
                                includeCreatedAt = true,
                            ),
                        )
                    }
                    val noteText = if (priceBreakdownNote.isNotBlank()) {
                        "Compra: ${item.title} ($priceBreakdownNote)".take(180)
                    } else {
                        "Compra: ${item.title}".take(180)
                    }
                    tx.set(
                        ledgerRef,
                        com.example.data.remote.firebase.economy.EconomyLedgerDoc.toCreateMap(
                            com.example.domain.model.economy.EconomyLedgerEntry(
                                entryId = ledId,
                                userId = uid,
                                type = com.example.domain.model.economy.EconomyLedgerType.STORE_PURCHASE,
                                amountDelta = -price,
                                balanceAfter = (available - price).coerceAtLeast(0),
                                lifetimeAfter = (summaryBase.totalEarned + liveExtLifetime).coerceAtLeast(0),
                                referenceId = item.itemId,
                                note = noteText,
                                seasonId = economyConfig.activeSeasonId,
                                createdAtMs = now,
                            ),
                        ),
                    )
                }
                nextDoc.toDomain()
            }.await()

            Result.success(resultWallet)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStoreWallet(wallet: StoreWalletState): Result<StoreWalletState> {
        var path = "users/store_wallet/$WALLET_DOC_ID"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users")
                .document(uid)
                .collection("store_wallet")
                .document(WALLET_DOC_ID)
            path = docRef.path
            val doc = StoreWalletDoc(
                userId = uid,
                ownedItemIds = wallet.ownedItemIds.distinct().take(300),
                spentPoints = wallet.spentPoints.toLong().coerceAtLeast(0L),
                updatedAtMs = System.currentTimeMillis(),
            )
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(doc.toUpdateMap()).await()
            } else {
                docRef.set(doc.toCreateMap(uid)).await()
            }
            Result.success(doc.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertAdminStoreCosmetic(item: StoreCosmeticItem): Result<StoreCosmeticItem> {
        val rawId = item.itemId.ifBlank {
            "store_${item.category.name.lowercase()}_${System.currentTimeMillis()}"
        }
        val docId = sanitizeFirestoreDocId(rawId)
        val path = "store_cosmetics/$docId"
        return try {
            val actorEmail = requireCatalogAdminActor()
            val cleanTitle = item.title.trim()
            require(cleanTitle.length >= 2) { "El título debe tener al menos 2 caracteres." }
            val docRef = db.collection("store_cosmetics").document(docId)
            val exists = docRef.get().await().exists()
            val doc = StoreCosmeticDoc.fromDomain(
                item = item.copy(itemId = docId, title = cleanTitle),
                creator = actorEmail,
            )
            if (exists) {
                docRef.update(doc.toUpdateMap()).await()
            } else {
                docRef.set(doc.toCreateMap(actorEmail)).await()
            }
            writeAdminAuditLog(db, auth, "CATALOG_UPSERT", docId, "Artículo \"${cleanTitle}\" guardado (${item.pricePoints} pts).")
            Result.success(doc.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAdminStoreCosmetic(itemId: String): Result<Unit> {
        val docId = sanitizeFirestoreDocId(itemId)
        val path = "store_cosmetics/$docId"
        return try {
            requireCatalogAdminActor()
            db.collection("store_cosmetics").document(docId).delete().await()
            writeAdminAuditLog(db, auth, "CATALOG_DELETE", docId, "Artículo eliminado del catálogo global.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncFullPublicLibrary(
        savedAnime: List<SavedAnimeEntity>,
        showPublicLibrary: Boolean,
        visibleStatuses: List<WatchStatus>,
    ): Result<Unit> {
        var colPath = "public_profiles/public_library"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("public_profiles").document(uid).collection("public_library")
            colPath = colRef.path

            val existingDocs = colRef.get().await().documents
            val existingIds = existingDocs.map { it.id }.toSet()

            val targetItems = if (!showPublicLibrary) {
                emptyList()
            } else {
                val allowed = visibleStatuses.map { it.name }.toSet()
                savedAnime.filter { it.watchStatus in allowed }
            }
            val targetByDocId = targetItems.associateBy { sanitizeFirestoreDocId(it.slug) }

            val toDelete = existingIds - targetByDocId.keys
            toDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { docId -> batch.delete(colRef.document(docId)) }
                batch.commit().await()
            }

            targetByDocId.entries.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (docId, entity) ->
                    val docRef = colRef.document(docId)
                    val model = PublicLibraryItemDoc.fromSavedEntity(entity, uid)
                    if (docId in existingIds) {
                        batch.update(docRef, model.toUpdateMap())
                    } else {
                        batch.set(docRef, model.toCreateMap(uid))
                    }
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    suspend fun upsertPublicLibraryItemIfVisible(
        entity: SavedAnimeEntity,
        showPublicLibrary: Boolean,
        visibleStatuses: List<WatchStatus>,
    ): Result<Unit> {
        val docId = sanitizeFirestoreDocId(entity.slug)
        var path = "public_profiles/public_library/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("public_profiles")
                .document(uid)
                .collection("public_library")
                .document(docId)
            path = docRef.path

            val isVisible = showPublicLibrary && visibleStatuses.any { it.name == entity.watchStatus }
            val exists = docRef.get().await().exists()
            if (!isVisible) {
                if (exists) docRef.delete().await()
                return Result.success(Unit)
            }

            val model = PublicLibraryItemDoc.fromSavedEntity(entity, uid)
            if (exists) {
                docRef.update(model.toUpdateMap()).await()
            } else {
                docRef.set(model.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePublicLibraryItem(slug: String): Result<Unit> {
        val docId = sanitizeFirestoreDocId(slug)
        var path = "public_profiles/public_library/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("public_profiles")
                .document(uid)
                .collection("public_library")
                .document(docId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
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
        const val WALLET_DOC_ID = "state"
        private const val MAX_SAFE_PROFILE_PAYLOAD_BYTES = 950_000
    }
}
