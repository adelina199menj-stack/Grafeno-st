package com.example

import com.example.ui.screens.player.comments.CommentBannerPlaybackPolicy
import com.example.ui.screens.player.comments.EpisodeDraftStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeCommentsLogicTest {

    @Test
    fun `episode draft store isolates drafts and spoiler flag per episode key`() {
        val store = EpisodeDraftStore()
        store.save("naruto__ep_1", "Primer borrador", isSpoiler = true)
        store.save("naruto__ep_2", "Segundo borrador", isSpoiler = false)

        val ep1 = store.get("naruto__ep_1")
        assertEquals("Primer borrador", ep1.text)
        assertTrue(ep1.isSpoiler)

        val ep2 = store.get("naruto__ep_2")
        assertEquals("Segundo borrador", ep2.text)
        assertFalse(ep2.isSpoiler)

        assertEquals("", store.get("naruto__ep_3").text)

        store.clear("naruto__ep_1")
        assertEquals("", store.get("naruto__ep_1").text)
        assertEquals("Segundo borrador", store.get("naruto__ep_2").text)
    }

    @Test
    fun `comment banner policy computes bounded slots for low ram constrained and reduced motion`() {
        assertEquals(0, CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(isLowRamDevice = true, isConstrainedMemory = false, reduceMotion = false))
        assertEquals(0, CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(isLowRamDevice = false, isConstrainedMemory = false, reduceMotion = true))
        assertEquals(1, CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(isLowRamDevice = false, isConstrainedMemory = true, reduceMotion = false))
        assertEquals(2, CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(isLowRamDevice = false, isConstrainedMemory = false, reduceMotion = false))
    }
}
