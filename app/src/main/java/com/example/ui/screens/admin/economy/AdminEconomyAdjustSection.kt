package com.example.ui.screens.admin.economy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.PublicUserProfile
import com.example.domain.model.economy.EconomyAdjustmentAction
import com.example.ui.screens.admin.adminInputColors
import com.example.ui.theme.GlassCard
import com.example.ui.theme.LocalAppDesign

@Composable
fun AdminEconomyAdjustSection(
    users: List<PublicUserProfile>,
    busy: Boolean,
    canAdjust: Boolean,
    onSubmitAdjustment: (
        targetUserId: String,
        targetLabel: String,
        action: EconomyAdjustmentAction,
        amount: Int,
        reason: String,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val design = LocalAppDesign.current
    var search by remember { mutableStateOf("") }
    var selectedUser by remember { mutableStateOf<PublicUserProfile?>(null) }
    var selectedAction by remember { mutableStateOf(EconomyAdjustmentAction.EMIT) }
    var amountText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val matchingUsers = remember(users, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) users.take(12)
        else users.filter {
            it.displayIdentity.lowercase().contains(q) ||
                it.handle.lowercase().contains(q) ||
                it.userId.lowercase().contains(q)
        }.take(12)
    }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalance,
                    contentDescription = "Ajuste manual",
                    tint = design.colors.primaryAccent,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(
                        text = "Emisión y quema manual",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = design.colors.textPrimary,
                    )
                    Text(
                        text = "Cada ajuste genera registro en libro mayor y auditoría.",
                        style = MaterialTheme.typography.labelSmall,
                        color = design.colors.textSecondary,
                    )
                }
            }

            if (!canAdjust) {
                Text(
                    text = "Tu rol no tiene permiso para emitir o quemar puntos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = design.colors.errorRed,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EconomyAdjustmentAction.entries.forEach { action ->
                        FilterChip(
                            selected = selectedAction == action,
                            onClick = { selectedAction = action },
                            label = { Text(action.label) },
                            modifier = Modifier.testTag("admin_adj_action_${action.name.lowercase()}"),
                        )
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Buscar usuario (@handle o nombre)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (matchingUsers.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(matchingUsers, key = { it.userId }) { user ->
                            val isSelected = selectedUser?.userId == user.userId
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedUser = user },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                label = { Text(user.displayIdentity.ifBlank { user.formattedHandle }) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 6) amountText = raw },
                    label = { Text("Monto de puntos") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_adj_amount_input"),
                )

                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 200) reason = it },
                    label = { Text("Razón obligatoria (mín. 4 caracteres)") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = adminInputColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_adj_reason_input"),
                )

                localError?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = design.colors.errorRed)
                }

                val isEmit = selectedAction == EconomyAdjustmentAction.EMIT
                Button(
                    onClick = {
                        val user = selectedUser
                        val amount = amountText.toIntOrNull() ?: 0
                        when {
                            user == null -> localError = "Selecciona un usuario de la lista."
                            amount <= 0 -> localError = "Ingresa un monto mayor a cero."
                            reason.trim().length < 4 -> localError = "Describe la razón (mínimo 4 caracteres)."
                            else -> {
                                localError = null
                                onSubmitAdjustment(
                                    user.userId,
                                    user.displayIdentity.ifBlank { user.formattedHandle },
                                    selectedAction,
                                    amount,
                                    reason.trim(),
                                )
                                amountText = ""
                                reason = ""
                            }
                        }
                    },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isEmit) Color(0xFF16A34A) else design.colors.errorRed,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_adj_submit_button"),
                ) {
                    Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isEmit) "Emitir puntos" else "Quemar puntos",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
