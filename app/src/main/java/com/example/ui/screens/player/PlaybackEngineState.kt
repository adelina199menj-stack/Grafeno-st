package com.example.ui.screens.player

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.example.core.network.UrlSecurity

/**
 * Contrato común del estado del motor de reproducción (ExoPlayer nativo o Iframe WebView).
 * Permite desacoplar el HUD y las decisiones del ViewModel de la implementación concreta.
 */
data class PlaybackEngineState(
    val hasMedia: Boolean = false,
    val playWhenReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackRate: Float = 1.0f,
    val canSeek: Boolean = false,
    val isDegradedBridge: Boolean = false,
)

/**
 * Lista restringida de proveedores permitidos para conmutar de iframe a reproducción nativa.
 */
object NativeModeAllowlist {
    @Volatile
    var allowedHosts: Set<String> = setOf(
        "animeav1.com",
        "pixeldrain.com",
    )

    fun isAllowed(sourceUrl: String?): Boolean {
        val url = sourceUrl?.toHttpUrlOrNull() ?: return false
        if (!UrlSecurity.isAllowedHttpUrl(url)) return false
        val host = url.host.lowercase()
        return allowedHosts.any { allowed ->
            val clean = allowed.trim().lowercase()
            host == clean || host.endsWith(".$clean")
        }
    }
}

/**
 * Regla pura para acumular tiempo de watchdog y detectar reproducción estancada (stalled)
 * únicamente cuando la app está visible (STARTED), hay red y no está en toque directo.
 */
class EmbedWatchdogTracker(
    private val loadTimeoutMs: Long = DEFAULT_LOAD_TIMEOUT_MS,
    private val stallTimeoutMs: Long = DEFAULT_STALL_TIMEOUT_MS,
) {
    private var accumulatedWaitMs: Long = 0L
    private var accumulatedStallMs: Long = 0L
    private var lastObservedPosSec: Float = -1f

    fun reset() {
        accumulatedWaitMs = 0L
        accumulatedStallMs = 0L
        lastObservedPosSec = -1f
    }

    enum class Outcome {
        OK,
        LOAD_TIMEOUT,
        STALLED,
    }

    fun step(
        tickMs: Long,
        isLifecycleStarted: Boolean,
        isOnline: Boolean,
        isDirectTouch: Boolean,
        hasVideo: Boolean,
        isPlaying: Boolean,
        isPaused: Boolean,
        isEnded: Boolean,
        hasActiveMediaTraffic: Boolean,
        currentTimeSec: Float,
    ): Outcome {
        if (!isLifecycleStarted || !isOnline || isDirectTouch || isEnded) {
            return Outcome.OK
        }
        val safeTick = tickMs.coerceIn(0L, 5_000L)
        if (!hasVideo && !hasActiveMediaTraffic) {
            accumulatedWaitMs += safeTick
            accumulatedStallMs = 0L
            return if (accumulatedWaitMs >= loadTimeoutMs) Outcome.LOAD_TIMEOUT else Outcome.OK
        }
        accumulatedWaitMs = 0L
        if (hasVideo && isPlaying && !isPaused) {
            if (lastObservedPosSec >= 0f && kotlin.math.abs(currentTimeSec - lastObservedPosSec) < 0.05f) {
                accumulatedStallMs += safeTick
                if (accumulatedStallMs >= stallTimeoutMs) {
                    return Outcome.STALLED
                }
            } else {
                lastObservedPosSec = currentTimeSec
                accumulatedStallMs = 0L
            }
        } else {
            accumulatedStallMs = 0L
            if (currentTimeSec > 0f) lastObservedPosSec = currentTimeSec
        }
        return Outcome.OK
    }

    companion object {
        const val DEFAULT_LOAD_TIMEOUT_MS = 18_000L
        const val DEFAULT_STALL_TIMEOUT_MS = 20_000L
    }
}
