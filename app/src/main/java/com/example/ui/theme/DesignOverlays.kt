package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp

/**
 * Shared style-aware AlertDialog adapting geometry, container elevation,
 * border thickness, and hard-offset shadow across all 5 visual styles.
 */
@Composable
fun StyledAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val dialogShape = tokens.shapes.dialog
    val containerColor = when (tokens.style) {
        AppVisualStyle.GLASSMORPHISM -> c.surfaceContainerHigh.copy(alpha = if (tokens.isDark) 0.94f else 0.96f)
        AppVisualStyle.NEOBRUTALISM -> c.surface
        AppVisualStyle.MATERIAL_3 -> c.surfaceContainerHigh
        AppVisualStyle.HOLOGRAPHIC -> c.surfaceContainerHigh.copy(alpha = if (tokens.isDark) 0.96f else 0.98f)
        AppVisualStyle.OBSIDIAN -> c.surfaceContainerHigh
    }
    val styledBorderMod = when (tokens.style) {
        AppVisualStyle.HOLOGRAPHIC -> Modifier.border(
            width = tokens.elevation.borderWidth,
            brush = rememberIridescentBorderBrush(isSelected = true),
            shape = dialogShape,
        )
        AppVisualStyle.OBSIDIAN -> Modifier.border(
            width = tokens.elevation.borderWidth,
            brush = rememberMetallicBorderBrush(isSelected = false),
            shape = dialogShape,
        )
        else -> Modifier
    }
    val neoShadowMod = if (tokens.elevation.useHardShadow) {
        Modifier
            .padding(end = tokens.elevation.hardShadowOffsetX, bottom = tokens.elevation.hardShadowOffsetY)
            .drawBehind {
                val ox = tokens.elevation.hardShadowOffsetX.toPx()
                val oy = tokens.elevation.hardShadowOffsetY.toPx()
                val r = 6.dp.toPx()
                drawRoundRect(
                    color = c.shadowColor,
                    topLeft = Offset(ox, oy),
                    size = size,
                    cornerRadius = CornerRadius(r, r),
                )
            }
    } else {
        Modifier
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier.then(neoShadowMod).then(styledBorderMod),
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = dialogShape,
        containerColor = containerColor,
        titleContentColor = c.textPrimary,
        textContentColor = c.textSecondary,
        tonalElevation = if (tokens.style == AppVisualStyle.MATERIAL_3) 6.dp else 0.dp,
    )
}

/**
 * Shared style-aware DropdownMenu so contextual menus stay visually cohesive
 * across all 5 visual styles and both luminance modes.
 */
@Composable
fun StyledDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    val containerColor = when (tokens.style) {
        AppVisualStyle.GLASSMORPHISM -> c.surfaceContainerHigh.copy(alpha = if (tokens.isDark) 0.94f else 0.97f)
        AppVisualStyle.NEOBRUTALISM -> c.surface
        AppVisualStyle.MATERIAL_3 -> c.surfaceContainerHigh
        AppVisualStyle.HOLOGRAPHIC -> c.surfaceContainerHigh.copy(alpha = if (tokens.isDark) 0.96f else 0.98f)
        AppVisualStyle.OBSIDIAN -> c.surfaceContainerHigh
    }
    val border = when (tokens.style) {
        AppVisualStyle.HOLOGRAPHIC -> BorderStroke(
            width = tokens.elevation.borderWidth,
            brush = rememberIridescentBorderBrush(isSelected = false),
        )
        AppVisualStyle.OBSIDIAN -> BorderStroke(
            width = tokens.elevation.borderWidth,
            brush = rememberMetallicBorderBrush(isSelected = false),
        )
        AppVisualStyle.NEOBRUTALISM -> BorderStroke(width = tokens.elevation.borderWidth, color = c.border)
        AppVisualStyle.GLASSMORPHISM -> BorderStroke(
            width = tokens.elevation.borderWidth,
            color = c.specularTop.copy(alpha = if (tokens.isDark) 0.45f else 0.85f),
        )
        AppVisualStyle.MATERIAL_3 -> BorderStroke(
            width = tokens.elevation.borderWidth,
            color = c.border.copy(alpha = 0.7f),
        )
    }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = tokens.shapes.dropdown,
        containerColor = containerColor,
        border = border,
        shadowElevation = tokens.elevation.overlayShadowElevation,
        content = content,
    )
}

/**
 * Style-aware bottom sheet drag handle.
 */
@Composable
fun StyledSheetDragHandle(modifier: Modifier = Modifier) {
    val tokens = LocalAppDesign.current
    val width = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> 48.dp
        AppVisualStyle.GLASSMORPHISM -> 42.dp
        AppVisualStyle.MATERIAL_3 -> 36.dp
        AppVisualStyle.HOLOGRAPHIC -> 44.dp
        AppVisualStyle.OBSIDIAN -> 40.dp
    }
    val height = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> 5.dp
        AppVisualStyle.OBSIDIAN -> 3.5.dp
        else -> 4.dp
    }
    val handleShape = when (tokens.style) {
        AppVisualStyle.NEOBRUTALISM -> RoundedCornerShape(2.dp)
        AppVisualStyle.OBSIDIAN -> RoundedCornerShape(2.dp)
        else -> CircleShape
    }
    val bgModifier = when (tokens.style) {
        AppVisualStyle.HOLOGRAPHIC -> Modifier.background(rememberHolographicActiveBarBrush(), handleShape)
        AppVisualStyle.OBSIDIAN -> Modifier.background(rememberObsidianEdgeBrush(), handleShape)
        AppVisualStyle.NEOBRUTALISM -> Modifier.background(tokens.colors.border, handleShape)
        else -> Modifier.background(tokens.colors.borderStrong.copy(alpha = 0.65f), handleShape)
    }
    Box(
        modifier = modifier
            .padding(top = 12.dp, bottom = 6.dp)
            .width(width)
            .height(height)
            .clip(handleShape)
            .then(bgModifier),
    )
}

/**
 * Shared contrast-verified colors for OutlinedTextField across all styles and palettes.
 */
@Composable
fun styledOutlinedTextFieldColors(): TextFieldColors {
    val tokens = LocalAppDesign.current
    val c = tokens.colors
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = if (tokens.style == AppVisualStyle.NEOBRUTALISM && !tokens.isDark) c.border else c.primaryAccent,
        unfocusedBorderColor = c.borderStrong.copy(alpha = if (tokens.style == AppVisualStyle.NEOBRUTALISM) 1f else 0.72f),
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedLabelColor = c.accentText,
        unfocusedLabelColor = c.textSecondary,
        focusedPlaceholderColor = c.textMuted,
        unfocusedPlaceholderColor = c.textMuted,
        cursorColor = c.accentText,
    )
}
