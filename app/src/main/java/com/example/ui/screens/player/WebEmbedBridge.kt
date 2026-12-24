package com.example.ui.screens.player

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.webkit.WebView
import com.example.core.network.UrlSecurity
import com.example.domain.model.WebVideoBridgeState
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.random.Random

/**
 * Puente JavaScript no invasivo y simulación de gestos táctiles reales para
 * comunicarse con la etiqueta <video> dentro de iframes cross-origin sin alterar
 * cabeceras HTTP ni activar bloqueos anti-bot.
 */
object WebEmbedBridge {

    const val CHANNEL_OBJECT_NAME = "koriPlayerChannel"
    const val MAX_BRIDGE_MESSAGE_CHARS = 8_192

    sealed interface Command {
        data object Play : Command
        data object Pause : Command
        data object TogglePlay : Command
        data class SeekBy(val deltaSeconds: Float) : Command
        data class SeekTo(val positionSeconds: Float) : Command
        data class SetPlaybackRate(val rate: Float) : Command
        data class SetObjectFit(val cover: Boolean) : Command
        data class SetControlsHidden(val hidden: Boolean) : Command
        data object Sync : Command

        fun toJsonString(): String = JSONObject().apply {
            when (this@Command) {
                Play -> put("cmd", "play")
                Pause -> put("cmd", "pause")
                TogglePlay -> put("cmd", "toggle")
                is SeekBy -> {
                    put("cmd", "seekBy")
                    put("delta", deltaSeconds.toDouble())
                }
                is SeekTo -> {
                    put("cmd", "seekTo")
                    put("time", positionSeconds.toDouble())
                }
                is SetPlaybackRate -> {
                    put("cmd", "setRate")
                    put("rate", rate.toDouble())
                }
                is SetObjectFit -> {
                    put("cmd", "setFit")
                    put("cover", cover)
                }
                is SetControlsHidden -> {
                    put("cmd", "setControlsHidden")
                    put("hidden", hidden)
                }
                Sync -> put("cmd", "sync")
            }
        }.toString()
    }

