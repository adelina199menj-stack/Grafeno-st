package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.firebase.FirestoreSyncCoordinator
import com.example.data.remote.firebase.PendingHandleCollision
import com.example.domain.model.HandleValidator
import com.example.ui.components.AppNotificationHub
import com.example.ui.components.NotificationSeverity
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledAlertDialog
import com.example.ui.theme.styledOutlinedTextFieldColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class CollisionAvailability {
    IDLE,
    CHECKING,
    AVAILABLE,
    TAKEN,
    INVALID,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HandleCollisionDialog(
    pending: PendingHandleCollision,
    syncCoordinator: FirestoreSyncCoordinator,
    notificationHub: AppNotificationHub,
) {
    val presetTheme = LocalAppDesign.current
    val scope = rememberCoroutineScope()

    var handleInput by remember(pending.uid, pending.attemptedHandle) {
        mutableStateOf(pending.suggestions.firstOrNull() ?: "")
    }
    var availability by remember(pending.uid, pending.attemptedHandle) {
        mutableStateOf(
            if (pending.suggestions.isNotEmpty()) CollisionAvailability.AVAILABLE else CollisionAvailability.IDLE,
        )
    }
    var statusMessage by remember(pending.uid, pending.attemptedHandle) {
        mutableStateOf<String?>(null)
    }
    var submitting by remember { mutableStateOf(false) }

    LaunchedEffect(handleInput) {
        val normalized = HandleValidator.normalize(handleInput)
        if (normalized.isEmpty()) {
            availability = CollisionAvailability.IDLE
            statusMessage = null
            return@LaunchedEffect
        }
        val formatErr = HandleValidator.validateFormat(normalized)
        if (formatErr != null) {
            availability = CollisionAvailability.INVALID
            statusMessage = formatErr
            return@LaunchedEffect
        }
        availability = CollisionAvailability.CHECKING
        statusMessage = "Comprobando disponibilidad…"
        delay(280L)
        val res = syncCoordinator.checkHandleAvailability(normalized, excludeUid = pending.uid)
        res.fold(
            onSuccess = { free ->
                if (free) {
                    availability = CollisionAvailability.AVAILABLE
                    statusMessage = "@$normalized está disponible."
                } else {
                    availability = CollisionAvailability.TAKEN
                    statusMessage = "@$normalized ya pertenece a otra cuenta."
                }
            },
            onFailure = { e ->
                availability = CollisionAvailability.INVALID
                statusMessage = e.localizedMessage ?: "Error al verificar."
            },
        )
    }

    StyledAlertDialog(
        onDismissRequest = {},
        title = {
            Text(
                text = "El @${pending.attemptedHandle} ya está en uso",
                style = MaterialTheme.typography.titleLarge,
                color = KoriPalette.TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Otra cuenta ya registró @${pending.attemptedHandle}. Elige otro identificador único para tu perfil o usa una sugerencia disponible.",
                    style = MaterialTheme.typography.bodySmall,
                    color = KoriPalette.TextSecondary,
                )

                OutlinedTextField(
                    value = handleInput,
                    onValueChange = { raw ->
                        handleInput = HandleValidator.normalize(raw)
                    },
                    label = { Text("Tu nuevo @usuario") },
                    prefix = {
                        Text(
                            text = "@",
                            color = presetTheme.primaryAccent,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("handle_collision_input"),
                    shape = presetTheme.shapes.input,
                    colors = styledOutlinedTextFieldColors(),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (availability == CollisionAvailability.CHECKING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = presetTheme.primaryAccent,
                        )
                    }
                    statusMessage?.let { msg ->
                        val color = when (availability) {
                            CollisionAvailability.AVAILABLE -> KoriPalette.BadgeEmerald
                            CollisionAvailability.TAKEN, CollisionAvailability.INVALID -> KoriPalette.ErrorRed
                            else -> KoriPalette.TextSecondary
                        }
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = color,
                        )
                    }
                }

                if (pending.suggestions.isNotEmpty()) {
                    Text(
                        text = "Sugerencias rápidas:",
                        style = MaterialTheme.typography.labelMedium,
                        color = KoriPalette.TextSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pending.suggestions.forEach { suggestion ->
                            val selected = HandleValidator.normalize(handleInput) == suggestion
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(presetTheme.shapes.chip)
                                    .clickable { handleInput = suggestion }
                                    .testTag("handle_suggestion_$suggestion"),
                                shape = presetTheme.shapes.chip,
                                color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurface,
                                border = BorderStroke(
                                    presetTheme.elevation.borderWidth,
                                    if (selected) presetTheme.primaryAccent else presetTheme.glassBorder,
                                ),
                            ) {
                                Text(
                                    text = "@$suggestion",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) presetTheme.onPrimaryAccent else presetTheme.colors.accentText,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalized = HandleValidator.normalize(handleInput)
                    if (submitting) return@Button
                    scope.launch {
                        submitting = true
                        val res = syncCoordinator.resolveHandleCollision(normalized)
                        submitting = false
                        res.fold(
                            onSuccess = { saved ->
                                notificationHub.post(
                                    message = "Alias @${saved.handle} asignado a tu cuenta.",
                                    severity = NotificationSeverity.SUCCESS,
                                    dedupKey = "handle_collision_resolved",
                                )
                            },
                            onFailure = { err ->
                                statusMessage = err.localizedMessage ?: "No se pudo reservar ese alias."
                                availability = CollisionAvailability.TAKEN
                            },
                        )
                    }
                },
                enabled = !submitting && availability == CollisionAvailability.AVAILABLE,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("handle_collision_confirm_button"),
                shape = presetTheme.shapes.button,
                colors = ButtonDefaults.buttonColors(
                    containerColor = presetTheme.primaryAccent,
                    contentColor = presetTheme.onPrimaryAccent,
                ),
            ) {
                Text("Confirmar alias", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    if (submitting) return@OutlinedButton
                    scope.launch {
                        submitting = true
                        val res = syncCoordinator.dismissHandleCollisionWithAutoAssign()
                        submitting = false
                        res.onSuccess { saved ->
                            notificationHub.post(
                                message = "Se asignó ${saved.formattedHandle} automáticamente.",
                                severity = NotificationSeverity.INFO,
                                dedupKey = "handle_collision_auto",
                            )
                        }
                    }
                },
                enabled = !submitting,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("handle_collision_auto_button"),
                shape = presetTheme.shapes.button,
                border = BorderStroke(presetTheme.elevation.borderWidth, presetTheme.colors.borderStrong),
            ) {
                Text("Asignar automático", color = KoriPalette.TextSecondary)
            }
        },
    )
}
