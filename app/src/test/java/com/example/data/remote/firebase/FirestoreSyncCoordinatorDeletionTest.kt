package com.example.data.remote.firebase

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class FirestoreSyncCoordinatorDeletionTest {
    @Test
    fun `local cleanup rejects a different active account`() {
        val error = try {
            requireLocalCleanupSessionMatch(activeUid = "account-b", requestedUid = "account-a")
            fail("Expected cleanup to reject a different active account.")
            return
        } catch (expected: IllegalStateException) {
            expected
        }

        assertEquals(
            "La sesión activa cambió; no se limpiarán datos locales de otra cuenta.",
            error.message,
        )
    }

    @Test
    fun `local cleanup allows the requested account or no active session`() {
        requireLocalCleanupSessionMatch(activeUid = "account-a", requestedUid = "account-a")
        requireLocalCleanupSessionMatch(activeUid = null, requestedUid = "account-a")
        requireLocalCleanupSessionMatch(activeUid = null, requestedUid = null)
    }
}
