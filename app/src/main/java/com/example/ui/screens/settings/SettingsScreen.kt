package com.example.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.firebase.CloudSyncState
import com.example.domain.model.AudioTrackType
import com.example.domain.model.UserAgentProfile
import com.example.ui.auth.GoogleGradientContinueButton
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutWithCleanup
import com.example.ui.screens.stats.StatPillCard
import com.example.ui.theme.GlassCard
import com.example.ui.theme.KoriPalette
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.LocalArcticTheme
import com.example.ui.theme.StyledAlertDialog
import com.example.ui.theme.StyledDivider
import com.example.ui.theme.StyledPill
import com.example.ui.theme.StyledSheetDragHandle
import com.example.ui.theme.StyledSwitch
import com.example.ui.theme.TintedIconBadge
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private enum class SettingsSheetType {
    LAYOUT,
    SCRAPER,
    PLAYER,
    LIBRARY,
    CACHE,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    contentBottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onOpenAppearanceStudio: (() -> Unit)? = null,
    onOpenDexModeSettings: (() -> Unit)? = null,
    dexModeSubtitle: String = "Cambiar ahora al entorno de escritorio",
    onOpenRedeemCode: (() -> Unit)? = null,
    onOpenSupportReport: (() -> Unit)? = null,
    onOpenEconomyHub: (() -> Unit)? = null,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val economySettings by viewModel.economySettings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val serverHealth by viewModel.serverHealth.collectAsStateWithLifecycle()
    val cacheSizeMb by viewModel.cacheSizeMb.collectAsStateWithLifecycle()
    val runtimeMetrics by viewModel.runtimeMetrics.collectAsStateWithLifecycle()
    val diagnostic by viewModel.diagnostic.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
    val deleteAccountError by viewModel.deleteAccountError.collectAsStateWithLifecycle()
    val preset = LocalArcticTheme.current
    val design = LocalAppDesign.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember(context) {
        if (com.example.ui.auth.isFirebaseConfigured(context)) {
            runCatching { Firebase.auth }.getOrNull()
        } else {
            null
        }
    }
    val authStateFlow = remember(auth) { auth?.authStateFlow() ?: kotlinx.coroutines.flow.flowOf(null) }
    val currentUser by authStateFlow.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    var isSigningOut by remember { mutableStateOf(false) }
    var isSigningInFromSettings by remember { mutableStateOf(false) }
    var settingsAuthError by remember { mutableStateOf<String?>(null) }
    val authCancelledMessage = stringResource(R.string.auth_error_cancelled)
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    var activeSheet by remember { mutableStateOf<SettingsSheetType?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentBottomPadding + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (onBack != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = preset.primaryAccent,
                        )
                    }
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.headlineSmall,
                        color = KoriPalette.TextPrimary,
                    )
                }
            }
        }

        // Top 3 Stat Pills (faithful to Screenshot 1)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatPillCard(
                    label = "Estilo",
                    value = preset.displayName,
                    modifier = Modifier.weight(1f),
                )
                StatPillCard(
                    label = "Mi Lista",
                    value = "${stats.savedTitlesCount} títulos",
                    modifier = Modifier.weight(1f),
                )
                StatPillCard(
                    label = "Fuente",
                    value = "${settings.preferredServer} • ${settings.preferredAudio.name}",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Active Rules / Diagnostic Info Banner (faithful to Screenshot 1)
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = design.shapes.cardCompact,
                containerColor = preset.infoBannerBg,
                borderColor = preset.primaryAccent.copy(alpha = 0.25f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = preset.primaryAccent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Scraper Nuxt SSR activo (${settings.baseUrl.removePrefix("https://")}) • ${settings.userAgentProfile.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = KoriPalette.TextPrimary,
                    )
                }
            }
        }

        // Google Account & Firestore Cloud Sync Card (or Guest Local Mode Card)
        item {
            val activeUser = currentUser
            if (activeUser == null) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guest_account_card"),
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TintedIconBadge(
                                icon = Icons.Rounded.AccountCircle,
                                tint = preset.primaryAccent,
                                contentDescription = null,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_guest_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = KoriPalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.settings_guest_subtitle),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KoriPalette.TextSecondary,
                                )
                            }
                        }

                        settingsAuthError?.let { errMsg ->
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.labelMedium,
                                color = KoriPalette.ErrorRed,
                            )
                        }

                        GoogleGradientContinueButton(
                            busy = isSigningInFromSettings,
                            label = if (isSigningInFromSettings) {
                                stringResource(R.string.auth_signing_in)
                            } else {
                                stringResource(R.string.auth_sign_in_google)
                            },
                            onClick = {
                                if (isSigningInFromSettings) return@GoogleGradientContinueButton
                                settingsAuthError = null
                                isSigningInFromSettings = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        scope.launch {
                                            viewModel.clearSkippedAuthOnSignIn()
                                            isSigningInFromSettings = false
                                        }
                                    },
                                    onAuthError = { msg ->
                                        isSigningInFromSettings = false
                                        settingsAuthError = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isSigningInFromSettings = false
                                        settingsAuthError = authCancelledMessage
                                    },
                                )
                            },
                            modifier = Modifier.testTag("connect_google_button"),
                        )
                    }
                }
            } else {
                val syncLabel = when (val st = cloudSyncState) {
                    CloudSyncState.Idle -> "Conectado"
                    CloudSyncState.Syncing -> "Sincronizando con la nube…"
                    is CloudSyncState.Synced -> "Sincronizado • ${st.syncedItemsCount} en Mi Lista"
                    is CloudSyncState.Error -> st.message
                }
                val isSyncError = cloudSyncState is CloudSyncState.Error
                val isSyncing = cloudSyncState is CloudSyncState.Syncing

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_sync_card"),
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TintedIconBadge(
                                icon = if (isSyncing) Icons.Rounded.CloudSync else Icons.Rounded.AccountCircle,
                                tint = if (isSyncError) KoriPalette.ErrorRed else preset.primaryAccent,
                                contentDescription = null,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = activeUser.displayName?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.settings_account_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = KoriPalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = activeUser.email ?: "Sesión de Google activa",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KoriPalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = syncLabel,
                                tint = if (isSyncError) KoriPalette.ErrorRed else KoriPalette.BadgeEmerald,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Text(
                            text = syncLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSyncError) KoriPalette.ErrorRed else preset.primaryAccent,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.syncCloudNow() },
                                enabled = !isSyncing && !isSigningOut,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sync_now_button"),
                                shape = design.shapes.button,
                                border = BorderStroke(design.elevation.borderWidth, design.colors.borderStrong),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    tint = preset.primaryAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.settings_sync_now),
                                    color = KoriPalette.TextPrimary,
                                    maxLines = 1,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    isSigningOut = true
                                    signOutWithCleanup(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        beforeFirebaseSignOut = { viewModel.markSignOutStarted() },
                                        afterFirebaseSignOut = { viewModel.finishSignOutCleanup() },
                                        onSignOutFailure = { error ->
                                            settingsAuthError = error.localizedMessage
                                                ?: "No se pudo cerrar la sesión."
                                            scope.launch { viewModel.markSignOutFailed() }
                                        },
                                        onSignOutComplete = {
                                            isSigningOut = false
                                        },
                                    )
                                },
                                enabled = !isSigningOut,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sign_out_button"),
                                shape = design.shapes.button,
                                border = BorderStroke(design.elevation.borderWidth, KoriPalette.ErrorRed.copy(alpha = 0.55f)),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    tint = KoriPalette.ErrorRed,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.settings_sign_out),
                                    color = KoriPalette.ErrorRed,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Grouped Settings Card (faithful to Screenshot 1)
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = design.shapes.card,
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsMenuRow(
                        icon = Icons.Rounded.Palette,
                        badgeTint = KoriPalette.BadgeCyan,
                        title = "Apariencia y estilos",
                        subtitle = "${preset.style.displayName} • ${preset.palette.displayName} • ${preset.resolvedModeLabel}",
                        tag = "settings_appearance",
                        onClick = { onOpenAppearanceStudio?.invoke() },
                    )
                    if (onOpenDexModeSettings != null) {
                        SettingsRowDivider()
                        SettingsMenuRow(
                            icon = Icons.Rounded.Tv,
                            badgeTint = KoriPalette.BadgeBlue,
                            title = "Modo DeX",
                            subtitle = dexModeSubtitle,
                            tag = "settings_dex_mode",
                            onClick = onOpenDexModeSettings,
                        )
                    }
                    SettingsRowDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.GridView,
                        badgeTint = KoriPalette.BadgePurple,
                        title = "Diseño y cuadrícula",
                        subtitle = "Inmersivo • ${if (settings.compactGrid) "Compacta (2 col.)" else "Amplia (2 col.)"} • Adaptativo",
                        tag = "settings_layout",
                        onClick = { activeSheet = SettingsSheetType.LAYOUT },
                    )
                    SettingsRowDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.Memory,
                        badgeTint = KoriPalette.BadgeAmber,
                        title = "Red y scraper animeav1",
                        subtitle = "${settings.userAgentProfile.label} • CookieJar • Reintentos",
                        tag = "settings_scraper",
                        onClick = { activeSheet = SettingsSheetType.SCRAPER },
                    )
                    SettingsRowDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.PlayCircleOutline,
                        badgeTint = KoriPalette.BadgeBlue,
                        title = "Reproductor y fuentes",
                        subtitle = "Salto ${settings.seekSeconds}s • ${settings.preferredAudio.name} • ${settings.preferredServer}",
                        tag = "settings_player",
                        onClick = { activeSheet = SettingsSheetType.PLAYER },
                    )
                    SettingsRowDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.AutoAwesome,
                        badgeTint = KoriPalette.BadgeEmerald,
                        title = "Mi Lista y datos",
                        subtitle = "${stats.watchingCount} viendo • ${stats.planToWatchCount} pendientes • ${stats.completedTitlesCount} completos",
                        tag = "settings_library",
                        onClick = { activeSheet = SettingsSheetType.LIBRARY },
                    )
                    SettingsRowDivider()
                    SettingsMenuRow(
                        icon = Icons.Rounded.Shield,
                        badgeTint = KoriPalette.BadgeTeal,
                        title = "Sistema, salud y caché",
                        subtitle = "CPU ${String.format("%.0f", runtimeMetrics.cpuUsagePercent)}% • RAM ${String.format("%.0f", runtimeMetrics.heapUsedMb)} MB • Caché ${String.format("%.1f", cacheSizeMb)} MB",
                        tag = "settings_cache",
                        onClick = { activeSheet = SettingsSheetType.CACHE },
                    )
                    if (onOpenRedeemCode != null) {
                        SettingsRowDivider()
                        SettingsMenuRow(
                            icon = Icons.Rounded.ConfirmationNumber,
                            badgeTint = KoriPalette.BadgeAmber,
                            title = "Canjear código",
                            subtitle = "Activa códigos promocionales de puntos o cosméticos",
                            tag = "settings_redeem_code",
                            onClick = onOpenRedeemCode,
                        )
                    }
                    if (onOpenSupportReport != null) {
                        SettingsRowDivider()
                        SettingsMenuRow(
                            icon = Icons.Rounded.Flag,
                            badgeTint = KoriPalette.ErrorRed,
                            title = "Soporte y reportes",
                            subtitle = "Informa fallos de la app o problemas de tu cuenta",
                            tag = "settings_support_report",
                            onClick = onOpenSupportReport,
                        )
                    }
                }
            }
        }

        // Economy & Prestige Preferences
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = design.shapes.card,
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (onOpenEconomyHub != null) {
                        SettingsMenuRow(
                            icon = Icons.Rounded.WorkspacePremium,
                            badgeTint = KoriPalette.BadgePurple,
                            title = "Economía y prestigio",
                            subtitle = "Rangos, misiones, regalos, votaciones, clubes y subastas",
                            tag = "settings_economy_hub",
                            onClick = onOpenEconomyHub,
                        )
                        SettingsRowDivider()
                    }
                    EconomySettingSwitchRow(
                        title = "Mostrar saldo en perfil público",
                        subtitle = "Otros usuarios verán tus puntos disponibles",
                        checked = economySettings.showBalancePublicly,
                        testTag = "settings_econ_show_balance",
                        onCheckedChange = { viewModel.updateEconomySettings(showBalancePublicly = it) },
                    )
                    SettingsRowDivider()
                    EconomySettingSwitchRow(
                        title = "Avisos de regalos recibidos",
                        subtitle = "Muestra avisos cuando recibas puntos o insignias",
                        checked = economySettings.notifyGiftReceived,
                        testTag = "settings_econ_notify_gift",
                        onCheckedChange = { viewModel.updateEconomySettings(notifyGiftReceived = it) },
                    )
                    SettingsRowDivider()
                    EconomySettingSwitchRow(
                        title = "Avisos de subastas",
                        subtitle = "Notifica cuando superen tu oferta activa",
                        checked = economySettings.notifyAuctionOutbid,
                        testTag = "settings_econ_notify_auction",
                        onCheckedChange = { viewModel.updateEconomySettings(notifyAuctionOutbid = it) },
                    )
                    SettingsRowDivider()
                    EconomySettingSwitchRow(
                        title = "Avisos de misiones",
                        subtitle = "Avisa cuando puedas reclamar una recompensa",
                        checked = economySettings.notifyMissionComplete,
                        testTag = "settings_econ_notify_mission",
                        onCheckedChange = { viewModel.updateEconomySettings(notifyMissionComplete = it) },
                    )
                    SettingsRowDivider()
                    EconomySettingSwitchRow(
                        title = "Reducir movimiento en economía",
                        subtitle = "Minimiza animaciones en tarjetas y contadores",
                        checked = economySettings.reduceMotionOverride,
                        testTag = "settings_econ_reduce_motion",
                        onCheckedChange = { viewModel.updateEconomySettings(reduceMotionOverride = it) },
                    )
                }
            }
        }

        // Danger Zone — Delete Account
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_delete_account_section),
                    style = MaterialTheme.typography.labelLarge,
                    color = KoriPalette.ErrorRed,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = design.shapes.card,
                    borderColor = KoriPalette.ErrorRed.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .clickable(enabled = !isDeletingAccount) {
                                    viewModel.clearDeleteAccountError()
                                    showDeleteAccountDialog = true
                                }
                                .testTag("settings_delete_account")
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TintedIconBadge(
                                icon = Icons.Rounded.DeleteForever,
                                tint = KoriPalette.ErrorRed,
                                contentDescription = stringResource(R.string.settings_delete_account_title),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_delete_account_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = KoriPalette.ErrorRed,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.settings_delete_account_subtitle),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KoriPalette.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = KoriPalette.ErrorRed.copy(alpha = 0.7f),
                            )
                        }
                        if (!showDeleteAccountDialog && deleteAccountError != null) {
                            Text(
                                text = deleteAccountError.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = KoriPalette.ErrorRed,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteAccountDialog) {
        val isSignedIn = currentUser != null
        StyledAlertDialog(
            onDismissRequest = {
                if (!isDeletingAccount) {
                    viewModel.clearDeleteAccountError()
                    showDeleteAccountDialog = false
                }
            },
            modifier = Modifier.testTag("delete_account_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    tint = KoriPalette.ErrorRed,
                    modifier = Modifier.size(28.dp),
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.settings_delete_account_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = KoriPalette.TextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(
                            if (isSignedIn) {
                                R.string.settings_delete_account_dialog_body
                            } else {
                                R.string.settings_delete_account_dialog_body_guest
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoriPalette.TextSecondary,
                    )
                    if (isSignedIn) {
                        Text(
                            text = stringResource(R.string.settings_delete_account_reauth_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = preset.primaryAccent,
                        )
                    }
                    if (isDeletingAccount) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = KoriPalette.ErrorRed,
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = stringResource(R.string.settings_delete_account_progress),
                                style = MaterialTheme.typography.labelMedium,
                                color = KoriPalette.TextPrimary,
                            )
                        }
                    }
                    deleteAccountError?.let { errMsg ->
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.labelMedium,
                            color = KoriPalette.ErrorRed,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.clearDeleteAccountError()
                        showDeleteAccountDialog = false
                    },
                    enabled = !isDeletingAccount,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("delete_account_cancel"),
                ) {
                    Text(
                        text = stringResource(R.string.settings_delete_account_cancel),
                        color = KoriPalette.TextSecondary,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAccount(
                            context = context,
                            credentialManager = credentialManager,
                            onDeleted = {
                                showDeleteAccountDialog = false
                                onBack?.invoke()
                            },
                        )
                    },
                    enabled = !isDeletingAccount,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("delete_account_confirm"),
                    shape = design.shapes.button,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KoriPalette.ErrorRed,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(
                        text = if (isDeletingAccount) {
                            stringResource(R.string.settings_delete_account_progress)
                        } else {
                            stringResource(R.string.settings_delete_account_confirm)
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }

    activeSheet?.let { sheetType ->
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            shape = design.shapes.sheet,
            containerColor = design.colors.surfaceContainerHigh,
            contentColor = KoriPalette.TextPrimary,
            dragHandle = { StyledSheetDragHandle() },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (sheetType) {
                    SettingsSheetType.LAYOUT -> {
                        Text(
                            text = "Diseño y cuadrícula",
                            style = MaterialTheme.typography.titleLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cuadrícula compacta",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = KoriPalette.TextPrimary,
                                )
                                Text(
                                    text = "Muestra más pósteres por fila en Inicio",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = KoriPalette.TextSecondary,
                                )
                            }
                            StyledSwitch(
                                checked = settings.compactGrid,
                                onCheckedChange = viewModel::setCompactGrid,
                            )
                        }
                    }

                    SettingsSheetType.SCRAPER -> {
                        Text(
                            text = "Red y scraper animeav1",
                            style = MaterialTheme.typography.titleLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        var urlDraft by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
                        OutlinedTextField(
                            value = urlDraft,
                            onValueChange = { urlDraft = it },
                            label = { Text("Dominio base") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = design.shapes.input,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = preset.primaryAccent,
                                unfocusedBorderColor = design.colors.borderStrong,
                                focusedTextColor = KoriPalette.TextPrimary,
                                unfocusedTextColor = KoriPalette.TextPrimary,
                            ),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { viewModel.setBaseUrl(urlDraft) },
                                modifier = Modifier.weight(1f),
                                shape = design.shapes.button,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = preset.primaryAccent,
                                    contentColor = preset.onPrimaryAccent,
                                ),
                            ) {
                                Text("Guardar URL")
                            }
                            OutlinedButton(
                                onClick = viewModel::testScraperConnection,
                                modifier = Modifier.weight(1f),
                                shape = design.shapes.button,
                                border = BorderStroke(design.elevation.borderWidth, design.colors.borderStrong),
                            ) {
                                if (diagnostic.isTesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = preset.primaryAccent,
                                    )
                                } else {
                                    Text("Probar conexión", color = preset.primaryAccent)
                                }
                            }
                        }
                        diagnostic.message?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = preset.primaryAccent,
                            )
                        }
                        Text(
                            text = "Perfil User-Agent",
                            style = MaterialTheme.typography.titleSmall,
                            color = KoriPalette.TextPrimary,
                        )
                        UserAgentProfile.entries.forEach { profile ->
                            SelectableSheetOption(
                                title = profile.label,
                                subtitle = profile.userAgent,
                                selected = profile == settings.userAgentProfile,
                                onClick = { viewModel.setUserAgentProfile(profile) },
                            )
                        }
                    }

                    SettingsSheetType.PLAYER -> {
                        Text(
                            text = "Reproductor y fuentes",
                            style = MaterialTheme.typography.titleLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        Text(
                            text = "Audio preferido",
                            style = MaterialTheme.typography.titleSmall,
                            color = KoriPalette.TextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioTrackType.entries.forEach { audio ->
                                val active = settings.preferredAudio == audio
                                SelectableChip(
                                    label = audio.label,
                                    selected = active,
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.setPreferredAudio(audio) },
                                )
                            }
                        }
                        Text(
                            text = "Servidor prioritario",
                            style = MaterialTheme.typography.titleSmall,
                            color = KoriPalette.TextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("HLS", "PDrain", "MP4Upload").forEach { srv ->
                                SelectableChip(
                                    label = srv,
                                    selected = settings.preferredServer == srv,
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.setPreferredServer(srv) },
                                )
                            }
                        }
                        Text(
                            text = "Salto rápido (adelantar/retroceder)",
                            style = MaterialTheme.typography.titleSmall,
                            color = KoriPalette.TextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(10, 15, 30).forEach { sec ->
                                SelectableChip(
                                    label = "${sec}s",
                                    selected = settings.seekSeconds == sec,
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.setSeekSeconds(sec) },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Reproducir siguiente episodio al terminar",
                                style = MaterialTheme.typography.bodyLarge,
                                color = KoriPalette.TextPrimary,
                            )
                            StyledSwitch(
                                checked = settings.autoPlayNext,
                                onCheckedChange = viewModel::setAutoPlayNext,
                            )
                        }
                    }

                    SettingsSheetType.LIBRARY -> {
                        Text(
                            text = "Mi Lista y datos",
                            style = MaterialTheme.typography.titleLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        OutlinedButton(
                            onClick = {
                                viewModel.clearHistory()
                                activeSheet = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = design.shapes.button,
                            border = BorderStroke(design.elevation.borderWidth, design.colors.borderStrong),
                        ) {
                            Text("Borrar historial de episodios", color = KoriPalette.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.clearLibrary()
                                activeSheet = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = design.shapes.button,
                            border = BorderStroke(design.elevation.borderWidth, KoriPalette.ErrorRed.copy(alpha = 0.6f)),
                        ) {
                            Text("Vaciar Mi Lista guardada", color = KoriPalette.ErrorRed)
                        }
                    }

                    SettingsSheetType.CACHE -> {
                        Text(
                            text = "Sistema, salud y caché",
                            style = MaterialTheme.typography.titleLarge,
                            color = KoriPalette.TextPrimary,
                        )
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("runtime_metrics_card"),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Consumo en tiempo real",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = preset.primaryAccent,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "CPU del proceso",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = KoriPalette.TextSecondary,
                                    )
                                    Text(
                                        text = "${String.format("%.1f", runtimeMetrics.cpuUsagePercent)}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = KoriPalette.TextPrimary,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "RAM Heap JVM",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = KoriPalette.TextSecondary,
                                    )
                                    Text(
                                        text = "${String.format("%.1f", runtimeMetrics.heapUsedMb)} / ${String.format("%.0f", runtimeMetrics.heapMaxMb)} MB",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = KoriPalette.TextPrimary,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Heap Nativo • Hilos activos",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = KoriPalette.TextSecondary,
                                    )
                                    Text(
                                        text = "${String.format("%.1f", runtimeMetrics.nativeHeapMb)} MB • ${runtimeMetrics.activeThreads} hilos",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = KoriPalette.TextPrimary,
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Caché en disco: ${String.format("%.2f", cacheSizeMb)} MB entre respuestas HTML y pósteres.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = KoriPalette.TextSecondary,
                        )
                        if (serverHealth.isNotEmpty()) {
                            Text(
                                text = "Salud de servidores monitorizados",
                                style = MaterialTheme.typography.titleSmall,
                                color = KoriPalette.TextPrimary,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val now = System.currentTimeMillis()
                                serverHealth.take(6).forEach { node ->
                                    val scorePct = (node.computeHealthScore(now) * 100).toInt()
                                    val inCooldown = node.cooldownUntil > now
                                    val statusLabel = when {
                                        inCooldown -> "En espera (${node.lastStatusCode})"
                                        node.avgLatencyMs > 0L -> "$scorePct% • ${node.avgLatencyMs}ms"
                                        else -> "$scorePct% • HTTP ${node.lastStatusCode}"
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${node.serverName} (${node.host})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = KoriPalette.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (inCooldown) KoriPalette.ErrorRed else preset.primaryAccent,
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = viewModel::clearServerHealth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = design.shapes.button,
                                border = BorderStroke(design.elevation.borderWidth, design.colors.borderStrong),
                            ) {
                                Text("Reiniciar salud de servidores", color = KoriPalette.TextPrimary)
                            }
                        }
                        Button(
                            onClick = {
                                viewModel.clearCache()
                                activeSheet = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = design.shapes.button,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = preset.primaryAccent,
                                contentColor = preset.onPrimaryAccent,
                            ),
                        ) {
                            Text("Limpiar caché ahora", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    badgeTint: Color,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIconBadge(
            icon = icon,
            tint = badgeTint,
            contentDescription = null,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = KoriPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = KoriPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = KoriPalette.TextMuted,
        )
    }
}

@Composable
private fun SettingsRowDivider() {
    StyledDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun SelectableSheetOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val preset = LocalArcticTheme.current
    val design = LocalAppDesign.current
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = design.shapes.cardCompact,
        containerColor = if (selected) preset.activePillBg else preset.glassSurface,
        borderColor = if (selected) preset.primaryAccent else preset.glassBorder,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = KoriPalette.TextPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = KoriPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Seleccionado",
                    tint = preset.primaryAccent,
                )
            }
        }
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    StyledPill(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun EconomySettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = KoriPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = KoriPalette.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        StyledSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
