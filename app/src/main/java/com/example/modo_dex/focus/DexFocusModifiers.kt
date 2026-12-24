package com.example.modo_dex.focus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.modo_dex.performance.LocalDexBudget
import com.example.ui.theme.LocalAppDesign

/**
 * Unified focus + hover + click modifier for every interactive surface in Modo DEX.
 * Uses GPU-light border + graphicsLayer scale (never realtime blur) so 1–2 GB RAM TVs
 * maintain crisp 60fps focus feedback while DeX users get mouse hover + hand cursor.
 */
@Composable
fun Modifier.dexFocusable(
    shape: Shape,
    onClick: () -> Unit,
    enabled: Boolean = true,
    enableHover: Boolean = true,
    focusedScale: Float = 1.035f,
    borderWidth: Dp = 2.dp,
    accentColor: Color = LocalAppDesign.current.colors.primaryAccent,
    unfocusedBorderColor: Color = Color.Transparent,
    role: Role = Role.Button,
    onFocusChange: ((Boolean) -> Unit)? = null,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val budget = LocalDexBudget.current

    val targetScale = when {
        !enabled -> 1f
        !budget.allowFocusScaleAnimation -> 1f
        isFocused -> focusedScale
        enableHover && isHovered -> 1.015f
        else -> 1f
    }

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (budget.animationDurationMs <= 0) {
            androidx.compose.animation.core.snap()
        } else {
            tween(durationMillis = budget.animationDurationMs)
        },
        label = "dex_focus_scale",
    )

    val activeBorderColor = when {
        isFocused -> accentColor
        enableHover && isHovered -> accentColor.copy(alpha = 0.55f)
        else -> unfocusedBorderColor
    }
    val activeBorderWidth = when {
        isFocused -> borderWidth
        enableHover && isHovered -> 1.5.dp
        else -> if (unfocusedBorderColor == Color.Transparent) 0.dp else 1.dp
    }

    return this
        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .then(
            if (activeBorderWidth > 0.dp) {
                Modifier.border(activeBorderWidth, activeBorderColor, shape)
            } else {
                Modifier
            },
        )
        .then(
            if (enableHover && enabled) {
                Modifier
                    .hoverable(interactionSource)
                    .pointerHoverIcon(PointerIcon.Hand)
            } else {
                Modifier
            },
        )
        .onFocusChanged { state -> onFocusChange?.invoke(state.isFocused) }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
}

/**
 * Pure visual border/scale modifier for controls that already manage their own click
 * handler (e.g., TextField containers or custom KeyEvent rows).
 */
@Composable
fun Modifier.dexFocusRing(
    isFocused: Boolean,
    shape: Shape,
    borderWidth: Dp = 2.dp,
    accentColor: Color = LocalAppDesign.current.colors.primaryAccent,
    unfocusedBorderColor: Color = Color.Transparent,
): Modifier {
    val activeColor = if (isFocused) accentColor else unfocusedBorderColor
    val width = if (isFocused) borderWidth else if (unfocusedBorderColor == Color.Transparent) 0.dp else 1.dp
    return if (width > 0.dp) {
        this.border(width, activeColor, shape)
    } else {
        this
    }
}
