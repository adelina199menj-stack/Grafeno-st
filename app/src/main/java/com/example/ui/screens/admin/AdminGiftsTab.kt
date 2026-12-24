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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stars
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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.domain.model.AccountPointsBreakdown
import com.example.domain.model.AdminGiftPacks
import com.example.domain.model.AdminRoleRecord
import com.example.domain.model.CodeRedemption
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.RedeemCode
import com.example.domain.model.StoreCosmeticItem
import com.example.domain.model.UserAdminGrant
import com.example.ui.components.ModularFramedAvatar
import com.example.ui.components.VerifiedIdentityName
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme

enum class GiftsSubTab(val label: String) {
    GIFTS("Envío y saldos"),
    CODES("Códigos de canje"),
}

private enum class GiftTargetScope(val label: String) {
    SINGLE_USER("Individual"),
    MULTI_SELECT("Selección"),
    STAFF("Staff"),
    ALL_COMMUNITY("Comunidad"),
}

private const val MAX_MASS_GIFT_CAP = 200

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.adminGiftsTabItems(
    users: List<PublicUserProfile>,
    catalogItems: List<StoreCosmeticItem>,
    grantsByUser: Map<String, UserAdminGrant>,
    staffRoles: List<AdminRoleRecord>,
    breakdowns: Map<String, AccountPointsBreakdown>,
    redeemCodes: List<RedeemCode>,
    recentRedemptions: List<CodeRedemption>,
    activeSubTab: GiftsSubTab,
    onSubTabChange: (GiftsSubTab) -> Unit,
    initialTargetUid: String,
    delegatedGiftCap: Int,
    isSuperAdmin: Boolean,
    busy: Boolean,
    onRequestBreakdown: (uid: String, forceRefresh: Boolean) -> Unit,
    onGiftUser: (targetUid: String, pointsDelta: Int, resetPoints: Boolean, itemIds: Set<String>, note: String) -> Unit,
    onRevokeGiftedItem: (targetUid: String, itemId: String) -> Unit,
    onGiftTargets: (pointsDelta: Int, itemIds: Set<String>, note: String, targetUids: Set<String>?) -> Unit,
    onSaveCode: (RedeemCode, () -> Unit) -> Unit,
    onToggleCodeActive: (RedeemCode) -> Unit,
    onDeleteCode: (String) -> Unit,
) {
    item(key = "admin_gifts_subtab_selector") {
        val presetTheme = LocalArcticTheme.current
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GiftsSubTab.entries.forEach { tab ->
                val selected = activeSubTab == tab
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSubTabChange(tab) }
                        .testTag("admin_gifts_subtab_${tab.name.lowercase()}"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) KoriPalette.BadgeAmber else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(1.dp, if (selected) KoriPalette.BadgeAmber else presetTheme.glassBorder),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = if (tab == GiftsSubTab.CODES) "${tab.label} (${redeemCodes.size})" else tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) presetTheme.onPrimaryAccent else KoriPalette.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    if (activeSubTab == GiftsSubTab.CODES) {
        adminRedeemCodesItems(
            redeemCodes = redeemCodes,
            recentRedemptions = recentRedemptions,
            catalogItems = catalogItems,
            busy = busy,
            onSaveCode = onSaveCode,
            onToggleCodeActive = onToggleCodeActive,
            onDeleteCode = onDeleteCode,
        )
        return
    }

    item(key = "admin_gift_composer") {
        AdminGiftComposerCard(
            users = users,
            catalogItems = catalogItems,
            grantsByUser = grantsByUser,
            staffRoles = staffRoles,
            breakdowns = breakdowns,
            initialTargetUid = initialTargetUid,
            delegatedGiftCap = delegatedGiftCap,
            isSuperAdmin = isSuperAdmin,
            busy = busy,
            onRequestBreakdown = onRequestBreakdown,
            onGiftUser = onGiftUser,
            onRevokeGiftedItem = onRevokeGiftedItem,
            onGiftTargets = onGiftTargets,
        )
    }

    val nonEmptyGrants = grantsByUser.values
        .filter { it.bonusPoints > 0 || it.giftedItemIds.isNotEmpty() }
        .sortedByDescending { it.updatedAtMs }

    item(key = "admin_grants_history_header") {
        Text(
            text = "Cuentas con regalos activos (${nonEmptyGrants.size})",
            style = MaterialTheme.typography.titleMedium,
            color = KoriPalette.TextPrimary,
        )
    }

    if (nonEmptyGrants.isEmpty()) {
        item(key = "admin_grants_empty") {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = "Aún no se han entregado monedas o cosméticos desde administración.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoriPalette.TextSecondary,
                )
            }
        }
    } else {
        items(nonEmptyGrants, key = { "admin_grant_${it.userId}" }) { grant ->
            val matchedProfile = users.firstOrNull { it.userId == grant.userId }
            val matchedLabel = when {
                matchedProfile == null -> "UID: ${grant.userId.take(14)}…"
                else -> matchedProfile.displayIdentity
            }
            var confirmReset by remember(grant.userId) { mutableStateOf(false) }

            if (confirmReset) {
                com.example.ui.theme.StyledAlertDialog(
                    onDismissRequest = { confirmReset = false },
                    title = { Text("Reiniciar puntos bonus") },
                    text = { Text("¿Dejar en 0 pts el saldo bonus de $matchedLabel?") },
                    confirmButton = {
                        Button(
                            onClick = {
                                confirmReset = false
                                onGiftUser(grant.userId, 0, true, emptySet(), "Bonus reiniciado")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.ErrorRed),
                        ) {
                            Text("Reiniciar", color = KoriPalette.TextPrimary)
                        }
                    },
                    dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancelar") } },
                )
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = matchedLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = KoriPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${grant.bonusPoints} pts bonus • ${grant.giftedItemIds.size} cosméticos regalados",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.BadgeAmber,
                        )
                        if (grant.lastGiftNote.isNotBlank()) {
                            Text(
                                text = grant.lastGiftNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = KoriPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { confirmReset = true },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Reiniciar pts", color = KoriPalette.ErrorRed)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminGiftComposerCard(
    users: List<PublicUserProfile>,
    catalogItems: List<StoreCosmeticItem>,
    grantsByUser: Map<String, UserAdminGrant>,
    staffRoles: List<AdminRoleRecord>,
    breakdowns: Map<String, AccountPointsBreakdown>,
    initialTargetUid: String,
    delegatedGiftCap: Int,
    isSuperAdmin: Boolean,
    busy: Boolean,
    onRequestBreakdown: (uid: String, forceRefresh: Boolean) -> Unit,
    onGiftUser: (targetUid: String, pointsDelta: Int, resetPoints: Boolean, itemIds: Set<String>, note: String) -> Unit,
    onRevokeGiftedItem: (targetUid: String, itemId: String) -> Unit,
    onGiftTargets: (pointsDelta: Int, itemIds: Set<String>, note: String, targetUids: Set<String>?) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var scope by remember { mutableStateOf(GiftTargetScope.SINGLE_USER) }
    var selectedUid by remember(initialTargetUid, users) {
        mutableStateOf(initialTargetUid.ifBlank { users.firstOrNull()?.userId.orEmpty() })
    }
    var multiSelectedUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var userSearch by remember { mutableStateOf("") }
    var pointsText by remember { mutableStateOf("250") }
    var isDeductMode by remember { mutableStateOf(false) }
    var giftNote by remember { mutableStateOf("Regalo de administración") }
    var selectedItemIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var pendingMassConfirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    LaunchedEffect(selectedUid, scope) {
        if (scope == GiftTargetScope.SINGLE_USER && selectedUid.isNotBlank() && selectedUid != "guest") {
            onRequestBreakdown(selectedUid, false)
        }
    }

    pendingMassConfirm?.let { (message, onConfirm) ->
        com.example.ui.theme.StyledAlertDialog(
            onDismissRequest = { pendingMassConfirm = null },
            title = { Text("Confirmar envío") },
            text = { Text(message) },
            confirmButton = {
                Button(
                    onClick = { pendingMassConfirm = null; onConfirm() },
                    colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.BadgeAmber, contentColor = presetTheme.onPrimaryAccent),
                ) {
                    Text("Confirmar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { pendingMassConfirm = null }) { Text("Cancelar") } },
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

    val staffUids = remember(staffRoles) { staffRoles.filter { it.active }.map { it.userId }.toSet() }
    val currentGrant = grantsByUser[selectedUid]
    val breakdown = breakdowns[selectedUid]

    GlassCard(
        modifier = Modifier.fillMaxWidth().testTag("admin_gift_composer_card"),
        shape = RoundedCornerShape(22.dp),
        borderColor = KoriPalette.BadgeAmber.copy(alpha = 0.45f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = KoriPalette.BadgeAmber)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Entrega de Monedas y Cosméticos", style = MaterialTheme.typography.titleMedium, color = KoriPalette.TextPrimary)
                    if (!isSuperAdmin) {
                        Text(
                            text = "Tope delegado: hasta $delegatedGiftCap pts por envío",
                            style = MaterialTheme.typography.labelSmall,
                            color = KoriPalette.BadgeAmber,
                        )
                    }
                }
            }

            // Segmented scope selector
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GiftTargetScope.entries.forEach { option ->
                    val active = scope == option
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                scope = option
                                if (option != GiftTargetScope.SINGLE_USER) isDeductMode = false
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) presetTheme.primaryAccent else presetTheme.glassSurfaceElevated,
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) presetTheme.onPrimaryAccent else KoriPalette.TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            when (scope) {
                GiftTargetScope.SINGLE_USER, GiftTargetScope.MULTI_SELECT -> {
                    OutlinedTextField(
                        value = userSearch,
                        onValueChange = { userSearch = it },
                        label = { Text("Buscar por @usuario, nombre o UID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = adminInputColors(),
                    )
                    if (filteredUsers.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            filteredUsers.take(25).forEach { user ->
                                val selected = if (scope == GiftTargetScope.SINGLE_USER) {
                                    selectedUid == user.userId
                                } else {
                                    user.userId in multiSelectedUids
                                }
                                Surface(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            if (scope == GiftTargetScope.SINGLE_USER) {
                                                selectedUid = user.userId
                                            } else {
                                                multiSelectedUids = if (user.userId in multiSelectedUids) {
                                                    multiSelectedUids - user.userId
                                                } else {
                                                    multiSelectedUids + user.userId
                                                }
                                            }
                                        },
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
                                            text = user.displayIdentity, profile = user,
                                            textStyle = MaterialTheme.typography.labelMedium,
                                            defaultColor = if (selected) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                            badgeSize = 13.dp, animateBadge = false,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (scope == GiftTargetScope.SINGLE_USER) {
                        OutlinedTextField(
                            value = selectedUid,
                            onValueChange = { selectedUid = it },
                            label = { Text("UID destino") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("admin_gift_uid_input"),
                            shape = RoundedCornerShape(14.dp),
                            colors = adminInputColors(),
                        )
                        // Real Account Balance Breakdown Card
                        if (selectedUid.isNotBlank() && selectedUid != "guest") {
                            AccountBalanceBreakdownCard(
                                breakdown = breakdown,
                                fallbackGrant = currentGrant,
                                catalogItems = catalogItems,
                                busy = busy,
                                onRefresh = { onRequestBreakdown(selectedUid, true) },
                                onRevokeItem = { itemId -> onRevokeGiftedItem(selectedUid, itemId) },
                            )
                        }
                    } else {
                        Text(
                            text = "Cuentas seleccionadas: ${multiSelectedUids.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = presetTheme.primaryAccent,
                        )
                    }
                }

                GiftTargetScope.STAFF -> {
                    Text(
                        text = "Envío dirigido a cuentas de staff con rol delegado activo (${staffUids.size}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = presetTheme.primaryAccent,
                    )
                }

                GiftTargetScope.ALL_COMMUNITY -> {
                    Text(
                        text = "Envío masivo paginado a toda la comunidad (límite de seguridad: $MAX_MASS_GIFT_CAP cuentas por operación).",
                        style = MaterialTheme.typography.bodySmall,
                        color = KoriPalette.BadgeAmber,
                    )
                }
            }

            // Quick gift packs
            Text("Paquetes rápidos", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AdminGiftPacks.presets.forEach { pack ->
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                isDeductMode = false
                                pointsText = pack.bonusPoints.toString()
                                giftNote = pack.note
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = presetTheme.glassSurfaceElevated,
                        border = BorderStroke(1.dp, KoriPalette.BadgeAmber.copy(alpha = 0.4f)),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(pack.title, style = MaterialTheme.typography.labelMedium, color = KoriPalette.BadgeAmber, fontWeight = FontWeight.Bold)
                            Text("+${pack.bonusPoints} pts", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextSecondary)
                        }
                    }
                }
            }

            if (scope == GiftTargetScope.SINGLE_USER) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "+ Sumar", true to "- Descontar").forEach { (deduct, label) ->
                        val active = isDeductMode == deduct
                        val accent = if (deduct) KoriPalette.ErrorRed else KoriPalette.BadgeEmerald
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { isDeductMode = deduct },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) accent.copy(alpha = 0.2f) else presetTheme.glassSurfaceElevated,
                            border = BorderStroke(1.dp, if (active) accent else presetTheme.glassBorder),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (active) accent else KoriPalette.TextSecondary)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = pointsText,
                onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 7) pointsText = raw },
                label = { Text("Cantidad de puntos (0 = solo cosméticos)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("admin_gift_points_input"),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Cosméticos (${selectedItemIds.size} seleccionados)", style = MaterialTheme.typography.labelLarge, color = KoriPalette.TextPrimary)
                OutlinedButton(
                    onClick = {
                        selectedItemIds = if (selectedItemIds.size == catalogItems.size) emptySet() else catalogItems.map { it.itemId }.toSet()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(if (selectedItemIds.size == catalogItems.size) "Limpiar" else "Todo el catálogo")
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                catalogItems.forEach { item ->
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
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (checked) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = presetTheme.primaryAccent, modifier = Modifier.size(15.dp))
                            }
                            Text(
                                text = "${item.category.singularLabel}: ${item.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (checked) presetTheme.primaryAccent else KoriPalette.TextPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = giftNote,
                onValueChange = { if (it.length <= 160) giftNote = it },
                label = { Text("Nota de registro") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
            )

            validationError?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed) }

            Button(
                onClick = {
                    val rawPts = pointsText.toIntOrNull()?.coerceIn(0, 10_000_000) ?: 0
                    val signedDelta = if (isDeductMode) -rawPts else rawPts
                    if (rawPts <= 0 && selectedItemIds.isEmpty()) {
                        validationError = "Indica puntos o selecciona al menos un cosmético."
                        return@Button
                    }
                    when (scope) {
                        GiftTargetScope.SINGLE_USER -> {
                            if (selectedUid.isBlank()) {
                                validationError = "Selecciona o escribe un UID destino."
                                return@Button
                            }
                            validationError = null
                            onGiftUser(selectedUid.trim(), signedDelta, false, selectedItemIds, giftNote)
                        }

                        GiftTargetScope.MULTI_SELECT -> {
                            if (multiSelectedUids.isEmpty()) {
                                validationError = "Selecciona al menos una cuenta."
                                return@Button
                            }
                            validationError = null
                            pendingMassConfirm = "Se enviarán +$rawPts pts y ${selectedItemIds.size} cosméticos a ${multiSelectedUids.size} cuentas seleccionadas." to {
                                onGiftTargets(rawPts, selectedItemIds, giftNote, multiSelectedUids)
                            }
                        }

                        GiftTargetScope.STAFF -> {
                            if (staffUids.isEmpty()) {
                                validationError = "No hay cuentas de staff delegadas activas."
                                return@Button
                            }
                            validationError = null
                            pendingMassConfirm = "Se enviarán +$rawPts pts y ${selectedItemIds.size} cosméticos a ${staffUids.size} cuentas de staff." to {
                                onGiftTargets(rawPts, selectedItemIds, giftNote, staffUids)
                            }
                        }

                        GiftTargetScope.ALL_COMMUNITY -> {
                            validationError = null
                            pendingMassConfirm = "Se enviarán +$rawPts pts y ${selectedItemIds.size} cosméticos a la comunidad (máx. $MAX_MASS_GIFT_CAP cuentas)." to {
                                onGiftTargets(rawPts, selectedItemIds, giftNote, null)
                            }
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("admin_send_gift_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = KoriPalette.BadgeAmber, contentColor = presetTheme.onPrimaryAccent),
            ) {
                Icon(Icons.Rounded.Stars, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when (scope) {
                        GiftTargetScope.SINGLE_USER -> if (isDeductMode) "Aplicar descuento" else "Enviar regalo"
                        GiftTargetScope.MULTI_SELECT -> "Enviar a selección (${multiSelectedUids.size})"
                        GiftTargetScope.STAFF -> "Enviar a staff (${staffUids.size})"
                        GiftTargetScope.ALL_COMMUNITY -> "Enviar a comunidad"
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountBalanceBreakdownCard(
    breakdown: AccountPointsBreakdown?,
    fallbackGrant: UserAdminGrant?,
    catalogItems: List<StoreCosmeticItem>,
    busy: Boolean,
    onRefresh: () -> Unit,
    onRevokeItem: (String) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("admin_gift_balance_breakdown"),
        shape = RoundedCornerShape(14.dp),
        color = presetTheme.glassSurfaceElevated,
        border = BorderStroke(1.dp, presetTheme.primaryAccent.copy(alpha = 0.35f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = presetTheme.primaryAccent, modifier = Modifier.size(16.dp))
                    Text("Saldo real de la cuenta", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = KoriPalette.TextPrimary)
                }
                IconButton(onClick = onRefresh, enabled = !busy) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar saldo", tint = presetTheme.primaryAccent, modifier = Modifier.size(18.dp))
                }
            }

            if (breakdown == null || breakdown.isLoading) {
                Text("Consultando saldo en Firestore…", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextSecondary)
            } else if (breakdown.errorMessage != null) {
                Text(breakdown.errorMessage, style = MaterialTheme.typography.labelSmall, color = KoriPalette.ErrorRed)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BalanceMiniMetric("Disponible", "${breakdown.availablePoints}", KoriPalette.BadgeEmerald)
                    BalanceMiniMetric("Total ganado", "${breakdown.totalEarned}", presetTheme.primaryAccent)
                    BalanceMiniMetric("Actividad", "${breakdown.activityEarned}", KoriPalette.TextPrimary)
                    BalanceMiniMetric("Bonus admin", "${breakdown.adminBonusPoints}", KoriPalette.BadgeAmber)
                    BalanceMiniMetric("Canjes", "${breakdown.redeemedBonusPoints}", KoriPalette.BadgePurple)
                    BalanceMiniMetric("Gastado", "${breakdown.spentPoints}", KoriPalette.ErrorRed)
                }
                Text(
                    text = "Cosméticos en propiedad: ${breakdown.ownedItemsCount} • Regalados por admin: ${breakdown.giftedItemIds.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = KoriPalette.TextMuted,
                )
            }

            val giftedIds = breakdown?.giftedItemIds ?: fallbackGrant?.giftedItemIds.orEmpty()
            if (giftedIds.isNotEmpty()) {
                Text("Cosméticos regalados (toca × para revocar):", style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    giftedIds.forEach { itemId ->
                        val title = catalogItems.firstOrNull { it.itemId == itemId }?.title ?: itemId.take(18)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = KoriPalette.BadgeAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, KoriPalette.BadgeAmber.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(title, style = MaterialTheme.typography.labelSmall, color = KoriPalette.BadgeAmber, maxLines = 1)
                                IconButton(
                                    onClick = { onRevokeItem(itemId) },
                                    enabled = !busy,
                                    modifier = Modifier.testTag("admin_revoke_gift_$itemId"),
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Revocar $title", tint = KoriPalette.ErrorRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceMiniMetric(label: String, value: String, accent: androidx.compose.ui.graphics.Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = accent)
            Text(label, style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextSecondary)
        }
    }
}
