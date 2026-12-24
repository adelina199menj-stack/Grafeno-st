package com.example.modo_dex.platform

import android.app.Activity
import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.InputDevice
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.example.modo_dex.core.PlatformEnvironment

/**
 * Detects TV, Samsung DeX / desktop mode, multi-window state, real window metrics
 * (via WindowMetrics API 30+ when available), and hardware capabilities using official
 * Android system APIs. Never confuses plain landscape orientation with TV or DeX.
 */
object DexEnvironmentDetector {
    private const val FEATURE_LEANBACK = "android.software.leanback"
    private const val FEATURE_LEANBACK_ONLY = "android.software.leanback_only"

    /**
     * Pure helper exposed for deterministic JVM/Robolectric unit tests.
     */
    fun buildEnvironment(
        uiModeType: Int,
        configUiMode: Int,
        hasLeanbackFeature: Boolean,
        hasTouchscreenFeature: Boolean,
        screenWidthDp: Int,
        screenHeightDp: Int,
        smallestScreenWidthDp: Int,
        orientation: Int,
        keyboardType: Int,
        navigationType: Int,
        densityDpi: Int,
        isLowRamDevice: Boolean,
        hasMousePointer: Boolean,
        hasExternalDisplay: Boolean = false,
        hasStrictTvFeature: Boolean = false,
        isInMultiWindowMode: Boolean = false,
        refreshRateHz: Float = 60f,
        totalRamBytes: Long = 0L,
        availableRamBytes: Long = 0L,
        memoryClassMb: Int = 0,
        cpuCores: Int = 4,
        supportsRenderEffect: Boolean = false,
    ): PlatformEnvironment {
        val maskedConfigMode = configUiMode and Configuration.UI_MODE_TYPE_MASK
        val isTv = uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            maskedConfigMode == Configuration.UI_MODE_TYPE_TELEVISION ||
            hasStrictTvFeature ||
            (hasLeanbackFeature && !hasTouchscreenFeature)

        val isDesk = !isTv && (
            uiModeType == Configuration.UI_MODE_TYPE_DESK ||
                maskedConfigMode == Configuration.UI_MODE_TYPE_DESK
            )

        // Trust explicit OS orientation first on handhelds so IME resize or split-screen height
        // shrink on a portrait phone never misclassifies the device as landscape.
        val isLandscape = when {
            isInMultiWindowMode -> screenWidthDp > screenHeightDp
            orientation == Configuration.ORIENTATION_LANDSCAPE -> true
            orientation == Configuration.ORIENTATION_PORTRAIT -> false
            else -> screenWidthDp > screenHeightDp
        }

        val hasHardwareKeyboard = keyboardType == Configuration.KEYBOARD_QWERTY ||
            keyboardType == Configuration.KEYBOARD_12KEY

        val hasDpad = isTv ||
            navigationType == Configuration.NAVIGATION_DPAD ||
            navigationType == Configuration.NAVIGATION_TRACKBALL

        return PlatformEnvironment(
            isTelevision = isTv,
            isDeskMode = isDesk,
            isLandscape = isLandscape,
            widthDp = screenWidthDp,
            heightDp = screenHeightDp,
            smallestScreenWidthDp = smallestScreenWidthDp,
            hasTouchscreen = hasTouchscreenFeature,
            hasHardwareKeyboard = hasHardwareKeyboard,
            hasDpadNavigation = hasDpad,
            hasMousePointer = hasMousePointer,
            densityDpi = densityDpi,
            isLowRamDevice = isLowRamDevice,
            hasExternalDisplay = hasExternalDisplay,
            isInMultiWindowMode = isInMultiWindowMode,
            refreshRateHz = refreshRateHz,
            totalRamBytes = totalRamBytes,
            availableRamBytes = availableRamBytes,
            memoryClassMb = memoryClassMb,
            cpuCores = cpuCores,
            supportsRenderEffect = supportsRenderEffect,
        )
    }