    /**
     * Script ejecutado al inicio de cada documento/frame mediante WebViewCompat.addDocumentStartJavaScript.
     * - Encapsulado en IIFE sin exponer variables globales innecesarias.
     * - Oculta únicamente barras de controles de reproductores HTML5 con opacity/visibility
     *   (conservando layout y visibilidad real del <video> para el compositor).
     * - No modifica fetch/XHR ni window.postMessage del sitio anfitrión.
     */
    fun buildDocumentStartScript(): String = """
        (function() {
          if (window.__koriBridgeAttached) return;
          window.__koriBridgeAttached = true;

          var channel = window.$CHANNEL_OBJECT_NAME;
          if (!channel || typeof channel.postMessage !== 'function') return;

          var styleId = 'kori-hud-control-mask';
          var boundVideo = null;
          var styleInjected = false;
          var controlsHiddenDesired = true;
          var desiredCover = false;
          var desiredRate = null;
          var pendingSeekSec = null;
          var lastEmitMs = 0;
          var scanTimer = null;
          var isTop = false;
          try { isTop = (window === window.top); } catch (_) { isTop = false; }

          function removeControlMask() {
            var existing = document.getElementById(styleId);
            if (existing && existing.parentNode) {
              existing.parentNode.removeChild(existing);
            }
            styleInjected = false;
          }

          function ensureStyleInjected() {
            if (!controlsHiddenDesired) {
              removeControlMask();
              return false;
            }
            if (styleInjected && document.getElementById(styleId)) return true;
            var root = document.head || document.documentElement;
            if (!root) return false;
            var style = document.getElementById(styleId);
            if (!style) {
              style = document.createElement('style');
              style.id = styleId;
              style.textContent =
                'video::-webkit-media-controls,' +
                'video::-webkit-media-controls-enclosure,' +
                'video::-webkit-media-controls-panel,' +
                'video::-webkit-media-controls-play-button,' +
                'video::-webkit-media-controls-timeline,' +
                'video::-webkit-media-controls-current-time-display,' +
                'video::-webkit-media-controls-time-remaining-display,' +
                'video::-webkit-media-controls-mute-button,' +
                'video::-webkit-media-controls-fullscreen-button,' +
                '.vjs-control-bar,' +
                '.vjs-big-play-button,' +
                '.jw-controls,' +
                '.jw-display-icon-container,' +
                '.plyr__controls,' +
                '.plyr__control--overlaid,' +
                '.art-bottom,' +
                '.art-controls,' +
                '.art-state,' +
                '.dplayer-controller,' +
                '.dplayer-controller-mask,' +
                '.fp-controls,' +
                '.fp-ui,' +
                '.mejs__controls,' +
                '.shaka-controls-container,' +
                '.fluid_controls_container,' +
                '.jw-controlbar,' +
                '.jw-title,' +
                '.vds-controls,' +
                '.media-controls,' +
                '.player-controls {' +
                '  opacity: 0 !important;' +
                '  visibility: hidden !important;' +
                '  pointer-events: none !important;' +
                '}' +
                'video {' +
                '  opacity: 1 !important;' +
                '  visibility: visible !important;' +
                '}';
              root.appendChild(style);
            }
            styleInjected = true;
            return true;
          }

          function collectVideos(root, out, depth) {
            if (!root || depth > 3) return;
            try {
              var list = root.querySelectorAll('video');
              for (var i = 0; i < list.length; i++) {
                out.push(list[i]);
              }
              var iframes = root.querySelectorAll('iframe');
              for (var k = 0; k < iframes.length; k++) {
                try {
                  var doc = iframes[k].contentDocument;
                  if (doc) collectVideos(doc, out, depth + 1);
                } catch (_) {}
              }
              // Only inspect shadow roots when direct video query returned nothing
              if (out.length === 0 && typeof root.querySelectorAll === 'function') {
                var all = root.querySelectorAll('*');
                var maxScan = Math.min(all.length, 150);
                for (var j = 0; j < maxScan; j++) {
                  var sr = all[j].shadowRoot;
                  if (sr) collectVideos(sr, out, depth + 1);
                }
              }
            } catch (_) {}
          }

          function scoreVideo(v, measureLayout) {
            if (!v || !v.isConnected) return -1;
            var s = 0;
            if (!v.paused && !v.ended) s += 1000;
            if (isFinite(v.duration) && v.duration > 5) s += 200;
            s += (v.readyState || 0) * 20;
            if (measureLayout) {
              try {
                var r = v.getBoundingClientRect();
                if (r.width >= 40 && r.height >= 40) s += 50;
              } catch (_) {}
            }
            if (v.currentSrc || v.src) s += 10;
            return s;
          }

          function findPrimaryVideo() {
            var videos = [];
            collectVideos(document, videos, 0);
            if (videos.length === 0) return null;
            if (videos.length === 1) return videos[0];
            var best = null;
            var bestScore = -1;
            for (var i = 0; i < videos.length; i++) {
              var sc = scoreVideo(videos[i], true);
              if (sc > bestScore) {
                bestScore = sc;
                best = videos[i];
              }
            }
            return best;
          }

          function applyPendingSeek(v) {
            if (!v || pendingSeekSec === null || !isFinite(pendingSeekSec)) return false;
            if ((v.readyState || 0) < 1) return false;
            var target = Math.max(0, pendingSeekSec);
            if (isFinite(v.duration) && v.duration > 0) {
              target = Math.min(Math.max(0, v.duration - 0.5), target);
            }
            try {
              v.currentTime = target;
              pendingSeekSec = null;
              return true;
            } catch (_) {
              return false;
            }
          }

          function applyVideoPreferences(v) {
            if (!v) return;
            if (v.controls) v.controls = false;
            if (!v.hasAttribute('playsinline')) v.setAttribute('playsinline', '');
            if (!v.hasAttribute('webkit-playsinline')) v.setAttribute('webkit-playsinline', '');
            var targetFit = desiredCover ? 'cover' : 'contain';
            if (v.style.objectFit !== targetFit) v.style.objectFit = targetFit;
            if (desiredRate !== null && isFinite(desiredRate) && Math.abs((v.playbackRate || 1) - desiredRate) > 0.01) {
              try { v.playbackRate = desiredRate; } catch (_) {}
            }
            applyPendingSeek(v);
          }

          function ensureValidVideo(forceScan) {
            if (boundVideo && !boundVideo.isConnected) {
              boundVideo = null;
            }
            // Skip DOM scans while the bound video is actively playing unless forced
            if (!forceScan && boundVideo && !boundVideo.paused && !boundVideo.ended) {
              return boundVideo;
            }
            var candidate = findPrimaryVideo();
            if (candidate && candidate !== boundVideo) {
              var shouldSwitch = !boundVideo ||
                scoreVideo(candidate, true) > scoreVideo(boundVideo, true) + 15;
              if (shouldSwitch) {
                bindVideo(candidate);
              }
            }
            return boundVideo;
          }

          function emitState(force) {
            var now = Date.now();
            if (!force && (now - lastEmitMs) < 400) return;
            lastEmitMs = now;
            var v = (boundVideo && boundVideo.isConnected) ? boundVideo : ensureValidVideo(false);
            var hasVideo = !!(v && v.isConnected);
            if (hasVideo && pendingSeekSec !== null) {
              applyPendingSeek(v);
            }
            var bufferedEnd = 0;
            if (hasVideo && v.buffered && v.buffered.length > 0) {
              try {
                bufferedEnd = v.buffered.end(v.buffered.length - 1) || 0;
              } catch (_) {}
            }
            var dur = (hasVideo && isFinite(v.duration) && v.duration > 0) ? v.duration : 0;
            var cur = (hasVideo && isFinite(v.currentTime) && v.currentTime >= 0) ? v.currentTime : 0;
            var rate = (hasVideo && isFinite(v.playbackRate) && v.playbackRate > 0) ? v.playbackRate : 1.0;
            try {
              var isPaused = !hasVideo ? true : !!v.paused;
              var isEnded = !!(hasVideo && v.ended);
              var isWaiting = !!(hasVideo && !v.paused && !v.ended && (v.readyState || 0) < 3);
              channel.postMessage(JSON.stringify({
                type: 'state',
                isTopFrame: isTop,
                frameHref: String(location.href || ''),
                hasVideo: hasVideo,
                isPlaying: !!(hasVideo && !v.paused && !v.ended && v.readyState >= 2),
                paused: isPaused,
                waiting: isWaiting,
                ended: isEnded,
                currentTime: cur,
                duration: dur,
                bufferedEnd: bufferedEnd,
                playbackRate: rate,
                controlsHidden: styleInjected
              }));
            } catch (_) {}
          }

          function bindVideo(v) {
            if (!v || !v.isConnected) return;
            boundVideo = v;
            applyVideoPreferences(v);
            ensureStyleInjected();
            if (!v.__koriListenersAttached) {
              v.__koriListenersAttached = true;
              var events = [
                'loadedmetadata', 'loadeddata', 'durationchange', 'canplay', 'canplaythrough',
                'play', 'playing', 'pause', 'seeking', 'seeked', 'ended', 'ratechange',
                'waiting', 'stalled', 'emptied'
              ];
              for (var i = 0; i < events.length; i++) {
                v.addEventListener(events[i], function() { emitState(true); }, { passive: true });
              }
              v.addEventListener('timeupdate', function() { emitState(false); }, { passive: true });
            }
            emitState(true);
          }

          function handleCommand(raw) {
            var data = null;
            try {
              data = typeof raw === 'string' ? JSON.parse(raw) : raw;
            } catch (_) {
              return;
            }
            if (!data || typeof data.cmd !== 'string') return;
            var v = ensureValidVideo();

            switch (data.cmd) {
              case 'play':
                if (v) {
                  try { v.play().catch(function(){}); } catch (_) {}
                }
                emitState(true);
                break;
              case 'pause':
                if (v) {
                  try { v.pause(); } catch (_) {}
                }
                emitState(true);
                break;
              case 'toggle':
                if (v) {
                  try {
                    if (v.paused) { v.play().catch(function(){}); } else { v.pause(); }
                  } catch (_) {}
                }
                emitState(true);
                break;
              case 'seekBy':
                if (v && typeof data.delta === 'number' && isFinite(data.delta)) {
                  var next = Math.max(0, (v.currentTime || 0) + data.delta);
                  if (isFinite(v.duration) && v.duration > 0) {
                    next = Math.min(v.duration, next);
                  }
                  v.currentTime = next;
                }
                emitState(true);
                break;
              case 'seekTo':
                if (typeof data.time === 'number' && isFinite(data.time)) {
                  var target = Math.max(0, data.time);
                  if (v && (v.readyState || 0) >= 1) {
                    if (isFinite(v.duration) && v.duration > 0) {
                      target = Math.min(Math.max(0, v.duration - 0.5), target);
                    }
                    try {
                      v.currentTime = target;
                      pendingSeekSec = null;
                    } catch (_) {
                      pendingSeekSec = target;
                    }
                  } else {
                    pendingSeekSec = target;
                  }
                }
                emitState(true);
                break;
              case 'setRate':
                if (typeof data.rate === 'number' && isFinite(data.rate)) {
                  desiredRate = Math.min(2.5, Math.max(0.5, data.rate));
                  if (v) {
                    try { v.playbackRate = desiredRate; } catch (_) {}
                  }
                }
                emitState(true);
                break;
              case 'setFit':
                desiredCover = !!data.cover;
                if (v) applyVideoPreferences(v);
                emitState(true);
                break;
              case 'setControlsHidden':
                controlsHiddenDesired = !!data.hidden;
                if (controlsHiddenDesired) {
                  ensureStyleInjected();
                  if (v && v.controls) v.controls = false;
                } else {
                  removeControlMask();
                  if (v) v.controls = true;
                }
                emitState(true);
                break;
              case 'sync':
                emitState(true);
                break;
            }
          }

          channel.onmessage = function(event) {
            handleCommand(event && event.data);
          };

          function nodeMightContainVideo(node) {
            if (!node || node.nodeType !== 1) return false;
            var tag = node.tagName;
            if (tag === 'VIDEO' || tag === 'IFRAME') return true;
            if (node.shadowRoot) return true;
            if (typeof node.querySelector === 'function') {
              try {
                if (node.querySelector('video, iframe')) return true;
              } catch (_) {}
            }
            return false;
          }

          function scheduleVideoScan() {
            if (scanTimer !== null) return;
            scanTimer = setTimeout(function() {
              scanTimer = null;
              ensureValidVideo(false);
            }, 220);
          }

          function attachObserver() {
            if (!document.documentElement) return;
            var obs = new MutationObserver(function(mutations) {
              if (boundVideo && boundVideo.isConnected && !boundVideo.paused && !boundVideo.ended) {
                return;
              }
              for (var i = 0; i < mutations.length; i++) {
                var added = mutations[i].addedNodes;
                if (!added) continue;
                for (var j = 0; j < added.length; j++) {
                  if (nodeMightContainVideo(added[j])) {
                    scheduleVideoScan();
                    return;
                  }
                }
              }
            });
            try {
              obs.observe(document.documentElement, { childList: true, subtree: true });
            } catch (_) {}
          }

          if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', function() {
              ensureValidVideo(true);
              attachObserver();
            }, { once: true });
          } else {
            ensureValidVideo(true);
            attachObserver();
          }

          // Pulso ligero de respaldo para re-sincronizar nodos reemplazados o HLS dinámicos
          setInterval(function() {
            if (document.hidden) return;
            if (boundVideo && boundVideo.isConnected) {
              if (!boundVideo.paused && !boundVideo.ended) {
                emitState(false);
              }
              return;
            }
            var prev = boundVideo;
            var curr = ensureValidVideo(false);
            if (curr || prev !== curr) {
              emitState(false);
            }
          }, 2500);

          // Handshake inicial para registrar el replyProxy del frame en Kotlin
          try {
            channel.postMessage(JSON.stringify({
              type: 'hello',
              isTopFrame: isTop,
              frameHref: String(location.href || '')
            }));
          } catch (_) {}
        })();
    """.trimIndent()

