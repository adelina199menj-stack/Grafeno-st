package com.example.ui.screens.settings

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.monitoring.RuntimeMetricsMonitor
import com.example.core.monitoring.RuntimeMetricsSnapshot
import com.example.data.local.ServerHealthEntity
import com.example.data.remote.firebase.CloudSyncState
import com.example.data.repository.AnimeRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.AudioTrackType
import com.example.domain.model.UserAgentProfile
import com.example.domain.model.WatchStats
import com.example.domain.model.economy.EconomyUserSettings
import com.example.ui.auth.reauthenticateWithGoogle
import com.example.ui.components.AppNotificationHub
import com.example.ui.components.NotificationSeverity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class ConnectionDiagnosticState(
    val isTesting: Boolean = false,
    val message: String? = null,
)

class SettingsViewModel(
    private val repository: AnimeRepository,
    private val notificationHub: AppNotificationHub? = null,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val stats: StateFlow<WatchStats> = repository.watchStatsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WatchStats())

    val serverHealth: StateFlow<List<ServerHealthEntity>> = repository.serverHealthFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val economySettings: StateFlow<EconomyUserSettings> = repository.preferences.economyUserSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EconomyUserSettings())

    private val _cacheSizeMb = MutableStateFlow(0.0)
    val cacheSizeMb: StateFlow<Double> = _cacheSizeMb.asStateFlow()

    val runtimeMetrics: StateFlow<RuntimeMetricsSnapshot> = RuntimeMetricsMonitor
        .observeMetrics(intervalMs = 2000L)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(2000),
            initialValue = RuntimeMetricsMonitor.sampleOnce(),
        )

    private val _diagnostic = MutableStateFlow(ConnectionDiagnosticState())
    val diagnostic: StateFlow<ConnectionDiagnosticState> = _diagnostic.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _deleteAccountError = MutableStateFlow<String?>(null)
    val deleteAccountError: StateFlow<String?> = _deleteAccountError.asStateFlow()

    val cloudSyncState: StateFlow<CloudSyncState> = repository.cloudSyncState
        ?: MutableStateFlow<CloudSyncState>(CloudSyncState.Idle).asStateFlow()

    private fun postNotice(
        message: String,
        severity: NotificationSeverity = NotificationSeverity.SUCCESS,
        dedupKey: String? = null,
    ) {
        viewModelScope.launch {
            notificationHub?.post(
                message = message,
                severity = severity,
                dedupKey = dedupKey,
            )
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheSizeMb.value = repository.getCacheSizeMb()
        }
    }

    fun syncCloudNow() {
        viewModelScope.launch {
            postNotice("Sincronizando con la nube…", NotificationSeverity.INFO, dedupKey = "cloud_sync")
            repository.syncCloudNow()
            when (val st = cloudSyncState.value) {
                is CloudSyncState.Error -> postNotice(st.message, NotificationSeverity.ERROR, dedupKey = "cloud_sync")
                is CloudSyncState.Synced -> postNotice(
                    "Sincronización completada (${st.syncedItemsCount} títulos).",
                    NotificationSeverity.SUCCESS,
                    dedupKey = "cloud_sync",
                )
                else -> Unit
            }
        }
    }

    suspend fun markSignOutStarted() {
        repository.preferences.setAuthSkipped(false)
        repository.preferences.setSuppressAutoSignIn(true)
    }

    suspend fun markSignOutFailed() {
        repository.preferences.setSuppressAutoSignIn(false)
    }

    suspend fun finishSignOutCleanup() {
        repository.prepareForSignOut()
        notificationHub?.clearAll()
    }

    suspend fun clearSkippedAuthOnSignIn() {
        repository.preferences.setAuthSkipped(false)
        repository.preferences.setSuppressAutoSignIn(false)
    }

    fun clearDeleteAccountError() {
        _deleteAccountError.value = null
    }

    fun deleteAccount(
        context: Context,
        credentialManager: CredentialManager,
        onDeleted: () -> Unit = {},
    ) {
        if (_isDeletingAccount.value) return
        viewModelScope.launch {
            _isDeletingAccount.value = true
            _deleteAccountError.value = null
            try {
                val activeUser = if (com.example.ui.auth.isFirebaseConfigured(context)) {
                    runCatching { Firebase.auth.currentUser }.getOrNull()
                } else {
                    null
                }
                if (activeUser != null) {
                    val uid = activeUser.uid
                    val reauthResult = reauthenticateWithGoogle(context, credentialManager, activeUser)
                    if (reauthResult.isFailure) {
                        val msg = reauthResult.exceptionOrNull()?.message
                            ?: "No se pudo verificar tu cuenta de Google. No se eliminó ningún dato."
                        _deleteAccountError.value = msg
                        postNotice(msg, NotificationSeverity.WARNING, dedupKey = "delete_account")
                        return@launch
                    }

                    val cloudResult = repository.deleteCloudAccountData(uid)
                    if (cloudResult.isFailure) {
                        val msg = cloudResult.exceptionOrNull()?.message
                            ?: "No se pudieron eliminar tus datos en la nube. Intenta de nuevo."
                        _deleteAccountError.value = msg
                        postNotice(msg, NotificationSeverity.ERROR, dedupKey = "delete_account")
                        return@launch
                    }

                    val authDeleteError = withContext(NonCancellable) {
                        var deleteFailure: Throwable? = null
                        try {
                            activeUser.delete().await()
                        } catch (e: Exception) {
                            deleteFailure = e
                        }
                        if (deleteFailure != null) {
                            Log.e("SettingsViewModel", "Failed to delete Firebase Auth user", deleteFailure)
                            return@withContext deleteFailure
                        }
                        runCatching { repository.wipeAllLocalAccountData(uid) }
                            .onFailure { Log.w("SettingsViewModel", "Local wipe warning: ${it.message}", it) }
                        runCatching { notificationHub?.clearAll() }
                        runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                            .onFailure { Log.w("SettingsViewModel", "Credential clear warning: ${it.message}", it) }
                        runCatching { Firebase.auth.signOut() }
                        null
                    }

                    if (authDeleteError != null) {
                        val msg = authDeleteError.localizedMessage
                            ?: "No se pudo eliminar la cuenta de autenticación. Intenta de nuevo."
                        _deleteAccountError.value = msg
                        postNotice(msg, NotificationSeverity.ERROR, dedupKey = "delete_account")
                        return@launch
                    }
                } else {
                    withContext(NonCancellable) {
                        runCatching { repository.wipeAllLocalAccountData("guest") }
                            .onFailure { Log.w("SettingsViewModel", "Guest local wipe warning: ${it.message}", it) }
                        runCatching { notificationHub?.clearAll() }
                        _cacheSizeMb.value = runCatching { repository.getCacheSizeMb() }.getOrDefault(0.0)
                    }
                }

                postNotice(
                    context.getString(R.string.settings_delete_account_success),
                    NotificationSeverity.INFO,
                    dedupKey = "delete_account",
                )
                onDeleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "No se pudo completar el borrado de cuenta."
                _deleteAccountError.value = msg
                postNotice(msg, NotificationSeverity.ERROR, dedupKey = "delete_account")
            } finally {
                _isDeletingAccount.value = false
            }
        }
    }

    fun setThemePreset(id: String) {
        viewModelScope.launch {
            val normalized = com.example.ui.theme.ThemeSelection.decode(id).encode()
            repository.preferences.updateThemePreset(normalized)
            repository.notifySettingsChanged()
            postNotice("Estilo visual actualizado.", NotificationSeverity.SUCCESS, dedupKey = "settings_theme")
        }
    }

    fun setVisualStyle(style: com.example.ui.theme.AppVisualStyle) {
        viewModelScope.launch {
            val nextEncoded = repository.preferences.updateThemePresetTransform { raw ->
                val current = com.example.ui.theme.ThemeSelection.decode(raw)
                val targetPalette = com.example.ui.theme.resolvePaletteFor(style, current.paletteId)
                current.copy(style = style, paletteId = targetPalette.id).encode()
            }
            val updated = com.example.ui.theme.ThemeSelection.decode(nextEncoded)
            repository.notifySettingsChanged()
            postNotice(
                "Estilo: ${updated.style.displayName} • ${updated.resolvedPalette().displayName}.",
                NotificationSeverity.SUCCESS,
                dedupKey = "settings_theme",
            )
        }
    }

    fun setThemeMode(mode: com.example.ui.theme.ThemeMode) {
        viewModelScope.launch {
            repository.preferences.updateThemePresetTransform { raw ->
                com.example.ui.theme.ThemeSelection.decode(raw).copy(mode = mode).encode()
            }
            repository.notifySettingsChanged()
            postNotice("Modo: ${mode.shortLabel}.", NotificationSeverity.SUCCESS, dedupKey = "settings_theme_mode")
        }
    }

    fun setAccentPalette(paletteId: String) {
        viewModelScope.launch {
            val nextEncoded = repository.preferences.updateThemePresetTransform { raw ->
                val current = com.example.ui.theme.ThemeSelection.decode(raw)
                val resolved = com.example.ui.theme.resolvePaletteFor(current.style, paletteId)
                current.copy(paletteId = resolved.id).encode()
            }
            val updated = com.example.ui.theme.ThemeSelection.decode(nextEncoded)
            repository.notifySettingsChanged()
            postNotice(
                "Paleta: ${updated.resolvedPalette().displayName}.",
                NotificationSeverity.SUCCESS,
                dedupKey = "settings_palette",
            )
        }
    }

    fun resetAppearanceToDefault() {
        viewModelScope.launch {
            val defaultSelection = com.example.ui.theme.ThemeSelection.DEFAULT
            repository.preferences.updateThemePreset(defaultSelection.encode())
            repository.notifySettingsChanged()
            postNotice(
                "Apariencia restablecida a ${defaultSelection.style.displayName}.",
                NotificationSeverity.INFO,
                dedupKey = "settings_theme",
            )
        }
    }

    fun setCompactGrid(compact: Boolean) {
        viewModelScope.launch {
            repository.preferences.updateCompactGrid(compact)
            repository.notifySettingsChanged()
            postNotice(
                if (compact) "Cuadrícula compacta activada." else "Cuadrícula equilibrada activada.",
                NotificationSeverity.SUCCESS,
                dedupKey = "settings_grid",
            )
        }
    }

    fun updateEconomySettings(
        showBalancePublicly: Boolean? = null,
        notifyGiftReceived: Boolean? = null,
        notifyAuctionOutbid: Boolean? = null,
        notifyMissionComplete: Boolean? = null,
        reduceMotionOverride: Boolean? = null,
    ) {
        viewModelScope.launch {
            val current = economySettings.value
            repository.preferences.updateEconomyUserSettings(
                current.copy(
                    showBalancePublicly = showBalancePublicly ?: current.showBalancePublicly,
                    notifyGiftReceived = notifyGiftReceived ?: current.notifyGiftReceived,
                    notifyAuctionOutbid = notifyAuctionOutbid ?: current.notifyAuctionOutbid,
                    notifyMissionComplete = notifyMissionComplete ?: current.notifyMissionComplete,
                    reduceMotionOverride = reduceMotionOverride ?: current.reduceMotionOverride,
                ),
            )
        }
    }

    fun setPreferredAudio(audio: AudioTrackType) {
        viewModelScope.launch {
            repository.preferences.updatePreferredAudio(audio)
            repository.notifySettingsChanged()
            postNotice("Audio preferido: ${audio.label}.", NotificationSeverity.SUCCESS, dedupKey = "settings_audio")
        }
    }

    fun setPreferredServer(server: String) {
        viewModelScope.launch {
            repository.preferences.updatePreferredServer(server)
            repository.notifySettingsChanged()
            postNotice("Servidor prioritario: $server.", NotificationSeverity.SUCCESS, dedupKey = "settings_server")
        }
    }

    fun setSeekSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.preferences.updateSeekSeconds(seconds)
            repository.notifySettingsChanged()
            postNotice("Salto rápido: ${seconds}s.", NotificationSeverity.SUCCESS, dedupKey = "settings_seek")
        }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.updateAutoPlayNext(enabled)
            repository.notifySettingsChanged()
            postNotice(
                if (enabled) "Reproducción automática activada." else "Reproducción automática desactivada.",
                NotificationSeverity.INFO,
                dedupKey = "settings_autoplay",
            )
        }
    }

    fun setUserAgentProfile(profile: UserAgentProfile) {
        viewModelScope.launch {
            repository.preferences.updateUserAgentProfile(profile)
            postNotice("Perfil User-Agent: ${profile.label}.", NotificationSeverity.SUCCESS, dedupKey = "settings_ua")
        }
    }

    fun setBaseUrl(url: String) {
        viewModelScope.launch {
            val saved = repository.preferences.updateBaseUrl(url)
            val msg = if (saved) {
                "Dominio base HTTPS guardado."
            } else {
                "URL rechazada: exige esquema https:// y host público."
            }
            _diagnostic.update { it.copy(message = msg) }
            postNotice(
                msg,
                if (saved) NotificationSeverity.SUCCESS else NotificationSeverity.ERROR,
                dedupKey = "settings_url",
            )
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearAllCache()
            _cacheSizeMb.value = repository.getCacheSizeMb()
            postNotice("Caché en disco limpiado.", NotificationSeverity.SUCCESS, dedupKey = "settings_cache")
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearWatchHistory()
            postNotice("Historial de episodios borrado.", NotificationSeverity.WARNING, dedupKey = "settings_history")
        }
    }

    fun clearLibrary() {
        viewModelScope.launch {
            repository.clearSavedLibrary()
            postNotice("Mi Lista guardada vaciada.", NotificationSeverity.WARNING, dedupKey = "settings_library")
        }
    }

    fun clearServerHealth() {
        viewModelScope.launch {
            repository.clearServerHealth()
            refreshCacheSize()
            postNotice("Salud de servidores reiniciada.", NotificationSeverity.INFO, dedupKey = "settings_health")
        }
    }

    fun testScraperConnection() {
        viewModelScope.launch {
            _diagnostic.update { ConnectionDiagnosticState(isTesting = true, message = null) }
            val result = repository.testConnection()
            val msg = result.fold(
                onSuccess = { count -> "Conexión OK: $count títulos extraídos en catálogo." },
                onFailure = { err -> err.message ?: "Error de conexión" },
            )
            _diagnostic.update {
                ConnectionDiagnosticState(isTesting = false, message = msg)
            }
            postNotice(
                msg,
                if (result.isSuccess) NotificationSeverity.SUCCESS else NotificationSeverity.ERROR,
                dedupKey = "settings_test",
            )
            refreshCacheSize()
        }
    }

    companion object {
        fun factory(
            repository: AnimeRepository,
            notificationHub: AppNotificationHub? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(repository, notificationHub) as T
                }
            }
    }
}
