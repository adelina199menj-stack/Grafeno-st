package com.example.ui.screens.admin

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.GlobalEventAnnouncement
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StoreCosmeticItem
import com.example.ui.theme.FrostedBackdropOverlay
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

@Composable
fun AdminConsoleScreen(
    viewModel: AdminConsoleViewModel,
    ownProfile: PublicUserProfile,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    initialTab: AdminConsoleTab? = null,
    onTabChanged: (AdminConsoleTab) -> Unit = {},
) {
    val presetTheme = LocalArcticTheme.current
    val adminAccess by viewModel.adminAccess.collectAsStateWithLifecycle()

    if (!adminAccess.hasAnyAccess) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(24.dp)) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = KoriPalette.ErrorRed, modifier = Modifier.size(40.dp))
                    Text("Acceso restringido", style = MaterialTheme.typography.titleLarge, color = KoriPalette.TextPrimary)
                    Text(
                        text = "Este panel solo está disponible para el Super Admin o cuentas con rol delegado activo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoriPalette.TextSecondary,
                    )
                    Button(
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = presetTheme.primaryAccent, contentColor = presetTheme.onPrimaryAccent),
                    ) {
                        Text("Volver")
                    }
                }
            }
        }
        return
    }

    val availableTabs = remember(adminAccess) { AdminConsoleTab.availableFor(adminAccess) }

    val catalogItems by viewModel.adminCatalogItems.collectAsStateWithLifecycle()
    val deletedStarters by viewModel.deletedStarterItems.collectAsStateWithLifecycle()
    val allEvents by viewModel.allEvents.collectAsStateWithLifecycle()
    val notificationLogs by viewModel.notificationLogs.collectAsStateWithLifecycle()
    val communityUsers by viewModel.communityUsers.collectAsStateWithLifecycle()
    val allGrants by viewModel.allGrants.collectAsStateWithLifecycle()
    val allBans by viewModel.allBans.collectAsStateWithLifecycle()
    val economyConfig by viewModel.economyConfig.collectAsStateWithLifecycle()
    val economyInflationMetrics by viewModel.economyInflationMetrics.collectAsStateWithLifecycle()
    val flaggedGifts by viewModel.flaggedGifts.collectAsStateWithLifecycle()
    val economyAdjustments by viewModel.economyAdjustments.collectAsStateWithLifecycle()
    val economySeasons by viewModel.economySeasons.collectAsStateWithLifecycle()
    val economyMissions by viewModel.economyMissions.collectAsStateWithLifecycle()
    val economyPolls by viewModel.economyPolls.collectAsStateWithLifecycle()
    val economyEvents by viewModel.economyEvents.collectAsStateWithLifecycle()
    val economyClubs by viewModel.economyClubs.collectAsStateWithLifecycle()
    val economyAuctions by viewModel.economyAuctions.collectAsStateWithLifecycle()
    val allAdminRoles by viewModel.allAdminRoles.collectAsStateWithLifecycle()
    val roleTemplates by viewModel.roleTemplates.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val securityAlerts by viewModel.securityAlerts.collectAsStateWithLifecycle()
    val moderationReports by viewModel.moderationReports.collectAsStateWithLifecycle()
    val userWarnings by viewModel.userWarnings.collectAsStateWithLifecycle()
    val redeemCodes by viewModel.redeemCodes.collectAsStateWithLifecycle()
    val recentRedemptions by viewModel.recentRedemptions.collectAsStateWithLifecycle()
    val breakdowns by viewModel.selectedUserBreakdowns.collectAsStateWithLifecycle()
    val openReportsCount by viewModel.openReportsCount.collectAsStateWithLifecycle()
    val unackedAlertsCount by viewModel.unackedAlertsCount.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val identitySyncStatus by viewModel.identitySyncStatus.collectAsStateWithLifecycle()
    val activeNotificationsCount = remember(notificationLogs) {
        val now = System.currentTimeMillis()
        notificationLogs.count {
            it.operationalStatusAt(now) == com.example.domain.model.NotificationCampaignStatus.ACTIVE
        }
    }

    var selectedTab by remember(availableTabs) {
        val start = if (initialTab != null && initialTab in availableTabs) {
            initialTab
        } else {
            availableTabs.firstOrNull() ?: AdminConsoleTab.CATALOG
        }
        mutableStateOf(start)
    }
    LaunchedEffect(initialTab, availableTabs) {
        if (initialTab != null && initialTab in availableTabs && selectedTab != initialTab) {
            selectedTab = initialTab
        } else if (selectedTab !in availableTabs && availableTabs.isNotEmpty()) {
            selectedTab = availableTabs.first()
        }
    }

    var showCatalogEditor by remember { mutableStateOf(false) }
    var editingStoreItem by remember { mutableStateOf<StoreCosmeticItem?>(null) }
    var editingEvent by remember { mutableStateOf<GlobalEventAnnouncement?>(null) }
    var reportsFilter by remember { mutableStateOf(AdminReportsFilterState()) }
    var giftsSubTab by remember { mutableStateOf(GiftsSubTab.GIFTS) }
    var economySubTab by remember { mutableStateOf(AdminEconomySubTab.PARAMS) }
    var pendingGiftUid by remember { mutableStateOf("") }
    var pendingInspectUid by remember { mutableStateOf("") }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val supportsRealtimeBlur = com.example.ui.theme.rememberSupportsRealtimeBlur()
    val backdropLayer = if (supportsRealtimeBlur) rememberGraphicsLayer() else null
    var rootOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }

    val glassTint = presetTheme.glassSurfaceElevated.copy(alpha = if (supportsRealtimeBlur) 0.46f else 0.86f)
    val glassBorderBrush = Brush.verticalGradient(
        colors = listOf(Color.White.copy(alpha = 0.24f), presetTheme.glassBorder.copy(alpha = 0.55f)),
    )

    AnimatedContent(
        targetState = showCatalogEditor,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally { it / 6 } + fadeIn(tween(220))) togetherWith fadeOut(tween(160))
            } else {
                fadeIn(tween(200)) togetherWith (slideOutHorizontally { it / 6 } + fadeOut(tween(160)))
            }
        },
        label = "admin_editor_mode_transition",
    ) { isEditorOpen ->
        if (isEditorOpen) {
            AdminCosmeticEditorScreen(
                initialItem = editingStoreItem,
                ownProfile = ownProfile,
                busy = busy,
                onSave = { item ->
                    viewModel.saveStoreItem(item) {
                        showCatalogEditor = false
                        editingStoreItem = null
                    }
                },
                onBack = {
                    showCatalogEditor = false
                    editingStoreItem = null
                },
            )
            return@AnimatedContent
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { rootOriginInWindow = it.positionInWindow() },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (backdropLayer != null) {
                            Modifier.drawWithContent {
                                backdropLayer.record { this@drawWithContent.drawContent() }
                                drawLayer(backdropLayer)
                            }
                        } else Modifier,
                    ),
            ) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "admin_section_transition",
                ) { activeTab ->
                    val tabListState = rememberLazyListState()
                    LazyColumn(
                        state = tabListState,
                        modifier = Modifier.fillMaxSize().testTag("admin_console_list_${activeTab.name.lowercase()}"),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = statusBarTopPadding + 74.dp,
                            bottom = navBarBottomPadding + 94.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "admin_section_banner_${activeTab.name}") {
                            AdminSectionIdentityHeader(tab = activeTab)
                        }

                        when (activeTab) {
                            AdminConsoleTab.REPORTS -> {
                                adminReportsTabItems(
                                    reports = moderationReports,
                                    busy = busy,
                                    filterState = reportsFilter,
                                    onFilterChange = { reportsFilter = it },
                                    onUpdateStatus = viewModel::updateReportStatus,
                                    onDeleteComment = viewModel::deleteReportedComment,
                                    onDeleteReport = viewModel::deleteReport,
                                    onInspectAccount = { uid ->
                                        pendingInspectUid = uid
                                        if (AdminConsoleTab.MODERATION in availableTabs) {
                                            selectedTab = AdminConsoleTab.MODERATION
                                        }
                                    },
                                )
                            }

                            AdminConsoleTab.CATALOG -> {
                                adminCatalogTabItems(
                                    catalogItems = catalogItems,
                                    deletedStarters = deletedStarters,
                                    ownProfile = ownProfile,
                                    busy = busy,
                                    onOpenCreate = { editingStoreItem = null; showCatalogEditor = true },
                                    onEditItem = { item -> editingStoreItem = item; showCatalogEditor = true },
                                    onToggleActive = viewModel::toggleItemActive,
                                    onDeleteAnyItem = viewModel::deleteAnyStoreItem,
                                    onRestoreStarter = viewModel::restoreStarterItem,
                                    onRestoreAllStarters = viewModel::restoreAllStarters,
                                    onPublishBatch = viewModel::publishBatchStoreDrop,
                                )
                            }

                            AdminConsoleTab.EVENTS -> {
                                adminEventsTabItems(
                                    events = allEvents,
                                    activeNotificationsCount = activeNotificationsCount,
                                    busy = busy,
                                    editingEvent = editingEvent,
                                    onOpenNotifications = onOpenNotifications,
                                    onEditEvent = { editingEvent = it },
                                    onDuplicateEvent = { evt ->
                                        editingEvent = evt.copy(
                                            eventId = "",
                                            title = "${evt.title} (Copia)".take(80),
                                            active = false,
                                        )
                                    },
                                    onSaveEvent = { evt ->
                                        viewModel.saveGlobalEvent(evt) { editingEvent = null }
                                    },
                                    onToggleActive = viewModel::toggleEventActive,
                                    onTogglePinned = viewModel::toggleEventPinned,
                                    onDeleteEvent = viewModel::deleteGlobalEvent,
                                )
                            }

                            AdminConsoleTab.GIFTS -> {
                                adminGiftsTabItems(
                                    users = communityUsers,
                                    catalogItems = catalogItems,
                                    grantsByUser = allGrants,
                                    staffRoles = allAdminRoles,
                                    breakdowns = breakdowns,
                                    redeemCodes = redeemCodes,
                                    recentRedemptions = recentRedemptions,
                                    activeSubTab = giftsSubTab,
                                    onSubTabChange = { giftsSubTab = it },
                                    initialTargetUid = pendingGiftUid,
                                    delegatedGiftCap = economyConfig.delegatedMaxSingleGift,
                                    isSuperAdmin = adminAccess.isSuperAdmin,
                                    busy = busy,
                                    onRequestBreakdown = viewModel::loadAccountPointsBreakdown,
                                    onGiftUser = { targetUid, pointsDelta, resetBonusPoints, addItemIds, note ->
                                        viewModel.giftUserCoinsAndItems(
                                            targetUserId = targetUid,
                                            pointsDelta = pointsDelta,
                                            resetBonusPoints = resetBonusPoints,
                                            addItemIds = addItemIds,
                                            note = note,
                                        )
                                    },
                                    onRevokeGiftedItem = viewModel::revokeGiftedItem,
                                    onGiftTargets = { delta, itemIds, note, overrideUids ->
                                        viewModel.giftAllCommunityUsers(
                                            pointsDelta = delta,
                                            addItemIds = itemIds,
                                            note = note,
                                            targetUidsOverride = overrideUids,
                                        )
                                    },
                                    onSaveCode = viewModel::saveRedeemCode,
                                    onToggleCodeActive = viewModel::toggleRedeemCodeActive,
                                    onDeleteCode = viewModel::deleteRedeemCode,
                                )
                            }

                            AdminConsoleTab.MODERATION -> {
                                adminModerationTabItems(
                                    users = communityUsers,
                                    bansByUser = allBans,
                                    grantsByUser = allGrants,
                                    staffRoles = allAdminRoles,
                                    reports = moderationReports,
                                    warnings = userWarnings,
                                    breakdowns = breakdowns,
                                    adminAccess = adminAccess,
                                    currentUserId = ownProfile.userId,
                                    initialInspectUid = pendingInspectUid,
                                    busy = busy,
                                    onRequestBreakdown = viewModel::loadAccountPointsBreakdown,
                                    onAddWarningOrNote = viewModel::addUserWarningOrNote,
                                    onToggleWarningActive = viewModel::toggleWarningActive,
                                    onQuickGiftUser = { uid ->
                                        pendingGiftUid = uid
                                        giftsSubTab = GiftsSubTab.GIFTS
                                        if (AdminConsoleTab.GIFTS in availableTabs) {
                                            selectedTab = AdminConsoleTab.GIFTS
                                        }
                                    },
                                    onSetBanStatus = { uid, username, banned, reason, duration, sanctionLevel, blockApp, blockComments, hidePublic, blockPoints, blockStore, penaltyDelta, purgeProfile ->
                                        viewModel.setUserBanStatus(
                                            targetUserId = uid,
                                            username = username,
                                            banned = banned,
                                            reason = reason,
                                            duration = duration,
                                            sanctionLevel = sanctionLevel,
                                            blockAppAccess = blockApp,
                                            blockComments = blockComments,
                                            hidePublicProfile = hidePublic,
                                            blockPointEarning = blockPoints,
                                            blockStoreAccess = blockStore,
                                            penaltyPointsDelta = penaltyDelta,
                                            purgePublicProfile = purgeProfile,
                                        )
                                    },
                                    onForceRenameHandle = viewModel::forceRenameUserHandle,
                                )
                            }

                            AdminConsoleTab.ECONOMY -> {
                                adminEconomyTabItems(
                                    economyConfig = economyConfig,
                                    busy = busy,
                                    selectedSubTab = economySubTab,
                                    onSelectSubTab = { economySubTab = it },
                                    inflationMetrics = economyInflationMetrics,
                                    flaggedGifts = flaggedGifts,
                                    adjustments = economyAdjustments,
                                    users = communityUsers,
                                    canAdjust = adminAccess.canManageEconomy || adminAccess.canGrantRewards || adminAccess.isSuperAdmin,
                                    seasons = economySeasons,
                                    missions = economyMissions,
                                    polls = economyPolls,
                                    events = economyEvents,
                                    clubs = economyClubs,
                                    auctions = economyAuctions,
                                    onSaveEconomy = viewModel::saveEconomyConfig,
                                    onSubmitAdjustment = viewModel::applyManualEconomyAdjustment,
                                    onSaveSeason = viewModel::saveEconomySeason,
                                    onSaveMission = viewModel::saveEconomyMission,
                                    onDeleteMission = viewModel::deleteEconomyMission,
                                    onSavePoll = viewModel::saveEconomyPoll,
                                    onDeletePoll = viewModel::deleteEconomyPoll,
                                    onSaveEvent = viewModel::saveEconomyEvent,
                                    onDeleteEvent = viewModel::deleteEconomyEvent,
                                    onDeleteClub = viewModel::deleteClubAsAdmin,
                                    onSaveAuction = viewModel::saveEconomyAuction,
                                    onSetAuctionStatus = viewModel::setAuctionStatus,
                                )
                            }

                            AdminConsoleTab.ROLES -> {
                                adminRolesTabItems(
                                    roles = allAdminRoles,
                                    templates = roleTemplates,
                                    users = communityUsers,
                                    busy = busy,
                                    onUpsertRole = viewModel::upsertAdminRole,
                                    onRevokeRole = viewModel::revokeAdminRole,
                                    onSaveTemplate = viewModel::saveRoleTemplate,
                                    onDeleteTemplate = viewModel::deleteRoleTemplate,
                                )
                            }

                            AdminConsoleTab.CUSTOMIZE -> {
                                adminCustomizationTabItems(
                                    ownProfile = ownProfile,
                                    users = communityUsers,
                                    isSuperAdmin = adminAccess.isSuperAdmin,
                                    busy = busy,
                                    identitySyncStatus = identitySyncStatus,
                                    onSaveIdentity = viewModel::saveAdminIdentityStyle,
                                )
                            }

                            AdminConsoleTab.AUDIT -> {
                                adminAuditTabItems(
                                    logs = auditLogs,
                                    alerts = securityAlerts,
                                    busy = busy,
                                    onAcknowledgeAlert = viewModel::acknowledgeSecurityAlert,
                                )
                            }
                        }

                        item { Spacer(Modifier.size(8.dp)) }
                    }
                }
            }

            if (busy) {
                LinearProgressIndicator(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().height(2.5.dp),
                    color = KoriPalette.BadgeAmber,
                    trackColor = Color.Transparent,
                )
            }

            // Top Floating Blurred Overlay
            AdminTopFloatingChrome(
                backdropLayer = backdropLayer,
                rootOriginInWindow = rootOriginInWindow,
                glassTint = glassTint,
                glassBorderBrush = glassBorderBrush,
                stats = listOf(
                    AdminKpiStat("Reportes", "$openReportsCount", if (openReportsCount > 0) KoriPalette.ErrorRed else presetTheme.primaryAccent),
                    AdminKpiStat("Alertas", "$unackedAlertsCount", if (unackedAlertsCount > 0) KoriPalette.BadgeAmber else KoriPalette.BadgeEmerald),
                    AdminKpiStat("Tienda", "${catalogItems.size}", presetTheme.primaryAccent),
                    AdminKpiStat("Baneos", "${allBans.values.count { it.isActiveAt() }}", KoriPalette.ErrorRed),
                ),
                onBack = onBack,
                backOnRight = false,
                backTestTag = "admin_console_back",
                modifier = Modifier.align(Alignment.TopCenter),
            )

            // Bottom Floating Blurred Navigation Pill
            AdminBottomFloatingNavPill(
                availableTabs = availableTabs,
                selectedTab = selectedTab,
                openReportsCount = openReportsCount,
                unackedAlertsCount = unackedAlertsCount,
                backdropLayer = backdropLayer,
                rootOriginInWindow = rootOriginInWindow,
                glassTint = glassTint,
                glassBorderBrush = glassBorderBrush,
                onSelectTab = { tab ->
                    selectedTab = tab
                    onTabChanged(tab)
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun AdminSectionIdentityHeader(tab: AdminConsoleTab) {
    val presetTheme = LocalArcticTheme.current
    val subtitle = when (tab) {
        AdminConsoleTab.REPORTS -> "Bandeja unificada de comentarios, perfiles, enlaces y soporte."
        AdminConsoleTab.CATALOG -> "Publica, importa y calibra artículos de perfil y comentarios."
        AdminConsoleTab.EVENTS -> "Anuncios programados, audiencias, prioridad y botón CTA."
        AdminConsoleTab.GIFTS -> "Saldos reales, envíos segmentados, paquetes y códigos de canje."
        AdminConsoleTab.MODERATION -> "Expedientes completos, advertencias, notas internas y suspensiones."
        AdminConsoleTab.ECONOMY -> "Reglas globales, multiplicador, límites y simulador."
        AdminConsoleTab.ROLES -> "Plantillas reutilizables, delegación granular y matriz de acceso."
        AdminConsoleTab.CUSTOMIZE -> "Emblemas, animaciones, estilos de nombre, marcos y sellos exclusivos."
        AdminConsoleTab.AUDIT -> "Alertas de seguridad y registro cronológico filtrable."
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(presetTheme.primaryAccent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(tab.icon, contentDescription = null, tint = presetTheme.primaryAccent, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(tab.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = KoriPalette.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CompactAdminStatItem(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 14.sp), fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1, softWrap = false)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.sp), color = KoriPalette.TextSecondary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StatPillDivider() {
    Box(modifier = Modifier.width(1.dp).height(20.dp).background(Color.White.copy(alpha = 0.12f)))
}
