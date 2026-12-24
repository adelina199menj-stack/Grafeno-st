package com.example.modo_dex.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.modo_dex.focus.dexFocusable
import com.example.modo_dex.performance.dexGlassSurfaceColor
import com.example.ui.theme.LocalAppDesign

private val KeyboardRows = listOf(
    listOf("A", "B", "C", "D", "E", "F", "G"),
    listOf("H", "I", "J", "K", "L", "M", "N"),
    listOf("O", "P", "Q", "R", "S", "T", "U"),
    listOf("V", "W", "X", "Y", "Z", "0", "1"),
    listOf("2", "3", "4", "5", "6", "7", "8"),
)

/**
 * Compact on-screen D-pad keyboard for TVs whose system IME obscures the results grid
 * or behaves poorly with remote controls. Optional (toggleable in Modo DEX settings).
 */
@Composable
fun DexSearchKeyboard(
    onAppendChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onSpace: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    enableHover: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dex_search_keyboard"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        KeyboardRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { key ->
                    KeyboardKey(
                        label = key,
                        enableHover = enableHover,
                        onClick = { onAppendChar(key) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KeyboardKey(
                label = "ESPACIO",
                enableHover = enableHover,
                onClick = onSpace,
                modifier = Modifier.weight(1.7f),
            )
            KeyboardKey(
                label = "⌫",
                enableHover = enableHover,
                onClick = onBackspace,
                modifier = Modifier.weight(1f),
            )
            KeyboardKey(
                label = "LIMPIAR",
                enableHover = enableHover,
                onClick = onClear,
                modifier = Modifier.weight(1.3f),
            )
            KeyboardKey(
                label = "BUSCAR",
                accent = true,
                enableHover = enableHover,
                onClick = onSubmit,
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("dex_kb_submit"),
            )
        }
    }
}

@Composable
private fun KeyboardKey(
    label: String,
    onClick: () -> Unit,
    enableHover: Boolean,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val tokens = LocalAppDesign.current
    val shape = RoundedCornerShape(10.dp)
    Surface(
        modifier = modifier
            .height(44.dp)
            .dexFocusable(
                shape = shape,
                onClick = onClick,
                enableHover = enableHover,
                focusedScale = 1.05f,
                unfocusedBorderColor = if (accent) tokens.colors.primaryAccent.copy(alpha = 0.5f) else tokens.colors.border,
            ),
        shape = shape,
        color = if (accent) {
            tokens.colors.primaryAccent
        } else {
            dexGlassSurfaceColor(tokens, elevated = true)
        },
        contentColor = if (accent) tokens.colors.onPrimaryAccent else tokens.colors.textPrimary,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = if (label.length == 1) FontFamily.Monospace else FontFamily.Default,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
