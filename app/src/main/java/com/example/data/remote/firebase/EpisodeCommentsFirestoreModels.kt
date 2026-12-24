package com.example.data.remote.firebase

import androidx.annotation.Keep
import com.example.domain.model.CommentReportReason
import com.example.domain.model.EpisodeComment
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class EpisodeCommentDoc(
    val commentId: String = "",
    val episodeKey: String = "",
    val slug: String = "",
    val episodeNumber: Int = 0,
    val parentCommentId: String = "",
    val authorId: String = "",
    val authorNameSnapshot: String = "",
    val authorHandleSnapshot: String = "",
    val body: String = "",
    val spoiler: Boolean = false,
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val likesCount: Int = 0,
    val repliesCount: Int = 0,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): EpisodeComment {
        val effectiveTimeMs = when {
            createdAtMs > 0L -> createdAtMs
            createdAt != null -> createdAt.toDate().time
            else -> 0L
        }
        return EpisodeComment(
            commentId = commentId,
            episodeKey = episodeKey,
            slug = slug,
            episodeNumber = episodeNumber,
            parentCommentId = parentCommentId,
            authorId = authorId,
            authorNameSnapshot = authorNameSnapshot.ifBlank { "Usuario" },
            authorHandleSnapshot = authorHandleSnapshot,
            body = body,
            spoiler = spoiler,
            edited = edited,
            deleted = deleted,
            likesCount = likesCount.coerceAtLeast(0),
            repliesCount = repliesCount.coerceAtLeast(0),
            createdAtMs = effectiveTimeMs,
        )
    }

    fun toCreateMap(): Map<String, Any> = mapOf(
        "commentId" to commentId,
        "episodeKey" to episodeKey,
        "slug" to slug,
        "episodeNumber" to episodeNumber,
        "parentCommentId" to parentCommentId,
        "authorId" to authorId,
        "authorNameSnapshot" to authorNameSnapshot.take(40).ifBlank { "Usuario" },
        "authorHandleSnapshot" to authorHandleSnapshot.take(24),
        "body" to body,
        "spoiler" to spoiler,
        "edited" to false,
        "deleted" to false,
        "likesCount" to 0,
        "repliesCount" to 0,
        "createdAtMs" to createdAtMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class CommentReportDoc(
    val reportId: String = "",
    val commentId: String = "",
    val episodeKey: String = "",
    val reporterId: String = "",
    val reason: String = CommentReportReason.OTHER.name,
    val details: String = "",
    val status: String = "OPEN",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "reportId" to reportId,
        "commentId" to commentId,
        "episodeKey" to episodeKey,
        "reporterId" to reporterId,
        "reason" to reason,
        "details" to details.take(240),
        "status" to "OPEN",
        "createdAtMs" to createdAtMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class CommentRateLimitDoc(
    val userId: String = "",
    @ServerTimestamp val lastPostedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
