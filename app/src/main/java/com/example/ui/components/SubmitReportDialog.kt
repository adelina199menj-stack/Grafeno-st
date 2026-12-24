package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.ReportReason
import com.example.domain.model.ReportType
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledAlertDialog
import com.example.ui.theme.styledOutlinedTextFieldColors

data class ReportRequest(
    val reportType: ReportType,
    val targetId: String,
    val targetLabel: String = "",
    val targetUserId: String = "",
    val episodeKey: String = "",
    val serverName: String = "",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubmitReportDialog(
    reportType: ReportType,
    targetLabel: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (reason: ReportReason, details: String) -> Unit,
) {
    val design = LocalAppDesign.current
    val reasons = remember(reportType) { ReportReason.forType(reportType) }
    var selectedReason by remember(reportType) { mutableStateOf(reasons.first()) }
    var details by remember(reportType, targetLabel) { mutableStateOf("") }

    val dialogTitle = when (reportType) {
        ReportType.COMMENT -> "Reportar comentario"
        ReportType.PROFILE -> "Reportar perfil"
        ReportType.EPISODE -> "Reportar episodio"
        ReportType.SUPPORT -> "Soporte y reporte"
    }

    StyledAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = KoriPalette.ErrorRed,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = dialogTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = KoriPalette.TextPrimary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (targetLabel.isNotBlank()) {
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = design.colors.accentText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = "Selecciona el motivo",
                    style = MaterialTheme.typography.labelMedium,
                    color = KoriPalette.TextSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    reasons.forEach { reason ->
                        val selected = selectedReason == reason
                        val isNeo = design.style == AppVisualStyle.NEOBRUTALISM
                        FilterChip(
                            selected = selected,
                            onClick = { if (!busy) selectedReason = reason },
                            shape = design.shapes.chip,
                            label = {
                                Text(
                                    text = reason.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected || isNeo) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = design.colors.surfaceContainerLow,
                                labelColor = KoriPalette.TextSecondary,
                                selectedContainerColor = if (isNeo) design.colors.primaryAccent else design.colors.activePillBg,
                                selectedLabelColor = if (isNeo) design.colors.onPrimaryAccent else design.colors.onActivePill,
                            ),
                            border = BorderStroke(
                                width = if (isNeo) 2.dp else 1.dp,
                                color = if (isNeo) design.colors.border else if (selected) design.colors.primaryAccent else design.colors.border,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("submit_report_reason_${reason.name.lowercase()}"),
                        )
                    }
                }

                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 500) details = it },
                    label = { Text("Detalles (opcional)") },
                    placeholder = {
                        Text(
                            if (reportType == ReportType.EPISODE) {
                                "Indica qué ocurrió con el audio, video o subtítulos."
                            } else {
                                "Describe brevemente la situación."
                            },
                        )
                    },
                    supportingText = {
                        Text(
                            text = "${details.length}/500",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextMuted,
                        )
                    },
                    minLines = 3,
                    maxLines = 5,
                    enabled = !busy,
                    shape = design.shapes.input,
                    colors = styledOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("submit_report_details_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedReason, details.trim()) },
                enabled = !busy && (reportType != ReportType.SUPPORT || details.trim().length >= 6),
                shape = design.shapes.button,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KoriPalette.ErrorRed,
                    contentColor = KoriPalette.OnError,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("submit_report_confirm_button"),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = KoriPalette.OnError,
                    )
                } else {
                    Text(
                        text = "Enviar reporte",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                shape = design.shapes.button,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("submit_report_cancel_button"),
            ) {
                Text(
                    text = "Cancelar",
                    color = KoriPalette.TextSecondary,
                )
            }
        },
    )
}
