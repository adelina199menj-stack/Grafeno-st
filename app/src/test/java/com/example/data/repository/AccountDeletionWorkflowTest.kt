package com.example.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class AccountDeletionWorkflowTest {
    @Test
    fun `auth deletion is last and only follows every required cleanup step`() = runTest {
        val events = mutableListOf<String>()
        val workflow = makeWorkflow(events)

        workflow.execute("user-1")

        assertEquals(
            listOf(
                "verify", "reauthenticate", "verify", "pending", "cloud", "verify",
                "local", "credentials", "verify", "auth", "clear-pending",
            ),
            events,
        )
    }

    @Test
    fun `cloud failure is surfaced and prevents local cleanup and auth deletion`() = runTest {
        val events = mutableListOf<String>()
        val expected = IllegalStateException("offline")
        val workflow = makeWorkflow(events, cloudFailure = expected)

        val actual = failureOf(IllegalStateException::class.java) { workflow.execute("user-1") }

        assertEquals(expected.message, actual.message)
        assertEquals(listOf("verify", "reauthenticate", "verify", "pending", "cloud"), events)
    }

    @Test
    fun `local cleanup failure prevents auth deletion`() = runTest {
        val events = mutableListOf<String>()
        val expected = IllegalStateException("local cleanup failed")
        val workflow = makeWorkflow(events, localFailure = expected)

        val actual = failureOf(IllegalStateException::class.java) { workflow.execute("user-1") }

        assertEquals(expected.message, actual.message)
        assertEquals(
            listOf("verify", "reauthenticate", "verify", "pending", "cloud", "verify", "local"),
            events,
        )
    }

    @Test
    fun `cancellation before auth leaves auth account untouched and permits retry`() = runTest {
        val events = mutableListOf<String>()
        val workflow = makeWorkflow(events, cloudFailure = CancellationException("interrupted"))

        failureOf(CancellationException::class.java) { workflow.execute("user-1") }
        assertEquals(listOf("verify", "reauthenticate", "verify", "pending", "cloud"), events)

        val retryEvents = mutableListOf<String>()
        makeWorkflow(retryEvents).execute("user-1")
        assertEquals("auth", retryEvents[retryEvents.lastIndex - 1])
        assertEquals("clear-pending", retryEvents.last())
    }

    @Test
    fun `identity mismatch prevents destructive cleanup`() = runTest {
        val events = mutableListOf<String>()
        val workflow = AccountDeletionWorkflow(
            verifyIdentity = { throw IllegalStateException("session expired") },
            reauthenticate = { events += "reauthenticate" },
            markDeletionPending = { events += "pending" },
            deleteCloudData = { events += "cloud" },
            wipeLocalData = { events += "local" },
            clearCredentialState = { events += "credentials" },
            deleteAuthAccount = { events += "auth" },
            clearDeletionPending = { events += "clear-pending" },
        )

        failureOf(IllegalStateException::class.java) { workflow.execute("user-1") }
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `auth deletion failure is surfaced after required cleanups`() = runTest {
        val events = mutableListOf<String>()
        val expected = IllegalStateException("recent login required")
        val workflow = makeWorkflow(events, authFailure = expected)

        val actual = failureOf(IllegalStateException::class.java) {
            workflow.execute("user-1")
        }

        assertEquals(expected.message, actual.message)
        assertEquals(
            listOf(
                "verify", "reauthenticate", "verify", "pending", "cloud", "verify",
                "local", "credentials", "verify", "auth",
            ),
            events,
        )
    }

    private fun makeWorkflow(
        events: MutableList<String>,
        cloudFailure: Throwable? = null,
        localFailure: Throwable? = null,
        authFailure: Throwable? = null,
    ) = AccountDeletionWorkflow(
        verifyIdentity = { events += "verify" },
        reauthenticate = { events += "reauthenticate" },
        markDeletionPending = { events += "pending" },
        deleteCloudData = {
            events += "cloud"
            cloudFailure?.let { throw it }
        },
        wipeLocalData = {
            events += "local"
            localFailure?.let { throw it }
        },
        clearCredentialState = { events += "credentials" },
        deleteAuthAccount = {
            events += "auth"
            authFailure?.let { throw it }
        },
        clearDeletionPending = { events += "clear-pending" },
    )

    private suspend fun failureOf(
        expectedType: Class<out Throwable>,
        operation: suspend () -> Unit,
    ): Throwable {
        try {
            operation()
            fail("Expected ${expectedType.simpleName}.")
            throw AssertionError("Expected ${expectedType.simpleName}.")
        } catch (error: Throwable) {
            if (!expectedType.isInstance(error)) {
                throw AssertionError("Expected ${expectedType.simpleName}, got ${error::class.java.simpleName}.", error)
            }
            return error
        }
    }
}
