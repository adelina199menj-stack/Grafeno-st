package com.example.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.UserBanRecord
import com.example.ui.theme.ArcticBackdrop
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BannedAccountScreen(
    banRecord: UserBanRecord,
    onSignOut: () -> Unit,
) {
    val expiryLabel = androidx.compose.runtime.remember(banRecord.expiresAtMs) {
        if (banRecord.expiresAtMs > 0L) {
            val formatter = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            "Suspensión vigente hasta ${formatter.format(Date(banRecord.expiresAtMs))}"
        } else {
            "Suspensión permanente"
        }
    }

    ArcticBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("banned_account_card"),
                shape = RoundedCornerShape(24.dp),
                borderColor = KoriPalette.ErrorRed.copy(alpha = 0.55f),
                contentPadding = PaddingValues(24.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = KoriPalette.ErrorRed,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = "Cuenta suspendida",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = KoriPalette.TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = banRecord.reason.ifBlank {
                            "Tu cuenta ha sido suspendida por incumplir las normas de la plataforma."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoriPalette.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = expiryLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = KoriPalette.ErrorRed,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("banned_sign_out_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KoriPalette.ErrorRed,
                            contentColor = KoriPalette.TextPrimary,
                        ),
                    ) {
                        Text("Cerrar sesión", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
