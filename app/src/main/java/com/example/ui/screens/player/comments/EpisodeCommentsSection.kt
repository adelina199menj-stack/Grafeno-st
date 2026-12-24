package com.example.ui.screens.player.comments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.core.device.DevicePerformance
import com.example.core.media.BannerMediaCache
import com.example.domain.model.CommentSortMode
import com.example.domain.model.MediaSourceType
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.components.CommentBannerVideoPool
import com.example.ui.screens.player.LocalMainPlaybackActive
import com.example.ui.theme.ArcticBackdrop
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.LocalArcticTheme
import com.example.ui.theme.StyledDivider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val CONTENT_TYPE_ROOT = "comment_root"
private const val CONTENT_TYPE_REPLY_TOGGLE = "comment_reply_toggle"
private const val CONTENT_TYPE_REPLY = "comment_reply"
private const val CONTENT_TYPE_LOAD_MORE = "comment_load_more"

@Composable
fun EpisodeCommentsSection(
    slug: String,
    episodeNumber: Int,
    viewModel: EpisodeCommentsViewModel,
    onOpenPublicProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val presetTheme = LocalArcticTheme.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }
    val authCancelledMessage = stringResource(R.string.auth_error_cancelled)
    var timeTick by remember { mutableLongStateOf(0L) }
    val backdropLayer: androidx.compose.ui.graphics.layer.GraphicsLayer? = null
    var commentsAreaOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }
    val composerClearance = when {
        state.showEmojiPanel -> 272.dp
        state.replyTarget != null || state.editingComment != null -> 134.dp
        else -> 80.dp
    }

    val commentsListState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { commentsListState.isScrollInProgress } }
    val isLowRam = remember(context) { DevicePerformance.isLowRamDevice(context) }
    val isConstrainedMem = remember(context) { DevicePerformance.profile(context).commentVideoPoolMaxPlayers <= 1 }
    val reduceMotion = LocalAppDesign.current.reducedMotion
    val isMainVideoPlaying = LocalMainPlaybackActive.current

    // M14: Usar CommentBannerPlaybackPolicy.maxConcurrentVideoSlots como única regla de slots.
    val maxVideoSlots = remember(isLowRam, isConstrainedMem, reduceMotion, isMainVideoPlaying) {
        if (isMainVideoPlaying) {
            0
        } else {
            CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(
                isLowRamDevice = isLowRam,
                isConstrainedMemory = isConstrainedMem,
                reduceMotion = reduceMotion,
            )
        }
    }
    var settledActiveVideoIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val animateCommentGifs = remember(isScrolling, reduceMotion, isLowRam, isMainVideoPlaying) {
        !isMainVideoPlaying && CommentBannerPlaybackPolicy.shouldAnimateGif(
            isScrolling = isScrolling,
            reduceMotion = reduceMotion,
            isLowRamDevice = isLowRam,
        )
    }

    // M18: Refrescar tiempos relativos cada 60 s solo mientras la pantalla está STARTED.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(60_000L)
                timeTick++
            }
        }
    }

    DisposableEffect(viewModel) {
        onDispose {
            settledActiveVideoIds = emptySet()
            CommentBannerVideoPool.releaseAll()
            viewModel.suspendObservers()
        }
    }

    LaunchedEffect(isMainVideoPlaying) {
        if (isMainVideoPlaying) {
            settledActiveVideoIds = emptySet()
            CommentBannerVideoPool.releaseAll()
            BannerMediaCache.cancelPendingPrefetches()
        }
    }

    // H20: Firma compacta para evitar alojar List<Pair> en cada frame de scroll; pausado en background.
    LaunchedEffect(lifecycleOwner, commentsListState, state.visibleThreads, state.profilesByUserId, state.expandedReplyParentIds, maxVideoSlots, isMainVideoPlaying) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow {
                val layoutInfo = commentsListState.layoutInfo
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                val isMoving = commentsListState.isScrollInProgress
                val visibleItems = layoutInfo.visibleItemsInfo
                var signature = if (isMoving) 1 else 0
                signature = 31 * signature + viewportCenter
                for (i in visibleItems.indices) {
                    val info = visibleItems[i]
                    signature = 31 * signature + info.key.hashCode()
                    signature = 31 * signature + info.offset
                }
                signature
            }
                .distinctUntilChanged()
                .collectLatest {
                    val layoutInfo = commentsListState.layoutInfo
                    val isMoving = commentsListState.isScrollInProgress
                    if (isMoving || maxVideoSlots <= 0 || isMainVideoPlaying) {
                        settledActiveVideoIds = emptySet()
                        return@collectLatest
                    }
                    delay(CommentBannerPlaybackPolicy.DEFAULT_SCROLL_SETTLE_DELAY_MS)
                    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                    val visibleItemsSnapshot = layoutInfo.visibleItemsInfo.mapNotNull { info ->
                        val rawKey = info.key as? String ?: return@mapNotNull null
                        val commentId = when {
                            rawKey.startsWith("reply_") -> rawKey.removePrefix("reply_")
                            rawKey.startsWith("toggle_") || rawKey == "load_more_comments" -> return@mapNotNull null
                            else -> rawKey
                        }
                        Triple(commentId, info.offset, info.size)
                    }
                    val allCommentsSnapshot = state.allComments
                    val profilesSnapshot = state.profilesByUserId
                    val (commentsById, candidates) = kotlinx.coroutines.withContext(com.example.core.concurrency.AppDispatchers.compute) {
                        val map = allCommentsSnapshot.associateBy { it.commentId }
                        val list = buildList {
                            visibleItemsSnapshot.forEach { (commentId, offset, size) ->
                                val comment = map[commentId] ?: return@forEach
                                val profile = profilesSnapshot[comment.authorId] ?: return@forEach
                                if (profile.isVideoCommentBanner) {
                                    val itemCenter = offset + (size / 2)
                                    add(
                                        CommentVideoCandidate(
                                            commentId = comment.commentId,
                                            mediaKey = BannerMediaCache.canonicalCacheKey(profile.commentBannerValue),
                                            distanceFromCenterPx = itemCenter - viewportCenter,
                                        ),
                                    )
                                }
                            }
                        }
                        map to list
                    }
                    val selected = CommentBannerPlaybackPolicy.selectActiveCommentVideoSlots(
                        candidates = candidates,
                        maxSlots = maxVideoSlots,
                        isScrolling = false,
                        reduceMotion = reduceMotion,
                    )
                    settledActiveVideoIds = selected
                    val primaryId = selected.firstOrNull()
                    if (primaryId != null && !isMainVideoPlaying) {
                        val primaryAuthorId = commentsById[primaryId]?.authorId
                        val primaryProfile = primaryAuthorId?.let { state.profilesByUserId[it] }
                        if (primaryProfile != null &&
                            primaryProfile.commentBannerType == MediaSourceType.HTTPS_URL &&
                            primaryProfile.isVideoCommentBanner
                        ) {
                            BannerMediaCache.prefetchBannerAsync(
                                context = context,
                                rawUrl = primaryProfile.commentBannerValue,
                                isHighPriority = false,
                            )
                        }
                    }
                }
        }
    }

    LaunchedEffect(slug, episodeNumber) {
        viewModel.bindEpisode(slug = slug, episodeNumber = episodeNumber)
    }

    val design = LocalAppDesign.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(design.colors.bgMid)
            .imePadding()
            .testTag("player_comments_slot"),
    ) {
        CommentsHeaderBar(
            totalCount = state.totalVisibleCount,
            sortMode = state.sortMode,
            onSelectSort = viewModel::setSortMode,
            onOpenRules = viewModel::openRulesDialog,
        )

        StyledDivider()

        if (state.isBanned) {
            Surface(
                color = KoriPalette.ErrorRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, KoriPalette.ErrorRed.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = KoriPalette.ErrorRed,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val restriction = state.commentRestriction
                        Text(
                            text = "Comentarios restringidos en tu cuenta (${restriction?.effectiveSanctionLevel?.label ?: "Sanción"}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = KoriPalette.TextPrimary,
                        )
                        val detail = remember(restriction?.reason, restriction?.expiresAtMs) {
                            buildString {
                                if (!restriction?.reason.isNullOrBlank()) append("Motivo: ${restriction?.reason}")
                                val exp = restriction?.expiresAtMs ?: 0L
                                if (exp > 0L) {
                                    if (isNotEmpty()) append(" • ")
                                    val fmt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
                                    append("Hasta ${fmt.format(Date(exp))}")
                                }
                            }
                        }
                        if (detail.isNotBlank()) {
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        ArcticBackdrop(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { commentsAreaOriginInWindow = it.positionInWindow() },
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.isLoading -> {
                        CommentsLoadingSkeleton(modifier = Modifier.fillMaxSize())
                    }
                    state.errorMessage != null -> {
                        CommentsErrorState(
                            message = state.errorMessage.orEmpty(),
                            onRetry = viewModel::retry,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = composerClearance),
                        )
                    }
                    state.visibleThreads.isEmpty() -> {
                        CommentsEmptyState(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = composerClearance),
                        )
                    }
                    else -> {
                        // H20: Respuestas planas como ítems independientes de LazyColumn con key y contentType.
                        LazyColumn(
                            state = commentsListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("comments_lazy_list"),
                            contentPadding = PaddingValues(
                                start = 10.dp,
                                end = 10.dp,
                                top = 8.dp,
                                bottom = composerClearance,
                            ),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.visibleThreads.forEach { thread ->
                                val root = thread.root
                                item(key = root.commentId, contentType = CONTENT_TYPE_ROOT) {
                                    SingleCommentBlock(
                                        comment = root,
                                        profile = state.profilesByUserId[root.authorId],
                                        isLiked = root.commentId in state.likedCommentIds,
                                        isSpoilerRevealed = root.commentId in state.revealedSpoilerIds,
                                        currentUserId = state.currentUserId,
                                        canModerate = state.canModerate,
                                        isCurrentUserAdmin = state.isCurrentUserAdmin,
                                        economyStats = state.economyStatsByUserId[root.authorId],
                                        isReply = false,
                                        playCommentVideo = root.commentId in settledActiveVideoIds,
                                        animateCommentGif = animateCommentGifs,
                                        timeTick = timeTick,
                                        onAuthorClick = onOpenPublicProfile,
                                        onToggleLike = { viewModel.toggleLike(root) },
                                        onReply = { viewModel.startReply(root) },
                                        onToggleRevealSpoiler = { viewModel.toggleRevealSpoiler(root.commentId) },
                                        onEdit = { viewModel.startEdit(root) },
                                        onDelete = { viewModel.requestDelete(root) },
                                        onReport = { viewModel.openReportSheet(root) },
                                        modifier = Modifier.testTag("comment_thread_${root.commentId}"),
                                    )
                                }

                                if (thread.replies.isNotEmpty()) {
                                    val expanded = root.commentId in state.expandedReplyParentIds
                                    item(
                                        key = "toggle_${root.commentId}",
                                        contentType = CONTENT_TYPE_REPLY_TOGGLE,
                                    ) {
                                        CommentRepliesToggleRow(
                                            rootCommentId = root.commentId,
                                            count = thread.replies.size,
                                            isExpanded = expanded,
                                            onToggle = { viewModel.toggleExpandReplies(root.commentId) },
                                        )
                                    }

                                    if (expanded) {
                                        items(
                                            items = thread.replies,
                                            key = { "reply_${it.commentId}" },
                                            contentType = { CONTENT_TYPE_REPLY },
                                        ) { reply ->
                                            CommentReplyRowCard(
                                                reply = reply,
                                                profile = state.profilesByUserId[reply.authorId],
                                                isLiked = reply.commentId in state.likedCommentIds,
                                                isSpoilerRevealed = reply.commentId in state.revealedSpoilerIds,
                                                currentUserId = state.currentUserId,
                                                canModerate = state.canModerate,
                                                isCurrentUserAdmin = state.isCurrentUserAdmin,
                                                economyStats = state.economyStatsByUserId[reply.authorId],
                                                playCommentVideo = reply.commentId in settledActiveVideoIds,
                                                animateCommentGif = animateCommentGifs,
                                                timeTick = timeTick,
                                                onAuthorClick = onOpenPublicProfile,
                                                onToggleLike = { viewModel.toggleLike(reply) },
                                                onReply = { viewModel.startReply(reply) },
                                                onToggleRevealSpoiler = { viewModel.toggleRevealSpoiler(reply.commentId) },
                                                onEdit = { viewModel.startEdit(reply) },
                                                onDelete = { viewModel.requestDelete(reply) },
                                                onReport = { viewModel.openReportSheet(reply) },
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.hasMoreRoots) {
                                item(key = "load_more_comments", contentType = CONTENT_TYPE_LOAD_MORE) {
                                    OutlinedButton(
                                        onClick = viewModel::loadMoreRoots,
                                        border = BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("comments_load_more_button"),
                                    ) {
                                        Text(
                                            text = "Cargar más comentarios",
                                            color = presetTheme.primaryAccent,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CommentComposerBar(
                draftText = state.draftText,
                isSpoiler = state.isSpoiler,
                isGuest = state.isGuest,
                isBanned = state.isBanned,
                isSubmitting = state.isSubmitting,
                cooldownSecondsRemaining = state.cooldownSecondsRemaining,
                inputError = state.inputError,
                replyTarget = state.replyTarget,
                editingComment = state.editingComment,
                showEmojiPanel = state.showEmojiPanel,
                currentUserProfile = state.currentUserProfile,
                onDraftChanged = viewModel::onDraftChanged,
                onToggleSpoiler = viewModel::toggleSpoilerDraft,
                onToggleEmojiPanel = viewModel::toggleEmojiPanel,
                onCloseEmojiPanel = viewModel::closeEmojiPanel,
                onCancelContext = viewModel::cancelComposerContext,
                onSubmit = viewModel::submitComment,
                onGuestTap = viewModel::requestComposerFocusAsGuest,
                backdropLayer = backdropLayer,
                backdropOriginInWindow = commentsAreaOriginInWindow,
                replyToAuthorLabel = state.replyToAuthorLabel,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (state.showRulesDialog) {
        CommentRulesDialog(onDismiss = viewModel::dismissRulesDialog)
    }

    state.pendingDeleteTarget?.let { target ->
        CommentDeleteConfirmDialog(
            comment = target,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDeleteDialog,
        )
    }

    if (state.reportTarget != null) {
        CommentReportSheet(
            isSubmitting = state.isSubmittingReport,
            onSubmit = viewModel::submitReport,
            onDismiss = viewModel::dismissReportSheet,
        )
    }

    if (state.showGuestAuthDialog) {
        CommentGuestAuthDialog(
            isSigningIn = isSigningIn,
            errorMessage = signInError,
            onSignInClick = {
                if (isSigningIn) return@CommentGuestAuthDialog
                isSigningIn = true
                signInError = null
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = {
                        isSigningIn = false
                        viewModel.dismissGuestAuthDialog()
                    },
                    onAuthCancelled = {
                        isSigningIn = false
                        signInError = authCancelledMessage
                    },
                    onAuthError = { msg ->
                        isSigningIn = false
                        signInError = msg
                    },
                )
            },
            onDismiss = {
                signInError = null
                viewModel.dismissGuestAuthDialog()
            },
        )
    }
}

@Composable
private fun CommentsHeaderBar(
    totalCount: Int,
    sortMode: CommentSortMode,
    onSelectSort: (CommentSortMode) -> Unit,
    onOpenRules: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Comentarios",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = KoriPalette.TextPrimary,
        )
        Text(
            text = totalCount.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = KoriPalette.TextSecondary,
        )

        Spacer(modifier = Modifier.weight(1f))

        val design = LocalAppDesign.current
        CommentSortMode.entries.forEach { mode ->
            val selected = mode == sortMode
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(design.shapes.chip)
                    .background(if (selected) presetTheme.activePillBg else Color.Transparent)
                    .then(
                        if (selected && design.style == AppVisualStyle.NEOBRUTALISM) {
                            Modifier.border(1.5.dp, design.colors.border, design.shapes.chip)
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelectSort(mode) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("comments_sort_${mode.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) KoriPalette.OnActivePill else KoriPalette.TextSecondary,
                )
            }
        }

        IconButton(
            onClick = onOpenRules,
            modifier = Modifier.testTag("comments_rules_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = "Normas de comentarios",
                tint = KoriPalette.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun CommentsLoadingSkeleton(modifier: Modifier = Modifier) {
    val presetTheme = LocalArcticTheme.current
    val design = LocalAppDesign.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) {
            Surface(
                shape = design.shapes.cardCompact,
                color = presetTheme.glassSurface.copy(alpha = 0.65f),
                border = BorderStroke(design.elevation.borderWidth, presetTheme.glassBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(presetTheme.glassSurfaceElevated.copy(alpha = 0.55f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(presetTheme.glassSurfaceElevated.copy(alpha = 0.42f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(presetTheme.glassSurfaceElevated.copy(alpha = 0.32f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentsEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.Forum,
            contentDescription = null,
            tint = KoriPalette.AccentText.copy(alpha = 0.85f),
            modifier = Modifier.size(38.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Aún no hay comentarios en este episodio",
            style = MaterialTheme.typography.titleSmall,
            color = KoriPalette.TextPrimary,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Sé el primero en compartir tu opinión. Recuerda marcar los spoilers.",
            style = MaterialTheme.typography.bodySmall,
            color = KoriPalette.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CommentsErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = KoriPalette.ErrorRed,
            modifier = Modifier.size(34.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = KoriPalette.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = presetTheme.primaryAccent,
                contentColor = presetTheme.onPrimaryAccent,
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("comments_retry_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text("Reintentar")
        }
    }
}
