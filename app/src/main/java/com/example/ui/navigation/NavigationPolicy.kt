package com.example.ui.navigation

import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavType
import com.example.domain.model.AnimeCategory
import com.example.ui.screens.economy.EconomyTab
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * Optional badge contract rendered on [TopLevelTab] items when backed by real data.
 * Counts above 9 are formatted as "9+".
 */
@Immutable
sealed interface DockBadge {
    data object Dot : DockBadge

    data class Count(val value: Int) : DockBadge {
        val formatted: String get() = if (value > 9) "9+" else value.coerceAtLeast(0).toString()
        val isVisible: Boolean get() = value > 0
    }
}

/**
 * Safe [NavType] for `@Keep` enums that falls back cleanly to [defaultValue] instead
 * of crashing on invalid/legacy saved-state values after process restoration.
 */
class SafeEnumNavType<T : Enum<T>>(
    private val enumClass: Class<T>,
    private val defaultValue: T,
) : NavType<T>(isNullableAllowed = false) {
    private val valuesByName: Map<String, T> = enumClass.enumConstants
        ?.associateBy { it.name.uppercase() }
        .orEmpty()

    override fun put(bundle: Bundle, key: String, value: T) {
        bundle.putString(key, value.name)
    }

    override fun get(bundle: Bundle, key: String): T =
        parseOrDefault(bundle.getString(key))

    override fun parseValue(value: String): T = parseOrDefault(value)

    override fun serializeAsValue(value: T): String = value.name

    private fun parseOrDefault(raw: String?): T {
        val key = raw?.trim()?.uppercase().orEmpty()
        return valuesByName[key] ?: defaultValue
    }
}

/**
 * Single source of truth for top-level tab mapping, dock/rail visibility,
 * safe route type maps, and role gating.
 */
object NavigationPolicy {

    val routeTypeMap: Map<KType, NavType<*>> = mapOf(
        typeOf<EconomyTab>() to SafeEnumNavType(EconomyTab::class.java, EconomyTab.OVERVIEW),
        typeOf<AnimeCategory>() to SafeEnumNavType(AnimeCategory::class.java, AnimeCategory.TV_ANIME),
    )

    /**
     * Maps a [NavDestination] to its active [TopLevelTab].
     * Returns `null` on all secondary/sub-screen routes so the dock/rail stays hidden there.
     */
    fun topLevelTabFor(destination: NavDestination?): TopLevelTab? = when {
        destination == null -> null
        destination.hasRoute<HomeRoute>() -> TopLevelTab.HOME
        destination.hasRoute<SearchRoute>() -> TopLevelTab.SEARCH
        destination.hasRoute<CollectionRoute>() -> TopLevelTab.COLLECTION
        destination.hasRoute<StatsRoute>() -> TopLevelTab.STATS
        destination.hasRoute<ProfileRoute>() -> TopLevelTab.PROFILE
        else -> null
    }

    fun isTopLevelRoot(destination: NavDestination?): Boolean = topLevelTabFor(destination) != null

    /**
     * Controls whether the adaptive floating dock / vertical rail should be visible.
     * - Visible strictly on the 5 top-level destinations.
     * - Hidden on all detail, player, settings, studio, economy, public profile, and admin routes.
     * - Hidden while the IME software keyboard is visible on any top-level destination.
     */
    fun shouldShowChrome(
        destination: NavDestination?,
        isImeVisible: Boolean,
    ): Boolean {
        topLevelTabFor(destination) ?: return false
        if (isImeVisible) return false
        return true
    }

    /**
     * Client-side pre-guard for [AdminConsoleRoute].
     * Authoritative authorization is always enforced server-side in `firestore.rules`.
     */
    fun canOpenAdminConsole(
        hasAdminAccess: Boolean,
        currentUserId: String,
    ): Boolean = currentUserId.isNotBlank() && currentUserId != "guest" && hasAdminAccess
}

/**
 * Guards navigation actions against duplicate pushes caused by rapid double taps
 * or stale callbacks fired after the current destination started transitioning away.
 */
class SafeNavGuard(
    private val minIntervalMs: Long = 350L,
    private val clockMs: () -> Long = SystemClock::elapsedRealtime,
) {
    private var lastKey: String? = null
    private var lastTimestampMs: Long = 0L

    fun allowNavigation(
        key: String,
        navController: NavController? = null,
        bypassLifecycleCheck: Boolean = false,
    ): Boolean {
        if (!bypassLifecycleCheck && navController != null) {
            val currentState = navController.currentBackStackEntry?.lifecycle?.currentState
            if (currentState != null && currentState != Lifecycle.State.RESUMED) {
                return false
            }
        }
        val now = clockMs()
        if (lastKey == key && (now - lastTimestampMs) < minIntervalMs) {
            return false
        }
        lastKey = key
        lastTimestampMs = now
        return true
    }

    fun reset() {
        lastKey = null
        lastTimestampMs = 0L
    }
}

/**
 * Pure Kotlin helper for top-level tab selection vs reselection behavior.
 */
sealed interface TabSelectionAction {
    data class SwitchTab(val route: AppRoute) : TabSelectionAction
    data class PopToRoot(val route: AppRoute) : TabSelectionAction
    data class ScrollToTop(val tab: TopLevelTab) : TabSelectionAction
}

fun resolveTabSelectionAction(
    selectedTab: TopLevelTab,
    currentDestination: NavDestination?,
    parentTab: TopLevelTab? = NavigationPolicy.topLevelTabFor(currentDestination),
): TabSelectionAction {
    val activeTab = parentTab
    return when {
        activeTab == selectedTab && NavigationPolicy.isTopLevelRoot(currentDestination) ->
            TabSelectionAction.ScrollToTop(selectedTab)
        activeTab == selectedTab ->
            TabSelectionAction.PopToRoot(selectedTab.route)
        else ->
            TabSelectionAction.SwitchTab(selectedTab.route)
    }
}
