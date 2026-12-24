package com.example.modo_dex.focus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester

/**
 * Coordinates explicit cross-zone focus transitions (SideRail <-> Content <-> Panels)
 * so D-pad navigation never jumps unpredictably or gets lost between Compose subtrees.
 */
@Stable
class DexFocusCoordinator(
    val memory: DexFocusMemory = DexFocusMemory(),
) {
    val railRequester = FocusRequester()
    val contentEntryRequester = FocusRequester()
    val panelEntryRequester = FocusRequester()

    fun requestRailFocus(): Boolean = runCatching {
        railRequester.requestFocus()
        true
    }.getOrDefault(false)

    fun requestContentEntryFocus(): Boolean = runCatching {
        contentEntryRequester.requestFocus()
        true
    }.getOrDefault(false)

    fun requestPanelEntryFocus(): Boolean = runCatching {
        panelEntryRequester.requestFocus()
        true
    }.getOrDefault(false)
}

val LocalDexFocusCoordinator = staticCompositionLocalOf<DexFocusCoordinator> {
    error("LocalDexFocusCoordinator must be provided inside DexShell")
}

@Composable
fun rememberDexFocusCoordinator(): DexFocusCoordinator = remember { DexFocusCoordinator() }
