package com.example.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserBanVisibilityTest {

    @Test
    fun profileVisibilityRestrictionStopsAtBanExpiration() {
        val nowMs = 10_000L
        val timedBan = UserBanRecord(
            banned = true,
            sanctionLevel = SanctionLevel.MEDIUM,
            hidePublicProfile = true,
            expiresAtMs = nowMs + 1_000L,
        )

        assertTrue(timedBan.hidesPublicProfileAt(nowMs))
        assertFalse(timedBan.hidesPublicProfileAt(nowMs + 1_000L))
        assertFalse(timedBan.copy(banned = false).hidesPublicProfileAt(nowMs))
    }
}
