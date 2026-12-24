package com.example.modo_dex.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.modo_dex.core.DexLandscapePolicy
import com.example.modo_dex.core.DexManualPolicy
import com.example.modo_dex.core.DexOrientationPolicy
import com.example.modo_dex.core.DexProfile
import com.example.modo_dex.core.DexProfileOverride
import com.example.modo_dex.core.DexRuntimeSnapshot
import com.example.modo_dex.core.DexSessionMode
import com.example.modo_dex.core.DexSettingsActions
import com.example.modo_dex.focus.dexFocusable
import com.example.modo_dex.performance.LocalDexBudget
import com.example.modo_dex.performance.dexGlassSurfaceColor
import com.example.modo_dex.ui.components.DexActionButton
import com.example.modo_dex.ui.components.DexFilterPill
import com.example.modo_dex.ui.components.DexGlassPanel
import com.example.ui.theme.LocalAppDesign

/**
 * Simplified, autonomous Settings screen for Modo DEX.
 * Exposes only meaningful user choices (activation, detection, orientation preference,
 * environment profile, virtual keyboard) and presents a clean, human-readable status card.
 * Internal rendering/memory/blur parameters are governed automatically by hardware profiles.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DexSettingsScreen(
    snapshot: DexRuntimeSnapshot,
    actions: DexSettingsActions,
    onOpenFullSettings: () -> Unit,
    onOpenAppearanceStudio: () -> Unit,
    enableHover: Boolean,
    entryFocusRequester: FocusRequester,
    useStackedLayout: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val budget = LocalDexBudget.current
    val config = snapshot.config
    val env = snapshot.environment

    val headerBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(
                    text = "Ajustes",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.colors.textPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Modo DEX, TV y adaptación de pantalla",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.textSecondary,
                )
            }

            DexEnvironmentStatusCard(
                snapshot = snapshot,
                tierName = budget.tier.displayName,
                tierSummary = budget.tier.summary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DexActionButton(
                    label = "Apariencia y estilos",
                    icon = Icons.Rounded.Palette,
                    onClick = onOpenAppearanceStudio,
                    enableHover = enableHover,
                    testTag = "dex_settings_open_appearance",
                    modifier = Modifier.fillMaxWidth(),
                )
                DexActionButton(
                    label = "Todos los ajustes",
                    icon = Icons.Rounded.Settings,
                    onClick = onOpenFullSettings,
                    enableHover = enableHover,
                    testTag = "dex_settings_open_full",
                    modifier = Modifier.fillMaxWidth(),
                )
                DexActionButton(
                    label = "Restablecer Modo DEX",
                    icon = Icons.Rounded.RestartAlt,
                    onClick = actions.onResetDefaults,
                    enableHover = enableHover,
                    testTag = "dex_settings_reset",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (useStackedLayout) {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .testTag("dex_settings_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item(key = "header") { headerBlock() }
            item(key = "activation") {
                ActivationCard(config.manualPolicy, enableHover, entryFocusRequester, actions.onUpdateManualPolicy)
            }
            item(key = "detection") {
                DetectionCard(
                    autoDetectTv = config.autoDetectTv,
                    autoDetectDex = config.autoDetectDex,
                    enableHover = enableHover,
                    onToggleTv = { actions.onUpdateAutoDetectTv(!config.autoDetectTv) },
                    onToggleDex = { actions.onUpdateAutoDetectDex(!config.autoDetectDex) },
                )
            }
            item(key = "orientation") {
                OrientationCard(
                    orientationPolicy = config.orientationPolicy,
                    landscapePolicy = config.landscapePolicy,
                    isSystemManaged = env.isOrientationManagedBySystem,
                    enableHover = enableHover,
                    onUpdateOrientation = actions.onUpdateOrientationPolicy,
                    onUpdateLandscape = actions.onUpdateLandscapePolicy,
                )
            }
            item(key = "profile") {
                ProfileCard(
                    profileOverride = config.profileOverride,
                    enableHover = enableHover,
                    onUpdateProfile = actions.onUpdateProfileOverride,
                )
            }
            item(key = "preferences") {
                InputPreferencesCard(
                    showVirtualKeyboard = config.showVirtualSearchKeyboard,
                    enableHover = enableHover,
                    onToggleKeyboard = { actions.onUpdateShowVirtualKeyboard(!config.showVirtualSearchKeyboard) },
                )
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxSize()
                .testTag("dex_settings_screen"),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            LazyColumn(
                modifier = Modifier.weight(0.35f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item(key = "header") { headerBlock() }
            }

            LazyColumn(
                modifier = Modifier.weight(0.65f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                item(key = "activation") {
                    ActivationCard(config.manualPolicy, enableHover, entryFocusRequester, actions.onUpdateManualPolicy)
                }
                item(key = "detection") {
                    DetectionCard(
                        autoDetectTv = config.autoDetectTv,
                        autoDetectDex = config.autoDetectDex,
                        enableHover = enableHover,
                        onToggleTv = { actions.onUpdateAutoDetectTv(!config.autoDetectTv) },
                        onToggleDex = { actions.onUpdateAutoDetectDex(!config.autoDetectDex) },
                    )
                }
                item(key = "orientation") {
                    OrientationCard(
                        orientationPolicy = config.orientationPolicy,
                        landscapePolicy = config.landscapePolicy,
                        isSystemManaged = env.isOrientationManagedBySystem,
                        enableHover = enableHover,
                        onUpdateOrientation = actions.onUpdateOrientationPolicy,
                        onUpdateLandscape = actions.onUpdateLandscapePolicy,
                    )
                }
                item(key = "profile") {
                    ProfileCard(
                        profileOverride = config.profileOverride,
                        enableHover = enableHover,
                        onUpdateProfile = actions.onUpdateProfileOverride,
                    )
                }
                item(key = "preferences") {
                    InputPreferencesCard(
                        showVirtualKeyboard = config.showVirtualSearchKeyboard,
                        enableHover = enableHover,
                        onToggleKeyboard = { actions.onUpdateShowVirtualKeyboard(!config.showVirtualSearchKeyboard) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DexEnvironmentStatusCard(
    snapshot: DexRuntimeSnapshot,
    tierName: String,
    tierSummary: String,
) {
    val tokens = LocalAppDesign.current
    val env = snapshot.environment
    val mode = snapshot.sessionMode

    val activeIcon = when (mode) {
        DexSessionMode.MobilePortrait -> Icons.Rounded.Smartphone
        is DexSessionMode.Active -> when (mode.profile) {
            DexProfile.TV_10FT -> Icons.Rounded.Tv
            DexProfile.DEX_DESKTOP -> Icons.Rounded.DesktopWindows
            DexProfile.LANDSCAPE_COMPACT -> Icons.Rounded.ScreenRotation
        }
    }
    val activeTitle = when (mode) {
        DexSessionMode.MobilePortrait -> "Experiencia móvil"
        is DexSessionMode.Active -> mode.profile.displayName
    }
    val activeReason = when (mode) {
        DexSessionMode.MobilePortrait -> "Vista vertical activa en este dispositivo"
        is DexSessionMode.Active -> mode.reason.label
    }

    DexGlassPanel(elevated = true) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.colors.primaryAccent.copy(alpha = 0.16f),
                    modifier = Modifier.size(38.dp),
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = activeIcon,
                            contentDescription = null,
                            tint = tokens.colors.primaryAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = activeReason,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.primaryAccent,
                        maxLines = 2,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = tokens.colors.surfaceContainerLow.copy(alpha = 0.55f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "${env.aspectRatioLabel} • ${env.widthDp}×${env.heightDp} dp",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = tokens.colors.textPrimary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = tokens.colors.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Rendimiento automático: $tierName",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colors.textSecondary,
                        )
                    }
                    Text(
                        text = tierSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.textMuted,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivationCard(
    manualPolicy: DexManualPolicy,
    enableHover: Boolean,
    entryFocusRequester: FocusRequester,
    onUpdateManualPolicy: (DexManualPolicy) -> Unit,
) {
    val tokens = LocalAppDesign.current
    DexGlassPanel {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Activación",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = tokens.colors.textPrimary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DexManualPolicy.entries.forEachIndexed { idx, policy ->
                    DexFilterPill(
                        label = policy.label,
                        selected = manualPolicy == policy,
                        enableHover = enableHover,
                        testTag = "dex_manual_${policy.name.lowercase()}",
                        onClick = { onUpdateManualPolicy(policy) },
                        modifier = if (idx == 0) {
                            Modifier.focusRequester(entryFocusRequester)
                        } else {
                            Modifier
                        },
                    )
                }
            }
            Text(
                text = manualPolicy.description,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun DetectionCard(
    autoDetectTv: Boolean,
    autoDetectDex: Boolean,
    enableHover: Boolean,
    onToggleTv: () -> Unit,
    onToggleDex: () -> Unit,
) {
    val tokens = LocalAppDesign.current
    DexGlassPanel {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Detección automática",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = tokens.colors.textPrimary,
            )
            DexToggleRow(
                icon = Icons.Rounded.Tv,
                title = "Android TV / Google TV",
                subtitle = "Aplica el perfil de TV con márgenes seguros y control remoto.",
                checked = autoDetectTv,
                enableHover = enableHover,
                testTag = "dex_toggle_auto_tv",
                onToggle = onToggleTv,
            )
            DexToggleRow(
                icon = Icons.Rounded.DesktopWindows,
                title = "Samsung DeX / Escritorio",
                subtitle = "Aplica el perfil de escritorio con ventanas, ratón y teclado.",
                checked = autoDetectDex,
                enableHover = enableHover,
                testTag = "dex_toggle_auto_dex",
                onToggle = onToggleDex,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrientationCard(
    orientationPolicy: DexOrientationPolicy,
    landscapePolicy: DexLandscapePolicy,
    isSystemManaged: Boolean,
    enableHover: Boolean,
    onUpdateOrientation: (DexOrientationPolicy) -> Unit,
    onUpdateLandscape: (DexLandscapePolicy) -> Unit,
) {
    val tokens = LocalAppDesign.current
    DexGlassPanel {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Orientación",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = tokens.colors.textPrimary,
            )
            if (!isSystemManaged) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Al activar Modo DEX",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.colors.textSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DexOrientationPolicy.entries.forEach { policy ->
                            DexFilterPill(
                                label = policy.label,
                                selected = orientationPolicy == policy,
                                enableHover = enableHover,
                                testTag = "dex_orientation_${policy.name.lowercase()}",
                                onClick = { onUpdateOrientation(policy) },
                            )
                        }
                    }
                    Text(
                        text = orientationPolicy.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.textSecondary,
                    )
                }
            } else {
                Text(
                    text = "La orientación de ventana la administra el sistema en este entorno.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Activación al girar a horizontal",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.colors.textSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DexLandscapePolicy.entries.forEach { policy ->
                        DexFilterPill(
                            label = policy.label,
                            selected = landscapePolicy == policy,
                            enableHover = enableHover,
                            testTag = "dex_landscape_${policy.name.lowercase()}",
                            onClick = { onUpdateLandscape(policy) },
                        )
                    }
                }
                Text(
                    text = landscapePolicy.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileCard(
    profileOverride: DexProfileOverride,
    enableHover: Boolean,
    onUpdateProfile: (DexProfileOverride) -> Unit,
) {
    val tokens = LocalAppDesign.current
    DexGlassPanel {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Perfil de entorno",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = tokens.colors.textPrimary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DexProfileOverride.entries.forEach { profile ->
                    DexFilterPill(
                        label = profile.label,
                        selected = profileOverride == profile,
                        enableHover = enableHover,
                        testTag = "dex_profile_${profile.name.lowercase()}",
                        onClick = { onUpdateProfile(profile) },
                    )
                }
            }
            Text(
                text = profileOverride.description,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun InputPreferencesCard(
    showVirtualKeyboard: Boolean,
    enableHover: Boolean,
    onToggleKeyboard: () -> Unit,
) {
    val tokens = LocalAppDesign.current
    DexGlassPanel {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Preferencias de entrada",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = tokens.colors.textPrimary,
            )
            DexToggleRow(
                icon = Icons.Rounded.Keyboard,
                title = "Teclado en pantalla en Buscador",
                subtitle = "Útil con control remoto cuando no hay teclado físico.",
                checked = showVirtualKeyboard,
                enableHover = enableHover,
                testTag = "dex_toggle_virtual_kb",
                onToggle = onToggleKeyboard,
            )
        }
    }
}

/**
 * Reusable compact dialog opened when needed from classic Settings.
 */
