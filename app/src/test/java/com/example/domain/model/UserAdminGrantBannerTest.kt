package com.example.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserAdminGrantBannerTest {

    @Test
    fun showsBannerWhenGrantHasBonusPointsAndNotYetDismissed() {
        val grant = UserAdminGrant(userId = "u1", bonusPoints = 847, lastGiftNote = "Regalo de administración")
        assertTrue(grant.shouldShowGiftBanner(ack = null))
    }

    @Test
    fun hidesBannerWhenNoGiftRewardExists() {
        val grant = UserAdminGrant(userId = "u1", bonusPoints = 0, penaltyPoints = 50, giftedItemIds = emptySet())
        assertFalse(grant.shouldShowGiftBanner(ack = null))
    }

    @Test
    fun hidesBannerAfterDismissalWithSamePointsAndItems() {
        val grant = UserAdminGrant(
            userId = "u1",
            bonusPoints = 847,
            giftedItemIds = setOf("frame_1"),
            lastGiftNote = "Regalo de administración",
        )
        val ack = grant.toGiftBannerAck()
        assertFalse(grant.shouldShowGiftBanner(ack))
    }

    @Test
    fun reShowsBannerWhenNewBonusPointsArrive() {
        val initial = UserAdminGrant(userId = "u1", bonusPoints = 847)
        val updated = initial.copy(bonusPoints = 947)
        assertTrue(updated.shouldShowGiftBanner(initial.toGiftBannerAck()))
    }

    @Test
    fun reShowsBannerWhenNewCosmeticItemArrives() {
        val initial = UserAdminGrant(userId = "u1", bonusPoints = 847, giftedItemIds = setOf("frame_1"))
        val updated = initial.copy(giftedItemIds = setOf("frame_1", "banner_2"))
        assertTrue(updated.shouldShowGiftBanner(initial.toGiftBannerAck()))
    }

    @Test
    fun doesNotReShowBannerOnRevocationOrPenaltyUpdate() {
        val initial = UserAdminGrant(userId = "u1", bonusPoints = 847, giftedItemIds = setOf("frame_1", "banner_2"))
        val ack = initial.toGiftBannerAck()

        val revoked = initial.copy(bonusPoints = 500, giftedItemIds = setOf("frame_1"))
        val penalized = initial.copy(
            penaltyPoints = 100,
            lastGiftNote = "Penalización (Medio): -100 pts",
            updatedAtMs = 999999L,
        )

        assertFalse(revoked.shouldShowGiftBanner(ack))
        assertFalse(penalized.shouldShowGiftBanner(ack))
    }

    @Test
    fun displayGiftNoteFiltersOutPenaltyNotes() {
        val penaltyGrant = UserAdminGrant(userId = "u1", bonusPoints = 847, lastGiftNote = "Penalización (Medio): -50 pts")
        val normalGrant = UserAdminGrant(userId = "u1", bonusPoints = 847, lastGiftNote = "  Regalo de administración  ")
        assertNull(penaltyGrant.displayGiftNote)
        assertEquals("Regalo de administración", normalGrant.displayGiftNote)
    }
}
