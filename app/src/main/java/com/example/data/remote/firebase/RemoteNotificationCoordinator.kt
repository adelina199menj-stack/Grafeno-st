package com.example.data.remote.firebase

import com.example.BuildConfig
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.NotificationCtaType
import com.example.domain.model.RemoteNotificationCampaign
import com.example.domain.model.RemoteNotificationSeverity
import com.example.ui.components.AppNotificationHub
import com.example.ui.components.NotificationSeverity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates real-time delivery of admin-dispatched broadcast and direct in-app notifications.
 *
 * Guarantees:
 * - Deduplicates per user scope using DataStore before launching a burst so restarts never replay.
 * - Cancels active bursts immediately if Firestore marks a campaign stopped, inactive, or deleted.
 * - Respects audience targeting, schedule window, and update version gating.
 */
class RemoteNotificationCoordinator(
    private val notificationsRepo: AdminNotificationsRepository,
    private val preferences: UserPreferencesRepository,
    private val notificationHub: AppNotificationHub,
    private val timeSource: () -> Long = System::currentTimeMillis,
) {
    private val activeBurstJobs = ConcurrentHashMap<String, Job>()

    fun observeAndDispatch(
        scope: CoroutineScope,
        currentUserId: String,
        installedVersionName: String = BuildConfig.VERSION_NAME,
        installedVersionCode: Int = BuildConfig.VERSION_CODE,
        onActionTrigger: (NotificationCtaType, String) -> Unit,
    ): Job {
        val cleanUid = currentUserId.trim().ifBlank { "guest" }
        val localSeen = mutableSetOf<String>()
        val isInitialSnapshot = booleanArrayOf(true)

        return scope.launch {
            try {
                // Pre-load persisted seen IDs so previously displayed campaigns are never replayed.
                localSeen.addAll(preferences.getSeenNotificationIdsFor(cleanUid))

                combine(
                    notificationsRepo.observeBroadcastNotifications(),
                    notificationsRepo.observeDirectNotificationsForUser(cleanUid),
                ) { broadcasts, directs ->
                    (broadcasts + directs).distinctBy { it.notificationId }
                }
                    .distinctUntilChanged()
                    .collect { campaigns ->
                        val nowMs = timeSource()
                        val currentById = campaigns.associateBy { it.notificationId }

                        // Cancel any running burst whose campaign disappeared, stopped, or became inactive.
                        val iterator = activeBurstJobs.entries.iterator()
                        while (iterator.hasNext()) {
                            val (id, job) = iterator.next()
                            val latest = currentById[id]
                            if (latest == null || !latest.isDeliverableTo(
                                    nowMs = nowMs,
                                    currentUserId = cleanUid,
                                    installedVersionName = installedVersionName,
                                    installedVersionCode = installedVersionCode,
                                )
                            ) {
                                job.cancel()
                                iterator.remove()
                            }
                        }

                        // On the very first snapshot, also mark expired/stopped IDs clean; only deliver active unseen ones.
                        val deliverable = campaigns
                            .filter { it.notificationId.isNotBlank() }
                            .filter { it.notificationId !in localSeen }
                            .filter {
                                it.isDeliverableTo(
                                    nowMs = nowMs,
                                    currentUserId = cleanUid,
                                    installedVersionName = installedVersionName,
                                    installedVersionCode = installedVersionCode,
                                )
                            }
                            .sortedBy { it.createdAtMs }

                        // Guard against spamming old broadcasts to brand-new installs while still showing live/recent ones.
                        val maxCount = if (isInitialSnapshot[0]) 1 else deliverable.size
                        isInitialSnapshot[0] = false

                        deliverable.takeLast(maxCount).forEach { campaign ->
                            val id = campaign.notificationId
                            if (activeBurstJobs.containsKey(id)) return@forEach
                            localSeen.add(id)
                            preferences.markNotificationIdSeenFor(cleanUid, id)

                            val burstJob = launch {
                                dispatchBurst(
                                    campaign = campaign,
                                    onActionTrigger = onActionTrigger,
                                )
                            }
                            activeBurstJobs[id] = burstJob
                            burstJob.invokeOnCompletion { activeBurstJobs.remove(id, burstJob) }
                        }
                    }
            } catch (e: CancellationException) {
                activeBurstJobs.values.forEach { it.cancel() }
                activeBurstJobs.clear()
                throw e
            }
        }
    }

    private suspend fun dispatchBurst(
        campaign: RemoteNotificationCampaign,
        onActionTrigger: (NotificationCtaType, String) -> Unit,
    ) {
        val repeats = campaign.repeatCount.coerceIn(1, RemoteNotificationCampaign.MAX_REPEAT_COUNT)
        val intervalMs = campaign.repeatIntervalMs.coerceIn(
            RemoteNotificationCampaign.MIN_REPEAT_INTERVAL_MS,
            RemoteNotificationCampaign.MAX_REPEAT_INTERVAL_MS,
        )
        val mappedSeverity = when (campaign.severity) {
            RemoteNotificationSeverity.INFO, RemoteNotificationSeverity.UPDATE -> NotificationSeverity.INFO
            RemoteNotificationSeverity.SUCCESS -> NotificationSeverity.SUCCESS
            RemoteNotificationSeverity.WARNING -> NotificationSeverity.WARNING
            RemoteNotificationSeverity.ERROR -> NotificationSeverity.ERROR
        }
        val cleanActionLabel = if (campaign.ctaType != NotificationCtaType.NONE) {
            campaign.ctaLabel.trim().ifBlank { campaign.ctaType.label }
        } else {
            null
        }
        val resolvedTitle = campaign.title.trim().ifBlank {
            if (campaign.severity == RemoteNotificationSeverity.UPDATE) {
                if (campaign.targetVersionName.isNotBlank()) {
                    "Actualización v${campaign.targetVersionName.removePrefix("v")}"
                } else {
                    "Actualización disponible"
                }
            } else {
                ""
            }
        }.ifBlank { null }

        for (index in 1..repeats) {
            if (!campaign.allowInFullscreenPlayer) {
                while (com.example.core.runtime.RuntimeExecutionCoordinator.isPlayerPriorityActive.value) {
                    delay(1_500L)
                }
            }
            val stepSuffix = if (repeats > 1) "_$index" else ""
            notificationHub.post(
                title = resolvedTitle,
                message = campaign.message,
                severity = mappedSeverity,
                durationMs = campaign.durationMs,
                dedupKey = "remote_${campaign.notificationId}$stepSuffix",
                actionLabel = cleanActionLabel,
                onAction = if (cleanActionLabel != null) {
                    { onActionTrigger(campaign.ctaType, campaign.ctaTarget) }
                } else {
                    null
                },
                styleOverride = campaign.stylePreset,
                allowInFullscreenPlayer = campaign.allowInFullscreenPlayer,
                persistentOverride = campaign.persistent,
                isUpdateNotice = campaign.severity == RemoteNotificationSeverity.UPDATE,
                updateDetails = campaign.updateDetails.takeIf { it.isNotBlank() },
            )
            if (index < repeats) {
                delay(intervalMs)
            }
        }
    }
}
