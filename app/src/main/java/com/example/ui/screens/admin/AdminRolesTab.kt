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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AdminRoleRecord
import com.example.domain.model.AdminRoleTemplate
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.StaffRoleLevel
import com.example.ui.components.ModularFramedAvatar
import com.example.ui.components.VerifiedIdentityName
import com.example.ui.components.parseHexColorOrFallback
import com.example.ui.screens.profile.ColorSwatchPickerRow
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

private enum class RolesSubTab(val label: String) {
    ASSIGNMENTS("Asignaciones"),
    TEMPLATES("Plantillas de rol"),
}

fun LazyListScope.adminRolesTabItems(
    roles: List<AdminRoleRecord>,
    templates: List<AdminRoleTemplate>,
    users: List<PublicUserProfile>,
    busy: Boolean,
    onUpsertRole: (AdminRoleRecord, onSuccess: () -> Unit) -> Unit,
    onRevokeRole: (String) -> Unit,
    onSaveTemplate: (AdminRoleTemplate, onSuccess: () -> Unit) -> Unit,
    onDeleteTemplate: (String) -> Unit,
) {
    item(key = "admin_roles_root") {
        AdminRolesRootContent(
            roles = roles,
            templates = templates,
            users = users,
            busy = busy,
            onUpsertRole = onUpsertRole,
            onRevokeRole = onRevokeRole,
            onSaveTemplate = onSaveTemplate,
            onDeleteTemplate = onDeleteTemplate,
        )
    }
}

