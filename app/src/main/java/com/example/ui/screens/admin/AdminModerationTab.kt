package com.example.ui.screens.admin

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AccountPointsBreakdown
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AdminRoleRecord
import com.example.domain.model.BanDurationOption
import com.example.domain.model.HandleValidator
import com.example.domain.model.ModerationNoteKind
import com.example.domain.model.ModerationReport
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.SanctionLevel
import com.example.domain.model.StaffRoleLevel
import com.example.domain.model.UserAdminGrant
import com.example.domain.model.UserBanRecord
import com.example.domain.model.UserWarningRecord
import com.example.domain.model.WarningSeverity
import com.example.ui.components.ModularFramedAvatar
import com.example.ui.components.VerifiedIdentityName
import com.example.ui.components.parseHexColorOrFallback
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BanReasonPresets = listOf(
    "Spam o abuso en comunidad",
    "Contenido inapropiado en perfil",
    "Conducta indebida",
    "Incumplimiento de normas",
)

private val PenaltyPointPresets = listOf(0, 100, 250, 500)

private data class SanctionDraft(
    val level: SanctionLevel = SanctionLevel.LOW,
    val blockAppAccess: Boolean = SanctionLevel.LOW.defaultBlockAppAccess,
    val blockComments: Boolean = SanctionLevel.LOW.defaultBlockComments,
    val hidePublicProfile: Boolean = SanctionLevel.LOW.defaultHidePublicProfile,
    val blockPointEarning: Boolean = SanctionLevel.LOW.defaultBlockPointEarning,
    val blockStoreAccess: Boolean = SanctionLevel.LOW.defaultBlockStoreAccess,
    val duration: BanDurationOption = BanDurationOption.DAYS_7,
    val reason: String = BanReasonPresets.first(),
    val penaltyPoints: Int = 0,
) {
    fun withLevel(newLevel: SanctionLevel): SanctionDraft = copy(
        level = newLevel,
        blockAppAccess = newLevel.defaultBlockAppAccess,
        blockComments = newLevel.defaultBlockComments,
        hidePublicProfile = newLevel.defaultHidePublicProfile,
        blockPointEarning = newLevel.defaultBlockPointEarning,
        blockStoreAccess = newLevel.defaultBlockStoreAccess,
    )

    val hasAnyRestriction: Boolean
        get() = blockAppAccess || blockComments || hidePublicProfile || blockPointEarning || blockStoreAccess
}

private enum class AccountFilter(val label: String) {
    ALL("Todas"),
    ACTIVE("Activas"),
    BANNED("Sancionadas"),
    STAFF("Staff"),
    WITH_BONUS("Con bonus"),
    WITH_REPORTS("Con reportes"),
}

