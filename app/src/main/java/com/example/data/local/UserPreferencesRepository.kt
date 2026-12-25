package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.concurrency.AppDispatchers
import com.example.core.network.UrlSecurity
import com.example.domain.model.AppSettings
import com.example.domain.model.AudioTrackType
import com.example.domain.model.UserAgentProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "kori_settings")
private val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(name = "kori_profile_store")

private val profileStoreMigrationMutex = Mutex()
@Volatile
private var profileStoreMigrated = false

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val PREFERRED_AUDIO = stringPreferencesKey("preferred_audio")
        val PREFERRED_SERVER = stringPreferencesKey("preferred_server")
        val SEEK_SECONDS = intPreferencesKey("seek_seconds")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val BASE_URL = stringPreferencesKey("base_url")
        val USER_AGENT_PROFILE = stringPreferencesKey("user_agent_profile")
        val COMPACT_GRID = booleanPreferencesKey("compact_grid")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val LAST_SYNCED_UID = stringPreferencesKey("last_synced_uid")
        val LAST_ACTIVE_SCOPE = stringPreferencesKey("last_active_scope")
        val PENDING_CLOUD_SYNC_UIDS = stringPreferencesKey("pending_cloud_sync_uids")
        val PENDING_ACCOUNT_DELETION_UIDS = stringPreferencesKey("pending_account_deletion_uids")
        val SETTINGS_UPDATED_AT_MS = longPreferencesKey("settings_updated_at_ms")
        val AUTH_SKIPPED = booleanPreferencesKey("auth_skipped")
        val SUPPRESS_AUTO_SIGN_IN = booleanPreferencesKey("suppress_auto_sign_in")
        val PROFILE_BANNER_AUDIO_MUTED = booleanPreferencesKey("profile_banner_audio_muted")
        val LEGACY_LOCAL_PROFILE_JSON = stringPreferencesKey("local_profile_json")
        val LEGACY_LOCAL_PRESETS_JSON = stringPreferencesKey("local_presets_json")
        val LEGACY_LOCAL_WALLET_JSON = stringPreferencesKey("local_wallet_json")
        val SAVED_GENRES_MAP_JSON = stringPreferencesKey("saved_genres_map_json")

        fun profileKey(scopeKey: String) = stringPreferencesKey("local_profile_json_$scopeKey")
        fun presetsKey(scopeKey: String) = stringPreferencesKey("local_presets_json_$scopeKey")
        fun walletKey(scopeKey: String) = stringPreferencesKey("local_wallet_json_$scopeKey")
        fun pointClaimsKey(scopeKey: String) = stringPreferencesKey("point_claims_json_$scopeKey")
        fun giftBannerAckKey(scopeKey: String) = stringPreferencesKey("gift_banner_ack_json_$scopeKey")
        fun seenNotificationIdsKey(scopeKey: String) = stringPreferencesKey("seen_notif_ids_$scopeKey")
        val ECONOMY_SHOW_BALANCE_PUBLICLY = booleanPreferencesKey("economy_show_balance_publicly")
        val ECONOMY_NOTIFY_GIFT_RECEIVED = booleanPreferencesKey("economy_notify_gift_received")
        val ECONOMY_NOTIFY_AUCTION_OUTBID = booleanPreferencesKey("economy_notify_auction_outbid")
        val ECONOMY_NOTIFY_MISSION_COMPLETE = booleanPreferencesKey("economy_notify_mission_complete")
        val ECONOMY_REDUCE_MOTION_OVERRIDE = booleanPreferencesKey("economy_reduce_motion_override")
    }

    private fun isHeavyProfileKeyName(name: String): Boolean =
        name.startsWith("local_profile_json") ||
            name.startsWith("local_presets_json") ||
            name.startsWith("local_wallet_json") ||
            name.startsWith("point_claims_json")

    /**
     * One-time idempotent migration moving heavy profile/media/wallet JSON entries out of
     * `kori_settings` into `kori_profile_store` so lightweight preference toggles do not
     * rewrite hundreds of kilobytes of Base64 data on every edit.
     */
    private suspend fun ensureProfileStoreMigrated() {
        if (profileStoreMigrated) return
        profileStoreMigrationMutex.withLock {
            if (profileStoreMigrated) return
            val legacyPrefs = context.settingsDataStore.data.first()
            val toMove = legacyPrefs.asMap().entries.filter { (key, _) ->
                isHeavyProfileKeyName(key.name)
            }
            if (toMove.isNotEmpty()) {
                context.profileDataStore.edit { target ->
                    toMove.forEach { (key, value) ->
                        if (value is String && !target.contains(key)) {
                            @Suppress("UNCHECKED_CAST")
                            target[key as Preferences.Key<String>] = value
                        }
                    }
                }
                context.settingsDataStore.edit { source ->
                    toMove.forEach { (key, _) ->
                        source.remove(key)
                    }
                }
            }
            profileStoreMigrated = true
        }
    }

    fun scopeKeyFor(userIdOrGuest: String?): String {
        val clean = userIdOrGuest?.trim().orEmpty()
        return if (clean.isEmpty() || clean == "guest") "guest" else "uid_$clean"
    }

    val authSkippedFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.AUTH_SKIPPED] ?: false
    }

    suspend fun setAuthSkipped(skipped: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTH_SKIPPED] = skipped
        }
    }

    val suppressAutoSignInFlow: Flow<Boolean> =
        context.settingsDataStore.data.map { prefs ->
            prefs[Keys.SUPPRESS_AUTO_SIGN_IN] ?: false
        }

    suspend fun setSuppressAutoSignIn(suppress: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SUPPRESS_AUTO_SIGN_IN] = suppress
        }
    }

    val profileBannerAudioMutedFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.PROFILE_BANNER_AUDIO_MUTED] ?: false
    }

    val economyUserSettingsFlow: Flow<com.example.domain.model.economy.EconomyUserSettings> =
        context.settingsDataStore.data.map { prefs ->
            com.example.domain.model.economy.EconomyUserSettings(
                showBalancePublicly = prefs[Keys.ECONOMY_SHOW_BALANCE_PUBLICLY] ?: true,
                notifyGiftReceived = prefs[Keys.ECONOMY_NOTIFY_GIFT_RECEIVED] ?: true,
                notifyAuctionOutbid = prefs[Keys.ECONOMY_NOTIFY_AUCTION_OUTBID] ?: true,
                notifyMissionComplete = prefs[Keys.ECONOMY_NOTIFY_MISSION_COMPLETE] ?: true,
                reduceMotionOverride = prefs[Keys.ECONOMY_REDUCE_MOTION_OVERRIDE] ?: false,
            )
        }

    suspend fun updateEconomyUserSettings(
        settings: com.example.domain.model.economy.EconomyUserSettings,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ECONOMY_SHOW_BALANCE_PUBLICLY] = settings.showBalancePublicly
            prefs[Keys.ECONOMY_NOTIFY_GIFT_RECEIVED] = settings.notifyGiftReceived
            prefs[Keys.ECONOMY_NOTIFY_AUCTION_OUTBID] = settings.notifyAuctionOutbid
            prefs[Keys.ECONOMY_NOTIFY_MISSION_COMPLETE] = settings.notifyMissionComplete
            prefs[Keys.ECONOMY_REDUCE_MOTION_OVERRIDE] = settings.reduceMotionOverride
        }
    }

    suspend fun toggleProfileBannerAudioMuted(): Boolean {
        var updated = false
        context.settingsDataStore.edit { prefs ->
            updated = !(prefs[Keys.PROFILE_BANNER_AUDIO_MUTED] ?: false)
            prefs[Keys.PROFILE_BANNER_AUDIO_MUTED] = updated
        }
        return updated
    }

    fun giftBannerAckFlowFor(userIdOrGuest: String?): Flow<com.example.domain.model.GiftBannerAck?> {
        val scope = scopeKeyFor(userIdOrGuest)
        return context.settingsDataStore.data.map { prefs ->
            val raw = prefs[Keys.giftBannerAckKey(scope)]
            if (raw.isNullOrBlank()) null else decodeGiftBannerAckJson(raw)
        }.flowOn(AppDispatchers.compute)
    }

    suspend fun saveGiftBannerAckFor(
        userIdOrGuest: String?,
        ack: com.example.domain.model.GiftBannerAck,
    ) {
        val scope = scopeKeyFor(userIdOrGuest)
        val encoded = encodeGiftBannerAckJson(ack)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.giftBannerAckKey(scope)] = encoded
        }
    }

    suspend fun getSeenNotificationIdsFor(userIdOrGuest: String?): Set<String> {
        val scope = scopeKeyFor(userIdOrGuest)
        val raw = context.settingsDataStore.data.first()[Keys.seenNotificationIdsKey(scope)].orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    suspend fun markNotificationIdSeenFor(userIdOrGuest: String?, notificationId: String) {
        val cleanId = notificationId.trim()
        if (cleanId.isEmpty()) return
        val scope = scopeKeyFor(userIdOrGuest)
        val key = Keys.seenNotificationIdsKey(scope)
        context.settingsDataStore.edit { prefs ->
            val current = prefs[key].orEmpty()
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableList()
            current.remove(cleanId)
            current.add(cleanId)
            val bounded = current.takeLast(120)
            prefs[key] = bounded.joinToString(",")
        }
    }

    suspend fun getLastActiveScope(): String? =
        context.settingsDataStore.data.first()[Keys.LAST_ACTIVE_SCOPE]?.takeIf { it.isNotBlank() }

    suspend fun setLastActiveScope(scopeKey: String?) {
        context.settingsDataStore.edit { prefs ->
            if (scopeKey.isNullOrBlank()) {
                prefs.remove(Keys.LAST_ACTIVE_SCOPE)
            } else {
                prefs[Keys.LAST_ACTIVE_SCOPE] = scopeKey
            }
        }
    }

    fun localProfileFlowFor(userIdOrGuest: String?): Flow<com.example.domain.model.PublicUserProfile> {
        val scope = scopeKeyFor(userIdOrGuest)
        return flow {
            ensureProfileStoreMigrated()
            emitAll(
                context.profileDataStore.data.map { prefs ->
                    val raw = prefs[Keys.profileKey(scope)]
                    if (raw.isNullOrBlank()) {
                        com.example.domain.model.PublicUserProfile(
                            userId = if (scope == "guest") "guest" else userIdOrGuest.orEmpty(),
                        )
                    } else {
                        decodePublicProfileJson(raw)
                    }
                },
            )
        }.flowOn(AppDispatchers.compute)
    }

    fun localStoreWalletFlowFor(userIdOrGuest: String?): Flow<com.example.domain.model.StoreWalletState> {
        val scope = scopeKeyFor(userIdOrGuest)
        return flow {
            ensureProfileStoreMigrated()
            emitAll(
                context.profileDataStore.data.map { prefs ->
                    val raw = prefs[Keys.walletKey(scope)]
                    if (raw.isNullOrBlank()) {
                        com.example.domain.model.StoreWalletState()
                    } else {
                        decodeStoreWalletJson(raw)
                    }
                },
            )
        }.flowOn(AppDispatchers.compute)
    }

    fun pointClaimsFlowFor(userIdOrGuest: String?): Flow<com.example.domain.model.PointClaimsState> {
        val scope = scopeKeyFor(userIdOrGuest)
        return flow {
            ensureProfileStoreMigrated()
            emitAll(
                context.profileDataStore.data.map { prefs ->
                    val raw = prefs[Keys.pointClaimsKey(scope)]
                    if (raw.isNullOrBlank()) {
                        com.example.domain.model.PointClaimsState()
                    } else {
                        decodePointClaimsJson(raw)
                    }
                },
            )
        }.flowOn(AppDispatchers.compute)
    }

    fun localCustomPresetsFlowFor(userIdOrGuest: String?): Flow<List<com.example.domain.model.CommunityCosmeticPreset>> {
        val scope = scopeKeyFor(userIdOrGuest)
        return flow {
            ensureProfileStoreMigrated()
            emitAll(
                context.profileDataStore.data.map { prefs ->
                    val raw = prefs[Keys.presetsKey(scope)]
                    if (raw.isNullOrBlank()) emptyList() else decodeLocalPresetsJson(raw)
                },
            )
        }.flowOn(AppDispatchers.compute)
    }

    val savedGenresMapFlow: Flow<Map<String, List<String>>> =
        context.settingsDataStore.data.map { prefs ->
            val raw = prefs[Keys.SAVED_GENRES_MAP_JSON]
            if (raw.isNullOrBlank()) emptyMap() else decodeSavedGenresMapJson(raw)
        }.flowOn(AppDispatchers.compute)

    suspend fun saveLocalProfileFor(
        userIdOrGuest: String?,
        profile: com.example.domain.model.PublicUserProfile,
    ) {
        ensureProfileStoreMigrated()
        val scope = scopeKeyFor(userIdOrGuest)
        val encoded = encodePublicProfileJson(profile)
        context.profileDataStore.edit { prefs ->
            prefs.remove(Keys.LEGACY_LOCAL_PROFILE_JSON)
            prefs[Keys.profileKey(scope)] = encoded
        }
    }

    suspend fun saveLocalStoreWalletFor(
        userIdOrGuest: String?,
        wallet: com.example.domain.model.StoreWalletState,
    ) {
        ensureProfileStoreMigrated()
        val scope = scopeKeyFor(userIdOrGuest)
        val encoded = encodeStoreWalletJson(wallet)
        context.profileDataStore.edit { prefs ->
            prefs.remove(Keys.LEGACY_LOCAL_WALLET_JSON)
            prefs[Keys.walletKey(scope)] = encoded
        }
    }

    suspend fun savePointClaimsFor(
        userIdOrGuest: String?,
        claims: com.example.domain.model.PointClaimsState,
    ) {
        ensureProfileStoreMigrated()
        val scope = scopeKeyFor(userIdOrGuest)
        val encoded = encodePointClaimsJson(claims)
        context.profileDataStore.edit { prefs ->
            prefs[Keys.pointClaimsKey(scope)] = encoded
        }
    }

    suspend fun updatePointClaimsFor(
        userIdOrGuest: String?,
        transform: (com.example.domain.model.PointClaimsState) -> com.example.domain.model.PointClaimsState,
    ): com.example.domain.model.PointClaimsState {
        ensureProfileStoreMigrated()
        val scope = scopeKeyFor(userIdOrGuest)
        var result = com.example.domain.model.PointClaimsState()
        context.profileDataStore.edit { prefs ->
            val current = prefs[Keys.pointClaimsKey(scope)]
                ?.takeIf { it.isNotBlank() }
                ?.let(::decodePointClaimsJson)
                ?: com.example.domain.model.PointClaimsState()
            val updated = transform(current)
            result = updated
            prefs[Keys.pointClaimsKey(scope)] = encodePointClaimsJson(updated)
        }
        return result
    }

    suspend fun clearUserScope(userIdOrGuest: String?) {
        ensureProfileStoreMigrated()
        val scope = scopeKeyFor(userIdOrGuest)
        context.profileDataStore.edit { prefs ->
            prefs.remove(Keys.profileKey(scope))
            prefs.remove(Keys.presetsKey(scope))
            prefs.remove(Keys.walletKey(scope))
            prefs.remove(Keys.pointClaimsKey(scope))
            prefs.remove(Keys.LEGACY_LOCAL_PROFILE_JSON)
            prefs.remove(Keys.LEGACY_LOCAL_PRESETS_JSON)
            prefs.remove(Keys.LEGACY_LOCAL_WALLET_JSON)
        }
        context.settingsDataStore.edit { prefs ->
            prefs.remove(Keys.giftBannerAckKey(scope))
        }
    }

    suspend fun wipeAllAccountLocalData(userIdOrGuest: String?) {
        ensureProfileStoreMigrated()
        val scope = scopeKeyFor(userIdOrGuest)
        context.profileDataStore.edit { prefs ->
            prefs.remove(Keys.profileKey(scope))
            prefs.remove(Keys.presetsKey(scope))
            prefs.remove(Keys.walletKey(scope))
            prefs.remove(Keys.pointClaimsKey(scope))
            prefs.remove(Keys.LEGACY_LOCAL_PROFILE_JSON)
            prefs.remove(Keys.LEGACY_LOCAL_PRESETS_JSON)
            prefs.remove(Keys.LEGACY_LOCAL_WALLET_JSON)
        }
        context.settingsDataStore.edit { prefs ->
            prefs.remove(Keys.giftBannerAckKey(scope))
            prefs.remove(Keys.seenNotificationIdsKey(scope))
            val uid = userIdOrGuest?.trim().orEmpty()
            if (uid.isNotBlank() && uid != "guest") {
                if (prefs[Keys.LAST_SYNCED_UID] == uid) prefs.remove(Keys.LAST_SYNCED_UID)
                if (prefs[Keys.LAST_ACTIVE_SCOPE] == scope) prefs.remove(Keys.LAST_ACTIVE_SCOPE)
                val pendingUids = prefs[Keys.PENDING_CLOUD_SYNC_UIDS]
                    ?.split(',')
                    ?.filter { it.isNotBlank() && it != uid }
                    .orEmpty()
                if (pendingUids.isEmpty()) {
                    prefs.remove(Keys.PENDING_CLOUD_SYNC_UIDS)
                } else {
                    prefs[Keys.PENDING_CLOUD_SYNC_UIDS] = pendingUids.distinct().joinToString(",")
                }
            }
            prefs[Keys.AUTH_SKIPPED] = false
            prefs[Keys.SUPPRESS_AUTO_SIGN_IN] = false
        }
    }

    suspend fun getGuestDraftProfileIfPresent(): com.example.domain.model.PublicUserProfile? {
        ensureProfileStoreMigrated()
        val raw = context.profileDataStore.data.first()[Keys.profileKey("guest")] ?: return null
        return decodePublicProfileJson(raw)
    }

    suspend fun consumeGuestOnboardingState(): Triple<
        com.example.domain.model.PublicUserProfile?,
        com.example.domain.model.StoreWalletState?,
        com.example.domain.model.PointClaimsState?,
        > {
        ensureProfileStoreMigrated()
        var profile: com.example.domain.model.PublicUserProfile? = null
        var wallet: com.example.domain.model.StoreWalletState? = null
        var claims: com.example.domain.model.PointClaimsState? = null
        context.profileDataStore.edit { prefs ->
            profile = prefs[Keys.profileKey("guest")]?.takeIf { it.isNotBlank() }?.let(::decodePublicProfileJson)
            wallet = prefs[Keys.walletKey("guest")]?.takeIf { it.isNotBlank() }?.let(::decodeStoreWalletJson)
            claims = prefs[Keys.pointClaimsKey("guest")]?.takeIf { it.isNotBlank() }?.let(::decodePointClaimsJson)
            prefs.remove(Keys.profileKey("guest"))
            prefs.remove(Keys.walletKey("guest"))
            prefs.remove(Keys.presetsKey("guest"))
            prefs.remove(Keys.pointClaimsKey("guest"))
            prefs.remove(Keys.LEGACY_LOCAL_PROFILE_JSON)
            prefs.remove(Keys.LEGACY_LOCAL_PRESETS_JSON)
            prefs.remove(Keys.LEGACY_LOCAL_WALLET_JSON)
        }
        return Triple(profile, wallet, claims)
    }

    suspend fun clearLegacyUnscopedUserKeys() {
        ensureProfileStoreMigrated()
        context.profileDataStore.edit { prefs ->
            prefs.remove(Keys.LEGACY_LOCAL_PROFILE_JSON)
            prefs.remove(Keys.LEGACY_LOCAL_PRESETS_JSON)
            prefs.remove(Keys.LEGACY_LOCAL_WALLET_JSON)
        }
    }

    suspend fun saveAnimeGenres(slug: String, genres: List<String>) {
        val cleanSlug = slug.trim()
        val cleanGenres = com.example.domain.model.GenreAffinityCalculator
            .normalizeGenres(genres)
            .take(8)
        if (cleanSlug.isEmpty() || cleanGenres.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val existing = prefs[Keys.SAVED_GENRES_MAP_JSON]
                ?.takeIf { it.isNotBlank() }
                ?.let(::decodeSavedGenresMapJson)
                ?.toMutableMap()
                ?: mutableMapOf()
            existing[cleanSlug] = cleanGenres
            prefs[Keys.SAVED_GENRES_MAP_JSON] = encodeSavedGenresMapJson(existing)
        }
    }

    suspend fun saveLocalPresetFor(
        userIdOrGuest: String?,
        preset: com.example.domain.model.CommunityCosmeticPreset,
    ) {
        ensureProfileStoreMigrated()
        val scope = scopeKeyFor(userIdOrGuest)
        val key = Keys.presetsKey(scope)
        context.profileDataStore.edit { prefs ->
            val encoded = prefs[key]
            val existing = if (encoded.isNullOrBlank()) emptyList() else decodeLocalPresetsJson(encoded)
            val merged = (listOf(preset) + existing.filterNot { it.cosmeticId == preset.cosmeticId }).take(24)
            prefs.remove(Keys.LEGACY_LOCAL_PRESETS_JSON)
            prefs[key] = encodeLocalPresetsJson(merged)
        }
    }

    private fun encodePublicProfileJson(p: com.example.domain.model.PublicUserProfile): String {
        val cleanBadges = p.badges
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("Otaku", ignoreCase = true) }
            .take(4)
        val cleanHandle = com.example.domain.model.HandleValidator.normalize(p.handleLower.ifBlank { p.handle })
        return org.json.JSONObject().apply {
            put("userId", p.userId)
            put("username", p.username)
            put("handle", cleanHandle)
            put("handleLower", cleanHandle)
            put("usernameLower", p.username.trim().lowercase())
            put("bio", p.bio)
            put("currentStatus", p.currentStatus)
            put("avatarType", p.avatarType.name)
            put("avatarValue", p.avatarValue)
            put("bannerType", p.bannerType.name)
            put("bannerValue", p.bannerValue)
            put("commentBannerType", p.commentBannerType.name)
            put("commentBannerValue", p.commentBannerValue)
            put("bannerAlignX", p.bannerAlignX.toDouble().coerceIn(-1.0, 1.0))
            put("bannerAlignY", p.bannerAlignY.toDouble().coerceIn(-1.0, 1.0))
            put(
                "frameScale",
                p.frameScale.toDouble().coerceIn(
                    com.example.domain.model.CosmeticPlacementBounds.MIN_FRAME_SCALE.toDouble(),
                    com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_SCALE.toDouble(),
                ),
            )
            put("showPublicLibrary", p.showPublicLibrary)
            put("visibleStatuses", org.json.JSONArray(p.visibleStatuses.map { it.name }))
            put("badges", org.json.JSONArray(cleanBadges))
            put("pinnedFavorites", encodePinnedFavoritesJson(p.pinnedFavorites))
            put("genreStats", encodeGenreStatsJson(p.genreStats))
            put("recentActivityTitle", p.recentActivityTitle)
            put("recentActivityDetail", p.recentActivityDetail)
            put("totalWatchMinutes", p.totalWatchMinutes)
            put("activeFrame", encodeFrameJson(p.activeFrame))
            put("activeEffect", encodeEffectJson(p.activeEffect))
            put("bannerGradient", encodeBannerGradientJson(p.bannerGradient))
            put("frameMediaType", p.frameMediaType.name)
            put("frameMediaValue", p.frameMediaValue)
            put("placementConfig", encodePlacementJson(p.effectiveProfilePlacement))
            put("bannerAudio", encodeBannerAudioJson(p.bannerAudio))
            put("equippedAvatarId", p.equippedAvatarId)
            put("equippedBannerId", p.equippedBannerId)
            put("equippedCommentBannerId", p.equippedCommentBannerId)
            put("equippedFrameId", p.equippedFrameId)
            put("equippedEffectId", p.equippedEffectId)
            put("adminIdentity", encodeAdminIdentityJson(p.adminIdentity))
            put("updatedAtMs", p.updatedAtMs)
        }.toString()
    }

    private fun decodePublicProfileJson(raw: String): com.example.domain.model.PublicUserProfile =
        runCatching {
            val obj = org.json.JSONObject(raw)
            val statusesArr = obj.optJSONArray("visibleStatuses")
            val statuses = buildList {
                if (statusesArr != null) {
                    for (i in 0 until statusesArr.length()) {
                        val parsed = com.example.domain.model.WatchStatus.entries
                            .firstOrNull { it.name == statusesArr.optString(i) }
                        if (parsed != null) add(parsed)
                    }
                }
            }.ifEmpty { com.example.domain.model.WatchStatus.entries }
            val badgesArr = obj.optJSONArray("badges")
            val badges = buildList {
                if (badgesArr != null) {
                    for (i in 0 until badgesArr.length()) {
                        val b = badgesArr.optString(i).trim()
                        if (b.isNotEmpty() && !b.equals("Otaku", ignoreCase = true)) add(b)
                    }
                }
            }.take(4)
            val usernameVal = obj.optString("username", "Explorador").ifBlank { "Explorador" }
            val handleVal = com.example.domain.model.HandleValidator.normalize(
                obj.optString("handleLower", "").ifBlank { obj.optString("handle", "") },
            )
            val legacyScale = obj.optDouble("frameScale", 1.0).toFloat().coerceIn(
                com.example.domain.model.CosmeticPlacementBounds.MIN_FRAME_SCALE,
                com.example.domain.model.CosmeticPlacementBounds.MAX_FRAME_SCALE,
            )
            val legacyAlignX = obj.optDouble("bannerAlignX", 0.0).toFloat().coerceIn(-1f, 1f)
            val legacyAlignY = obj.optDouble("bannerAlignY", 0.0).toFloat().coerceIn(-1f, 1f)
            val placementObj = obj.optJSONObject("placementConfig")
            val parsedPlacement = if (placementObj != null) {
                decodePlacementJson(placementObj)
            } else {
                com.example.domain.model.CosmeticPlacementConfig(
                    profileScale = legacyScale,
                    bannerAlignX = legacyAlignX,
                    bannerAlignY = legacyAlignY,
                ).clamped()
            }
            com.example.domain.model.PublicUserProfile(
                userId = obj.optString("userId", ""),
                username = usernameVal,
                handle = handleVal,
                handleLower = handleVal,
                usernameLower = obj.optString("usernameLower", usernameVal.lowercase()),
                bio = obj.optString("bio", ""),
                currentStatus = obj.optString("currentStatus", ""),
                avatarType = com.example.domain.model.MediaSourceType.fromName(obj.optString("avatarType")),
                avatarValue = obj.optString("avatarValue", com.example.domain.model.ProfileArtworkCatalog.DEFAULT_AVATAR_ID)
                    .ifBlank { com.example.domain.model.ProfileArtworkCatalog.DEFAULT_AVATAR_ID },
                bannerType = com.example.domain.model.MediaSourceType.fromName(obj.optString("bannerType")),
                bannerValue = obj.optString("bannerValue", com.example.domain.model.ProfileArtworkCatalog.DEFAULT_BANNER_ID)
                    .ifBlank { com.example.domain.model.ProfileArtworkCatalog.DEFAULT_BANNER_ID },
                commentBannerType = com.example.domain.model.MediaSourceType.fromName(obj.optString("commentBannerType")),
                commentBannerValue = obj.optString("commentBannerValue", "").trim(),
                bannerAlignX = legacyAlignX,
                bannerAlignY = legacyAlignY,
                frameScale = legacyScale,
                showPublicLibrary = obj.optBoolean("showPublicLibrary", true),
                visibleStatuses = statuses,
                badges = badges,
                pinnedFavorites = decodePinnedFavoritesJson(obj.optJSONArray("pinnedFavorites")),
                genreStats = decodeGenreStatsJson(obj.optJSONArray("genreStats")),
                recentActivityTitle = obj.optString("recentActivityTitle", ""),
                recentActivityDetail = obj.optString("recentActivityDetail", ""),
                totalWatchMinutes = obj.optInt("totalWatchMinutes", 0).coerceAtLeast(0),
                activeFrame = decodeFrameJson(obj.optJSONObject("activeFrame")),
                activeEffect = decodeEffectJson(obj.optJSONObject("activeEffect")),
                bannerGradient = decodeBannerGradientJson(obj.optJSONObject("bannerGradient")),
                frameMediaType = com.example.domain.model.MediaSourceType.fromName(obj.optString("frameMediaType")),
                frameMediaValue = obj.optString("frameMediaValue", ""),
                placementConfig = parsedPlacement,
                bannerAudio = decodeBannerAudioJson(obj.optJSONObject("bannerAudio")),
                equippedAvatarId = obj.optString("equippedAvatarId", ""),
                equippedBannerId = obj.optString("equippedBannerId", ""),
                equippedCommentBannerId = obj.optString("equippedCommentBannerId", ""),
                equippedFrameId = obj.optString("equippedFrameId", ""),
                equippedEffectId = obj.optString("equippedEffectId", ""),
                adminIdentity = decodeAdminIdentityJson(obj.optJSONObject("adminIdentity")),
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
            )
        }.getOrElse { com.example.domain.model.PublicUserProfile() }

    private fun encodeAdminIdentityJson(style: com.example.domain.model.AdminIdentityStyle): org.json.JSONObject {
        val map = style.toFirestoreMap()
        return org.json.JSONObject().apply {
            map.forEach { (key, value) -> put(key, value) }
        }
    }

    private fun decodeAdminIdentityJson(obj: org.json.JSONObject?): com.example.domain.model.AdminIdentityStyle {
        if (obj == null) return com.example.domain.model.AdminIdentityStyle()
        val map = buildMap<String, Any?> {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                put(key, if (obj.isNull(key)) null else obj.opt(key))
            }
        }
        return com.example.domain.model.AdminIdentityStyle.fromMap(map)
    }

    private fun encodePinnedFavoritesJson(list: List<com.example.domain.model.PinnedFavoriteAnime>): org.json.JSONArray {
        val arr = org.json.JSONArray()
        list.take(5).forEach { fav ->
            arr.put(
                org.json.JSONObject().apply {
                    put("slug", fav.slug)
                    put("title", fav.title)
                    put("posterUrl", fav.posterUrl)
                    put("categoryName", fav.categoryName)
                    if (fav.score != null) put("score", fav.score)
                },
            )
        }
        return arr
    }

    private fun decodePinnedFavoritesJson(arr: org.json.JSONArray?): List<com.example.domain.model.PinnedFavoriteAnime> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val slug = o.optString("slug").trim()
                val title = o.optString("title").trim()
                if (slug.isEmpty() || title.isEmpty()) continue
                val score = if (o.has("score") && !o.isNull("score")) o.optDouble("score") else null
                add(
                    com.example.domain.model.PinnedFavoriteAnime(
                        slug = slug,
                        title = title,
                        posterUrl = o.optString("posterUrl", ""),
                        categoryName = o.optString("categoryName", "TV Anime").ifBlank { "TV Anime" },
                        score = score,
                    ),
                )
            }
        }.take(5)
    }

    private fun encodeGenreStatsJson(list: List<com.example.domain.model.GenreStatEntry>): org.json.JSONArray {
        val arr = org.json.JSONArray()
        list.take(6).forEach { g ->
            arr.put(
                org.json.JSONObject().apply {
                    put("genre", g.genre)
                    put("count", g.count)
                    put("percentage", g.percentage)
                },
            )
        }
        return arr
    }

    private fun decodeGenreStatsJson(arr: org.json.JSONArray?): List<com.example.domain.model.GenreStatEntry> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val genre = o.optString("genre").trim()
                if (genre.isEmpty()) continue
                add(
                    com.example.domain.model.GenreStatEntry(
                        genre = genre,
                        count = o.optInt("count", 0).coerceAtLeast(0),
                        percentage = o.optInt("percentage", 0).coerceIn(0, 100),
                    ),
                )
            }
        }.take(6)
    }

    private fun encodeStoreWalletJson(w: com.example.domain.model.StoreWalletState): String {
        return org.json.JSONObject().apply {
            put("ownedItemIds", org.json.JSONArray(w.ownedItemIds.distinct().take(300)))
            put("spentPoints", w.spentPoints.coerceAtLeast(0))
            put("updatedAtMs", w.updatedAtMs)
        }.toString()
    }

    private fun decodeStoreWalletJson(raw: String): com.example.domain.model.StoreWalletState =
        runCatching {
            val obj = org.json.JSONObject(raw)
            val arr = obj.optJSONArray("ownedItemIds")
            val owned = buildSet {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val id = arr.optString(i).trim()
                        if (id.isNotEmpty()) add(id)
                    }
                }
            }
            com.example.domain.model.StoreWalletState(
                ownedItemIds = owned,
                spentPoints = obj.optInt("spentPoints", 0).coerceAtLeast(0),
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
            )
        }.getOrElse { com.example.domain.model.StoreWalletState() }

    private fun encodePointClaimsJson(c: com.example.domain.model.PointClaimsState): String {
        return org.json.JSONObject().apply {
            put("claimedEpisodeKeys", org.json.JSONArray(c.claimedEpisodeKeys.distinct().take(5000)))
            put("claimedCompletedSlugs", org.json.JSONArray(c.claimedCompletedSlugs.distinct().take(2000)))
            put("claimedSavedSlugs", org.json.JSONArray(c.claimedSavedSlugs.distinct().take(2000)))
            put("dailyDateKey", c.dailyDateKey)
            put("dailyEarnedPoints", c.dailyEarnedPoints.coerceAtLeast(0))
            put("lifetimeEarnedPoints", c.lifetimeEarnedPoints.coerceAtLeast(0))
            put("updatedAtMs", c.updatedAtMs)
        }.toString()
    }

    private fun decodePointClaimsJson(raw: String): com.example.domain.model.PointClaimsState =
        runCatching {
            val obj = org.json.JSONObject(raw)
            fun readSet(key: String): Set<String> {
                val arr = obj.optJSONArray(key) ?: return emptySet()
                return buildSet {
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i).trim()
                        if (v.isNotEmpty()) add(v)
                    }
                }
            }
            com.example.domain.model.PointClaimsState(
                claimedEpisodeKeys = readSet("claimedEpisodeKeys"),
                claimedCompletedSlugs = readSet("claimedCompletedSlugs"),
                claimedSavedSlugs = readSet("claimedSavedSlugs"),
                dailyDateKey = obj.optString("dailyDateKey", ""),
                dailyEarnedPoints = obj.optInt("dailyEarnedPoints", 0).coerceAtLeast(0),
                lifetimeEarnedPoints = obj.optInt("lifetimeEarnedPoints", 0).coerceAtLeast(0),
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
            )
        }.getOrElse { com.example.domain.model.PointClaimsState() }

    private fun encodeGiftBannerAckJson(ack: com.example.domain.model.GiftBannerAck): String {
        val cleanItems = ack.giftedItemIds
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(300)
            .toList()
        return org.json.JSONObject().apply {
            put("bonusPoints", ack.bonusPoints.coerceAtLeast(0))
            put("giftedItemIds", org.json.JSONArray(cleanItems))
        }.toString()
    }

    private fun decodeGiftBannerAckJson(raw: String): com.example.domain.model.GiftBannerAck? =
        runCatching {
            val obj = org.json.JSONObject(raw)
            val arr = obj.optJSONArray("giftedItemIds")
            val items = buildSet {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i).trim()
                        if (v.isNotEmpty()) add(v)
                    }
                }
            }
            com.example.domain.model.GiftBannerAck(
                bonusPoints = obj.optInt("bonusPoints", 0).coerceAtLeast(0),
                giftedItemIds = items,
            )
        }.getOrNull()

    private fun encodeSavedGenresMapJson(map: Map<String, List<String>>): String {
        val root = org.json.JSONObject()
        map.entries.take(500).forEach { (slug, genres) ->
            root.put(slug, org.json.JSONArray(genres))
        }
        return root.toString()
    }

    private fun decodeSavedGenresMapJson(raw: String): Map<String, List<String>> =
        runCatching {
            val root = org.json.JSONObject(raw)
            val keys = root.keys()
            buildMap {
                while (keys.hasNext()) {
                    val slug = keys.next()
                    val arr = root.optJSONArray(slug) ?: continue
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val g = arr.optString(i).trim()
                            if (g.isNotEmpty()) add(g)
                        }
                    }
                    val normalized = com.example.domain.model.GenreAffinityCalculator.normalizeGenres(list)
                    if (normalized.isNotEmpty()) put(slug, normalized)
                }
            }
        }.getOrElse { emptyMap() }

    private fun encodeFrameJson(f: com.example.domain.model.ModularFrameConfig): org.json.JSONObject =
        org.json.JSONObject().apply {
            val c = f.clamped()
            put("shape", c.shape.name)
            put("strokeStyle", c.strokeStyle.name)
            put("primaryColorHex", c.primaryColorHex)
            put("secondaryColorHex", c.secondaryColorHex)
            put("tertiaryColorHex", c.tertiaryColorHex)
            put("strokeWidthDp", c.strokeWidthDp.toDouble())
            put("glowRadiusDp", c.glowRadiusDp.toDouble())
            put("doubleRing", c.doubleRing)
            put("ornament", c.ornament.name)
            put("speedMultiplier", c.speedMultiplier.toDouble())
        }

    private fun decodeFrameJson(obj: org.json.JSONObject?): com.example.domain.model.ModularFrameConfig {
        if (obj == null) return com.example.domain.model.ModularFrameConfig()
        return com.example.domain.model.ModularFrameConfig(
            shape = com.example.domain.model.FrameShape.fromName(obj.optString("shape")),
            strokeStyle = com.example.domain.model.FrameStrokeStyle.fromName(obj.optString("strokeStyle")),
            primaryColorHex = obj.optString("primaryColorHex", "#33C9FF"),
            secondaryColorHex = obj.optString("secondaryColorHex", "#7B4DFF"),
            tertiaryColorHex = obj.optString("tertiaryColorHex", "#22D3EE"),
            strokeWidthDp = obj.optDouble("strokeWidthDp", 3.5).toFloat(),
            glowRadiusDp = obj.optDouble("glowRadiusDp", 12.0).toFloat(),
            doubleRing = obj.optBoolean("doubleRing", true),
            ornament = com.example.domain.model.FrameOrnament.fromName(obj.optString("ornament")),
            speedMultiplier = obj.optDouble("speedMultiplier", 1.0).toFloat(),
        ).clamped()
    }

    private fun encodeEffectJson(e: com.example.domain.model.ModularEffectConfig): org.json.JSONObject =
        org.json.JSONObject().apply {
            val c = e.clamped()
            put("effectType", c.effectType.name)
            put("accentColorHex", c.accentColorHex)
            put("secondaryColorHex", c.secondaryColorHex)
            put("speedMultiplier", c.speedMultiplier.toDouble())
            put("intensity", c.intensity.toDouble())
        }

    private fun decodeEffectJson(obj: org.json.JSONObject?): com.example.domain.model.ModularEffectConfig {
        if (obj == null) return com.example.domain.model.ModularEffectConfig()
        return com.example.domain.model.ModularEffectConfig(
            effectType = com.example.domain.model.ProfileEffectType.fromName(obj.optString("effectType")),
            accentColorHex = obj.optString("accentColorHex", "#33C9FF"),
            secondaryColorHex = obj.optString("secondaryColorHex", "#7B4DFF"),
            speedMultiplier = obj.optDouble("speedMultiplier", 1.0).toFloat(),
            intensity = obj.optDouble("intensity", 0.7).toFloat(),
        ).clamped()
    }

    private fun encodeBannerGradientJson(g: com.example.domain.model.BannerGradientConfig): org.json.JSONObject =
        org.json.JSONObject().apply {
            val c = g.clamped()
            put("enabled", c.enabled)
            put("style", c.style.name)
            put("topColorHex", c.topColorHex)
            put("midColorHex", c.midColorHex)
            put("bottomColorHex", c.bottomColorHex)
            put("accentColorHex", c.accentColorHex)
            put("coverage", c.coverage.toDouble())
            put("intensity", c.intensity.toDouble())
            put("patternScale", c.patternScale.toDouble())
            put("animated", c.animated)
            put("foregroundOverlay", c.foregroundOverlay)
        }

    private fun decodeBannerGradientJson(obj: org.json.JSONObject?): com.example.domain.model.BannerGradientConfig {
        if (obj == null) return com.example.domain.model.BannerGradientConfig()
        return com.example.domain.model.BannerGradientConfig(
            enabled = obj.optBoolean("enabled", false),
            style = com.example.domain.model.BannerGradientStyle.fromName(obj.optString("style")),
            topColorHex = obj.optString("topColorHex", "#060E1F"),
            midColorHex = obj.optString("midColorHex", "#0A1A36"),
            bottomColorHex = obj.optString("bottomColorHex", "#060B16"),
            accentColorHex = obj.optString("accentColorHex", "#38BDF8"),
            coverage = obj.optDouble("coverage", 0.56).toFloat(),
            intensity = obj.optDouble("intensity", 0.68).toFloat(),
            patternScale = obj.optDouble("patternScale", 0.92).toFloat(),
            animated = obj.optBoolean("animated", true),
            foregroundOverlay = obj.optBoolean("foregroundOverlay", false),
        ).clamped()
    }

    private fun encodePlacementJson(p: com.example.domain.model.CosmeticPlacementConfig): org.json.JSONObject =
        org.json.JSONObject().apply {
            val c = p.clamped()
            put("profileScale", c.profileScale.toDouble())
            put("profileOffsetX", c.profileOffsetX.toDouble())
            put("profileOffsetY", c.profileOffsetY.toDouble())
            put("bannerAlignX", c.bannerAlignX.toDouble())
            put("bannerAlignY", c.bannerAlignY.toDouble())
            put("bannerZoom", c.bannerZoom.toDouble())
            put("commentScale", c.commentScale.toDouble())
            put("commentOffsetX", c.commentOffsetX.toDouble())
            put("commentOffsetY", c.commentOffsetY.toDouble())
            put("commentBannerAlignX", c.commentBannerAlignX.toDouble())
            put("commentBannerAlignY", c.commentBannerAlignY.toDouble())
            put("commentBannerZoom", c.commentBannerZoom.toDouble())
        }

    private fun decodePlacementJson(obj: org.json.JSONObject?): com.example.domain.model.CosmeticPlacementConfig {
        if (obj == null) return com.example.domain.model.CosmeticPlacementConfig()
        return com.example.domain.model.CosmeticPlacementConfig(
            profileScale = obj.optDouble("profileScale", 1.0).toFloat(),
            profileOffsetX = obj.optDouble("profileOffsetX", 0.0).toFloat(),
            profileOffsetY = obj.optDouble("profileOffsetY", 0.0).toFloat(),
            bannerAlignX = obj.optDouble("bannerAlignX", 0.0).toFloat(),
            bannerAlignY = obj.optDouble("bannerAlignY", 0.0).toFloat(),
            bannerZoom = obj.optDouble("bannerZoom", 1.0).toFloat(),
            commentScale = obj.optDouble("commentScale", 1.0).toFloat(),
            commentOffsetX = obj.optDouble("commentOffsetX", 0.0).toFloat(),
            commentOffsetY = obj.optDouble("commentOffsetY", 0.0).toFloat(),
            commentBannerAlignX = obj.optDouble("commentBannerAlignX", 0.0).toFloat(),
            commentBannerAlignY = obj.optDouble("commentBannerAlignY", 0.0).toFloat(),
            commentBannerZoom = obj.optDouble("commentBannerZoom", 1.0).toFloat(),
        ).clamped()
    }

    private fun encodeBannerAudioJson(a: com.example.domain.model.BannerAudioConfig): org.json.JSONObject =
        org.json.JSONObject().apply {
            val c = a.clamped()
            put("sourceType", c.sourceType.name)
            put("audioValue", c.audioValue)
            put("title", c.title)
            put("mimeType", c.mimeType)
            put("volume", c.volume.toDouble())
            put("loop", c.loop)
        }

    private fun decodeBannerAudioJson(obj: org.json.JSONObject?): com.example.domain.model.BannerAudioConfig {
        if (obj == null) return com.example.domain.model.BannerAudioConfig()
        return com.example.domain.model.BannerAudioConfig(
            sourceType = com.example.domain.model.BannerAudioSourceType.fromName(obj.optString("sourceType")),
            audioValue = obj.optString("audioValue", ""),
            title = obj.optString("title", ""),
            mimeType = obj.optString("mimeType", "audio/mpeg").ifBlank { "audio/mpeg" },
            volume = obj.optDouble("volume", 0.72).toFloat(),
            loop = obj.optBoolean("loop", true),
        ).clamped()
    }

    private fun encodeLocalPresetsJson(list: List<com.example.domain.model.CommunityCosmeticPreset>): String {
        val arr = org.json.JSONArray()
        list.forEach { p ->
            arr.put(
                org.json.JSONObject().apply {
                    put("cosmeticId", p.cosmeticId)
                    put("authorId", p.authorId)
                    put("authorName", p.authorName)
                    put("name", p.name)
                    put("description", p.description)
                    put("kind", p.kind.name)
                    put("frameConfig", encodeFrameJson(p.frameConfig))
                    put("effectConfig", encodeEffectJson(p.effectConfig))
                    put("usageCount", p.usageCount)
                    put("updatedAtMs", p.updatedAtMs)
                },
            )
        }
        return arr.toString()
    }

    private fun decodeLocalPresetsJson(raw: String): List<com.example.domain.model.CommunityCosmeticPreset> =
        runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        com.example.domain.model.CommunityCosmeticPreset(
                            cosmeticId = o.optString("cosmeticId"),
                            authorId = o.optString("authorId"),
                            authorName = o.optString("authorName"),
                            name = o.optString("name"),
                            description = o.optString("description"),
                            kind = com.example.domain.model.CosmeticKind.fromName(o.optString("kind")),
                            frameConfig = decodeFrameJson(o.optJSONObject("frameConfig")),
                            effectConfig = decodeEffectJson(o.optJSONObject("effectConfig")),
                            usageCount = o.optInt("usageCount", 0),
                            updatedAtMs = o.optLong("updatedAtMs", 0L),
                        ),
                    )
                }
            }
        }.getOrElse { emptyList() }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themePresetId = prefs[Keys.THEME_PRESET] ?: "glassmorphism:system",
            preferredAudio = prefs[Keys.PREFERRED_AUDIO]
                ?.let { runCatching { AudioTrackType.valueOf(it) }.getOrNull() }
                ?: AudioTrackType.SUB,
            preferredServer = prefs[Keys.PREFERRED_SERVER]
                ?.takeUnless { it.equals("UPNShare", ignoreCase = true) }
                ?: "HLS",
            seekSeconds = prefs[Keys.SEEK_SECONDS] ?: 10,
            autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            baseUrl = UrlSecurity.normalizePublicBaseUrl(prefs[Keys.BASE_URL])
                ?: UrlSecurity.DEFAULT_BASE_URL,
            userAgentProfile = prefs[Keys.USER_AGENT_PROFILE]
                ?.let { runCatching { UserAgentProfile.valueOf(it) }.getOrNull() }
                ?: UserAgentProfile.CHROME_DESKTOP,
            compactGrid = prefs[Keys.COMPACT_GRID] ?: false,
            dailyGoalMinutes = (prefs[Keys.DAILY_GOAL_MINUTES] ?: 60).coerceIn(15, 360),
        )
    }

    suspend fun getLastSyncedUid(): String? =
        context.settingsDataStore.data.first()[Keys.LAST_SYNCED_UID]?.takeIf { it.isNotBlank() }

    suspend fun setLastSyncedUid(uid: String?) {
        context.settingsDataStore.edit { prefs ->
            if (uid.isNullOrBlank()) {
                prefs.remove(Keys.LAST_SYNCED_UID)
            } else {
                prefs[Keys.LAST_SYNCED_UID] = uid
            }
        }
    }

    suspend fun enqueuePendingCloudSync(uid: String) {
        if (uid.isBlank()) return
        context.settingsDataStore.edit { prefs ->
            val existing = prefs[Keys.PENDING_CLOUD_SYNC_UIDS]
                ?.split(',')
                ?.filter { it.isNotBlank() }
                ?.toMutableSet()
                ?: mutableSetOf()
            existing.add(uid)
            prefs[Keys.PENDING_CLOUD_SYNC_UIDS] = existing.joinToString(",")
        }
    }

    suspend fun getPendingCloudSyncUids(): Set<String> =
        context.settingsDataStore.data.first()[Keys.PENDING_CLOUD_SYNC_UIDS]
            ?.split(',')
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()

    suspend fun removePendingCloudSync(uid: String) {
        context.settingsDataStore.edit { prefs ->
            val remaining = prefs[Keys.PENDING_CLOUD_SYNC_UIDS]
                ?.split(',')
                ?.filter { it.isNotBlank() && it != uid }
                ?.toSet()
                .orEmpty()
            if (remaining.isEmpty()) {
                prefs.remove(Keys.PENDING_CLOUD_SYNC_UIDS)
            } else {
                prefs[Keys.PENDING_CLOUD_SYNC_UIDS] = remaining.joinToString(",")
            }
        }
    }

    suspend fun clearPendingCloudSync(uid: String?) {
        if (uid.isNullOrBlank()) return
        removePendingCloudSync(uid)
    }

    suspend fun markAccountDeletionPending(uid: String) {
        require(uid.isNotBlank())
        context.settingsDataStore.edit { prefs ->
            val pending = prefs[Keys.PENDING_ACCOUNT_DELETION_UIDS]
                ?.split(',')
                ?.filter { it.isNotBlank() }
                ?.toMutableSet()
                ?: mutableSetOf()
            pending += uid
            prefs[Keys.PENDING_ACCOUNT_DELETION_UIDS] = pending.joinToString(",")
        }
    }

    suspend fun isAccountDeletionPending(uid: String): Boolean {
        if (uid.isBlank()) return false
        return context.settingsDataStore.data.first()[Keys.PENDING_ACCOUNT_DELETION_UIDS]
            ?.split(',')
            ?.any { it == uid }
            ?: false
    }

    suspend fun clearAccountDeletionPending(uid: String) {
        if (uid.isBlank()) return
        context.settingsDataStore.edit { prefs ->
            val remaining = prefs[Keys.PENDING_ACCOUNT_DELETION_UIDS]
                ?.split(',')
                ?.filter { it.isNotBlank() && it != uid }
                ?.distinct()
                .orEmpty()
            if (remaining.isEmpty()) {
                prefs.remove(Keys.PENDING_ACCOUNT_DELETION_UIDS)
            } else {
                prefs[Keys.PENDING_ACCOUNT_DELETION_UIDS] = remaining.joinToString(",")
            }
        }
    }

    suspend fun getSettingsUpdatedAtMs(): Long =
        context.settingsDataStore.data.first()[Keys.SETTINGS_UPDATED_AT_MS] ?: 0L

    suspend fun applyRemoteSettings(remote: AppSettings, remoteUpdatedAtMs: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_PRESET] = remote.themePresetId
            prefs[Keys.PREFERRED_AUDIO] = remote.preferredAudio.name
            prefs[Keys.PREFERRED_SERVER] = remote.preferredServer
            prefs[Keys.SEEK_SECONDS] = remote.seekSeconds
            prefs[Keys.AUTO_PLAY_NEXT] = remote.autoPlayNext
            prefs[Keys.COMPACT_GRID] = remote.compactGrid
            prefs[Keys.DAILY_GOAL_MINUTES] = remote.dailyGoalMinutes.coerceIn(15, 360)
            prefs[Keys.SETTINGS_UPDATED_AT_MS] = remoteUpdatedAtMs
        }
    }

    suspend fun updateThemePreset(presetId: String) {
        context.settingsDataStore.edit {
            it[Keys.THEME_PRESET] = presetId
            it[Keys.SETTINGS_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    /**
     * Atomic read-modify-write update inside DataStore's single-writer transaction
     * so rapid consecutive style, mode, or palette taps never clobber one another.
     */
    suspend fun updateThemePresetTransform(transform: (String?) -> String): String {
        var result = ""
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.THEME_PRESET]
            result = transform(current)
            prefs[Keys.THEME_PRESET] = result
            prefs[Keys.SETTINGS_UPDATED_AT_MS] = System.currentTimeMillis()
        }
        return result
    }

    suspend fun updatePreferredAudio(audio: AudioTrackType) {
        context.settingsDataStore.edit {
            it[Keys.PREFERRED_AUDIO] = audio.name
            it[Keys.SETTINGS_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun updatePreferredServer(server: String) {
        val normalized = if (server.equals("UPNShare", ignoreCase = true)) "HLS" else server
        context.settingsDataStore.edit {
            it[Keys.PREFERRED_SERVER] = normalized
            it[Keys.SETTINGS_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun updateSeekSeconds(seconds: Int) {
        context.settingsDataStore.edit {
            it[Keys.SEEK_SECONDS] = seconds
            it[Keys.SETTINGS_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun updateAutoPlayNext(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.AUTO_PLAY_NEXT] = enabled
            it[Keys.SETTINGS_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun updateBaseUrl(url: String): Boolean {
        val normalized = if (url.isBlank()) {
            UrlSecurity.DEFAULT_BASE_URL
        } else {
            UrlSecurity.normalizePublicBaseUrl(url) ?: return false
        }
        context.settingsDataStore.edit { it[Keys.BASE_URL] = normalized }
        return true
    }

    suspend fun updateUserAgentProfile(profile: UserAgentProfile) {
        context.settingsDataStore.edit { it[Keys.USER_AGENT_PROFILE] = profile.name }
    }

    suspend fun updateCompactGrid(compact: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.COMPACT_GRID] = compact
            it[Keys.SETTINGS_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun updateDailyGoalMinutes(minutes: Int) {
        context.settingsDataStore.edit {
            it[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(15, 360)
            it[Keys.SETTINGS_UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }
}