@Composable
private fun AdminRolesRootContent(
    roles: List<AdminRoleRecord>,
    templates: List<AdminRoleTemplate>,
    users: List<PublicUserProfile>,
    busy: Boolean,
    onUpsertRole: (AdminRoleRecord, onSuccess: () -> Unit) -> Unit,
    onRevokeRole: (String) -> Unit,
    onSaveTemplate: (AdminRoleTemplate, onSuccess: () -> Unit) -> Unit,
    onDeleteTemplate: (String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var activeSubTab by remember { mutableStateOf(RolesSubTab.ASSIGNMENTS) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RolesSubTab.entries.forEach { tab ->
                val selected = activeSubTab == tab
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { activeSubTab = tab }
                        .testTag("admin_roles_subtab_${tab.name.lowercase()}"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(1.dp, if (selected) presetTheme.primaryAccent else presetTheme.glassBorder),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = when (tab) {
                                RolesSubTab.ASSIGNMENTS -> "${tab.label} (${roles.size})"
                                RolesSubTab.TEMPLATES -> "${tab.label} (${templates.size})"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (activeSubTab == RolesSubTab.TEMPLATES) {
            AdminRoleTemplatesSection(
                templates = templates,
                busy = busy,
                onSaveTemplate = onSaveTemplate,
                onDeleteTemplate = onDeleteTemplate,
            )
        } else {
            AdminRoleAssignmentsSection(
                roles = roles,
                templates = templates,
                users = users,
                busy = busy,
                onUpsertRole = onUpsertRole,
                onRevokeRole = onRevokeRole,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminRoleTemplatesSection(
    templates: List<AdminRoleTemplate>,
    busy: Boolean,
    onSaveTemplate: (AdminRoleTemplate, onSuccess: () -> Unit) -> Unit,
    onDeleteTemplate: (String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var editingId by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var accentHex by remember { mutableStateOf("#33C9FF") }
    var roleLevel by remember { mutableStateOf(StaffRoleLevel.MODERATOR.level) }
    var canCatalog by remember { mutableStateOf(false) }
    var canEvents by remember { mutableStateOf(false) }
    var canEconomy by remember { mutableStateOf(false) }
    var canGifts by remember { mutableStateOf(false) }
    var canModerate by remember { mutableStateOf(true) }
    var canReports by remember { mutableStateOf(true) }
    var canCustomize by remember { mutableStateOf(false) }
    var canAudit by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<AdminRoleTemplate?>(null) }

    fun resetTemplateForm() {
        editingId = ""
        name = ""
        description = ""
        accentHex = "#33C9FF"
        roleLevel = StaffRoleLevel.MODERATOR.level
        canCatalog = false
        canEvents = false
        canEconomy = false
        canGifts = false
        canModerate = true
        canReports = true
        canCustomize = false
        canAudit = false
        errorMsg = null
    }

    pendingDelete?.let { tpl ->
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Eliminar plantilla") },
            text = { Text("¿Eliminar la plantilla '${tpl.name}'? Las asignaciones existentes conservarán sus permisos actuales.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTemplate(tpl.templateId)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.ErrorRed),
                ) {
                    Text("Eliminar", color = KoriPalette.TextPrimary)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") } },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().testTag("admin_role_template_form"),
            shape = RoundedCornerShape(22.dp),
            borderColor = presetTheme.primaryAccent.copy(alpha = 0.45f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (editingId.isBlank()) "Nueva plantilla de rol" else "Editar plantilla",
                    style = MaterialTheme.typography.titleMedium,
                    color = KoriPalette.TextPrimary,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    label = { Text("Nombre (ej. Moderador de comunidad)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_template_name_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 160) description = it },
                    label = { Text("Descripción breve") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
                ColorSwatchPickerRow(label = "Color distintivo", selectedHex = accentHex, onSelectHex = { accentHex = it })

                StaffRankLevelSelector(
                    selectedLevel = roleLevel,
                    onSelectLevel = { roleLevel = it.level },
                    testTagPrefix = "admin_template_level",
                )

                CapabilityToggleList(
                    canCatalog = canCatalog, onCatalog = { canCatalog = it },
                    canEvents = canEvents, onEvents = { canEvents = it },
                    canEconomy = canEconomy, onEconomy = { canEconomy = it },
                    canGifts = canGifts, onGifts = { canGifts = it },
                    canModerate = canModerate, onModerate = { canModerate = it },
                    canReports = canReports, onReports = { canReports = it },
                    canCustomize = canCustomize, onCustomize = { canCustomize = it },
                    canAudit = canAudit, onAudit = { canAudit = it },
                )

                errorMsg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed) }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editingId.isNotBlank()) {
                        TextButton(
                            onClick = { resetTemplateForm() },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Cancelar")
                        }
                    }
                    Button(
                        onClick = {
                            if (name.trim().length < 2) {
                                errorMsg = "Ingresa un nombre válido para la plantilla."
                                return@Button
                            }
                            errorMsg = null
                            onSaveTemplate(
                                AdminRoleTemplate(
                                    templateId = editingId,
                                    name = name.trim(),
                                    description = description.trim(),
                                    accentColorHex = accentHex,
                                    roleLevel = StaffRoleLevel.normalizeDelegated(roleLevel),
                                    canManageCatalog = canCatalog,
                                    canManageEvents = canEvents,
                                    canManageEconomy = canEconomy,
                                    canGrantRewards = canGifts,
                                    canModerateUsers = canModerate,
                                    canManageReports = canReports,
                                    canCustomizeIdentity = canCustomize,
                                    canViewAuditLogs = canAudit,
                                ),
                            ) {
                                resetTemplateForm()
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("admin_save_template_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = presetTheme.primaryAccent, contentColor = presetTheme.onPrimaryAccent),
                    ) {
                        Text(if (editingId.isBlank()) "Guardar plantilla" else "Actualizar plantilla", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (templates.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Crea plantillas reutilizables para asignar permisos sin configurar uno por uno.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        } else {
            templates.forEach { tpl ->
                val accent = parseHexColorOrFallback(tpl.accentColorHex, presetTheme.primaryAccent)
                GlassCard(
                    modifier = Modifier.fillMaxWidth().testTag("admin_template_row_${tpl.templateId}"),
                    shape = RoundedCornerShape(18.dp),
                    borderColor = accent.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(tpl.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accent)
                                    BadgeTag("Nv. ${StaffRoleLevel.normalizeDelegated(tpl.roleLevel)}", accent)
                                }
                                if (tpl.description.isNotBlank()) {
                                    Text(tpl.description, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextSecondary)
                                }
                            }
                            Row {
                                IconButton(onClick = {
                                    editingId = tpl.templateId
                                    name = tpl.name
                                    description = tpl.description
                                    accentHex = tpl.accentColorHex
                                    roleLevel = StaffRoleLevel.normalizeDelegated(tpl.roleLevel)
                                    canCatalog = tpl.canManageCatalog
                                    canEvents = tpl.canManageEvents
                                    canEconomy = tpl.canManageEconomy
                                    canGifts = tpl.canGrantRewards
                                    canModerate = tpl.canModerateUsers
                                    canReports = tpl.canManageReports
                                    canCustomize = tpl.canCustomizeIdentity
                                    canAudit = tpl.canViewAuditLogs
                                    errorMsg = null
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar plantilla", tint = presetTheme.primaryAccent)
                                }
                                IconButton(onClick = { pendingDelete = tpl }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar plantilla", tint = KoriPalette.ErrorRed)
                                }
                            }
                        }
                        RoleCapabilitiesFlow(
                            canCatalog = tpl.canManageCatalog,
                            canEvents = tpl.canManageEvents,
                            canEconomy = tpl.canManageEconomy,
                            canGifts = tpl.canGrantRewards,
                            canModerate = tpl.canModerateUsers,
                            canReports = tpl.canManageReports,
                            canCustomize = tpl.canCustomizeIdentity,
                            canAudit = tpl.canViewAuditLogs,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminRoleAssignmentsSection(
    roles: List<AdminRoleRecord>,
    templates: List<AdminRoleTemplate>,
    users: List<PublicUserProfile>,
    busy: Boolean,
    onUpsertRole: (AdminRoleRecord, onSuccess: () -> Unit) -> Unit,
    onRevokeRole: (String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var userSearch by remember { mutableStateOf("") }
    var targetUid by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var displayLabel by remember { mutableStateOf(StaffRoleLevel.SUPPORT.label) }
    var roleLevel by remember { mutableStateOf(StaffRoleLevel.SUPPORT.level) }
    var templateId by remember { mutableStateOf("") }
    var templateName by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(true) }
    var canCatalog by remember { mutableStateOf(false) }
    var canEvents by remember { mutableStateOf(false) }
    var canEconomy by remember { mutableStateOf(false) }
    var canGifts by remember { mutableStateOf(false) }
    var canModerate by remember { mutableStateOf(false) }
    var canReports by remember { mutableStateOf(false) }
    var canCustomize by remember { mutableStateOf(false) }
    var canAudit by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var pendingRevokeRole by remember { mutableStateOf<AdminRoleRecord?>(null) }

    fun resetRoleForm(keepUid: String = "") {
        targetUid = keepUid
        email = ""
        displayLabel = StaffRoleLevel.SUPPORT.label
        roleLevel = StaffRoleLevel.SUPPORT.level
        templateId = ""
        templateName = ""
        active = true
        canCatalog = false
        canEvents = false
        canEconomy = false
        canGifts = false
        canModerate = false
        canReports = false
        canCustomize = false
        canAudit = false
        formError = null
    }

    fun loadRoleFormFor(user: PublicUserProfile?, existing: AdminRoleRecord?) {
        if (existing != null) {
            targetUid = existing.userId
            email = existing.email
            displayLabel = existing.displayLabel
            roleLevel = StaffRoleLevel.normalizeDelegated(existing.roleLevel)
            templateId = existing.templateId
            templateName = existing.templateName
            active = existing.active
            canCatalog = existing.canManageCatalog
            canEvents = existing.canManageEvents
            canEconomy = existing.canManageEconomy
            canGifts = existing.canGrantRewards
            canModerate = existing.canModerateUsers
            canReports = existing.canManageReports
            canCustomize = existing.canCustomizeIdentity
            canAudit = existing.canViewAuditLogs
            formError = null
        } else {
            resetRoleForm(keepUid = user?.userId.orEmpty())
        }
    }

    pendingRevokeRole?.let { target ->
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { pendingRevokeRole = null },
            title = { Text("Revocar rol delegado") },
            text = { Text("Se eliminarán los privilegios de ${target.displayLabel} (${target.email.ifBlank { target.userId }}).") },
            confirmButton = {
                Button(
                    onClick = { onRevokeRole(target.userId); pendingRevokeRole = null },
                    colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.ErrorRed),
                ) {
                    Text("Revocar", color = KoriPalette.TextPrimary)
                }
            },
            dismissButton = { TextButton(onClick = { pendingRevokeRole = null }) { Text("Cancelar") } },
        )
    }

    val filteredUsers = remember(users, userSearch) {
        val q = userSearch.trim()
        if (q.isEmpty()) users else users.filter {
            it.username.contains(q, ignoreCase = true) ||
                it.handle.contains(q.removePrefix("@"), ignoreCase = true) ||
                it.userId.contains(q, ignoreCase = true)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().testTag("admin_roles_form_card"),
            shape = RoundedCornerShape(22.dp),
            borderColor = presetTheme.primaryAccent.copy(alpha = 0.45f),
            contentPadding = PaddingValues(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = KoriPalette.BadgeAmber)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Delegar permisos por cuenta", style = MaterialTheme.typography.titleMedium, color = KoriPalette.TextPrimary)
                        Text("Solo el Super Admin puede crear, editar o revocar roles.", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextSecondary)
                    }
                }

                OutlinedTextField(
                    value = userSearch,
                    onValueChange = { userSearch = it },
                    placeholder = { Text("Buscar cuenta por @usuario, nombre o UID…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = presetTheme.primaryAccent) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_role_user_search"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )

                if (filteredUsers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        filteredUsers.forEach { user ->
                            val selected = targetUid == user.userId
                            val existingRole = roles.firstOrNull { it.userId == user.userId }
                            val badgeLevel = existingRole?.takeIf { it.active }?.staffLevel
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        loadRoleFormFor(user = user, existing = existingRole)
                                    }
                                    .testTag("admin_role_pick_${user.userId}"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) presetTheme.activePillBg else presetTheme.glassSurfaceElevated,
                                border = BorderStroke(1.dp, if (selected) presetTheme.primaryAccent else presetTheme.glassBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ModularFramedAvatar(
                                        avatarType = user.avatarType, avatarValue = user.avatarValue,
                                        username = user.username, frameConfig = user.activeFrame,
                                        size = 28.dp, animate = false,
                                    )
                                    VerifiedIdentityName(
                                        text = if (user.formattedHandle.isNotBlank()) user.formattedHandle else user.username,
                                        profile = user, textStyle = MaterialTheme.typography.labelMedium,
                                        defaultColor = if (selected) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                        badgeSize = 13.dp, animateBadge = false,
                                    )
                                    if (badgeLevel != null && badgeLevel != StaffRoleLevel.USER) {
                                        BadgeTag("Nv. ${badgeLevel.level}", staffLevelColor(badgeLevel))
                                    }
                                }
                            }
                        }
                    }
                }

                if (templates.isNotEmpty()) {
                    Text("Aplicar plantilla base", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        templates.forEach { tpl ->
                            val selected = templateId == tpl.templateId
                            val accent = parseHexColorOrFallback(tpl.accentColorHex, presetTheme.primaryAccent)
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        templateId = tpl.templateId
                                        templateName = tpl.name
                                        displayLabel = tpl.name
                                        roleLevel = StaffRoleLevel.normalizeDelegated(tpl.roleLevel)
                                        canCatalog = tpl.canManageCatalog
                                        canEvents = tpl.canManageEvents
                                        canEconomy = tpl.canManageEconomy
                                        canGifts = tpl.canGrantRewards
                                        canModerate = tpl.canModerateUsers
                                        canReports = tpl.canManageReports
                                        canCustomize = tpl.canCustomizeIdentity
                                        canAudit = tpl.canViewAuditLogs
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accent.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
                                border = BorderStroke(1.dp, if (selected) accent else presetTheme.glassBorder),
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                                    Text("${tpl.name} · Nv. ${StaffRoleLevel.normalizeDelegated(tpl.roleLevel)}", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = targetUid,
                    onValueChange = { typed ->
                        val existing = roles.firstOrNull { it.userId == typed.trim() }
                        if (existing != null) {
                            loadRoleFormFor(user = users.firstOrNull { it.userId == typed.trim() }, existing = existing)
                        } else if (typed.trim() != targetUid.trim()) {
                            resetRoleForm(keepUid = typed)
                        } else {
                            targetUid = typed
                        }
                    },
                    label = { Text("UID de la cuenta") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_role_uid_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                )
                val selectedUserHasRole = targetUid.trim().isNotEmpty() && roles.any { it.userId == targetUid.trim() }
                if (targetUid.trim().isNotEmpty()) {
                    Text(
                        text = if (selectedUserHasRole) "Editando rol existente de ${targetUid.trim()}" else "Nuevo rol limpio para ${targetUid.trim()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedUserHasRole) KoriPalette.BadgeAmber else KoriPalette.BadgeEmerald,
                    )
                }

                StaffRankLevelSelector(
                    selectedLevel = roleLevel,
                    onSelectLevel = { chosen ->
                        roleLevel = chosen.level
                        if (displayLabel.isBlank() || displayLabel in StaffRoleLevel.assignableLevels.map { it.label }) {
                            displayLabel = chosen.label
                        }
                    },
                    testTagPrefix = "admin_role_level",
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = displayLabel,
                        onValueChange = { if (it.length <= 40) displayLabel = it },
                        label = { Text("Etiqueta") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = adminInputColors(),
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { if (it.length <= 120) email = it },
                        label = { Text("Correo (opcional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(14.dp),
                        colors = adminInputColors(),
                    )
                }

                RoleToggleRow("Rol activo", active) { active = it }
                CapabilityToggleList(
                    canCatalog = canCatalog, onCatalog = { canCatalog = it },
                    canEvents = canEvents, onEvents = { canEvents = it },
                    canEconomy = canEconomy, onEconomy = { canEconomy = it },
                    canGifts = canGifts, onGifts = { canGifts = it },
                    canModerate = canModerate, onModerate = { canModerate = it },
                    canReports = canReports, onReports = { canReports = it },
                    canCustomize = canCustomize, onCustomize = { canCustomize = it },
                    canAudit = canAudit, onAudit = { canAudit = it },
                )

                formError?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed) }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (targetUid.isNotBlank()) {
                        TextButton(
                            onClick = { resetRoleForm() },
                            enabled = !busy,
                            modifier = Modifier.heightIn(min = 50.dp).testTag("admin_clear_role_form_button"),
                        ) {
                            Text("Limpiar")
                        }
                    }
                    Button(
                        onClick = {
                            val cleanUid = targetUid.trim()
                            if (cleanUid.isEmpty() || cleanUid == "guest") {
                                formError = "Ingresa un UID de cuenta válido."
                                return@Button
                            }
                            if (displayLabel.trim().isEmpty()) {
                                formError = "Asigna una etiqueta al rol."
                                return@Button
                            }
                            formError = null
                            onUpsertRole(
                                AdminRoleRecord(
                                    userId = cleanUid,
                                    email = email.trim(),
                                    displayLabel = displayLabel.trim(),
                                    roleLevel = StaffRoleLevel.normalizeDelegated(roleLevel),
                                    canManageCatalog = canCatalog,
                                    canManageEvents = canEvents,
                                    canManageEconomy = canEconomy,
                                    canGrantRewards = canGifts,
                                    canModerateUsers = canModerate,
                                    canManageReports = canReports,
                                    canCustomizeIdentity = canCustomize,
                                    canViewAuditLogs = canAudit,
                                    templateId = templateId,
                                    templateName = templateName,
                                    active = active,
                                ),
                            ) {
                                resetRoleForm()
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("admin_save_role_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = presetTheme.primaryAccent, contentColor = presetTheme.onPrimaryAccent),
                    ) {
                        Text("Guardar rol delegado", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Visual Access Matrix
        if (roles.isNotEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().testTag("admin_roles_matrix_card"),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Matriz visual de acceso", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = KoriPalette.TextPrimary)
                    Column(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val cols = listOf("Cat", "Evt", "Eco", "Reg", "Mod", "Rep", "Per", "Aud")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Cuenta", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextMuted, modifier = Modifier.size(width = 112.dp, height = 20.dp))
                            cols.forEach { col ->
                                Text(col, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = KoriPalette.TextSecondary, modifier = Modifier.size(width = 34.dp, height = 20.dp))
                            }
                        }
                        roles.sortedByDescending { it.roleLevel }.forEach { r ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${r.displayLabel.ifBlank { r.userId.take(8) }} (Nv.${r.staffLevel.level})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (r.active) KoriPalette.TextPrimary else KoriPalette.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.size(width = 112.dp, height = 22.dp),
                                )
                                listOf(
                                    r.canManageCatalog, r.canManageEvents, r.canManageEconomy, r.canGrantRewards,
                                    r.canModerateUsers, r.canManageReports, r.canCustomizeIdentity, r.canViewAuditLogs,
                                ).forEach { allowed ->
                                    Box(modifier = Modifier.size(width = 34.dp, height = 22.dp), contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (allowed && r.active) Icons.Rounded.CheckCircle else Icons.Rounded.RemoveCircleOutline,
                                            contentDescription = if (allowed && r.active) "Permitido" else "Denegado",
                                            tint = if (allowed && r.active) KoriPalette.BadgeEmerald else KoriPalette.TextMuted.copy(alpha = 0.45f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Text("Roles asignados (${roles.size})", style = MaterialTheme.typography.titleMedium, color = KoriPalette.TextPrimary)
        if (roles.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Text("No hay administradores delegados configurados.", style = MaterialTheme.typography.bodyMedium, color = KoriPalette.TextSecondary)
            }
        } else {
            roles.sortedByDescending { it.roleLevel }.forEach { role ->
                val levelColor = staffLevelColor(role.staffLevel)
                GlassCard(
                    modifier = Modifier.fillMaxWidth().testTag("admin_role_row_${role.userId}"),
                    shape = RoundedCornerShape(18.dp),
                    borderColor = if (role.active) levelColor.copy(alpha = 0.45f) else presetTheme.glassBorder,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${role.displayLabel}${if (!role.active) " (Pausado)" else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (role.active) KoriPalette.TextPrimary else KoriPalette.TextMuted,
                                    )
                                    BadgeTag("${role.staffLevel.label} · Nv. ${role.staffLevel.level}", levelColor)
                                }
                                Text(
                                    text = buildString {
                                        append(role.email.ifBlank { "UID: ${role.userId}" })
                                        if (role.templateName.isNotBlank()) append(" • Plantilla: ${role.templateName}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KoriPalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        loadRoleFormFor(user = users.firstOrNull { it.userId == role.userId }, existing = role)
                                    },
                                    enabled = !busy,
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar rol", tint = presetTheme.primaryAccent)
                                }
                                IconButton(onClick = { pendingRevokeRole = role }, enabled = !busy) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Revocar rol", tint = KoriPalette.ErrorRed)
                                }
                            }
                        }
                        RoleCapabilitiesFlow(
                            canCatalog = role.canManageCatalog,
                            canEvents = role.canManageEvents,
                            canEconomy = role.canManageEconomy,
                            canGifts = role.canGrantRewards,
                            canModerate = role.canModerateUsers,
                            canReports = role.canManageReports,
                            canCustomize = role.canCustomizeIdentity,
                            canAudit = role.canViewAuditLogs,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityToggleList(
    canCatalog: Boolean, onCatalog: (Boolean) -> Unit,
    canEvents: Boolean, onEvents: (Boolean) -> Unit,
    canEconomy: Boolean, onEconomy: (Boolean) -> Unit,
    canGifts: Boolean, onGifts: (Boolean) -> Unit,
    canModerate: Boolean, onModerate: (Boolean) -> Unit,
    canReports: Boolean, onReports: (Boolean) -> Unit,
    canCustomize: Boolean, onCustomize: (Boolean) -> Unit,
    canAudit: Boolean, onAudit: (Boolean) -> Unit,
) {
    RoleToggleRow("Gestionar catálogo de tienda", canCatalog, onCatalog)
    RoleToggleRow("Publicar eventos globales", canEvents, onEvents)
    RoleToggleRow("Configurar economía de puntos", canEconomy, onEconomy)
    RoleToggleRow("Enviar regalos y códigos", canGifts, onGifts)
    RoleToggleRow("Moderar cuentas y alias @", canModerate, onModerate)
    RoleToggleRow("Gestionar bandeja de reportes", canReports, onReports)
    RoleToggleRow("Personalizar identidad y emblemas", canCustomize, onCustomize)
    RoleToggleRow("Ver auditoría y alertas de seguridad", canAudit, onAudit)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoleCapabilitiesFlow(
    canCatalog: Boolean,
    canEvents: Boolean,
    canEconomy: Boolean,
    canGifts: Boolean,
    canModerate: Boolean,
    canReports: Boolean,
    canCustomize: Boolean,
    canAudit: Boolean,
) {
    val presetTheme = LocalArcticTheme.current
    val caps = buildList {
        if (canCatalog) add("Catálogo")
        if (canEvents) add("Eventos")
        if (canEconomy) add("Economía")
        if (canGifts) add("Regalos")
        if (canModerate) add("Moderación")
        if (canReports) add("Reportes")
        if (canCustomize) add("Personalizar")
        if (canAudit) add("Auditoría")
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (caps.isEmpty()) {
            Text("Sin capacidades activas", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextMuted)
        } else {
            caps.forEach { BadgeTag(it, presetTheme.primaryAccent) }
        }
    }
}

@Composable
internal fun staffLevelColor(level: StaffRoleLevel) = when (level) {
    StaffRoleLevel.SUPER_ADMIN -> KoriPalette.BadgeAmber
    StaffRoleLevel.ADMIN -> KoriPalette.ErrorRed
    StaffRoleLevel.MODERATOR -> KoriPalette.BadgeCyan
    StaffRoleLevel.SUPPORT -> KoriPalette.BadgeEmerald
    StaffRoleLevel.USER -> KoriPalette.TextSecondary
}

@Composable
private fun StaffRankLevelSelector(
    selectedLevel: Int,
    onSelectLevel: (StaffRoleLevel) -> Unit,
    testTagPrefix: String,
) {
    val presetTheme = LocalArcticTheme.current
    val normalized = StaffRoleLevel.normalizeDelegated(selectedLevel)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Nivel de jerarquía",
            style = MaterialTheme.typography.labelLarge,
            color = KoriPalette.TextPrimary,
        )
        Text(
            text = "Ninguna cuenta puede modificar, advertir o suspender a un rango igual o superior. Super Admin (Nv. 100) está reservado.",
            style = MaterialTheme.typography.labelSmall,
            color = KoriPalette.TextMuted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StaffRoleLevel.assignableLevels.forEach { lvl ->
                val isSelected = normalized == lvl.level
                val accent = staffLevelColor(lvl)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectLevel(lvl) }
                        .testTag("${testTagPrefix}_${lvl.name.lowercase()}"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) accent.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(1.dp, if (isSelected) accent else presetTheme.glassBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = lvl.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) accent else KoriPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Nv. ${lvl.level}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) accent else KoriPalette.TextMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleToggleRow(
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
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = KoriPalette.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        com.example.ui.theme.StyledSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