    /**
     * Respaldo compacto para top-frame mediante evaluateJavascript cuando WebKit
     * DocumentStartScript no está disponible en WebViews antiguos.
     */
    fun buildEvaluateJsCommand(command: Command): String {
        val cmdJson = command.toJsonString()
        return """
            (function(){
              var v = document.querySelector('video');
              if (!v) return;
              var d = $cmdJson;
              if (d.cmd === 'play') { v.play && v.play().catch(function(){}); }
              else if (d.cmd === 'pause') { v.pause && v.pause(); }
              else if (d.cmd === 'toggle') { if (v.paused) { v.play && v.play().catch(function(){}); } else { v.pause && v.pause(); } }
              else if (d.cmd === 'seekBy' && isFinite(d.delta)) { v.currentTime = Math.max(0, (v.currentTime || 0) + d.delta); }
              else if (d.cmd === 'seekTo' && isFinite(d.time)) { v.currentTime = Math.max(0, d.time); }
              else if (d.cmd === 'setRate' && isFinite(d.rate)) { v.playbackRate = d.rate; }
              else if (d.cmd === 'setFit') { v.style.objectFit = d.cover ? 'cover' : 'contain'; }
              else if (d.cmd === 'setControlsHidden') {
                v.controls = !d.hidden;
                var s = document.getElementById('kori-hud-control-mask');
                if (!d.hidden && s && s.parentNode) { s.parentNode.removeChild(s); }
              }
            })();
        """.trimIndent()
    }

