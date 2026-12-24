package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.StyledAlertDialog
import com.example.ui.theme.styledOutlinedTextFieldColors

@Composable
fun RedeemCodeDialog(
    busy: Boolean,
    isGuest: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    val design = LocalAppDesign.current
    var codeText by remember { mutableStateOf("") }
    StyledAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ConfirmationNumber,
                    contentDescription = null,
                    tint = design.colors.accentText,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Canjear código",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = KoriPalette.TextPrimary,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isGuest) {
                        "Necesitas iniciar sesión con Google para canjear códigos."
                    } else {
                        "Introduce tu código (letras, números, - o _) para sumar puntos o desbloquear cosméticos."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = KoriPalette.TextSecondary,
                )
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { raw ->
                        codeText = raw.uppercase()
                            .filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                            .take(32)
                    },
                    singleLine = true,
                    enabled = !busy && !isGuest,
                    label = { Text("Código") },
                    placeholder = { Text("EJ: VERANO-2026") },
                    shape = design.shapes.input,
                    colors = styledOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("redeem_code_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(codeText) },
                enabled = !busy && !isGuest && codeText.trim().length >= 4,
                shape = design.shapes.button,
                colors = ButtonDefaults.buttonColors(
                    containerColor = design.colors.primaryAccent,
                    contentColor = design.colors.onPrimaryAccent,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("redeem_code_confirm_button"),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = design.colors.onPrimaryAccent,
                    )
                } else {
                    Text(text = "Canjear", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                shape = design.shapes.button,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("redeem_code_cancel_button"),
            ) {
                Text(text = "Cancelar", color = KoriPalette.TextSecondary)
            }
        },
    )
}
