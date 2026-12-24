package com.example.ui.screens.player.comments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.CommentReportReason
import com.example.domain.model.CommentSanitizer
import com.example.domain.model.EpisodeComment
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.LocalArcticTheme

@Composable
fun CommentRulesDialog(
    onDismiss: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val design = LocalAppDesign.current
    com.example.ui.theme.StyledAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Gavel,
                    contentDescription = null,
                    tint = presetTheme.primaryAccent,
                )
                Text(
                    text = "Normas de comentarios",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RuleLine(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "Marca los spoilers",
                    description = "Activa el aviso de spoiler si revelas giros de este episodio o eventos futuros.",
                )
                RuleLine(
                    icon = Icons.Rounded.Security,
                    title = "Texto seguro",
                    description = "Solo se admite texto plano y emojis. No se permiten scripts, HTML ni enlaces ejecutables.",
                )
                RuleLine(
                    icon = Icons.Rounded.WarningAmber,
                    title = "Respeto y sin spam",
                    description = "Máximo 500 caracteres y una pausa de 10 segundos entre publicaciones. Las infracciones pueden suspender la cuenta.",
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = presetTheme.primaryAccent,
                    contentColor = presetTheme.onPrimaryAccent,
                ),
                modifier = Modifier.testTag("comment_rules_ok_button"),
            ) {
                Text("Entendido")
            }
        },
    )
}

@Composable
private fun RuleLine(
    icon: ImageVector,
    title: String,
    description: String,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = presetTheme.primaryAccent,
            modifier = Modifier.padding(top = 2.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = KoriPalette.TextPrimary,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = KoriPalette.TextSecondary,
            )
        }
    }
}

@Composable
fun CommentDeleteConfirmDialog(
    comment: EpisodeComment,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val design = LocalAppDesign.current
    val keepsThread = !comment.isReply && comment.repliesCount > 0
    com.example.ui.theme.StyledAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Eliminar comentario",
                color = KoriPalette.TextPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = if (keepsThread) {
                    "Este comentario tiene respuestas. Se ocultará su texto para conservar la conversación."
                } else {
                    "Esta acción eliminará el comentario de forma permanente."
                },
                color = KoriPalette.TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = KoriPalette.TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = design.shapes.button,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KoriPalette.ErrorRed,
                    contentColor = KoriPalette.OnError,
                ),
                modifier = Modifier.testTag("comment_delete_confirm_button"),
            ) {
                Text("Eliminar")
            }
        },
    )
}

@Composable
fun CommentGuestAuthDialog(
    isSigningIn: Boolean,
    errorMessage: String?,
    onSignInClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val design = LocalAppDesign.current
    com.example.ui.theme.StyledAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    tint = presetTheme.primaryAccent,
                )
                Text(
                    text = "Inicia sesión para participar",
                    color = KoriPalette.TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Puedes leer los comentarios como invitado. Inicia sesión con Google para publicar, responder, reaccionar o reportar.",
                    color = KoriPalette.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = KoriPalette.ErrorRed,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSigningIn) {
                Text("Seguir leyendo", color = KoriPalette.TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = onSignInClick,
                enabled = !isSigningIn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = presetTheme.primaryAccent,
                    contentColor = presetTheme.onPrimaryAccent,
                ),
                modifier = Modifier.testTag("comment_guest_signin_button"),
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(
                        color = presetTheme.onPrimaryAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.height(18.dp),
                    )
                } else {
                    Text("Iniciar con Google")
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentReportSheet(
    isSubmitting: Boolean,
    onSubmit: (CommentReportReason, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val design = LocalAppDesign.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedReason by remember { mutableStateOf(CommentReportReason.SPOILER) }
    var details by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = design.shapes.sheet,
        containerColor = design.colors.surfaceContainerHigh,
        contentColor = KoriPalette.TextPrimary,
        dragHandle = { com.example.ui.theme.StyledSheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Reportar comentario",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Selecciona el motivo para enviarlo al equipo de moderación.",
                style = MaterialTheme.typography.bodySmall,
                color = KoriPalette.TextSecondary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            CommentReportReason.entries.forEach { reason ->
                val isSelected = reason == selectedReason
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) presetTheme.activePillBg else presetTheme.glassSurface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) presetTheme.primaryAccent.copy(alpha = 0.65f) else presetTheme.glassBorder,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { selectedReason = reason },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { selectedReason = reason },
                        )
                        Text(
                            text = reason.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.TextPrimary,
                        )
                    }
                }
            }
            OutlinedTextField(
                value = details,
                onValueChange = { raw ->
                    details = CommentSanitizer.normalizeForInput(raw, CommentSanitizer.MAX_REPORT_DETAILS_LENGTH)
                },
                label = { Text("Detalles opcionales") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("comment_report_details_input"),
            )
            Button(
                onClick = { onSubmit(selectedReason, details) },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = presetTheme.primaryAccent,
                    contentColor = presetTheme.onPrimaryAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("comment_report_submit_button"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = presetTheme.onPrimaryAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.height(18.dp),
                    )
                } else {
                    Text("Enviar reporte")
                }
            }
        }
    }
}
