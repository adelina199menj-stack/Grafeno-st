package com.example.data.remote.firebase

import android.content.Context
import android.util.Log
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.core.concurrency.AppDispatchers
import com.example.data.local.KoriDao
import com.example.data.local.PlaybackSessionEntity
import com.example.data.local.SavedAnimeEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.WatchHistoryEntity
import com.example.domain.model.HandleValidator
import com.example.domain.model.MediaSourceType
import com.example.domain.model.PointClaimsState
import com.example.domain.model.ProfileArtworkCatalog
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.WatchStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface CloudSyncState {
    data object Idle : CloudSyncState
    data object Syncing : CloudSyncState
    data class Synced(val lastSyncedAtMs: Long, val syncedItemsCount: Int) : CloudSyncState
    data class Error(val message: String) : CloudSyncState
}

data class PendingHandleCollision(
    val uid: String,
    val attemptedHandle: String,
    val draftProfile: PublicUserProfile,
    val suggestions: List<String>,
)

internal fun requireLocalCleanupSessionMatch(activeUid: String?, requestedUid: String?) {
    check(activeUid == null || activeUid == requestedUid) {
        "La sesión activa cambió; no se limpiarán datos locales de otra cuenta."
    }
}

class FirestoreSyncCoordinator(
    private val firestoreRepo: FirestoreSyncRepository,
    private val dao: KoriDao,
    private val preferences: UserPreferencesRepository,
    private val auth: FirebaseAuth = Firebase.auth,
    private val communityRepo: CommunityProfileRepository? = null,
    context: Context? = null,
) {
    companion object {
        private const val MAX_PROVISION_ATTEMPTS = 3
    }

    private val scope = CoroutineScope(SupervisorJob() + AppDispatchers.io)
    private val sessionMutex = Mutex()

    private val _syncState = MutableStateFlow<CloudSyncState>(CloudSyncState.Idle)
    val syncState: StateFlow<CloudSyncState> = _syncState.asStateFlow()

    private val _pendingHandleCollision = MutableStateFlow<PendingHandleCollision?>(null)
    val pendingHandleCollision: StateFlow<PendingHandleCollision?> = _pendingHandleCollision.asStateFlow()

    private var activeUid: String? = null
    private var listenerJobs: List<Job> = emptyList()
    private var knownRemoteSavedSlugs: Set<String> = emptySet()
    private var knownRemoteHistoryKeys: Set<String> = emptySet()
    private val provisionAttempts = mutableMapOf<String, Int>()

    init {
        val connectivityManager =
            context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        connectivityManager?.registerNetworkCallback(
            NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build(),
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val uid = activeUid ?: auth.currentUser?.uid ?: return
                    scope.launch { drainPendingCloudSync(uid) }
                }
            },
        )
    }

    private fun nextProvisionAttempt(uid: String, reset: Boolean = false): Int {
        if (reset) provisionAttempts.remove(uid)
        val current = provisionAttempts.getOrDefault(uid, 0)
        if (current >= MAX_PROVISION_ATTEMPTS) {
            provisionAttempts[uid] = MAX_PROVISION_ATTEMPTS + 1
            return MAX_PROVISION_ATTEMPTS + 1
        }
        val next = current + 1
        provisionAttempts[uid] = next
        return next
    }

    private fun canProvisionAgain(uid: String): Boolean =
        (provisionAttempts[uid] ?: 0) <= MAX_PROVISION_ATTEMPTS

    fun resetProvisionAttempts(uid: String) {
        provisionAttempts.remove(uid)
    }

    private fun provisionFailure(
        uid: String,
        stage: ProfileProvisionStage,
        operation: String,
        error: Throwable,
    ) {
        val attempt = provisionAttempts[uid] ?: 1
        ProfileProvisionLogger.failure(
            uid = uid,
            stage = stage,
            operation = operation,
            attempt = attempt,
            error = error,
        )
    }

    suspend fun startSession(user: FirebaseUser) {
        val uid = user.uid
        if (uid.isBlank()) return

        sessionMutex.withLock {
            if (activeUid == uid && listenerJobs.any { it.isActive }) {
                return
            }
            stopListenersLocked()
            activeUid = uid
            _syncState.value = CloudSyncState.Syncing

            try {
                if (preferences.isAccountDeletionPending(uid)) {
                    _syncState.value = CloudSyncState.Error(
                        "La eliminación de esta cuenta quedó pendiente. Reanúdala desde Ajustes antes de sincronizar.",
                    )
                    return
                }
                nextProvisionAttempt(uid)
                if (!canProvisionAgain(uid)) {
                    _syncState.value = CloudSyncState.Error(
                        "La provisión alcanzó el límite de reintentos. Inicia la sincronización manualmente.",
                    )
                    return
                }
                preferences.clearLegacyUnscopedUserKeys()
                val previousUid = preferences.getLastSyncedUid()
                val lastScope = preferences.getLastActiveScope()

                // Probe cloud before deciding whether local Room/guest draft belongs to this account.
                // Never treat a network/offline read error as a missing remote profile.
                val remoteProfileResult = firestoreRepo.getUserProfile(uid)
                val remotePublicResult = communityRepo?.getOwnPublicProfileOnce()
                val sameAccount = previousUid == uid
                if (remoteProfileResult.isFailure || remotePublicResult?.isFailure == true) {
                    val failure = remoteProfileResult.exceptionOrNull()
                        ?: remotePublicResult?.exceptionOrNull()
                    if (!sameAccount) {
                        _syncState.value = CloudSyncState.Error(
                            failure?.localizedMessage ?: "Sin conexión para verificar tu cuenta en la nube.",
                        )
                        return
                    }
                    throw failure ?: IllegalStateException("No se pudo leer el perfil remoto.")
                }

                val remoteProfileProbe = remoteProfileResult.getOrNull()
                val remotePublicProbe = remotePublicResult?.getOrNull()
                val isGuestOnboardingNewAccount = lastScope == "guest" &&
                    remoteProfileProbe == null &&
                    remotePublicProbe == null

                if (!sameAccount && !isGuestOnboardingNewAccount) {
                    dao.clearSavedAnime()
                    dao.clearWatchHistory()
                    dao.clearPlaybackSessions()
                }
                if (lastScope == "guest" && !isGuestOnboardingNewAccount) {
                    preferences.clearUserScope("guest")
                }

                preferences.setLastSyncedUid(uid)
                preferences.setLastActiveScope(preferences.scopeKeyFor(uid))

                performInitialMerge(
                    user = user,
                    pushLocalData = sameAccount || isGuestOnboardingNewAccount,
                    isGuestOnboardingNewAccount = isGuestOnboardingNewAccount,
                    prefetchedProfile = remoteProfileProbe,
                )
                attachRealtimeListenersLocked(uid)
                scope.launch { drainPendingCloudSync(uid) }

                val savedCount = dao.observeSavedAnime().first().size
                _syncState.value = CloudSyncState.Synced(
                    lastSyncedAtMs = System.currentTimeMillis(),
                    syncedItemsCount = savedCount,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _syncState.value = CloudSyncState.Error(
                    e.localizedMessage ?: "No se pudo sincronizar con la nube.",
                )
            }
        }
    }

    suspend fun syncNow() {
        val user = auth.currentUser ?: return
        if (preferences.isAccountDeletionPending(user.uid)) return
        sessionMutex.withLock {
            if (preferences.isAccountDeletionPending(user.uid)) return@withLock
            nextProvisionAttempt(user.uid, reset = true)
            _syncState.value = CloudSyncState.Syncing
            try {
                performInitialMerge(
                    user = user,
                    pushLocalData = true,
                    isGuestOnboardingNewAccount = false,
                )
                val savedCount = dao.observeSavedAnime().first().size
                _syncState.value = CloudSyncState.Synced(
                    lastSyncedAtMs = System.currentTimeMillis(),
                    syncedItemsCount = savedCount,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _syncState.value = CloudSyncState.Error(
                    e.localizedMessage ?: "Error al sincronizar.",
                )
            }
        }
    }

    suspend fun prepareForSignOut() {
        sessionMutex.withLock {
            val uidBefore = activeUid ?: preferences.getLastSyncedUid()
            stopListenersLocked()
            activeUid = null
            knownRemoteSavedSlugs = emptySet()
            knownRemoteHistoryKeys = emptySet()
            _pendingHandleCollision.value = null
            preferences.setLastSyncedUid(null)
            preferences.setLastActiveScope(null)
            preferences.clearUserScope(uidBefore)
            if (uidBefore != null) preferences.clearPendingCloudSync(uidBefore)
            dao.clearSavedAnime()
            dao.clearWatchHistory()
            dao.clearPlaybackSessions()
            dao.clearSearchHistory()
            _syncState.value = CloudSyncState.Idle
        }
    }

    suspend fun stopSessionListeners() {
        sessionMutex.withLock {
            stopListenersLocked()
            activeUid = null
        }
    }

    fun stopSessionListenersAsync(expectedUserId: String? = null) {
        scope.launch {
            sessionMutex.withLock {
                if (expectedUserId != null && activeUid != expectedUserId) {
                    return@withLock
                }
                stopListenersLocked()
                activeUid = null
            }
        }
    }

    suspend fun deleteAccountData(userId: String): Result<Unit> =
        sessionMutex.withLock {
            stopListenersLocked()
            activeUid = null
            knownRemoteSavedSlugs = emptySet()
            knownRemoteHistoryKeys = emptySet()
            _pendingHandleCollision.value = null
            _syncState.value = CloudSyncState.Idle
            preferences.clearPendingCloudSync(userId)
            firestoreRepo.deleteAllUserCloudData(userId)
        }

    suspend fun wipeLocalAccountData(userIdOrGuest: String?) {
        sessionMutex.withLock {
            val requestedUid = userIdOrGuest?.takeIf { it.isNotBlank() && it != "guest" }
            requireLocalCleanupSessionMatch(activeUid, requestedUid)
            stopListenersLocked()
            activeUid = null
            knownRemoteSavedSlugs = emptySet()
            knownRemoteHistoryKeys = emptySet()
            _pendingHandleCollision.value = null
            preferences.wipeAllAccountLocalData(userIdOrGuest)
            if (!userIdOrGuest.isNullOrBlank()) preferences.clearPendingCloudSync(userIdOrGuest)
            dao.clearSavedAnime()
            dao.clearWatchHistory()
            dao.clearPlaybackSessions()
            dao.clearSearchHistory()
            _syncState.value = CloudSyncState.Idle
        }
    }

    suspend fun checkHandleAvailability(rawHandle: String, excludeUid: String? = null): Result<Boolean> {
        val repo = communityRepo ?: return Result.failure(IllegalStateException("Repositorio no disponible."))
        return repo.checkHandleAvailability(rawHandle, excludeUid)
    }

    suspend fun resolveHandleCollision(chosenHandle: String): Result<PublicUserProfile> {
        val pending = _pendingHandleCollision.value
            ?: return Result.failure(IllegalStateException("No hay conflicto de @usuario pendiente."))
        val repo = communityRepo
            ?: return Result.failure(IllegalStateException("Repositorio no disponible."))
        val normalized = HandleValidator.normalize(chosenHandle)
        val validationError = HandleValidator.validateFormat(normalized)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        val res = repo.claimProfileAndHandle(
            profile = pending.draftProfile.copy(
                userId = pending.uid,
                handle = normalized,
                handleLower = normalized,
                updatedAtMs = System.currentTimeMillis(),
            ),
            requestedHandle = normalized,
        )
        return res.fold(
            onSuccess = { saved ->
                preferences.saveLocalProfileFor(pending.uid, saved)
                _pendingHandleCollision.value = null
                Result.success(saved)
            },
            onFailure = { error ->
                if (error is HandleAlreadyTakenException) {
                    val refreshed = repo.suggestAvailableHandles(normalized, pending.uid)
                        .getOrDefault(HandleValidator.buildCandidates(normalized, pending.uid))
                    _pendingHandleCollision.value = pending.copy(
                        attemptedHandle = normalized,
                        suggestions = refreshed,
                    )
                }
                Result.failure(error)
            },
        )
    }

    suspend fun dismissHandleCollisionWithAutoAssign(): Result<PublicUserProfile> {
        val pending = _pendingHandleCollision.value
            ?: return Result.failure(IllegalStateException("No hay conflicto de @usuario pendiente."))
        val repo = communityRepo
            ?: return Result.failure(IllegalStateException("Repositorio no disponible."))
        val res = repo.upsertPublicProfile(
            pending.draftProfile.copy(
                userId = pending.uid,
                handle = "",
                handleLower = "",
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
        res.onSuccess { saved ->
            preferences.saveLocalProfileFor(pending.uid, saved)
            _pendingHandleCollision.value = null
        }
        return res
    }

    private suspend fun stopListenersLocked() {
        listenerJobs.forEach { job ->
            job.cancelAndJoin()
        }
        listenerJobs = emptyList()
    }

    private suspend fun performInitialMerge(
        user: FirebaseUser,
        pushLocalData: Boolean,
        isGuestOnboardingNewAccount: Boolean,
        prefetchedProfile: UserProfileDoc? = null,
    ) {
        val uid = user.uid

        // 1. User profile & preferences
        val remoteProfile = prefetchedProfile ?: firestoreRepo.getUserProfile(uid).getOrThrow()
        val localSettings = preferences.settingsFlow.first()
        val localSettingsUpdatedAt = preferences.getSettingsUpdatedAtMs()
        if (remoteProfile == null) {
            firestoreRepo.upsertUserProfile(
                user = user,
                settings = localSettings,
                updatedAtMs = localSettingsUpdatedAt.coerceAtLeast(System.currentTimeMillis()),
            ).getOrThrow()
        } else if (!pushLocalData || remoteProfile.updatedAtMs >= localSettingsUpdatedAt) {
            preferences.applyRemoteSettings(
                remote = remoteProfile.applyToSettings(localSettings),
                remoteUpdatedAtMs = remoteProfile.updatedAtMs,
            )
        } else if (localSettingsUpdatedAt > remoteProfile.updatedAtMs) {
            firestoreRepo.upsertUserProfile(
                user = user,
                settings = localSettings,
                updatedAtMs = localSettingsUpdatedAt,
            ).getOrThrow()
        }
        ProfileProvisionLogger.success(
            uid = uid,
            stage = ProfileProvisionStage.PRIVATE_PROFILE,
            operation = "ensure_private_profile",
            attempt = provisionAttempts[uid] ?: 1,
        )

        // 2. Saved anime library
        val remoteSaved = firestoreRepo.getSavedAnimeList(uid).getOrThrow()
        val remoteSavedBySlug = remoteSaved.associateBy { it.slug }
        knownRemoteSavedSlugs = remoteSavedBySlug.keys
        val localSavedBySlug = dao.observeSavedAnime().first().associateBy { it.slug }

        remoteSaved.forEach { remote ->
            val local = localSavedBySlug[remote.slug]
            if (local == null || remote.updatedAtMs > local.updatedAt) {
                dao.upsertSavedAnime(remote.toRoomEntity())
            }
        }
        if (pushLocalData) {
            localSavedBySlug.values.forEach { local ->
                val remote = remoteSavedBySlug[local.slug]
                if (remote == null || local.updatedAt > remote.updatedAtMs) {
                    firestoreRepo.upsertSavedAnime(local)
                }
            }
        }

        // 3. Watch history
        val remoteHistory = firestoreRepo.getWatchHistoryList(uid).getOrThrow()
        val remoteHistoryByKey = remoteHistory.associateBy { it.entryKey }
        knownRemoteHistoryKeys = remoteHistoryByKey.keys
        val localHistoryByKey = dao.observeHistory().first().associateBy { it.key }

        remoteHistory.forEach { remote ->
            val local = localHistoryByKey[remote.entryKey]
            if (local == null || remote.watchedAtMs > local.watchedAt) {
                dao.upsertWatchHistory(remote.toRoomEntity())
            }
        }
        if (pushLocalData) {
            localHistoryByKey.values.forEach { local ->
                val remote = remoteHistoryByKey[local.key]
                if (remote == null || local.watchedAt > remote.watchedAtMs) {
                    firestoreRepo.upsertWatchHistory(local)
                }
            }
        }

        // 4. Playback sessions
        val remoteSessions = firestoreRepo.getPlaybackSessionsList(uid).getOrThrow()
        val localSessions = dao.observePlaybackSessions().first()
        val localBySignature = localSessions.associateBy {
            PlaybackSessionDoc.deterministicSessionKey(it.slug, it.episodeNumber, it.startedAtMs)
        }
        val remoteBySignature = remoteSessions.associateBy {
            PlaybackSessionDoc.deterministicSessionKey(it.slug, it.episodeNumber.toInt(), it.startedAtMs)
        }

        remoteSessions.forEach { remote ->
            val key = PlaybackSessionDoc.deterministicSessionKey(
                remote.slug,
                remote.episodeNumber.toInt(),
                remote.startedAtMs,
            )
            val local = localBySignature[key]
            if (local == null) {
                dao.insertPlaybackSession(remote.toRoomEntity())
            } else if (remote.watchedDurationMs > local.watchedDurationMs) {
                dao.updatePlaybackSession(
                    id = local.id,
                    endedAtMs = remote.endedAtMs,
                    watchedDurationMs = remote.watchedDurationMs,
                    playbackSpeed = remote.playbackSpeed.toFloat(),
                )
            }
        }
        if (pushLocalData) {
            localSessions.forEach { local ->
                val key = PlaybackSessionDoc.deterministicSessionKey(
                    local.slug,
                    local.episodeNumber,
                    local.startedAtMs,
                )
                val remote = remoteBySignature[key]
                if (remote == null || local.watchedDurationMs > remote.watchedDurationMs) {
                    firestoreRepo.upsertPlaybackSession(local)
                }
            }
        }

        // 5. Public community profile, wallet, point claims & public library mirror
        syncPublicProfileAndLibraryInternal(
            user = user,
            isGuestOnboardingNewAccount = isGuestOnboardingNewAccount,
        )
    }

    private suspend fun syncPublicProfileAndLibraryInternal(
        user: FirebaseUser,
        isGuestOnboardingNewAccount: Boolean,
    ) {
        val repo = communityRepo ?: return
        val uid = user.uid
        try {
            val saved = dao.observeSavedAnime().first()
            val historyCount = dao.observeHistory().first().size
            val watchingCount = saved.count { it.watchStatus == WatchStatus.WATCHING.name }
            val completedCount = saved.count { it.watchStatus == WatchStatus.COMPLETED.name }
            val historySnapshot = dao.observeHistory().first()
            val playbackSnapshot = dao.observePlaybackSessions().first()
            val latestWatch = historySnapshot.maxByOrNull { it.watchedAt }
            val totalWatchMinutes = (playbackSnapshot.sumOf {
                it.watchedDurationMs.coerceAtLeast(0L)
            } / 60_000L).toInt().coerceAtLeast(0)

            val guestOnboarding = if (isGuestOnboardingNewAccount) {
                preferences.consumeGuestOnboardingState()
            } else {
                null
            }

            // Merge PointClaimsState strictly inside this UID's scope
            val remoteClaimsResult = repo.getPointClaimsOnce(uid)
            val remoteClaims = if (remoteClaimsResult.isSuccess) {
                remoteClaimsResult.getOrNull()
            } else {
                Log.w("FirestoreSync", "getPointClaimsOnce failed for $uid: ${remoteClaimsResult.exceptionOrNull()?.message}")
                null
            }
            val localClaims = preferences.pointClaimsFlowFor(uid).first()
            val guestClaims = guestOnboarding?.third
            val mergedClaims = mergePointClaims(
                remoteClaims = remoteClaims,
                localClaims = localClaims,
                guestClaims = guestClaims,
            )
            preferences.savePointClaimsFor(uid, mergedClaims)
            val hasClaimData = mergedClaims.lifetimeEarnedPoints > 0 ||
                mergedClaims.claimedEpisodeKeys.isNotEmpty() ||
                mergedClaims.claimedCompletedSlugs.isNotEmpty() ||
                mergedClaims.claimedSavedSlugs.isNotEmpty()
            if (remoteClaimsResult.isSuccess && hasClaimData && mergedClaims != remoteClaims) {
                repo.savePointClaims(uid, mergedClaims)
            }

            // Hydrate StoreWallet strictly for this UID (never copy another account's wallet)
            val remoteWallet = (repo.observeStoreWallet(uid).first() as? CommunityLoadState.Success)?.data
            val guestWallet = guestOnboarding?.second
            if (remoteWallet != null) {
                preferences.saveLocalStoreWalletFor(uid, remoteWallet)
            } else if (isGuestOnboardingNewAccount && guestWallet != null &&
                (guestWallet.ownedItemIds.isNotEmpty() || guestWallet.spentPoints > 0)
            ) {
                val migrated = guestWallet.copy(updatedAtMs = System.currentTimeMillis())
                preferences.saveLocalStoreWalletFor(uid, migrated)
                repo.saveStoreWallet(migrated)
            }

            // Authoritative public profile hydration — NEVER treat a read error as a missing profile
            val existingRemoteResult = repo.getOwnPublicProfileOnce()
            if (existingRemoteResult.isFailure) {
                val err = existingRemoteResult.exceptionOrNull()
                provisionFailure(
                    uid = uid,
                    stage = ProfileProvisionStage.PUBLIC_PROFILE,
                    operation = "get_own_public_profile",
                    error = err ?: IllegalStateException("Public profile read failed"),
                )
                _syncState.value = CloudSyncState.Error(
                    err?.localizedMessage ?: "No se pudo verificar tu perfil en la nube.",
                )
                return
            }
            var existingRemote = existingRemoteResult.getOrNull()
            if (existingRemote?.publicVisible == false) {
                val restoreResult = repo.restorePublicVisibilityIfAllowed(uid)
                if (restoreResult.isSuccess && restoreResult.getOrNull() == true) {
                    existingRemote = existingRemote.copy(publicVisible = true)
                } else if (restoreResult.isFailure) {
                    provisionFailure(
                        uid = uid,
                        stage = ProfileProvisionStage.PUBLIC_PROFILE,
                        operation = "restore_expired_public_visibility",
                        error = restoreResult.exceptionOrNull()
                            ?: IllegalStateException("Public profile visibility restoration failed"),
                    )
                }
            }
            val genresMap = preferences.savedGenresMapFlow.first()
            val computedGenreStats = com.example.domain.model.GenreAffinityCalculator.computeAffinity(
                saved = saved,
                history = historySnapshot,
                genresMap = genresMap,
                pinnedSlugs = existingRemote?.pinnedFavorites?.map { it.slug }?.toSet().orEmpty(),
            )
            val savedProfile = if (existingRemote != null) {
                val now = System.currentTimeMillis()
                // Only update counters and derived genre affinity on sync; never overwrite avatar, banner, frame, audio, or adminIdentity
                val countsUpdate = mutableMapOf<String, Any>(
                    "savedCount" to saved.size.toLong(),
                    "watchingCount" to watchingCount.toLong(),
                    "completedCount" to completedCount.toLong(),
                    "watchedEpisodesCount" to historyCount.toLong(),
                    "recentActivityTitle" to (latestWatch?.animeTitle ?: existingRemote.recentActivityTitle),
                    "recentActivityDetail" to (latestWatch?.let { "Visto episodio ${it.episodeNumber}" } ?: existingRemote.recentActivityDetail),
                    "totalWatchMinutes" to totalWatchMinutes.toLong(),
                    "updatedAtMs" to now,
                )
                val genrePayload = computedGenreStats.ifEmpty {
                    com.example.domain.model.GenreAffinityCalculator.sanitizeGenreStats(existingRemote.genreStats)
                }
                if (com.example.domain.model.GenreAffinityCalculator.hasMeaningfulDifference(existingRemote.genreStats, genrePayload)) {
                    countsUpdate["genreStats"] = genrePayload.take(6).map { entry ->
                        mapOf(
                            "genre" to entry.genre.take(32),
                            "count" to entry.count.coerceAtLeast(0),
                            "percentage" to entry.percentage.coerceIn(0, 100),
                        )
                    }
                }
                val patchRes = repo.updatePublicProfileFields(uid, countsUpdate)
                if (patchRes.isFailure) {
                    provisionFailure(
                        uid = uid,
                        stage = ProfileProvisionStage.PUBLIC_PROFILE,
                        operation = "update_public_profile_counts",
                        error = patchRes.exceptionOrNull() ?: IllegalStateException("Counts update failed"),
                    )
                }
                val provisionRes = repo.ensurePublicProfileProvisioned(existingRemote)
                if (provisionRes.isSuccess) {
                    ProfileProvisionLogger.success(
                        uid = uid,
                        stage = ProfileProvisionStage.USERNAME_RESERVATION,
                        operation = "ensure_public_profile_and_handle",
                        attempt = provisionAttempts[uid] ?: 1,
                    )
                } else {
                    provisionFailure(
                        uid = uid,
                        stage = ProfileProvisionStage.USERNAME_RESERVATION,
                        operation = "ensure_public_profile_and_handle",
                        error = provisionRes.exceptionOrNull()
                            ?: IllegalStateException("Public profile provisioning failed"),
                    )
                    throw provisionRes.exceptionOrNull()
                        ?: IllegalStateException("No se pudo completar la reserva del perfil público.")
                }
                val hydrated = existingRemote.copy(
                    userId = uid,
                    genreStats = genrePayload,
                    savedCount = saved.size,
                    watchingCount = watchingCount,
                    completedCount = completedCount,
                    watchedEpisodesCount = historyCount,
                    recentActivityTitle = latestWatch?.animeTitle ?: existingRemote.recentActivityTitle,
                    recentActivityDetail = latestWatch?.let { "Visto episodio ${it.episodeNumber}" }
                        ?: existingRemote.recentActivityDetail,
                    totalWatchMinutes = totalWatchMinutes,
                    updatedAtMs = if (patchRes.isSuccess) now else existingRemote.updatedAtMs,
                )
                // Keep local copy synchronized with server-authoritative profile (including adminIdentity)
                val localProfile = preferences.localProfileFlowFor(uid).first()
                val authoritative = if (existingRemote.updatedAtMs >= localProfile.updatedAtMs) {
                    hydrated
                } else {
                    localProfile.copy(
                        adminIdentity = if (existingRemote.adminIdentity.enabled || existingRemote.adminIdentity.isAdminIdentity) {
                            existingRemote.adminIdentity
                        } else {
                            localProfile.adminIdentity
                        },
                        savedCount = saved.size,
                        watchingCount = watchingCount,
                        completedCount = completedCount,
                        watchedEpisodesCount = historyCount,
                    )
                }
                preferences.saveLocalProfileFor(uid, authoritative)
                authoritative
            } else {
                val seedDraft = if (isGuestOnboardingNewAccount) {
                    guestOnboarding?.first ?: PublicUserProfile(userId = uid)
                } else {
                    preferences.localProfileFlowFor(uid).first()
                }
                val googlePhoto = user.photoUrl?.toString()?.takeIf { it.startsWith("https://") }
                val baseNew = seedDraft.copy(
                    userId = uid,
                    username = seedDraft.username.takeIf { it != "Explorador" && it.isNotBlank() }
                        ?: user.displayName?.takeIf { it.isNotBlank() }?.take(40)
                        ?: "Explorador",
                    avatarType = if (seedDraft.avatarValue != ProfileArtworkCatalog.DEFAULT_AVATAR_ID) {
                        seedDraft.avatarType
                    } else if (googlePhoto != null) {
                        MediaSourceType.HTTPS_URL
                    } else {
                        MediaSourceType.PRESET
                    },
                    avatarValue = if (seedDraft.avatarValue != ProfileArtworkCatalog.DEFAULT_AVATAR_ID) {
                        seedDraft.avatarValue
                    } else {
                        googlePhoto ?: ProfileArtworkCatalog.DEFAULT_AVATAR_ID
                    },
                    savedCount = saved.size,
                    watchingCount = watchingCount,
                    completedCount = completedCount,
                    watchedEpisodesCount = historyCount,
                    updatedAtMs = System.currentTimeMillis(),
                )

                val requestedHandle = HandleValidator.normalize(
                    seedDraft.handleLower.ifBlank { seedDraft.handle },
                )
                if (isGuestOnboardingNewAccount && requestedHandle.isNotBlank() &&
                    HandleValidator.validateFormat(requestedHandle) == null
                ) {
                    val claimResult = repo.ensurePublicProfileProvisioned(
                        profile = baseNew.copy(handle = requestedHandle, handleLower = requestedHandle),
                    )
                    if (claimResult.isSuccess) {
                        val claimed = claimResult.getOrThrow()
                        preferences.saveLocalProfileFor(uid, claimed)
                        ProfileProvisionLogger.success(
                            uid = uid,
                            stage = ProfileProvisionStage.USERNAME_RESERVATION,
                            operation = "ensure_public_profile_and_handle",
                            attempt = provisionAttempts[uid] ?: 1,
                        )
                        claimed
                    } else if (claimResult.exceptionOrNull() is HandleAlreadyTakenException) {
                        val suggestions = repo.suggestAvailableHandles(requestedHandle, uid)
                            .getOrDefault(HandleValidator.buildCandidates(requestedHandle, uid))
                        // Provision a temporary unique handle immediately while letting the user pick their preferred handle
                        val fallbackResult = repo.ensurePublicProfileProvisioned(
                            baseNew.copy(handle = "", handleLower = ""),
                        )
                        if (fallbackResult.isFailure) {
                            provisionFailure(
                                uid = uid,
                                stage = ProfileProvisionStage.USERNAME_RESERVATION,
                                operation = "ensure_fallback_profile_and_handle",
                                error = fallbackResult.exceptionOrNull()
                                    ?: IllegalStateException("Fallback public profile provisioning failed"),
                            )
                            throw fallbackResult.exceptionOrNull()
                                ?: IllegalStateException("Fallback public profile provisioning failed")
                        }
                        val fallbackSaved = fallbackResult.getOrNull() ?: baseNew
                        preferences.saveLocalProfileFor(uid, fallbackSaved)
                        _pendingHandleCollision.value = PendingHandleCollision(
                            uid = uid,
                            attemptedHandle = requestedHandle,
                            draftProfile = fallbackSaved,
                            suggestions = suggestions,
                        )
                        fallbackSaved
                    } else {
                        val autoResult = repo.ensurePublicProfileProvisioned(
                            baseNew.copy(handle = "", handleLower = ""),
                        )
                        if (autoResult.isFailure) {
                            provisionFailure(
                                uid = uid,
                                stage = ProfileProvisionStage.PUBLIC_PROFILE,
                                operation = "ensure_public_profile",
                                error = autoResult.exceptionOrNull()
                                    ?: IllegalStateException("Public profile provisioning failed"),
                            )
                            throw autoResult.exceptionOrNull()
                                ?: IllegalStateException("Public profile provisioning failed")
                        }
                        val autoSaved = autoResult.getOrNull() ?: baseNew
                        preferences.saveLocalProfileFor(uid, autoSaved)
                        autoSaved
                    }
                } else {
                    val provisionResult = repo.ensurePublicProfileProvisioned(baseNew)
                    if (provisionResult.isSuccess) {
                        val provisioned = provisionResult.getOrThrow()
                        preferences.saveLocalProfileFor(uid, provisioned)
                        ProfileProvisionLogger.success(
                            uid = uid,
                            stage = ProfileProvisionStage.PUBLIC_PROFILE,
                            operation = "ensure_public_profile",
                            attempt = provisionAttempts[uid] ?: 1,
                        )
                        ProfileProvisionLogger.success(
                            uid = uid,
                            stage = ProfileProvisionStage.USERNAME_RESERVATION,
                            operation = "ensure_username_reservation",
                            attempt = provisionAttempts[uid] ?: 1,
                        )
                        provisioned
                    } else {
                        provisionFailure(
                            uid = uid,
                            stage = ProfileProvisionStage.PUBLIC_PROFILE,
                            operation = "ensure_public_profile",
                            error = provisionResult.exceptionOrNull()
                                ?: IllegalStateException("Public profile provisioning failed"),
                        )
                        throw provisionResult.exceptionOrNull()
                            ?: IllegalStateException("No se pudo completar el perfil público.")
                    }
                }
            }

            repo.syncFullPublicLibrary(
                savedAnime = saved,
                showPublicLibrary = savedProfile.showPublicLibrary,
                visibleStatuses = savedProfile.visibleStatuses,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            provisionFailure(
                uid = uid,
                stage = ProfileProvisionStage.PUBLIC_PROFILE,
                operation = "profile_library_sync",
                error = e,
            )
            throw e
        }
    }

    private fun mergePointClaims(
        remoteClaims: PointClaimsState?,
        localClaims: PointClaimsState,
        guestClaims: PointClaimsState?,
    ): PointClaimsState {
        val parts = listOfNotNull(remoteClaims, localClaims, guestClaims)
        val mergedEpisodes = parts.flatMap { it.claimedEpisodeKeys }.toSet()
        val mergedCompleted = parts.flatMap { it.claimedCompletedSlugs }.toSet()
        val mergedSaved = parts.flatMap { it.claimedSavedSlugs }.toSet()
        val latestDailyPart = parts
            .filter { it.dailyDateKey.isNotBlank() }
            .maxByOrNull { it.dailyDateKey }
        val activeDateKey = latestDailyPart?.dailyDateKey.orEmpty()
        val maxDailyEarned = if (activeDateKey.isNotEmpty()) {
            parts.filter { it.dailyDateKey == activeDateKey }.maxOfOrNull { it.dailyEarnedPoints } ?: 0
        } else {
            0
        }
        return PointClaimsState(
            claimedEpisodeKeys = mergedEpisodes,
            claimedCompletedSlugs = mergedCompleted,
            claimedSavedSlugs = mergedSaved,
            dailyDateKey = activeDateKey,
            dailyEarnedPoints = maxDailyEarned,
            lifetimeEarnedPoints = parts.maxOfOrNull { it.lifetimeEarnedPoints } ?: 0,
            updatedAtMs = parts.maxOfOrNull { it.updatedAtMs } ?: System.currentTimeMillis(),
        )
    }

    private fun attachRealtimeListenersLocked(uid: String) {
        val profileJob = scope.launch {
            firestoreRepo.observeUserProfile(uid)
                .catch { error ->
                    unwrapFirestoreStreamError(error, "profile")
                }
                .collect { remoteProfile ->
                    if (remoteProfile != null) {
                        val localUpdated = preferences.getSettingsUpdatedAtMs()
                        if (remoteProfile.updatedAtMs > localUpdated) {
                            val current = preferences.settingsFlow.first()
                            preferences.applyRemoteSettings(
                                remote = remoteProfile.applyToSettings(current),
                                remoteUpdatedAtMs = remoteProfile.updatedAtMs,
                            )
                        }
                    }
                }
        }

        val savedJob = scope.launch {
            firestoreRepo.observeSavedAnimeChanges(uid)
                .catch { error ->
                    unwrapFirestoreStreamError(error, "saved_anime")
                }
                .collect { delta ->
                    if (delta.isInitialSnapshot) {
                        val currentSlugs = delta.upserts.map { it.slug }.toSet()
                        val deletedSlugs = knownRemoteSavedSlugs - currentSlugs
                        deletedSlugs.forEach { slug ->
                            dao.deleteSavedAnime(slug)
                        }
                        knownRemoteSavedSlugs = currentSlugs
                    } else if (delta.removedKeys.isNotEmpty()) {
                        delta.removedKeys.forEach { slug ->
                            dao.deleteSavedAnime(slug)
                        }
                        knownRemoteSavedSlugs = knownRemoteSavedSlugs - delta.removedKeys.toSet()
                    }
                    if (!delta.isInitialSnapshot && delta.upserts.isNotEmpty()) {
                        knownRemoteSavedSlugs = knownRemoteSavedSlugs + delta.upserts.map { it.slug }
                    }

                    delta.upserts.forEach { remote ->
                        val local = dao.getSavedEntry(remote.slug)
                        if (local == null || remote.updatedAtMs > local.updatedAt) {
                            dao.upsertSavedAnime(remote.toRoomEntity())
                        }
                    }
                    _syncState.value = CloudSyncState.Synced(
                        lastSyncedAtMs = System.currentTimeMillis(),
                        syncedItemsCount = delta.totalSize,
                    )
                }
        }

        val historyJob = scope.launch {
            firestoreRepo.observeWatchHistoryChanges(uid)
                .catch { error ->
                    unwrapFirestoreStreamError(error, "watch_history")
                }
                .collect { delta ->
                    if (delta.isInitialSnapshot) {
                        val currentKeys = delta.upserts.map { it.entryKey }.toSet()
                        val deletedKeys = knownRemoteHistoryKeys - currentKeys
                        deletedKeys.forEach { key ->
                            dao.deleteHistoryEntry(key)
                        }
                        knownRemoteHistoryKeys = currentKeys
                    } else if (delta.removedKeys.isNotEmpty()) {
                        delta.removedKeys.forEach { key ->
                            dao.deleteHistoryEntry(key)
                        }
                        knownRemoteHistoryKeys = knownRemoteHistoryKeys - delta.removedKeys.toSet()
                    }
                    if (!delta.isInitialSnapshot && delta.upserts.isNotEmpty()) {
                        knownRemoteHistoryKeys = knownRemoteHistoryKeys + delta.upserts.map { it.entryKey }
                    }

                    delta.upserts.forEach { remote ->
                        val local = dao.getHistoryEntry(remote.entryKey)
                        if (local == null || remote.watchedAtMs > local.watchedAt) {
                            dao.upsertWatchHistory(remote.toRoomEntity())
                        }
                    }
                }
        }

        val sessionsJob = scope.launch {
            firestoreRepo.observePlaybackSessionChanges(uid)
                .catch { error ->
                    unwrapFirestoreStreamError(error, "playback_sessions")
                }
                .collect { delta ->
                    if (delta.upserts.isEmpty()) return@collect
                    val localByKey = dao.observePlaybackSessions().first().associateBy {
                        PlaybackSessionDoc.deterministicSessionKey(it.slug, it.episodeNumber, it.startedAtMs)
                    }
                    delta.upserts.forEach { remote ->
                        val key = PlaybackSessionDoc.deterministicSessionKey(
                            remote.slug,
                            remote.episodeNumber.toInt(),
                            remote.startedAtMs,
                        )
                        val local = localByKey[key]
                        if (local == null) {
                            dao.insertPlaybackSession(remote.toRoomEntity())
                        } else if (remote.watchedDurationMs > local.watchedDurationMs) {
                            dao.updatePlaybackSession(
                                id = local.id,
                                endedAtMs = remote.endedAtMs,
                                watchedDurationMs = remote.watchedDurationMs,
                                playbackSpeed = remote.playbackSpeed.toFloat(),
                            )
                        }
                    }
                }
        }

        val claimsJob = communityRepo?.let { repo ->
            scope.launch {
                repo.observePointClaims(uid)
                    .catch { error ->
                        unwrapFirestoreStreamError(error, "point_claims")
                    }
                    .collect { state ->
                        val remoteClaims = (state as? CommunityLoadState.Success)?.data ?: return@collect
                        preferences.updatePointClaimsFor(uid) { localClaims ->
                            mergePointClaims(
                                remoteClaims = remoteClaims,
                                localClaims = localClaims,
                                guestClaims = null,
                            )
                        }
                    }
            }
        }

        listenerJobs = listOfNotNull(profileJob, savedJob, historyJob, sessionsJob, claimsJob)
    }

    private fun unwrapFirestoreStreamError(error: Throwable, streamName: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        _syncState.value = CloudSyncState.Error(
            rootError.localizedMessage ?: "Error en sincronización ($streamName)",
        )
    }

    private fun enqueuePendingFullSyncAsync(uid: String) {
        if (activeUid != null && activeUid != uid) return
        scope.launch {
            if (preferences.isAccountDeletionPending(uid)) return@launch
            preferences.enqueuePendingCloudSync(uid)
            drainPendingCloudSync(uid)
        }
    }

    private suspend fun drainPendingCloudSync(uid: String) {
        if (auth.currentUser?.uid != uid) return
        if (preferences.isAccountDeletionPending(uid)) return
        sessionMutex.withLock {
            if (preferences.isAccountDeletionPending(uid)) return@withLock
            if (uid !in preferences.getPendingCloudSyncUids()) return@withLock
            val user = auth.currentUser ?: return@withLock
            val result = runCatching {
                performInitialMerge(
                    user = user,
                    pushLocalData = true,
                    isGuestOnboardingNewAccount = false,
                )
            }
            if (result.isSuccess) {
                preferences.removePendingCloudSync(uid)
                _syncState.value = CloudSyncState.Synced(
                    lastSyncedAtMs = System.currentTimeMillis(),
                    syncedItemsCount = dao.observeSavedAnime().first().size,
                )
            } else {
                val error = result.exceptionOrNull()
                _syncState.value = CloudSyncState.Error(
                    error?.localizedMessage ?: "La sincronización pendiente será reintentada.",
                )
            }
        }
    }

    private suspend fun syncPublicProfileActivityOnly(uid: String) {
        if (preferences.isAccountDeletionPending(uid)) return
        val repo = communityRepo ?: return
        val profile = repo.getOwnPublicProfileOnce().getOrNull() ?: return
        syncPublicProfileCountsOnly(uid, repo, profile)
    }

    fun pushSavedAnimeAsync(entity: SavedAnimeEntity) {
        val user = auth.currentUser ?: return
        scope.launch {
            if (preferences.isAccountDeletionPending(user.uid)) return@launch
            val privateResult = firestoreRepo.upsertSavedAnime(entity)
            if (privateResult.isFailure) enqueuePendingFullSyncAsync(user.uid)
            communityRepo?.let { repo ->
                val profile = repo.getOwnPublicProfileOnce().getOrNull()
                if (profile != null) {
                    val publicResult = repo.upsertPublicLibraryItemIfVisible(
                        entity = entity,
                        showPublicLibrary = profile.showPublicLibrary,
                        visibleStatuses = profile.visibleStatuses,
                    )
                    if (publicResult.isFailure) enqueuePendingFullSyncAsync(user.uid)
                    syncPublicProfileCountsOnly(user.uid, repo, profile)
                }
            }
        }
    }

    fun deleteSavedAnimeAsync(slug: String) {
        val user = auth.currentUser ?: return
        scope.launch {
            if (preferences.isAccountDeletionPending(user.uid)) return@launch
            val privateResult = firestoreRepo.deleteSavedAnime(slug)
            if (privateResult.isFailure) enqueuePendingFullSyncAsync(user.uid)
            communityRepo?.let { repo ->
                repo.deletePublicLibraryItem(slug)
                val profile = repo.getOwnPublicProfileOnce().getOrNull()
                if (profile != null) {
                    syncPublicProfileCountsOnly(user.uid, repo, profile)
                }
            }
        }
    }

    fun clearSavedAnimeAsync() {
        val user = auth.currentUser ?: return
        scope.launch {
            if (preferences.isAccountDeletionPending(user.uid)) return@launch
            val privateResult = firestoreRepo.clearSavedAnime()
            if (privateResult.isFailure) enqueuePendingFullSyncAsync(user.uid)
            communityRepo?.let { repo ->
                val profile = repo.getOwnPublicProfileOnce().getOrNull()
                if (profile != null) {
                    repo.syncFullPublicLibrary(
                        savedAnime = emptyList(),
                        showPublicLibrary = false,
                        visibleStatuses = profile.visibleStatuses,
                    )
                    syncPublicProfileCountsOnly(user.uid, repo, profile)
                }
            }
        }
    }

    private suspend fun syncPublicProfileCountsOnly(
        uid: String,
        repo: CommunityProfileRepository,
        profile: PublicUserProfile,
    ) {
        val saved = dao.observeSavedAnime().first()
        val history = dao.observeHistory().first()
        val sessions = dao.observePlaybackSessions().first()
        val latestWatch = history.maxByOrNull { it.watchedAt }
        val totalWatchMinutes = (sessions.sumOf { it.watchedDurationMs.coerceAtLeast(0L) } / 60_000L)
            .toInt()
            .coerceAtLeast(0)
        val genresMap = preferences.savedGenresMapFlow.first()
        val computedGenres = com.example.domain.model.GenreAffinityCalculator.computeAffinity(
            saved = saved,
            history = history,
            genresMap = genresMap,
            pinnedSlugs = profile.pinnedFavorites.map { it.slug }.toSet(),
        )
        val fields = mutableMapOf<String, Any>(
            "savedCount" to saved.size.toLong(),
            "watchingCount" to saved.count { it.watchStatus == WatchStatus.WATCHING.name }.toLong(),
            "completedCount" to saved.count { it.watchStatus == WatchStatus.COMPLETED.name }.toLong(),
            "watchedEpisodesCount" to history.size.toLong(),
            "recentActivityTitle" to (latestWatch?.animeTitle ?: profile.recentActivityTitle),
            "recentActivityDetail" to (latestWatch?.let { "Visto episodio ${it.episodeNumber}" }
                ?: profile.recentActivityDetail),
            "totalWatchMinutes" to totalWatchMinutes.toLong(),
            "updatedAtMs" to System.currentTimeMillis(),
        )
        if (computedGenres.isNotEmpty() || com.example.domain.model.GenreAffinityCalculator.hasMeaningfulDifference(profile.genreStats, emptyList())) {
            fields["genreStats"] = computedGenres.take(6).map { entry ->
                mapOf(
                    "genre" to entry.genre.take(32),
                    "count" to entry.count.coerceAtLeast(0),
                    "percentage" to entry.percentage.coerceIn(0, 100),
                )
            }
        }
        val res = repo.updatePublicProfileFields(
            userId = uid,
            fields = fields,
        )
        if (res.isFailure) {
            provisionFailure(
                uid = uid,
                stage = ProfileProvisionStage.PUBLIC_PROFILE,
                operation = "update_profile_counts_after_activity",
                error = res.exceptionOrNull() ?: IllegalStateException("Profile counts update failed"),
            )
        }
    }

    fun pushWatchHistoryAsync(entity: WatchHistoryEntity) {
        val uid = auth.currentUser?.uid ?: return
        scope.launch {
            if (preferences.isAccountDeletionPending(uid)) return@launch
            val result = firestoreRepo.upsertWatchHistory(entity)
            if (result.isFailure) {
                enqueuePendingFullSyncAsync(uid)
            } else {
                syncPublicProfileActivityOnly(uid)
            }
        }
    }

    fun deleteWatchHistoryAsync(entryKey: String) {
        val uid = auth.currentUser?.uid ?: return
        scope.launch {
            if (preferences.isAccountDeletionPending(uid)) return@launch
            val result = firestoreRepo.deleteWatchHistory(entryKey)
            if (result.isFailure) enqueuePendingFullSyncAsync(uid)
            else syncPublicProfileActivityOnly(uid)
        }
    }

    fun clearWatchHistoryAsync() {
        val uid = auth.currentUser?.uid ?: return
        scope.launch {
            if (preferences.isAccountDeletionPending(uid)) return@launch
            val result = firestoreRepo.clearWatchHistoryAndSessions()
            if (result.isFailure) enqueuePendingFullSyncAsync(uid)
            else syncPublicProfileActivityOnly(uid)
        }
    }

    fun pushPlaybackSessionAsync(entity: PlaybackSessionEntity) {
        val uid = auth.currentUser?.uid ?: return
        if (entity.watchedDurationMs <= 0L) return
        scope.launch {
            if (preferences.isAccountDeletionPending(uid)) return@launch
            val result = firestoreRepo.upsertPlaybackSession(entity)
            if (result.isFailure) {
                enqueuePendingFullSyncAsync(uid)
            } else {
                syncPublicProfileActivityOnly(uid)
            }
        }
    }

    fun pushPointClaimsAsync(claims: PointClaimsState) {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return
        val repo = communityRepo ?: return
        scope.launch {
            if (preferences.isAccountDeletionPending(uid)) return@launch
            val result = repo.savePointClaims(uid, claims)
            if (result.isFailure) enqueuePendingFullSyncAsync(uid)
        }
    }

    fun pushSettingsAsync() {
        val user = auth.currentUser ?: return
        scope.launch {
            if (preferences.isAccountDeletionPending(user.uid)) return@launch
            val settings = preferences.settingsFlow.first()
            val updatedAt = preferences.getSettingsUpdatedAtMs().coerceAtLeast(System.currentTimeMillis())
            val result = firestoreRepo.upsertUserProfile(user, settings, updatedAt)
            if (result.isFailure) enqueuePendingFullSyncAsync(user.uid)
        }
    }
}
