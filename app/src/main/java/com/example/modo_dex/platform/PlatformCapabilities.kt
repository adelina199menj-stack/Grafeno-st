package com.example.modo_dex.platform

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.modo_dex.core.DexProfile

/**
 * Explicit capability and spacing contract distinguishing TV (10ft),
 * DeX/Desktop, and compact landscape profiles so each environment feels native.
 */
data class PlatformCapabilities(
    val profile: DexProfile,
    val overscanHorizontal: Dp,
    val overscanVertical: Dp,
    val allowForcedLandscape: Boolean,
    val enableHoverFeedback: Boolean,
    val enableHoldToUnlock: Boolean,
    val preferDpadInitialFocus: Boolean,
    val useTenFootScale: Boolean,
    val recommendedSideRailWidth: Dp,
    val railContentGap: Dp,
    val focusScale: Float,
    val defaultVirtualKeyboard: Boolean,
) {
    companion object {
        fun forProfile(
            profile: DexProfile,
            hasHardwareKeyboard: Boolean = false,
        ): PlatformCapabilities = when (profile) {
            DexProfile.TV_10FT -> PlatformCapabilities(
                profile = profile,
                overscanHorizontal = 48.dp,
                overscanVertical = 27.dp,
                allowForcedLandscape = false,
                enableHoverFeedback = false,
                enableHoldToUnlock = false,
                preferDpadInitialFocus = true,
                useTenFootScale = true,
                recommendedSideRailWidth = 94.dp,
                railContentGap = 22.dp,
                focusScale = 1.05f,
                defaultVirtualKeyboard = true,
            )

            DexProfile.DEX_DESKTOP -> PlatformCapabilities(
                profile = profile,
                overscanHorizontal = 20.dp,
                overscanVertical = 14.dp,
                allowForcedLandscape = false,
                enableHoverFeedback = true,
                enableHoldToUnlock = false,
                preferDpadInitialFocus = false,
                useTenFootScale = false,
                recommendedSideRailWidth = 80.dp,
                railContentGap = 18.dp,
                focusScale = 1.025f,
                defaultVirtualKeyboard = !hasHardwareKeyboard,
            )

            DexProfile.LANDSCAPE_COMPACT -> PlatformCapabilities(
                profile = profile,
                overscanHorizontal = 14.dp,
                overscanVertical = 10.dp,
                allowForcedLandscape = true,
                enableHoverFeedback = false,
                enableHoldToUnlock = true,
                preferDpadInitialFocus = false,
                useTenFootScale = false,
                recommendedSideRailWidth = 68.dp,
                railContentGap = 12.dp,
                focusScale = 1.02f,
                defaultVirtualKeyboard = false,
            )
        }
    }
}
