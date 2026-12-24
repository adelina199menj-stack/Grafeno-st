package com.example.ui.screens.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.concurrency.AppDispatchers
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.firebase.AdminControlRepository
import com.example.data.remote.firebase.AdminExtendedRepository
import com.example.data.remote.firebase.AdminNotificationsRepository
import com.example.data.remote.firebase.CommunityLoadState
import com.example.data.remote.firebase.CommunityProfileRepository
import com.example.data.remote.firebase.ModerationReportsRepository
import com.example.data.remote.firebase.economy.AdminEconomyOpsRepository
import com.example.data.remote.firebase.economy.EconomyEngagementRepository
import com.example.data.remote.firebase.economy.EconomyLedgerRepository
import com.example.data.remote.firebase.economy.EconomySocialRepository
import com.example.domain.model.economy.AuctionListing
import com.example.domain.model.economy.AuctionStatus
import com.example.domain.model.economy.CommunityClub
import com.example.domain.model.economy.CommunityPoll
import com.example.domain.model.economy.EconomyAdjustmentAction
import com.example.domain.model.economy.EconomyAdjustmentRecord
import com.example.domain.model.economy.EconomyInflationMetrics
import com.example.domain.model.economy.EconomyLeaderboardEntry
import com.example.domain.model.economy.EconomySeason
import com.example.domain.model.economy.ExclusiveEvent
import com.example.domain.model.economy.InflationAnalyzer
import com.example.domain.model.economy.MissionDefinition
import com.example.domain.model.economy.PointGiftRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.example.domain.model.AccountPointsBreakdown
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AdminAuditLogEntry
import com.example.domain.model.AdminBatchCatalogFactory
import com.example.domain.model.AdminRoleRecord
import com.example.domain.model.AdminRoleTemplate
import com.example.domain.model.AdminSecurityAlert
import com.example.domain.model.BanDurationOption
import com.example.domain.model.CodeRedemption
import com.example.domain.model.EconomyConfig
import com.example.domain.model.GlobalEventAnnouncement
import com.example.domain.model.ModerationNoteKind
import com.example.domain.model.ModerationReport
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.RedeemCode
import com.example.domain.model.ReportPriority
import com.example.domain.model.ReportStatus
import com.example.domain.model.SanctionLevel
import com.example.domain.model.StarterCosmeticsCatalog
import com.example.domain.model.StoreCatalogConfig
import com.example.domain.model.StoreCategory
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.StoreItemRarity
import com.example.domain.model.UserAdminGrant
import com.example.domain.model.UserBanRecord
import com.example.domain.model.UserWarningRecord
import com.example.domain.model.WarningSeverity
import com.example.domain.model.NotificationCtaType
import com.example.domain.model.RemoteNotificationCampaign
import com.example.domain.model.RemoteNotificationSeverity
import com.example.ui.components.AppNotificationHub
import com.example.ui.components.NotificationSeverity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AdminIdentitySyncStatus {
    data object Idle : AdminIdentitySyncStatus
    data object Saving : AdminIdentitySyncStatus
    data class Saved(val atMs: Long) : AdminIdentitySyncStatus
    data class Error(val message: String) : AdminIdentitySyncStatus
}

