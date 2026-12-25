package com.example.ui.screens.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.network.UrlSecurity
import com.example.domain.model.NotificationAudience
import com.example.domain.model.NotificationCampaignStatus
import com.example.domain.model.NotificationCtaType
import com.example.domain.model.NotificationStylePreset
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.RemoteNotificationCampaign
import com.example.domain.model.RemoteNotificationSeverity
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import com.example.ui.theme.StyledAlertDialog
import com.example.ui.theme.StyledSwitch
import com.example.ui.theme.rememberSupportsRealtimeBlur
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.roundToInt

private data class NotificationQuickTemplate(
    val label: String,
    val title: String,
    val message: String,
    val details: String,
    val severity: RemoteNotificationSeverity,
    val style: NotificationStylePreset,
    val ctaType: NotificationCtaType,
    val ctaLabel: String,
    val allowPlayer: Boolean,
)

private val QuickNotificationTemplates = listOf(
    NotificationQuickTemplate(
        label = "Actualización",
        title = "Nueva versión disponible",
        message = "Hay una actualización lista con mejoras de estabilidad y rendimiento.",
        details = "Incluye correcciones de reproducción y mejoras visuales.",
        severity = RemoteNotificationSeverity.UPDATE,
        style = NotificationStylePreset.TOP_BANNER,
        ctaType = NotificationCtaType.EXTERNAL_URL,
        ctaLabel = "Descargar",
        allowPlayer = true,
    ),
    NotificationQuickTemplate(
        label = "Aviso rápido",
        title = "Aviso del sistema",
        message = "Hemos aplicado mejoras en la plataforma. Recarga si ves cambios pendientes.",
        details = "",
        severity = RemoteNotificationSeverity.INFO,
        style = NotificationStylePreset.THEME_DEFAULT,
        ctaType = NotificationCtaType.NONE,
        ctaLabel = "",
        allowPlayer = false,
    ),
    NotificationQuickTemplate(
        label = "Alerta crítica",
        title = "Mantenimiento en curso",
        message = "Algunos servidores pueden tardar unos segundos extra mientras completamos el ajuste.",
        details = "",
        severity = RemoteNotificationSeverity.WARNING,
        style = NotificationStylePreset.TOP_ISLAND,
        ctaType = NotificationCtaType.NONE,
        ctaLabel = "",
        allowPlayer = true,
    ),
    NotificationQuickTemplate(
        label = "Promo Tienda",
        title = "Novedades en Tienda",
        message = "Ya hay nuevos marcos y banners disponibles por tiempo limitado.",
        details = "",
        severity = RemoteNotificationSeverity.SUCCESS,
        style = NotificationStylePreset.BOTTOM_SNACKBAR,
        ctaType = NotificationCtaType.STORE,
        ctaLabel = "Ir a Tienda",
        allowPlayer = false,
    ),
)

