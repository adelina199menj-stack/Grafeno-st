package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext

/**
 * Shared single-layer backdrop capture state for real-time optical blur
 * on API 31+ without allocating offscreen Bitmaps per frame.
 *
 * IMPORTANT: Only attach [backdropSource] to content layers BEHIND overlays
 * (e.g., background + NavHost), never around the overlay reading it, to avoid
 * recursive RenderNode drawing loops.
 */
@Stable
class BackdropCaptureState(
    val layer: GraphicsLayer?,
) {
    var rootOriginInWindow by mutableStateOf(Offset.Unspecified)
        internal set

    @Volatile
    var isActive: Boolean = layer != null
        internal set

    /** Phase-deferred reader for draw scopes so position changes never trigger recomposition. */
    val rootOriginProvider: () -> Offset = { rootOriginInWindow }
}

val LocalBackdropCapture = staticCompositionLocalOf<BackdropCaptureState?> { null }

@Composable
fun rememberSupportsRealtimeBlur(enabled: Boolean = LocalAppDesign.current.elevation.useOpticalBlur): Boolean {
    if (!enabled) return false
    val context = LocalContext.current
    val supportedByTier = remember(context) {
        com.example.core.device.DevicePerformance.supportsRealtimeOpticalBlur(context)
    }
    if (!supportedByTier) return false
    // Reuse the single root ContentObserver value exposed via LocalAppDesign
    return !LocalAppDesign.current.reducedMotion
}

@Composable
fun rememberBackdropCaptureState(enabled: Boolean): BackdropCaptureState? {
    if (!rememberSupportsRealtimeBlur(enabled)) return null
    val layer = rememberGraphicsLayer()
    val state = remember(layer) { BackdropCaptureState(layer) }
    androidx.compose.runtime.DisposableEffect(state) {
        state.isActive = true
        onDispose {
            state.isActive = false
        }
    }
    return state
}

fun Modifier.backdropSource(captureState: BackdropCaptureState?): Modifier {
    val layer = captureState?.layer ?: return this
    return this
        .onGloballyPositioned { coords ->
            if (!captureState.isActive) return@onGloballyPositioned
            val pos = coords.positionInWindow()
            if (captureState.rootOriginInWindow != pos) {
                captureState.rootOriginInWindow = pos
            }
        }
        .drawWithContent {
            if (!captureState.isActive) {
                drawContent()
                return@drawWithContent
            }
            layer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(layer)
        }
}
