package com.example.ui.screens.player

import android.annotation.SuppressLint
import android.net.http.SslError
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.core.network.UrlSecurity
import com.example.domain.model.WebVideoBridgeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Estado del canal JS/WebMessage aislado por instancia de WebView.
 * Evita que proxies o handlers de una instancia recuperada tras renderProcessGone contaminen otra.
 */
private class WebViewBridgeSlot {
    val replyProxies = CopyOnWriteArrayList<JavaScriptReplyProxy>()
    val retiredProxies: MutableSet<JavaScriptReplyProxy> = Collections.synchronizedSet(
        Collections.newSetFromMap(IdentityHashMap<JavaScriptReplyProxy, Boolean>()),
    )
    val primaryVideoProxyRef = AtomicReference<JavaScriptReplyProxy?>(null)
    val scriptHandlerRef = AtomicReference<ScriptHandler?>(null)
    val registeredOriginsRef = AtomicReference<Set<String>>(emptySet())
    val listenerAttachedRef = AtomicBoolean(false)
    val isDestroyedRef = AtomicBoolean(false)
    val isRenderProcessGoneRef = AtomicBoolean(false)
    val destroyScheduledRef = AtomicBoolean(false)
    val cleanupDoneRef = AtomicBoolean(false)

    fun retireActiveProxies() {
        retiredProxies.addAll(replyProxies)
        replyProxies.clear()
        primaryVideoProxyRef.set(null)
    }

    fun clearAll(removeScript: Boolean = true) {
        val handler = scriptHandlerRef.getAndSet(null)
        if (removeScript && !isRenderProcessGoneRef.get()) {
            runCatching { handler?.remove() }
        }
        retiredProxies.clear()
        replyProxies.clear()
        primaryVideoProxyRef.set(null)
        registeredOriginsRef.set(emptySet())
        listenerAttachedRef.set(false)
    }
}

