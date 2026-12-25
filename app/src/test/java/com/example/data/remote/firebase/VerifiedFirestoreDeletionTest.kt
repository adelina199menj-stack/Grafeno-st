package com.example.data.remote.firebase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class VerifiedFirestoreDeletionTest {
    @Test
    fun `deletes all pages and verifies empty collection`() = runTest {
        val remaining = (1..905).toMutableList()
        var batches = 0

        val deleted = deleteQueryWithVerification(
            path = "users/u/saved_anime",
            loadPage = { remaining.take(400) },
            deleteBatch = { batch ->
                batches++
                remaining.removeAll(batch.toSet())
            },
            hasRemaining = { remaining.isNotEmpty() },
        )

        assertEquals(905, deleted)
        assertEquals(3, batches)
        assertEquals(emptyList<Int>(), remaining)
    }

    @Test
    fun `a failed write is never reported as success and retry is idempotent`() = runTest {
        val remaining = mutableListOf(1, 2, 3)
        var failNextWrite = true
        val deletePage: suspend (List<Int>) -> Unit = { batch ->
            if (failNextWrite) {
                failNextWrite = false
                throw IllegalStateException("network lost")
            }
            remaining.removeAll(batch.toSet())
        }

        val failure = failureOf(IllegalStateException::class.java) {
            deleteQueryWithVerification(
                path = "users/u/watch_history",
                loadPage = { remaining.take(400) },
                deleteBatch = deletePage,
                hasRemaining = { remaining.isNotEmpty() },
            )
        }
        assertEquals("network lost", failure.message)
        assertEquals(listOf(1, 2, 3), remaining)

        val retried = deleteQueryWithVerification(
            path = "users/u/watch_history",
            loadPage = { remaining.take(400) },
            deleteBatch = deletePage,
            hasRemaining = { remaining.isNotEmpty() },
        )
        assertEquals(3, retried)
        assertEquals(emptyList<Int>(), remaining)
    }

    @Test
    fun `failed post-delete verification is an error`() = runTest {
        failureOf(IllegalStateException::class.java) {
            deleteQueryWithVerification(
                path = "users/u/playback_sessions",
                loadPage = { emptyList<Int>() },
                deleteBatch = {},
                hasRemaining = { true },
            )
        }
    }

    @Test
    fun `deletion work is bounded and remaining documents require retry`() = runTest {
        val remaining = (1..3).toMutableList()

        failureOf(IllegalStateException::class.java) {
            deleteQueryWithVerification(
                path = "users/u/saved_anime",
                loadPage = { remaining.take(1) },
                deleteBatch = { remaining.removeAll(it.toSet()) },
                hasRemaining = { remaining.isNotEmpty() },
                maxPasses = 2,
            )
        }
        assertEquals(listOf(3), remaining)
    }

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
