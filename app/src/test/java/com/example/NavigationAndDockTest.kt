package com.example

import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.domain.model.AnimeCategory
import com.example.ui.navigation.AdminConsoleRoute
import com.example.ui.navigation.AnimeDetailRoute
import com.example.ui.navigation.AppearanceStudioRoute
import com.example.ui.navigation.AppRoute
import com.example.ui.navigation.CollectionRoute
import com.example.ui.navigation.DockBadge
import com.example.ui.navigation.EconomyHubRoute
import com.example.ui.navigation.FloatingBottomDock
import com.example.ui.navigation.FloatingNavigationRail
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.NavigationPolicy
import com.example.ui.navigation.PlayerRoute
import com.example.ui.navigation.ProfileRoute
import com.example.ui.navigation.PublicProfileRoute
import com.example.ui.navigation.SafeEnumNavType
import com.example.ui.navigation.SafeNavGuard
import com.example.ui.navigation.SearchRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.StatsRoute
import com.example.ui.navigation.TabSelectionAction
import com.example.ui.navigation.TopLevelTab
import com.example.ui.navigation.resolveTabSelectionAction
import com.example.ui.navigation.shouldUseNavigationRail
import com.example.ui.screens.economy.EconomyTab
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.FrostedBackdropOverlay
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeSelection
import com.example.ui.theme.buildDesignTokens
import com.example.ui.theme.defaultPaletteIdFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationAndDockTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `player route validates slug, episode bounds, category, and preview url scheme`() {
        val valid = PlayerRoute(
            slug = "  frieren-s1  ",
            episodeNumber = 12,
            category = AnimeCategory.ALL,
            previewTitle = "  Sousou no Frieren  ",
            previewPosterUrl = "https://cdn.example.com/poster.jpg",
        ).validatedOrNull()

        assertNotNull(valid)
        assertEquals("frieren-s1", valid!!.slug)
        assertEquals(12, valid.episodeNumber)
        assertEquals(AnimeCategory.TV_ANIME, valid.category)
        assertEquals("Sousou no Frieren", valid.previewTitle)
        assertEquals("https://cdn.example.com/poster.jpg", valid.previewPosterUrl)

        val unsafeUrl = PlayerRoute(
            slug = "frieren-s1",
            episodeNumber = 1,
            previewPosterUrl = "javascript:alert(1)",
        ).validatedOrNull()
        assertNotNull(unsafeUrl)
        assertNull(unsafeUrl!!.previewPosterUrl)

        assertNull(PlayerRoute(slug = "../etc/passwd", episodeNumber = 1).validatedOrNull())
        assertNull(PlayerRoute(slug = "anime/sub", episodeNumber = 1).validatedOrNull())
        assertNull(PlayerRoute(slug = "", episodeNumber = 1).validatedOrNull())
        assertNull(PlayerRoute(slug = "valid-slug", episodeNumber = 0).validatedOrNull())
        assertNull(PlayerRoute(slug = "valid-slug", episodeNumber = 10_001).validatedOrNull())
    }

    @Test
    fun `public profile and anime detail routes enforce safe identifiers`() {
        assertNull(PublicProfileRoute("").validatedOrNull())
        assertNull(PublicProfileRoute("guest").validatedOrNull())
        assertNull(PublicProfileRoute("<script>").validatedOrNull())
        assertEquals("user_123.ab", PublicProfileRoute(" user_123.ab ").validatedOrNull()?.userId)

        assertNull(AnimeDetailRoute("../bad").validatedOrNull())
        assertEquals("solo-leveling", AnimeDetailRoute(" solo-leveling ").validatedOrNull()?.slug)
    }

    @Test
    fun `safe enum nav type round-trips valid values and falls back on invalid saved state`() {
        val economyType = SafeEnumNavType(EconomyTab::class.java, EconomyTab.OVERVIEW)
        val bundle = Bundle()
        economyType.put(bundle, "tab", EconomyTab.MISSIONS)
        assertEquals(EconomyTab.MISSIONS, economyType.get(bundle, "tab"))

        bundle.putString("tab", "UNKNOWN_LEGACY_TAB")
        assertEquals(EconomyTab.OVERVIEW, economyType.get(bundle, "tab"))
        assertEquals(EconomyTab.OVERVIEW, economyType.parseValue("   "))

        val categoryType = SafeEnumNavType(AnimeCategory::class.java, AnimeCategory.TV_ANIME)
        assertEquals(AnimeCategory.MOVIE, categoryType.parseValue("movie"))
        assertEquals(AnimeCategory.TV_ANIME, categoryType.parseValue("legacy_invalid"))
    }

    @Test
    fun `adaptive rail breakpoint responds strictly to window dimensions`() {
        assertFalse(shouldUseNavigationRail(maxWidth = 599.dp, maxHeight = 800.dp))
        assertTrue(shouldUseNavigationRail(maxWidth = 600.dp, maxHeight = 800.dp))
        assertTrue(shouldUseNavigationRail(maxWidth = 800.dp, maxHeight = 400.dp))
        assertTrue(shouldUseNavigationRail(maxWidth = 400.dp, maxHeight = 479.dp))
        assertFalse(shouldUseNavigationRail(maxWidth = 400.dp, maxHeight = 480.dp))
    }

    @Test
    fun `admin guard blocks guest and non-admin accounts and nav guard debounces rapid taps`() {
        assertFalse(NavigationPolicy.canOpenAdminConsole(hasAdminAccess = true, currentUserId = ""))
        assertFalse(NavigationPolicy.canOpenAdminConsole(hasAdminAccess = true, currentUserId = "guest"))
        assertFalse(NavigationPolicy.canOpenAdminConsole(hasAdminAccess = false, currentUserId = "uid_1"))
        assertTrue(NavigationPolicy.canOpenAdminConsole(hasAdminAccess = true, currentUserId = "uid_1"))

        var now = 1_000L
        val guard = SafeNavGuard(minIntervalMs = 350L, clockMs = { now })
        assertTrue(guard.allowNavigation("detail:frieren"))
        now = 1_200L
        assertFalse(guard.allowNavigation("detail:frieren"))
        assertTrue(guard.allowNavigation("detail:naruto"))
        now = 1_600L
        assertTrue(guard.allowNavigation("detail:naruto"))
    }

    @Test
    fun `dock badge count formats values and caps overflow at 9 plus`() {
        assertFalse(DockBadge.Count(0).isVisible)
        assertFalse(DockBadge.Count(-2).isVisible)
        assertTrue(DockBadge.Count(1).isVisible)
        assertEquals("3", DockBadge.Count(3).formatted)
        assertEquals("9", DockBadge.Count(9).formatted)
        assertEquals("9+", DockBadge.Count(14).formatted)
    }

    @Test
    fun `navigation policy shows dock only on 5 roots hides on Search IME and restores saved state`() {
        lateinit var navController: NavHostController
        var restoredEconomyTab: EconomyTab? = null
        var restoredPlayerRoute: PlayerRoute? = null

        composeTestRule.setContent {
            navController = rememberNavController()
            NavHost(navController = navController, startDestination = HomeRoute) {
                composable<HomeRoute> {}
                composable<SearchRoute> {}
                composable<CollectionRoute> {}
                composable<StatsRoute> {}
                composable<ProfileRoute> {}
                composable<AnimeDetailRoute> {}
                composable<SettingsRoute> {}
                composable<AppearanceStudioRoute> {}
                composable<PublicProfileRoute> {}
                composable<AdminConsoleRoute> {}
                composable<EconomyHubRoute>(typeMap = NavigationPolicy.routeTypeMap) { entry ->
                    restoredEconomyTab = entry.toRoute<EconomyHubRoute>().initialTab
                }
                composable<PlayerRoute>(typeMap = NavigationPolicy.routeTypeMap) { entry ->
                    restoredPlayerRoute = entry.toRoute<PlayerRoute>()
                }
            }
        }
        composeTestRule.waitForIdle()

        // Top-level roots
        assertEquals(TopLevelTab.HOME, NavigationPolicy.topLevelTabFor(navController.currentDestination))
        assertTrue(NavigationPolicy.shouldShowChrome(navController.currentDestination, isImeVisible = false))
        assertEquals(
            TabSelectionAction.ScrollToTop(TopLevelTab.HOME),
            resolveTabSelectionAction(TopLevelTab.HOME, navController.currentDestination),
        )

        val secondaryRoutes: List<AppRoute> = listOf(
            AnimeDetailRoute("frieren"),
            PlayerRoute("frieren", 2, AnimeCategory.MOVIE),
            SettingsRoute,
            AppearanceStudioRoute,
            EconomyHubRoute(EconomyTab.MISSIONS),
            PublicProfileRoute("user_42"),
            AdminConsoleRoute,
        )
        for (route in secondaryRoutes) {
            composeTestRule.runOnIdle { navController.navigate(route) }
            composeTestRule.waitForIdle()
            assertNull("Dock tab must be null for $route", NavigationPolicy.topLevelTabFor(navController.currentDestination))
            assertFalse("Dock must be hidden for $route", NavigationPolicy.shouldShowChrome(navController.currentDestination, isImeVisible = false))
        }

        // Reselection from subscreen sharing a parentTab returns PopToRoot
        assertEquals(
            TabSelectionAction.PopToRoot(HomeRoute),
            resolveTabSelectionAction(
                selectedTab = TopLevelTab.HOME,
                currentDestination = navController.currentDestination,
                parentTab = TopLevelTab.HOME,
            ),
        )

        // All 5 top-level roots hide dock/rail when IME keyboard is open
        composeTestRule.runOnIdle {
            navController.popBackStack(HomeRoute, inclusive = false)
        }
        composeTestRule.waitForIdle()
        for (tab in TopLevelTab.entries) {
            if (tab != TopLevelTab.HOME) {
                composeTestRule.runOnIdle {
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                composeTestRule.waitForIdle()
            }
            assertEquals(tab, NavigationPolicy.topLevelTabFor(navController.currentDestination))
            assertTrue("Dock must show on $tab without IME", NavigationPolicy.shouldShowChrome(navController.currentDestination, isImeVisible = false))
            assertFalse("Dock must hide on $tab when IME is open", NavigationPolicy.shouldShowChrome(navController.currentDestination, isImeVisible = true))
        }

        // Typed enum routes survive saveState bundle round-trip (process death simulation)
        composeTestRule.runOnIdle {
            navController.navigate(EconomyHubRoute(EconomyTab.MISSIONS))
            navController.navigate(PlayerRoute("frieren", 5, AnimeCategory.MOVIE, previewTitle = "Frieren"))
        }
        composeTestRule.waitForIdle()
        assertEquals(EconomyTab.MISSIONS, restoredEconomyTab)
        assertEquals("frieren", restoredPlayerRoute?.slug)
        assertEquals(5, restoredPlayerRoute?.episodeNumber)
        assertEquals(AnimeCategory.MOVIE, restoredPlayerRoute?.category)

        val savedState: Bundle? = composeTestRule.runOnIdle { navController.saveState() }
        assertNotNull(savedState)
    }

    @Test
    fun `floating bottom dock exposes tab semantics badges click and profile long press`() {
        var selected by mutableStateOf(TopLevelTab.HOME)
        var longPressedProfile = false
        val tokens = buildDesignTokens(
            selection = ThemeSelection(
                style = AppVisualStyle.GLASSMORPHISM,
                mode = ThemeMode.DARK,
                paletteId = defaultPaletteIdFor(AppVisualStyle.GLASSMORPHISM),
            ),
            isDark = true,
            reducedMotion = false,
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppDesign provides tokens,
                LocalDensity provides Density(density = 1f, fontScale = 1.5f),
            ) {
                FloatingBottomDock(
                    selectedTab = selected,
                    onSelectTab = { selected = it },
                    onLongPressProfile = { longPressedProfile = true },
                    badges = mapOf(TopLevelTab.COLLECTION to DockBadge.Count(12)),
                )
            }
        }

        for (tab in TopLevelTab.entries) {
            composeTestRule.onNodeWithTag(tab.tag)
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        }
        composeTestRule.onNodeWithTag("nav_home").assertIsSelected()
        composeTestRule.onNodeWithTag("nav_search").assertIsNotSelected()
        composeTestRule.onNodeWithTag("nav_collection")
            .assert(hasText("9+", substring = true))

        composeTestRule.onNodeWithTag("nav_search").performClick()
        composeTestRule.waitForIdle()
        assertEquals(TopLevelTab.SEARCH, selected)
        composeTestRule.onNodeWithTag("nav_search").assertIsSelected()

        composeTestRule.onNodeWithTag("nav_profile")
            .performSemanticsAction(SemanticsActions.OnLongClick) { it.invoke() }
        composeTestRule.waitForIdle()
        assertTrue(longPressedProfile)
    }

    @Test
    fun `dock and navigation rail compose cleanly across all 5 styles light dark and reduced motion`() {
        var styleState by mutableStateOf(AppVisualStyle.GLASSMORPHISM)
        var darkState by mutableStateOf(true)
        var reducedState by mutableStateOf(false)
        var useRail by mutableStateOf(false)

        composeTestRule.setContent {
            val tokens = buildDesignTokens(
                selection = ThemeSelection(
                    style = styleState,
                    mode = if (darkState) ThemeMode.DARK else ThemeMode.LIGHT,
                    paletteId = defaultPaletteIdFor(styleState),
                ),
                isDark = darkState,
                reducedMotion = reducedState,
            )
            CompositionLocalProvider(LocalAppDesign provides tokens) {
                if (useRail) {
                    FloatingNavigationRail(
                        selectedTab = TopLevelTab.STATS,
                        onSelectTab = {},
                        onLongPressProfile = {},
                    )
                } else {
                    FloatingBottomDock(
                        selectedTab = TopLevelTab.COLLECTION,
                        onSelectTab = {},
                        onLongPressProfile = {},
                    )
                }
            }
        }

        for (style in AppVisualStyle.entries) {
            for (dark in listOf(true, false)) {
                composeTestRule.runOnIdle {
                    styleState = style
                    darkState = dark
                    reducedState = style == AppVisualStyle.NEOBRUTALISM
                    useRail = false
                }
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("nav_collection").assertIsSelected()

                composeTestRule.runOnIdle { useRail = true }
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("nav_stats").assertIsSelected()
            }
        }
    }

    @Test
    fun `frosted backdrop overlay skips recomposition when origin offset updates via lambda`() {
        val originState = mutableStateOf(Offset(10f, 20f))
        var consumerCompositions = 0
        val tokens = buildDesignTokens(
            selection = ThemeSelection(
                style = AppVisualStyle.GLASSMORPHISM,
                mode = ThemeMode.DARK,
                paletteId = defaultPaletteIdFor(AppVisualStyle.GLASSMORPHISM),
            ),
            isDark = true,
            reducedMotion = false,
        )

        composeTestRule.setContent {
            val stableBorder = remember { Brush.linearGradient(listOf(Color.White, Color.Cyan)) }
            CompositionLocalProvider(LocalAppDesign provides tokens) {
                Box(modifier = Modifier.size(200.dp, 64.dp)) {
                    SideEffect { consumerCompositions++ }
                    FrostedBackdropOverlay(
                        backdropLayer = null,
                        rootOriginInWindow = { Offset.Zero },
                        targetOriginInWindow = { originState.value },
                        tintColor = Color.Black.copy(alpha = 0.2f),
                        borderBrush = stableBorder,
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        val baseline = consumerCompositions
        assertEquals(1, baseline)

        repeat(5) { step ->
            composeTestRule.runOnIdle {
                originState.value = Offset(10f + step * 15f, 20f + step * 24f)
            }
            composeTestRule.waitForIdle()
        }

        assertEquals(
            "Updating origin offset must stay in draw phase without recomposing consumer",
            baseline,
            consumerCompositions,
        )
    }

    @Test
    fun `pointer touch tap returns to Home from every other tab without stale closure`() {
        lateinit var navController: NavHostController
        var homeScrollSignals = 0
        val tokens = buildDesignTokens(
            selection = ThemeSelection(
                style = AppVisualStyle.GLASSMORPHISM,
                mode = ThemeMode.DARK,
                paletteId = defaultPaletteIdFor(AppVisualStyle.GLASSMORPHISM),
            ),
            isDark = true,
            reducedMotion = true,
        )

        composeTestRule.setContent {
            navController = rememberNavController()
            val currentTab = TopLevelTab.entries.firstOrNull { tab ->
                NavigationPolicy.topLevelTabFor(navController.currentDestination) == tab
            } ?: TopLevelTab.HOME
            var activeTab by remember { mutableStateOf(currentTab) }

            fun onTabSelected(tab: TopLevelTab) {
                val liveDest = navController.currentDestination
                when (val action = resolveTabSelectionAction(selectedTab = tab, currentDestination = liveDest)) {
                    is TabSelectionAction.ScrollToTop -> {
                        if (action.tab == TopLevelTab.HOME) homeScrollSignals++
                    }
                    is TabSelectionAction.PopToRoot -> {
                        navController.popBackStack(action.route, inclusive = false)
                    }
                    is TabSelectionAction.SwitchTab -> {
                        navController.navigate(action.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
                activeTab = NavigationPolicy.topLevelTabFor(navController.currentDestination) ?: activeTab
            }

            CompositionLocalProvider(LocalAppDesign provides tokens) {
                Box {
                    NavHost(navController = navController, startDestination = HomeRoute) {
                        composable<HomeRoute> {}
                        composable<SearchRoute> {}
                        composable<CollectionRoute> {}
                        composable<StatsRoute> {}
                        composable<ProfileRoute> {}
                    }
                    FloatingBottomDock(
                        selectedTab = activeTab,
                        onSelectTab = ::onTabSelected,
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Tap through every tab and back to Home using raw pointer input (dockPointerGestures)
        for (tab in listOf(TopLevelTab.SEARCH, TopLevelTab.COLLECTION, TopLevelTab.STATS, TopLevelTab.PROFILE)) {
            composeTestRule.onNodeWithTag(tab.tag).performTouchInput { click() }
            composeTestRule.waitForIdle()
            assertEquals(tab, NavigationPolicy.topLevelTabFor(navController.currentDestination))

            composeTestRule.onNodeWithTag(TopLevelTab.HOME.tag).performTouchInput { click() }
            composeTestRule.waitForIdle()
            assertEquals(
                "Tapping Home via touch from ${tab.name} must navigate back to HomeRoute",
                TopLevelTab.HOME,
                NavigationPolicy.topLevelTabFor(navController.currentDestination),
            )
        }

        // Tapping Home while already on Home triggers ScrollToTop
        assertEquals(0, homeScrollSignals)
        composeTestRule.onNodeWithTag(TopLevelTab.HOME.tag).performTouchInput { click() }
        composeTestRule.waitForIdle()
        assertEquals(1, homeScrollSignals)
    }
}
