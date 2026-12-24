package com.example.modo_dex

import android.content.res.Configuration
import com.example.modo_dex.platform.DexEnvironmentDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DexEnvironmentDetectorTest {
    @Test
    fun `low density phone landscape is not misclassified as DeX or TV`() {
        val env = DexEnvironmentDetector.buildEnvironment(
            uiModeType = Configuration.UI_MODE_TYPE_NORMAL,
            configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
            hasLeanbackFeature = false,
            hasTouchscreenFeature = true,
            screenWidthDp = 915,
            screenHeightDp = 412,
            smallestScreenWidthDp = 412,
            orientation = Configuration.ORIENTATION_LANDSCAPE,
            keyboardType = Configuration.KEYBOARD_NOKEYS,
            navigationType = Configuration.NAVIGATION_NONAV,
            densityDpi = 160,
            isLowRamDevice = false,
            hasMousePointer = false,
        )
        assertFalse(env.isTelevision)
        assertFalse(env.isDeskMode)
        assertTrue(env.isLandscape)
    }

    @Test
    fun `TV detected via Leanback feature even with normal uiMode`() {
        val env = DexEnvironmentDetector.buildEnvironment(
            uiModeType = Configuration.UI_MODE_TYPE_NORMAL,
            configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
            hasLeanbackFeature = true,
            hasTouchscreenFeature = false,
            screenWidthDp = 960,
            screenHeightDp = 540,
            smallestScreenWidthDp = 540,
            orientation = Configuration.ORIENTATION_LANDSCAPE,
            keyboardType = Configuration.KEYBOARD_NOKEYS,
            navigationType = Configuration.NAVIGATION_DPAD,
            densityDpi = 320,
            isLowRamDevice = true,
            hasMousePointer = false,
        )
        assertTrue(env.isTelevision)
        assertFalse(env.isDeskMode)
        assertTrue(env.hasDpadNavigation)
        assertTrue(env.isLowRamDevice)
    }

    @Test
    fun `Samsung DeX detected via UI_MODE_TYPE_DESK`() {
        val env = DexEnvironmentDetector.buildEnvironment(
            uiModeType = Configuration.UI_MODE_TYPE_DESK,
            configUiMode = Configuration.UI_MODE_TYPE_DESK,
            hasLeanbackFeature = false,
            hasTouchscreenFeature = true,
            screenWidthDp = 1280,
            screenHeightDp = 720,
            smallestScreenWidthDp = 720,
            orientation = Configuration.ORIENTATION_LANDSCAPE,
            keyboardType = Configuration.KEYBOARD_QWERTY,
            navigationType = Configuration.NAVIGATION_NONAV,
            densityDpi = 160,
            isLowRamDevice = false,
            hasMousePointer = true,
        )
        assertFalse(env.isTelevision)
        assertTrue(env.isDeskMode)
        assertTrue(env.hasHardwareKeyboard)
        assertTrue(env.hasMousePointer)
        assertFalse(env.hasExternalDisplay)
    }

    @Test
    fun `external presentation display flag stays independent from plain UI mode`() {
        val env = DexEnvironmentDetector.buildEnvironment(
            uiModeType = Configuration.UI_MODE_TYPE_NORMAL,
            configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
            hasLeanbackFeature = false,
            hasTouchscreenFeature = true,
            screenWidthDp = 1280,
            screenHeightDp = 720,
            smallestScreenWidthDp = 720,
            orientation = Configuration.ORIENTATION_LANDSCAPE,
            keyboardType = Configuration.KEYBOARD_NOKEYS,
            navigationType = Configuration.NAVIGATION_NONAV,
            densityDpi = 160,
            isLowRamDevice = false,
            hasMousePointer = false,
            hasExternalDisplay = true,
        )
        assertFalse(env.isTelevision)
        assertFalse(env.isDeskMode)
        assertTrue(env.hasExternalDisplay)
    }

    @Test
    fun `portrait phone with height smaller than width due to IME stays portrait`() {
        val env = DexEnvironmentDetector.buildEnvironment(
            uiModeType = Configuration.UI_MODE_TYPE_NORMAL,
            configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
            hasLeanbackFeature = false,
            hasTouchscreenFeature = true,
            screenWidthDp = 412,
            screenHeightDp = 360,
            smallestScreenWidthDp = 412,
            orientation = Configuration.ORIENTATION_PORTRAIT,
            keyboardType = Configuration.KEYBOARD_NOKEYS,
            navigationType = Configuration.NAVIGATION_NONAV,
            densityDpi = 420,
            isLowRamDevice = false,
            hasMousePointer = false,
        )
        assertFalse(env.isLandscape)
        assertFalse(env.isTelevision)
        assertFalse(env.isDeskMode)
    }

    @Test
    fun `touchscreen phone declaring generic leanback with normal uiMode is not classified as TV`() {
        val env = DexEnvironmentDetector.buildEnvironment(
            uiModeType = Configuration.UI_MODE_TYPE_NORMAL,
            configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
            hasLeanbackFeature = true,
            hasTouchscreenFeature = true,
            screenWidthDp = 412,
            screenHeightDp = 915,
            smallestScreenWidthDp = 412,
            orientation = Configuration.ORIENTATION_PORTRAIT,
            keyboardType = Configuration.KEYBOARD_NOKEYS,
            navigationType = Configuration.NAVIGATION_NONAV,
            densityDpi = 420,
            isLowRamDevice = false,
            hasMousePointer = false,
            hasStrictTvFeature = false,
        )
        assertFalse(env.isTelevision)
        assertFalse(env.isLandscape)
    }

    @Test
    fun `strict TV feature detects Android TV even when touchscreen feature is present`() {
        val env = DexEnvironmentDetector.buildEnvironment(
            uiModeType = Configuration.UI_MODE_TYPE_NORMAL,
            configUiMode = Configuration.UI_MODE_TYPE_NORMAL,
            hasLeanbackFeature = true,
            hasTouchscreenFeature = true,
            screenWidthDp = 960,
            screenHeightDp = 540,
            smallestScreenWidthDp = 540,
            orientation = Configuration.ORIENTATION_LANDSCAPE,
            keyboardType = Configuration.KEYBOARD_NOKEYS,
            navigationType = Configuration.NAVIGATION_DPAD,
            densityDpi = 320,
            isLowRamDevice = true,
            hasMousePointer = false,
            hasStrictTvFeature = true,
        )
        assertTrue(env.isTelevision)
    }
}
