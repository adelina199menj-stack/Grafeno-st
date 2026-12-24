package com.example.modo_dex.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dexModeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dex_mode_preferences",
)

/**
 * Device-local DataStore repository dedicated exclusively to Modo DEX configuration.
 * Keeping it isolated from `kori_settings` prevents cloud sync from overwriting a phone's
 * vertical preference with a TV's setting (and vice versa).
 */
class DexPreferencesStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val MANUAL_POLICY = stringPreferencesKey("dex_manual_policy")
        val AUTO_DETECT_TV = booleanPreferencesKey("dex_auto_detect_tv")
        val AUTO_DETECT_DEX = booleanPreferencesKey("dex_auto_detect_dex")
        val LANDSCAPE_POLICY = stringPreferencesKey("dex_landscape_policy")
        val ORIENTATION_POLICY = stringPreferencesKey("dex_orientation_policy")
        val PROFILE_OVERRIDE = stringPreferencesKey("dex_profile_override")
        val SHOW_VIRTUAL_KEYBOARD = booleanPreferencesKey("dex_show_virtual_keyboard")
        val LEGACY_OVERRIDE_MIGRATED_V1 = booleanPreferencesKey("dex_legacy_override_migrated_v1")
        // Legacy key removed from UI; cleaned silently on migration if present.
        val LEGACY_EFFECTS_MODE = stringPreferencesKey("dex_effects_mode")
    }

    val configFlow: Flow<DexModeConfig> = appContext.dexModeDataStore.data
        .catch { err ->
            if (err is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw err
            }
        }
        .map { prefs ->
            val rawManual = prefs[Keys.MANUAL_POLICY]
                ?.let { raw -> runCatching { DexManualPolicy.valueOf(raw) }.getOrNull() }
                ?: DexManualPolicy.AUTO
            val isLegacyMigrated = prefs[Keys.LEGACY_OVERRIDE_MIGRATED_V1] ?: false
            val effectiveManual = if (!isLegacyMigrated && rawManual == DexManualPolicy.FORCE_ON) {
                DexManualPolicy.AUTO
            } else {
                rawManual
            }
            DexModeConfig(
                manualPolicy = effectiveManual,
                autoDetectTv = prefs[Keys.AUTO_DETECT_TV] ?: true,
                autoDetectDex = prefs[Keys.AUTO_DETECT_DEX] ?: true,
                landscapePolicy = prefs[Keys.LANDSCAPE_POLICY]
                    ?.let { raw -> runCatching { DexLandscapePolicy.valueOf(raw) }.getOrNull() }
                    ?: DexLandscapePolicy.ALWAYS_LANDSCAPE,
                orientationPolicy = prefs[Keys.ORIENTATION_POLICY]
                    ?.let { raw -> runCatching { DexOrientationPolicy.valueOf(raw) }.getOrNull() }
                    ?: DexOrientationPolicy.AUTO_LANDSCAPE,
                profileOverride = prefs[Keys.PROFILE_OVERRIDE]
                    ?.let { raw -> runCatching { DexProfileOverride.valueOf(raw) }.getOrNull() }
                    ?: DexProfileOverride.AUTO,
                showVirtualSearchKeyboard = prefs[Keys.SHOW_VIRTUAL_KEYBOARD] ?: true,
            )
        }

    suspend fun updateManualPolicy(policy: DexManualPolicy) {
        appContext.dexModeDataStore.edit {
            it[Keys.MANUAL_POLICY] = policy.name
            it[Keys.LEGACY_OVERRIDE_MIGRATED_V1] = true
        }
    }

    /**
     * One-time migration clearing stale FORCE_ON overrides and retired manual effectsMode key
     * so hardware-managed performance profiles apply cleanly.
     */
    suspend fun migrateLegacyManualOverrideIfNeeded() {
        appContext.dexModeDataStore.edit { prefs ->
            val migrated = prefs[Keys.LEGACY_OVERRIDE_MIGRATED_V1] ?: false
            if (!migrated) {
                if (prefs[Keys.MANUAL_POLICY] == DexManualPolicy.FORCE_ON.name) {
                    prefs[Keys.MANUAL_POLICY] = DexManualPolicy.AUTO.name
                }
                prefs[Keys.LEGACY_OVERRIDE_MIGRATED_V1] = true
            }
            if (prefs.contains(Keys.LEGACY_EFFECTS_MODE)) {
                prefs.remove(Keys.LEGACY_EFFECTS_MODE)
            }
        }
    }

    suspend fun updateAutoDetectTv(enabled: Boolean) {
        appContext.dexModeDataStore.edit { it[Keys.AUTO_DETECT_TV] = enabled }
    }

    suspend fun updateAutoDetectDex(enabled: Boolean) {
        appContext.dexModeDataStore.edit { it[Keys.AUTO_DETECT_DEX] = enabled }
    }

    suspend fun updateLandscapePolicy(policy: DexLandscapePolicy) {
        appContext.dexModeDataStore.edit { it[Keys.LANDSCAPE_POLICY] = policy.name }
    }

    suspend fun updateOrientationPolicy(policy: DexOrientationPolicy) {
        appContext.dexModeDataStore.edit { it[Keys.ORIENTATION_POLICY] = policy.name }
    }

    suspend fun updateProfileOverride(override: DexProfileOverride) {
        appContext.dexModeDataStore.edit { it[Keys.PROFILE_OVERRIDE] = override.name }
    }

    suspend fun updateShowVirtualKeyboard(show: Boolean) {
        appContext.dexModeDataStore.edit { it[Keys.SHOW_VIRTUAL_KEYBOARD] = show }
    }

    suspend fun resetDefaults() {
        appContext.dexModeDataStore.edit { it.clear() }
    }
}