private fun cleanupAndScheduleDestroyWebView(
    targetWebView: WebView,
    slot: WebViewBridgeSlot,
) {
    slot.isDestroyedRef.set(true)
    if (slot.cleanupDoneRef.compareAndSet(false, true)) {
        val renderGone = slot.isRenderProcessGoneRef.get()
        slot.clearAll(removeScript = !renderGone)
        if (!renderGone && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            runCatching {
                WebViewCompat.removeWebMessageListener(targetWebView, WebEmbedBridge.CHANNEL_OBJECT_NAME)
            }
        }
        runCatching {
            targetWebView.onPause()
            targetWebView.stopLoading()
            targetWebView.webChromeClient = null
            targetWebView.webViewClient = WebViewClient()
            if (!renderGone && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                targetWebView.loadUrl("about:blank")
            }
            if (!renderGone) {
                targetWebView.clearHistory()
            }
            (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
            targetWebView.removeAllViews()
        }
    }
    if (slot.destroyScheduledRef.compareAndSet(false, true)) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching {
                (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                targetWebView.destroy()
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
@Composable
fun EmbedIframeWebView(
    animeTitle: String,
    episodeNumber: Int,
    embedUrl: String,
    headers: Map<String, String>,
    initialPositionMs: Long,
    shouldAutoPlayOnLoad: Boolean,
    seekSeconds: Int,
    playbackSpeed: Float,
    useCropScale: Boolean,
    brightness: Float,
    volume: Float = 0.5f,
    onVolumeChange: ((Float) -> Unit)? = null,
    onReadCurrentVolume: (() -> Float)? = null,
    autoPlayNext: Boolean,
    hasNextEpisode: Boolean = false,
    autoNextCancelled: Boolean = false,
    onCancelAutoNext: (() -> Unit)? = null,
    isFullscreen: Boolean,
    isLocked: Boolean,
    isInPipMode: Boolean,
    directTouchPassthrough: Boolean,
    isOnlineState: Boolean? = null,
    isResumePending: () -> Boolean = { false },
    onClearPendingResume: () -> Unit = {},
    onBrightnessChange: (Float) -> Unit,
    onOpenSpeedSheet: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenEpisodesSheet: () -> Unit,
    onOpenAudioServersSheet: () -> Unit,
    onToggleAspectRatio: () -> Unit,
    onToggleDirectTouch: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onNextEpisode: () -> Unit,
    onEnded: (Long, Long) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onLoaded: () -> Unit,
    onPlaybackIntentChanged: (Boolean) -> Unit,
    onIsPlayingChanged: (Boolean) -> Unit = {},
    onActiveTick: (Long, Float) -> Unit,
    onPersistProgress: (Long, Long) -> Unit,
    onPositionChanged: (Long, Long) -> Unit,
    onExplicitSeek: (Long, Long) -> Unit = { _, _ -> },
    onFlushTelemetry: () -> Unit,
    onPassiveStreamDetected: (WebEmbedStreamObserver.ObservedMediaRequest) -> Unit,
    onEmbedFailed: (String, Int) -> Unit,
    onRegisterPipActions: ((PipPlaybackActions?) -> Unit)? = null,
    onUnregisterPipActions: ((PipPlaybackActions) -> Unit)? = null,
    onCanSeekChanged: ((Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val isBridgeDegraded = remember {
        !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
    }

    val refererBase = remember(headers) {
        UrlSecurity.normalizePublicBaseUrl(headers["Referer"])?.let { "$it/" }
            ?: "${UrlSecurity.DEFAULT_BASE_URL}/"
    }
    val defaultUserAgent = remember(headers) {
        headers["User-Agent"]?.takeIf { it.isNotBlank() }
            ?: "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    }

    val currentEmbedUrl by rememberUpdatedState(embedUrl)
    val currentRefererBase by rememberUpdatedState(refererBase)
    val currentUserAgent by rememberUpdatedState(defaultUserAgent)
    val currentInitialPositionMs by rememberUpdatedState(initialPositionMs)
    val currentIsFullscreen by rememberUpdatedState(isFullscreen)
    val currentIsInPipMode by rememberUpdatedState(isInPipMode)
    val currentShouldAutoPlay by rememberUpdatedState(shouldAutoPlayOnLoad)
    val currentPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val currentUseCropScale by rememberUpdatedState(useCropScale)
    val currentDirectTouch by rememberUpdatedState(directTouchPassthrough)
    val currentIsResumePending by rememberUpdatedState(isResumePending)
    val currentOnClearPendingResume by rememberUpdatedState(onClearPendingResume)
    val currentOnToggleFullscreen by rememberUpdatedState(onToggleFullscreen)
    val currentOnLoaded by rememberUpdatedState(onLoaded)
    val currentOnPlaybackIntentChanged by rememberUpdatedState(onPlaybackIntentChanged)
    val currentOnIsPlayingChanged by rememberUpdatedState(onIsPlayingChanged)
    val currentOnActiveTick by rememberUpdatedState(onActiveTick)
    val currentOnPersistProgress by rememberUpdatedState(onPersistProgress)
    val currentOnPositionChanged by rememberUpdatedState(onPositionChanged)
    val currentOnExplicitSeek by rememberUpdatedState(onExplicitSeek)
    val currentOnEnded by rememberUpdatedState(onEnded)
    val currentOnFlushTelemetry by rememberUpdatedState(onFlushTelemetry)
    val currentOnPassiveStreamDetected by rememberUpdatedState(onPassiveStreamDetected)
    val currentOnEmbedFailed by rememberUpdatedState(onEmbedFailed)

    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var didTriggerError by remember { mutableStateOf(false) }
    var hasLoaded by remember { mutableStateOf(false) }
    var hasActiveMediaTraffic by remember { mutableStateOf(false) }
    var didAutoTap by remember { mutableStateOf(false) }
    var didInitialSeek by remember { mutableStateOf(false) }
    var didNotifyEndedForLoad by remember { mutableStateOf(false) }
    var lockedResumePositionMs by remember(embedUrl, episodeNumber) { mutableStateOf(initialPositionMs) }
    var renderRecoveryCount by remember(embedUrl, episodeNumber) { mutableIntStateOf(0) }
    var loadGeneration by remember { mutableIntStateOf(0) }
    var primaryProxyVersion by remember { mutableIntStateOf(0) }

    var bridgeState by remember { mutableStateOf(WebVideoBridgeState()) }
    val latestBridgeStateRef = remember { AtomicReference(WebVideoBridgeState()) }
    val currentBridgeState by rememberUpdatedState(bridgeState)
    val currentHasActiveMediaTraffic by rememberUpdatedState(hasActiveMediaTraffic)
    var showControls by remember { mutableStateOf(true) }
    val currentShowControls by rememberUpdatedState(showControls)
    var interactionNonce by remember { mutableIntStateOf(0) }
    val isDisposedRef = remember { AtomicBoolean(false) }
    val lastReportedPosRef = remember { AtomicLong(-1L) }
    val observedMediaHitsRef = remember { AtomicInteger(0) }
    val lastMediaActivityMonoMsRef = remember { AtomicLong(0L) }
    val reportedStartedForLoadRef = remember { AtomicBoolean(false) }
    val activeEmbedUrlRef = remember { AtomicReference(embedUrl) }

    val watchdogTracker = remember { EmbedWatchdogTracker() }
    val bridgeSlot = remember(renderRecoveryCount, embedUrl, episodeNumber) { WebViewBridgeSlot() }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    val allowedOriginRules = remember(refererBase, embedUrl) {
        EmbedNavigationPolicy.buildAllowedOriginRules(refererBase, embedUrl)
    }

    fun registerBridgeForOrigins(targetWebView: WebView, slot: WebViewBridgeSlot, origins: Set<String>) {
        if (slot.isDestroyedRef.get() || slot.isRenderProcessGoneRef.get()) return
        if (origins.isEmpty()) return
        if (slot.listenerAttachedRef.get() && slot.registeredOriginsRef.get() == origins) return

        val messageListener = WebViewCompat.WebMessageListener { _, message, sourceOrigin, isMainFrame, replyProxy ->
            if (isDisposedRef.get() || slot.isDestroyedRef.get() || slot.retiredProxies.contains(replyProxy)) {
                return@WebMessageListener
            }
            val parsed = WebEmbedBridge.parseIncomingMessage(
                rawMessage = message.data,
                sourceOrigin = sourceOrigin.toString(),
            ) ?: return@WebMessageListener

            val basePrefix = currentRefererBase.trimEnd('/')
            val isOuterShell = (isMainFrame && EmbedNavigationPolicy.isSameOriginUrl(sourceOrigin.toString(), basePrefix)) ||
                when (parsed) {
                    is WebEmbedBridge.ParsedBridgeMessage.Hello ->
                        parsed.isTopFrame && EmbedNavigationPolicy.isSameOriginUrl(parsed.frameHref, basePrefix)
                    is WebEmbedBridge.ParsedBridgeMessage.State ->
                        parsed.isTopFrame && !parsed.state.hasVideo &&
                            EmbedNavigationPolicy.isSameOriginUrl(parsed.frameHref, basePrefix)
                }
            if (isOuterShell) {
                return@WebMessageListener
            }

            if (!slot.replyProxies.contains(replyProxy)) {
                slot.replyProxies.add(replyProxy)
            }
            when (parsed) {
                is WebEmbedBridge.ParsedBridgeMessage.Hello -> Unit
                is WebEmbedBridge.ParsedBridgeMessage.State -> {
                    val latestState = latestBridgeStateRef.get()
                    val currentPrimary = slot.primaryVideoProxyRef.get()
                    if (parsed.state.hasVideo) {
                        val shouldPromote = currentPrimary == null ||
                            currentPrimary === replyProxy ||
                            (!latestState.isPlaying && parsed.state.isPlaying) ||
                            (parsed.state.durationSec > latestState.durationSec + 5f)
                        if (shouldPromote) {
                            val changed = currentPrimary !== replyProxy
                            slot.primaryVideoProxyRef.set(replyProxy)
                            if (changed) primaryProxyVersion++
                            latestBridgeStateRef.set(parsed.state)
                            val discreteChanged = latestState.hasVideo != parsed.state.hasVideo ||
                                latestState.isPlaying != parsed.state.isPlaying ||
                                latestState.isPaused != parsed.state.isPaused ||
                                latestState.isWaiting != parsed.state.isWaiting ||
                                latestState.isEnded != parsed.state.isEnded ||
                                latestState.controlsHidden != parsed.state.controlsHidden ||
                                kotlin.math.abs(latestState.durationSec - parsed.state.durationSec) >= 0.5f ||
                                kotlin.math.abs(latestState.playbackRate - parsed.state.playbackRate) >= 0.01f
                            val nearAutoNext = parsed.state.durationSec > 30f &&
                                (parsed.state.durationSec - parsed.state.currentTimeSec) <= 15f
                            if (currentShowControls || discreteChanged || nearAutoNext || changed) {
                                bridgeState = parsed.state
                            }
                            if (parsed.state.isPlaying && reportedStartedForLoadRef.compareAndSet(false, true)) {
                                currentOnLoaded()
                            }
                            val posMs = (parsed.state.currentTimeSec * 1000f).toLong().coerceAtLeast(0L)
                            val durMs = (parsed.state.durationSec * 1000f).toLong().coerceAtLeast(0L)
                            if (parsed.state.isEnded && !didNotifyEndedForLoad && durMs >= ProgressTracker.DEFAULT_MIN_MAIN_CONTENT_DURATION_MS) {
                                didNotifyEndedForLoad = true
                                currentOnEnded(posMs, durMs)
                            }
                            val canReportPos = !currentIsResumePending() &&
                                (parsed.state.currentTimeSec > 0.5f || didInitialSeek || lockedResumePositionMs <= 3_000L)
                            if (canReportPos) {
                                val prev = lastReportedPosRef.get()
                                if (prev < 0L || kotlin.math.abs(posMs - prev) >= 500L) {
                                    lastReportedPosRef.set(posMs)
                                    currentOnPositionChanged(posMs, durMs)
                                }
                            }
                        }
                    } else if (currentPrimary == null || currentPrimary === replyProxy) {
                        latestBridgeStateRef.set(parsed.state)
                        if (currentShowControls || latestState.hasVideo != parsed.state.hasVideo || latestState.isPlaying != parsed.state.isPlaying) {
                            bridgeState = parsed.state
                        }
                    }
                }
            }
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            runCatching {
                WebViewCompat.removeWebMessageListener(targetWebView, WebEmbedBridge.CHANNEL_OBJECT_NAME)
            }
            runCatching {
                WebViewCompat.addWebMessageListener(
                    targetWebView,
                    WebEmbedBridge.CHANNEL_OBJECT_NAME,
                    origins,
                    messageListener,
                )
            }
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching { slot.scriptHandlerRef.getAndSet(null)?.remove() }
            runCatching {
                val handler = WebViewCompat.addDocumentStartJavaScript(
                    targetWebView,
                    WebEmbedBridge.buildDocumentStartScript(),
                    origins,
                )
                slot.scriptHandlerRef.set(handler)
            }
        }

        slot.registeredOriginsRef.set(origins)
        slot.listenerAttachedRef.set(true)
    }

    val webView = remember(renderRecoveryCount, embedUrl, episodeNumber) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(android.graphics.Color.BLACK)
            val targetWebView = this
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(targetWebView, true)
            }
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mediaPlaybackRequiresUserGesture = false
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                loadWithOverviewMode = true
                useWideViewPort = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                userAgentString = defaultUserAgent
            }

            bridgeSlot.registeredOriginsRef.set(emptySet())
            bridgeSlot.listenerAttachedRef.set(false)
            registerBridgeForOrigins(targetWebView, bridgeSlot, allowedOriginRules)

            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?,
                ): Boolean = false

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) return
                    customFullscreenView = view
                    customViewCallback = callback
                    if (!currentIsFullscreen) currentOnToggleFullscreen()
                }

                override fun onHideCustomView() {
                    customViewCallback?.onCustomViewHidden()
                    customFullscreenView = null
                    customViewCallback = null
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val target = request?.url?.toString() ?: return true
                    if (!UrlSecurity.isPublicHttpsUrl(target)) {
                        return true
                    }
                    if (request.isForMainFrame) {
                        val allowedBase = currentRefererBase.trimEnd('/')
                        if (!EmbedNavigationPolicy.isSameOriginOrExactUrl(target, allowedBase, currentEmbedUrl)) {
                            return true
                        }
                    }
                    return false
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    val rawUrl = uri.toString()
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (scheme == "blob" || scheme == "data") {
                        return null
                    }
                    if (!UrlSecurity.isPublicHttpsUrl(rawUrl)) {
                        return WebResourceResponse(
                            "text/plain",
                            "utf-8",
                            403,
                            "Blocked",
                            emptyMap(),
                            ByteArrayInputStream(ByteArray(0)),
                        )
                    }

                    val isMediaTraffic = !currentHasActiveMediaTraffic &&
                        EmbedNavigationPolicy.isObservedMediaTrafficUrl(rawUrl)
                    if (isMediaTraffic) {
                        val hits = observedMediaHitsRef.incrementAndGet()
                        lastMediaActivityMonoMsRef.set(SystemClock.elapsedRealtime())
                        if (hits >= 2) {
                            view?.post {
                                if (!isDisposedRef.get() && !bridgeSlot.isDestroyedRef.get() && activeEmbedUrlRef.get() == currentEmbedUrl) {
                                    hasActiveMediaTraffic = true
                                    if (reportedStartedForLoadRef.compareAndSet(false, true)) {
                                        currentOnLoaded()
                                    }
                                }
                            }
                        }
                    }

                    if (WebEmbedStreamObserver.isPotentialStreamManifestUrl(rawUrl)) {
                        WebEmbedStreamObserver.inspectRequest(
                            request = request,
                            fallbackReferer = currentRefererBase,
                            defaultUserAgent = currentUserAgent,
                        )?.let { observed ->
                            view?.post {
                                if (!isDisposedRef.get() && !bridgeSlot.isDestroyedRef.get() && activeEmbedUrlRef.get() == currentEmbedUrl) {
                                    currentOnPassiveStreamDetected(observed)
                                }
                            }
                        }
                    }
                    return null
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?,
                ) {
                    val code = errorResponse?.statusCode ?: return
                    val reqUrl = request?.url?.toString().orEmpty()
                    val secFetchDest = request?.requestHeaders?.entries
                        ?.firstOrNull { it.key.equals("Sec-Fetch-Dest", ignoreCase = true) }
                        ?.value
                    val shouldFail = EmbedNavigationPolicy.shouldTriggerFailover(
                        isForMainFrame = request?.isForMainFrame == true,
                        requestUrl = reqUrl,
                        currentEmbedUrl = currentEmbedUrl,
                        hasActiveVideo = currentBridgeState.hasVideo || currentHasActiveMediaTraffic,
                        statusCode = code,
                        secFetchDest = secFetchDest,
                    )
                    if (!didTriggerError && shouldFail) {
                        didTriggerError = true
                        currentOnEmbedFailed("Iframe HTTP $code", code)
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    val reqUrl = request?.url?.toString().orEmpty()
                    val desc = error?.description?.toString().orEmpty()
                    val secFetchDest = request?.requestHeaders?.entries
                        ?.firstOrNull { it.key.equals("Sec-Fetch-Dest", ignoreCase = true) }
                        ?.value
                    val shouldFail = EmbedNavigationPolicy.shouldTriggerFailover(
                        isForMainFrame = request?.isForMainFrame == true,
                        requestUrl = reqUrl,
                        currentEmbedUrl = currentEmbedUrl,
                        hasActiveVideo = currentBridgeState.hasVideo || currentHasActiveMediaTraffic,
                        statusCode = null,
                        errorDescription = desc,
                        secFetchDest = secFetchDest,
                    )
                    if (!didTriggerError && shouldFail) {
                        didTriggerError = true
                        val mappedStatus = when (error?.errorCode) {
                            WebViewClient.ERROR_TIMEOUT -> 408
                            WebViewClient.ERROR_HOST_LOOKUP -> 502
                            WebViewClient.ERROR_CONNECT,
                            WebViewClient.ERROR_IO,
                            -> 503
                            WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> 495
                            WebViewClient.ERROR_FILE_NOT_FOUND -> 404
                            else -> 500
                        }
                        currentOnEmbedFailed("Error de red en servidor (${desc.ifBlank { error?.errorCode }})", mappedStatus)
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    handler?.cancel()
                    val reqUrl = error?.url.orEmpty()
                    val isTargetEmbed = reqUrl.isBlank() ||
                        EmbedNavigationPolicy.isExactDocumentUrl(reqUrl, currentEmbedUrl)
                    if (!didTriggerError && isTargetEmbed) {
                        didTriggerError = true
                        currentOnEmbedFailed("Certificado SSL inválido", 495)
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!didTriggerError) {
                        hasLoaded = true
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    bridgeSlot.isRenderProcessGoneRef.set(true)
                    bridgeSlot.isDestroyedRef.set(true)
                    bridgeSlot.retireActiveProxies()
                    bridgeSlot.registeredOriginsRef.set(emptySet())
                    bridgeSlot.listenerAttachedRef.set(false)
                    val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        detail?.didCrash() == true
                    } else {
                        false
                    }
                    val attempt = renderRecoveryCount
                    PlayerLogger.w(
                        "webview_render_gone",
                        mapOf(
                            "didCrash" to didCrash,
                            "attempt" to attempt,
                        ),
                    )
                    // Defer Compose state change until after Chromium unwinds this native callback.
                    mainHandler.post {
                        if (!isDisposedRef.get()) {
                            if (renderRecoveryCount < 2) {
                                renderRecoveryCount++
                            } else if (!didTriggerError) {
                                didTriggerError = true
                                currentOnEmbedFailed("Renderizador WebView detenido", 500)
                            }
                        }
                    }
                    return true
                }
            }
        }
    }

    LaunchedEffect(webView, defaultUserAgent) {
        if (webView.settings.userAgentString != defaultUserAgent) {
            webView.settings.userAgentString = defaultUserAgent
        }
    }

    fun sendBridgeCommand(command: WebEmbedBridge.Command) {
        if (isDisposedRef.get() || bridgeSlot.isDestroyedRef.get() || bridgeSlot.isRenderProcessGoneRef.get()) return
        val json = command.toJsonString()
        val primary = bridgeSlot.primaryVideoProxyRef.get()
        if (primary != null && !bridgeSlot.retiredProxies.contains(primary)) {
            runCatching { primary.postMessage(json) }
        } else if (bridgeSlot.replyProxies.isNotEmpty()) {
            bridgeSlot.replyProxies.forEach { proxy ->
                if (!bridgeSlot.retiredProxies.contains(proxy)) {
                    runCatching { proxy.postMessage(json) }
                }
            }
        } else if (webView.isAttachedToWindow) {
            runCatching {
                webView.evaluateJavascript(WebEmbedBridge.buildEvaluateJsCommand(command), null)
            }
        }
    }

    LaunchedEffect(playbackSpeed, bridgeState.hasVideo, primaryProxyVersion) {
        if (bridgeState.hasVideo) {
            sendBridgeCommand(WebEmbedBridge.Command.SetPlaybackRate(playbackSpeed))
        }
    }

    LaunchedEffect(useCropScale, bridgeState.hasVideo, primaryProxyVersion) {
        if (bridgeState.hasVideo) {
            sendBridgeCommand(WebEmbedBridge.Command.SetObjectFit(useCropScale))
        }
    }

    // H15: Ocultar o restaurar controles nativos del iframe según toque directo.
    LaunchedEffect(directTouchPassthrough, bridgeState.hasVideo, primaryProxyVersion) {
        if (bridgeState.hasVideo) {
            sendBridgeCommand(WebEmbedBridge.Command.SetControlsHidden(!directTouchPassthrough))
        }
    }

    // Recupera el minuto exacto al cambiar de servidor o reanudar episodio (con verificación de reintento)
    LaunchedEffect(embedUrl, loadGeneration, episodeNumber, bridgeState.hasVideo, bridgeState.durationSec) {
        val resumeMs = lockedResumePositionMs
        if (!didInitialSeek && resumeMs > 3_000L && bridgeState.hasVideo && bridgeState.durationSec > 5f) {
            didInitialSeek = true
            val targetSec = (resumeMs / 1000f).coerceAtMost((bridgeState.durationSec - 2f).coerceAtLeast(0f))
            sendBridgeCommand(WebEmbedBridge.Command.SeekTo(targetSec))
            sendBridgeCommand(WebEmbedBridge.Command.SetPlaybackRate(currentPlaybackSpeed))
            sendBridgeCommand(WebEmbedBridge.Command.SetObjectFit(currentUseCropScale))
            sendBridgeCommand(WebEmbedBridge.Command.SetControlsHidden(!currentDirectTouch))
            if (currentShouldAutoPlay && bridgeState.isPaused) {
                sendBridgeCommand(WebEmbedBridge.Command.Play)
            }
            repeat(3) {
                delay(800L)
                if (isDisposedRef.get()) return@LaunchedEffect
                val latest = latestBridgeStateRef.get()
                if (!latest.hasVideo) return@repeat
                if (kotlin.math.abs(latest.currentTimeSec - targetSec) <= 6f || latest.currentTimeSec > 5f) {
                    currentOnClearPendingResume()
                    return@LaunchedEffect
                }
                sendBridgeCommand(WebEmbedBridge.Command.SeekTo(targetSec))
                if (currentShouldAutoPlay && latest.isPaused) {
                    sendBridgeCommand(WebEmbedBridge.Command.Play)
                }
            }
            currentOnClearPendingResume()
        } else if (bridgeState.hasVideo && resumeMs <= 3_000L) {
            currentOnClearPendingResume()
        }
    }

    LaunchedEffect(showControls) {
        if (showControls) {
            bridgeState = latestBridgeStateRef.get()
        }
    }

    val effectiveIsPlaying = bridgeState.isPlaying || (!bridgeState.hasVideo && hasActiveMediaTraffic)
    LaunchedEffect(effectiveIsPlaying) {
        currentOnIsPlayingChanged(effectiveIsPlaying)
    }

    val externalHudConfig = LocalPlayerHudExternalConfig.current
    val externalPanelOpen = externalHudConfig?.externalPanelOpen == true
    LaunchedEffect(externalHudConfig?.onRequestShowHudNonce) {
        if ((externalHudConfig?.onRequestShowHudNonce ?: 0) > 0) {
            showControls = true
            interactionNonce++
        }
    }
    LaunchedEffect(externalHudConfig?.onRequestHideHudNonce) {
        if ((externalHudConfig?.onRequestHideHudNonce ?: 0) > 0) {
            showControls = false
        }
    }
    LaunchedEffect(showControls, externalHudConfig) {
        externalHudConfig?.onHudVisibilityChanged?.invoke(showControls && !externalPanelOpen)
    }

    LaunchedEffect(showControls, bridgeState.isPlaying, interactionNonce, directTouchPassthrough, isLocked, externalPanelOpen) {
        if (showControls && bridgeState.isPlaying && !directTouchPassthrough && !isLocked && !externalPanelOpen) {
            delay(if (externalHudConfig?.dpadMode == true) 4_500L else 3_800L)
            showControls = false
        }
    }

    // H07: Arranque automático respetando paused vs waiting (no re-tocar si ya no está en pausa)
    LaunchedEffect(embedUrl, loadGeneration, hasLoaded, didTriggerError) {
        if (!hasLoaded || didTriggerError || didAutoTap) return@LaunchedEffect
        delay(1_150L)
        val latest = latestBridgeStateRef.get()
        if (!currentShouldAutoPlay) {
            didAutoTap = true
            if (latest.hasVideo && !latest.isPaused) {
                sendBridgeCommand(WebEmbedBridge.Command.Pause)
            }
            return@LaunchedEffect
        }
        if (latest.isPaused && !latest.isWaiting && !currentHasActiveMediaTraffic && !didAutoTap && !directTouchPassthrough) {
            didAutoTap = true
            if (latest.hasVideo) {
                sendBridgeCommand(WebEmbedBridge.Command.Play)
                delay(650L)
            }
            val postPlay = latestBridgeStateRef.get()
            if (postPlay.isPaused && !postPlay.isWaiting && !currentHasActiveMediaTraffic) {
                WebEmbedBridge.dispatchHumanTap(
                    webView = webView,
                    isCancelled = { isDisposedRef.get() || bridgeSlot.isDestroyedRef.get() },
                )
            }
        }
        delay(3_500L)
        val afterWait = latestBridgeStateRef.get()
        if (!didTriggerError &&
            !bridgeSlot.isDestroyedRef.get() &&
            !afterWait.hasVideo &&
            afterWait.isPaused &&
            !afterWait.isWaiting &&
            !currentHasActiveMediaTraffic &&
            !directTouchPassthrough &&
            currentShouldAutoPlay
        ) {
            WebEmbedBridge.dispatchHumanTap(
                webView = webView,
                isCancelled = { isDisposedRef.get() || bridgeSlot.isDestroyedRef.get() },
            )
            sendBridgeCommand(WebEmbedBridge.Command.Sync)
        }
    }

    val currentIsOnlineState by rememberUpdatedState(isOnlineState)
    // H11: Watchdog consciente de ciclo de vida, conectividad y toque directo (detecta timeout y stalled)
    LaunchedEffect(embedUrl, loadGeneration, didTriggerError) {
        if (didTriggerError) return@LaunchedEffect
        watchdogTracker.reset()
        while (!didTriggerError && !isDisposedRef.get()) {
            delay(1_000L)
            val isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            val isOnline = currentIsOnlineState ?: PlayerNetworkMonitor.isOnline(context)
            val latest = latestBridgeStateRef.get()
            val recentMedia = (SystemClock.elapsedRealtime() - lastMediaActivityMonoMsRef.get()) in 0L..16_000L &&
                observedMediaHitsRef.get() >= 2
            val outcome = watchdogTracker.step(
                tickMs = 1_000L,
                isLifecycleStarted = isStarted,
                isOnline = isOnline,
                isDirectTouch = currentDirectTouch,
                hasVideo = latest.hasVideo,
                isPlaying = latest.isPlaying,
                isPaused = latest.isPaused,
                isEnded = latest.isEnded,
                hasActiveMediaTraffic = currentHasActiveMediaTraffic || recentMedia,
                currentTimeSec = latest.currentTimeSec,
            )
            when (outcome) {
                EmbedWatchdogTracker.Outcome.OK -> Unit
                EmbedWatchdogTracker.Outcome.LOAD_TIMEOUT -> {
                    didTriggerError = true
                    currentOnEmbedFailed("Tiempo de espera agotado sin vídeo activo", 408)
                }
                EmbedWatchdogTracker.Outcome.STALLED -> {
                    didTriggerError = true
                    currentOnEmbedFailed("La reproducción se detuvo sin avanzar", 408)
                }
            }
        }
    }

    // Telemetría y guardado periódico solo con vídeo activo reproduciendo
    LaunchedEffect(embedUrl, loadGeneration, hasLoaded, didTriggerError) {
        if (!hasLoaded || didTriggerError) return@LaunchedEffect
        var ticks = 0
        while (true) {
            delay(1_000L)
            val isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            val latest = latestBridgeStateRef.get()
            val activePlayback = (latest.hasVideo && latest.isPlaying && !latest.isPaused) ||
                (!latest.hasVideo && currentHasActiveMediaTraffic && currentShouldAutoPlay)
            if (isStarted && activePlayback) {
                currentOnActiveTick(1_000L, currentPlaybackSpeed)
                ticks++
                if (ticks % 5 == 0 && latest.hasVideo && latest.durationSec > 0f && !currentIsResumePending()) {
                    currentOnPersistProgress(
                        (latest.currentTimeSec * 1000f).toLong(),
                        (latest.durationSec * 1000f).toLong(),
                    )
                }
            }
        }
    }

    // H08: Pausar/silenciar en ON_STOP (no ON_PAUSE para multiventana/diálogos), restaurar en ON_START
    DisposableEffect(lifecycleOwner, webView, bridgeSlot) {
        val observer = LifecycleEventObserver { _, event ->
            if (bridgeSlot.isDestroyedRef.get() || bridgeSlot.isRenderProcessGoneRef.get()) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!currentIsInPipMode) {
                        val latestState = latestBridgeStateRef.get()
                        if (!currentIsResumePending() && latestState.durationSec > 0f && latestState.currentTimeSec > 0f) {
                            currentOnPersistProgress(
                                (latestState.currentTimeSec * 1000f).toLong(),
                                (latestState.durationSec * 1000f).toLong(),
                            )
                        }
                        currentOnFlushTelemetry()
                        sendBridgeCommand(WebEmbedBridge.Command.Pause)
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO)) {
                            runCatching { WebViewCompat.setAudioMuted(webView, true) }
                        }
                        runCatching { webView.onPause() }
                    }
                }
                Lifecycle.Event.ON_START -> {
                    runCatching { webView.onResume() }
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO)) {
                        runCatching { WebViewCompat.setAudioMuted(webView, false) }
                    }
                    sendBridgeCommand(WebEmbedBridge.Command.Sync)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(webView, bridgeSlot, embedUrl, refererBase, episodeNumber, renderRecoveryCount) {
        if (bridgeSlot.isDestroyedRef.get() || bridgeSlot.isRenderProcessGoneRef.get()) return@LaunchedEffect
        runCatching { webView.stopLoading() }
        activeEmbedUrlRef.set(embedUrl)
        loadGeneration++
        didTriggerError = false
        hasLoaded = false
        hasActiveMediaTraffic = false
        didAutoTap = false
        didInitialSeek = false
        didNotifyEndedForLoad = false
        primaryProxyVersion = 0
        lastReportedPosRef.set(-1L)
        observedMediaHitsRef.set(0)
        lastMediaActivityMonoMsRef.set(0L)
        reportedStartedForLoadRef.set(false)
        lockedResumePositionMs = currentInitialPositionMs
        watchdogTracker.reset()
        val resetState = WebVideoBridgeState()
        latestBridgeStateRef.set(resetState)
        bridgeState = resetState
        bridgeSlot.retireActiveProxies()

        val safeEmbedUrl = UrlSecurity.validatePublicHttpsUrl(embedUrl)
        if (safeEmbedUrl == null) {
            didTriggerError = true
            currentOnEmbedFailed("URL de embed no permitida", 400)
            return@LaunchedEffect
        }

        val newOrigins = EmbedNavigationPolicy.buildAllowedOriginRules(refererBase, safeEmbedUrl)
        registerBridgeForOrigins(webView, bridgeSlot, newOrigins)

        val escapedSrc = safeEmbedUrl
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val embedOrigin = EmbedNavigationPolicy.safeOriginPatternFor(safeEmbedUrl)
        val preconnectTags = if (embedOrigin != null) {
            """
              <link rel="dns-prefetch" href="$embedOrigin">
              <link rel="preconnect" href="$embedOrigin" crossorigin>
            """.trimIndent()
        } else {
            ""
        }
        val iframeDocument = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
              $preconnectTags
              <style>
                * { margin: 0; padding: 0; box-sizing: border-box; }
                html, body { width: 100%; height: 100%; background: #000; overflow: hidden; }
                iframe { position: fixed; inset: 0; width: 100%; height: 100%; border: 0; display: block; }
              </style>
            </head>
            <body>
              <iframe
                id="kori-embed-frame"
                src="$escapedSrc"
                allowfullscreen
                webkitallowfullscreen
                mozallowfullscreen
                allow="autoplay; fullscreen; encrypted-media; picture-in-picture; accelerometer; gyroscope"
                referrerpolicy="origin">
              </iframe>
            </body>
            </html>
        """.trimIndent()
        webView.loadDataWithBaseURL(refererBase, iframeDocument, "text/html", "UTF-8", refererBase)
    }

    DisposableEffect(Unit) {
        isDisposedRef.set(false)
        onDispose {
            isDisposedRef.set(true)
            currentOnIsPlayingChanged(false)
        }
    }

    DisposableEffect(webView, bridgeSlot) {
        onDispose {
            val latestState = latestBridgeStateRef.get()
            if (!currentIsResumePending() && latestState.durationSec > 0f && latestState.currentTimeSec > 0f) {
                currentOnPersistProgress(
                    (latestState.currentTimeSec * 1000f).toLong(),
                    (latestState.durationSec * 1000f).toLong(),
                )
            }
            currentOnFlushTelemetry()
            if (!bridgeSlot.isRenderProcessGoneRef.get() && !bridgeSlot.isDestroyedRef.get()) {
                runCatching { customViewCallback?.onCustomViewHidden() }
            }
            customFullscreenView = null
            customViewCallback = null
            // Mark destroyed immediately so no queued callbacks touch this WebView; actual
            // destroy() is scheduled on the main handler (and also triggered via AndroidView.onRelease).
            cleanupAndScheduleDestroyWebView(webView, bridgeSlot)
        }
    }

    val rawPosMs = (bridgeState.currentTimeSec * 1000f).toLong().coerceAtLeast(0L)
    val displayPosMs = if (!bridgeState.hasVideo && initialPositionMs > 0L) initialPositionMs else rawPosMs
    val durationMs = (bridgeState.durationSec * 1000f).toLong().coerceAtLeast(0L)
    val canSeek = bridgeState.hasVideo && bridgeState.durationSec > 0f

    val triggerTogglePlayPause: () -> Unit = {
        val latest = latestBridgeStateRef.get()
        val wantsPlay = latest.isPaused || latest.isEnded || !latest.isPlaying
        currentOnPlaybackIntentChanged(wantsPlay)
        if (!wantsPlay && latest.hasVideo && latest.currentTimeSec > 0f && !currentIsResumePending()) {
            currentOnPersistProgress(
                (latest.currentTimeSec * 1000f).toLong(),
                (latest.durationSec * 1000f).toLong(),
            )
        }
        if (latest.hasVideo) {
            sendBridgeCommand(
                if (wantsPlay) WebEmbedBridge.Command.Play else WebEmbedBridge.Command.Pause,
            )
        } else {
            sendBridgeCommand(WebEmbedBridge.Command.TogglePlay)
        }
        if (wantsPlay) {
            coroutineScope.launch {
                delay(450L)
                val after = latestBridgeStateRef.get()
                if (!isDisposedRef.get() &&
                    !bridgeSlot.isDestroyedRef.get() &&
                    webView.isAttachedToWindow &&
                    after.isPaused &&
                    !after.isWaiting
                ) {
                    WebEmbedBridge.dispatchHumanTap(
                        webView = webView,
                        isCancelled = { isDisposedRef.get() || bridgeSlot.isDestroyedRef.get() },
                    )
                }
            }
        }
    }

    val triggerSeekBySeconds: (Int) -> Unit = { delta ->
        val latest = latestBridgeStateRef.get()
        if (latest.hasVideo && latest.durationSec > 0f) {
            val targetSec = (latest.currentTimeSec + delta.toFloat())
                .coerceIn(0f, latest.durationSec)
            val targetMs = (targetSec * 1000f).toLong()
            val durMs = (latest.durationSec * 1000f).toLong().coerceAtLeast(0L)
            lastReportedPosRef.set(targetMs)
            currentOnClearPendingResume()
            currentOnExplicitSeek(targetMs, durMs)
            sendBridgeCommand(WebEmbedBridge.Command.SeekTo(targetSec))
        }
    }

    val currentOnCanSeekChanged by rememberUpdatedState(onCanSeekChanged)
    val currentOnRegisterPipActions by rememberUpdatedState(onRegisterPipActions)
    val currentOnUnregisterPipActions by rememberUpdatedState(onUnregisterPipActions)
    val currentTogglePlayPause by rememberUpdatedState(triggerTogglePlayPause)
    val currentSeekBySeconds by rememberUpdatedState(triggerSeekBySeconds)
    LaunchedEffect(canSeek) {
        currentOnCanSeekChanged?.invoke(canSeek)
    }
    DisposableEffect(webView) {
        val actions = PipPlaybackActions(
            onTogglePlayPause = { currentTogglePlayPause() },
            onSeekBySeconds = { delta -> currentSeekBySeconds(delta) },
        )
        currentOnRegisterPipActions?.invoke(actions)
        onDispose {
            val unregister = currentOnUnregisterPipActions
            if (unregister != null) {
                unregister(actions)
            } else {
                currentOnRegisterPipActions?.invoke(null)
                currentOnCanSeekChanged?.invoke(false)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // M08: Mantener WebView montado detrás de customFullscreenView para evitar recreación/desync.
        key(webView, bridgeSlot) {
            AndroidView(
                factory = { ctx ->
                    if (bridgeSlot.isDestroyedRef.get() || bridgeSlot.isRenderProcessGoneRef.get()) {
                        FrameLayout(ctx).apply { setBackgroundColor(android.graphics.Color.BLACK) }
                    } else {
                        (webView.parent as? ViewGroup)?.removeView(webView)
                        webView
                    }
                },
                onRelease = { releasedView ->
                    if (releasedView === webView) {
                        cleanupAndScheduleDestroyWebView(webView, bridgeSlot)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        val activeCustomView = customFullscreenView
        if (activeCustomView != null) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        (activeCustomView.parent as? ViewGroup)?.removeView(activeCustomView)
                        addView(
                            activeCustomView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (!LocalSuppressTouchHud.current) {
            PlayerHudOverlay(
            animeTitle = animeTitle,
            episodeNumber = episodeNumber,
            isPlaying = bridgeState.isPlaying || (!bridgeState.hasVideo && hasActiveMediaTraffic),
            isBuffering = !hasLoaded || (!bridgeState.hasVideo && !hasActiveMediaTraffic) || bridgeState.isWaiting,
            currentPositionMs = displayPosMs,
            durationMs = durationMs,
            seekSeconds = seekSeconds,
            playbackSpeed = playbackSpeed,
            useCropScale = useCropScale,
            brightness = brightness,
            volume = volume,
            onVolumeChange = onVolumeChange,
            onReadCurrentVolume = onReadCurrentVolume,
            isFullscreen = isFullscreen,
            isLocked = isLocked,
            isInPipMode = isInPipMode,
            showControls = showControls,
            canSeek = canSeek,
            hasNextEpisode = hasNextEpisode,
            autoNextCancelled = autoNextCancelled,
            onCancelAutoNext = onCancelAutoNext,
            isBridgeDegraded = isBridgeDegraded,
            onToggleControls = {
                showControls = !showControls
                if (showControls) interactionNonce++
            },
            onKeepControlsAlive = { interactionNonce++ },
            onPlayPause = triggerTogglePlayPause,
            onSeekBySeconds = triggerSeekBySeconds,
            onSeekToPositionMs = { targetMs ->
                val latest = latestBridgeStateRef.get()
                if (!latest.hasVideo || latest.durationSec <= 0f) return@PlayerHudOverlay
                val durMs = (latest.durationSec * 1000f).toLong().coerceAtLeast(0L)
                val safeTarget = targetMs.coerceIn(0L, durMs)
                lastReportedPosRef.set(safeTarget)
                currentOnClearPendingResume()
                currentOnExplicitSeek(safeTarget, durMs)
                sendBridgeCommand(WebEmbedBridge.Command.SeekTo(safeTarget / 1000f))
            },
            onBrightnessChange = onBrightnessChange,
            onOpenSpeedSheet = {
                externalHudConfig?.onOpenPanel?.invoke(PlayerModalSheet.SPEED) ?: onOpenSpeedSheet()
            },
            onToggleLock = onToggleLock,
            onOpenEpisodesSheet = {
                externalHudConfig?.onOpenPanel?.invoke(PlayerModalSheet.EPISODES) ?: onOpenEpisodesSheet()
            },
            onOpenAudioServersSheet = {
                externalHudConfig?.onOpenPanel?.invoke(PlayerModalSheet.AUDIO_AND_SERVERS) ?: onOpenAudioServersSheet()
            },
            onToggleAspectRatio = onToggleAspectRatio,
            onToggleFullscreen = {
                if (customFullscreenView != null && isFullscreen) {
                    customViewCallback?.onCustomViewHidden()
                    customFullscreenView = null
                    customViewCallback = null
                }
                onToggleFullscreen()
            },
            onEnterPip = onEnterPip,
            onBack = {
                if (customFullscreenView != null) {
                    customViewCallback?.onCustomViewHidden()
                    customFullscreenView = null
                    customViewCallback = null
                }
                onBack()
            },
            onNextEpisode = onNextEpisode,
            autoPlayNext = autoPlayNext,
                directTouchPassthrough = directTouchPassthrough,
                onToggleDirectTouch = onToggleDirectTouch,
            )
        }
    }
}
