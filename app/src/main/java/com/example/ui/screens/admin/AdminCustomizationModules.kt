package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AdminIdentityCatalog
import com.example.domain.model.AdminIdentityStyle
import com.example.domain.model.CardBorderStyle
import com.example.domain.model.NameColorMode
import com.example.domain.model.PresenceStyle
import com.example.domain.model.StaffTitleStyle
import com.example.domain.model.VerifiedAnimationStyle
import com.example.domain.model.VerifiedContainerStyle
import com.example.domain.model.VerifiedIconCategory
import com.example.domain.model.VerifiedIconId
import com.example.ui.components.AdminStaffTitleChip
import com.example.ui.components.VerifiedBadgeGlyph
import com.example.ui.components.parseIdentityHex
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalArcticTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EmblemCatalogModule(
    draft: AdminIdentityStyle,
    onDraftChange: (AdminIdentityStyle) -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    var category by remember { mutableStateOf<VerifiedIconCategory?>(null) }
    var search by remember { mutableStateOf("") }

    val filteredIcons = remember(category, search) {
        val q = search.trim().lowercase()
        VerifiedIconId.entries.filter { icon ->
            (category == null || icon.category == category) &&
                (q.isEmpty() || icon.label.lowercase().contains(q) || icon.category.label.lowercase().contains(q))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Catálogo de emblemas (${VerifiedIconId.entries.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = KoriPalette.TextPrimary,
        )

        OutlinedTextField(
            value = search,
            onValueChange = { if (it.length <= 24) search = it },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            placeholder = { Text("Buscar corona, escudo, rayo...") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = adminInputColors(),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SelectionChip("Todos", category == null) { category = null }
            VerifiedIconCategory.entries.forEach { cat ->
                SelectionChip(cat.label, category == cat) { category = cat }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 4,
        ) {
            filteredIcons.forEach { icon ->
                val selected = draft.iconId == icon.id
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 66.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onDraftChange(draft.copy(iconId = icon.id)) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) KoriPalette.BadgeAmber.copy(alpha = 0.20f) else presetTheme.glassSurfaceElevated,
                    border = BorderStroke(
                        width = if (selected) 1.3.dp else 0.75.dp,
                        color = if (selected) KoriPalette.BadgeAmber else presetTheme.glassBorder,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        VerifiedBadgeGlyph(
                            style = draft.copy(iconId = icon.id, iconContainer = VerifiedContainerStyle.NONE.id, iconAnimation = VerifiedAnimationStyle.STATIC.id),
                            size = 20.dp,
                            animate = false,
                        )
                        Text(
                            text = icon.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = if (selected) KoriPalette.BadgeAmber else KoriPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmblemFinishModule(
    draft: AdminIdentityStyle,
    onDraftChange: (AdminIdentityStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Color, contenedor y escala",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = KoriPalette.TextPrimary,
        )

        ToggleOptionRow(
            label = "Usar degradado de 2 tonos",
            checked = draft.iconUseGradient,
            onCheckedChange = { onDraftChange(draft.copy(iconUseGradient = it)) },
        )

        ColorSwatchPicker(
            label = "Color principal del emblema",
            selectedHex = draft.iconPrimaryHex,
            onSelect = { onDraftChange(draft.copy(iconPrimaryHex = it)) },
        )

        if (draft.iconUseGradient) {
            ColorSwatchPicker(
                label = "Color secundario (degradado)",
                selectedHex = draft.iconSecondaryHex,
                onSelect = { onDraftChange(draft.copy(iconSecondaryHex = it)) },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Estilo de sello", style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextSecondary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VerifiedContainerStyle.entries.forEach { container ->
                    SelectionChip(container.label, draft.resolvedContainer == container) {
                        onDraftChange(draft.copy(iconContainer = container.id))
                    }
                }
            }
        }

        LabeledSlider(
            label = "Escala del emblema",
            valueLabel = "${(draft.iconScale * 100).roundToInt()}%",
            value = draft.iconScale,
            range = 0.80f..1.40f,
            onChange = { onDraftChange(draft.copy(iconScale = it)) },
        )
    }
}

@Composable
internal fun NameTypographyModule(
    draft: AdminIdentityStyle,
    onDraftChange: (AdminIdentityStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Estilo del nombre y @usuario",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = KoriPalette.TextPrimary,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NameColorMode.entries.forEach { mode ->
                SelectionChip(mode.label, draft.resolvedNameMode == mode) {
                    onDraftChange(draft.copy(nameColorMode = mode.id))
                }
            }
        }

        if (draft.resolvedNameMode != NameColorMode.DEFAULT) {
            ColorSwatchPicker(
                label = "Color principal del texto",
                selectedHex = draft.namePrimaryHex,
                onSelect = { onDraftChange(draft.copy(namePrimaryHex = it)) },
            )
        }
        if (draft.resolvedNameMode == NameColorMode.GRADIENT) {
            ColorSwatchPicker(
                label = "Color final del degradado",
                selectedHex = draft.nameSecondaryHex,
                onSelect = { onDraftChange(draft.copy(nameSecondaryHex = it)) },
            )
        }

        LabeledSlider(
            label = "Resplandor del texto",
            valueLabel = "${(draft.nameGlowStrength * 100).roundToInt()}%",
            value = draft.nameGlowStrength,
            range = 0f..1f,
            onChange = { onDraftChange(draft.copy(nameGlowStrength = it)) },
        )

        ToggleOptionRow(
            label = "Refuerzo de grosor (ExtraBold)",
            checked = draft.nameBoldBoost,
            onCheckedChange = { onDraftChange(draft.copy(nameBoldBoost = it)) },
        )

        ToggleOptionRow(
            label = "Resaltar cápsula @usuario en perfil",
            checked = draft.handleHighlight,
            onCheckedChange = { onDraftChange(draft.copy(handleHighlight = it)) },
        )

        ColorSwatchPicker(
            label = "Acento de @usuario (perfil)",
            selectedHex = draft.handleAccentHex.ifBlank { draft.iconPrimaryHex },
            onSelect = { onDraftChange(draft.copy(handleAccentHex = it)) },
        )
    }
}

@Composable
internal fun MotionAndPresenceModule(
    draft: AdminIdentityStyle,
    onDraftChange: (AdminIdentityStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Animación del emblema",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = KoriPalette.TextPrimary,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VerifiedAnimationStyle.entries.forEach { anim ->
                val selected = draft.resolvedAnimation == anim
                Surface(
                    modifier = Modifier
                        .heightIn(min = 66.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onDraftChange(draft.copy(iconAnimation = anim.id)) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) KoriPalette.BadgeAmber.copy(alpha = 0.20f) else LocalArcticTheme.current.glassSurfaceElevated,
                    border = BorderStroke(
                        if (selected) 1.3.dp else 0.75.dp,
                        if (selected) KoriPalette.BadgeAmber else LocalArcticTheme.current.glassBorder,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VerifiedBadgeGlyph(
                            style = draft.copy(iconAnimation = anim.id),
                            size = 18.dp,
                            animate = true,
                        )
                        Text(
                            text = anim.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) KoriPalette.BadgeAmber else KoriPalette.TextSecondary,
                        )
                    }
                }
            }
        }

        Text(
            text = "Indicador de presencia (perfil y comunidad)",
            style = MaterialTheme.typography.labelMedium,
            color = KoriPalette.TextSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PresenceStyle.entries.forEach { mode ->
                SelectionChip(mode.label, draft.resolvedPresence == mode) {
                    onDraftChange(draft.copy(presenceStyle = mode.id))
                }
            }
        }

        if (draft.resolvedPresence != PresenceStyle.OFF) {
            ColorSwatchPicker(
                label = "Color del indicador",
                selectedHex = draft.presenceColorHex,
                onSelect = { onDraftChange(draft.copy(presenceColorHex = it)) },
            )
            OutlinedTextField(
                value = draft.presenceLabel,
                onValueChange = { if (it.length <= 16) onDraftChange(draft.copy(presenceLabel = it)) },
                label = { Text("Etiqueta breve (ej. En guardia)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = adminInputColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun CardAndAtmosphereModule(
    draft: AdminIdentityStyle,
    onDraftChange: (AdminIdentityStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Marco exclusivo y atmósfera de banner",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = KoriPalette.TextPrimary,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CardBorderStyle.entries.forEach { style ->
                SelectionChip(style.label, draft.resolvedCardBorder == style) {
                    onDraftChange(draft.copy(cardBorderStyle = style.id))
                }
            }
        }

        if (draft.resolvedCardBorder != CardBorderStyle.DEFAULT) {
            ColorSwatchPicker(
                label = "Color principal del borde",
                selectedHex = draft.cardBorderHex,
                onSelect = { onDraftChange(draft.copy(cardBorderHex = it)) },
            )
            if (draft.resolvedCardBorder == CardBorderStyle.PRISMATIC_GLASS ||
                draft.resolvedCardBorder == CardBorderStyle.DUAL_GRADIENT ||
                draft.resolvedCardBorder == CardBorderStyle.DOUBLE_LINE
            ) {
                ColorSwatchPicker(
                    label = "Color secundario del borde",
                    selectedHex = draft.cardBorderSecondaryHex,
                    onSelect = { onDraftChange(draft.copy(cardBorderSecondaryHex = it)) },
                )
            }
        }

        ColorSwatchPicker(
            label = "Tinte ambiental sobre banner",
            selectedHex = draft.bannerVeilHex.ifBlank { draft.iconPrimaryHex },
            onSelect = { onDraftChange(draft.copy(bannerVeilHex = it)) },
        )

        LabeledSlider(
            label = "Intensidad del tinte en banner",
            valueLabel = "${(draft.bannerVeilAlpha * 100).roundToInt()}%",
            value = draft.bannerVeilAlpha,
            range = 0f..0.40f,
            onChange = { onDraftChange(draft.copy(bannerVeilAlpha = it)) },
        )

        ColorSwatchPicker(
            label = "Acento de cabecera en comentarios",
            selectedHex = draft.commentHeaderAccentHex.ifBlank { draft.iconPrimaryHex },
            onSelect = { onDraftChange(draft.copy(commentHeaderAccentHex = it)) },
        )
    }
}

@Composable
internal fun StaffTitleModule(
    draft: AdminIdentityStyle,
    onDraftChange: (AdminIdentityStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Mini-título exclusivo (perfil y comunidad)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = KoriPalette.TextPrimary,
        )
        Text(
            text = "Se muestra en tu perfil y tarjetas de comunidad. Los comentarios se mantienen limpios solo con @usuario y emblema.",
            style = MaterialTheme.typography.labelSmall,
            color = KoriPalette.TextSecondary,
        )

        OutlinedTextField(
            value = draft.staffTitle,
            onValueChange = { if (it.length <= 20) onDraftChange(draft.copy(staffTitle = it)) },
            label = { Text("Título corto (máx. 20 caracteres)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = adminInputColors(),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SelectionChip("Ninguno", draft.staffTitle.isBlank()) {
                onDraftChange(draft.copy(staffTitle = ""))
            }
            AdminIdentityCatalog.quickStaffTitles.forEach { presetTitle ->
                SelectionChip(presetTitle, draft.staffTitle.equals(presetTitle, ignoreCase = true)) {
                    onDraftChange(draft.copy(staffTitle = presetTitle))
                }
            }
        }

        if (draft.staffTitle.isNotBlank()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StaffTitleStyle.entries.forEach { ts ->
                    SelectionChip(ts.label, draft.resolvedTitleStyle == ts) {
                        onDraftChange(draft.copy(staffTitleStyle = ts.id))
                    }
                }
                AdminStaffTitleChip(style = draft)
            }

            ColorSwatchPicker(
                label = "Color del mini-título",
                selectedHex = draft.staffTitleHex,
                onSelect = { onDraftChange(draft.copy(staffTitleHex = it)) },
            )
        }
    }
}

@Composable
private fun SelectionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val presetTheme = LocalArcticTheme.current
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) KoriPalette.BadgeAmber.copy(alpha = 0.22f) else presetTheme.glassSurfaceElevated,
        border = BorderStroke(
            0.85.dp,
            if (selected) KoriPalette.BadgeAmber else presetTheme.glassBorder,
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) KoriPalette.BadgeAmber else KoriPalette.TextPrimary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ColorSwatchPicker(
    label: String,
    selectedHex: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextSecondary)
            Text(selectedHex.uppercase(), style = MaterialTheme.typography.labelSmall, color = KoriPalette.TextMuted)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AdminIdentityCatalog.colorSwatches.forEach { hex ->
                val color = parseIdentityHex(hex, KoriPalette.BadgeAmber)
                val selected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                            shape = CircleShape,
                        )
                        .clickable { onSelect(hex) },
                )
            }
        }
    }
}

@Composable
private fun ToggleOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = KoriPalette.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        com.example.ui.theme.StyledSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = KoriPalette.TextSecondary)
            Text(valueLabel, style = MaterialTheme.typography.labelSmall, color = KoriPalette.BadgeAmber)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = KoriPalette.BadgeAmber,
                activeTrackColor = KoriPalette.BadgeAmber,
            ),
        )
    }
}