    sealed interface ParsedBridgeMessage {
        data class Hello(
            val isTopFrame: Boolean = false,
            val frameHref: String = "",
        ) : ParsedBridgeMessage

        data class State(
            val state: WebVideoBridgeState,
            val isTopFrame: Boolean = false,
            val frameHref: String = "",
        ) : ParsedBridgeMessage
    }

    fun parseIncomingMessage(
        rawMessage: String?,
        sourceOrigin: String?,
    ): ParsedBridgeMessage? {
        val origin = sourceOrigin?.trim().orEmpty()
        if (!UrlSecurity.isPublicHttpsUrl(origin)) {
            return null
        }
        val text = rawMessage?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_BRIDGE_MESSAGE_CHARS } ?: return null
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val isTopFrame = json.optBoolean("isTopFrame", false)
        val frameHref = json.optString("frameHref", "")
        return when (json.optString("type")) {
            "hello" -> ParsedBridgeMessage.Hello(
                isTopFrame = isTopFrame,
                frameHref = frameHref,
            )
            "state" -> {
                val hasVideo = json.optBoolean("hasVideo", false)
                val isPlaying = json.optBoolean("isPlaying", false)
                val isEnded = json.optBoolean("ended", false)
                val isPaused = if (json.has("paused")) json.optBoolean("paused", !isPlaying) else !isPlaying
                val isWaiting = json.optBoolean("waiting", false)
                val cur = json.optDouble("currentTime", 0.0).toFloat()
                    .takeIf { it.isFinite() && it >= 0f } ?: 0f
                val dur = json.optDouble("duration", 0.0).toFloat()
                    .takeIf { it.isFinite() && it >= 0f } ?: 0f
                val buf = json.optDouble("bufferedEnd", 0.0).toFloat()
                    .takeIf { it.isFinite() && it >= 0f } ?: 0f
                val rate = json.optDouble("playbackRate", 1.0).toFloat()
                    .takeIf { it.isFinite() && it in 0.25f..3.0f } ?: 1.0f
                val hidden = json.optBoolean("controlsHidden", false)
                ParsedBridgeMessage.State(
                    state = WebVideoBridgeState(
                        hasVideo = hasVideo,
                        isPlaying = isPlaying,
                        isPaused = isPaused,
                        isWaiting = isWaiting,
                        isEnded = isEnded,
                        currentTimeSec = cur,
                        durationSec = dur,
                        bufferedEndSec = buf,
                        playbackRate = rate,
                        controlsHidden = hidden,
                        lastUpdatedMs = safeMonotonicMs(),
                    ),
                    isTopFrame = isTopFrame,
                    frameHref = frameHref,
                )
            }
            else -> null
        }
    }

    private fun safeMonotonicMs(): Long =
        runCatching { SystemClock.elapsedRealtime() }.getOrDefault(System.currentTimeMillis())

    /**
     * Simula un toque humano real sobre el WebView (ACTION_DOWN -> micro-desplazamiento -> ACTION_UP)
     * para producir un evento con `isTrusted === true` en servidores que bloquean `video.play()` programático.
     */
    suspend fun dispatchHumanTap(
        webView: WebView,
        normalizedX: Float = 0.5f,
        normalizedY: Float = 0.5f,
        isCancelled: () -> Boolean = { false },
    ): Boolean {
        if (isCancelled() || !webView.isAttachedToWindow) return false
        val width = webView.width
        val height = webView.height
        if (width <= 0 || height <= 0) return false

        val jitterX = (Random.nextFloat() - 0.5f) * 12f
        val jitterY = (Random.nextFloat() - 0.5f) * 12f
        val tapX = (width * normalizedX + jitterX).coerceIn(8f, (width - 8).toFloat())
        val tapY = (height * normalizedY + jitterY).coerceIn(8f, (height - 8).toFloat())

        val downTime = SystemClock.uptimeMillis()
        var sentDown = false
        var completed = false

        try {
            val downEvent = MotionEvent.obtain(
                downTime,
                downTime,
                MotionEvent.ACTION_DOWN,
                tapX,
                tapY,
                0,
            ).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            try {
                if (isCancelled() || !webView.isAttachedToWindow) return false
                webView.dispatchTouchEvent(downEvent)
                sentDown = true
            } finally {
                downEvent.recycle()
            }

            val pressDurationMs = Random.nextLong(55L, 95L)
            delay(pressDurationMs / 2L)

            if (isCancelled() || !webView.isAttachedToWindow) return false
            val moveTime = SystemClock.uptimeMillis()
            val moveEvent = MotionEvent.obtain(
                downTime,
                moveTime,
                MotionEvent.ACTION_MOVE,
                tapX + 0.8f,
                tapY + 0.6f,
                0,
            ).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            try {
                webView.dispatchTouchEvent(moveEvent)
            } finally {
                moveEvent.recycle()
            }

            delay(pressDurationMs - (pressDurationMs / 2L))

            if (isCancelled() || !webView.isAttachedToWindow) return false
            val upTime = SystemClock.uptimeMillis()
            val upEvent = MotionEvent.obtain(
                downTime,
                upTime,
                MotionEvent.ACTION_UP,
                tapX + 0.8f,
                tapY + 0.6f,
                0,
            ).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            return try {
                val handled = webView.dispatchTouchEvent(upEvent)
                completed = true
                handled
            } finally {
                upEvent.recycle()
            }
        } finally {
            if (sentDown && !completed && !isCancelled() && webView.isAttachedToWindow) {
                val cancelEvent = MotionEvent.obtain(
                    downTime,
                    SystemClock.uptimeMillis(),
                    MotionEvent.ACTION_CANCEL,
                    tapX,
                    tapY,
                    0,
                ).apply {
                    source = InputDevice.SOURCE_TOUCHSCREEN
                }
                try {
                    runCatching { webView.dispatchTouchEvent(cancelEvent) }
                } finally {
                    cancelEvent.recycle()
                }
            }
        }
    }
}
