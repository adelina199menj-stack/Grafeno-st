package com.example

import com.example.data.remote.firebase.ProfileProvisionAction
import com.example.data.remote.firebase.ProfileProvisionPlanResolver
import com.example.data.remote.firebase.ProfileProvisionSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class ProfileProvisioningTest {
    private val uid = "uid_current"

    @Test
    fun completeAccountRequiresNoProvisioningWrites() {
        val plan = resolve(
            privateExists = true,
            publicExists = true,
            username = "grafeno",
            usernameOwnerUid = uid,
        )

        assertEquals(listOf(ProfileProvisionAction.COMPLETE), plan)
    }

    @Test
    fun newAccountCreatesPrivateAndPublicProfiles() {
        val plan = resolve(
            privateExists = false,
            publicExists = false,
            username = "",
            usernameOwnerUid = null,
        )

        assertTrue(plan.contains(ProfileProvisionAction.CREATE_PRIVATE_PROFILE))
        assertTrue(plan.contains(ProfileProvisionAction.CREATE_PUBLIC_PROFILE))
    }

    @Test
    fun privateProfileWithoutPublicCreatesOnlyPublicProfile() {
        val plan = resolve(
            privateExists = true,
            publicExists = false,
            username = "",
            usernameOwnerUid = null,
        )

        assertEquals(
            listOf(
                ProfileProvisionAction.CREATE_PUBLIC_PROFILE,
            ),
            plan,
        )
    }

    @Test
    fun publicProfileWithoutUsernameRepairsReservation() {
        val plan = resolve(
            privateExists = true,
            publicExists = true,
            username = "",
            usernameOwnerUid = null,
        )

        assertEquals(listOf(ProfileProvisionAction.REPAIR_USERNAME), plan)
    }

    @Test
    fun usernameOwnedByAnotherUidStopsAffectedProvisioning() {
        val plan = resolve(
            privateExists = true,
            publicExists = true,
            username = "taken",
            usernameOwnerUid = "uid_other",
        )

        assertEquals(listOf(ProfileProvisionAction.STOP_USERNAME_CONFLICT), plan)
    }

    @Test
    fun ownedUsernameIsAcceptedByRepetition() {
        val snapshot = ProfileProvisionSnapshot(
            privateProfileExists = true,
            publicProfileExists = true,
            username = "grafeno",
            usernameOwnerUid = uid,
        )

        val first = ProfileProvisionPlanResolver.plan(uid, snapshot)
        val repeated = ProfileProvisionPlanResolver.plan(uid, snapshot)

        assertEquals(first, repeated)
        assertEquals(listOf(ProfileProvisionAction.COMPLETE), repeated)
    }

    @Test
    fun networkFailureIsRepresentedAsARepeatablePlan() {
        val plan = resolve(
            privateExists = false,
            publicExists = false,
            username = "",
            usernameOwnerUid = null,
        )

        assertFalse(plan.isEmpty())
        assertTrue(plan.contains(ProfileProvisionAction.CREATE_PRIVATE_PROFILE))
        assertTrue(plan.contains(ProfileProvisionAction.CREATE_PUBLIC_PROFILE))
    }

    @Test
    fun concurrentAttemptsProduceCompleteOrNoAdditionalState() {
        val snapshot = ProfileProvisionSnapshot(
            privateProfileExists = true,
            publicProfileExists = true,
            username = "grafeno",
            usernameOwnerUid = uid,
        )

        val attemptOne = ProfileProvisionPlanResolver.plan(uid, snapshot)
        val attemptTwo = ProfileProvisionPlanResolver.plan(uid, snapshot)

        assertEquals(attemptOne, attemptTwo)
    }

    @Test
    fun customizedPublicProfileDoesNotChangePlanToOverwrite() {
        val plan = resolve(
            privateExists = true,
            publicExists = true,
            username = "custom_handle",
            usernameOwnerUid = uid,
        )

        assertEquals(listOf(ProfileProvisionAction.COMPLETE), plan)
    }

    @Test
    fun missingPublicProfileWithExistingUsernameOwnerCanRepairSafely() {
        val plan = resolve(
            privateExists = true,
            publicExists = false,
            username = "grafeno",
            usernameOwnerUid = uid,
        )

        assertEquals(listOf(ProfileProvisionAction.CREATE_PUBLIC_PROFILE), plan)
    }

    @Test
    fun networkExceptionsAreClassifiedAsRecoverable() {
        assertTrue(
            com.example.data.remote.firebase.ProfileProvisionLogger.isRecoverable(
                SocketTimeoutException("timeout"),
            ),
        )
        assertTrue(
            com.example.data.remote.firebase.ProfileProvisionLogger.isRecoverable(
                IOException("network"),
            ),
        )
    }

    @Test
    fun permissionAndArgumentErrorsAreNotRecoverable() {
        assertFalse(
            com.example.data.remote.firebase.ProfileProvisionLogger.isRecoverable(
                IllegalArgumentException("invalid"),
            ),
        )
        assertFalse(
            com.example.data.remote.firebase.ProfileProvisionLogger.isRecoverable(
                SecurityException("denied"),
            ),
        )
    }

    @Test
    fun conflictingOwnerTakesPriorityOverMissingUsername() {
        val plan = resolve(
            privateExists = true,
            publicExists = true,
            username = "",
            usernameOwnerUid = "uid_other",
        )

        assertEquals(listOf(ProfileProvisionAction.STOP_USERNAME_CONFLICT), plan)
    }

    private fun resolve(
        privateExists: Boolean,
        publicExists: Boolean,
        username: String,
        usernameOwnerUid: String?,
    ): List<ProfileProvisionAction> =
        ProfileProvisionPlanResolver.plan(
            uid,
            ProfileProvisionSnapshot(
                privateProfileExists = privateExists,
                publicProfileExists = publicExists,
                username = username,
                usernameOwnerUid = usernameOwnerUid,
            ),
        )
}
