package com.example.ui.screens.admin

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.ModerationReport
import com.example.domain.model.ReportPriority
import com.example.domain.model.ReportStatus
import com.example.domain.model.ReportType
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AdminReportsFilterState(
    val status: ReportStatus? = null,
    val type: ReportType? = null,
    val priority: ReportPriority? = null,
    val query: String = "",
)

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.adminReportsTabItems(
    reports: List<ModerationReport>,
    busy: Boolean,
    filterState: AdminReportsFilterState,
    onFilterChange: (AdminReportsFilterState) -> Unit,
    onUpdateStatus: (ModerationReport, ReportStatus, ReportPriority, String) -> Unit,
    onDeleteComment: (ModerationReport) -> Unit,
    onDeleteReport: (ModerationReport) -> Unit,
    onInspectAccount: (String) -> Unit,
) {
    val openCount = reports.count { it.status == ReportStatus.OPEN }
    val inReviewCount = reports.count { it.status == ReportStatus.IN_REVIEW }
    val resolvedCount = reports.count { it.status == ReportStatus.RESOLVED }
    val dismissedCount = reports.count { it.status == ReportStatus.DISMISSED }

    val filtered = reports.filter { rep ->
        val matchesStatus = filterState.status == null || rep.status == filterState.status
        val matchesType = filterState.type == null || rep.reportType == filterState.type
        val matchesPriority = filterState.priority == null || rep.priority == filterState.priority
        val q = filterState.query.trim()
        val matchesQuery = q.isEmpty() ||
            rep.targetLabel.contains(q, ignoreCase = true) ||
            rep.details.contains(q, ignoreCase = true) ||
            rep.reporterHandle.contains(q, ignoreCase = true) ||
            rep.targetUserId.contains(q, ignoreCase = true) ||
            rep.episodeKey.contains(q, ignoreCase = true) ||
            rep.serverName.contains(q, ignoreCase = true) ||
            rep.reason.label.contains(q, ignoreCase = true)
        matchesStatus && matchesType && matchesPriority && matchesQuery
    }

    item(key = "admin_reports_summary") {
        AdminReportsSummaryCard(
            openCount = openCount,
            inReviewCount = inReviewCount,
            resolvedCount = resolvedCount,
            dismissedCount = dismissedCount,
            selectedStatus = filterState.status,
            onSelectStatus = { onFilterChange(filterState.copy(status = it)) },
        )
    }

    item(key = "admin_reports_filters") {
        AdminReportsFiltersCard(
            filterState = filterState,
            onFilterChange = onFilterChange,
        )
    }

    item(key = "admin_reports_count_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Bandeja unificada (${filtered.size})",
                style = MaterialTheme.typography.titleMedium,
                color = KoriPalette.TextPrimary,
            )
            if (filterState.status != null || filterState.type != null || filterState.priority != null || filterState.query.isNotBlank()) {
                TextButton(
                    onClick = { onFilterChange(AdminReportsFilterState()) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_reports_clear_filters"),
                ) {
                    Text("Limpiar filtros", color = LocalArcticTheme.current.primaryAccent)
                }
            }
        }
    }

    if (filtered.isEmpty()) {
        item(key = "admin_reports_empty") {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = if (reports.isEmpty()) {
                        "No hay reportes registrados en la plataforma."
                    } else {
                        "Ningún reporte coincide con los filtros actuales."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        }
    } else {
        items(
            filtered,
            key = { "rep_${if (it.isLegacyCommentReport) "leg" else "mod"}_${it.reportId}" },
        ) { report ->
            AdminReportCard(
                report = report,
                busy = busy,
                onUpdateStatus = onUpdateStatus,
                onDeleteComment = onDeleteComment,
                onDeleteReport = onDeleteReport,
                onInspectAccount = onInspectAccount,
            )
        }
    }
}

@Composable
private fun AdminReportsSummaryCard(
    openCount: Int,
    inReviewCount: Int,
    resolvedCount: Int,
    dismissedCount: Int,
    selectedStatus: ReportStatus?,
    onSelectStatus: (ReportStatus?) -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_reports_summary_card"),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReportStatusMetricPill(
                label = "Abiertos",
                count = openCount,
                accent = KoriPalette.ErrorRed,
                selected = selectedStatus == ReportStatus.OPEN,
                onClick = { onSelectStatus(if (selectedStatus == ReportStatus.OPEN) null else ReportStatus.OPEN) },
                modifier = Modifier.weight(1f).testTag("admin_reports_stat_open"),
            )
            ReportStatusMetricPill(
                label = "Revisión",
                count = inReviewCount,
                accent = KoriPalette.BadgeAmber,
                selected = selectedStatus == ReportStatus.IN_REVIEW,
                onClick = { onSelectStatus(if (selectedStatus == ReportStatus.IN_REVIEW) null else ReportStatus.IN_REVIEW) },
                modifier = Modifier.weight(1f).testTag("admin_reports_stat_in_review"),
            )
            ReportStatusMetricPill(
                label = "Resueltos",
                count = resolvedCount,
                accent = KoriPalette.BadgeEmerald,
                selected = selectedStatus == ReportStatus.RESOLVED,
                onClick = { onSelectStatus(if (selectedStatus == ReportStatus.RESOLVED) null else ReportStatus.RESOLVED) },
                modifier = Modifier.weight(1f).testTag("admin_reports_stat_resolved"),
            )
            ReportStatusMetricPill(
                label = "Descart.",
                count = dismissedCount,
                accent = KoriPalette.TextSecondary,
                selected = selectedStatus == ReportStatus.DISMISSED,
                onClick = { onSelectStatus(if (selectedStatus == ReportStatus.DISMISSED) null else ReportStatus.DISMISSED) },
                modifier = Modifier.weight(1f).testTag("admin_reports_stat_dismissed"),
            )
        }
    }
}

