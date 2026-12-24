package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SignOutAndAutoSignInTest {
    @Test
    fun `explicit sign out suppression persists and is cleared for manual sign in`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = UserPreferencesRepository(context)

        preferences.setSuppressAutoSignIn(true)
        assertTrue(preferences.suppressAutoSignInFlow.first())

        preferences.setSuppressAutoSignIn(false)
        assertFalse(preferences.suppressAutoSignInFlow.first())
    }

    @Test
    fun `auth skipped and explicit sign out states remain independent`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = UserPreferencesRepository(context)

        preferences.setAuthSkipped(false)
        preferences.setSuppressAutoSignIn(true)

        assertFalse(preferences.authSkippedFlow.first())
        assertTrue(preferences.suppressAutoSignInFlow.first())

        preferences.setAuthSkipped(true)
        preferences.setSuppressAutoSignIn(false)

        assertTrue(preferences.authSkippedFlow.first())
        assertFalse(preferences.suppressAutoSignInFlow.first())
    }
}
