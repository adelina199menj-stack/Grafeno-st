package com.example.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.PublicUserProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountLocalDataCleanupTest {
    @Test
    fun `wiping an account preserves guest profile and global app preferences`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = UserPreferencesRepository(context)
        val uid = "delete-test-${UUID.randomUUID()}"
        val previousGuestProfile = preferences.getGuestDraftProfileIfPresent()
        val guestProfile = PublicUserProfile(userId = "guest", username = "Guest local profile")
        val themeBefore = preferences.settingsFlow.first().themePresetId

        try {
            preferences.saveLocalProfileFor(uid, PublicUserProfile(userId = uid, username = "Account profile"))
            preferences.saveLocalProfileFor("guest", guestProfile)
            preferences.markAccountDeletionPending(uid)
            preferences.wipeAllAccountLocalData(uid)

            assertEquals(PublicUserProfile(userId = uid), preferences.localProfileFlowFor(uid).first())
            assertEquals("Guest local profile", preferences.getGuestDraftProfileIfPresent()?.username)
            assertEquals(themeBefore, preferences.settingsFlow.first().themePresetId)
            assertEquals(true, preferences.isAccountDeletionPending(uid))
        } finally {
            preferences.clearAccountDeletionPending(uid)
            preferences.clearUserScope(uid)
            if (previousGuestProfile == null) {
                preferences.clearUserScope("guest")
            } else {
                preferences.saveLocalProfileFor("guest", previousGuestProfile)
            }
        }
    }
}