@Composable
fun DexSettingsDialog(
    snapshot: DexRuntimeSnapshot,
    actions: DexSettingsActions,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val config = snapshot.config

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag("dex_settings_dialog"),
            shape = tokens.shapes.dialog,
            color = dexGlassSurfaceColor(tokens, elevated = true),
            border = BorderStroke(1.dp, tokens.colors.borderStrong),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = tokens.colors.primaryAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "Modo DEX",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = tokens.colors.textPrimary,
                            )
                            Text(
                                text = when (val mode = snapshot.sessionMode) {
                                    is DexSessionMode.Active -> "${mode.profile.displayName} • ${mode.reason.label}"
                                    DexSessionMode.MobilePortrait -> "Experiencia móvil activa"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.colors.primaryAccent,
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "Activación",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.colors.textPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DexManualPolicy.entries.forEach { policy ->
                            DexFilterPill(
                                label = "${policy.label} — ${policy.description}",
                                selected = config.manualPolicy == policy,
                                onClick = { actions.onUpdateManualPolicy(policy) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        DexActionButton(
                            label = "Cerrar",
                            primary = true,
                            onClick = onDismiss,
                            testTag = "dex_settings_dialog_close",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DexToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enableHover: Boolean,
    testTag: String,
    onToggle: () -> Unit,
) {
    val tokens = LocalAppDesign.current
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .dexFocusable(
                shape = shape,
                onClick = onToggle,
                enableHover = enableHover,
                focusedScale = 1.015f,
                unfocusedBorderColor = tokens.colors.border.copy(alpha = 0.5f),
            ),
        shape = shape,
        color = tokens.colors.surfaceContainerLow.copy(alpha = 0.55f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) tokens.colors.primaryAccent else tokens.colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(4.dp))
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = tokens.colors.onPrimaryAccent,
                    checkedTrackColor = tokens.colors.primaryAccent,
                ),
            )
        }
    }
}