@Composable
private fun ReportStatusMetricPill(
    label: String,
    count: Int,
    accent: androidx.compose.ui.graphics.Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) accent else presetTheme.glassBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) KoriPalette.TextPrimary else KoriPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AdminReportsFiltersCard(
    filterState: AdminReportsFilterState,
    onFilterChange: (AdminReportsFilterState) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = filterState.query,
                onValueChange = { onFilterChange(filterState.copy(query = it)) },
                placeholder = { Text("Buscar por motivo, detalle, @usuario o servidor…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = presetTheme.primaryAccent) },
                trailingIcon = if (filterState.query.isNotEmpty()) {
                    {
                        IconButton(onClick = { onFilterChange(filterState.copy(query = "")) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda", tint = KoriPalette.TextMuted)
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_reports_search_input"),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChipSurface(
                    label = "Todos los tipos",
                    selected = filterState.type == null,
                    onClick = { onFilterChange(filterState.copy(type = null)) },
                )
                ReportType.entries.forEach { type ->
                    FilterChipSurface(
                        label = type.label,
                        selected = filterState.type == type,
                        onClick = { onFilterChange(filterState.copy(type = if (filterState.type == type) null else type)) },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChipSurface(
                    label = "Toda prioridad",
                    selected = filterState.priority == null,
                    onClick = { onFilterChange(filterState.copy(priority = null)) },
                )
                ReportPriority.entries.forEach { prio ->
                    val accent = priorityColor(prio)
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onFilterChange(filterState.copy(priority = if (filterState.priority == prio) null else prio))
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (filterState.priority == prio) accent.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
                        border = BorderStroke(1.dp, if (filterState.priority == prio) accent else presetTheme.glassBorder),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = prio.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (filterState.priority == prio) FontWeight.Bold else FontWeight.Medium,
                                color = if (filterState.priority == prio) accent else KoriPalette.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipSurface(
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
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminReportCard(
    report: ModerationReport,
    busy: Boolean,
    onUpdateStatus: (ModerationReport, ReportStatus, ReportPriority, String) -> Unit,
    onDeleteComment: (ModerationReport) -> Unit,
    onDeleteReport: (ModerationReport) -> Unit,
    onInspectAccount: (String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val statusColor = statusColor(report.status)
    val priorityColor = priorityColor(report.priority)
    val dateLabel = remember(report.createdAtMs) {
        if (report.createdAtMs <= 0L) "" else SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(report.createdAtMs))
    }

    var showResolveDialog by remember(report.reportId) { mutableStateOf(false) }
    var resolveNote by remember(report.reportId) { mutableStateOf(report.resolutionNote) }
    var confirmDeleteReport by remember(report.reportId) { mutableStateOf(false) }
    var confirmDeleteComment by remember(report.reportId) { mutableStateOf(false) }

    if (showResolveDialog) {
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { showResolveDialog = false },
            title = { Text("Resolver reporte") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${report.reportType.label} • ${report.reason.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = KoriPalette.TextSecondary,
                    )
                    OutlinedTextField(
                        value = resolveNote,
                        onValueChange = { if (it.length <= 300) resolveNote = it },
                        label = { Text("Nota de resolución (opcional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("admin_report_resolve_note"),
                        shape = RoundedCornerShape(12.dp),
                        colors = adminInputColors(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResolveDialog = false
                        onUpdateStatus(report, ReportStatus.RESOLVED, report.priority, resolveNote.trim())
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag("admin_report_resolve_confirm"),
                    colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.BadgeEmerald),
                ) {
                    Text("Marcar resuelto", color = MaterialTheme.colorScheme.background, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResolveDialog = false }) { Text("Cancelar") }
            },
        )
    }

    if (confirmDeleteComment) {
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { confirmDeleteComment = false },
            title = { Text("Eliminar comentario") },
            text = { Text("Se ocultará el contenido del comentario reportado y el reporte quedará resuelto.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteComment = false
                        onDeleteComment(report)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.ErrorRed),
                ) {
                    Text("Eliminar comentario", color = KoriPalette.TextPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteComment = false }) { Text("Cancelar") }
            },
        )
    }

    if (confirmDeleteReport) {
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { confirmDeleteReport = false },
            title = { Text("Borrar reporte") },
            text = { Text("¿Eliminar definitivamente este reporte de la bandeja?") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteReport = false
                        onDeleteReport(report)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.ErrorRed),
                ) {
                    Text("Eliminar", color = KoriPalette.TextPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteReport = false }) { Text("Cancelar") }
            },
        )
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_report_card_${report.reportId}"),
        shape = RoundedCornerShape(18.dp),
        borderColor = statusColor.copy(alpha = 0.45f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Icon(Icons.Rounded.Flag, contentDescription = null, tint = priorityColor, modifier = Modifier.size(16.dp))
                    BadgeTag(report.reportType.label, presetTheme.primaryAccent)
                    BadgeTag(report.priority.label, priorityColor)
                    BadgeTag(report.status.label, statusColor)
                    if (report.isLegacyCommentReport) {
                        BadgeTag("Legado", KoriPalette.TextMuted)
                    }
                }
                if (dateLabel.isNotBlank()) {
                    Text(dateLabel, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextMuted)
                }
            }

            Text(
                text = report.targetLabel.ifBlank { "${report.reportType.label}: ${report.targetId.take(24)}" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = KoriPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = "Motivo: ${report.reason.label}" +
                    if (report.serverName.isNotBlank()) " • Servidor: ${report.serverName}" else "",
                style = MaterialTheme.typography.labelMedium,
                color = presetTheme.primaryAccent,
            )

            if (report.details.isNotBlank()) {
                Text(
                    text = report.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = KoriPalette.TextSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val metaParts = buildList {
                add(
                    if (report.reporterHandle.isNotBlank()) "Reporta: ${report.reporterHandle}"
                    else "Reporta UID: ${report.reporterId.take(10)}…",
                )
                if (report.targetUserId.isNotBlank()) add("Objetivo UID: ${report.targetUserId.take(10)}…")
                if (report.episodeKey.isNotBlank()) add(report.episodeKey)
            }
            Text(
                text = metaParts.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (report.resolutionNote.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = KoriPalette.BadgeEmerald.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, KoriPalette.BadgeEmerald.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = "Nota: ${report.resolutionNote}",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.BadgeEmerald,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (report.status == ReportStatus.OPEN) {
                    OutlinedButton(
                        onClick = { onUpdateStatus(report, ReportStatus.IN_REVIEW, report.priority, report.resolutionNote) },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("admin_report_review_${report.reportId}"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("En revisión")
                    }
                }
                if (report.status != ReportStatus.RESOLVED) {
                    OutlinedButton(
                        onClick = { showResolveDialog = true },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("admin_report_resolve_${report.reportId}"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, KoriPalette.BadgeEmerald.copy(alpha = 0.6f)),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = KoriPalette.BadgeEmerald, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Resolver", color = KoriPalette.BadgeEmerald)
                    }
                }
                if (report.status == ReportStatus.OPEN || report.status == ReportStatus.IN_REVIEW) {
                    OutlinedButton(
                        onClick = { onUpdateStatus(report, ReportStatus.DISMISSED, report.priority, "Descartado") },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("admin_report_dismiss_${report.reportId}"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Descartar", color = KoriPalette.TextSecondary)
                    }
                }
                if (report.reportType == ReportType.COMMENT && report.targetId.isNotBlank() && report.status != ReportStatus.RESOLVED) {
                    OutlinedButton(
                        onClick = { confirmDeleteComment = true },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("admin_report_del_comment_${report.reportId}"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, KoriPalette.ErrorRed.copy(alpha = 0.6f)),
                    ) {
                        Text("Quitar comentario", color = KoriPalette.ErrorRed)
                    }
                }
                val inspectUid = report.targetUserId.ifBlank { if (report.reportType == ReportType.PROFILE) report.targetId else "" }
                if (inspectUid.isNotBlank() && inspectUid != "guest") {
                    OutlinedButton(
                        onClick = { onInspectAccount(inspectUid) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("admin_report_inspect_${report.reportId}"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ver expediente")
                    }
                }
                IconButton(
                    onClick = { confirmDeleteReport = true },
                    enabled = !busy,
                    modifier = Modifier.testTag("admin_report_delete_${report.reportId}"),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar reporte", tint = KoriPalette.ErrorRed)
                }
            }
        }
    }
}

@Composable
internal fun BadgeTag(
    text: String,
    accent: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.16f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1,
        )
    }
}

@androidx.compose.runtime.Composable
private fun statusColor(status: ReportStatus) = when (status) {
    ReportStatus.OPEN -> KoriPalette.ErrorRed
    ReportStatus.IN_REVIEW -> KoriPalette.BadgeAmber
    ReportStatus.RESOLVED -> KoriPalette.BadgeEmerald
    ReportStatus.DISMISSED -> KoriPalette.TextMuted
}

@androidx.compose.runtime.Composable
private fun priorityColor(priority: ReportPriority) = when (priority) {
    ReportPriority.LOW -> KoriPalette.TextSecondary
    ReportPriority.NORMAL -> KoriPalette.BadgeCyan
    ReportPriority.HIGH -> KoriPalette.BadgeAmber
    ReportPriority.URGENT -> KoriPalette.ErrorRed
}
