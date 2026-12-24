package com.example

import com.example.domain.model.AppVersionMatcher
import com.example.domain.model.EventDisplayLocation
import com.example.domain.model.EventTargetAudience
import com.example.domain.model.EventType
import com.example.domain.model.GlobalEventAnnouncement
import com.example.domain.model.NotificationAudience
import com.example.domain.model.RemoteNotificationCampaign
import com.example.domain.model.RemoteNotificationSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventsAndNotificationsDomainTest {

    @Test
    fun appVersionMatcher_comparesNumericSegmentsAndCodes() {
        assertTrue(AppVersionMatcher.compareVersionNames("19.2", "19.10") < 0)
        assertTrue(AppVersionMatcher.compareVersionNames("v2.0.1", "2.0.1") == 0)
        assertTrue(AppVersionMatcher.compareVersionNames("20.0", "19.9") > 0)

        assertTrue(
            AppVersionMatcher.isDeviceUpToDate(
                installedVersionName = "19.2",
                installedVersionCode = 183,
                targetVersionName = "19.3",
                targetVersionCode = 183,
            ),
        )
        assertFalse(
            AppVersionMatcher.isDeviceUpToDate(
                installedVersionName = "19.2",
                installedVersionCode = 183,
                targetVersionName = "19.3",
                targetVersionCode = 184,
            ),
        )
        assertTrue(
            AppVersionMatcher.isDeviceUpToDate(
                installedVersionName = "19.3",
                installedVersionCode = 0,
                targetVersionName = "19.2",
                targetVersionCode = 0,
            ),
        )
    }

    @Test
    fun globalEvent_filtersByLocationAudienceAndUpdateVersion() {
        val updateEvent = GlobalEventAnnouncement(
            eventId = "upd_1",
            eventType = EventType.UPDATE,
            title = "Nueva versión",
            message = "Mejoras",
            targetAudience = EventTargetAudience.ALL,
            displayLocations = setOf(EventDisplayLocation.HOME, EventDisplayLocation.PROFILE),
            targetVersionName = "19.3",
            targetVersionCode = 190,
            hideIfUpToDate = true,
            active = true,
        )

        assertTrue(
            updateEvent.isVisibleToUser(
                nowMs = 1_000L,
                isSignedIn = false,
                location = EventDisplayLocation.HOME,
                installedVersionName = "19.2",
                installedVersionCode = 183,
            ),
        )
        assertFalse(
            updateEvent.isVisibleToUser(
                nowMs = 1_000L,
                isSignedIn = true,
                location = EventDisplayLocation.SEARCH,
                installedVersionName = "19.2",
                installedVersionCode = 183,
            ),
        )
        assertFalse(
            updateEvent.isVisibleToUser(
                nowMs = 1_000L,
                isSignedIn = true,
                location = EventDisplayLocation.HOME,
                installedVersionName = "19.3",
                installedVersionCode = 190,
            ),
        )
        assertTrue(
            updateEvent.copy(hideIfUpToDate = false).isVisibleToUser(
                nowMs = 1_000L,
                isSignedIn = true,
                location = EventDisplayLocation.PROFILE,
                installedVersionName = "19.3",
                installedVersionCode = 190,
            ),
        )
    }

    @Test
    fun remoteNotificationCampaign_respectsAudienceStoppedAndVersion() {
        val direct = RemoteNotificationCampaign(
            notificationId = "n1",
            message = "Hola",
            audience = NotificationAudience.SPECIFIC_USER,
            targetUserId = "uid_a",
            active = true,
        )
        assertTrue(direct.isDeliverableTo(nowMs = 100L, currentUserId = "uid_a"))
        assertFalse(direct.isDeliverableTo(nowMs = 100L, currentUserId = "uid_b"))
        assertFalse(direct.isDeliverableTo(nowMs = 100L, currentUserId = "guest"))
        assertFalse(direct.copy(stopped = true).isDeliverableTo(nowMs = 100L, currentUserId = "uid_a"))

        val guestOnly = direct.copy(audience = NotificationAudience.GUESTS_ONLY, targetUserId = "")
        assertTrue(guestOnly.isDeliverableTo(nowMs = 100L, currentUserId = "guest"))
        assertFalse(guestOnly.isDeliverableTo(nowMs = 100L, currentUserId = "uid_a"))

        val updateNotice = direct.copy(
            audience = NotificationAudience.ALL,
            targetUserId = "",
            severity = RemoteNotificationSeverity.UPDATE,
            targetVersionName = "19.3",
            targetVersionCode = 190,
            hideIfUpToDate = true,
        )
        assertTrue(
            updateNotice.isDeliverableTo(
                nowMs = 100L,
                currentUserId = "uid_a",
                installedVersionName = "19.2",
                installedVersionCode = 183,
            ),
        )
        assertFalse(
            updateNotice.isDeliverableTo(
                nowMs = 100L,
                currentUserId = "uid_a",
                installedVersionName = "19.3",
                installedVersionCode = 190,
            ),
        )
        assertEquals(EventTargetAudience.ALL, EventTargetAudience.fromRaw("NEW_USERS"))
        assertEquals(EventTargetAudience.GUESTS_ONLY, EventTargetAudience.fromRaw("GUESTS_ONLY"))
    }
}