    fun detect(
        context: Context,
        configuration: Configuration = context.resources.configuration,
    ): PlatformEnvironment {
        val activity = context.findActivity()
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val uiModeManager = appContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

        val uiModeType = runCatching {
            uiModeManager?.currentModeType ?: Configuration.UI_MODE_TYPE_UNDEFINED
        }.getOrDefault(Configuration.UI_MODE_TYPE_UNDEFINED)

        val hasStrictTv = runCatching {
            pm.hasSystemFeature(FEATURE_LEANBACK_ONLY) ||
                @Suppress("DEPRECATION")
                pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
        }.getOrDefault(false)

        val hasLeanback = hasStrictTv || runCatching {
            pm.hasSystemFeature(FEATURE_LEANBACK)
        }.getOrDefault(false)

        val hasTouch = runCatching {
            pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        }.getOrDefault(true)

        val hasMouse = runCatching {
            InputDevice.getDeviceIds().any { id ->
                val device = InputDevice.getDevice(id) ?: return@any false
                !device.isVirtual &&
                    (device.sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
            }
        }.getOrDefault(false)

        val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val memoryClassMb = runCatching { am?.memoryClass ?: 0 }.getOrDefault(0)
        val memInfo = runCatching {
            ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        }.getOrNull()
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        val displayManager = appContext.getSystemService(DisplayManager::class.java)
        val hasExternalDisplay = runCatching {
            displayManager?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.isNotEmpty() == true
        }.getOrDefault(false)

        val refreshRateHz = runCatching {
            displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f
        }.getOrDefault(60f).coerceAtLeast(30f)

        val isMultiWindow = runCatching {
            activity?.isInMultiWindowMode == true
        }.getOrDefault(false)

        // Prefer real WindowMetrics bounds on API 30+ (free-form DeX, split-screen, foldables)
        val density = context.resources.displayMetrics.density.coerceAtLeast(0.5f)
        val (windowWidthDp, windowHeightDp) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && activity != null) {
            runCatching {
                val bounds = activity.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
                val w = (bounds.width() / density).toInt()
                val h = (bounds.height() / density).toInt()
                if (w > 0 && h > 0) w to h else configuration.screenWidthDp to configuration.screenHeightDp
            }.getOrDefault(configuration.screenWidthDp to configuration.screenHeightDp)
        } else {
            configuration.screenWidthDp to configuration.screenHeightDp
        }

        val supportsRenderEffect = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isLowRam

        return buildEnvironment(
            uiModeType = uiModeType,
            configUiMode = configuration.uiMode,
            hasLeanbackFeature = hasLeanback,
            hasTouchscreenFeature = hasTouch,
            screenWidthDp = windowWidthDp,
            screenHeightDp = windowHeightDp,
            smallestScreenWidthDp = configuration.smallestScreenWidthDp,
            orientation = configuration.orientation,
            keyboardType = configuration.keyboard,
            navigationType = configuration.navigation,
            densityDpi = configuration.densityDpi,
            isLowRamDevice = isLowRam,
            hasMousePointer = hasMouse,
            hasExternalDisplay = hasExternalDisplay,
            hasStrictTvFeature = hasStrictTv,
            isInMultiWindowMode = isMultiWindow,
            refreshRateHz = refreshRateHz,
            totalRamBytes = memInfo?.totalMem ?: 0L,
            availableRamBytes = memInfo?.availMem ?: 0L,
            memoryClassMb = memoryClassMb,
            cpuCores = cpuCores,
            supportsRenderEffect = supportsRenderEffect,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun rememberPlatformEnvironment(): PlatformEnvironment {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val displayChangeToken = remember { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val displayManager = context.applicationContext.getSystemService(DisplayManager::class.java)
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        fun displaySignature(): String {
            val presCount = runCatching {
                displayManager?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.size ?: 0
            }.getOrDefault(0)
            val defaultDisplay = runCatching {
                displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
            }.getOrNull()
            val rot = defaultDisplay?.rotation ?: 0
            val hzBucket = ((defaultDisplay?.refreshRate ?: 60f) / 15f).toInt()
            return "$presCount|$rot|$hzBucket"
        }
        var lastSignature = displaySignature()
        val pendingEmit = Runnable {
            val current = displaySignature()
            if (current != lastSignature) {
                lastSignature = current
                displayChangeToken.intValue++
            }
        }
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                mainHandler.removeCallbacks(pendingEmit)
                mainHandler.postDelayed(pendingEmit, 120L)
            }

            override fun onDisplayRemoved(displayId: Int) {
                mainHandler.removeCallbacks(pendingEmit)
                mainHandler.postDelayed(pendingEmit, 120L)
            }

            override fun onDisplayChanged(displayId: Int) {
                mainHandler.removeCallbacks(pendingEmit)
                mainHandler.postDelayed(pendingEmit, 220L)
            }
        }
        runCatching { displayManager?.registerDisplayListener(listener, mainHandler) }
        onDispose {
            mainHandler.removeCallbacks(pendingEmit)
            runCatching { displayManager?.unregisterDisplayListener(listener) }
        }
    }

    return remember(
        context,
        displayChangeToken.intValue,
        density.density,
        configuration.uiMode,
        configuration.screenWidthDp,
        configuration.screenHeightDp,
        configuration.smallestScreenWidthDp,
        configuration.orientation,
        configuration.keyboard,
        configuration.navigation,
        configuration.densityDpi,
    ) {
        DexEnvironmentDetector.detect(context, configuration)
    }
}