@OptIn(ExperimentalCoroutinesApi::class)
class AdminConsoleViewModel(
    private val communityRepo: CommunityProfileRepository,
    private val adminRepo: AdminControlRepository,
    private val adminExtRepo: AdminExtendedRepository,
    private val reportsRepo: ModerationReportsRepository,
    private val notificationHub: AppNotificationHub,
    private val currentUserId: String,
    private val preferences: UserPreferencesRepository? = null,
    private val adminEconomyOpsRepo: AdminEconomyOpsRepository? = null,
    private val economyEngagementRepo: EconomyEngagementRepository? = null,
    private val economySocialRepo: EconomySocialRepository? = null,
    private val economyLedgerRepo: EconomyLedgerRepository? = null,
    private val notificationsRepo: AdminNotificationsRepository? = null,
) : ViewModel() {

    val adminAccess: StateFlow<AdminAccessState> = adminRepo.observeOwnAdminAccessState(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdminAccessState())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _identitySyncStatus = MutableStateFlow<AdminIdentitySyncStatus>(AdminIdentitySyncStatus.Idle)
    val identitySyncStatus: StateFlow<AdminIdentitySyncStatus> = _identitySyncStatus.asStateFlow()

    val catalogConfig: StateFlow<StoreCatalogConfig> = adminRepo.observeStoreCatalogConfig()
        .map { (it as? CommunityLoadState.Success)?.data ?: StoreCatalogConfig() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StoreCatalogConfig())

    val economyConfig: StateFlow<EconomyConfig> = adminRepo.observeEconomyConfig()
        .map { (it as? CommunityLoadState.Success)?.data ?: EconomyConfig() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EconomyConfig())

    val economyAdjustments: StateFlow<List<EconomyAdjustmentRecord>> =
        (adminEconomyOpsRepo?.observeAdjustments() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val flaggedGifts: StateFlow<List<PointGiftRecord>> =
        (adminEconomyOpsRepo?.observeFlaggedGifts() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val economySeasons: StateFlow<List<EconomySeason>> =
        (economyEngagementRepo?.observeSeasons() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val economyMissions: StateFlow<List<MissionDefinition>> =
        (economyEngagementRepo?.observeMissions() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val economyPolls: StateFlow<List<CommunityPoll>> =
        (economyEngagementRepo?.observePolls() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val economyEvents: StateFlow<List<ExclusiveEvent>> =
        (economyEngagementRepo?.observeEvents() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val economyClubs: StateFlow<List<CommunityClub>> =
        (economySocialRepo?.observeClubs() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val economyAuctions: StateFlow<List<AuctionListing>> =
        (economySocialRepo?.observeAuctions() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val economyLeaderboardMap: StateFlow<Map<String, EconomyLeaderboardEntry>> =
        (economyLedgerRepo?.observeAllLeaderboardsMap(limit = 200L) ?: flowOf(emptyMap()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val economyInflationMetrics: StateFlow<EconomyInflationMetrics> = combine(
        economyLeaderboardMap,
        economyAdjustments,
        economyAuctions,
        economyMissions,
        economyPolls,
        economyEvents,
        economyClubs,
        economyConfig,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val leaders = values[0] as Map<String, EconomyLeaderboardEntry>
        @Suppress("UNCHECKED_CAST")
        val adjustments = values[1] as List<EconomyAdjustmentRecord>
        @Suppress("UNCHECKED_CAST")
        val auctions = values[2] as List<AuctionListing>
        @Suppress("UNCHECKED_CAST")
        val missions = values[3] as List<MissionDefinition>
        @Suppress("UNCHECKED_CAST")
        val polls = values[4] as List<CommunityPoll>
        @Suppress("UNCHECKED_CAST")
        val events = values[5] as List<ExclusiveEvent>
        @Suppress("UNCHECKED_CAST")
        val clubs = values[6] as List<CommunityClub>
        val cfg = values[7] as EconomyConfig

        InflationAnalyzer.analyze(
            leaderboards = leaders.values.toList(),
            adjustments = adjustments,
            activeAuctionsCount = auctions.count { it.status == AuctionStatus.ACTIVE },
            activeMissionsCount = missions.count { it.active },
            activePollsCount = polls.count { it.active },
            activeEventsCount = events.count { it.active },
            activeClubsCount = clubs.size,
            macroPolicy = cfg.toMacroPolicy(),
        )
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EconomyInflationMetrics())

    val adminCatalogItems: StateFlow<List<StoreCosmeticItem>> = combine(
        communityRepo.observeStoreCosmetics(limitCount = 150L),
        catalogConfig,
    ) { remoteState, cfg ->
        val deletedIds = cfg.deletedItemIds
        val remoteItems = (remoteState as? CommunityLoadState.Success)?.data.orEmpty()
            .filterNot { it.itemId in deletedIds }
        val remoteIds = remoteItems.map { it.itemId }.toSet()
        val starters = StarterCosmeticsCatalog.storeStarterItems
            .filterNot { it.itemId in remoteIds || it.itemId in deletedIds }
        (remoteItems + starters).filter { it.category != StoreCategory.EFFECT }
    }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val deletedStarterItems: StateFlow<List<StoreCosmeticItem>> = catalogConfig
        .map { cfg ->
            StarterCosmeticsCatalog.storeStarterItems
                .filter { it.itemId in cfg.deletedItemIds && it.category != StoreCategory.EFFECT }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allEvents: StateFlow<List<GlobalEventAnnouncement>> = adminRepo.observeGlobalEvents(limitCount = 60L)
        .map { state ->
            (state as? CommunityLoadState.Success)?.data.orEmpty()
                .sortedWith(
                    compareByDescending<GlobalEventAnnouncement> { it.pinned }
                        .thenByDescending { it.active }
                        .thenByDescending { it.updatedAtMs },
                )
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val communityUsers: StateFlow<List<PublicUserProfile>> = communityRepo.observePublicProfiles()
        .map { (it as? CommunityLoadState.Success)?.data.orEmpty() }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allGrants: StateFlow<Map<String, UserAdminGrant>> = adminAccess
        .flatMapLatest { access ->
            if (access.canGrantRewards || access.canModerateUsers) {
                adminRepo.observeAllAdminGrants(limitCount = 150L)
                    .map { state ->
                        (state as? CommunityLoadState.Success)?.data.orEmpty().associateBy { it.userId }
                    }
            } else {
                flowOf(emptyMap())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val allBans: StateFlow<Map<String, UserBanRecord>> = adminAccess
        .flatMapLatest { access ->
            if (access.canModerateUsers || access.canManageReports) {
                adminRepo.observeAllBanRecords(limitCount = 150L)
                    .map { state ->
                        (state as? CommunityLoadState.Success)?.data.orEmpty().associateBy { it.userId }
                    }
            } else {
                flowOf(emptyMap())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val allAdminRoles: StateFlow<List<AdminRoleRecord>> = adminAccess
        .flatMapLatest { access ->
            if (access.canManageRoles) {
                adminRepo.observeAllAdminRoles(limitCount = 100L)
                    .map { (it as? CommunityLoadState.Success)?.data.orEmpty() }
            } else {
                flowOf(emptyList())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val roleTemplates: StateFlow<List<AdminRoleTemplate>> = adminAccess
        .flatMapLatest { access ->
            if (access.canManageRoles) {
                adminExtRepo.observeRoleTemplates()
            } else {
                flowOf(emptyList())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val auditLogs: StateFlow<List<AdminAuditLogEntry>> = adminAccess
        .flatMapLatest { access ->
            if (access.canViewAuditLogs) {
                adminRepo.observeAuditLogs(limitCount = 120L)
                    .map { (it as? CommunityLoadState.Success)?.data.orEmpty() }
            } else {
                flowOf(emptyList())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val securityAlerts: StateFlow<List<AdminSecurityAlert>> = adminAccess
        .flatMapLatest { access ->
            if (access.canViewAuditLogs) {
                adminExtRepo.observeSecurityAlerts()
            } else {
                flowOf(emptyList())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val moderationReports: StateFlow<List<ModerationReport>> = adminAccess
        .flatMapLatest { access ->
            if (access.canManageReports) {
                reportsRepo.observeUnifiedReports()
            } else {
                flowOf(emptyList())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val userWarnings: StateFlow<List<UserWarningRecord>> = adminAccess
        .flatMapLatest { access ->
            if (access.canModerateUsers) {
                adminExtRepo.observeAllUserWarnings()
            } else {
                flowOf(emptyList())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val redeemCodes: StateFlow<List<RedeemCode>> = adminAccess
        .flatMapLatest { access ->
            if (access.canGrantRewards) {
                adminExtRepo.observeRedeemCodes()
            } else {
                flowOf(emptyList())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentRedemptions: StateFlow<List<CodeRedemption>> = adminAccess
        .flatMapLatest { access ->
            if (access.canGrantRewards) {
                adminExtRepo.observeRecentRedemptions()
            } else {
                flowOf(emptyList())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedUserBreakdown = MutableStateFlow<Map<String, AccountPointsBreakdown>>(emptyMap())
    val selectedUserBreakdowns: StateFlow<Map<String, AccountPointsBreakdown>> = _selectedUserBreakdown.asStateFlow()

    val openReportsCount: StateFlow<Int> = moderationReports
        .map { list -> list.count { it.status == ReportStatus.OPEN || it.status == ReportStatus.IN_REVIEW } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val unackedAlertsCount: StateFlow<Int> = securityAlerts
        .map { list -> list.count { !it.acknowledged } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val notificationLogs: StateFlow<List<RemoteNotificationCampaign>> = adminAccess
        .flatMapLatest { access ->
            if (access.canManageEvents && notificationsRepo != null) {
                notificationsRepo.observeAdminNotificationLog(limitCount = 50L)
            } else {
                flowOf(emptyList())
            }
        }
        .flowOn(AppDispatchers.compute)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _lastNotificationSentAtMs = MutableStateFlow(0L)
    val lastNotificationSentAtMs: StateFlow<Long> = _lastNotificationSentAtMs.asStateFlow()

    private fun postNotice(
        message: String,
        severity: NotificationSeverity = NotificationSeverity.INFO,
        dedupKey: String? = null,
    ) {
        viewModelScope.launch {
            notificationHub.post(
                message = message,
                severity = severity,
                dedupKey = dedupKey,
            )
        }
    }

    private fun requireCap(
        check: (AdminAccessState) -> Boolean,
        deniedMsg: String = "No tienes permiso para realizar esta acción.",
    ): Boolean {
        val allowed = check(adminAccess.value)
        if (!allowed) {
            postNotice(deniedMsg, NotificationSeverity.WARNING, "admin_denied")
        }
        return allowed
    }

    // --- Store Catalog CRUD + Batch Publishing + Starter Restoration ---

    fun saveStoreItem(item: StoreCosmeticItem, onSuccess: () -> Unit = {}) {
        if (!requireCap({ it.canManageCatalog }, "Sin permisos para editar el catálogo.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = communityRepo.upsertAdminStoreCosmetic(item)
            if (res.isSuccess) {
                postNotice(
                    message = "Artículo \"${item.title.trim()}\" guardado en Tienda Global.",
                    severity = NotificationSeverity.SUCCESS,
                    dedupKey = "admin_item_save",
                )
            } else {
                postNotice(
                    message = res.exceptionOrNull()?.localizedMessage ?: "Error al guardar artículo.",
                    severity = NotificationSeverity.ERROR,
                    dedupKey = "admin_item_err",
                )
            }
            _busy.value = false
            if (res.isSuccess) onSuccess()
        }
    }

    fun toggleItemActive(item: StoreCosmeticItem) {
        if (!requireCap({ it.canManageCatalog }, "Sin permisos para cambiar visibilidad.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = communityRepo.upsertAdminStoreCosmetic(item.copy(active = !item.active))
            if (res.isSuccess) {
                postNotice(
                    message = if (!item.active) "\"${item.title}\" activado." else "\"${item.title}\" ocultado.",
                    severity = NotificationSeverity.INFO,
                    dedupKey = "admin_item_toggle_${item.itemId}",
                )
            } else {
                postNotice(
                    message = res.exceptionOrNull()?.localizedMessage ?: "No se pudo cambiar visibilidad.",
                    severity = NotificationSeverity.ERROR,
                )
            }
            _busy.value = false
        }
    }

    fun deleteAnyStoreItem(item: StoreCosmeticItem) {
        if (!requireCap({ it.canManageCatalog }, "Sin permisos para eliminar artículos.")) return
        val isStarter = StarterCosmeticsCatalog.storeStarterItems.any { it.itemId == item.itemId }
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.deleteAnyStoreItem(itemId = item.itemId, isStarterItem = isStarter)
            if (res.isSuccess) {
                postNotice(
                    message = "Artículo \"${item.title}\" eliminado del catálogo.",
                    severity = NotificationSeverity.SUCCESS,
                    dedupKey = "admin_item_delete",
                )
            } else {
                postNotice(
                    message = res.exceptionOrNull()?.localizedMessage ?: "No se pudo eliminar el artículo.",
                    severity = NotificationSeverity.ERROR,
                )
            }
            _busy.value = false
        }
    }

    fun restoreStarterItem(itemId: String) {
        if (!requireCap({ it.canManageCatalog })) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.restoreStarterItems(setOf(itemId))
            if (res.isSuccess) {
                postNotice("Artículo predeterminado restaurado en el catálogo.", NotificationSeverity.SUCCESS)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo restaurar.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun restoreAllStarters() {
        if (!requireCap({ it.canManageCatalog })) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.restoreStarterItems(null)
            if (res.isSuccess) {
                postNotice("Todos los artículos predeterminados restaurados.", NotificationSeverity.SUCCESS)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al restaurar predeterminados.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun publishBatchStoreDrop(
        category: StoreCategory,
        count: Int,
        prefix: String,
        priceOverride: Int?,
        rarityOverride: StoreItemRarity?,
    ) {
        if (!requireCap({ it.canManageCatalog })) return
        val batchItems = AdminBatchCatalogFactory.buildBatchItems(
            categoryFilter = category,
            count = count,
            prefix = prefix,
            priceOverride = priceOverride,
            rarityOverride = rarityOverride,
        )
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.publishBatchStoreCosmetics(batchItems)
            if (res.isSuccess) {
                postNotice(
                    message = "${res.getOrDefault(batchItems.size)} artículos publicados en lote en la tienda.",
                    severity = NotificationSeverity.SUCCESS,
                    dedupKey = "admin_batch_drop",
                )
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al publicar el lote.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Global Events & Announcements ---

    fun saveGlobalEvent(event: GlobalEventAnnouncement, onSuccess: () -> Unit = {}) {
        if (!requireCap({ it.canManageEvents }, "Sin permisos para gestionar eventos.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.upsertGlobalEvent(event)
            if (res.isSuccess) {
                postNotice("Evento \"${event.title.trim()}\" publicado globalmente.", NotificationSeverity.SUCCESS)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al publicar evento.", NotificationSeverity.ERROR)
            }
            _busy.value = false
            if (res.isSuccess) onSuccess()
        }
    }

    fun toggleEventActive(event: GlobalEventAnnouncement) {
        if (!requireCap({ it.canManageEvents })) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.upsertGlobalEvent(event.copy(active = !event.active))
            if (res.isSuccess) {
                postNotice(if (!event.active) "Evento activado." else "Evento pausado.", NotificationSeverity.INFO)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo actualizar evento.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun toggleEventPinned(event: GlobalEventAnnouncement) {
        if (!requireCap({ it.canManageEvents })) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.upsertGlobalEvent(event.copy(pinned = !event.pinned))
            if (res.isSuccess) {
                postNotice(if (!event.pinned) "Evento fijado arriba." else "Evento desfijado.", NotificationSeverity.INFO)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al fijar evento.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun deleteGlobalEvent(eventId: String) {
        if (!requireCap({ it.canManageEvents })) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.deleteGlobalEvent(eventId)
            if (res.isSuccess) {
                postNotice("Evento eliminado.", NotificationSeverity.SUCCESS)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo eliminar evento.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Real-Time Admin Notifications Center ---

    fun previewNotificationLocally(
        campaign: RemoteNotificationCampaign,
        onActionTrigger: (NotificationCtaType, String) -> Unit = { _, _ -> },
    ) {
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
        viewModelScope.launch {
            notificationHub.post(
                title = campaign.title.ifBlank {
                    if (campaign.severity == RemoteNotificationSeverity.UPDATE) "Actualización disponible" else "Vista previa"
                },
                message = campaign.message.ifBlank { "Así verán los usuarios esta notificación." },
                severity = mappedSeverity,
                durationMs = campaign.durationMs,
                dedupKey = "admin_preview_${System.currentTimeMillis()}",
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
                updateDetails = campaign.updateDetails,
            )
        }
    }

    fun sendNotificationCampaign(
        campaign: RemoteNotificationCampaign,
        onSuccess: () -> Unit = {},
    ) {
        if (!requireCap({ it.canManageEvents }, "Sin permisos para enviar notificaciones.")) return
        val repo = notificationsRepo ?: run {
            postNotice("Repositorio de notificaciones no disponible.", NotificationSeverity.ERROR)
            return
        }
        val elapsed = System.currentTimeMillis() - _lastNotificationSentAtMs.value
        val remainingMs = RemoteNotificationCampaign.ADMIN_COOLDOWN_MS - elapsed
        if (_lastNotificationSentAtMs.value > 0L && remainingMs > 0L) {
            val secs = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
            postNotice("Espera ${secs}s antes de enviar otra campaña.", NotificationSeverity.WARNING, "notif_cooldown")
            return
        }
        viewModelScope.launch {
            _busy.value = true
            val res = repo.sendNotificationCampaign(campaign)
            if (res.isSuccess) {
                _lastNotificationSentAtMs.value = System.currentTimeMillis()
                val sent = res.getOrThrow()
                val destLabel = if (sent.isDirect) "@${sent.targetUserHandle.ifBlank { sent.targetUserId.take(8) }}" else sent.audience.label
                postNotice(
                    message = "Notificación enviada a $destLabel (x${sent.repeatCount}).",
                    severity = NotificationSeverity.SUCCESS,
                    dedupKey = "admin_notif_sent",
                )
                onSuccess()
            } else {
                postNotice(
                    message = res.exceptionOrNull()?.localizedMessage ?: "No se pudo enviar la notificación.",
                    severity = NotificationSeverity.ERROR,
                )
            }
            _busy.value = false
        }
    }

    fun stopNotificationCampaign(campaign: RemoteNotificationCampaign) {
        if (!requireCap({ it.canManageEvents })) return
        val repo = notificationsRepo ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = repo.stopNotificationCampaign(campaign)
            if (res.isSuccess) {
                postNotice("Campaña detenida para todos los usuarios.", NotificationSeverity.INFO)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo detener.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun deleteNotificationCampaign(campaign: RemoteNotificationCampaign) {
        if (!requireCap({ it.canManageEvents })) return
        val repo = notificationsRepo ?: return
        viewModelScope.launch {
            _busy.value = true
            val res = repo.deleteNotificationCampaign(campaign)
            if (res.isSuccess) {
                postNotice("Campaña eliminada del historial.", NotificationSeverity.SUCCESS)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo eliminar.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun publishEventCollection(customTitlePrefix: String = "") {
        if (!requireCap({ it.canManageEvents })) return
        val now = System.currentTimeMillis()
        val tagPrefix = customTitlePrefix.trim().take(20)
        val label = if (tagPrefix.isNotEmpty()) "$tagPrefix • " else ""
        val collection = listOf(
            GlobalEventAnnouncement(
                eventId = "evt_pack_${now}_1",
                title = "${label}Drop Especial de Tienda",
                message = "Nuevos marcos, banners y paquetes disponibles ahora mismo en la pestaña Tienda.",
                badgeLabel = "Drop",
                accentColorHex = "#33C9FF",
                bonusPointsHint = 150,
                active = true,
                pinned = true,
            ),
            GlobalEventAnnouncement(
                eventId = "evt_pack_${now}_2",
                title = "${label}Semana de Puntos Extra",
                message = "Completa episodios y añade tus favoritos a tu vitrina pública para desbloquear cosméticos limitados.",
                badgeLabel = "Evento",
                accentColorHex = "#A77BFF",
                bonusPointsHint = 300,
                active = true,
                pinned = false,
            ),
            GlobalEventAnnouncement(
                eventId = "evt_pack_${now}_3",
                title = "${label}Recompensas Activas",
                message = "Revisa tu perfil y personaliza tu identidad global con nuevos marcos, banners y paquetes.",
                badgeLabel = "Aviso",
                accentColorHex = "#F59E0B",
                bonusPointsHint = 0,
                active = true,
                pinned = false,
            ),
        )
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.publishBatchGlobalEvents(collection)
            if (res.isSuccess) {
                postNotice("${res.getOrDefault(collection.size)} eventos globales publicados.", NotificationSeverity.SUCCESS)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al publicar colección.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Economy Configuration ---

    fun saveEconomyConfig(config: EconomyConfig) {
        if (!requireCap({ it.canManageEconomy }, "Sin permisos para configurar la economía.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.saveEconomyConfig(config)
            if (res.isSuccess) {
                postNotice("Parámetros de economía actualizados.", NotificationSeverity.SUCCESS, "admin_economy")
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al guardar economía.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Gifts: Coins (+/-) & Store Items ---

    fun giftUserCoinsAndItems(
        targetUserId: String,
        pointsDelta: Int,
        resetBonusPoints: Boolean = false,
        addItemIds: Set<String> = emptySet(),
        removeItemIds: Set<String> = emptySet(),
        note: String = "",
    ) {
        if (!requireCap({ it.canGrantRewards }, "Sin permisos para gestionar recompensas.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.grantUserCoinsAndItems(
                targetUserId = targetUserId,
                pointsDelta = pointsDelta,
                resetBonusPoints = resetBonusPoints,
                addItemIds = addItemIds,
                removeItemIds = removeItemIds,
                note = note,
            )
            if (res.isSuccess) {
                val g = res.getOrThrow()
                postNotice(
                    message = "Ajuste aplicado • Bonus actual: ${g.bonusPoints} pts • ${g.giftedItemIds.size} cosméticos.",
                    severity = NotificationSeverity.SUCCESS,
                    dedupKey = "admin_gift_user",
                )
            } else {
                postNotice(
                    message = res.exceptionOrNull()?.localizedMessage ?: "No se pudo aplicar el ajuste.",
                    severity = NotificationSeverity.ERROR,
                )
            }
            _busy.value = false
        }
    }

    fun giftAllCommunityUsers(
        pointsDelta: Int,
        addItemIds: Set<String>,
        note: String,
        targetUidsOverride: Set<String>? = null,
    ) {
        if (!requireCap({ it.canGrantRewards }, "Sin permisos para enviar recompensas masivas.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.grantAllCommunityUsersPaginated(
                pointsDelta = pointsDelta,
                addItemIds = addItemIds,
                note = note,
                targetUidsOverride = targetUidsOverride,
            )
            if (res.isSuccess) {
                postNotice(
                    message = "Recompensa entregada a ${res.getOrDefault(0)} cuentas.",
                    severity = NotificationSeverity.SUCCESS,
                    dedupKey = "admin_gift_all",
                )
            } else {
                postNotice(
                    message = res.exceptionOrNull()?.localizedMessage ?: "No se pudo enviar recompensa.",
                    severity = NotificationSeverity.ERROR,
                )
            }
            _busy.value = false
        }
    }

    fun loadAccountPointsBreakdown(targetUserId: String, forceRefresh: Boolean = false) {
        if (!adminAccess.value.canReadUserBalances || targetUserId.isBlank() || targetUserId == "guest") return
        val existing = _selectedUserBreakdown.value[targetUserId]
        if (!forceRefresh && existing != null && !existing.isLoading && existing.errorMessage == null) return
        viewModelScope.launch {
            _selectedUserBreakdown.value = _selectedUserBreakdown.value + (
                targetUserId to AccountPointsBreakdown(userId = targetUserId, isLoading = true)
            )
            val result = adminExtRepo.fetchAccountPointsBreakdown(targetUserId, economyConfig.value)
            _selectedUserBreakdown.value = _selectedUserBreakdown.value + (targetUserId to result)
        }
    }

    fun revokeGiftedItem(targetUserId: String, itemId: String) {
        if (!requireCap({ it.canGrantRewards }, "Sin permisos para revocar regalos.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.grantUserCoinsAndItems(
                targetUserId = targetUserId,
                pointsDelta = 0,
                removeItemIds = setOf(itemId),
                note = "Cosmético revocado",
            )
            if (res.isSuccess) {
                postNotice("Cosmético revocado correctamente.", NotificationSeverity.SUCCESS)
                loadAccountPointsBreakdown(targetUserId, forceRefresh = true)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo revocar.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Reports Inbox ---

    fun updateReportStatus(
        report: ModerationReport,
        newStatus: ReportStatus,
        newPriority: ReportPriority = report.priority,
        resolutionNote: String = "",
    ) {
        if (!requireCap({ it.canManageReports }, "Sin permisos para gestionar reportes.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = reportsRepo.updateReportStatus(report, newStatus, newPriority, resolutionNote)
            if (res.isSuccess) {
                postNotice("Reporte marcado como ${newStatus.label}.", NotificationSeverity.SUCCESS)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo actualizar reporte.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun deleteReportedComment(report: ModerationReport) {
        if (!requireCap({ it.canManageReports }, "Sin permisos para eliminar comentarios.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = reportsRepo.softDeleteReportedComment(report.targetId)
            if (res.isSuccess) {
                reportsRepo.updateReportStatus(report, ReportStatus.RESOLVED, report.priority, "Comentario eliminado")
                postNotice("Comentario eliminado y reporte resuelto.", NotificationSeverity.SUCCESS)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo eliminar comentario.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun deleteReport(report: ModerationReport) {
        if (!requireCap({ it.canManageReports }, "Sin permisos para borrar reportes.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = reportsRepo.deleteReport(report)
            if (res.isSuccess) {
                postNotice("Reporte eliminado de la bandeja.", NotificationSeverity.INFO)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo eliminar reporte.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Warnings & Internal Notes ---

    fun addUserWarningOrNote(
        targetUserId: String,
        kind: ModerationNoteKind,
        severity: WarningSeverity,
        message: String,
        onSuccess: () -> Unit = {},
    ) {
        if (!requireCap({ it.canModerateUsers }, "Sin permisos para registrar advertencias.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminExtRepo.createUserWarningOrNote(targetUserId, kind, severity, message)
            if (res.isSuccess) {
                postNotice("${kind.label} registrada.", NotificationSeverity.SUCCESS)
                onSuccess()
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al guardar registro.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun toggleWarningActive(warningId: String, active: Boolean) {
        if (!requireCap({ it.canModerateUsers })) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminExtRepo.setWarningActive(warningId, active)
            if (res.isSuccess) {
                postNotice(if (active) "Registro reactivado." else "Registro archivado.", NotificationSeverity.INFO)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo actualizar.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Redeem Codes ---

    fun saveRedeemCode(code: RedeemCode, onSuccess: () -> Unit = {}) {
        if (!requireCap({ it.canGrantRewards }, "Sin permisos para gestionar códigos.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminExtRepo.upsertRedeemCode(code)
            if (res.isSuccess) {
                postNotice("Código ${res.getOrThrow().code} guardado.", NotificationSeverity.SUCCESS)
                onSuccess()
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al guardar código.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun toggleRedeemCodeActive(code: RedeemCode) {
        saveRedeemCode(code.copy(active = !code.active))
    }

    fun deleteRedeemCode(code: String) {
        if (!requireCap({ it.canGrantRewards })) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminExtRepo.deleteRedeemCode(code)
            if (res.isSuccess) {
                postNotice("Código $code eliminado.", NotificationSeverity.INFO)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo eliminar código.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Role Templates ---

    fun saveRoleTemplate(template: AdminRoleTemplate, onSuccess: () -> Unit = {}) {
        if (!requireCap({ it.canManageRoles }, "Solo el Super Admin gestiona plantillas.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminExtRepo.upsertRoleTemplate(template)
            if (res.isSuccess) {
                postNotice("Plantilla '${res.getOrThrow().name}' guardada.", NotificationSeverity.SUCCESS)
                onSuccess()
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al guardar plantilla.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun deleteRoleTemplate(templateId: String) {
        if (!requireCap({ it.canManageRoles })) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminExtRepo.deleteRoleTemplate(templateId)
            if (res.isSuccess) {
                postNotice("Plantilla eliminada.", NotificationSeverity.INFO)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al eliminar plantilla.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Security Alerts ---

    fun acknowledgeSecurityAlert(alertId: String, acknowledged: Boolean = true) {
        if (!requireCap({ it.canViewAuditLogs }, "Sin permisos para atender alertas.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminExtRepo.acknowledgeSecurityAlert(alertId, acknowledged)
            if (res.isSuccess) {
                postNotice(if (acknowledged) "Alerta marcada como revisada." else "Alerta reabierta.", NotificationSeverity.INFO)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al actualizar alerta.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Account Moderation / Bans / Force Handle Rename ---

    fun setUserBanStatus(
        targetUserId: String,
        username: String,
        banned: Boolean,
        reason: String,
        duration: BanDurationOption = BanDurationOption.PERMANENT,
        sanctionLevel: SanctionLevel = if (banned) SanctionLevel.HIGH else SanctionLevel.NONE,
        blockAppAccess: Boolean = sanctionLevel.defaultBlockAppAccess,
        blockComments: Boolean = sanctionLevel.defaultBlockComments,
        hidePublicProfile: Boolean = sanctionLevel.defaultHidePublicProfile,
        blockPointEarning: Boolean = sanctionLevel.defaultBlockPointEarning,
        blockStoreAccess: Boolean = sanctionLevel.defaultBlockStoreAccess,
        penaltyPointsDelta: Int = 0,
        purgePublicProfile: Boolean = hidePublicProfile,
    ) {
        if (!requireCap({ it.canModerateUsers }, "Sin permisos para moderar cuentas.")) return
        val targetRole = allAdminRoles.value.firstOrNull { it.userId == targetUserId }
        if (!adminAccess.value.canModerateTarget(targetRole = targetRole, isTargetSelf = targetUserId == currentUserId)) {
            postNotice(
                "Tu rango (${adminAccess.value.actorStaffLevel.label}) no puede sancionar a una cuenta de rango igual o superior.",
                NotificationSeverity.ERROR,
            )
            return
        }
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.setUserBanStatus(
                targetUserId = targetUserId,
                username = username,
                banned = banned,
                reason = reason,
                duration = duration,
                sanctionLevel = sanctionLevel,
                blockAppAccess = blockAppAccess,
                blockComments = blockComments,
                hidePublicProfile = hidePublicProfile,
                blockPointEarning = blockPointEarning,
                blockStoreAccess = blockStoreAccess,
                penaltyPointsDelta = penaltyPointsDelta,
                purgePublicProfile = purgePublicProfile,
            )
            if (res.isSuccess) {
                val displayTarget = username.ifBlank { targetUserId.take(10) }
                val penaltyLabel = if (banned && penaltyPointsDelta > 0) " • -$penaltyPointsDelta pts" else ""
                postNotice(
                    message = if (banned) {
                        "Sanción ${sanctionLevel.label} aplicada a $displayTarget (${duration.label}$penaltyLabel)."
                    } else {
                        "Restricciones levantadas para $displayTarget."
                    },
                    severity = NotificationSeverity.SUCCESS,
                    dedupKey = "admin_ban_$targetUserId",
                )
            } else {
                postNotice(
                    message = res.exceptionOrNull()?.localizedMessage ?: "Error al actualizar estado de cuenta.",
                    severity = NotificationSeverity.ERROR,
                )
            }
            _busy.value = false
        }
    }

    fun forceRenameUserHandle(
        targetUserId: String,
        newRawHandle: String,
        reason: String,
        onSuccess: () -> Unit = {},
    ) {
        if (!requireCap({ it.canModerateUsers }, "Sin permisos para renombrar alias.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.forceRenameUserHandle(
                targetUserId = targetUserId,
                newRawHandle = newRawHandle,
                reason = reason,
            )
            if (res.isSuccess) {
                postNotice(
                    message = "Alias actualizado a @${res.getOrThrow()}.",
                    severity = NotificationSeverity.SUCCESS,
                    dedupKey = "admin_rename_$targetUserId",
                )
                onSuccess()
            } else {
                postNotice(
                    message = res.exceptionOrNull()?.localizedMessage ?: "No se pudo cambiar el @usuario.",
                    severity = NotificationSeverity.ERROR,
                )
            }
            _busy.value = false
        }
    }

    // --- Delegated Roles (Super Admin only) ---

    fun upsertAdminRole(role: AdminRoleRecord, onSuccess: () -> Unit = {}) {
        if (!requireCap({ it.canManageRoles }, "Solo el Super Admin puede gestionar roles.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.upsertAdminRole(role)
            if (res.isSuccess) {
                postNotice("Rol \"${res.getOrThrow().displayLabel}\" guardado.", NotificationSeverity.SUCCESS)
                onSuccess()
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "Error al guardar rol.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    fun revokeAdminRole(targetUserId: String) {
        if (!requireCap({ it.canManageRoles }, "Solo el Super Admin puede revocar roles.")) return
        viewModelScope.launch {
            _busy.value = true
            val res = adminRepo.revokeAdminRole(targetUserId)
            if (res.isSuccess) {
                postNotice("Permisos delegados revocados.", NotificationSeverity.SUCCESS)
            } else {
                postNotice(res.exceptionOrNull()?.localizedMessage ?: "No se pudo revocar el rol.", NotificationSeverity.ERROR)
            }
            _busy.value = false
        }
    }

    // --- Admin Identity & Exclusive Customization ---

    fun saveAdminIdentityStyle(
        targetUserId: String,
        style: com.example.domain.model.AdminIdentityStyle,
        resetToGoldDefault: Boolean = false,
        onSaved: (com.example.domain.model.AdminIdentityStyle) -> Unit = {},
    ) {
        if (!requireCap({ it.canCustomizeIdentity }, "Sin permisos para personalizar identidad.")) return
        viewModelScope.launch {
            _busy.value = true
            _identitySyncStatus.value = AdminIdentitySyncStatus.Saving
            val res = adminRepo.updateAdminIdentityStyle(
                targetUserId = targetUserId,
                style = style,
                resetToGoldDefault = resetToGoldDefault,
            )
            if (res.isSuccess) {
                val savedStyle = res.getOrThrow()
                if (targetUserId == currentUserId && preferences != null) {
                    val local = preferences.localProfileFlowFor(currentUserId).first()
                    preferences.saveLocalProfileFor(
                        currentUserId,
                        local.copy(
                            userId = currentUserId,
                            adminIdentity = savedStyle,
                            updatedAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                _identitySyncStatus.value = AdminIdentitySyncStatus.Saved(System.currentTimeMillis())
                postNotice(
                    message = if (resetToGoldDefault) {
                        "Identidad restaurada y sincronizada en la nube."
                    } else {
                        "Personalización exclusiva sincronizada en la nube."
                    },
                    severity = NotificationSeverity.SUCCESS,
                    dedupKey = "admin_identity_save",
                )
                onSaved(savedStyle)
            } else {
                val errMsg = res.exceptionOrNull()?.localizedMessage ?: "No se pudo guardar la personalización."
                _identitySyncStatus.value = AdminIdentitySyncStatus.Error(errMsg)
                postNotice(
                    message = errMsg,
                    severity = NotificationSeverity.ERROR,
                    dedupKey = "admin_identity_err",
                )
            }
            _busy.value = false
        }
    }

    private fun actorEmail(): String =
        Firebase.auth.currentUser?.email?.takeIf { it.isNotBlank() } ?: currentUserId

    fun applyManualEconomyAdjustment(
        targetUserId: String,
        targetLabel: String,
        action: EconomyAdjustmentAction,
        amount: Int,
        reason: String,
    ) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        val access = adminAccess.value
        if (!access.canManageEconomy && !access.canGrantRewards && !access.isSuperAdmin) {
            postNotice("No tienes permisos para ajustar puntos.", NotificationSeverity.ERROR)
            return
        }
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.applyManualAdjustment(
                    actorUid = currentUserId,
                    actorEmail = actorEmail(),
                    targetUserId = targetUserId,
                    targetLabel = targetLabel,
                    action = action,
                    amount = amount,
                    reason = reason,
                    seasonId = economyConfig.value.activeSeasonId,
                ).fold(
                    onSuccess = { postNotice("${action.label} aplicada correctamente.", NotificationSeverity.SUCCESS) },
                    onFailure = { postNotice(it.localizedMessage ?: "No se pudo aplicar el ajuste.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun saveEconomySeason(season: EconomySeason) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.saveSeason(season, actorEmail()).fold(
                    onSuccess = { postNotice("Temporada guardada.", NotificationSeverity.SUCCESS) },
                    onFailure = { postNotice(it.localizedMessage ?: "Error al guardar temporada.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun saveEconomyMission(mission: MissionDefinition) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.saveMission(mission, actorEmail()).fold(
                    onSuccess = { postNotice("Misión publicada.", NotificationSeverity.SUCCESS) },
                    onFailure = { postNotice(it.localizedMessage ?: "Error al publicar misión.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun deleteEconomyMission(missionId: String) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.deleteMission(missionId).fold(
                    onSuccess = { postNotice("Misión eliminada.", NotificationSeverity.INFO) },
                    onFailure = { postNotice(it.localizedMessage ?: "Error al eliminar misión.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun saveEconomyPoll(poll: CommunityPoll) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.savePoll(poll, actorEmail()).fold(
                    onSuccess = { postNotice("Votación creada.", NotificationSeverity.SUCCESS) },
                    onFailure = { postNotice(it.localizedMessage ?: "Error al crear votación.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun deleteEconomyPoll(pollId: String) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.deletePoll(pollId).fold(
                    onSuccess = { postNotice("Votación eliminada.", NotificationSeverity.INFO) },
                    onFailure = { postNotice(it.localizedMessage ?: "Error al eliminar votación.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun saveEconomyEvent(event: ExclusiveEvent) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.saveEvent(event, actorEmail()).fold(
                    onSuccess = { postNotice("Evento publicado.", NotificationSeverity.SUCCESS) },
                    onFailure = { postNotice(it.localizedMessage ?: "Error al publicar evento.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun deleteEconomyEvent(eventId: String) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.deleteEvent(eventId).fold(
                    onSuccess = { postNotice("Evento eliminado.", NotificationSeverity.INFO) },
                    onFailure = { postNotice(it.localizedMessage ?: "Error al eliminar evento.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun saveEconomyAuction(auction: AuctionListing) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.saveAuction(auction, actorEmail()).fold(
                    onSuccess = { postNotice("Subasta creada.", NotificationSeverity.SUCCESS) },
                    onFailure = { postNotice(it.localizedMessage ?: "Error al crear subasta.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun setAuctionStatus(auction: AuctionListing, status: AuctionStatus) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.setAuctionStatus(auction, status).fold(
                    onSuccess = {
                        val msg = if (status == AuctionStatus.CANCELLED) {
                            "Subasta cancelada (con reembolso automático si había ofertas)."
                        } else {
                            "Subasta actualizada a ${status.label}."
                        }
                        postNotice(msg, NotificationSeverity.SUCCESS)
                    },
                    onFailure = { postNotice(it.localizedMessage ?: "No se pudo actualizar la subasta.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun deleteClubAsAdmin(clubId: String) {
        val repo = adminEconomyOpsRepo ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.deleteClubAsAdmin(clubId).fold(
                    onSuccess = { postNotice("Club eliminado.", NotificationSeverity.INFO) },
                    onFailure = { postNotice(it.localizedMessage ?: "Error al eliminar club.", NotificationSeverity.ERROR) },
                )
            } finally {
                _busy.value = false
            }
        }
    }

    companion object {
        fun factory(
            communityRepo: CommunityProfileRepository,
            adminRepo: AdminControlRepository,
            adminExtRepo: AdminExtendedRepository,
            reportsRepo: ModerationReportsRepository,
            notificationHub: AppNotificationHub,
            currentUserId: String,
            preferences: UserPreferencesRepository? = null,
            adminEconomyOpsRepo: AdminEconomyOpsRepository? = null,
            economyEngagementRepo: EconomyEngagementRepository? = null,
            economySocialRepo: EconomySocialRepository? = null,
            economyLedgerRepo: EconomyLedgerRepository? = null,
            notificationsRepo: AdminNotificationsRepository? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AdminConsoleViewModel(
                    communityRepo = communityRepo,
                    adminRepo = adminRepo,
                    adminExtRepo = adminExtRepo,
                    reportsRepo = reportsRepo,
                    notificationHub = notificationHub,
                    currentUserId = currentUserId,
                    preferences = preferences,
                    adminEconomyOpsRepo = adminEconomyOpsRepo,
                    economyEngagementRepo = economyEngagementRepo,
                    economySocialRepo = economySocialRepo,
                    economyLedgerRepo = economyLedgerRepo,
                    notificationsRepo = notificationsRepo,
                ) as T
            }
        }
    }
}
