package com.example.ui.screens.player.comments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.remote.firebase.CommunityLoadState
import com.example.data.remote.firebase.CommunityProfileRepository
import com.example.data.remote.firebase.EpisodeCommentsRepository
import com.example.data.remote.firebase.economy.EconomyLedgerRepository
import com.example.domain.model.CommentReportReason
import com.example.domain.model.CommentSanitizer
import com.example.domain.model.CommentSortMode
import com.example.domain.model.CommentThread
import com.example.domain.model.EpisodeComment
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.SanitizedCommentResult
import com.example.domain.model.UserBanRecord
import com.example.domain.model.economy.EconomyLeaderboardEntry
import com.example.ui.components.AppNotificationHub
import com.example.ui.components.NotificationSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class EpisodeCommentDraft(
    val text: String = "",
    val isSpoiler: Boolean = false,
)

/**
 * Almacén puro de borradores por episodio para evitar filtrar texto al cambiar de capítulo (H12).
 */
class EpisodeDraftStore {
    private val drafts = LinkedHashMap<String, EpisodeCommentDraft>()

    fun save(episodeKey: String, text: String, isSpoiler: Boolean) {
        if (episodeKey.isBlank()) return
        if (text.isEmpty() && !isSpoiler) {
            drafts.remove(episodeKey)
        } else {
            drafts[episodeKey] = EpisodeCommentDraft(text = text, isSpoiler = isSpoiler)
        }
    }

    fun get(episodeKey: String): EpisodeCommentDraft =
        drafts[episodeKey] ?: EpisodeCommentDraft()

    fun clear(episodeKey: String) {
        if (episodeKey.isNotBlank()) drafts.remove(episodeKey)
    }
}

data class EpisodeCommentsUiState(
    val episodeKey: String = "",
    val slug: String = "",
    val episodeNumber: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val allComments: List<EpisodeComment> = emptyList(),
    val threads: List<CommentThread> = emptyList(),
    val totalVisibleCount: Int = 0,
    val visibleRootLimit: Int = 20,
    val hasMoreRoots: Boolean = false,
    val sortMode: CommentSortMode = CommentSortMode.RECENT,
    val profilesByUserId: Map<String, PublicUserProfile> = emptyMap(),
    val economyStatsByUserId: Map<String, EconomyLeaderboardEntry> = emptyMap(),
    val likedCommentIds: Set<String> = emptySet(),
    val revealedSpoilerIds: Set<String> = emptySet(),
    val expandedReplyParentIds: Set<String> = emptySet(),
    val currentUserId: String = "guest",
    val currentUserProfile: PublicUserProfile? = null,
    val isBanned: Boolean = false,
    val commentRestriction: UserBanRecord? = null,
    val canModerate: Boolean = false,
    val isCurrentUserAdmin: Boolean = false,
    val draftText: String = "",
    val isSpoiler: Boolean = false,
    val inputError: String? = null,
    val replyTarget: EpisodeComment? = null,
    val replyToAuthorLabel: String = "",
    val editingComment: EpisodeComment? = null,
    val isSubmitting: Boolean = false,
    val cooldownSecondsRemaining: Int = 0,
    val showEmojiPanel: Boolean = false,
    val showRulesDialog: Boolean = false,
    val showGuestAuthDialog: Boolean = false,
    val reportTarget: EpisodeComment? = null,
    val isSubmittingReport: Boolean = false,
    val pendingDeleteTarget: EpisodeComment? = null,
) {
    val isGuest: Boolean get() = currentUserId.isBlank() || currentUserId == "guest"
    val visibleThreads: List<CommentThread> get() = threads.take(visibleRootLimit)
}

