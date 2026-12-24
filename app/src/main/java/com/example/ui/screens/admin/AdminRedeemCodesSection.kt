package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.firebase.normalizeRedeemCode
import com.example.domain.model.CodeRedemption
import com.example.domain.model.RedeemCode
import com.example.domain.model.StoreCosmeticItem
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun LazyListScope.adminRedeemCodesItems(
    redeemCodes: List<RedeemCode>,
    recentRedemptions: List<CodeRedemption>,
    catalogItems: List<StoreCosmeticItem>,
    busy: Boolean,
    onSaveCode: (RedeemCode, onSuccess: () -> Unit) -> Unit,
    onToggleCodeActive: (RedeemCode) -> Unit,
    onDeleteCode: (String) -> Unit,
) {
    item(key = "admin_redeem_composer") {
        AdminRedeemCodeComposerCard(
            catalogItems = catalogItems,
            busy = busy,
            onSaveCode = onSaveCode,
        )
    }

    item(key = "admin_redeem_codes_header") {
        Text(
            text = "Códigos activos e históricos (${redeemCodes.size})",
            style = MaterialTheme.typography.titleMedium,
            color = KoriPalette.TextPrimary,
        )
    }

    if (redeemCodes.isEmpty()) {
        item(key = "admin_redeem_empty") {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Aún no hay códigos de canje creados.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        }
    } else {
        items(redeemCodes, key = { "rcode_${it.code}" }) { codeItem ->
            AdminRedeemCodeRow(
                codeItem = codeItem,
                busy = busy,
                onToggleActive = { onToggleCodeActive(codeItem) },
                onSaveEdited = onSaveCode,
                onDelete = { onDeleteCode(codeItem.code) },
            )
        }
    }

    item(key = "admin_redemptions_log_header") {
        Text(
            text = "Canjes recientes (${recentRedemptions.size})",
            style = MaterialTheme.typography.titleMedium,
            color = KoriPalette.TextPrimary,
        )
    }

    if (recentRedemptions.isEmpty()) {
        item(key = "admin_redemptions_empty") {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Todavía no se ha canjeado ningún código.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        }
    } else {
        items(recentRedemptions.take(40), key = { "red_${it.redemptionId}" }) { entry ->
            val dateLabel = remember(entry.redeemedAtMs) {
                if (entry.redeemedAtMs <= 0L) "" else SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(entry.redeemedAtMs))
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${entry.code} · +${entry.bonusPoints} pts",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = KoriPalette.BadgeAmber,
                        )
                        Text(
                            text = buildString {
                                append(entry.userHandle.ifBlank { "UID: ${entry.userId.take(12)}…" })
                                if (entry.itemIds.isNotEmpty()) append(" • ${entry.itemIds.size} cosméticos")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (dateLabel.isNotBlank()) {
                        Text(dateLabel, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextMuted)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminRedeemCodeComposerCard(
    catalogItems: List<StoreCosmeticItem>,
    busy: Boolean,
    initialCode: RedeemCode? = null,
    onSaveCode: (RedeemCode, onSuccess: () -> Unit) -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val presetTheme = LocalArcticTheme.current
    var codeText by remember(initialCode) { mutableStateOf(initialCode?.code.orEmpty()) }
    var labelText by remember(initialCode) { mutableStateOf(initialCode?.label.orEmpty()) }
    var bonusText by remember(initialCode) { mutableStateOf((initialCode?.bonusPoints ?: 200).toString()) }
    var maxUsesText by remember(initialCode) { mutableStateOf((initialCode?.maxUses ?: 50).toString()) }
    var expiresDaysText by remember(initialCode) { mutableStateOf("7") }
    var neverExpires by remember(initialCode) { mutableStateOf((initialCode?.expiresAtMs ?: 0L) <= 0L && initialCode != null) }
    var active by remember(initialCode) { mutableStateOf(initialCode?.active ?: true) }
    var selectedItemIds by remember(initialCode) { mutableStateOf(initialCode?.itemIds?.toSet().orEmpty()) }
    var errorMsg by remember(initialCode) { mutableStateOf<String?>(null) }

    GlassCard(
        modifier = Modifier.fillMaxWidth().testTag("admin_redeem_composer_card"),
        shape = RoundedCornerShape(22.dp),
        borderColor = presetTheme.primaryAccent.copy(alpha = 0.4f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ConfirmationNumber, contentDescription = null, tint = KoriPalette.BadgeAmber)
                Text(
                    text = if (initialCode == null) "Crear código de canje" else "Editar ${initialCode.code}",
                    style = MaterialTheme.typography.titleMedium,
                    color = KoriPalette.TextPrimary,
                )
            }

            OutlinedTextField(
                value = codeText,
                onValueChange = { if (it.length <= 28) codeText = it.uppercase() },
                label = { Text("Código (ej. BIENVENIDA2026)") },
                enabled = initialCode == null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_redeem_code_input"),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )

            OutlinedTextField(
                value = labelText,
                onValueChange = { if (it.length <= 80) labelText = it },
                label = { Text("Descripción visible en historial") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = bonusText,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 6) bonusText = raw },
                    label = { Text("Puntos bonus") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("admin_redeem_bonus_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
                OutlinedTextField(
                    value = maxUsesText,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 6) maxUsesText = raw },
                    label = { Text("Usos máx (0 = ∞)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("admin_redeem_max_uses_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Sin fecha de expiración", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                com.example.ui.theme.StyledSwitch(
                    checked = neverExpires,
                    onCheckedChange = { neverExpires = it },
                )
            }

            if (!neverExpires) {
                OutlinedTextField(
                    value = expiresDaysText,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 4) expiresDaysText = raw },
                    label = { Text("Vigencia (días desde hoy)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Código activo", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                com.example.ui.theme.StyledSwitch(
                    checked = active,
                    onCheckedChange = { active = it },
                )
            }

            if (catalogItems.isNotEmpty()) {
                Text(
                    text = "Cosméticos incluidos (${selectedItemIds.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = KoriPalette.TextPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    catalogItems.take(20).forEach { item ->
                        val checked = item.itemId in selectedItemIds
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedItemIds = if (checked) selectedItemIds - item.itemId else selectedItemIds + item.itemId
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (checked) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                            border = BorderStroke(1.dp, if (checked) presetTheme.primaryAccent else presetTheme.glassBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (checked) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = presetTheme.primaryAccent, modifier = Modifier.size(14.dp))
                                }
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (checked) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            errorMsg?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onCancel != null) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Cancelar")
                    }
                }
                Button(
                    onClick = {
                        val normalized = normalizeRedeemCode(codeText)
                        if (normalized.length < 4) {
                            errorMsg = "El código debe tener al menos 4 caracteres (A-Z, 0-9, - o _)."
                            return@Button
                        }
                        val bonus = bonusText.toIntOrNull()?.coerceIn(0, 100_000) ?: 0
                        val maxUses = maxUsesText.toIntOrNull()?.coerceIn(0, 1_000_000) ?: 0
                        if (bonus <= 0 && selectedItemIds.isEmpty()) {
                            errorMsg = "Incluye puntos bonus o al menos un cosmético."
                            return@Button
                        }
                        val expiresAt = if (neverExpires) {
                            0L
                        } else {
                            val days = expiresDaysText.toLongOrNull()?.coerceAtLeast(1L) ?: 7L
                            System.currentTimeMillis() + days * 24L * 60L * 60L * 1000L
                        }
                        errorMsg = null
                        onSaveCode(
                            RedeemCode(
                                code = normalized,
                                label = labelText.trim().ifBlank { normalized },
                                bonusPoints = bonus,
                                itemIds = selectedItemIds.toList(),
                                maxUses = maxUses,
                                usedCount = initialCode?.usedCount ?: 0,
                                expiresAtMs = expiresAt,
                                active = active,
                            ),
                        ) {
                            if (initialCode == null) {
                                codeText = ""
                                labelText = ""
                                selectedItemIds = emptySet()
                            }
                            onCancel?.invoke()
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_save_redeem_code_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KoriPalette.BadgeAmber,
                        contentColor = presetTheme.onPrimaryAccent,
                    ),
                ) {
                    Text(if (initialCode == null) "Publicar código" else "Guardar cambios", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AdminRedeemCodeRow(
    codeItem: RedeemCode,
    busy: Boolean,
    onToggleActive: () -> Unit,
    onSaveEdited: (RedeemCode, () -> Unit) -> Unit,
    onDelete: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var confirmDelete by remember(codeItem.code) { mutableStateOf(false) }
    var editing by remember(codeItem.code) { mutableStateOf(false) }

    val statusLabel = when {
        !codeItem.active -> "Pausado"
        codeItem.isExpiredAt() -> "Expirado"
        codeItem.isExhausted -> "Agotado"
        else -> "Activo"
    }
    val statusAccent = when (statusLabel) {
        "Activo" -> KoriPalette.BadgeEmerald
        "Pausado" -> KoriPalette.BadgeAmber
        else -> KoriPalette.ErrorRed
    }
    val expLabel = remember(codeItem.expiresAtMs) {
        if (codeItem.expiresAtMs <= 0L) "Sin vencimiento"
        else "Vence: ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(codeItem.expiresAtMs))}"
    }

    if (confirmDelete) {
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminar código") },
            text = { Text("¿Eliminar permanentemente el código ${codeItem.code}?") },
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

    if (editing) {
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Editar código") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    var label by remember(codeItem.code) { mutableStateOf(codeItem.label) }
                    var maxUses by remember(codeItem.code) { mutableStateOf(codeItem.maxUses.toString()) }
                    OutlinedTextField(
                        value = label,
                        onValueChange = { if (it.length <= 80) label = it },
                        label = { Text("Descripción") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = adminInputColors(),
                    )
                    OutlinedTextField(
                        value = maxUses,
                        onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 6) maxUses = raw },
                        label = { Text("Usos máximos (0 = ilimitado)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = adminInputColors(),
                    )
                    Button(
                        onClick = {
                            onSaveEdited(
                                codeItem.copy(
                                    label = label.trim().ifBlank { codeItem.code },
                                    maxUses = maxUses.toIntOrNull()?.coerceIn(0, 1_000_000) ?: codeItem.maxUses,
                                ),
                            ) {
                                editing = false
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = presetTheme.primaryAccent, contentColor = presetTheme.onPrimaryAccent),
                    ) {
                        Text("Guardar", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text("Cerrar") }
            },
        )
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth().testTag("admin_redeem_row_${codeItem.code}"),
        shape = RoundedCornerShape(16.dp),
        borderColor = statusAccent.copy(alpha = 0.4f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = codeItem.code,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = KoriPalette.TextPrimary,
                    )
                    BadgeTag(statusLabel, statusAccent)
                }
                Row {
                    IconButton(onClick = onToggleActive, enabled = !busy) {
                        Icon(
                            imageVector = if (codeItem.active) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = "Alternar estado del código",
                            tint = if (codeItem.active) KoriPalette.BadgeEmerald else KoriPalette.TextMuted,
                        )
                    }
                    IconButton(onClick = { editing = true }, enabled = !busy) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Editar código", tint = presetTheme.primaryAccent)
                    }
                    IconButton(onClick = { confirmDelete = true }, enabled = !busy) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar código", tint = KoriPalette.ErrorRed)
                    }
                }
            }
            Text(
                text = codeItem.label,
                style = MaterialTheme.typography.bodySmall,
                color = KoriPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "+${codeItem.bonusPoints} pts • ${codeItem.itemIds.size} cosméticos • Usos: ${codeItem.remainingUsesLabel} • $expLabel",
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.BadgeAmber,
            )
        }
    }
}