private enum class AccountSort(val label: String) {
    RECENT("Recientes"),
    POINTS("Más puntos"),
    EPISODES("Más episodios"),
    REPORTS("Más reportes"),
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.adminModerationTabItems(
    users: List<PublicUserProfile>,
    bansByUser: Map<String, UserBanRecord>,
    grantsByUser: Map<String, UserAdminGrant>,
    staffRoles: List<AdminRoleRecord>,
    reports: List<ModerationReport>,
    warnings: List<UserWarningRecord>,
    breakdowns: Map<String, AccountPointsBreakdown>,
    adminAccess: AdminAccessState,
    currentUserId: String,
    initialInspectUid: String,
    busy: Boolean,
    onRequestBreakdown: (uid: String, forceRefresh: Boolean) -> Unit,
    onAddWarningOrNote: (uid: String, ModerationNoteKind, WarningSeverity, String, () -> Unit) -> Unit,
    onToggleWarningActive: (warningId: String, active: Boolean) -> Unit,
    onQuickGiftUser: (uid: String) -> Unit,
    onSetBanStatus: (
        uid: String,
        username: String,
        banned: Boolean,
        reason: String,
        duration: BanDurationOption,
        sanctionLevel: SanctionLevel,
        blockAppAccess: Boolean,
        blockComments: Boolean,
        hidePublicProfile: Boolean,
        blockPointEarning: Boolean,
        blockStoreAccess: Boolean,
        penaltyPointsDelta: Int,
        purgeProfile: Boolean,
    ) -> Unit,
    onForceRenameHandle: (
        targetUid: String,
        newRawHandle: String,
        reason: String,
        onSuccess: () -> Unit,
    ) -> Unit,
) {
    item(key = "admin_manual_ban_card") {
        AdminManualBanCard(
            busy = busy,
            onApplySanction = { uid, draft ->
                onSetBanStatus(
                    uid,
                    "",
                    true,
                    draft.reason,
                    draft.duration,
                    draft.level,
                    draft.blockAppAccess,
                    draft.blockComments,
                    draft.hidePublicProfile,
                    draft.blockPointEarning,
                    draft.blockStoreAccess,
                    draft.penaltyPoints,
                    draft.hidePublicProfile,
                )
            },
        )
    }

    val activeBans = bansByUser.values.filter { it.isActiveAt() }.sortedByDescending { it.updatedAtMs }
    val rolesByUid = staffRoles.associateBy { it.userId }
    item(key = "admin_banned_header") {
        Text(
            text = "Cuentas con sanción activa (${activeBans.size})",
            style = MaterialTheme.typography.titleMedium,
            color = KoriPalette.TextPrimary,
        )
    }

    if (activeBans.isEmpty()) {
        item(key = "admin_no_bans") {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text("No hay cuentas sancionadas actualmente.", style = MaterialTheme.typography.bodyMedium, color = KoriPalette.TextSecondary)
            }
        }
    } else {
        items(activeBans, key = { "ban_${it.userId}" }) { ban ->
            var confirmUnban by remember(ban.userId) { mutableStateOf(false) }
            val expiresLabel = remember(ban.expiresAtMs) {
                if (ban.expiresAtMs <= 0L) "Permanente"
                else "Expira: ${SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault()).format(Date(ban.expiresAtMs))}"
            }
            val tier = ban.effectiveSanctionLevel
            val tierAccent = parseHexColorOrFallback(tier.accentHex, KoriPalette.ErrorRed)
            val targetRole = rolesByUid[ban.userId]
            val canLift = adminAccess.canModerateTarget(
                targetRole = targetRole,
                isTargetSelf = ban.userId == currentUserId,
            )
            if (confirmUnban) {
                com.example.ui.theme.StyledAlertDialog(
                    onDismissRequest = { confirmUnban = false },
                    title = { Text("Levantar sanción") },
                    text = { Text("¿Retirar las restricciones de ${ban.username.ifBlank { ban.userId }}?") },
                    confirmButton = {
                        Button(
                            onClick = {
                                confirmUnban = false
                                onSetBanStatus(
                                    ban.userId,
                                    ban.username,
                                    false,
                                    "",
                                    BanDurationOption.PERMANENT,
                                    SanctionLevel.NONE,
                                    false,
                                    false,
                                    false,
                                    false,
                                    false,
                                    0,
                                    false,
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.BadgeEmerald),
                        ) {
                            Text("Levantar", color = MaterialTheme.colorScheme.background)
                        }
                    },
                    dismissButton = { TextButton(onClick = { confirmUnban = false }) { Text("Cancelar") } },
                )
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth().testTag("admin_banned_row_${ban.userId}"),
                shape = RoundedCornerShape(18.dp),
                borderColor = tierAccent.copy(alpha = 0.55f),
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(ban.username.ifBlank { "Usuario ${ban.userId.take(12)}…" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = KoriPalette.TextPrimary)
                                BadgeTag(tier.label, tierAccent)
                            }
                            Text("UID: ${ban.userId} • $expiresLabel", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(ban.reason.ifBlank { "Cuenta sancionada" }, style = MaterialTheme.typography.bodySmall, color = tierAccent)
                        }
                        OutlinedButton(
                            onClick = { confirmUnban = true },
                            enabled = !busy && canLift,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("admin_unban_${ban.userId}"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (canLift) KoriPalette.BadgeEmerald.copy(alpha = 0.65f) else KoriPalette.TextMuted.copy(alpha = 0.35f)),
                        ) {
                            Icon(
                                imageVector = if (canLift) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (canLift) KoriPalette.BadgeEmerald else KoriPalette.TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (canLift) "Levantar" else "Bloqueado", color = if (canLift) KoriPalette.BadgeEmerald else KoriPalette.TextMuted)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ban.activeRestrictionLabels.forEach { lbl ->
                            BadgeTag(lbl, tierAccent)
                        }
                        if (ban.penaltyPoints > 0) {
                            BadgeTag("-${ban.penaltyPoints} pts", KoriPalette.ErrorRed)
                        }
                    }
                }
            }
        }
    }

    item(key = "admin_community_accounts_card") {
        AdminCommunityAccountsDirectory(
            users = users,
            bansByUser = bansByUser,
            grantsByUser = grantsByUser,
            staffRoles = staffRoles,
            reports = reports,
            warnings = warnings,
            breakdowns = breakdowns,
            adminAccess = adminAccess,
            currentUserId = currentUserId,
            initialInspectUid = initialInspectUid,
            busy = busy,
            onRequestBreakdown = onRequestBreakdown,
            onAddWarningOrNote = onAddWarningOrNote,
            onToggleWarningActive = onToggleWarningActive,
            onQuickGiftUser = onQuickGiftUser,
            onBanUser = { user, draft ->
                onSetBanStatus(
                    user.userId,
                    user.username,
                    true,
                    draft.reason,
                    draft.duration,
                    draft.level,
                    draft.blockAppAccess,
                    draft.blockComments,
                    draft.hidePublicProfile,
                    draft.blockPointEarning,
                    draft.blockStoreAccess,
                    draft.penaltyPoints,
                    draft.hidePublicProfile,
                )
            },
            onUnbanUser = { user ->
                onSetBanStatus(
                    user.userId,
                    user.username,
                    false,
                    "",
                    BanDurationOption.PERMANENT,
                    SanctionLevel.NONE,
                    false,
                    false,
                    false,
                    false,
                    false,
                    0,
                    false,
                )
            },
            onForceRenameHandle = onForceRenameHandle,
        )
    }
}