@Composable
fun AdminNotificationsScreen(
    viewModel: AdminConsoleViewModel,
    onBack: () -> Unit,
    onSelectAdminTab: (AdminConsoleTab) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val adminAccess by viewModel.adminAccess.collectAsStateWithLifecycle()

    if (!adminAccess.canManageEvents) {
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
                        text = "Solo las cuentas con permiso de gestión de eventos pueden enviar notificaciones.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoriPalette.TextSecondary,
                    )
                    Button(
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = presetTheme.primaryAccent,
                            contentColor = presetTheme.onPrimaryAccent,
                        ),
                    ) {
                        Text("Volver")
                    }
                }
            }
        }
        return
    }

    val availableTabs = remember(adminAccess) { AdminConsoleTab.availableFor(adminAccess) }
    val notificationLogs by viewModel.notificationLogs.collectAsStateWithLifecycle()
    val communityUsers by viewModel.communityUsers.collectAsStateWithLifecycle()
    val openReportsCount by viewModel.openReportsCount.collectAsStateWithLifecycle()
    val unackedAlertsCount by viewModel.unackedAlertsCount.collectAsStateWithLifecycle()
    val lastSentAtMs by viewModel.lastNotificationSentAtMs.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()

    val uniqueLogs = remember(notificationLogs) {
        notificationLogs.filter { it.notificationId.isNotBlank() }.distinctBy { it.notificationId }
    }

    var nowTick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastSentAtMs) {
        while (true) {
            nowTick = System.currentTimeMillis()
            val cooldownLeft = RemoteNotificationCampaign.ADMIN_COOLDOWN_MS - (nowTick - lastSentAtMs)
            if (lastSentAtMs <= 0L || cooldownLeft <= 0L) break
            delay(400L)
        }
    }

    val cooldownRemainingSec = remember(nowTick, lastSentAtMs) {
        if (lastSentAtMs <= 0L) 0 else {
            val rem = RemoteNotificationCampaign.ADMIN_COOLDOWN_MS - (nowTick - lastSentAtMs)
            if (rem > 0L) ((rem + 999L) / 1000L).toInt() else 0
        }
    }

    val emeraldAccent = KoriPalette.BadgeEmerald
    val cyanAccent = KoriPalette.BadgeCyan
    val amberAccent = KoriPalette.BadgeAmber
    val primaryAccent = presetTheme.primaryAccent
    val kpiStats = remember(uniqueLogs, nowTick, emeraldAccent, cyanAccent, amberAccent, primaryAccent) {
        val active = uniqueLogs.count { it.operationalStatusAt(nowTick) == NotificationCampaignStatus.ACTIVE }
        val scheduled = uniqueLogs.count { it.operationalStatusAt(nowTick) == NotificationCampaignStatus.SCHEDULED }
        val directs = uniqueLogs.count { it.isDirect }
        val bursts = uniqueLogs.count { it.repeatCount > 1 }
        listOf(
            AdminKpiStat("Activas", "$active", emeraldAccent),
            AdminKpiStat("Program.", "$scheduled", cyanAccent),
            AdminKpiStat("Directas", "$directs", primaryAccent),
            AdminKpiStat("Ráfaga", "$bursts", amberAccent),
        )
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val supportsRealtimeBlur = rememberSupportsRealtimeBlur()
    val backdropLayer = if (supportsRealtimeBlur) rememberGraphicsLayer() else null
    var rootOriginInWindow by remember { mutableStateOf(Offset.Unspecified) }

    val glassTint = presetTheme.glassSurfaceElevated.copy(alpha = if (supportsRealtimeBlur) 0.46f else 0.86f)
    val glassBorderBrush = Brush.verticalGradient(
        colors = listOf(Color.White.copy(alpha = 0.24f), presetTheme.glassBorder.copy(alpha = 0.55f)),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOriginInWindow = it.positionInWindow() }
            .testTag("admin_notifications_screen"),
    ) {
        // Record only the scrollable content layer so floating glass overlays never draw
        // into the same GraphicsLayer they are actively recording (matches AdminConsoleScreen).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (backdropLayer != null) {
                        Modifier.drawWithContent {
                            backdropLayer.record { this@drawWithContent.drawContent() }
                            drawLayer(backdropLayer)
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("admin_notifications_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = statusBarTopPadding + 74.dp,
                bottom = navBarBottomPadding + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "notif_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = KoriPalette.BadgeAmber.copy(alpha = 0.18f),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = KoriPalette.BadgeAmber,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Centro de notificaciones",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = KoriPalette.TextPrimary,
                        )
                        Text(
                            text = "Envío en tiempo real dentro de la app, segmentación, estilo y ráfagas controladas.",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                }
            }

            item(key = "notif_composer") {
                AdminNotificationComposerCard(
                    communityUsers = communityUsers,
                    busy = busy,
                    cooldownRemainingSec = cooldownRemainingSec,
                    onPreview = { campaign -> viewModel.previewNotificationLocally(campaign) },
                    onSend = { campaign, reset ->
                        viewModel.sendNotificationCampaign(campaign) { reset() }
                    },
                )
            }

            item(key = "notif_history_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Historial de campañas (${uniqueLogs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = KoriPalette.TextPrimary,
                    )
                    Text(
                        text = "En vivo",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.BadgeEmerald,
                    )
                }
            }

            if (uniqueLogs.isEmpty()) {
                item(key = "notif_history_empty") {
                    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Text(
                            text = "Aún no se han enviado notificaciones desde este panel.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.TextSecondary,
                        )
                    }
                }
            } else {
                items(items = uniqueLogs, key = { it.notificationId }) { campaign ->
                    NotificationHistoryCard(
                        campaign = campaign,
                        status = campaign.operationalStatusAt(nowTick),
                        busy = busy,
                        onStop = { viewModel.stopNotificationCampaign(campaign) },
                        onDelete = { viewModel.deleteNotificationCampaign(campaign) },
                    )
                }
            }
            }
        }

        if (busy) {
            LinearProgressIndicator(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(2.5.dp),
                color = KoriPalette.BadgeAmber,
                trackColor = Color.Transparent,
            )
        }

        // Persistent top KPI pill with Back button placed on top-right
        AdminTopFloatingChrome(
            backdropLayer = backdropLayer,
            rootOriginInWindow = rootOriginInWindow,
            glassTint = glassTint,
            glassBorderBrush = glassBorderBrush,
            stats = kpiStats,
            onBack = onBack,
            backOnRight = true,
            backTestTag = "admin_notifications_back",
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Persistent bottom admin navigation pill keeping Eventos active
        AdminBottomFloatingNavPill(
            availableTabs = availableTabs,
            selectedTab = AdminConsoleTab.EVENTS,
            openReportsCount = openReportsCount,
            unackedAlertsCount = unackedAlertsCount,
            backdropLayer = backdropLayer,
            rootOriginInWindow = rootOriginInWindow,
            glassTint = glassTint,
            glassBorderBrush = glassBorderBrush,
            onSelectTab = { tab ->
                if (tab == AdminConsoleTab.EVENTS) {
                    onBack()
                } else {
                    onSelectAdminTab(tab)
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminNotificationComposerCard(
    communityUsers: List<PublicUserProfile>,
    busy: Boolean,
    cooldownRemainingSec: Int,
    onPreview: (RemoteNotificationCampaign) -> Unit,
    onSend: (RemoteNotificationCampaign, onSentReset: () -> Unit) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current

    var audience by remember { mutableStateOf(NotificationAudience.ALL) }
    var userSearch by remember { mutableStateOf("") }
    var selectedUser by remember { mutableStateOf<PublicUserProfile?>(null) }

    var severity by remember { mutableStateOf(RemoteNotificationSeverity.INFO) }
    var stylePreset by remember { mutableStateOf(NotificationStylePreset.THEME_DEFAULT) }
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var updateDetails by remember { mutableStateOf("") }
    var targetVersionName by remember { mutableStateOf("") }
    var targetVersionCodeText by remember { mutableStateOf("") }
    var hideIfUpToDate by remember { mutableStateOf(true) }

    var durationSeconds by remember { mutableFloatStateOf(5f) }
    var persistent by remember { mutableStateOf(false) }
    var allowInFullscreenPlayer by remember { mutableStateOf(false) }

    var ctaType by remember { mutableStateOf(NotificationCtaType.NONE) }
    var ctaLabel by remember { mutableStateOf("") }
    var ctaTarget by remember { mutableStateOf("") }

    var repeatCount by remember { mutableIntStateOf(1) }
    var repeatIntervalSec by remember { mutableFloatStateOf(6f) }

    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingConfirmCampaign by remember { mutableStateOf<RemoteNotificationCampaign?>(null) }

    val filteredUsers = remember(communityUsers, userSearch) {
        val needle = userSearch.trim().lowercase()
        if (needle.isEmpty()) communityUsers.take(6)
        else communityUsers.filter {
            it.username.lowercase().contains(needle) ||
                it.handleLower.contains(needle) ||
                it.userId.lowercase().contains(needle)
        }.take(6)
    }

    val externalUrlInvalid = ctaType == NotificationCtaType.EXTERNAL_URL &&
        ctaTarget.isNotBlank() && UrlSecurity.validatePublicHttpsUrl(ctaTarget) == null

    fun buildCampaign(): RemoteNotificationCampaign = RemoteNotificationCampaign(
        title = title.trim(),
        message = message.trim(),
        updateDetails = updateDetails.trim(),
        severity = severity,
        stylePreset = stylePreset,
        audience = audience,
        targetUserId = if (audience == NotificationAudience.SPECIFIC_USER) selectedUser?.userId.orEmpty() else "",
        targetUserHandle = if (audience == NotificationAudience.SPECIFIC_USER) {
            selectedUser?.handleLower?.ifBlank { selectedUser?.username.orEmpty() }.orEmpty()
        } else {
            ""
        },
        durationMs = (durationSeconds.roundToInt() * 1_000L).coerceIn(
            RemoteNotificationCampaign.MIN_DURATION_MS,
            RemoteNotificationCampaign.MAX_DURATION_MS,
        ),
        persistent = persistent,
        allowInFullscreenPlayer = allowInFullscreenPlayer,
        repeatCount = repeatCount.coerceIn(1, RemoteNotificationCampaign.MAX_REPEAT_COUNT),
        repeatIntervalMs = (repeatIntervalSec.roundToInt() * 1_000L).coerceIn(
            RemoteNotificationCampaign.MIN_REPEAT_INTERVAL_MS,
            RemoteNotificationCampaign.MAX_REPEAT_INTERVAL_MS,
        ),
        ctaType = ctaType,
        ctaLabel = ctaLabel.trim(),
        ctaTarget = ctaTarget.trim(),
        targetVersionName = if (severity == RemoteNotificationSeverity.UPDATE) targetVersionName.trim() else "",
        targetVersionCode = if (severity == RemoteNotificationSeverity.UPDATE) {
            targetVersionCodeText.toIntOrNull()?.coerceIn(0, 1_000_000) ?: 0
        } else {
            0
        },
        hideIfUpToDate = hideIfUpToDate,
    )

    fun resetForm() {
        title = ""
        message = ""
        updateDetails = ""
        ctaLabel = ""
        ctaTarget = ""
        repeatCount = 1
    }

    pendingConfirmCampaign?.let { confirm ->
        val destText = if (confirm.isDirect) {
            "@${confirm.targetUserHandle.ifBlank { confirm.targetUserId.take(8) }}"
        } else {
            confirm.audience.label
        }
        StyledAlertDialog(
            onDismissRequest = { pendingConfirmCampaign = null },
            title = { Text("Confirmar envío") },
            text = {
                Text(
                    buildString {
                        append("Se enviará en tiempo real a: $destText.\n")
                        if (confirm.repeatCount > 1) {
                            append("Ráfaga controlada: ${confirm.repeatCount} envíos cada ${confirm.repeatIntervalMs / 1000L}s.\n")
                        }
                        if (confirm.allowInFullscreenPlayer) {
                            append("Se mostrará también dentro del reproductor en pantalla completa.\n")
                        }
                        if (confirm.severity == RemoteNotificationSeverity.UPDATE && confirm.hideIfUpToDate && confirm.targetVersionName.isNotBlank()) {
                            append("Se ocultará automáticamente a usuarios con v${confirm.targetVersionName.removePrefix("v")} o superior.")
                        }
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmCampaign = null
                        onSend(confirm, ::resetForm)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KoriPalette.BadgeAmber,
                        contentColor = presetTheme.onPrimaryAccent,
                    ),
                ) {
                    Text("Enviar ahora", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmCampaign = null }) { Text("Cancelar") }
            },
        )
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_notification_composer"),
        shape = RoundedCornerShape(22.dp),
        borderColor = KoriPalette.BadgeAmber.copy(alpha = 0.45f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Quick templates
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickNotificationTemplates.forEach { tpl ->
                    EventFilterChip(
                        label = tpl.label,
                        selected = false,
                        accent = presetTheme.primaryAccent,
                    ) {
                        title = tpl.title
                        message = tpl.message
                        updateDetails = tpl.details
                        severity = tpl.severity
                        stylePreset = tpl.style
                        ctaType = tpl.ctaType
                        ctaLabel = tpl.ctaLabel
                        allowInFullscreenPlayer = tpl.allowPlayer
                    }
                }
            }

            // Audience selector
            Text("Destinatarios", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NotificationAudience.entries.forEach { aud ->
                    EventFilterChip(
                        label = aud.label,
                        selected = audience == aud,
                        accent = KoriPalette.BadgeAmber,
                    ) {
                        audience = aud
                    }
                }
            }

            // Specific user picker
            AnimatedVisibility(
                visible = audience == NotificationAudience.SPECIFIC_USER,
                enter = fadeIn(tween(160)) + expandVertically(tween(200)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = userSearch,
                        onValueChange = { if (it.length <= 40) userSearch = it },
                        label = { Text("Buscar por @handle, nombre o UID") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_notif_user_search"),
                        shape = RoundedCornerShape(14.dp),
                        colors = adminInputColors(),
                    )
                    selectedUser?.let { picked ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = KoriPalette.BadgeEmerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, KoriPalette.BadgeEmerald.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = "Seleccionado: ${picked.username} (@${picked.handleLower.ifBlank { picked.userId.take(8) }})",
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.BadgeEmerald,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        filteredUsers.forEach { user ->
                            val label = user.handleLower.ifBlank { user.username }.take(18)
                            EventFilterChip(
                                label = "@$label",
                                selected = selectedUser?.userId == user.userId,
                                accent = KoriPalette.BadgeCyan,
                            ) {
                                selectedUser = user
                            }
                        }
                    }
                }
            }

            // Severity / type
            Text("Tipo de notificación", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RemoteNotificationSeverity.entries.forEach { sev ->
                    EventFilterChip(
                        label = sev.label,
                        selected = severity == sev,
                        accent = notificationSeverityColor(sev),
                    ) {
                        severity = sev
                    }
                }
            }

            // Style preset
            Text("Estilo visual", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NotificationStylePreset.entries.forEach { preset ->
                    EventFilterChip(
                        label = preset.label,
                        selected = stylePreset == preset,
                        accent = presetTheme.primaryAccent,
                    ) {
                        stylePreset = preset
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 80) title = it },
                label = { Text("Título (opcional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_notif_title_input"),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )

            OutlinedTextField(
                value = message,
                onValueChange = { if (it.length <= 300) message = it },
                label = { Text("Mensaje principal") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_notif_message_input"),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )

            // Update-specific fields
            AnimatedVisibility(
                visible = severity == RemoteNotificationSeverity.UPDATE,
                enter = fadeIn(tween(160)) + expandVertically(tween(200)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = KoriPalette.BadgeCyan, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Control de versión (actual: v${BuildConfig.VERSION_NAME} / ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.BadgeCyan,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetVersionName,
                            onValueChange = { if (it.length <= 24) targetVersionName = it },
                            label = { Text("Versión (ej. 19.3)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = adminInputColors(),
                        )
                        OutlinedTextField(
                            value = targetVersionCodeText,
                            onValueChange = { raw ->
                                if (raw.all { it.isDigit() } && raw.length <= 6) targetVersionCodeText = raw
                            },
                            label = { Text("Código (opcional)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = adminInputColors(),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Ocultar si el usuario ya tiene esa versión",
                            style = MaterialTheme.typography.labelMedium,
                            color = KoriPalette.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        StyledSwitch(checked = hideIfUpToDate, onCheckedChange = { hideIfUpToDate = it })
                    }
                    OutlinedTextField(
                        value = updateDetails,
                        onValueChange = { if (it.length <= 280) updateDetails = it },
                        label = { Text("Contenido breve de la actualización") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = adminInputColors(),
                    )
                }
            }

            // Duration & Fullscreen player opt-in
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (persistent) "Duración: Persistente (hasta cerrar)" else "Duración en pantalla: ${durationSeconds.roundToInt()}s",
                    style = MaterialTheme.typography.labelLarge,
                    color = KoriPalette.TextPrimary,
                )
            }
            if (!persistent) {
                Slider(
                    value = durationSeconds,
                    onValueChange = { durationSeconds = it },
                    valueRange = 2f..30f,
                    steps = 27,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Mantener hasta que el usuario cierre", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                StyledSwitch(checked = persistent, onCheckedChange = { persistent = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Mostrar dentro del reproductor",
                        style = MaterialTheme.typography.labelMedium,
                        color = KoriPalette.TextPrimary,
                    )
                    Text(
                        text = "Se muestra en pantalla completa. En modo PiP queda pausada.",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextSecondary,
                    )
                }
                StyledSwitch(
                    checked = allowInFullscreenPlayer,
                    onCheckedChange = { allowInFullscreenPlayer = it },
                    modifier = Modifier.testTag("admin_notif_fullscreen_switch"),
                )
            }

            // Executable CTA
            Text("Acción ejecutable (CTA)", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NotificationCtaType.entries.forEach { opt ->
                    EventFilterChip(opt.label, ctaType == opt, presetTheme.primaryAccent) { ctaType = opt }
                }
            }
            if (ctaType != NotificationCtaType.NONE) {
                OutlinedTextField(
                    value = ctaLabel,
                    onValueChange = { if (it.length <= 28) ctaLabel = it },
                    label = { Text("Texto del botón (ej. Abrir, Actualizar)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
            }
            if (ctaType == NotificationCtaType.EXTERNAL_URL) {
                OutlinedTextField(
                    value = ctaTarget,
                    onValueChange = { if (it.length <= 400) ctaTarget = it },
                    label = { Text("Enlace destino (https://)") },
                    isError = externalUrlInvalid,
                    supportingText = if (externalUrlInvalid) {
                        { Text("Debe ser una URL pública https:// válida.", color = KoriPalette.ErrorRed) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_notif_cta_target_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
            } else if (ctaType == NotificationCtaType.ANIME) {
                OutlinedTextField(
                    value = ctaTarget,
                    onValueChange = { if (it.length <= 160) ctaTarget = it },
                    label = { Text("Slug del anime") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
            }

            // Controlled burst section
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = presetTheme.glassSurfaceElevated.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, presetTheme.glassBorder),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Ráfaga controlada (máx. ${RemoteNotificationCampaign.MAX_REPEAT_COUNT} envíos)",
                        style = MaterialTheme.typography.labelLarge,
                        color = KoriPalette.BadgeAmber,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..RemoteNotificationCampaign.MAX_REPEAT_COUNT).forEach { count ->
                            EventFilterChip(
                                label = "x$count",
                                selected = repeatCount == count,
                                accent = KoriPalette.BadgeAmber,
                            ) { repeatCount = count }
                        }
                    }
                    if (repeatCount > 1) {
                        Text(
                            text = "Pausa entre repeticiones: ${repeatIntervalSec.roundToInt()}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                        )
                        Slider(
                            value = repeatIntervalSec,
                            onValueChange = { repeatIntervalSec = it },
                            valueRange = 3f..30f,
                            steps = 26,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            errorMsg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed) }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onPreview(buildCampaign()) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_notif_preview_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Probar aquí")
                }

                Button(
                    onClick = {
                        if (message.trim().isEmpty()) {
                            errorMsg = "Escribe el mensaje principal de la notificación."
                            return@Button
                        }
                        if (audience == NotificationAudience.SPECIFIC_USER && selectedUser == null) {
                            errorMsg = "Selecciona un usuario registrado de la lista."
                            return@Button
                        }
                        if (ctaType == NotificationCtaType.EXTERNAL_URL && UrlSecurity.validatePublicHttpsUrl(ctaTarget) == null) {
                            errorMsg = "El enlace del botón debe ser una URL pública https:// válida."
                            return@Button
                        }
                        if (ctaType == NotificationCtaType.ANIME && UrlSecurity.sanitizeSlug(ctaTarget) == null) {
                            errorMsg = "Indica un slug de anime válido."
                            return@Button
                        }
                        errorMsg = null
                        val built = buildCampaign()
                        if (built.repeatCount > 1 || built.audience != NotificationAudience.SPECIFIC_USER) {
                            pendingConfirmCampaign = built
                        } else {
                            onSend(built, ::resetForm)
                        }
                    },
                    enabled = !busy && cooldownRemainingSec == 0,
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_notif_send_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KoriPalette.BadgeAmber,
                        contentColor = presetTheme.onPrimaryAccent,
                    ),
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (cooldownRemainingSec > 0) "Espera ${cooldownRemainingSec}s" else "Enviar",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationHistoryCard(
    campaign: RemoteNotificationCampaign,
    status: NotificationCampaignStatus,
    busy: Boolean,
    onStop: () -> Unit,
    onDelete: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val presetTheme = LocalArcticTheme.current
    val statusColor = when (status) {
        NotificationCampaignStatus.ACTIVE -> KoriPalette.BadgeEmerald
        NotificationCampaignStatus.SCHEDULED -> KoriPalette.BadgeCyan
        NotificationCampaignStatus.STOPPED -> KoriPalette.BadgeAmber
        NotificationCampaignStatus.EXPIRED -> KoriPalette.ErrorRed
    }
    var confirmDelete by remember(campaign.notificationId) { mutableStateOf(false) }

    if (confirmDelete) {
        StyledAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminar campaña") },
            text = { Text("¿Eliminar esta notificación del historial y detener cualquier envío pendiente?") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.ErrorRed),
                ) {
                    Text("Eliminar", color = KoriPalette.TextPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") }
            },
        )
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_notif_history_${campaign.notificationId}"),
        shape = RoundedCornerShape(18.dp),
        borderColor = if (status == NotificationCampaignStatus.ACTIVE) {
            statusColor.copy(alpha = 0.45f)
        } else {
            presetTheme.glassBorder
        },
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BadgeTag(status.label, statusColor)
                    BadgeTag(campaign.severity.label, notificationSeverityColor(campaign.severity))
                    if (campaign.repeatCount > 1) {
                        BadgeTag("x${campaign.repeatCount}", KoriPalette.BadgeAmber)
                    }
                    if (campaign.allowInFullscreenPlayer) {
                        BadgeTag("Player", KoriPalette.BadgeCyan)
                    }
                }
                Row {
                    if (status == NotificationCampaignStatus.ACTIVE || status == NotificationCampaignStatus.SCHEDULED) {
                        IconButton(onClick = onStop, enabled = !busy) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = "Detener campaña",
                                tint = KoriPalette.BadgeAmber,
                            )
                        }
                    }
                    IconButton(onClick = { confirmDelete = true }, enabled = !busy) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar campaña",
                            tint = KoriPalette.ErrorRed,
                        )
                    }
                }
            }

            if (campaign.title.isNotBlank()) {
                Text(
                    text = campaign.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = KoriPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = campaign.message,
                style = MaterialTheme.typography.bodySmall,
                color = KoriPalette.TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    val dest = if (campaign.isDirect) {
                        "@${campaign.targetUserHandle.ifBlank { campaign.targetUserId.take(8) }}"
                    } else {
                        campaign.audience.label
                    }
                    append("Para: $dest")
                    append(" • ${campaign.stylePreset.label}")
                    if (campaign.persistent) {
                        append(" • Persistente")
                    } else {
                        append(" • ${campaign.durationMs / 1000L}s")
                    }
                    if (campaign.createdAtMs > 0L) {
                        append(" • ${SimpleDateFormat("dd MMM HH:mm", locale).format(Date(campaign.createdAtMs))}")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun notificationSeverityColor(severity: RemoteNotificationSeverity): Color = when (severity) {
    RemoteNotificationSeverity.INFO -> KoriPalette.BadgeCyan
    RemoteNotificationSeverity.SUCCESS -> KoriPalette.BadgeEmerald
    RemoteNotificationSeverity.WARNING -> KoriPalette.BadgeAmber
    RemoteNotificationSeverity.ERROR -> KoriPalette.ErrorRed
    RemoteNotificationSeverity.UPDATE -> KoriPalette.BadgeCyan
}
