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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.network.UrlSecurity
import com.example.domain.model.AppVersionMatcher
import com.example.domain.model.EventCtaType
import com.example.domain.model.EventDisplayLocation
import com.example.domain.model.EventOperationalStatus
import com.example.domain.model.EventTargetAudience
import com.example.domain.model.EventType
import com.example.domain.model.GlobalEventAnnouncement
import com.example.ui.components.GlobalEventsBannerStrip
import com.example.ui.components.parseHexColorOrFallback
import com.example.ui.screens.profile.ColorSwatchPickerRow
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import com.example.ui.theme.StyledAlertDialog
import com.example.ui.theme.StyledSwitch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val EventBadgeOptions = listOf("Evento", "Actualización", "Drop", "Promo", "Aviso", "Torneo")
private val MirrorLabelPresets = listOf("MediaFire", "Drive", "MEGA", "Mirror")
private const val HOUR_MS = 60L * 60L * 1000L
private const val DAY_MS = 24L * HOUR_MS

private data class EventTemplate(
    val label: String,
    val title: String,
    val message: String,
    val badge: String,
    val type: EventType,
    val accentHex: String,
    val locations: Set<EventDisplayLocation>,
)

private val QuickEventTemplates = listOf(
    EventTemplate(
        label = "Actualización",
        title = "Nueva versión disponible",
        message = "Mejoras de rendimiento, reproducción y notificaciones en tiempo real.",
        badge = "Actualización",
        type = EventType.UPDATE,
        accentHex = "#33C9FF",
        locations = setOf(EventDisplayLocation.HOME, EventDisplayLocation.PROFILE),
    ),
    EventTemplate(
        label = "Drop de Tienda",
        title = "Drop de Tienda",
        message = "Nuevos marcos y banners limitados disponibles en Tienda.",
        badge = "Drop",
        type = EventType.ANNOUNCEMENT,
        accentHex = "#A77BFF",
        locations = setOf(EventDisplayLocation.STORE, EventDisplayLocation.PROFILE),
    ),
    EventTemplate(
        label = "Bono de Puntos",
        title = "Bono de Puntos",
        message = "Mira episodios hoy y revisa tus recompensas acumuladas.",
        badge = "Promo",
        type = EventType.ANNOUNCEMENT,
        accentHex = "#F59E0B",
        locations = setOf(EventDisplayLocation.HOME, EventDisplayLocation.PROFILE),
    ),
    EventTemplate(
        label = "Aviso global",
        title = "Aviso de Plataforma",
        message = "Mantenimiento breve completado. La sincronización está activa.",
        badge = "Aviso",
        type = EventType.ANNOUNCEMENT,
        accentHex = "#10B981",
        locations = setOf(EventDisplayLocation.HOME, EventDisplayLocation.PROFILE, EventDisplayLocation.SEARCH),
    ),
)

fun LazyListScope.adminEventsTabItems(
    events: List<GlobalEventAnnouncement>,
    activeNotificationsCount: Int,
    busy: Boolean,
    editingEvent: GlobalEventAnnouncement?,
    onOpenNotifications: () -> Unit,
    onEditEvent: (GlobalEventAnnouncement?) -> Unit,
    onDuplicateEvent: (GlobalEventAnnouncement) -> Unit,
    onSaveEvent: (GlobalEventAnnouncement) -> Unit,
    onToggleActive: (GlobalEventAnnouncement) -> Unit,
    onTogglePinned: (GlobalEventAnnouncement) -> Unit,
    onDeleteEvent: (String) -> Unit,
) {
    item(key = "admin_events_open_notifications") {
        NotificationsEntryCard(
            activeNotificationsCount = activeNotificationsCount,
            onClick = onOpenNotifications,
        )
    }

    item(key = "admin_event_composer") {
        AdminEventComposerCard(
            editingEvent = editingEvent,
            busy = busy,
            onSaveEvent = onSaveEvent,
            onCancelEdit = { onEditEvent(null) },
        )
    }

    item(key = "admin_events_list_root") {
        AdminEventsFilteredList(
            events = events,
            busy = busy,
            onEditEvent = onEditEvent,
            onDuplicateEvent = onDuplicateEvent,
            onToggleActive = onToggleActive,
            onTogglePinned = onTogglePinned,
            onDeleteEvent = onDeleteEvent,
        )
    }
}