@Composable
private fun AdminManualBanCard(
    busy: Boolean,
    onApplySanction: (uid: String, draft: SanctionDraft) -> Unit,
) {
    var targetUid by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf(SanctionDraft()) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingManualConfirm by remember { mutableStateOf<String?>(null) }

    pendingManualConfirm?.let { cleanUid ->
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { pendingManualConfirm = null },
            title = { Text("Confirmar sanción ${draft.level.label}") },
            text = {
                Text(
                    buildString {
                        append("¿Aplicar sanción ${draft.level.label} a $cleanUid durante ${draft.duration.label}?")
                        if (draft.penaltyPoints > 0) append(" Se descontarán ${draft.penaltyPoints} pts (permite saldo negativo).")
                        append("\nMotivo: ${draft.reason}")
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingManualConfirm = null
                        onApplySanction(cleanUid, draft)
                        targetUid = ""
                        draft = SanctionDraft()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = parseHexColorOrFallback(draft.level.accentHex, KoriPalette.ErrorRed),
                    ),
                ) {
                    Text("Aplicar sanción", color = KoriPalette.TextPrimary)
                }
            },
            dismissButton = { TextButton(onClick = { pendingManualConfirm = null }) { Text("Cancelar") } },
        )
    }

    val tierAccent = parseHexColorOrFallback(draft.level.accentHex, KoriPalette.ErrorRed)

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        borderColor = tierAccent.copy(alpha = 0.45f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = tierAccent)
                Text("Sanción rápida por UID", style = MaterialTheme.typography.titleMedium, color = KoriPalette.TextPrimary)
            }
            OutlinedTextField(
                value = targetUid,
                onValueChange = { targetUid = it },
                label = { Text("UID de la cuenta") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_ban_uid_input"),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )
            SanctionConfigSection(
                draft = draft,
                onDraftChange = { draft = it },
                testTagPrefix = "admin_manual_sanction",
            )
            error?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed) }
            Button(
                onClick = {
                    val cleanUid = targetUid.trim()
                    if (cleanUid.isEmpty()) {
                        error = "Ingresa un UID válido."
                        return@Button
                    }
                    if (!draft.hasAnyRestriction) {
                        error = "Selecciona al menos una restricción."
                        return@Button
                    }
                    error = null
                    pendingManualConfirm = cleanUid
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_ban_submit_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = tierAccent, contentColor = KoriPalette.TextPrimary),
            ) {
                Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Aplicar sanción ${draft.level.label}", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SanctionConfigSection(
    draft: SanctionDraft,
    onDraftChange: (SanctionDraft) -> Unit,
    testTagPrefix: String,
) {
    val presetTheme = LocalArcticTheme.current
    var showOverrides by remember { mutableStateOf(false) }
    var customPenaltyText by remember(draft.penaltyPoints) {
        mutableStateOf(if (draft.penaltyPoints > 0) draft.penaltyPoints.toString() else "")
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Nivel de sanción", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SanctionLevel.selectableTiers.forEach { tier ->
                val selected = draft.level == tier
                val accent = parseHexColorOrFallback(tier.accentHex, KoriPalette.ErrorRed)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onDraftChange(draft.withLevel(tier)) }
                        .testTag("${testTagPrefix}_tier_${tier.name.lowercase()}"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) accent.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else presetTheme.glassBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = tier.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) accent else KoriPalette.TextPrimary,
                        )
                        Text(
                            text = when (tier) {
                                SanctionLevel.LOW -> "Comentar"
                                SanctionLevel.MEDIUM -> "Sin tienda/pts"
                                SanctionLevel.HIGH -> "Acceso total"
                                SanctionLevel.NONE -> ""
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) accent else KoriPalette.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Text(draft.level.summary, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextSecondary)

        // Collapsible individual restriction overrides
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { showOverrides = !showOverrides }
                .testTag("${testTagPrefix}_toggle_overrides"),
            shape = RoundedCornerShape(12.dp),
            color = presetTheme.glassSurfaceElevated,
            border = BorderStroke(1.dp, presetTheme.glassBorder),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Ajustar restricciones puntuales", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary)
                Icon(
                    imageVector = if (showOverrides) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = presetTheme.primaryAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        AnimatedVisibility(visible = showOverrides) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SanctionToggleRow("Bloquear acceso a la app", draft.blockAppAccess) { onDraftChange(draft.copy(blockAppAccess = it)) }
                SanctionToggleRow("Bloquear comentarios", draft.blockComments) { onDraftChange(draft.copy(blockComments = it)) }
                SanctionToggleRow("Ocultar perfil público y @usuario", draft.hidePublicProfile) { onDraftChange(draft.copy(hidePublicProfile = it)) }
                SanctionToggleRow("Impedir ganar puntos", draft.blockPointEarning) { onDraftChange(draft.copy(blockPointEarning = it)) }
                SanctionToggleRow("Bloquear tienda y canjes", draft.blockStoreAccess) { onDraftChange(draft.copy(blockStoreAccess = it)) }
            }
        }

        Text("Duración", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
        BanDurationSelectorRow(selected = draft.duration, onSelect = { onDraftChange(draft.copy(duration = it)) })

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BanReasonPresets.forEach { preset ->
                val selected = draft.reason == preset
                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onDraftChange(draft.copy(reason = preset)) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) KoriPalette.ErrorRed.copy(alpha = 0.2f) else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(1.dp, if (selected) KoriPalette.ErrorRed else presetTheme.glassBorder),
                ) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(preset, style = MaterialTheme.typography.labelSmall, color = if (selected) KoriPalette.ErrorRed else KoriPalette.TextSecondary)
                    }
                }
            }
        }
        OutlinedTextField(
            value = draft.reason,
            onValueChange = { if (it.length <= 240) onDraftChange(draft.copy(reason = it)) },
            label = { Text("Motivo de sanción") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = adminInputColors(),
        )

        // Points penalty presets + manual field (allows negative balance)
        Text("Penalización de puntos (permite saldo negativo)", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PenaltyPointPresets.forEach { pts ->
                val selected = draft.penaltyPoints == pts
                val label = if (pts == 0) "0 pts" else "-$pts"
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            customPenaltyText = if (pts > 0) pts.toString() else ""
                            onDraftChange(draft.copy(penaltyPoints = pts))
                        }
                        .testTag("${testTagPrefix}_penalty_$pts"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) KoriPalette.ErrorRed.copy(alpha = 0.20f) else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(1.dp, if (selected) KoriPalette.ErrorRed else presetTheme.glassBorder),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) KoriPalette.ErrorRed else KoriPalette.TextSecondary,
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = customPenaltyText,
            onValueChange = { typed ->
                val digits = typed.filter { it.isDigit() }.take(6)
                customPenaltyText = digits
                onDraftChange(draft.copy(penaltyPoints = digits.toIntOrNull()?.coerceIn(0, 100_000) ?: 0))
            },
            label = { Text("Descuento manual de puntos (opcional)") },
            prefix = { Text("-") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_penalty_input"),
            shape = RoundedCornerShape(14.dp),
            colors = adminInputColors(),
        )
    }
}

