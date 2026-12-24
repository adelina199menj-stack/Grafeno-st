package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.DesignComparisonController
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyleAccentPalette
import com.example.ui.theme.StyledButton
import com.example.ui.theme.StyledCard
import com.example.ui.theme.StyledDivider
import com.example.ui.theme.StyledOutlinedButton
import com.example.ui.theme.StyledPill
import com.example.ui.theme.StyledSwitch
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeSelection
import com.example.ui.theme.colorTokensFor
import com.example.ui.theme.elevationTokensFor
import com.example.ui.theme.palettesForStyle
import com.example.ui.theme.shapeTokensFor

/**
 * Authoritative appearance settings screen exposing:
 * 1. Mode selector (Sistema / Claro / Oscuro)
 * 2. Visual style selector (Glassmorphism / Neobrutalismo / Material Design 3 / Holographic / Obsidian)
 * 3. Style-specific accent palette selector
 * 4. Compact catalog grid toggle
 * 5. Debug-only comparison toggle (never shown in release builds)
 */
@Composable
fun AppearanceStudioScreen(
    viewModel: SettingsViewModel,
    contentBottomPadding: Dp,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tokens = LocalAppDesign.current
    val selection = remember(settings.themePresetId) { ThemeSelection.decode(settings.themePresetId) }
    val activePalettes = remember(selection.style) { palettesForStyle(selection.style) }
    val activePalette = remember(selection) { selection.resolvedPalette() }

    var previewTabIndex by remember { mutableIntStateOf(0) }
    var previewSaved by remember { mutableStateOf(true) }
    var previewToggle by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentBottomPadding + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("appearance_studio_back"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        tint = tokens.colors.accentText,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.appearance_studio_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${tokens.style.displayName} • ${activePalette.displayName} • ${tokens.resolvedModeLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Live Interactive Preview Stage
        item {
            LiveStylePreviewStage(
                previewTabIndex = previewTabIndex,
                onSelectPreviewTab = { previewTabIndex = it },
                previewSaved = previewSaved,
                onToggleSaved = { previewSaved = !previewSaved },
                previewToggle = previewToggle,
                onToggleSwitch = { previewToggle = it },
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
            )
        }

        // 1. Selector de modo (Sistema / Claro / Oscuro)
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.appearance_mode_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.colors.textPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ThemeModeOptionCard(
                        icon = Icons.Rounded.BrightnessAuto,
                        label = ThemeMode.SYSTEM.shortLabel,
                        selected = selection.mode == ThemeMode.SYSTEM,
                        tag = "theme_mode_system",
                        onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                        modifier = Modifier.weight(1f),
                    )
                    ThemeModeOptionCard(
                        icon = Icons.Rounded.LightMode,
                        label = ThemeMode.LIGHT.shortLabel,
                        selected = selection.mode == ThemeMode.LIGHT,
                        tag = "theme_mode_light",
                        onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f),
                    )
                    ThemeModeOptionCard(
                        icon = Icons.Rounded.DarkMode,
                        label = ThemeMode.DARK.shortLabel,
                        selected = selection.mode == ThemeMode.DARK,
                        tag = "theme_mode_dark",
                        onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 2. Selector de estilo (Cristal / Neobrutal / Material Design 3 / Holográfico / Obsidiana)
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.appearance_style_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.colors.textPrimary,
                )
                Text(
                    text = stringResource(R.string.appearance_style_section_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.textSecondary,
                )
            }
        }

        AppVisualStyle.entries.forEach { style ->
            item(key = style.id) {
                StyleOptionCard(
                    style = style,
                    previewIsDark = tokens.isDark,
                    activePaletteId = if (selection.style == style) activePalette.id else null,
                    selected = selection.style == style,
                    onClick = { viewModel.setVisualStyle(style) },
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .testTag("style_option_${style.id}"),
                )
            }
        }

        // 3. Selector de paleta de acento (específico del estilo seleccionado)
        item {
            AccentPaletteSelectorSection(
                palettes = activePalettes,
                selectedPaletteId = activePalette.id,
                onSelectPalette = viewModel::setAccentPalette,
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
            )
        }

        // 4. Selector de cuadrícula compacta del catálogo (2 columnas por fila)
        item {
            StyledCard(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cuadrícula compacta en catálogo",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.colors.textPrimary,
                        )
                        Text(
                            text = if (settings.compactGrid) {
                                "Activa • Tarjetas compactas (2 columnas por fila)"
                            } else {
                                "Desactivada • Tarjetas amplias (2 columnas por fila)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.colors.textSecondary,
                        )
                    }
                    StyledSwitch(
                        checked = settings.compactGrid,
                        onCheckedChange = viewModel::setCompactGrid,
                        modifier = Modifier.testTag("studio_compact_grid_switch"),
                    )
                }
            }
        }

        // 5. Interruptor de comparación (exclusivo de compilaciones debug)
        if (BuildConfig.DEBUG) {
            item(key = "debug_legacy_comparison") {
                StyledCard(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Modo de comparación (Debug)",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.colors.textPrimary,
                            )
                            Text(
                                text = if (DesignComparisonController.useLegacyDesign) {
                                    "Activo • Referencia anterior sin transformaciones nuevas"
                                } else {
                                    "Desactivado • Sistema nuevo de 5 estilos activo"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.colors.textSecondary,
                            )
                        }
                        StyledSwitch(
                            checked = DesignComparisonController.useLegacyDesign,
                            onCheckedChange = { DesignComparisonController.useLegacyDesign = it },
                            modifier = Modifier.testTag("debug_legacy_comparison_switch"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccentPaletteSelectorSection(
    palettes: List<StyleAccentPalette>,
    selectedPaletteId: String,
    onSelectPalette: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Paleta de acento",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
            )
            Text(
                text = "Combinaciones calibradas para ${tokens.style.displayName} con contraste verificado.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            palettes.forEach { palette ->
                val isSelected = palette.id == selectedPaletteId
                val primarySwatch = palette.previewPrimary(tokens.isDark)
                val secondarySwatch = palette.previewSecondary(tokens.isDark)
                val swatchShape = if (tokens.style == AppVisualStyle.NEOBRUTALISM) {
                    RoundedCornerShape(4.dp)
                } else {
                    CircleShape
                }
                StyledCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("palette_option_${palette.id}"),
                    shape = tokens.shapes.cardCompact,
                    selected = isSelected,
                    containerColor = when {
                        isSelected && tokens.style == AppVisualStyle.NEOBRUTALISM -> c.surfaceElevated
                        isSelected -> c.activePillBg
                        else -> c.surface
                    },
                    borderColor = when {
                        isSelected && tokens.style == AppVisualStyle.NEOBRUTALISM -> c.border
                        isSelected -> primarySwatch
                        else -> c.border
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    onClick = { onSelectPalette(palette.id) },
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(swatchShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(primarySwatch, secondarySwatch),
                                    ),
                                )
                                .border(
                                    width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 1.dp,
                                    color = if (tokens.style == AppVisualStyle.NEOBRUTALISM) {
                                        c.border
                                    } else {
                                        Color.White.copy(alpha = if (tokens.isDark) 0.45f else 0.85f)
                                    },
                                    shape = swatchShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Paleta activa",
                                    tint = if (tokens.isDark) palette.darkOnPrimary else palette.lightOnPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Text(
                            text = palette.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) c.textPrimary else c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveStylePreviewStage(
    previewTabIndex: Int,
    onSelectPreviewTab: (Int) -> Unit,
    previewSaved: Boolean,
    onToggleSaved: () -> Unit,
    previewToggle: Boolean,
    onToggleSwitch: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val stageShape = tokens.shapes.panel
    val stageTabs = listOf("Todo", "En emisión", "Películas")

    StyledCard(
        modifier = modifier.testTag("appearance_live_preview"),
        shape = stageShape,
        containerColor = if (tokens.style == AppVisualStyle.GLASSMORPHISM) {
            c.surfaceContainerLow
        } else {
            c.surfaceContainerHigh
        },
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.appearance_preview_badge),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = c.accentText,
                )
                AnimatedContent(
                    targetState = "${tokens.style.displayName} • ${tokens.palette.displayName}",
                    transitionSpec = {
                        fadeIn(tween(tokens.motion.overlayDurationMs)) togetherWith
                            fadeOut(tween(tokens.motion.overlayDurationMs))
                    },
                    label = "preview_style_name",
                ) { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                    )
                }
            }

            StyledCard(
                modifier = Modifier.fillMaxWidth(),
                shape = tokens.shapes.cardCompact,
                containerColor = c.surface,
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 58.dp, height = 80.dp)
                            .clip(tokens.shapes.badge)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(c.primaryAccent, c.secondaryAccent),
                                ),
                            )
                            .border(
                                width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 1.dp,
                                color = if (tokens.style == AppVisualStyle.NEOBRUTALISM) c.border else Color.White.copy(alpha = 0.35f),
                                shape = tokens.shapes.badge,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = c.onPrimaryAccent,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Episodio destacado",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accentText,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Crónicas del Horizonte",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Temp. 2 • Ep. 08 • Subtitulado",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stageTabs.forEachIndexed { index, label ->
                    StyledPill(
                        label = label,
                        selected = previewTabIndex == index,
                        onClick = { onSelectPreviewTab(index) },
                        modifier = Modifier.testTag("preview_pill_$index"),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StyledButton(
                    onClick = onToggleSaved,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("preview_primary_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Reproducir",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                StyledOutlinedButton(
                    onClick = onToggleSaved,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("preview_secondary_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = if (previewSaved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (previewSaved) "En Mi Lista" else "Guardar",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            StyledDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (tokens.reducedMotion) {
                        "Conmutador (movimiento reducido)"
                    } else {
                        "Animación y conmutador"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StyledSwitch(
                    checked = previewToggle,
                    onCheckedChange = onToggleSwitch,
                    modifier = Modifier.testTag("preview_switch"),
                )
            }

            // Miniature Bottom Dock
            val dockShape = tokens.shapes.dock
            val dockItemShape = tokens.shapes.dockItem
            val miniDockBorder = when {
                tokens.elevation.useIridescentBorder -> com.example.ui.theme.rememberIridescentBorderBrush(isSelected = false)
                tokens.elevation.useMetallicMaterial -> com.example.ui.theme.rememberMetallicBorderBrush(isSelected = false)
                else -> null
            }
            val miniDockSheen = if (tokens.elevation.useMetallicMaterial) {
                com.example.ui.theme.rememberObsidianSurfaceSheenBrush(elevated = true)
            } else {
                null
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(dockShape)
                    .background(c.floatingGlassTint, dockShape)
                    .then(if (miniDockSheen != null) Modifier.background(miniDockSheen, dockShape) else Modifier)
                    .then(
                        if (miniDockBorder != null) {
                            Modifier.border(
                                width = tokens.elevation.borderWidth,
                                brush = miniDockBorder,
                                shape = dockShape,
                            )
                        } else {
                            Modifier.border(
                                width = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 2.dp else 1.dp,
                                color = if (tokens.style == AppVisualStyle.NEOBRUTALISM) c.border else c.floatingGlassBorderTop,
                                shape = dockShape,
                            )
                        },
                    )
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    listOf(
                        Icons.Rounded.Home to "Inicio",
                        Icons.Rounded.Search to "Buscar",
                        Icons.Rounded.Settings to "Ajustes",
                    ).forEachIndexed { idx, (icon, label) ->
                        val active = idx == 0
                        val itemTint = when {
                            active && tokens.style == AppVisualStyle.NEOBRUTALISM -> c.onPrimaryAccent
                            active -> c.onActivePill
                            else -> c.textMuted
                        }
                        val itemBg = when {
                            active && tokens.style == AppVisualStyle.NEOBRUTALISM -> c.primaryAccent
                            active -> c.activePillBg
                            else -> Color.Transparent
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(dockItemShape)
                                .background(itemBg, dockItemShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = itemTint,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = itemTint,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeModeOptionCard(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val fg by animateColorAsState(
        targetValue = when {
            selected && tokens.style == AppVisualStyle.NEOBRUTALISM -> tokens.colors.onPrimaryAccent
            selected -> tokens.colors.onActivePill
            else -> tokens.colors.textSecondary
        },
        animationSpec = tokens.motion.colorEffectSpec,
        label = "mode_fg",
    )
    StyledCard(
        modifier = modifier
            .heightIn(min = 66.dp)
            .testTag(tag),
        shape = tokens.shapes.cardCompact,
        selected = selected,
        containerColor = when {
            selected && tokens.style == AppVisualStyle.NEOBRUTALISM -> tokens.colors.primaryAccent
            selected -> tokens.colors.activePillBg
            else -> tokens.colors.surface
        },
        borderColor = if (selected) {
            if (tokens.style == AppVisualStyle.NEOBRUTALISM) tokens.colors.border else tokens.colors.primaryAccent
        } else {
            tokens.colors.border
        },
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StyleOptionCard(
    style: AppVisualStyle,
    previewIsDark: Boolean,
    activePaletteId: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentTokens = LocalAppDesign.current
    StyledCard(
        modifier = modifier,
        selected = selected,
        containerColor = if (selected && currentTokens.style != AppVisualStyle.NEOBRUTALISM) {
            currentTokens.colors.activePillBg.copy(alpha = if (currentTokens.isDark) 0.42f else 0.56f)
        } else {
            currentTokens.colors.surface
        },
        borderColor = if (selected) {
            if (currentTokens.style == AppVisualStyle.NEOBRUTALISM) currentTokens.colors.border else currentTokens.colors.primaryAccent
        } else {
            currentTokens.colors.border
        },
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StyleMiniSwatch(
                targetStyle = style,
                isDark = previewIsDark,
                paletteId = activePaletteId,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = style.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = currentTokens.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(if (currentTokens.style == AppVisualStyle.NEOBRUTALISM) RoundedCornerShape(4.dp) else CircleShape)
                                .background(currentTokens.colors.primaryAccent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Estilo activo",
                                tint = currentTokens.colors.onPrimaryAccent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Text(
                    text = style.shortTagline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = currentTokens.colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    style.traitChips.forEach { trait ->
                        Box(
                            modifier = Modifier
                                .clip(currentTokens.shapes.chip)
                                .background(currentTokens.colors.surfaceContainerHigh)
                                .border(
                                    width = if (currentTokens.style == AppVisualStyle.NEOBRUTALISM) 1.5.dp else 0.75.dp,
                                    color = currentTokens.colors.border,
                                    shape = currentTokens.shapes.chip,
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = trait,
                                style = MaterialTheme.typography.labelSmall,
                                color = currentTokens.colors.textPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleMiniSwatch(
    targetStyle: AppVisualStyle,
    isDark: Boolean,
    paletteId: String?,
) {
    val swatchPalette = remember(targetStyle, paletteId) {
        com.example.ui.theme.resolvePaletteFor(targetStyle, paletteId)
    }
    val swatchColors = remember(targetStyle, isDark, swatchPalette) {
        colorTokensFor(targetStyle, isDark, swatchPalette)
    }
    val swatchShapes = remember(targetStyle) { shapeTokensFor(targetStyle) }
    val swatchElev = remember(targetStyle) { elevationTokensFor(targetStyle) }

    Box(
        modifier = Modifier
            .size(width = 76.dp, height = 88.dp)
            .clip(RoundedCornerShape(if (targetStyle == AppVisualStyle.NEOBRUTALISM) 6.dp else 16.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(swatchColors.bgTop, swatchColors.bgBottom),
                ),
            )
            .drawBehind {
                if (swatchElev.useAmbientMesh) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(swatchColors.ambientGlowPrimary.copy(alpha = 0.65f), Color.Transparent),
                            center = Offset(size.width * 0.25f, size.height * 0.2f),
                            radius = size.maxDimension * 0.7f,
                        ),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(swatchColors.ambientGlowSecondary.copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.8f),
                            radius = size.maxDimension * 0.65f,
                        ),
                    )
                }
            }
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val innerCardMod = if (swatchElev.useHardShadow) {
            Modifier
                .fillMaxSize()
                .padding(end = 3.dp, bottom = 3.dp)
                .drawBehind {
                    drawRoundRect(
                        color = swatchColors.shadowColor,
                        topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                        size = size,
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                }
        } else {
            Modifier.fillMaxSize()
        }

        Box(modifier = innerCardMod) {
            val swatchBorderMod = when {
                swatchElev.useIridescentBorder -> Modifier.border(
                    width = 1.25.dp,
                    brush = com.example.ui.theme.buildIridescentBorderBrush(
                        primary = swatchColors.primaryAccent,
                        secondary = swatchColors.secondaryAccent,
                        specular = swatchColors.specularTop,
                        isDark = isDark,
                        emphasized = true,
                    ),
                    shape = swatchShapes.cardCompact,
                )
                swatchElev.useMetallicMaterial -> Modifier.border(
                    width = 1.dp,
                    brush = com.example.ui.theme.buildMetallicBorderBrush(
                        specular = swatchColors.specularTop,
                        border = swatchColors.borderStrong,
                        bottom = swatchColors.specularBottom,
                        accent = swatchColors.primaryAccent,
                        isDark = isDark,
                        emphasized = false,
                    ),
                    shape = swatchShapes.cardCompact,
                )
                else -> Modifier.border(
                    width = if (swatchElev.useHardShadow) 2.dp else 1.dp,
                    color = if (swatchElev.useSpecularBorder) swatchColors.specularTop else swatchColors.border,
                    shape = swatchShapes.cardCompact,
                )
            }
            val swatchSheenMod = when {
                swatchElev.useIridescentBorder -> Modifier.background(
                    brush = com.example.ui.theme.buildHolographicSheenBrush(
                        primary = swatchColors.primaryAccent,
                        secondary = swatchColors.secondaryAccent,
                        isDark = isDark,
                        subtle = false,
                    ),
                    shape = swatchShapes.cardCompact,
                )
                swatchElev.useMetallicMaterial -> Modifier.background(
                    brush = com.example.ui.theme.buildObsidianSurfaceSheenBrush(
                        highlight = swatchColors.specularTop,
                        isDark = isDark,
                        elevated = true,
                    ),
                    shape = swatchShapes.cardCompact,
                )
                else -> Modifier
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(swatchShapes.cardCompact)
                    .background(swatchColors.surface, swatchShapes.cardCompact)
                    .then(swatchSheenMod)
                    .then(swatchBorderMod)
                    .padding(7.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(7.dp)
                        .clip(swatchShapes.pill)
                        .background(swatchColors.textPrimary.copy(alpha = 0.82f)),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(swatchShapes.pill)
                        .background(swatchColors.textMuted.copy(alpha = 0.45f)),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(swatchShapes.button)
                            .background(swatchColors.primaryAccent)
                            .then(
                                if (swatchElev.useHardShadow) {
                                    Modifier.border(1.5.dp, swatchColors.border, swatchShapes.button)
                                } else {
                                    Modifier
                                },
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(14.dp)
                            .clip(swatchShapes.badge)
                            .background(swatchColors.secondaryAccent.copy(alpha = 0.85f)),
                    )
                }
            }
        }
    }
}
