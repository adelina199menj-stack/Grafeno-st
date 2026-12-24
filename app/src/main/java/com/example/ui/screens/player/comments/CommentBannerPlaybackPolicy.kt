package com.example.ui.screens.player.comments

import kotlin.math.abs

/**
 * Visible comment candidate that holds an animated video banner.
 */
data class CommentVideoCandidate(
    val commentId: String,
    val mediaKey: String,
    val distanceFromCenterPx: Int,
)

/**
 * Pure, testable playback policy for comment banners so threads with 100+ comments
 * stay bounded in RAM, CPU, and hardware MediaCodec decoders.
 */
object CommentBannerPlaybackPolicy {
    const val DEFAULT_SCROLL_SETTLE_DELAY_MS = 180L
    const val MAX_COMMENT_GIF_WIDTH_PX = 480
    const val MAX_COMMENT_GIF_HEIGHT_PX = 144

    fun maxConcurrentVideoSlots(
        isLowRamDevice: Boolean,
        isConstrainedMemory: Boolean,
        reduceMotion: Boolean,
    ): Int = when {
        reduceMotion -> 0
        isLowRamDevice -> 0
        isConstrainedMemory -> 1
        else -> 2
    }

    /**
     * Selects up to [maxSlots] visible video-banner comments closest to viewport center.
     * - Freezes playback during active scroll so flinging stays at 60 fps.
     * - Deduplicates by [CommentVideoCandidate.mediaKey] so multiple replies by the same
     *   author reuse posters instead of spinning up redundant decoders for identical clips.
     */
    fun selectActiveCommentVideoSlots(
        candidates: List<CommentVideoCandidate>,
        maxSlots: Int,
        isScrolling: Boolean,
        reduceMotion: Boolean,
    ): Set<String> {
        if (isScrolling || reduceMotion || maxSlots <= 0 || candidates.isEmpty()) {
            return emptySet()
        }
        val chosenIds = LinkedHashSet<String>(maxSlots)
        val seenMediaKeys = HashSet<String>(maxSlots)
        val sorted = candidates
            .asSequence()
            .filter { it.commentId.isNotBlank() && it.mediaKey.isNotBlank() }
            .sortedWith(
                compareBy<CommentVideoCandidate> { abs(it.distanceFromCenterPx) }
                    .thenBy { it.commentId },
            )
        for (candidate in sorted) {
            if (seenMediaKeys.add(candidate.mediaKey)) {
                chosenIds.add(candidate.commentId)
                if (chosenIds.size >= maxSlots) break
            }
        }
        return chosenIds
    }

    fun shouldAnimateGif(
        isScrolling: Boolean,
        reduceMotion: Boolean,
        isLowRamDevice: Boolean,
    ): Boolean = !isScrolling && !reduceMotion && !isLowRamDevice
}