@Composable
private fun NotificationsEntryCard(
    activeNotificationsCount: Int,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("admin_open_notifications_button"),
        shape = RoundedCornerShape(20.dp),
        borderColor = KoriPalette.BadgeAmber.copy(alpha = 0.55f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(14.dp),
                color = KoriPalette.BadgeAmber.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, KoriPalette.BadgeAmber.copy(alpha = 0.45f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = KoriPalette.BadgeAmber,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Notificaciones en tiempo real",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = KoriPalette.TextPrimary,
                    )
                    if (activeNotificationsCount > 0) {
                        BadgeTag("$activeNotificationsCount activas", KoriPalette.BadgeEmerald)
                    }
                }
                Text(
                    text = "Envía avisos inmediatos, ráfagas controladas, estilos y alertas al reproductor.",
                    style = MaterialTheme.typography.labelSmall,
                    color = KoriPalette.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Abrir notificaciones",
                tint = presetTheme.primaryAccent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun AdminEventsFilteredList(
    events: List<GlobalEventAnnouncement>,
    busy: Boolean,
    onEditEvent: (GlobalEventAnnouncement) -> Unit,
    onDuplicateEvent: (GlobalEventAnnouncement) -> Unit,
    onToggleActive: (GlobalEventAnnouncement) -> Unit,
    onTogglePinned: (GlobalEventAnnouncement) -> Unit,
    onDeleteEvent: (String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var selectedFilter by remember { mutableStateOf<EventOperationalStatus?>(null) }
    var onlyUpdates by remember { mutableStateOf(false) }
    val nowMs = remember(events) { System.currentTimeMillis() }

    val filtered = remember(events, selectedFilter, onlyUpdates, nowMs) {
        events.filter { evt ->
            val statusOk = selectedFilter == null || evt.operationalStatusAt(nowMs) == selectedFilter
            val typeOk = !onlyUpdates || evt.eventType == EventType.UPDATE
            statusOk && typeOk
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Eventos globales (${filtered.size})",
                style = MaterialTheme.typography.titleMedium,
                color = KoriPalette.TextPrimary,
            )
            Text(
                text = "${events.count { it.operationalStatusAt(nowMs) == EventOperationalStatus.ACTIVE_NOW }} activos",
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.BadgeEmerald,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EventFilterChip("Todos (${events.size})", selectedFilter == null && !onlyUpdates, presetTheme.primaryAccent) {
                selectedFilter = null
                onlyUpdates = false
            }
            EventFilterChip(
                label = "Actualizaciones (${events.count { it.eventType == EventType.UPDATE }})",
                selected = onlyUpdates,
                accent = KoriPalette.BadgeCyan,
            ) {
                onlyUpdates = !onlyUpdates
            }
            EventOperationalStatus.entries.forEach { status ->
                val count = events.count { it.operationalStatusAt(nowMs) == status }
                EventFilterChip(
                    label = "${status.label} ($count)",
                    selected = selectedFilter == status,
                    accent = eventStatusColor(status),
                ) {
                    selectedFilter = if (selectedFilter == status) null else status
                }
            }
        }

        if (filtered.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = if (events.isEmpty()) {
                        "Aún no hay eventos o actualizaciones publicadas."
                    } else {
                        "No hay eventos que coincidan con el filtro seleccionado."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        } else {
            filtered.forEach { event ->
                var confirmDelete by remember(event.eventId) { mutableStateOf(false) }
                if (confirmDelete) {
                    StyledAlertDialog(
                        onDismissRequest = { confirmDelete = false },
                        title = { Text("Eliminar evento") },
                        text = { Text("¿Eliminar el evento \"${event.title}\"?") },
                        confirmButton = {
                            Button(
                                onClick = {
                                    confirmDelete = false
                                    onDeleteEvent(event.eventId)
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
                AdminEventRowCard(
                    event = event,
                    status = event.operationalStatusAt(nowMs),
                    busy = busy,
                    onEdit = { onEditEvent(event) },
                    onDuplicate = { onDuplicateEvent(event) },
                    onToggleActive = { onToggleActive(event) },
                    onTogglePinned = { onTogglePinned(event) },
                    onDelete = { confirmDelete = true },
                )
            }
        }
    }
}

@Composable
internal fun EventFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) accent else presetTheme.glassBorder),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else KoriPalette.TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminEventComposerCard(
    editingEvent: GlobalEventAnnouncement?,
    busy: Boolean,
    onSaveEvent: (GlobalEventAnnouncement) -> Unit,
    onCancelEdit: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var eventType by remember(editingEvent) { mutableStateOf(editingEvent?.eventType ?: EventType.ANNOUNCEMENT) }
    var title by remember(editingEvent) { mutableStateOf(editingEvent?.title.orEmpty()) }
    var message by remember(editingEvent) { mutableStateOf(editingEvent?.message.orEmpty()) }
    var badgeLabel by remember(editingEvent) { mutableStateOf(editingEvent?.badgeLabel ?: "Evento") }
    var accentHex by remember(editingEvent) { mutableStateOf(editingEvent?.accentColorHex ?: "#33C9FF") }
    var bonusHintText by remember(editingEvent) {
        mutableStateOf(if (editingEvent != null && editingEvent.bonusPointsHint > 0) editingEvent.bonusPointsHint.toString() else "")
    }
    var priorityText by remember(editingEvent) { mutableStateOf((editingEvent?.priority ?: 0).toString()) }
    var audience by remember(editingEvent) { mutableStateOf(editingEvent?.targetAudience ?: EventTargetAudience.ALL) }
    var displayLocations by remember(editingEvent) {
        mutableStateOf(editingEvent?.effectiveLocations() ?: EventDisplayLocation.defaultLocations)
    }
    var targetVersionName by remember(editingEvent) { mutableStateOf(editingEvent?.targetVersionName.orEmpty()) }
    var targetVersionCodeText by remember(editingEvent) {
        mutableStateOf(if (editingEvent != null && editingEvent.targetVersionCode > 0) editingEvent.targetVersionCode.toString() else "")
    }
    var hideIfUpToDate by remember(editingEvent) { mutableStateOf(editingEvent?.hideIfUpToDate ?: true) }
    var githubUrl by remember(editingEvent) { mutableStateOf(editingEvent?.githubUrl.orEmpty()) }
    var secondaryCtaLabel by remember(editingEvent) { mutableStateOf(editingEvent?.secondaryCtaLabel.orEmpty()) }
    var secondaryCtaUrl by remember(editingEvent) { mutableStateOf(editingEvent?.secondaryCtaUrl.orEmpty()) }
    var ctaType by remember(editingEvent) { mutableStateOf(editingEvent?.ctaType ?: EventCtaType.NONE) }
    var ctaTarget by remember(editingEvent) { mutableStateOf(editingEvent?.ctaTarget.orEmpty()) }
    var startsAtMs by remember(editingEvent) { mutableStateOf(editingEvent?.startsAtMs ?: 0L) }
    var endsAtMs by remember(editingEvent) { mutableStateOf(editingEvent?.endsAtMs ?: 0L) }
    var active by remember(editingEvent) { mutableStateOf(editingEvent?.active ?: true) }
    var pinned by remember(editingEvent) { mutableStateOf(editingEvent?.pinned ?: true) }
    var simulateUpToDate by remember { mutableStateOf(false) }
    var errorMsg by remember(editingEvent) { mutableStateOf<String?>(null) }

    val parsedVersionCode = targetVersionCodeText.toIntOrNull()?.coerceIn(0, 1_000_000) ?: 0
    val previewEvent = remember(
        editingEvent, eventType, title, message, badgeLabel, accentHex, bonusHintText, priorityText,
        audience, displayLocations, targetVersionName, parsedVersionCode, hideIfUpToDate,
        githubUrl, secondaryCtaLabel, secondaryCtaUrl, ctaType, ctaTarget, startsAtMs, endsAtMs, active, pinned,
    ) {
        GlobalEventAnnouncement(
            eventId = editingEvent?.eventId ?: "preview",
            eventType = eventType,
            title = title.ifBlank {
                if (eventType == EventType.UPDATE) "Nueva versión disponible" else "Título de vista previa"
            },
            message = message.ifBlank {
                if (eventType == EventType.UPDATE) {
                    "Descarga la última versión desde GitHub o el enlace alternativo."
                } else {
                    "Así verán los usuarios este anuncio en las secciones elegidas."
                }
            },
            badgeLabel = badgeLabel,
            accentColorHex = accentHex,
            bonusPointsHint = bonusHintText.toIntOrNull()?.coerceIn(0, 100_000) ?: 0,
            priority = priorityText.toIntOrNull()?.coerceIn(0, 100) ?: 0,
            targetAudience = audience,
            displayLocations = displayLocations,
            targetVersionName = targetVersionName.trim(),
            targetVersionCode = parsedVersionCode,
            hideIfUpToDate = hideIfUpToDate,
            githubUrl = githubUrl.trim(),
            secondaryCtaLabel = secondaryCtaLabel.trim(),
            secondaryCtaUrl = secondaryCtaUrl.trim(),
            ctaType = ctaType,
            ctaTarget = ctaTarget.trim(),
            startsAtMs = startsAtMs,
            endsAtMs = endsAtMs,
            active = active,
            pinned = pinned,
        )
    }

    val githubInvalid = githubUrl.isNotBlank() && UrlSecurity.validatePublicHttpsUrl(githubUrl) == null
    val secondaryInvalid = secondaryCtaUrl.isNotBlank() && UrlSecurity.validatePublicHttpsUrl(secondaryCtaUrl) == null
    val externalCtaInvalid = ctaType == EventCtaType.EXTERNAL_URL &&
        ctaTarget.isNotBlank() && UrlSecurity.validatePublicHttpsUrl(ctaTarget) == null

    val isCurrentDeviceUpToDate = remember(targetVersionName, parsedVersionCode) {
        (targetVersionName.isNotBlank() || parsedVersionCode > 0) &&
            AppVersionMatcher.isDeviceUpToDate(
                installedVersionName = BuildConfig.VERSION_NAME,
                installedVersionCode = BuildConfig.VERSION_CODE,
                targetVersionName = targetVersionName,
                targetVersionCode = parsedVersionCode,
            )
    }

    val previewHiddenForUpToDate = eventType == EventType.UPDATE &&
        hideIfUpToDate && simulateUpToDate

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_event_composer_card"),
        shape = RoundedCornerShape(22.dp),
        borderColor = if (eventType == EventType.UPDATE) {
            KoriPalette.BadgeCyan.copy(alpha = 0.55f)
        } else {
            presetTheme.primaryAccent.copy(alpha = 0.4f)
        },
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (eventType == EventType.UPDATE) Icons.Rounded.SystemUpdate else Icons.Rounded.Campaign,
                    contentDescription = null,
                    tint = if (eventType == EventType.UPDATE) KoriPalette.BadgeCyan else presetTheme.primaryAccent,
                )
                Text(
                    text = when {
                        editingEvent != null -> "Editar evento"
                        eventType == EventType.UPDATE -> "Publicar actualización"
                        else -> "Publicar evento o anuncio"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = KoriPalette.TextPrimary,
                )
            }

            // Event type segmented selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EventType.entries.forEach { type ->
                    val selected = eventType == type
                    val accent = if (type == EventType.UPDATE) KoriPalette.BadgeCyan else presetTheme.primaryAccent
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                eventType = type
                                if (type == EventType.UPDATE && badgeLabel == "Evento") {
                                    badgeLabel = "Actualización"
                                } else if (type == EventType.ANNOUNCEMENT && badgeLabel == "Actualización") {
                                    badgeLabel = "Evento"
                                }
                            }
                            .testTag("admin_event_type_${type.name.lowercase()}"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) accent.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) accent else presetTheme.glassBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (type == EventType.UPDATE) Icons.Rounded.SystemUpdate else Icons.Rounded.Campaign,
                                contentDescription = null,
                                tint = if (selected) accent else KoriPalette.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else KoriPalette.TextSecondary,
                            )
                        }
                    }
                }
            }

            // Editable templates (replaces static "Publicar x3" demo burst)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickEventTemplates.forEach { tpl ->
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                eventType = tpl.type
                                title = tpl.title
                                message = tpl.message
                                badgeLabel = tpl.badge
                                accentHex = tpl.accentHex
                                displayLocations = tpl.locations
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = presetTheme.glassSurfaceElevated,
                        border = BorderStroke(1.dp, presetTheme.glassBorder),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(tpl.label, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextPrimary)
                        }
                    }
                }
            }

            // Update-specific fields (version detection + GitHub + editable mirror)
            AnimatedVisibility(
                visible = eventType == EventType.UPDATE,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = KoriPalette.BadgeCyan.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, KoriPalette.BadgeCyan.copy(alpha = 0.35f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Versión instalada en este dispositivo: v${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = KoriPalette.BadgeCyan,
                            )
                            if (targetVersionName.isNotBlank() || parsedVersionCode > 0) {
                                Text(
                                    text = if (isCurrentDeviceUpToDate) {
                                        "Este dispositivo ya tiene esa versión o una superior."
                                    } else {
                                        "Este dispositivo verá la actualización como disponible."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCurrentDeviceUpToDate) KoriPalette.BadgeEmerald else KoriPalette.BadgeAmber,
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = targetVersionName,
                            onValueChange = { if (it.length <= 24) targetVersionName = it },
                            label = { Text("Versión (ej. 19.3)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_event_version_name_input"),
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
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_event_version_code_input"),
                            shape = RoundedCornerShape(14.dp),
                            colors = adminInputColors(),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Ocultar a usuarios ya actualizados",
                                style = MaterialTheme.typography.labelMedium,
                                color = KoriPalette.TextPrimary,
                            )
                            Text(
                                text = if (hideIfUpToDate) {
                                    "Solo se mostrará a versiones anteriores."
                                } else {
                                    "Visible incluso para quienes ya tienen esta versión."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextSecondary,
                            )
                        }
                        StyledSwitch(
                            checked = hideIfUpToDate,
                            onCheckedChange = { hideIfUpToDate = it },
                            modifier = Modifier.testTag("admin_event_hide_up_to_date_switch"),
                        )
                    }

                    OutlinedTextField(
                        value = githubUrl,
                        onValueChange = { if (it.length <= 400) githubUrl = it },
                        label = { Text("Enlace de GitHub (https://)") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_github_mark),
                                contentDescription = null,
                                tint = KoriPalette.TextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        isError = githubInvalid,
                        supportingText = if (githubInvalid) {
                            { Text("Debe ser una URL pública https:// válida.", color = KoriPalette.ErrorRed) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_event_github_url_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = adminInputColors(),
                    )

                    Text(
                        text = "Segundo botón de descarga (editable)",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.TextSecondary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MirrorLabelPresets.forEach { preset ->
                            EventFilterChip(
                                label = preset,
                                selected = secondaryCtaLabel.equals(preset, ignoreCase = true),
                                accent = KoriPalette.BadgeCyan,
                            ) {
                                secondaryCtaLabel = preset
                            }
                        }
                    }

                    OutlinedTextField(
                        value = secondaryCtaLabel,
                        onValueChange = { if (it.length <= 24) secondaryCtaLabel = it },
                        label = { Text("Nombre del 2.º botón") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_event_secondary_label_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = adminInputColors(),
                    )

                    OutlinedTextField(
                        value = secondaryCtaUrl,
                        onValueChange = { if (it.length <= 400) secondaryCtaUrl = it },
                        label = { Text("Enlace del 2.º botón (https://)") },
                        isError = secondaryInvalid,
                        supportingText = if (secondaryInvalid) {
                            { Text("Debe ser una URL pública https:// válida.", color = KoriPalette.ErrorRed) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_event_secondary_url_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = adminInputColors(),
                    )
                }
            }

            // Badge selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EventBadgeOptions.forEach { badge ->
                    val selected = badgeLabel == badge
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { badgeLabel = badge },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextSecondary,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 80) title = it },
                label = { Text("Título del anuncio") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_event_title_input"),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )

            OutlinedTextField(
                value = message,
                onValueChange = { if (it.length <= 280) message = it },
                label = { Text("Mensaje visible para la audiencia") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_event_message_input"),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )

            // Display locations multi-select
            Text("Dónde mostrar este evento", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EventDisplayLocation.entries.forEach { loc ->
                    val selected = loc in displayLocations
                    EventFilterChip(
                        label = loc.label,
                        selected = selected,
                        accent = presetTheme.primaryAccent,
                    ) {
                        displayLocations = if (selected) {
                            if (displayLocations.size > 1) displayLocations - loc else displayLocations
                        } else {
                            displayLocations + loc
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = bonusHintText,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 6) bonusHintText = raw },
                    label = { Text("Insignia pts") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
                OutlinedTextField(
                    value = priorityText,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 3) priorityText = raw },
                    label = { Text("Prioridad (0-100)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_event_priority_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
            }

            // Audience selector
            Text("Audiencia", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EventTargetAudience.entries.forEach { aud ->
                    val selected = audience == aud
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { audience = aud },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) presetTheme.primaryAccent else presetTheme.glassBorder),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Text(
                                text = aud.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // CTA selector (for announcements or extra CTA alongside update buttons)
            Text("Acción principal del banner (CTA)", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EventCtaType.entries.forEach { opt ->
                    EventFilterChip(opt.label, ctaType == opt, presetTheme.primaryAccent) { ctaType = opt }
                }
            }
            if (ctaType == EventCtaType.ANIME) {
                OutlinedTextField(
                    value = ctaTarget,
                    onValueChange = { if (it.length <= 120) ctaTarget = it },
                    label = { Text("Slug del anime destino") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_event_cta_target_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
            } else if (ctaType == EventCtaType.EXTERNAL_URL) {
                OutlinedTextField(
                    value = ctaTarget,
                    onValueChange = { if (it.length <= 400) ctaTarget = it },
                    label = { Text("Enlace destino (https://)") },
                    isError = externalCtaInvalid,
                    supportingText = if (externalCtaInvalid) {
                        { Text("Solo enlaces públicos https:// válidos.", color = KoriPalette.ErrorRed) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_event_cta_target_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
            }

            // Schedule controls
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = presetTheme.primaryAccent, modifier = Modifier.size(16.dp))
                Text("Programación horaria", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            }
            Text(
                text = "Inicio: ${formatScheduleMs(startsAtMs, "Inmediato")} • Fin: ${formatScheduleMs(endsAtMs, "Sin vencimiento")}",
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val now = System.currentTimeMillis()
                listOf(
                    "Ahora / Sin fin" to (0L to 0L),
                    "24 h desde ahora" to (0L to now + DAY_MS),
                    "7 días" to (0L to now + 7L * DAY_MS),
                    "En 1 h · dura 24 h" to (now + HOUR_MS to now + 25L * HOUR_MS),
                    "Mañana · dura 3 d" to (now + DAY_MS to now + 4L * DAY_MS),
                ).forEach { (label, range) ->
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                startsAtMs = range.first
                                endsAtMs = range.second
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = presetTheme.glassSurfaceElevated,
                        border = BorderStroke(1.dp, presetTheme.glassBorder),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextPrimary)
                        }
                    }
                }
            }

            ColorSwatchPickerRow(label = "Color del banner", selectedHex = accentHex, onSelectHex = { accentHex = it })

            // Live preview with Update version simulation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Vista previa en vivo", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
                if (eventType == EventType.UPDATE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EventFilterChip("Usuario antiguo", !simulateUpToDate, KoriPalette.BadgeAmber) {
                            simulateUpToDate = false
                        }
                        EventFilterChip("Actualizado", simulateUpToDate, KoriPalette.BadgeEmerald) {
                            simulateUpToDate = true
                        }
                    }
                }
            }

            if (previewHiddenForUpToDate) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = KoriPalette.BadgeEmerald.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, KoriPalette.BadgeEmerald.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = "Oculto automáticamente para usuarios que ya tienen v${targetVersionName.ifBlank { BuildConfig.VERSION_NAME }} o superior.",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.BadgeEmerald,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                GlobalEventsBannerStrip(
                    events = listOf(previewEvent),
                    maxItems = 1,
                    ignoreScheduleFilter = true,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Activo (habilitado)", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                StyledSwitch(
                    checked = active,
                    onCheckedChange = { active = it },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Fijar arriba en las secciones elegidas", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                StyledSwitch(
                    checked = pinned,
                    onCheckedChange = { pinned = it },
                )
            }

            errorMsg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed) }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (editingEvent != null) {
                    OutlinedButton(
                        onClick = onCancelEdit,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Cancelar", color = KoriPalette.TextSecondary)
                    }
                }
                Button(
                    onClick = {
                        if (title.trim().length < 2) {
                            errorMsg = "Escribe un título de al menos 2 caracteres."
                            return@Button
                        }
                        if (message.trim().isEmpty()) {
                            errorMsg = "Escribe el mensaje del anuncio."
                            return@Button
                        }
                        if (endsAtMs > 0L && startsAtMs > 0L && endsAtMs <= startsAtMs) {
                            errorMsg = "La fecha de fin debe ser posterior a la fecha de inicio."
                            return@Button
                        }
                        if (ctaType == EventCtaType.ANIME && ctaTarget.trim().isEmpty()) {
                            errorMsg = "Indica el slug del anime para el botón CTA."
                            return@Button
                        }
                        if (ctaType == EventCtaType.EXTERNAL_URL && UrlSecurity.validatePublicHttpsUrl(ctaTarget) == null) {
                            errorMsg = "El enlace del botón CTA debe ser una URL pública https:// válida."
                            return@Button
                        }
                        if (eventType == EventType.UPDATE) {
                            if (targetVersionName.trim().isEmpty() && parsedVersionCode <= 0) {
                                errorMsg = "Indica la versión objetivo (por ejemplo 19.3) para la actualización."
                                return@Button
                            }
                            if (githubInvalid) {
                                errorMsg = "El enlace de GitHub debe ser una URL pública https:// válida."
                                return@Button
                            }
                            if (secondaryInvalid) {
                                errorMsg = "El enlace del segundo botón debe ser una URL pública https:// válida."
                                return@Button
                            }
                            if (githubUrl.isBlank() && secondaryCtaUrl.isBlank()) {
                                errorMsg = "Añade al menos un enlace (GitHub o descarga alternativa)."
                                return@Button
                            }
                        }
                        errorMsg = null
                        onSaveEvent(
                            previewEvent.copy(
                                eventId = editingEvent?.eventId.orEmpty(),
                                title = title.trim(),
                                message = message.trim(),
                            ),
                        )
                        if (editingEvent == null) {
                            title = ""
                            message = ""
                            bonusHintText = ""
                            ctaTarget = ""
                            targetVersionName = ""
                            targetVersionCodeText = ""
                            githubUrl = ""
                            secondaryCtaLabel = ""
                            secondaryCtaUrl = ""
                            startsAtMs = 0L
                            endsAtMs = 0L
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_publish_event_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (eventType == EventType.UPDATE) KoriPalette.BadgeCyan else presetTheme.primaryAccent,
                        contentColor = presetTheme.onPrimaryAccent,
                    ),
                ) {
                    Text(
                        text = when {
                            editingEvent != null -> "Guardar cambios"
                            eventType == EventType.UPDATE -> "Publicar actualización"
                            else -> "Publicar evento"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminEventRowCard(
    event: GlobalEventAnnouncement,
    status: EventOperationalStatus,
    busy: Boolean,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleActive: () -> Unit,
    onTogglePinned: () -> Unit,
    onDelete: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val accent = parseHexColorOrFallback(event.accentColorHex, presetTheme.primaryAccent)
    val statusAccent = eventStatusColor(status)
    val locsLabel = event.effectiveLocations().joinToString(", ") { it.label }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_event_row_${event.eventId}"),
        shape = RoundedCornerShape(18.dp),
        borderColor = if (status == EventOperationalStatus.ACTIVE_NOW) {
            accent.copy(alpha = 0.45f)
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
                    BadgeTag(
                        if (event.eventType == EventType.UPDATE) "Update" else event.badgeLabel,
                        if (event.eventType == EventType.UPDATE) KoriPalette.BadgeCyan else accent,
                    )
                    BadgeTag(status.label, statusAccent)
                    if (event.pinned) BadgeTag("Fijado", KoriPalette.BadgeAmber)
                }
                Row {
                    IconButton(onClick = onTogglePinned, enabled = !busy) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Fijar evento",
                            tint = if (event.pinned) KoriPalette.BadgeAmber else KoriPalette.TextMuted,
                        )
                    }
                    IconButton(onClick = onToggleActive, enabled = !busy) {
                        Icon(
                            imageVector = if (event.active) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = "Alternar visibilidad",
                            tint = if (event.active) KoriPalette.BadgeEmerald else KoriPalette.TextMuted,
                        )
                    }
                    IconButton(onClick = onDuplicate, enabled = !busy) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Duplicar evento",
                            tint = KoriPalette.TextSecondary,
                        )
                    }
                    IconButton(onClick = onEdit, enabled = !busy) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Editar evento",
                            tint = presetTheme.primaryAccent,
                        )
                    }
                    IconButton(onClick = onDelete, enabled = !busy) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar evento",
                            tint = KoriPalette.ErrorRed,
                        )
                    }
                }
            }
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = KoriPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = event.message,
                style = MaterialTheme.typography.bodySmall,
                color = KoriPalette.TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append("Audiencia: ${event.targetAudience.label}")
                    append(" • En: $locsLabel")
                    append(" • Prio: ${event.priority}")
                    if (event.eventType == EventType.UPDATE && event.targetVersionName.isNotBlank()) {
                        append(" • v${event.targetVersionName.removePrefix("v")}")
                        if (event.hideIfUpToDate) append(" (oculta al día)")
                    }
                    if (event.ctaType != EventCtaType.NONE) append(" • CTA: ${event.ctaType.label}")
                    if (event.startsAtMs > 0L || event.endsAtMs > 0L) {
                        append(" • ${formatScheduleMs(event.startsAtMs, "Ahora")} → ${formatScheduleMs(event.endsAtMs, "∞")}")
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
private fun eventStatusColor(status: EventOperationalStatus) = when (status) {
    EventOperationalStatus.ACTIVE_NOW -> KoriPalette.BadgeEmerald
    EventOperationalStatus.SCHEDULED -> KoriPalette.BadgeCyan
    EventOperationalStatus.PAUSED -> KoriPalette.BadgeAmber
    EventOperationalStatus.EXPIRED -> KoriPalette.ErrorRed
}

private fun formatScheduleMs(ms: Long, fallback: String): String {
    if (ms <= 0L) return fallback
    return SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(ms))
}
