package com.example.ui.screens.economy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.economy.ClubMembership
import com.example.domain.model.economy.CommunityClub
import com.example.domain.model.economy.EffectivePriceQuote
import com.example.ui.components.economy.EconomyEmptyState
import com.example.ui.components.economy.formatEconomyPoints
import com.example.ui.components.economy.parseEconomyHex
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledButton
import com.example.ui.theme.StyledCard
import com.example.ui.theme.StyledOutlinedButton

private val CLUB_ACCENT_SWATCHES = listOf(
    "#38BDF8" to "Cian",
    "#A78BFA" to "Violeta",
    "#34D399" to "Esmeralda",
    "#F59E0B" to "Ámbar",
    "#F472B6" to "Coral",
    "#60A5FA" to "Azul",
)

@Composable
fun EconomyClubsTab(
    clubs: List<CommunityClub>,
    memberships: Map<String, ClubMembership>,
    currentUserId: String,
    createCost: Int,
    expandCost: Int,
    createQuote: EffectivePriceQuote? = null,
    expandQuote: EffectivePriceQuote? = null,
    isSignedIn: Boolean,
    isBusy: Boolean,
    reduceMotion: Boolean,
    contentPadding: PaddingValues,
    onCreateClub: (
        name: String,
        description: String,
        badge: String,
        accentHex: String,
        onResult: (Boolean) -> Unit,
    ) -> Unit,
    onUpdateClub: (
        clubId: String,
        name: String,
        description: String,
        badge: String,
        accentHex: String,
        internalEventNote: String,
        onResult: (Boolean) -> Unit,
    ) -> Unit,
    onJoinClub: (CommunityClub) -> Unit,
    onLeaveClub: (CommunityClub) -> Unit,
    onExpandClub: (CommunityClub) -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    var showCreateForm by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var descInput by remember { mutableStateOf("") }
    var badgeInput by remember { mutableStateOf("") }
    var accentInput by remember { mutableStateOf(CLUB_ACCENT_SWATCHES.first().first) }

    var editingClubId by remember { mutableStateOf("") }

    val animDuration = if (reduceMotion) 0 else 220

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "clubs_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Clubes y membresías",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = design.colors.textPrimary,
                    )
                    Text(
                        text = "Sin cuotas de mantenimiento. Solo pagas si fundas o amplías cupos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = design.colors.textSecondary,
                    )
                }
                StyledOutlinedButton(
                    onClick = { showCreateForm = !showCreateForm },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("econ_club_toggle_create"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (showCreateForm) "Cerrar" else "Crear",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        item(key = "clubs_create_form") {
            AnimatedVisibility(
                visible = showCreateForm,
                enter = fadeIn(tween(animDuration)) + expandVertically(tween(animDuration)),
                exit = fadeOut(tween(animDuration)) + shrinkVertically(tween(animDuration)),
            ) {
                StyledCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Fundar un club (${formatEconomyPoints(createCost)} pts)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = design.colors.textPrimary,
                        )
                        if (createQuote != null && (createQuote.marketAdjustment != 0 || createQuote.rankDiscount > 0)) {
                            Text(
                                text = buildString {
                                    append("Base ${formatEconomyPoints(createQuote.basePrice)}")
                                    if (createQuote.marketAdjustment != 0) {
                                        val sign = if (createQuote.marketAdjustment > 0) "+" else ""
                                        append(" · Mercado $sign${formatEconomyPoints(createQuote.marketAdjustment)}")
                                    }
                                    if (createQuote.rankDiscount > 0) {
                                        append(" · Desc. rango -${formatEconomyPoints(createQuote.rankDiscount)}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = design.colors.primaryAccent,
                            )
                        }
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it.take(50) },
                            label = { Text("Nombre del club") },
                            singleLine = true,
                            shape = design.shapes.input,
                            modifier = Modifier.fillMaxWidth().testTag("econ_club_name_input"),
                        )
                        OutlinedTextField(
                            value = descInput,
                            onValueChange = { descInput = it.take(200) },
                            label = { Text("Descripción") },
                            shape = design.shapes.input,
                            modifier = Modifier.fillMaxWidth().testTag("econ_club_desc_input"),
                        )
                        OutlinedTextField(
                            value = badgeInput,
                            onValueChange = { badgeInput = it.uppercase().take(4) },
                            label = { Text("Sigla de insignia (2–4 letras)") },
                            singleLine = true,
                            shape = design.shapes.input,
                            modifier = Modifier.fillMaxWidth().testTag("econ_club_badge_input"),
                        )
                        Text(
                            text = "Color de insignia",
                            style = MaterialTheme.typography.labelMedium,
                            color = design.colors.textSecondary,
                        )
                        ClubAccentSwatchPicker(
                            selectedHex = accentInput,
                            onSelectHex = { accentInput = it },
                        )
                        StyledButton(
                            onClick = {
                                onCreateClub(nameInput, descInput, badgeInput, accentInput) { ok ->
                                    if (ok) {
                                        nameInput = ""
                                        descInput = ""
                                        badgeInput = ""
                                        accentInput = CLUB_ACCENT_SWATCHES.first().first
                                        showCreateForm = false
                                    }
                                }
                            },
                            enabled = isSignedIn && !isBusy && nameInput.trim().length >= 3,
                            modifier = Modifier.fillMaxWidth().testTag("econ_club_create_submit"),
                        ) {
                            Text(
                                text = "Crear club por ${formatEconomyPoints(createCost)} pts",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        if (clubs.isEmpty()) {
            item(key = "clubs_empty") {
                EconomyEmptyState(
                    icon = Icons.Rounded.Groups,
                    title = "No hay clubes disponibles",
                    subtitle = "Crea el primer club comunitario para reunir a otros miembros.",
                )
            }
        } else {
            items(clubs, key = { it.clubId }) { club ->
                val accent = remember(club.accentColorHex, design.colors.badgeCyan) {
                    parseEconomyHex(club.accentColorHex, design.colors.badgeCyan)
                }
                val isMember = memberships.containsKey(club.clubId)
                val isOwner = club.ownerId == currentUserId
                val isEditing = editingClubId == club.clubId
                val emblemShape = if (design.style == AppVisualStyle.NEOBRUTALISM) design.shapes.badge else CircleShape

                StyledCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (design.style == AppVisualStyle.NEOBRUTALISM) design.colors.border else accent.copy(alpha = 0.32f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(emblemShape)
                                    .background(accent.copy(alpha = if (design.isDark) 0.20f else 0.14f), emblemShape)
                                    .border(
                                        width = if (design.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 1.dp,
                                        color = if (design.style == AppVisualStyle.NEOBRUTALISM) design.colors.border else accent.copy(alpha = 0.55f),
                                        shape = emblemShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = club.badgeLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = accent,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = club.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = design.colors.textPrimary,
                                )
                                Text(
                                    text = "${club.membersCount}/${club.maxMembers} miembros · Fundado por ${club.ownerName}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = design.colors.textSecondary,
                                )
                            }
                        }

                        if (club.description.isNotBlank()) {
                            Text(
                                text = club.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = design.colors.textSecondary,
                            )
                        }
                        if (club.internalEventNote.isNotBlank()) {
                            Text(
                                text = "Actividad: ${club.internalEventNote}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = accent,
                            )
                        }

                        AnimatedVisibility(
                            visible = isOwner && isEditing,
                            enter = fadeIn(tween(animDuration)) + expandVertically(tween(animDuration)),
                            exit = fadeOut(tween(animDuration)) + shrinkVertically(tween(animDuration)),
                        ) {
                            OwnerEditClubForm(
                                club = club,
                                isBusy = isBusy,
                                onCancel = { editingClubId = "" },
                                onSave = { name, desc, badge, hex, note ->
                                    onUpdateClub(club.clubId, name, desc, badge, hex, note) { ok ->
                                        if (ok) editingClubId = ""
                                    }
                                },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            when {
                                isOwner -> {
                                    StyledOutlinedButton(
                                        onClick = { editingClubId = if (isEditing) "" else club.clubId },
                                        enabled = isSignedIn && !isBusy,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier.testTag("econ_edit_club_${club.clubId}"),
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(if (isEditing) "Cancelar" else "Editar", fontWeight = FontWeight.SemiBold)
                                    }
                                    StyledOutlinedButton(
                                        onClick = { onExpandClub(club) },
                                        enabled = isSignedIn && !isBusy && club.maxMembers < 500,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        val discountSuffix = if ((expandQuote?.rankDiscount ?: 0) > 0) " ↓" else ""
                                        Text("+15 cupos (${formatEconomyPoints(expandCost)}$discountSuffix)", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                isMember -> {
                                    StyledOutlinedButton(
                                        onClick = { onLeaveClub(club) },
                                        enabled = isSignedIn && !isBusy,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Salir del club", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                else -> {
                                    StyledButton(
                                        onClick = { onJoinClub(club) },
                                        enabled = isSignedIn && !isBusy && club.hasOpenSlot,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("econ_join_club_${club.clubId}"),
                                    ) {
                                        Text(
                                            text = if (club.hasOpenSlot) "Unirme" else "Club lleno",
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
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
private fun OwnerEditClubForm(
    club: CommunityClub,
    isBusy: Boolean,
    onCancel: () -> Unit,
    onSave: (name: String, desc: String, badge: String, accentHex: String, note: String) -> Unit,
) {
    val design = LocalAppDesign.current
    var name by remember(club.clubId) { mutableStateOf(club.name) }
    var desc by remember(club.clubId) { mutableStateOf(club.description) }
    var badge by remember(club.clubId) { mutableStateOf(club.badgeLabel) }
    var note by remember(club.clubId) { mutableStateOf(club.internalEventNote) }
    var accentHex by remember(club.clubId) { mutableStateOf(club.accentColorHex.ifBlank { CLUB_ACCENT_SWATCHES.first().first }) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(50) },
            label = { Text("Nombre") },
            singleLine = true,
            shape = design.shapes.input,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = desc,
            onValueChange = { desc = it.take(220) },
            label = { Text("Descripción") },
            shape = design.shapes.input,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = badge,
            onValueChange = { badge = it.uppercase().take(4) },
            label = { Text("Sigla (2–4 letras)") },
            singleLine = true,
            shape = design.shapes.input,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(200) },
            label = { Text("Nota o evento interno (opcional)") },
            singleLine = true,
            shape = design.shapes.input,
            modifier = Modifier.fillMaxWidth(),
        )
        ClubAccentSwatchPicker(
            selectedHex = accentHex,
            onSelectHex = { accentHex = it },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StyledOutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
            ) {
                Text("Descartar")
            }
            StyledButton(
                onClick = { onSave(name, desc, badge, accentHex, note) },
                enabled = !isBusy && name.trim().length >= 3,
                modifier = Modifier
                    .weight(1f)
                    .testTag("econ_save_club_${club.clubId}"),
            ) {
                Text("Guardar", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ClubAccentSwatchPicker(
    selectedHex: String,
    onSelectHex: (String) -> Unit,
) {
    val design = LocalAppDesign.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CLUB_ACCENT_SWATCHES.forEach { (hex, label) ->
            val swatchColor = remember(hex) { parseEconomyHex(hex) }
            val isSelected = selectedHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(swatchColor, CircleShape)
                    .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) design.colors.textPrimary else Color.Transparent,
                        shape = CircleShape,
                    )
                    .clickable(role = Role.RadioButton) { onSelectHex(hex) }
                    .semantics {
                        selected = isSelected
                        contentDescription = "Color $label"
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color(0xFF07111E),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
