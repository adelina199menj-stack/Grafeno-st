package com.example.modo_dex.ui.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.modo_dex.focus.dexFocusable
import com.example.modo_dex.performance.dexGlassSurfaceColor
import com.example.ui.theme.LocalAppDesign

enum class DexTopDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME("Inicio", Icons.Rounded.Home, Icons.Outlined.Home, "dex_rail_home"),
    SEARCH("Buscar", Icons.Rounded.Search, Icons.Outlined.Search, "dex_rail_search"),
    COLLECTION("Mi Lista", Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder, "dex_rail_collection"),
    SETTINGS("Ajustes", Icons.Rounded.Settings, Icons.Outlined.Settings, "dex_rail_settings"),
}

/**
 * Floating adaptive side rail respecting TV overscan safe margins and compact phone bounds.
 * Contains exclusively primary Modo DEX destinations (`Inicio`, `Buscar`, `Mi Lista`, `Ajustes`).
 * Mode switching is governed centrally through Settings rather than a sidebar shortcut.
 */
@Composable
fun DexSideRail(
    selectedDestination: DexTopDestination,
    onSelectDestination: (DexTopDestination) -> Unit,
    railFocusRequester: FocusRequester,
    contentEntryRequester: FocusRequester,
    onFocusInRailChanged: (Boolean) -> Unit,
    enableHover: Boolean,
    useTenFootScale: Boolean,
    railWidth: Dp = if (useTenFootScale) 94.dp else 80.dp,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    val isCompactRail = railWidth <= 72.dp

    Surface(
        modifier = modifier
            .width(railWidth)
            .fillMaxHeight()
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                    runCatching { contentEntryRequester.requestFocus() }
                    true
                } else {
                    false
                }
            },
        shape = RoundedCornerShape(if (isCompactRail) 22.dp else 26.dp),
        color = dexGlassSurfaceColor(tokens, elevated = false),
        border = BorderStroke(1.dp, tokens.colors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(
                    vertical = if (isCompactRail) 12.dp else 18.dp,
                    horizontal = if (isCompactRail) 5.dp else 8.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isCompactRail) 6.dp else 10.dp),
        ) {
            // Subtle app monogram chip
            Surface(
                shape = RoundedCornerShape(if (isCompactRail) 12.dp else 14.dp),
                color = tokens.colors.primaryAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, tokens.colors.primaryAccent.copy(alpha = 0.45f)),
                modifier = Modifier.size(if (isCompactRail) 38.dp else 44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "GS",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp,
                            fontSize = if (isCompactRail) 12.sp else 14.sp,
                        ),
                        color = tokens.colors.primaryAccent,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            DexTopDestination.entries
                .filter { it != DexTopDestination.SETTINGS }
                .forEach { destination ->
                    DexRailItem(
                        destination = destination,
                        selected = destination == selectedDestination,
                        enableHover = enableHover,
                        useTenFootScale = useTenFootScale,
                        compact = isCompactRail,
                        modifier = Modifier
                            .then(
                                if (destination == selectedDestination) {
                                    Modifier.focusRequester(railFocusRequester)
                                } else {
                                    Modifier
                                },
                            )
                            .focusProperties { right = contentEntryRequester },
                        onFocusChange = onFocusInRailChanged,
                        onClick = { onSelectDestination(destination) },
                    )
                }

            Spacer(Modifier.weight(1f))

            // Ajustes is ALWAYS visible & directly reachable via D-pad
            DexRailItem(
                destination = DexTopDestination.SETTINGS,
                selected = selectedDestination == DexTopDestination.SETTINGS,
                enableHover = enableHover,
                useTenFootScale = useTenFootScale,
                compact = isCompactRail,
                modifier = Modifier
                    .then(
                        if (selectedDestination == DexTopDestination.SETTINGS) {
                            Modifier.focusRequester(railFocusRequester)
                        } else {
                            Modifier
                        },
                    )
                    .focusProperties { right = contentEntryRequester },
                onFocusChange = onFocusInRailChanged,
                onClick = { onSelectDestination(DexTopDestination.SETTINGS) },
            )
        }
    }
}

@Composable
private fun DexRailItem(
    destination: DexTopDestination,
    selected: Boolean,
    enableHover: Boolean,
    useTenFootScale: Boolean,
    compact: Boolean,
    onFocusChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalAppDesign.current
    var isFocused by remember { mutableStateOf(false) }
    val itemShape = RoundedCornerShape(if (compact) 14.dp else 18.dp)

    val bgColor = when {
        selected && isFocused -> tokens.colors.primaryAccent.copy(alpha = 0.28f)
        selected -> tokens.colors.primaryAccent.copy(alpha = 0.18f)
        isFocused -> tokens.colors.surfaceElevated.copy(alpha = 0.92f)
        else -> Color.Transparent
    }
    val contentColor = when {
        selected || isFocused -> tokens.colors.primaryAccent
        else -> tokens.colors.textSecondary
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(destination.testTag)
            .dexFocusable(
                shape = itemShape,
                onClick = onClick,
                enableHover = enableHover,
                focusedScale = if (useTenFootScale) 1.05f else 1.03f,
                unfocusedBorderColor = if (selected) {
                    tokens.colors.primaryAccent.copy(alpha = 0.42f)
                } else {
                    Color.Transparent
                },
                onFocusChange = { focused ->
                    isFocused = focused
                    onFocusChange(focused)
                },
            ),
        shape = itemShape,
        color = bgColor,
        contentColor = contentColor,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 3.dp)
                        .width(3.dp)
                        .height(if (compact) 18.dp else 22.dp)
                        .background(
                            color = tokens.colors.primaryAccent,
                            shape = RoundedCornerShape(50),
                        ),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        vertical = when {
                            useTenFootScale -> 11.dp
                            compact -> 7.dp
                            else -> 9.dp
                        },
                        horizontal = if (compact) 3.dp else 6.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 3.dp),
            ) {
                Icon(
                    imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                    contentDescription = destination.label,
                    modifier = Modifier.size(if (useTenFootScale) 24.dp else 20.dp),
                )
                Text(
                    text = destination.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = when {
                            useTenFootScale -> 11.sp
                            compact -> 9.5.sp
                            else -> 10.sp
                        },
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
