package com.example.ui.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AppVisualStyle
import com.example.ui.theme.FrostedBackdropOverlay
import com.example.ui.theme.LocalAppDesign
import com.example.ui.theme.LocalBackdropCapture
import com.example.ui.theme.rememberHolographicSheenBrush
import com.example.ui.theme.rememberObsidianSurfaceSheenBrush

enum class TopLevelTab(
    val route: AppRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    HOME(HomeRoute, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    SEARCH(SearchRoute, R.string.nav_search, Icons.Rounded.Search, Icons.Outlined.Search, "nav_search"),
    COLLECTION(CollectionRoute, R.string.nav_collection, Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks, "nav_collection"),
    STATS(StatsRoute, R.string.nav_stats, Icons.Rounded.BarChart, Icons.Outlined.BarChart, "nav_stats"),
    PROFILE(ProfileRoute, R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile"),
}

/**
 * Window-size-driven breakpoint rule:
 * switches to the floating vertical rail on wide windows (`>= 600.dp`) or short landscape heights (`< 480.dp`).
 */
fun shouldUseNavigationRail(maxWidth: Dp, maxHeight: Dp): Boolean =
    maxWidth >= 600.dp || maxHeight < 480.dp

@Composable
fun FloatingBottomDock(
    selectedTab: TopLevelTab,
    onSelectTab: (TopLevelTab) -> Unit,
    onLongPressProfile: () -> Unit = {},
    modifier: Modifier = Modifier,
    isVisible: Boolean = true,
    badges: Map<TopLevelTab, DockBadge> = emptyMap(),
) {
    val tokens = LocalAppDesign.current
    val backdropCapture = LocalBackdropCapture.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()

    val tabs = TopLevelTab.entries
    val selectedIndex = selectedTab.ordinal
    val selectedIndexState = rememberUpdatedState(selectedIndex)
    val indicator = remember { LiquidIndicatorState(selectedIndex) }
    var pressedIndex by remember { mutableStateOf<Int?>(null) }
    val dockOriginState = remember { mutableStateOf(Offset.Unspecified) }
    val translationOffsetState = remember { mutableFloatStateOf(0f) }
    val tokensState = rememberUpdatedState(tokens)
    val hapticState = rememberUpdatedState(haptic)
    val onSelectTabState = rememberUpdatedState(onSelectTab)
    val onLongPressProfileState = rememberUpdatedState(onLongPressProfile)
    val onPressedIndexChangedState = rememberUpdatedState<(Int?) -> Unit> { pressedIndex = it }

    LaunchedEffect(selectedIndex, tokens.style, tokens.reducedMotion) {
        if (indicator.isScrubbing == 0f) {
            indicator.animateToIndex(selectedIndex, tokens)
        }
    }

    val visibilityProgress by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tokens.motion.chromeVisibilitySpec,
        label = "dock_visibility",
    )

    val dockMode = tokens.layout.dockMode
    val dockShape = tokens.shapes.dock
    val itemShape = tokens.shapes.dockItem
    val brushes = rememberDockVisualBrushes(tokens)

    val outerHorizontalPadding = when (dockMode) {
        com.example.ui.theme.DockLayoutMode.FLOATING_CAPSULE -> 12.dp
        com.example.ui.theme.DockLayoutMode.FLOATING_ISLANDS -> 10.dp
        com.example.ui.theme.DockLayoutMode.DOCKED_FLUSH,
        com.example.ui.theme.DockLayoutMode.M3_NAV_BAR,
        com.example.ui.theme.DockLayoutMode.FLAT_HAIRLINE -> 0.dp
    }
    val outerVerticalPadding = when (dockMode) {
        com.example.ui.theme.DockLayoutMode.FLOATING_CAPSULE,
        com.example.ui.theme.DockLayoutMode.FLOATING_ISLANDS -> 10.dp
        com.example.ui.theme.DockLayoutMode.DOCKED_FLUSH,
        com.example.ui.theme.DockLayoutMode.M3_NAV_BAR,
        com.example.ui.theme.DockLayoutMode.FLAT_HAIRLINE -> 0.dp
    }
    val isFullWidthFlush = dockMode == com.example.ui.theme.DockLayoutMode.DOCKED_FLUSH ||
        dockMode == com.example.ui.theme.DockLayoutMode.M3_NAV_BAR ||
        dockMode == com.example.ui.theme.DockLayoutMode.FLAT_HAIRLINE

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isFullWidthFlush) Modifier else Modifier.navigationBarsPadding())
            .padding(horizontal = outerHorizontalPadding, vertical = outerVerticalPadding)
            .graphicsLayer {
                val hiddenShift = (size.height + 28.dp.toPx()) * (1f - visibilityProgress)
                translationOffsetState.floatValue = hiddenShift
                translationY = hiddenShift
                alpha = if (tokens.reducedMotion) (if (isVisible) 1f else 0f) else visibilityProgress.coerceIn(0f, 1f)
            }
            .then(if (!isVisible) Modifier.clearAndSetSemantics {} else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (dockMode == com.example.ui.theme.DockLayoutMode.FLOATING_ISLANDS) {
            // Holographic UI: individual floating chamfered islands that elevate on selection
            Row(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .heightIn(min = tokens.layout.dockHeight)
                    .selectableGroup()
                    .dockPointerGestures(
                        tabs = tabs,
                        vertical = false,
                        indicator = indicator,
                        selectedIndexState = selectedIndexState,
                        tokensState = tokensState,
                        hapticState = hapticState,
                        onPressedIndexChangedState = onPressedIndexChangedState,
                        onSelectTabState = onSelectTabState,
                        onLongPressProfileState = onLongPressProfileState,
                        scope = scope,
                    ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                tabs.forEachIndexed { index, tab ->
                    val islandSelected = if (indicator.isScrubbing > 0f) indicator.hoveredIndex == index else tab == selectedTab
                    HolographicDockIsland(
                        tab = tab,
                        isSelected = islandSelected,
                        isPressed = pressedIndex == index,
                        badge = badges[tab],
                        tokens = tokens,
                        onSelect = { onSelectTab(tab) },
                        onLongPress = if (tab == TopLevelTab.PROFILE) onLongPressProfile else null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            val containerShape = if (isFullWidthFlush) androidx.compose.ui.graphics.RectangleShape else dockShape
            val containerBgModifier = if (isFullWidthFlush) {
                val topBorderColor = when (dockMode) {
                    com.example.ui.theme.DockLayoutMode.DOCKED_FLUSH -> tokens.colors.border
                    com.example.ui.theme.DockLayoutMode.FLAT_HAIRLINE -> tokens.colors.dividerSubtle
                    else -> tokens.colors.dividerSubtle.copy(alpha = 0.6f)
                }
                val topBorderWidth = when (dockMode) {
                    com.example.ui.theme.DockLayoutMode.DOCKED_FLUSH -> tokens.elevation.borderWidthSelected
                    com.example.ui.theme.DockLayoutMode.FLAT_HAIRLINE -> tokens.elevation.dividerThickness
                    else -> 0.5.dp
                }
                val barColor = when (dockMode) {
                    com.example.ui.theme.DockLayoutMode.M3_NAV_BAR -> tokens.colors.surfaceContainerHigh
                    com.example.ui.theme.DockLayoutMode.DOCKED_FLUSH -> tokens.colors.surface
                    else -> tokens.colors.bgTop
                }
                Modifier
                    .background(barColor)
                    .drawBehind {
                        val px = topBorderWidth.toPx()
                        drawLine(
                            color = topBorderColor,
                            start = Offset(0f, px * 0.5f),
                            end = Offset(size.width, px * 0.5f),
                            strokeWidth = px,
                        )
                    }
            } else {
                Modifier
            }
            Box(
                modifier = Modifier
                    .then(if (isFullWidthFlush) Modifier.fillMaxWidth() else Modifier.widthIn(max = 580.dp).fillMaxWidth())
                    .then(
                        if (!isFullWidthFlush) {
                            Modifier.themeDockShadow(tokens = tokens, shape = containerShape, density = density)
                        } else {
                            Modifier
                        },
                    )
                    .onGloballyPositioned { coords ->
                        if (tokens.elevation.useOpticalBlur) {
                            val pos = coords.positionInWindow()
                            if (dockOriginState.value != pos) dockOriginState.value = pos
                        }
                    }
                    .then(containerBgModifier)
                    .then(if (isFullWidthFlush) Modifier.navigationBarsPadding() else Modifier)
                    .clip(containerShape),
            ) {
                if (!isFullWidthFlush) {
                    DockSurfaceBackground(
                        tokens = tokens,
                        shape = containerShape,
                        brushes = brushes,
                        backdropCapture = backdropCapture,
                        originProvider = {
                            val base = dockOriginState.value
                            if (base == Offset.Unspecified) base else Offset(base.x, base.y + translationOffsetState.floatValue)
                        },
                    )
                }

                val trackPaddingH = when (dockMode) {
                    com.example.ui.theme.DockLayoutMode.FLOATING_CAPSULE -> 6.dp
                    com.example.ui.theme.DockLayoutMode.DOCKED_FLUSH -> 4.dp
                    com.example.ui.theme.DockLayoutMode.M3_NAV_BAR -> 4.dp
                    com.example.ui.theme.DockLayoutMode.FLAT_HAIRLINE -> 0.dp
                    com.example.ui.theme.DockLayoutMode.FLOATING_ISLANDS -> 0.dp
                }
                val trackPaddingV = when (dockMode) {
                    com.example.ui.theme.DockLayoutMode.FLOATING_CAPSULE -> 6.dp
                    com.example.ui.theme.DockLayoutMode.DOCKED_FLUSH -> 4.dp
                    com.example.ui.theme.DockLayoutMode.M3_NAV_BAR -> 6.dp
                    com.example.ui.theme.DockLayoutMode.FLAT_HAIRLINE -> 0.dp
                    com.example.ui.theme.DockLayoutMode.FLOATING_ISLANDS -> 0.dp
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = tokens.layout.dockHeight)
                        .padding(horizontal = trackPaddingH, vertical = trackPaddingV)
                        .drawBehind {
                            drawLiquidIndicator(
                                indicator = indicator,
                                tabCount = tabs.size,
                                vertical = false,
                                tokens = tokens,
                                itemShape = itemShape,
                                activeBorderBrush = brushes.activeIndicatorBorder,
                                density = density,
                                layoutDirection = layoutDirection,
                            )
                        }
                        .selectableGroup()
                        .dockPointerGestures(
                            tabs = tabs,
                            vertical = false,
                            indicator = indicator,
                            selectedIndexState = selectedIndexState,
                            tokensState = tokensState,
                            hapticState = hapticState,
                            onPressedIndexChangedState = onPressedIndexChangedState,
                            onSelectTabState = onSelectTabState,
                            onLongPressProfileState = onLongPressProfileState,
                            scope = scope,
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEachIndexed { index, tab ->
                        DockItem(
                            tab = tab,
                            isSelected = if (indicator.isScrubbing > 0f) indicator.hoveredIndex == index else tab == selectedTab,
                            isPressed = pressedIndex == index,
                            badge = badges[tab],
                            compactVertical = false,
                            tokens = tokens,
                            onSelect = { onSelectTab(tab) },
                            onLongPress = if (tab == TopLevelTab.PROFILE) onLongPressProfile else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating vertical navigation rail displayed on wide windows (`>= 600.dp`) or
 * compact landscape heights (`< 480.dp`). Shares state, themes, indicator physics,
 * drag-scrub haptics, badges, and accessibility with [FloatingBottomDock].
 */
@Composable
fun FloatingNavigationRail(
    selectedTab: TopLevelTab,
    onSelectTab: (TopLevelTab) -> Unit,
    onLongPressProfile: () -> Unit = {},
    modifier: Modifier = Modifier,
    isVisible: Boolean = true,
    badges: Map<TopLevelTab, DockBadge> = emptyMap(),
) {
    val tokens = LocalAppDesign.current
    val backdropCapture = LocalBackdropCapture.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()

    val tabs = TopLevelTab.entries
    val selectedIndex = selectedTab.ordinal
    val selectedIndexState = rememberUpdatedState(selectedIndex)
    val indicator = remember { LiquidIndicatorState(selectedIndex) }
    var pressedIndex by remember { mutableStateOf<Int?>(null) }
    val railOriginState = remember { mutableStateOf(Offset.Unspecified) }
    val translationOffsetState = remember { mutableFloatStateOf(0f) }
    val tokensState = rememberUpdatedState(tokens)
    val hapticState = rememberUpdatedState(haptic)
    val onSelectTabState = rememberUpdatedState(onSelectTab)
    val onLongPressProfileState = rememberUpdatedState(onLongPressProfile)
    val onPressedIndexChangedState = rememberUpdatedState<(Int?) -> Unit> { pressedIndex = it }

    LaunchedEffect(selectedIndex, tokens.style, tokens.reducedMotion) {
        if (indicator.isScrubbing == 0f) {
            indicator.animateToIndex(selectedIndex, tokens)
        }
    }

    val visibilityProgress by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tokens.motion.chromeVisibilitySpec,
        label = "rail_visibility",
    )

    val railShape = tokens.shapes.dock
    val itemShape = tokens.shapes.dockItem
    val brushes = rememberDockVisualBrushes(tokens)

    Box(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp)
            .fillMaxHeight()
            .graphicsLayer {
                val hiddenShift = -(size.width + 24.dp.toPx()) * (1f - visibilityProgress)
                translationOffsetState.floatValue = hiddenShift
                translationX = hiddenShift
                alpha = if (tokens.reducedMotion) (if (isVisible) 1f else 0f) else visibilityProgress.coerceIn(0f, 1f)
            }
            .then(if (!isVisible) Modifier.clearAndSetSemantics {} else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 68.dp, max = 82.dp)
                .heightIn(max = 460.dp)
                .themeDockShadow(tokens = tokens, shape = railShape, density = density)
                .onGloballyPositioned { coords ->
                    if (tokens.elevation.useOpticalBlur) {
                        val pos = coords.positionInWindow()
                        if (railOriginState.value != pos) railOriginState.value = pos
                    }
                }
                .clip(railShape),
        ) {
            DockSurfaceBackground(
                tokens = tokens,
                shape = railShape,
                brushes = brushes,
                backdropCapture = backdropCapture,
                originProvider = {
                    val base = railOriginState.value
                    if (base == Offset.Unspecified) base else Offset(base.x + translationOffsetState.floatValue, base.y)
                },
            )

            Column(
                modifier = Modifier
                    .padding(horizontal = 5.dp, vertical = 6.dp)
                    .drawBehind {
                        drawLiquidIndicator(
                            indicator = indicator,
                            tabCount = tabs.size,
                            vertical = true,
                            tokens = tokens,
                            itemShape = itemShape,
                            activeBorderBrush = brushes.activeIndicatorBorder,
                            density = density,
                            layoutDirection = layoutDirection,
                        )
                    }
                    .selectableGroup()
                    .dockPointerGestures(
                        tabs = tabs,
                        vertical = true,
                        indicator = indicator,
                        selectedIndexState = selectedIndexState,
                        tokensState = tokensState,
                        hapticState = hapticState,
                        onPressedIndexChangedState = onPressedIndexChangedState,
                        onSelectTabState = onSelectTabState,
                        onLongPressProfileState = onLongPressProfileState,
                        scope = scope,
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                tabs.forEachIndexed { index, tab ->
                    DockItem(
                        tab = tab,
                        isSelected = if (indicator.isScrubbing > 0f) indicator.hoveredIndex == index else tab == selectedTab,
                        isPressed = pressedIndex == index,
                        badge = badges[tab],
                        compactVertical = true,
                        tokens = tokens,
                        onSelect = { onSelectTab(tab) },
                        onLongPress = if (tab == TopLevelTab.PROFILE) onLongPressProfile else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.DockSurfaceBackground(
    tokens: com.example.ui.theme.AppDesignTokens,
    shape: androidx.compose.ui.graphics.Shape,
    brushes: DockVisualBrushes,
    backdropCapture: com.example.ui.theme.BackdropCaptureState?,
    originProvider: () -> Offset,
) {
    when (tokens.style) {
        AppVisualStyle.GLASSMORPHISM -> {
            val hasBlur = backdropCapture?.layer != null
            val glassTint = if (hasBlur) {
                tokens.colors.floatingGlassTint
            } else {
                tokens.colors.floatingGlassTint.copy(alpha = if (tokens.isDark) 0.92f else 0.95f)
            }
            FrostedBackdropOverlay(
                backdropLayer = backdropCapture?.layer,
                rootOriginInWindow = backdropCapture?.rootOriginProvider ?: { Offset.Unspecified },
                targetOriginInWindow = originProvider,
                tintColor = glassTint,
                borderBrush = brushes.outerBorder,
                borderWidth = 1.dp,
                shape = shape,
                extraOverlay = brushes.glassTopSheen,
            )
        }
        AppVisualStyle.HOLOGRAPHIC -> {
            val holoSheen = rememberHolographicSheenBrush(subtle = true)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(tokens.colors.floatingGlassTint, shape)
                    .background(holoSheen, shape)
                    .border(
                        width = tokens.elevation.borderWidth,
                        brush = brushes.outerBorder,
                        shape = shape,
                    ),
            )
        }
        AppVisualStyle.OBSIDIAN -> {
            val obsidianSheen = rememberObsidianSurfaceSheenBrush(elevated = true)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(tokens.colors.floatingGlassTint, shape)
                    .background(obsidianSheen, shape)
                    .border(
                        width = tokens.elevation.borderWidth,
                        brush = brushes.outerBorder,
                        shape = shape,
                    ),
            )
        }
        AppVisualStyle.NEOBRUTALISM, AppVisualStyle.MATERIAL_3 -> {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(tokens.colors.floatingGlassTint, shape)
                    .border(
                        width = tokens.elevation.borderWidth,
                        brush = brushes.outerBorder,
                        shape = shape,
                    ),
            )
        }
    }
}
