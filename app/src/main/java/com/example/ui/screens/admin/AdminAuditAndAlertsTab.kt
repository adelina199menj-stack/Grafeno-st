package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AdminAuditLogEntry
import com.example.domain.model.AdminSecurityAlert
import com.example.domain.model.AlertSeverity
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AuditSubTab(val label: String) {
    ALERTS("Alertas de seguridad"),
    LOG("Registro de auditoría"),
}

private enum class AuditDateRange(val label: String, val maxAgeMs: Long) {
    ALL("Todo", 0L),
    TODAY("24 h", 24L * 60L * 60L * 1000L),
    WEEK("7 días", 7L * 24L * 60L * 60L * 1000L),
    MONTH("30 días", 30L * 24L * 60L * 60L * 1000L),
}

fun LazyListScope.adminAuditTabItems(
    logs: List<AdminAuditLogEntry>,
    alerts: List<AdminSecurityAlert>,
    busy: Boolean,
    onAcknowledgeAlert: (String, Boolean) -> Unit,
) {
    item(key = "admin_audit_and_alerts_root") {
        AdminAuditAndAlertsRoot(
            logs = logs,
            alerts = alerts,
            busy = busy,
            onAcknowledgeAlert = onAcknowledgeAlert,
        )
    }
}

@Composable
private fun AdminAuditAndAlertsRoot(
    logs: List<AdminAuditLogEntry>,
    alerts: List<AdminSecurityAlert>,
    busy: Boolean,
    onAcknowledgeAlert: (String, Boolean) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val unackedCount = alerts.count { !it.acknowledged }
    var subTab by remember { mutableStateOf(if (unackedCount > 0) AuditSubTab.ALERTS else AuditSubTab.LOG) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AuditSubTab.entries.forEach { tab ->
                val selected = subTab == tab
                val labelText = when (tab) {
                    AuditSubTab.ALERTS -> if (unackedCount > 0) "Alertas ($unackedCount)" else "Alertas (${alerts.size})"
                    AuditSubTab.LOG -> "Auditoría (${logs.size})"
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { subTab = tab }
                        .testTag("admin_audit_subtab_${tab.name.lowercase()}"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        if (tab == AuditSubTab.ALERTS && unackedCount > 0) KoriPalette.ErrorRed else presetTheme.primaryAccent
                    } else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (selected) {
                            if (tab == AuditSubTab.ALERTS && unackedCount > 0) KoriPalette.ErrorRed else presetTheme.primaryAccent
                        } else presetTheme.glassBorder,
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) {
                                if (tab == AuditSubTab.ALERTS && unackedCount > 0) KoriPalette.TextPrimary else presetTheme.onPrimaryAccent
                            } else KoriPalette.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (subTab == AuditSubTab.ALERTS) {
            SecurityAlertsSection(
                alerts = alerts,
                busy = busy,
                onAcknowledgeAlert = onAcknowledgeAlert,
            )
        } else {
            AuditLogSection(logs = logs)
        }
    }
}

@Composable
private fun SecurityAlertsSection(
    alerts: List<AdminSecurityAlert>,
    busy: Boolean,
    onAcknowledgeAlert: (String, Boolean) -> Unit,
) {
    var showAcknowledged by remember { mutableStateOf(false) }
    val filtered = remember(alerts, showAcknowledged) {
        if (showAcknowledged) alerts else alerts.filter { !it.acknowledged }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterPill(
                label = "Pendientes (${alerts.count { !it.acknowledged }})",
                selected = !showAcknowledged,
                onClick = { showAcknowledged = false },
            )
            FilterPill(
                label = "Todas (${alerts.size})",
                selected = showAcknowledged,
                onClick = { showAcknowledged = true },
            )
        }

        if (filtered.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = if (showAcknowledged) "No hay alertas de seguridad registradas." else "No hay alertas pendientes de revisión.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        } else {
            filtered.forEach { alert ->
                val accent = when (alert.severity) {
                    AlertSeverity.CRITICAL -> KoriPalette.ErrorRed
                    AlertSeverity.WARNING -> KoriPalette.BadgeAmber
                    AlertSeverity.INFO -> LocalArcticTheme.current.primaryAccent
                }
                val dateLabel = remember(alert.createdAtMs) {
                    if (alert.createdAtMs <= 0L) "" else SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(alert.createdAtMs))
                }
                GlassCard(
                    modifier = Modifier.fillMaxWidth().testTag("admin_alert_row_${alert.alertId}"),
                    shape = RoundedCornerShape(16.dp),
                    borderColor = if (alert.acknowledged) LocalArcticTheme.current.glassBorder else accent.copy(alpha = 0.55f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                BadgeTag(alert.severity.label, accent)
                                BadgeTag(alert.category.label, KoriPalette.TextSecondary)
                            }
                            if (dateLabel.isNotBlank()) {
                                Text(dateLabel, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextMuted)
                            }
                        }
                        Text(
                            text = alert.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = KoriPalette.TextPrimary,
                        )
                        Text(
                            text = alert.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = KoriPalette.TextSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (alert.acknowledged) {
                                    "Revisada por ${alert.acknowledgedBy.ifBlank { "staff" }}"
                                } else {
                                    "Actor UID: ${alert.actorUid.take(12)}…"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextMuted,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            OutlinedButton(
                                onClick = { onAcknowledgeAlert(alert.alertId, !alert.acknowledged) },
                                enabled = !busy,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("admin_alert_ack_${alert.alertId}"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(
                                    imageVector = if (alert.acknowledged) Icons.Rounded.Replay else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = if (alert.acknowledged) KoriPalette.BadgeAmber else KoriPalette.BadgeEmerald,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (alert.acknowledged) "Reabrir" else "Marcar revisada",
                                    color = if (alert.acknowledged) KoriPalette.BadgeAmber else KoriPalette.BadgeEmerald,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditLogSection(logs: List<AdminAuditLogEntry>) {
    val presetTheme = LocalArcticTheme.current
    var query by remember { mutableStateOf("") }
    var actionFilter by remember { mutableStateOf<String?>(null) }
    var dateRange by remember { mutableStateOf(AuditDateRange.ALL) }

    val availableActions = remember(logs) {
        logs.map { it.action.substringBefore('_') }.distinct().sorted()
    }
    val nowMs = remember(logs, dateRange) { System.currentTimeMillis() }

    val filtered = remember(logs, query, actionFilter, dateRange, nowMs) {
        val q = query.trim()
        logs.filter { log ->
            val matchAction = actionFilter == null || log.action.startsWith(actionFilter.orEmpty())
            val matchDate = dateRange.maxAgeMs == 0L || (log.createdAtMs > 0L && (nowMs - log.createdAtMs) <= dateRange.maxAgeMs)
            val matchQuery = q.isEmpty() ||
                log.action.contains(q, ignoreCase = true) ||
                log.summary.contains(q, ignoreCase = true) ||
                log.actorEmail.contains(q, ignoreCase = true) ||
                log.targetId.contains(q, ignoreCase = true)
            matchAction && matchDate && matchQuery
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar por acción, actor, resumen o ID…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = presetTheme.primaryAccent) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda", tint = KoriPalette.TextMuted)
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_audit_search_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AuditDateRange.entries.forEach { range ->
                        FilterPill(
                            label = range.label,
                            selected = dateRange == range,
                            onClick = { dateRange = range },
                        )
                    }
                }

                if (availableActions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterPill(
                            label = "Todas",
                            selected = actionFilter == null,
                            onClick = { actionFilter = null },
                        )
                        availableActions.forEach { prefix ->
                            FilterPill(
                                label = prefix,
                                selected = actionFilter == prefix,
                                onClick = { actionFilter = if (actionFilter == prefix) null else prefix },
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = KoriPalette.BadgeAmber)
            Text(
                text = "Entradas (${filtered.size})",
                style = MaterialTheme.typography.titleMedium,
                color = KoriPalette.TextPrimary,
            )
        }

        if (filtered.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = "Sin acciones que coincidan con los filtros actuales.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        } else {
            filtered.forEach { log ->
                AdminAuditLogCard(log = log)
            }
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) presetTheme.primaryAccent else presetTheme.glassBorder),
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) presetTheme.primaryAccent else KoriPalette.TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AdminAuditLogCard(log: AdminAuditLogEntry) {
    val presetTheme = LocalArcticTheme.current
    val dateLabel = remember(log.createdAtMs) {
        if (log.createdAtMs <= 0L) "" else SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(log.createdAtMs))
    }
    val badgeColor = when {
        log.action.contains("BAN") || log.action.contains("DELETE") -> KoriPalette.ErrorRed
        log.action.contains("ROLE") || log.action.contains("ECONOMY") || log.action.contains("WARNING") -> KoriPalette.BadgeAmber
        log.action.contains("GIFT") || log.action.contains("REDEEM") -> KoriPalette.BadgeEmerald
        else -> presetTheme.primaryAccent
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth().testTag("admin_audit_row_${log.logId}"),
        shape = RoundedCornerShape(16.dp),
        borderColor = badgeColor.copy(alpha = 0.3f),
        contentPadding = PaddingValues(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BadgeTag(log.action, badgeColor)
                if (dateLabel.isNotBlank()) {
                    Text(dateLabel, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextMuted)
                }
            }
            Text(log.summary, style = MaterialTheme.typography.bodySmall, color = KoriPalette.TextPrimary)
            Text(
                text = "Actor: ${log.actorEmail} • Objetivo: ${log.targetId.take(24)}",
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
