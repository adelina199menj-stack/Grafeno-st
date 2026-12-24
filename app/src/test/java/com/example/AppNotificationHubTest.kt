package com.example

import com.example.ui.components.AppNotificationHub
import com.example.ui.components.NotificationPauseReason
import com.example.ui.components.NotificationSeverity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppNotificationHubTest {

    @Test
    fun `error interrupts lower severity and restores remaining time`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Info inicial", severity = NotificationSeverity.INFO, durationMs = 3_000L)
        advanceTimeBy(1_200L)
        runCurrent()

        hub.post("Fallo crítico", severity = NotificationSeverity.ERROR, durationMs = 5_000L)
        val activeError = hub.currentNotification.value
        assertNotNull(activeError)
        assertEquals(NotificationSeverity.ERROR, activeError?.severity)
        assertEquals(1, hub.queuedCount.value)

        hub.dismissCurrent(activeError?.id)
        val resumed = hub.currentNotification.value
        assertNotNull(resumed)
        assertEquals("Info inicial", resumed?.message)
        assertEquals(1_800L, resumed?.remainingMs)
    }

    @Test
    fun `queue serves by explicit priority ERROR over WARNING over SUCCESS over INFO`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Activa", severity = NotificationSeverity.ERROR)
        advanceTimeBy(1L)
        hub.post("Info", severity = NotificationSeverity.INFO)
        advanceTimeBy(1L)
        hub.post("Success", severity = NotificationSeverity.SUCCESS)
        advanceTimeBy(1L)
        hub.post("Warning", severity = NotificationSeverity.WARNING)
        advanceTimeBy(1L)
        hub.post("Error 2", severity = NotificationSeverity.ERROR)

        hub.dismissCurrent()
        assertEquals("Error 2", hub.currentNotification.value?.message)
        hub.dismissCurrent()
        assertEquals("Warning", hub.currentNotification.value?.message)
        hub.dismissCurrent()
        assertEquals("Success", hub.currentNotification.value?.message)
        hub.dismissCurrent()
        assertEquals("Info", hub.currentNotification.value?.message)
        hub.dismissCurrent()
        assertNull(hub.currentNotification.value)
    }

    @Test
    fun `queue caps at 4 and drops lowest priority then oldest`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Activa", severity = NotificationSeverity.ERROR)
        advanceTimeBy(1L)
        hub.post("Info antigua", severity = NotificationSeverity.INFO)
        advanceTimeBy(1L)
        hub.post("Success 1", severity = NotificationSeverity.SUCCESS)
        advanceTimeBy(1L)
        hub.post("Warning 1", severity = NotificationSeverity.WARNING)
        advanceTimeBy(1L)
        hub.post("Info nueva", severity = NotificationSeverity.INFO)
        advanceTimeBy(1L)

        assertEquals(4, hub.queuedCount.value)
        hub.post("Success 2", severity = NotificationSeverity.SUCCESS)

        assertEquals(4, hub.queuedCount.value)
        assertEquals(
            setOf("Success 1", "Warning 1", "Info nueva", "Success 2"),
            hub.pendingSnapshot().map { it.message }.toSet(),
        )
    }

    @Test
    fun `lower priority item does not evict higher priority full queue`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Activa", severity = NotificationSeverity.ERROR)
        advanceTimeBy(1L)
        hub.post("W1", severity = NotificationSeverity.WARNING)
        advanceTimeBy(1L)
        hub.post("W2", severity = NotificationSeverity.WARNING)
        advanceTimeBy(1L)
        hub.post("W3", severity = NotificationSeverity.WARNING)
        advanceTimeBy(1L)
        hub.post("W4", severity = NotificationSeverity.WARNING)
        advanceTimeBy(1L)

        hub.post("Info baja", severity = NotificationSeverity.INFO)
        assertEquals(4, hub.queuedCount.value)
        assertEquals(
            setOf("W1", "W2", "W3", "W4"),
            hub.pendingSnapshot().map { it.message }.toSet(),
        )
    }

    @Test
    fun `repeated dedupKey keeps id increments repeatCount and resets clock`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Guardado", severity = NotificationSeverity.SUCCESS, durationMs = 3_000L, dedupKey = "save")
        val initialId = hub.currentNotification.value?.id
        assertNotNull(initialId)

        advanceTimeBy(2_000L)
        runCurrent()
        assertTrue(hub.progress.value < 0.5f)

        hub.post("Guardado", severity = NotificationSeverity.SUCCESS, durationMs = 3_000L, dedupKey = "save")
        assertEquals(initialId, hub.currentNotification.value?.id)
        assertEquals(2, hub.currentNotification.value?.repeatCount)
        assertEquals(1f, hub.progress.value, 0.001f)

        advanceTimeBy(2_000L)
        runCurrent()
        assertNotNull(hub.currentNotification.value)

        hub.post("Guardado", severity = NotificationSeverity.SUCCESS, durationMs = 3_000L, dedupKey = "save")
        assertEquals(initialId, hub.currentNotification.value?.id)
        assertEquals(3, hub.currentNotification.value?.repeatCount)

        advanceTimeBy(3_000L)
        runCurrent()
        assertNull(hub.currentNotification.value)
    }

    @Test
    fun `pause freezes single clock until all pause reasons clear`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Aviso", severity = NotificationSeverity.INFO, durationMs = 2_000L)
        advanceTimeBy(500L)
        runCurrent()
        val progressAtPause = hub.progress.value

        hub.setPaused(NotificationPauseReason.PRESS, true)
        hub.setPaused(NotificationPauseReason.EXPANDED, true)
        advanceTimeBy(10_000L)
        runCurrent()
        assertNotNull(hub.currentNotification.value)
        assertEquals(progressAtPause, hub.progress.value, 0.01f)

        hub.setPaused(NotificationPauseReason.PRESS, false)
        advanceTimeBy(5_000L)
        runCurrent()
        assertNotNull(hub.currentNotification.value)

        hub.setPaused(NotificationPauseReason.EXPANDED, false)
        advanceTimeBy(1_400L)
        runCurrent()
        assertNotNull(hub.currentNotification.value)

        advanceTimeBy(100L)
        runCurrent()
        assertNull(hub.currentNotification.value)
    }

    @Test
    fun `background pause stops auto dismissal`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Sync", severity = NotificationSeverity.INFO, durationMs = 2_000L)
        hub.setPaused(NotificationPauseReason.BACKGROUND, true)
        advanceTimeBy(6_000L)
        runCurrent()
        assertNotNull(hub.currentNotification.value)

        hub.setPaused(NotificationPauseReason.BACKGROUND, false)
        advanceTimeBy(2_000L)
        runCurrent()
        assertNull(hub.currentNotification.value)
    }

    @Test
    fun `error with action never auto expires and replacement by same key resumes timer`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post(
            message = "Sin conexión",
            severity = NotificationSeverity.ERROR,
            dedupKey = "net_state",
            actionLabel = "Reintentar",
            onAction = {},
        )
        val persistentId = hub.currentNotification.value?.id
        assertTrue(hub.currentNotification.value?.isPersistent == true)

        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(persistentId, hub.currentNotification.value?.id)

        hub.post(
            message = "Conectado",
            severity = NotificationSeverity.SUCCESS,
            durationMs = 2_000L,
            dedupKey = "net_state",
        )
        assertEquals(persistentId, hub.currentNotification.value?.id)
        assertEquals("Conectado", hub.currentNotification.value?.message)
        assertEquals(1, hub.currentNotification.value?.repeatCount)
        assertTrue(hub.currentNotification.value?.isPersistent == false)

        advanceTimeBy(2_000L)
        runCurrent()
        assertNull(hub.currentNotification.value)
    }

    @Test
    fun `dismissByKey removes matching active and queued notifications`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Offline", severity = NotificationSeverity.ERROR, dedupKey = "net", actionLabel = "Reintentar", onAction = {})
        advanceTimeBy(1L)
        hub.post("Queued stale", severity = NotificationSeverity.WARNING, dedupKey = "stale")
        advanceTimeBy(1L)
        hub.post("Keep me", severity = NotificationSeverity.SUCCESS, dedupKey = "keep")

        hub.dismissByKey("stale")
        assertEquals(1, hub.queuedCount.value)
        assertEquals("keep", hub.pendingSnapshot().single().dedupKey)

        hub.dismissByKey("net")
        assertEquals("keep", hub.currentNotification.value?.dedupKey)
        assertEquals(0, hub.queuedCount.value)
    }

    @Test
    fun `queue expiration uses createdAtMs per severity`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post(
            message = "Error fijo",
            severity = NotificationSeverity.ERROR,
            dedupKey = "blocker",
            actionLabel = "Reintentar",
            onAction = {},
        )
        hub.post("Success", severity = NotificationSeverity.SUCCESS, dedupKey = "s1")
        hub.post("Info", severity = NotificationSeverity.INFO, dedupKey = "i1")
        hub.post("Warning", severity = NotificationSeverity.WARNING, dedupKey = "w1")
        hub.post("Error en cola", severity = NotificationSeverity.ERROR, dedupKey = "e1")

        advanceTimeBy(9_999L)
        assertEquals(4, hub.pendingSnapshot().size)

        advanceTimeBy(1L) // 10_000ms: SUCCESS & INFO expire
        assertEquals(setOf("w1", "e1"), hub.pendingSnapshot().map { it.dedupKey }.toSet())

        advanceTimeBy(9_999L) // 19_999ms
        assertEquals(setOf("w1", "e1"), hub.pendingSnapshot().map { it.dedupKey }.toSet())

        advanceTimeBy(1L) // 20_000ms: WARNING expires, ERROR stays
        assertEquals(setOf("e1"), hub.pendingSnapshot().map { it.dedupKey }.toSet())

        advanceTimeBy(120_000L) // ERROR never expires in queue
        assertEquals(setOf("e1"), hub.pendingSnapshot().map { it.dedupKey }.toSet())
    }

    @Test
    fun `fullscreen drops SUCCESS and INFO but keeps WARNING and ERROR`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Guardado", severity = NotificationSeverity.SUCCESS, dedupKey = "s1")
        hub.post("Info cola", severity = NotificationSeverity.INFO, dedupKey = "i1")
        hub.post("Advertencia cola", severity = NotificationSeverity.WARNING, dedupKey = "w1")

        hub.setPlaybackUiMode(isFullscreen = true, isInPipMode = false)
        assertEquals("w1", hub.currentNotification.value?.dedupKey)
        assertEquals(0, hub.queuedCount.value)

        // New SUCCESS/INFO are rejected in fullscreen
        hub.post("Pts", severity = NotificationSeverity.SUCCESS, dedupKey = "pts")
        hub.post("Nota", severity = NotificationSeverity.INFO, dedupKey = "note")
        assertEquals("w1", hub.currentNotification.value?.dedupKey)
        assertEquals(0, hub.queuedCount.value)

        // ERROR is still accepted in fullscreen
        hub.post("Fallo red", severity = NotificationSeverity.ERROR, dedupKey = "err")
        assertEquals("err", hub.currentNotification.value?.dedupKey)
    }

    @Test
    fun `pip mode exposes hidden flag and pauses timer`() = runTest {
        val hub = AppNotificationHub(
            scope = backgroundScope,
            timeSource = { testScheduler.currentTime },
        )

        hub.post("Aviso", severity = NotificationSeverity.WARNING, durationMs = 3_000L)
        advanceTimeBy(500L)
        runCurrent()

        hub.setPlaybackUiMode(isFullscreen = false, isInPipMode = true)
        assertTrue(hub.isInPipMode.value)
        assertTrue(hub.isPaused.value)

        advanceTimeBy(10_000L)
        runCurrent()
        assertNotNull(hub.currentNotification.value)

        hub.setPlaybackUiMode(isFullscreen = false, isInPipMode = false)
        assertTrue(!hub.isInPipMode.value)
        advanceTimeBy(2_500L)
        runCurrent()
        assertNull(hub.currentNotification.value)
    }
}