@Composable
private fun SanctionToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextPrimary, modifier = Modifier.weight(1f))
        com.example.ui.theme.StyledSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun BanDurationSelectorRow(
    selected: BanDurationOption,
    onSelect: (BanDurationOption) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BanDurationOption.entries.forEach { opt ->
            val isSelected = selected == opt
            Surface(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(opt) },
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) KoriPalette.ErrorRed.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
                border = BorderStroke(1.dp, if (isSelected) KoriPalette.ErrorRed else presetTheme.glassBorder),
            ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = opt.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) KoriPalette.ErrorRed else KoriPalette.TextSecondary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminCommunityAccountsDirectory(
    users: List<PublicUserProfile>,
    bansByUser: Map<String, UserBanRecord>,
    grantsByUser: Map<String, UserAdminGrant>,
    staffRoles: List<AdminRoleRecord>,
    reports: List<ModerationReport>,
    warnings: List<UserWarningRecord>,
    breakdowns: Map<String, AccountPointsBreakdown>,
    adminAccess: AdminAccessState,
    currentUserId: String,
    initialInspectUid: String,
    busy: Boolean,
    onRequestBreakdown: (uid: String, forceRefresh: Boolean) -> Unit,
    onAddWarningOrNote: (uid: String, ModerationNoteKind, WarningSeverity, String, () -> Unit) -> Unit,
    onToggleWarningActive: (warningId: String, active: Boolean) -> Unit,
    onQuickGiftUser: (uid: String) -> Unit,
    onBanUser: (PublicUserProfile, SanctionDraft) -> Unit,
    onUnbanUser: (PublicUserProfile) -> Unit,
    onForceRenameHandle: (String, String, String, () -> Unit) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val clipboard = LocalClipboardManager.current
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AccountFilter.ALL) }
    var sort by remember { mutableStateOf(AccountSort.RECENT) }
    var expandedUid by remember(initialInspectUid) { mutableStateOf(initialInspectUid) }
    var renameTarget by remember { mutableStateOf<PublicUserProfile?>(null) }
    var banDialogTarget by remember { mutableStateOf<PublicUserProfile?>(null) }

    LaunchedEffect(initialInspectUid) {
        if (initialInspectUid.isNotBlank()) {
            expandedUid = initialInspectUid
            onRequestBreakdown(initialInspectUid, false)
        }
    }

    val rolesByUid = remember(staffRoles) { staffRoles.associateBy { it.userId } }
    val staffUids = remember(staffRoles) { staffRoles.filter { it.active }.map { it.userId }.toSet() }
    val reportsReceivedByUid = remember(reports) {
        reports.groupBy { it.targetUserId.ifBlank { if (it.reportType.name == "PROFILE") it.targetId else "" } }
            .filterKeys { it.isNotBlank() }
    }
    val reportsFiledByUid = remember(reports) { reports.groupBy { it.reporterId }.filterKeys { it.isNotBlank() } }
    val warningsByUid = remember(warnings) { warnings.groupBy { it.targetUserId } }

    renameTarget?.let { user ->
        ForceRenameHandleDialog(
            user = user, busy = busy,
            onDismiss = { renameTarget = null },
            onConfirm = { newHandle, reason ->
                onForceRenameHandle(user.userId, newHandle, reason) { renameTarget = null }
            },
        )
    }

    banDialogTarget?.let { user ->
        var dialogDraft by remember(user.userId) { mutableStateOf(SanctionDraft()) }
        val accent = parseHexColorOrFallback(dialogDraft.level.accentHex, KoriPalette.ErrorRed)
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { banDialogTarget = null },
            title = { Text("Sancionar a ${user.username}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SanctionConfigSection(
                        draft = dialogDraft,
                        onDraftChange = { dialogDraft = it },
                        testTagPrefix = "admin_dialog_sanction",
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onBanUser(user, dialogDraft); banDialogTarget = null },
                    enabled = !busy && dialogDraft.hasAnyRestriction,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                ) {
                    Text("Aplicar ${dialogDraft.level.label}", color = KoriPalette.TextPrimary)
                }
            },
            dismissButton = { TextButton(onClick = { banDialogTarget = null }) { Text("Cancelar") } },
        )
    }

    val filteredSorted = remember(users, search, filter, sort, bansByUser, grantsByUser, staffUids, reportsReceivedByUid) {
        val q = search.trim()
        val matched = users.filter { u ->
            val matchQuery = q.isEmpty() ||
                u.username.contains(q, ignoreCase = true) ||
                u.handle.contains(q.removePrefix("@"), ignoreCase = true) ||
                u.userId.contains(q, ignoreCase = true)
            val isBanned = bansByUser[u.userId]?.isActiveAt() == true
            val matchFilter = when (filter) {
                AccountFilter.ALL -> true
                AccountFilter.ACTIVE -> !isBanned
                AccountFilter.BANNED -> isBanned
                AccountFilter.STAFF -> u.userId in staffUids
                AccountFilter.WITH_BONUS -> (grantsByUser[u.userId]?.bonusPoints ?: 0) > 0
                AccountFilter.WITH_REPORTS -> !reportsReceivedByUid[u.userId].isNullOrEmpty()
            }
            matchQuery && matchFilter
        }
        when (sort) {
            AccountSort.RECENT -> matched.sortedByDescending { it.updatedAtMs }
            AccountSort.POINTS -> matched.sortedByDescending { grantsByUser[it.userId]?.bonusPoints ?: 0 }
            AccountSort.EPISODES -> matched.sortedByDescending { it.watchedEpisodesCount }
            AccountSort.REPORTS -> matched.sortedByDescending { reportsReceivedByUid[it.userId]?.size ?: 0 }
        }
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth().testTag("admin_accounts_directory"),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Expedientes de cuentas (${filteredSorted.size})",
                style = MaterialTheme.typography.titleMedium,
                color = KoriPalette.TextPrimary,
            )
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filtrar por @usuario, nombre o UID…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = presetTheme.primaryAccent) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_accounts_search"),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountFilter.entries.forEach { opt ->
                    val selected = filter == opt
                    Surface(
                        modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { filter = opt },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) presetTheme.primaryAccent else presetTheme.glassBorder),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(opt.label, style = MaterialTheme.typography.labelSmall, color = if (selected) presetTheme.primaryAccent else KoriPalette.TextSecondary)
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountSort.entries.forEach { opt ->
                    val selected = sort == opt
                    Surface(
                        modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { sort = opt },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) KoriPalette.BadgeAmber.copy(alpha = 0.2f) else presetTheme.glassSurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) KoriPalette.BadgeAmber else presetTheme.glassBorder),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(opt.label, style = MaterialTheme.typography.labelSmall, color = if (selected) KoriPalette.BadgeAmber else KoriPalette.TextSecondary)
                        }
                    }
                }
            }

            if (filteredSorted.isEmpty()) {
                Text("Sin usuarios que coincidan.", style = MaterialTheme.typography.bodySmall, color = KoriPalette.TextSecondary)
            } else {
                filteredSorted.forEach { user ->
                    val banRecord = bansByUser[user.userId]
                    val isBanned = banRecord?.isActiveAt() == true
                    val isExpanded = expandedUid == user.userId
                    val targetRole = rolesByUid[user.userId]
                    val isStaff = user.userId in staffUids
                    val isTargetSuperAdmin = user.adminIdentity.isAdminIdentity &&
                        user.adminIdentity.staffTitle.equals("Super Admin", ignoreCase = true)
                    val canModerate = adminAccess.canModerateTarget(
                        targetRole = targetRole,
                        isTargetSuperAdmin = isTargetSuperAdmin,
                        isTargetSelf = user.userId == currentUserId,
                    )
                    val userReportsRecv = reportsReceivedByUid[user.userId].orEmpty()
                    val userReportsFiled = reportsFiledByUid[user.userId].orEmpty()
                    val userWarnings = warningsByUid[user.userId].orEmpty()
                    val userGrant = grantsByUser[user.userId]
                    val breakdown = breakdowns[user.userId]

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = presetTheme.glassSurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            when {
                                isBanned -> parseHexColorOrFallback(banRecord.effectiveSanctionLevel.accentHex, KoriPalette.ErrorRed).copy(alpha = 0.55f)
                                isExpanded -> presetTheme.primaryAccent.copy(alpha = 0.6f)
                                else -> presetTheme.glassBorder
                            },
                        ),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedUid = if (isExpanded) "" else user.userId
                                        if (!isExpanded) onRequestBreakdown(user.userId, false)
                                    },
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ModularFramedAvatar(
                                    avatarType = user.avatarType, avatarValue = user.avatarValue,
                                    username = user.username, frameConfig = user.activeFrame,
                                    size = 44.dp, animate = false,
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        VerifiedIdentityName(
                                            text = user.displayIdentity, profile = user,
                                            textStyle = MaterialTheme.typography.titleSmall,
                                            defaultColor = KoriPalette.TextPrimary,
                                            badgeSize = 14.dp, animateBadge = false,
                                        )
                                        if (isStaff && targetRole != null) {
                                            BadgeTag("${targetRole.staffLevel.label} · ${targetRole.staffLevel.level}", staffLevelColor(targetRole.staffLevel))
                                        } else if (isTargetSuperAdmin) {
                                            BadgeTag("Super Admin", staffLevelColor(StaffRoleLevel.SUPER_ADMIN))
                                        }
                                        if (isBanned) {
                                            val tier = banRecord.effectiveSanctionLevel
                                            BadgeTag(tier.label, parseHexColorOrFallback(tier.accentHex, KoriPalette.ErrorRed))
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append("${user.watchedEpisodesCount} eps")
                                            if ((userGrant?.penaltyPoints ?: 0) > 0) append(" • -${userGrant?.penaltyPoints} pts")
                                            if (userReportsRecv.isNotEmpty()) append(" • ${userReportsRecv.size} rep.")
                                            if (userWarnings.count { it.active && it.kind == ModerationNoteKind.WARNING } > 0) {
                                                append(" • ${userWarnings.count { it.active && it.kind == ModerationNoteKind.WARNING }} adv.")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KoriPalette.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        expandedUid = if (isExpanded) "" else user.userId
                                        if (!isExpanded) onRequestBreakdown(user.userId, false)
                                    },
                                    modifier = Modifier.testTag("admin_dossier_toggle_${user.userId}"),
                                ) {
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = "Expandir expediente",
                                        tint = presetTheme.primaryAccent,
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                AccountDossierPanel(
                                    user = user,
                                    banRecord = banRecord,
                                    grant = userGrant,
                                    breakdown = breakdown,
                                    canModerate = canModerate,
                                    reportsReceivedCount = userReportsRecv.size,
                                    reportsFiledCount = userReportsFiled.size,
                                    warnings = userWarnings,
                                    busy = busy,
                                    onCopyUid = { clipboard.setText(AnnotatedString(user.userId)) },
                                    onAddWarningOrNote = { kind, sev, msg, onDone ->
                                        onAddWarningOrNote(user.userId, kind, sev, msg, onDone)
                                    },
                                    onToggleWarningActive = onToggleWarningActive,
                                    onQuickGift = { onQuickGiftUser(user.userId) },
                                    onRename = { renameTarget = user },
                                    onBan = { banDialogTarget = user },
                                    onUnban = { onUnbanUser(user) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountDossierPanel(
    user: PublicUserProfile,
    banRecord: UserBanRecord?,
    grant: UserAdminGrant?,
    breakdown: AccountPointsBreakdown?,
    canModerate: Boolean,
    reportsReceivedCount: Int,
    reportsFiledCount: Int,
    warnings: List<UserWarningRecord>,
    busy: Boolean,
    onCopyUid: () -> Unit,
    onAddWarningOrNote: (ModerationNoteKind, WarningSeverity, String, () -> Unit) -> Unit,
    onToggleWarningActive: (String, Boolean) -> Unit,
    onQuickGift: () -> Unit,
    onRename: () -> Unit,
    onBan: () -> Unit,
    onUnban: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    val isBanned = banRecord?.isActiveAt() == true
    var noteKind by remember(user.userId) { mutableStateOf(ModerationNoteKind.WARNING) }
    var severity by remember(user.userId) { mutableStateOf(WarningSeverity.NORMAL) }
    var message by remember(user.userId) { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Copyable UID row
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = presetTheme.glassSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "UID: ${user.userId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = KoriPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onCopyUid) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar UID", tint = presetTheme.primaryAccent, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Stats chips
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BadgeTag("Bonus: ${grant?.bonusPoints ?: 0} pts", KoriPalette.BadgeAmber)
            if ((grant?.penaltyPoints ?: 0) > 0) {
                BadgeTag("Penalización: -${grant?.penaltyPoints ?: 0} pts", KoriPalette.ErrorRed)
            }
            if (breakdown != null && !breakdown.isLoading && breakdown.errorMessage == null) {
                val balanceColor = if (breakdown.availablePoints < 0) KoriPalette.ErrorRed else KoriPalette.BadgeEmerald
                BadgeTag("Disp.: ${breakdown.availablePoints} pts", balanceColor)
                if (breakdown.penaltyPoints > 0 && (grant?.penaltyPoints ?: 0) <= 0) {
                    BadgeTag("Penalización: -${breakdown.penaltyPoints} pts", KoriPalette.ErrorRed)
                }
                BadgeTag("Ítems: ${breakdown.ownedItemsCount}", presetTheme.primaryAccent)
            }
            BadgeTag("Rep. recibidos: $reportsReceivedCount", if (reportsReceivedCount > 0) KoriPalette.ErrorRed else KoriPalette.TextSecondary)
            BadgeTag("Rep. enviados: $reportsFiledCount", KoriPalette.TextSecondary)
            BadgeTag("Adv. activas: ${warnings.count { it.active && it.kind == ModerationNoteKind.WARNING }}", KoriPalette.BadgeAmber)
        }

        if (!canModerate) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = KoriPalette.BadgeAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, KoriPalette.BadgeAmber.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = KoriPalette.BadgeAmber, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Protegido por jerarquía: no puedes sancionar, advertir ni renombrar una cuenta de rango igual o superior.",
                        style = MaterialTheme.typography.labelSmall,
                        color = KoriPalette.BadgeAmber,
                    )
                }
            }
        }

        // Quick actions
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onQuickGift, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = KoriPalette.BadgeAmber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Regalar", color = KoriPalette.BadgeAmber)
            }
            OutlinedButton(onClick = onRename, enabled = !busy && canModerate, modifier = Modifier.heightIn(min = 48.dp).testTag("admin_rename_user_${user.userId}"), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.AlternateEmail, contentDescription = null, tint = if (canModerate) presetTheme.primaryAccent else KoriPalette.TextMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Alias @", color = if (canModerate) presetTheme.primaryAccent else KoriPalette.TextMuted)
            }
            if (isBanned) {
                OutlinedButton(
                    onClick = onUnban, enabled = !busy && canModerate,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (canModerate) KoriPalette.BadgeEmerald.copy(alpha = 0.6f) else KoriPalette.TextMuted.copy(alpha = 0.35f)),
                ) {
                    Text("Levantar sanción", color = if (canModerate) KoriPalette.BadgeEmerald else KoriPalette.TextMuted)
                }
            } else {
                OutlinedButton(
                    onClick = onBan, enabled = !busy && canModerate,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_ban_user_${user.userId}"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (canModerate) KoriPalette.ErrorRed.copy(alpha = 0.6f) else KoriPalette.TextMuted.copy(alpha = 0.35f)),
                ) {
                    Text("Sancionar", color = if (canModerate) KoriPalette.ErrorRed else KoriPalette.TextMuted)
                }
            }
        }

        // Warning / Internal note composer
        Surface(shape = RoundedCornerShape(12.dp), color = presetTheme.glassSurface, border = BorderStroke(1.dp, presetTheme.glassBorder)) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModerationNoteKind.entries.forEach { k ->
                        val selected = noteKind == k
                        Surface(
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable { noteKind = k },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                Text(
                                    text = if (k == ModerationNoteKind.WARNING) "Advertencia" else "Nota interna",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextSecondary,
                                )
                            }
                        }
                    }
                }
                if (noteKind == ModerationNoteKind.WARNING) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WarningSeverity.entries.forEach { s ->
                            val selected = severity == s
                            val accent = when (s) {
                                WarningSeverity.LOW -> KoriPalette.BadgeCyan
                                WarningSeverity.NORMAL -> KoriPalette.BadgeAmber
                                WarningSeverity.HIGH -> KoriPalette.ErrorRed
                            }
                            Surface(
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable { severity = s },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) accent.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
                                border = BorderStroke(1.dp, if (selected) accent else presetTheme.glassBorder),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(s.label, style = MaterialTheme.typography.labelSmall, color = if (selected) accent else KoriPalette.TextSecondary)
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = message,
                    onValueChange = { if (it.length <= 400) message = it },
                    placeholder = { Text(if (noteKind == ModerationNoteKind.WARNING) "Motivo de la advertencia…" else "Nota visible solo para staff…") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("admin_dossier_note_input_${user.userId}"),
                    shape = RoundedCornerShape(10.dp),
                    colors = adminInputColors(),
                )
                Button(
                    onClick = {
                        if (message.trim().length >= 2) {
                            onAddWarningOrNote(noteKind, severity, message.trim()) { message = "" }
                        }
                    },
                    enabled = !busy && canModerate && message.trim().length >= 2,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_dossier_note_submit_${user.userId}"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = presetTheme.primaryAccent, contentColor = presetTheme.onPrimaryAccent),
                ) {
                    Text("Registrar ${noteKind.label.lowercase()}", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Unified sanction history (warnings + notes + active ban)
        if (warnings.isNotEmpty() || banRecord != null) {
            Text("Historial de moderación", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            if (banRecord != null && banRecord.banned) {
                val tier = banRecord.effectiveSanctionLevel
                val tierAccent = parseHexColorOrFallback(tier.accentHex, KoriPalette.ErrorRed)
                Surface(shape = RoundedCornerShape(10.dp), color = tierAccent.copy(alpha = 0.14f)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Sanción ${tier.label} (${if (banRecord.isActiveAt()) "activa" else "expirada"}): ${banRecord.reason}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = tierAccent,
                        )
                        val restrictions = banRecord.activeRestrictionLabels
                        if (restrictions.isNotEmpty() || banRecord.penaltyPoints > 0) {
                            Text(
                                text = buildString {
                                    append(restrictions.joinToString(" • "))
                                    if (banRecord.penaltyPoints > 0) {
                                        if (isNotEmpty()) append(" • ")
                                        append("-${banRecord.penaltyPoints} pts")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = KoriPalette.TextSecondary,
                            )
                        }
                    }
                }
            }
            warnings.forEach { w ->
                val isWarn = w.kind == ModerationNoteKind.WARNING
                val dateLabel = remember(w.createdAtMs) {
                    if (w.createdAtMs <= 0L) "" else SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(w.createdAtMs))
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isWarn) KoriPalette.BadgeAmber.copy(alpha = 0.12f) else presetTheme.glassSurface,
                    border = BorderStroke(1.dp, presetTheme.glassBorder),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isWarn) Icons.Rounded.WarningAmber else Icons.Rounded.NoteAlt,
                            contentDescription = null,
                            tint = if (isWarn) KoriPalette.BadgeAmber else KoriPalette.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${w.kind.label}${if (isWarn) " · ${w.severity.label}" else ""}${if (!w.active) " (archivada)" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (w.active) KoriPalette.TextPrimary else KoriPalette.TextMuted,
                            )
                            Text(w.message, style = MaterialTheme.typography.bodySmall, color = KoriPalette.TextSecondary)
                            Text("$dateLabel • ${w.createdBy}", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextMuted)
                        }
                        TextButton(onClick = { onToggleWarningActive(w.warningId, !w.active) }, enabled = !busy) {
                            Text(if (w.active) "Archivar" else "Activar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForceRenameHandleDialog(
    user: PublicUserProfile,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (newHandle: String, reason: String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var newHandleInput by remember(user.userId) { mutableStateOf(user.handle) }
    var reason by remember(user.userId) { mutableStateOf("Moderación de alias") }
    val normalized = HandleValidator.normalize(newHandleInput)
    val formatError = HandleValidator.validateFormat(normalized)

    com.example.ui.theme.StyledAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renombrar @usuario") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Actual: ${user.formattedHandle.ifBlank { "sin @" }}", style = MaterialTheme.typography.bodySmall, color = KoriPalette.TextSecondary)
                OutlinedTextField(
                    value = newHandleInput,
                    onValueChange = { if (it.length <= 26) newHandleInput = it },
                    label = { Text("Nuevo @usuario") },
                    prefix = { Text("@") },
                    singleLine = true,
                    isError = formatError != null,
                    supportingText = {
                        Text(formatError ?: "Vista previa: @$normalized", color = if (formatError != null) KoriPalette.ErrorRed else presetTheme.primaryAccent)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("admin_force_rename_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = adminInputColors(),
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 120) reason = it },
                    label = { Text("Motivo del cambio") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = adminInputColors(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(normalized, reason) },
                enabled = !busy && formatError == null,
                modifier = Modifier.testTag("admin_force_rename_confirm"),
                colors = ButtonDefaults.buttonColors(containerColor = presetTheme.primaryAccent, contentColor = presetTheme.onPrimaryAccent),
            ) {
                Text("Aplicar alias", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