class EpisodeCommentsViewModel(
    private val currentUserId: String,
    private val commentsRepo: EpisodeCommentsRepository?,
    private val communityRepo: CommunityProfileRepository?,
    private val notificationHub: AppNotificationHub,
    private val economyLedgerRepo: EconomyLedgerRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        EpisodeCommentsUiState(currentUserId = currentUserId),
    )
    val uiState: StateFlow<EpisodeCommentsUiState> = _uiState.asStateFlow()

    private var episodeListenerJob: Job? = null
    private var leaderboardListenerJob: Job? = null
    private var selfProfileListenerJob: Job? = null
    private var moderationMetadataJob: Job? = null
    private var threadsBuildJob: Job? = null
    private var cooldownJob: Job? = null
    private var activeEpisodeKey: String = ""
    private var boundSlug: String = ""
    private var boundEpisodeNumber: Int = 0
    private var isSuspended: Boolean = true
    private var moderationLoadedForUser: String? = null

    private val draftStore = EpisodeDraftStore()
    private val inFlightProfileIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val syncedLikeIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val pendingLikeStates = ConcurrentHashMap<String, Boolean>()
    private val likeMutexes = ConcurrentHashMap<String, Mutex>()

    private fun startAuxiliaryObserversIfNeeded() {
        if (economyLedgerRepo != null && leaderboardListenerJob?.isActive != true) {
            leaderboardListenerJob = viewModelScope.launch {
                economyLedgerRepo.observeAllLeaderboardsMap(limit = 120L).collect { statsMap ->
                    _uiState.update { it.copy(economyStatsByUserId = statsMap) }
                }
            }
        }
        if (currentUserId.isNotBlank() && currentUserId != "guest" && commentsRepo != null) {
            if (moderationLoadedForUser != currentUserId && moderationMetadataJob?.isActive != true) {
                moderationMetadataJob = viewModelScope.launch {
                    val restriction = commentsRepo.getActiveCommentRestriction(currentUserId)
                    val moderator = commentsRepo.canCurrentUserModerate()
                    val anyAdmin = commentsRepo.isCurrentUserAnyAdmin()
                    moderationLoadedForUser = currentUserId
                    _uiState.update {
                        it.copy(
                            isBanned = restriction != null,
                            commentRestriction = restriction,
                            canModerate = moderator,
                            isCurrentUserAdmin = anyAdmin,
                        )
                    }
                }
            }
            if (communityRepo != null && selfProfileListenerJob?.isActive != true) {
                selfProfileListenerJob = viewModelScope.launch {
                    communityRepo.observePublicProfile(currentUserId).collect { loadState ->
                        if (loadState is CommunityLoadState.Success) {
                            val profile = loadState.data
                            _uiState.update { state ->
                                val updatedMap = if (profile != null) {
                                    state.profilesByUserId + (currentUserId to profile)
                                } else {
                                    state.profilesByUserId
                                }
                                state.copy(
                                    currentUserProfile = profile,
                                    profilesByUserId = updatedMap,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Suspends all active Firestore listeners and background thread rebuilds while keeping
     * loaded comments, hydrated profiles, drafts, and expansion states cached in memory.
     */
    fun suspendObservers() {
        isSuspended = true
        episodeListenerJob?.cancel()
        episodeListenerJob = null
        leaderboardListenerJob?.cancel()
        leaderboardListenerJob = null
        selfProfileListenerJob?.cancel()
        selfProfileListenerJob = null
        moderationMetadataJob?.cancel()
        moderationMetadataJob = null
        threadsBuildJob?.cancel()
        threadsBuildJob = null
    }

    fun bindEpisode(slug: String, episodeNumber: Int) {
        val repo = commentsRepo ?: run {
            _uiState.update {
                it.copy(
                    slug = slug,
                    episodeNumber = episodeNumber,
                    isLoading = false,
                    errorMessage = "Comentarios no disponibles sin Firebase configurado.",
                )
            }
            return
        }
        isSuspended = false
        boundSlug = slug
        boundEpisodeNumber = episodeNumber
        startAuxiliaryObserversIfNeeded()

        val key = repo.buildEpisodeKey(slug, episodeNumber)
        val sameEpisode = (key == activeEpisodeKey)
        if (sameEpisode && episodeListenerJob?.isActive == true) return

        val hasCachedSameEpisode = sameEpisode &&
            (_uiState.value.allComments.isNotEmpty() || _uiState.value.errorMessage == null && !_uiState.value.isLoading)

        if (!sameEpisode) {
            // H12: Guardar borrador del episodio saliente (solo si no estaba editando) y restaurar el del entrante.
            val previousState = _uiState.value
            if (activeEpisodeKey.isNotBlank() && previousState.editingComment == null) {
                draftStore.save(activeEpisodeKey, previousState.draftText, previousState.isSpoiler)
            }
            val restoredDraft = draftStore.get(key)
            activeEpisodeKey = key

            syncedLikeIds.clear()
            pendingLikeStates.clear()

            _uiState.update {
                it.copy(
                    episodeKey = key,
                    slug = slug,
                    episodeNumber = episodeNumber,
                    isLoading = true,
                    errorMessage = null,
                    allComments = emptyList(),
                    threads = emptyList(),
                    totalVisibleCount = 0,
                    visibleRootLimit = 20,
                    hasMoreRoots = false,
                    likedCommentIds = emptySet(),
                    revealedSpoilerIds = emptySet(),
                    expandedReplyParentIds = emptySet(),
                    draftText = restoredDraft.text,
                    isSpoiler = restoredDraft.isSpoiler,
                    replyTarget = null,
                    replyToAuthorLabel = "",
                    editingComment = null,
                    inputError = null,
                    showEmojiPanel = false,
                )
            }
        }

        episodeListenerJob?.cancel()
        threadsBuildJob?.cancel()

        episodeListenerJob = viewModelScope.launch {
            repo.observeEpisodeComments(key).collect { loadState ->
                when (loadState) {
                    CommunityLoadState.Loading -> {
                        if (!hasCachedSameEpisode) {
                            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                        }
                    }
                    is CommunityLoadState.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = loadState.message,
                            )
                        }
                    }
                    is CommunityLoadState.Success -> {
                        val comments = loadState.data
                        val sortMode = _uiState.value.sortMode
                        val built = withContext(Dispatchers.Default) {
                            buildThreads(comments, sortMode) to comments.count { !it.deleted }
                        }
                        if (activeEpisodeKey != key) return@collect
                        _uiState.update { state ->
                            val (threads, count) = built
                            state.copy(
                                isLoading = false,
                                errorMessage = null,
                                allComments = comments,
                                threads = threads,
                                totalVisibleCount = count,
                                hasMoreRoots = threads.size > state.visibleRootLimit,
                            )
                        }
                        hydrateMissingProfiles(comments)
                        syncMyLikes(comments, key)
                    }
                }
            }
        }
    }

    fun retry() {
        val state = _uiState.value
        if (state.slug.isNotBlank()) {
            activeEpisodeKey = ""
            bindEpisode(state.slug, state.episodeNumber)
        }
    }

    fun setSortMode(mode: CommentSortMode) {
        val snapshot = _uiState.value
        if (snapshot.sortMode == mode) return
        _uiState.update { it.copy(sortMode = mode, visibleRootLimit = 20) }
        threadsBuildJob?.cancel()
        threadsBuildJob = viewModelScope.launch {
            val comments = _uiState.value.allComments
            val threads = withContext(Dispatchers.Default) { buildThreads(comments, mode) }
            _uiState.update { state ->
                if (state.sortMode != mode) {
                    state
                } else {
                    state.copy(
                        threads = threads,
                        hasMoreRoots = threads.size > 20,
                    )
                }
            }
        }
    }

    fun loadMoreRoots() {
        _uiState.update { state ->
            val nextLimit = state.visibleRootLimit + 20
            state.copy(
                visibleRootLimit = nextLimit,
                hasMoreRoots = state.threads.size > nextLimit,
            )
        }
    }

    fun onDraftChanged(raw: String) {
        val normalized = CommentSanitizer.normalizeForInput(raw)
        val hasDanger = CommentSanitizer.containsDangerousPattern(normalized)
        _uiState.update { state ->
            if (state.editingComment == null && activeEpisodeKey.isNotBlank()) {
                draftStore.save(activeEpisodeKey, normalized, state.isSpoiler)
            }
            state.copy(
                draftText = normalized,
                inputError = if (hasDanger) {
                    "No se permiten etiquetas HTML, scripts ni enlaces ejecutables."
                } else {
                    null
                },
            )
        }
    }

    fun toggleSpoilerDraft() {
        _uiState.update { state ->
            val nextSpoiler = !state.isSpoiler
            if (state.editingComment == null && activeEpisodeKey.isNotBlank()) {
                draftStore.save(activeEpisodeKey, state.draftText, nextSpoiler)
            }
            state.copy(isSpoiler = nextSpoiler)
        }
    }

    fun toggleEmojiPanel() {
        if (_uiState.value.isGuest) {
            _uiState.update { it.copy(showGuestAuthDialog = true) }
            return
        }
        _uiState.update { it.copy(showEmojiPanel = !it.showEmojiPanel) }
    }

    fun closeEmojiPanel() {
        _uiState.update { it.copy(showEmojiPanel = false) }
    }

    fun toggleRevealSpoiler(commentId: String) {
        _uiState.update { state ->
            val next = if (commentId in state.revealedSpoilerIds) {
                state.revealedSpoilerIds - commentId
            } else {
                state.revealedSpoilerIds + commentId
            }
            state.copy(revealedSpoilerIds = next)
        }
    }

    fun toggleExpandReplies(rootCommentId: String) {
        _uiState.update { state ->
            val next = if (rootCommentId in state.expandedReplyParentIds) {
                state.expandedReplyParentIds - rootCommentId
            } else {
                state.expandedReplyParentIds + rootCommentId
            }
            state.copy(expandedReplyParentIds = next)
        }
    }

    // M19: Responder a una respuesta conserva parentCommentId raíz (esquema actual) y muestra el autor real.
    fun startReply(targetComment: EpisodeComment) {
        if (_uiState.value.isGuest) {
            _uiState.update { it.copy(showGuestAuthDialog = true) }
            return
        }
        if (_uiState.value.isBanned) {
            notify("Tu cuenta está suspendida para comentar.", NotificationSeverity.WARNING)
            return
        }
        val state = _uiState.value
        val rootComment = if (targetComment.isReply) {
            state.allComments.firstOrNull { it.commentId == targetComment.parentCommentId } ?: targetComment
        } else {
            targetComment
        }
        val authorLabel = targetComment.authorHandleSnapshot.takeIf { it.isNotBlank() }?.let { "@$it" }
            ?: targetComment.authorNameSnapshot
        _uiState.update {
            it.copy(
                replyTarget = rootComment,
                replyToAuthorLabel = authorLabel,
                editingComment = null,
                inputError = null,
                expandedReplyParentIds = it.expandedReplyParentIds + rootComment.commentId,
            )
        }
    }

    fun startEdit(comment: EpisodeComment) {
        if (_uiState.value.isGuest || comment.authorId != currentUserId) return
        _uiState.update { state ->
            if (state.editingComment == null && activeEpisodeKey.isNotBlank()) {
                draftStore.save(activeEpisodeKey, state.draftText, state.isSpoiler)
            }
            state.copy(
                editingComment = comment,
                replyTarget = null,
                replyToAuthorLabel = "",
                draftText = comment.body,
                isSpoiler = comment.spoiler,
                inputError = null,
                showEmojiPanel = false,
            )
        }
    }

    fun cancelComposerContext() {
        _uiState.update { state ->
            val wasEditing = state.editingComment != null
            val restored = if (wasEditing) draftStore.get(activeEpisodeKey) else null
            state.copy(
                replyTarget = null,
                replyToAuthorLabel = "",
                editingComment = null,
                draftText = restored?.text ?: state.draftText,
                isSpoiler = restored?.isSpoiler ?: state.isSpoiler,
                inputError = null,
            )
        }
    }

    fun requestComposerFocusAsGuest() {
        if (_uiState.value.isGuest) {
            _uiState.update { it.copy(showGuestAuthDialog = true) }
        }
    }

    fun submitComment() {
        val state = _uiState.value
        if (state.isGuest) {
            _uiState.update { it.copy(showGuestAuthDialog = true) }
            return
        }
        if (state.isBanned) {
            _uiState.update { it.copy(inputError = "Tu cuenta no tiene permiso para publicar comentarios.") }
            return
        }
        if (state.isSubmitting) return

        val editing = state.editingComment
        if (editing == null && state.cooldownSecondsRemaining > 0) {
            _uiState.update {
                it.copy(inputError = "Espera ${state.cooldownSecondsRemaining} s antes de volver a comentar.")
            }
            return
        }

        val validated = when (val res = CommentSanitizer.validate(state.draftText)) {
            is SanitizedCommentResult.Valid -> res.text
            is SanitizedCommentResult.Invalid -> {
                _uiState.update { it.copy(inputError = res.reason) }
                return
            }
        }

        val repo = commentsRepo ?: run {
            _uiState.update { it.copy(inputError = "Comentarios no disponibles sin Firebase configurado.") }
            return
        }
        val targetEpisodeKey = state.episodeKey
        val replyPrefix = if (editing == null &&
            state.replyTarget != null &&
            state.replyToAuthorLabel.isNotBlank() &&
            !validated.startsWith(state.replyToAuthorLabel) &&
            state.replyTarget.authorHandleSnapshot.takeIf { it.isNotBlank() }?.let { "@$it" } != state.replyToAuthorLabel
        ) {
            "${state.replyToAuthorLabel} "
        } else {
            ""
        }
        val finalBody = (replyPrefix + validated).take(CommentSanitizer.MAX_COMMENT_LENGTH)

        _uiState.update { it.copy(isSubmitting = true, inputError = null, showEmojiPanel = false) }
        viewModelScope.launch {
            if (editing != null) {
                val result = repo.editComment(
                    commentId = editing.commentId,
                    rawBody = validated,
                    spoiler = state.isSpoiler,
                )
                result.onSuccess {
                    val restored = draftStore.get(activeEpisodeKey)
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            editingComment = null,
                            draftText = if (it.episodeKey == targetEpisodeKey) restored.text else it.draftText,
                            isSpoiler = if (it.episodeKey == targetEpisodeKey) restored.isSpoiler else it.isSpoiler,
                        )
                    }
                    notify("Comentario actualizado", NotificationSeverity.SUCCESS)
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            inputError = error.localizedMessage ?: "No se pudo editar el comentario.",
                        )
                    }
                }
            } else {
                val profile = state.currentUserProfile
                val result = repo.postComment(
                    slug = state.slug,
                    episodeNumber = state.episodeNumber,
                    rawBody = finalBody,
                    spoiler = state.isSpoiler,
                    parentCommentId = state.replyTarget?.commentId.orEmpty(),
                    authorName = profile?.handleLower?.ifBlank { profile.handle }?.ifBlank { profile.username }.orEmpty(),
                    authorHandle = profile?.handleLower?.ifBlank { profile.handle }.orEmpty(),
                )
                result.onSuccess { posted ->
                    draftStore.clear(targetEpisodeKey)
                    _uiState.update { s ->
                        val expanded = if (posted.isReply && s.episodeKey == targetEpisodeKey) {
                            s.expandedReplyParentIds + posted.parentCommentId
                        } else {
                            s.expandedReplyParentIds
                        }
                        s.copy(
                            isSubmitting = false,
                            replyTarget = if (s.episodeKey == targetEpisodeKey) null else s.replyTarget,
                            replyToAuthorLabel = if (s.episodeKey == targetEpisodeKey) "" else s.replyToAuthorLabel,
                            draftText = if (s.episodeKey == targetEpisodeKey) "" else s.draftText,
                            isSpoiler = if (s.episodeKey == targetEpisodeKey) false else s.isSpoiler,
                            expandedReplyParentIds = expanded,
                        )
                    }
                    startCooldown()
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            inputError = error.localizedMessage ?: "No se pudo publicar el comentario.",
                        )
                    }
                }
            }
        }
    }

    // M17: Serializar toggles por comentario y preservar estado optimista frente a syncs concurrentes.
    fun toggleLike(comment: EpisodeComment) {
        val state = _uiState.value
        if (state.isGuest) {
            _uiState.update { it.copy(showGuestAuthDialog = true) }
            return
        }
        if (state.isBanned) {
            notify("Tu cuenta está suspendida para interactuar.", NotificationSeverity.WARNING)
            return
        }
        val commentId = comment.commentId
        val wasLiked = commentId in state.likedCommentIds
        val targetLiked = !wasLiked
        val delta = if (wasLiked) -1 else 1
        pendingLikeStates[commentId] = targetLiked

        _uiState.update { s ->
            val nextLiked = if (targetLiked) s.likedCommentIds + commentId else s.likedCommentIds - commentId
            val updatedComments = s.allComments.map { c ->
                if (c.commentId == commentId) {
                    c.copy(likesCount = (c.likesCount + delta).coerceAtLeast(0))
                } else {
                    c
                }
            }
            s.copy(
                likedCommentIds = nextLiked,
                allComments = updatedComments,
                threads = buildThreads(updatedComments, s.sortMode),
            )
        }

        val repo = commentsRepo ?: return
        val mutex = likeMutexes.getOrPut(commentId) { Mutex() }
        viewModelScope.launch {
            mutex.withLock {
                val result = repo.toggleLike(commentId, wasLiked)
                result.onSuccess {
                    if (pendingLikeStates[commentId] == targetLiked) {
                        pendingLikeStates.remove(commentId)
                    }
                }.onFailure { error ->
                    pendingLikeStates.remove(commentId)
                    _uiState.update { s ->
                        val restoredLiked = if (wasLiked) s.likedCommentIds + commentId else s.likedCommentIds - commentId
                        val restoredComments = s.allComments.map { c ->
                            if (c.commentId == commentId) {
                                c.copy(likesCount = (c.likesCount - delta).coerceAtLeast(0))
                            } else {
                                c
                            }
                        }
                        s.copy(
                            likedCommentIds = restoredLiked,
                            allComments = restoredComments,
                            threads = buildThreads(restoredComments, s.sortMode),
                        )
                    }
                    notify(
                        error.localizedMessage ?: "No se pudo actualizar tu me gusta.",
                        NotificationSeverity.ERROR,
                    )
                }
            }
        }
    }

    fun requestDelete(comment: EpisodeComment) {
        _uiState.update { it.copy(pendingDeleteTarget = comment) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(pendingDeleteTarget = null) }
    }

    fun confirmDelete() {
        val target = _uiState.value.pendingDeleteTarget ?: return
        _uiState.update { it.copy(pendingDeleteTarget = null) }
        val repo = commentsRepo ?: return
        viewModelScope.launch {
            val result = repo.deleteComment(target)
            result.onSuccess {
                notify("Comentario eliminado", NotificationSeverity.INFO)
            }.onFailure { error ->
                notify(
                    error.localizedMessage ?: "No se pudo eliminar el comentario.",
                    NotificationSeverity.ERROR,
                )
            }
        }
    }

    fun openReportSheet(comment: EpisodeComment) {
        if (_uiState.value.isGuest) {
            _uiState.update { it.copy(showGuestAuthDialog = true) }
            return
        }
        _uiState.update { it.copy(reportTarget = comment) }
    }

    fun dismissReportSheet() {
        _uiState.update { it.copy(reportTarget = null, isSubmittingReport = false) }
    }

    fun submitReport(reason: CommentReportReason, details: String) {
        val target = _uiState.value.reportTarget ?: return
        val repo = commentsRepo ?: return
        _uiState.update { it.copy(isSubmittingReport = true) }
        viewModelScope.launch {
            val result = repo.submitReport(
                commentId = target.commentId,
                episodeKey = target.episodeKey,
                reason = reason,
                rawDetails = details,
            )
            result.onSuccess {
                _uiState.update { it.copy(reportTarget = null, isSubmittingReport = false) }
                notify("Reporte enviado a moderación", NotificationSeverity.SUCCESS)
            }.onFailure { error ->
                _uiState.update { it.copy(isSubmittingReport = false) }
                notify(
                    error.localizedMessage ?: "No se pudo enviar el reporte.",
                    NotificationSeverity.ERROR,
                )
            }
        }
    }

    fun openRulesDialog() = _uiState.update { it.copy(showRulesDialog = true) }
    fun dismissRulesDialog() = _uiState.update { it.copy(showRulesDialog = false) }
    fun dismissGuestAuthDialog() = _uiState.update { it.copy(showGuestAuthDialog = false) }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (sec in CommentSanitizer.COOLDOWN_SECONDS downTo 1) {
                _uiState.update { it.copy(cooldownSecondsRemaining = sec) }
                delay(1000L)
            }
            _uiState.update { it.copy(cooldownSecondsRemaining = 0) }
        }
    }

    // H20: Hidratar únicamente perfiles faltantes que no estén en caché ni en curso.
    private fun hydrateMissingProfiles(comments: List<EpisodeComment>) {
        val state = _uiState.value
        val hasLiveSelf = !state.isGuest && state.currentUserProfile != null
        val missingIds = comments.asSequence()
            .filter { !it.deleted }
            .map { it.authorId }
            .filter { id ->
                id.isNotBlank() &&
                    (!hasLiveSelf || id != currentUserId) &&
                    id !in state.profilesByUserId &&
                    inFlightProfileIds.add(id)
            }
            .toSet()
        if (missingIds.isEmpty()) return

        val repo = commentsRepo ?: run {
            inFlightProfileIds.removeAll(missingIds)
            return
        }
        viewModelScope.launch {
            try {
                val fetched = repo.hydrateProfiles(missingIds)
                if (fetched.isNotEmpty()) {
                    _uiState.update { current ->
                        val merged = current.profilesByUserId + fetched
                        val liveSelf = current.currentUserProfile
                        val finalMap = if (liveSelf != null && !current.isGuest) {
                            merged + (currentUserId to liveSelf)
                        } else {
                            merged
                        }
                        current.copy(profilesByUserId = finalMap)
                    }
                }
            } finally {
                inFlightProfileIds.removeAll(missingIds)
            }
        }
    }

    // H20/M17: Consultar likes solo para IDs nuevos y fusionar con toggles optimistas pendientes.
    private fun syncMyLikes(comments: List<EpisodeComment>, episodeKey: String) {
        if (_uiState.value.isGuest || comments.isEmpty()) return
        val newIds = comments.asSequence()
            .filter { !it.deleted }
            .map { it.commentId }
            .filter { syncedLikeIds.add(it) }
            .toList()
        if (newIds.isEmpty()) return
        val repo = commentsRepo ?: return
        viewModelScope.launch {
            val fetchedLiked = repo.getMyLikedCommentIds(newIds, currentUserId)
            if (activeEpisodeKey != episodeKey) return@launch
            _uiState.update { s ->
                val merged = (s.likedCommentIds + fetchedLiked).toMutableSet()
                pendingLikeStates.forEach { (id, liked) ->
                    if (liked) merged.add(id) else merged.remove(id)
                }
                s.copy(likedCommentIds = merged)
            }
        }
    }

    private fun buildThreads(
        comments: List<EpisodeComment>,
        sortMode: CommentSortMode,
    ): List<CommentThread> {
        val repliesByParent = comments
            .filter { it.isReply && !it.deleted }
            .groupBy { it.parentCommentId }
            .mapValues { (_, list) -> list.sortedBy { it.createdAtMs } }

        val roots = comments
            .filter { !it.isReply }
            .filter { !it.deleted || !repliesByParent[it.commentId].isNullOrEmpty() }

        val sortedRoots = when (sortMode) {
            CommentSortMode.RECENT -> roots.sortedByDescending { it.createdAtMs }
            CommentSortMode.TOP -> roots.sortedWith(
                compareByDescending<EpisodeComment> { it.likesCount }
                    .thenByDescending { it.repliesCount }
                    .thenByDescending { it.createdAtMs },
            )
        }

        return sortedRoots.map { root ->
            CommentThread(
                root = root,
                replies = repliesByParent[root.commentId].orEmpty(),
            )
        }
    }

    private fun notify(message: String, severity: NotificationSeverity) {
        viewModelScope.launch {
            notificationHub.post(message = message, severity = severity)
        }
    }

    override fun onCleared() {
        super.onCleared()
        suspendObservers()
        cooldownJob?.cancel()
    }

    companion object {
        fun factory(
            currentUserId: String,
            commentsRepo: EpisodeCommentsRepository?,
            communityRepo: CommunityProfileRepository?,
            notificationHub: AppNotificationHub,
            economyLedgerRepo: EconomyLedgerRepository? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return EpisodeCommentsViewModel(
                    currentUserId = currentUserId,
                    commentsRepo = commentsRepo,
                    communityRepo = communityRepo,
                    notificationHub = notificationHub,
                    economyLedgerRepo = economyLedgerRepo,
                ) as T
            }
        }
    }
}
