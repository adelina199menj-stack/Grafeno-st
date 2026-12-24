package com.example.modo_dex

import com.example.modo_dex.ux.DpadSeekDebouncer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DpadSeekDebouncerTest {
    @Test
    fun `five rapid forward presses coalesce into a single seek after 300ms`() = runTest {
        val commits = mutableListOf<Long>()
        val debouncer = DpadSeekDebouncer(debounceMs = 300L) { commits += it }

        repeat(5) {
            val preview = debouncer.enqueue(10_000L, this)
            assertEquals((it + 1) * 10_000L, preview)
            advanceTimeBy(80L)
        }

        // Still waiting for final 300ms settle window
        assertEquals(0, commits.size)

        advanceTimeBy(299L)
        runCurrent()
        assertEquals(listOf(50_000L), commits)
        assertEquals(0L, debouncer.pendingSeekDeltaMs)
    }

    @Test
    fun `cancel drops pending seek without committing`() = runTest {
        val commits = mutableListOf<Long>()
        val debouncer = DpadSeekDebouncer(debounceMs = 300L) { commits += it }

        debouncer.enqueue(-10_000L, this)
        debouncer.cancel()
        advanceTimeBy(500L)
        runCurrent()

        assertTrueEmpty(commits)
    }

    private fun assertTrueEmpty(list: List<Long>) {
        assertEquals(0, list.size)
    }
}
