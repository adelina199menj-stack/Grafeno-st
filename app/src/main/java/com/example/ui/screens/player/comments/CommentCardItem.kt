package com.example.ui.screens.player.comments

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AdminIdentityCatalog
import com.example.domain.model.CommentThread
import com.example.domain.model.CommentTimeFormatter
import com.example.domain.model.EpisodeComment
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.economy.EconomyLeaderboardEntry
import com.example.ui.components.GlobalCommentIdentityHeader
import com.example.ui.components.resolveAdminCardBorderStroke
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

@Composable
fun CommentThreadCard(
    thread: CommentThread,
    profilesByUserId: Map<String, PublicUserProfile>,
    likedCommentIds: Set<String>,
    revealedSpoilerIds: Set<String>,
    isRepliesExpanded: Boolean,
    currentUserId: String,
    canModerate: Boolean,
    isCurrentUserAdmin: Boolean = false,
    economyStatsByUserId: Map<String, EconomyLeaderboardEntry> = emptyMap(),
    activeVideoCommentIds: Set<String> = emptySet(),
    animateCommentGifs: Boolean = false,
    timeTick: Long = 0L,
    onAuthorClick: (String) -> Unit,
    onToggleLike: (EpisodeComment) -> Unit,
    onReply: (EpisodeComment) -> Unit,
    onToggleRevealSpoiler: (String) -> Unit,
    onToggleExpandReplies: (String) -> Unit,
    onEdit: (EpisodeComment) -> Unit,
    onDelete: (EpisodeComment) -> Unit,
    onReport: (EpisodeComment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val root = thread.root
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("comment_thread_${root.commentId}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SingleCommentBlock(
            comment = root,
            profile = profilesByUserId[root.authorId],
            isLiked = root.commentId in likedCommentIds,
            isSpoilerRevealed = root.commentId in revealedSpoilerIds,
            currentUserId = currentUserId,
            canModerate = canModerate,
            isCurrentUserAdmin = isCurrentUserAdmin,
            economyStats = economyStatsByUserId[root.authorId],
            isReply = false,
            playCommentVideo = root.commentId in activeVideoCommentIds,
            animateCommentGif = animateCommentGifs,
            timeTick = timeTick,
            onAuthorClick = onAuthorClick,
            onToggleLike = { onToggleLike(root) },
            onReply = { onReply(root) },
            onToggleRevealSpoiler = { onToggleRevealSpoiler(root.commentId) },
            onEdit = { onEdit(root) },
            onDelete = { onDelete(root) },
            onReport = { onReport(root) },
        )

        if (thread.replies.isNotEmpty()) {
            CommentRepliesToggleRow(
                rootCommentId = root.commentId,
                count = thread.replies.size,
                isExpanded = isRepliesExpanded,
                onToggle = { onToggleExpandReplies(root.commentId) },
            )
            if (isRepliesExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    thread.replies.forEach { reply ->
                        CommentReplyRowCard(
                            reply = reply,
                            profile = profilesByUserId[reply.authorId],
                            isLiked = reply.commentId in likedCommentIds,
                            isSpoilerRevealed = reply.commentId in revealedSpoilerIds,
                            currentUserId = currentUserId,
                            canModerate = canModerate,
                            isCurrentUserAdmin = isCurrentUserAdmin,
                            economyStats = economyStatsByUserId[reply.authorId],
                            playCommentVideo = reply.commentId in activeVideoCommentIds,
                            animateCommentGif = animateCommentGifs,
                            timeTick = timeTick,
                            onAuthorClick = onAuthorClick,
                            onToggleLike = { onToggleLike(reply) },
                            onReply = { onReply(reply) },
                            onToggleRevealSpoiler = { onToggleRevealSpoiler(reply.commentId) },
                            onEdit = { onEdit(reply) },
                            onDelete = { onDelete(reply) },
                            onReport = { onReport(reply) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CommentRepliesToggleRow(
    rootCommentId: String,
    count: Int,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = modifier
            .padding(start = 10.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("comment_toggle_replies_$rootCommentId"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (isExpanded) "Ocultar respuestas" else "Ver respuestas",
            tint = presetTheme.primaryAccent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = if (isExpanded) {
                "Ocultar respuestas ($count)"
            } else if (count == 1) {
                "Ver 1 respuesta"
            } else {
                "Ver $count respuestas"
            },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = presetTheme.primaryAccent,
        )
    }
}

@Composable
fun CommentReplyRowCard(
    reply: EpisodeComment,
    profile: PublicUserProfile?,
    isLiked: Boolean,
    isSpoilerRevealed: Boolean,
    currentUserId: String,
    canModerate: Boolean,
    isCurrentUserAdmin: Boolean = false,
    economyStats: EconomyLeaderboardEntry? = null,
    playCommentVideo: Boolean = false,
    animateCommentGif: Boolean = false,
    timeTick: Long = 0L,
    onAuthorClick: (String) -> Unit,
    onToggleLike: () -> Unit,
    onReply: () -> Unit,
    onToggleRevealSpoiler: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .width(2.dp)
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(presetTheme.primaryAccent.copy(alpha = 0.25f)),
        )
        SingleCommentBlock(
            comment = reply,
            profile = profile,
            isLiked = isLiked,
            isSpoilerRevealed = isSpoilerRevealed,
            currentUserId = currentUserId,
            canModerate = canModerate,
            isCurrentUserAdmin = isCurrentUserAdmin,
            economyStats = economyStats,
            isReply = true,
            playCommentVideo = playCommentVideo,
            animateCommentGif = animateCommentGif,
            timeTick = timeTick,
            onAuthorClick = onAuthorClick,
            onToggleLike = onToggleLike,
            onReply = onReply,
            onToggleRevealSpoiler = onToggleRevealSpoiler,
            onEdit = onEdit,
            onDelete = onDelete,
            onReport = onReport,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun SingleCommentBlock(
    comment: EpisodeComment,
    profile: PublicUserProfile?,
    isLiked: Boolean,
    isSpoilerRevealed: Boolean,
    currentUserId: String,
    canModerate: Boolean,
    isCurrentUserAdmin: Boolean = false,
    economyStats: EconomyLeaderboardEntry? = null,
    isReply: Boolean,
    playCommentVideo: Boolean = false,
    animateCommentGif: Boolean = false,
    timeTick: Long = 0L,
    onAuthorClick: (String) -> Unit,
    onToggleLike: () -> Unit,
    onReply: () -> Unit,
    onToggleRevealSpoiler: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    var showMenu by remember { mutableStateOf(false) }

    val isOwner = currentUserId.isNotBlank() && currentUserId != "guest" && comment.authorId == currentUserId
    val canDelete = isOwner || canModerate

    val cardShape = RoundedCornerShape(16.dp)
    val bannerShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    val effectiveProfile = remember(profile, comment.authorId, comment.authorNameSnapshot, comment.authorHandleSnapshot) {
        profile ?: PublicUserProfile(
            userId = comment.authorId,
            username = comment.authorNameSnapshot.ifBlank { "Usuario" },
            handle = comment.authorHandleSnapshot,
            badges = emptyList(),
        )
    }
    val effectiveIdentity = remember(effectiveProfile, isOwner, isCurrentUserAdmin) {
        AdminIdentityCatalog.resolveEffective(
            profile = effectiveProfile,
            isKnownAdmin = isOwner && isCurrentUserAdmin,
        )
    }
    val timeLabel = remember(comment.createdAtMs, comment.edited, timeTick) {
        val base = CommentTimeFormatter.formatRelative(comment.createdAtMs)
        if (comment.edited) "$base · Editado" else base
    }
    val cardBorder = if (comment.deleted) {
        BorderStroke(0.75.dp, presetTheme.glassBorder)
    } else {
        resolveAdminCardBorderStroke(effectiveIdentity, presetTheme.glassBorder)
    }

    Surface(
        shape = cardShape,
        color = presetTheme.glassSurface.copy(alpha = if (isReply) 0.50f else 0.64f),
        border = cardBorder,
        modifier = modifier
            .fillMaxWidth()
            .testTag("comment_card_${comment.commentId}"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (comment.deleted) {
                Text(
                    text = "Comentario eliminado",
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = KoriPalette.TextMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                )
            } else {
                GlobalCommentIdentityHeader(
                    profile = effectiveProfile,
                    subtitle = "",
                    animate = false,
                    playCommentVideo = playCommentVideo,
                    animateCommentGif = animateCommentGif,
                    shape = bannerShape,
                    showBorder = false,
                    compactCommentMode = true,
                    isKnownAdmin = isOwner && isCurrentUserAdmin,
                    identityOverride = effectiveIdentity,
                    rankBadge = economyStats?.rank,
                    rankLabel = economyStats?.rankLabel.orEmpty(),
                    nameColorOverrideHex = economyStats?.equippedNameColorHex.orEmpty(),
                    onAuthorClick = { onAuthorClick(comment.authorId) },
                    modifier = Modifier.testTag("comment_author_${comment.commentId}"),
                )

                // H20: Solo envolver en AnimatedContent los comentarios marcados como spoiler.
                if (comment.spoiler) {
                    AnimatedContent(
                        targetState = !isSpoilerRevealed,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "spoiler_transition",
                    ) { masked ->
                        if (masked) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = KoriPalette.BadgeAmber.copy(alpha = 0.12f),
                                border = BorderStroke(0.75.dp, KoriPalette.BadgeAmber.copy(alpha = 0.40f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, top = 6.dp)
                                    .heightIn(min = 48.dp)
                                    .clickable(onClick = onToggleRevealSpoiler)
                                    .testTag("comment_spoiler_mask_${comment.commentId}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VisibilityOff,
                                        contentDescription = "Spoiler oculto",
                                        tint = KoriPalette.BadgeAmber,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Spoiler · Tocar para revelar",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = KoriPalette.BadgeAmber,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        } else {
                            CommentPlainBody(comment.body)
                        }
                    }
                } else {
                    CommentPlainBody(comment.body)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleLike)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("comment_like_${comment.commentId}"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isLiked) "Quitar me gusta" else "Me gusta",
                            tint = if (isLiked) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = comment.likesCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = if (isLiked) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                            fontWeight = if (isLiked) FontWeight.Bold else FontWeight.Normal,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onReply)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("comment_reply_${comment.commentId}"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                            contentDescription = "Responder",
                            tint = KoriPalette.TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Responder",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = KoriPalette.TextSecondary,
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = KoriPalette.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(end = 2.dp)
                            .testTag("comment_time_${comment.commentId}"),
                    )

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("comment_menu_${comment.commentId}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Opciones del comentario",
                                tint = KoriPalette.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        com.example.ui.theme.StyledDropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            if (isOwner) {
                                DropdownMenuItem(
                                    text = { Text("Editar", color = KoriPalette.TextPrimary) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = null,
                                            tint = presetTheme.primaryAccent,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onEdit()
                                    },
                                )
                            }
                            if (canDelete) {
                                DropdownMenuItem(
                                    text = { Text("Eliminar", color = KoriPalette.ErrorRed) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = KoriPalette.ErrorRed,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onDelete()
                                    },
                                )
                            }
                            if (!isOwner) {
                                DropdownMenuItem(
                                    text = { Text("Reportar", color = KoriPalette.TextPrimary) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Flag,
                                            contentDescription = null,
                                            tint = KoriPalette.BadgeAmber,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onReport()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentPlainBody(body: String) {
    Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
        ),
        color = KoriPalette.TextPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp),
    )
}
