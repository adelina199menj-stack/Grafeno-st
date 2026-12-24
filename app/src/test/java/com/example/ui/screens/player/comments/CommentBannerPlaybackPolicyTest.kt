package com.example.ui.screens.player.comments

import com.example.domain.model.MediaSourceType
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StoreCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentBannerPlaybackPolicyTest {

    @Test
    fun maxConcurrentVideoSlots_respectsMemoryAndReduceMotion() {
        assertEquals(
            0,
            CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(
                isLowRamDevice = false,
                isConstrainedMemory = false,
                reduceMotion = true,
            ),
        )
        assertEquals(
            0,
            CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(
                isLowRamDevice = true,
                isConstrainedMemory = false,
                reduceMotion = false,
            ),
        )
        assertEquals(
            1,
            CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(
                isLowRamDevice = false,
                isConstrainedMemory = true,
                reduceMotion = false,
            ),
        )
        assertEquals(
            2,
            CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(
                isLowRamDevice = false,
                isConstrainedMemory = false,
                reduceMotion = false,
            ),
        )
    }

    @Test
    fun selectActiveCommentVideoSlots_freezesWhileScrolling() {
        val candidates = listOf(
            CommentVideoCandidate("c1", "https://cdn.example.com/a.mp4", 10),
            CommentVideoCandidate("c2", "https://cdn.example.com/b.mp4", 20),
        )
        val active = CommentBannerPlaybackPolicy.selectActiveCommentVideoSlots(
            candidates = candidates,
            maxSlots = 2,
            isScrolling = true,
            reduceMotion = false,
        )
        assertTrue(active.isEmpty())
    }

    @Test
    fun selectActiveCommentVideoSlots_picksClosestAndDeduplicatesMediaKey() {
        val candidates = listOf(
            CommentVideoCandidate("c_far", "key_b", 320),
            CommentVideoCandidate("c_dup_near", "key_a", -20),
            CommentVideoCandidate("c_dup_far", "key_a", 150),
            CommentVideoCandidate("c_second", "key_c", -90),
            CommentVideoCandidate("", "key_d", 0),
        )
        val active = CommentBannerPlaybackPolicy.selectActiveCommentVideoSlots(
            candidates = candidates,
            maxSlots = 2,
            isScrolling = false,
            reduceMotion = false,
        )
        assertEquals(setOf("c_dup_near", "c_second"), active)
    }

    @Test
    fun shouldAnimateGif_disablesOnScrollReduceMotionOrLowRam() {
        assertTrue(
            CommentBannerPlaybackPolicy.shouldAnimateGif(
                isScrolling = false,
                reduceMotion = false,
                isLowRamDevice = false,
            ),
        )
        assertFalse(
            CommentBannerPlaybackPolicy.shouldAnimateGif(
                isScrolling = true,
                reduceMotion = false,
                isLowRamDevice = false,
            ),
        )
        assertFalse(
            CommentBannerPlaybackPolicy.shouldAnimateGif(
                isScrolling = false,
                reduceMotion = true,
                isLowRamDevice = false,
            ),
        )
        assertFalse(
            CommentBannerPlaybackPolicy.shouldAnimateGif(
                isScrolling = false,
                reduceMotion = false,
                isLowRamDevice = true,
            ),
        )
    }

    @Test
    fun commentBanner_staysIndependentFromProfileBanner() {
        val profileWithOnlyProfileBanner = PublicUserProfile(
            userId = "u1",
            bannerType = MediaSourceType.HTTPS_URL,
            bannerValue = "https://cdn.example.com/profile_loop.mp4",
            commentBannerType = MediaSourceType.PRESET,
            commentBannerValue = "",
        )
        assertFalse(profileWithOnlyProfileBanner.hasCommentBanner)
        assertFalse(profileWithOnlyProfileBanner.isVideoCommentBanner)

        val profileWithCommentBanner = profileWithOnlyProfileBanner.copy(
            commentBannerType = MediaSourceType.HTTPS_URL,
            commentBannerValue = "https://cdn.example.com/comment_loop.webm",
            equippedCommentBannerId = "comment_1",
        )
        assertTrue(profileWithCommentBanner.hasCommentBanner)
        assertTrue(profileWithCommentBanner.isVideoCommentBanner)
        assertTrue(StoreCategory.COMMENT_BANNER in StoreCategory.visibleCategories)
        assertTrue(StoreCategory.COMMENT_BANNER in StoreCategory.purchasableCategories)
        assertEquals("Comentarios", StoreCategory.COMMENT_BANNER.label)
    }
}
