# Auditoría y estabilización del reproductor y comentarios de episodio

## Verificación automática completada el 23-12-2026

### Resultado reejecutado en esta sesión

- Suite dirigida `PlayerCoreLogicTest`: `BUILD SUCCESSFUL`.
- Suite dirigida `PlayerRemediationTest`: `BUILD SUCCESSFUL`.
- Lint Android `lintDebug`: `BUILD SUCCESSFUL`.
- APK debug: generado en `app/build/outputs/apk/debug/app-debug.apk`.
- APK release: no se pudo concluir con esta sesión de Codespaces. El proceso de Gradle perdió el daemon durante `minifyReleaseWithR8` con 2 GB y 3 GB de heap; no se debe presentar el artefacto existente como una compilación release validada en esta ejecución.
- Prueba JVM completa: no se considera validada porque el daemon completo perdió el proceso durante `testDebugUnitTest`; las dos suites dirigidas de reproductor sí terminaron.

- Firebase: proyecto `gen-lang-client-0750337466`, base nombrada `ai-studio-android-platiun-31f4b40f-7cdb-40de-8dd2-c290c2786190`.
- `app/google-services.json`: presente, fuera de Git y válido para `com.aistudio.applet.lpxvef`.
- Reglas e índices: desplegados correctamente en la base nombrada anterior.
- Emulador Firestore: pendiente de nueva ejecución confirmada en esta sesión.
- Suite JVM/Robolectric completa: no validada en una sola ejecución; el daemon terminó inesperadamente.
- Lint Android: `./gradlew :app:lintDebug --console=plain` → `BUILD SUCCESSFUL`.
- APK debug: `app/build/outputs/apk/debug/app-debug.apk`.
- APK release firmado: pendiente de recompilación R8 exitosa en la sesión actual.
- `./gradlew :app:assembleDebug :app:assembleRelease --console=plain` → parcial; debug ensamblado y release no concluido.
- Versión compilada final: `17.4`, `versionCode=165`.
- Verificación manual en móvil, métricas Logcat y checklist físico: pendientes porque este entorno no dispone de dispositivo/emulador conectado.

## 1. Línea base del proyecto

- **Estado de repositorio**: sincronizado con `origin/main`; quedan cambios locales de implementación pendientes de revisión o commit.
- **SDK y toolchain** (`app/build.gradle.kts`, `gradle/libs.versions.toml`):
  - `compileSdk`: `release(36) { minorApiLevel = 1 }`
  - `minSdk`: `24`, `targetSdk`: `36`
  - `AGP`: `9.1.1`, `Kotlin`: `2.4.21`
  - `composeBom`: `2024.09.00` (por lo que se usa `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON`, no `Modifier.keepScreenOn()`)
  - `media3`: `1.11.1` (`media3-exoplayer`, `media3-exoplayer-hls`, `media3-datasource-okhttp`, `media3-ui-compose`; no incluye `media3-session` ni `media3-ui` clásico)
  - `androidx.webkit`: `1.14.0`, `okhttp`: `4.10.0`, `robolectric`: `4.16.1`
  - `namespace`: `com.example`, `applicationId`: `com.aistudio.applet.lpxvef`
- **Firebase en el entorno actual**: `app/google-services.json` está presente y válido para el proyecto real; es una configuración local ignorada por Git.
- **Entorno de ejecución**: Linux en la nube, **sin dispositivo Android ni ADB conectado**. No se ejecutaron pruebas instrumentadas ni mediciones en dispositivo real.

## 2. Discrepancias y hechos verificados frente al diagnóstico previo

1. **H13 (`key(uid)` en `MainActivity.kt`)**: líneas 175 y 197 envuelven `KoriAnimeRoot` en `key(uid)` / `key("guest")`. Al iniciar sesión desde `CommentGuestAuthDialog`, `AppAuthGate` recompone la raíz y recrea `rememberNavController()`, devolviendo al usuario a Home y recreando `EpisodeCommentsViewModel`. Se documenta aquí sin alterar el contrato de autenticación global fuera del alcance autorizado.
2. **Sin `Modifier.keepScreenOn()`**: `composeBom 2024.09.00` no lo expone; se implementó vía `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` en `PlayerScreen.kt`.
3. **Sin `media3-ui` clásico (`SubtitleView`)**: el proyecto usa `media3-ui-compose`; los subtítulos nativos se renderizan mediante `NativeCueSubtitleOverlay` consumiendo `Player.Listener.onCues(CueGroup)`.
4. **Sin `google-services.json` ni `.git`**: impide compilar la suite completa `:app:testDebugUnitTest` porque Gradle compila `FirebaseConfigurationTest.kt` junto con las nuevas pruebas.

## 3. Estado de hallazgos H01–H23

| ID | Estado | Evidencia / Cambio realizado | Pendiente / Riesgo |
| --- | --- | --- | --- |
| H01 | Implementado | `EmbedIframeWebView.kt`: `onSeekBySeconds` y `onSeekToPositionMs` leen `latestBridgeStateRef.get()` y validan `hasVideo && durationSec > 0f`. `PlayerHudOverlay.kt`: expone `canSeek` para deshabilitar seek sin duración real. | Verificar en dispositivo real con iframe sin soporte de seek. |
| H02 | Implementado | `PlaybackFailureClassifier.kt` clasifica `OFFLINE`, `NOT_FOUND_OR_GONE` (404/410), `ACCESS_DENIED_OR_RATE_LIMIT` (401/403/429), `TIMEOUT` (408), `SERVER_ERROR` (5xx), `DECODER_ERROR`. `PlayerScreen.kt`: `DefaultRenderersFactory.setEnableDecoderFallback(true)`, `RETRY_ONCE` con `prepare()`, monitor `PlayerNetworkMonitor` sin penalizar servidores en offline/decoder. | Validar comportamiento real al alternar Wi-Fi/datos. |
| H03 | Implementado | `EmbedIframeWebView.kt`: `WebViewBridgeSlot` aísla `replyProxies`, `retiredProxies`, `primaryVideoProxyRef`, `scriptHandlerRef`, `registeredOriginsRef`, `listenerAttachedRef` por instancia de `WebView`; `AndroidView` envuelto en `key(webView)`; `renderRecoveryCount` reinicia al cambiar `embedUrl`/`episodeNumber`. | Probar recuperación real ante `onRenderProcessGone`. |
| H04 | Implementado | `AutoNextController.kt` + `PlayerViewModel.evaluateAutoNext` / `advanceToNextEpisodeIfAvailable` / `cancelAutoNext`: nunca inventa `episodeNumber + 1` si no existe en `episodes`. `WebEmbedBridge.kt` y `EmbedIframeWebView.kt` manejan `ended` solo para contenido principal (`>= 60s`). | Validar transición automática al final de episodio en iframe y nativo. |
| H05 | Implementado | `ProgressTracker.kt`: guarda `pendingResumeTargetMs` y filtra duraciones pre-roll `< 60_000L` en modo embed y ticks `<= 2s` cuando existe progreso previo `> 3s`. | Verificar con proveedores que muestren pre-roll antes del episodio. |
| H06 | Implementado | `PlayerViewModel.kt`: `episodeNumber` se actualiza de inmediato en `loadEpisode`; `overlaySessionFailures` aplica `failedUrlsThisSession` a listas cacheadas, progresivas y finales; `probedCapturedUrlsThisSession` se limpia al cambiar de servidor o failover; cancelaciones `CancellationException` se relanzan correctamente. | Validar failover rápido en múltiples servidores con fallos consecutivos. |
| H07 | Implementado | `WebEmbedBridge.kt` y `AnimeModels.kt`: campos `isPaused`, `isWaiting`, `isEnded` separados de `isPlaying`. `EmbedIframeWebView.kt`: no re-toca cuando `!isPaused || isWaiting`. `PlayerScreen.kt`: `onPlayPause` nativo usa `exoPlayer.playWhenReady`. Aviso `isBridgeDegraded` cuando faltan `DOCUMENT_START_SCRIPT` o `WEB_MESSAGE_LISTENER`. | Verificar con iframes de lenta inicialización de buffer. |
| H08 | Implementado | `PlayerScreen.kt` y `EmbedIframeWebView.kt`: pausa y persistencia migrados a `ON_STOP` (no `ON_PAUSE`). Nativo hace `stop()` en `ON_STOP` y `prepare()` en `ON_START`. WebView intenta `WebViewCompat.setAudioMuted(webView, true/false)` cuando `MUTE_AUDIO` está soportado. | Validar en multiventana y diálogos de sistema en API 24–36. |
| H09 | Implementado | `PlayerScreen.kt`: `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` solo cuando `isMainPlaybackActivelyPlaying && !isInPipMode`, limpiando al pausar/detener/salir. | Verificar apagado de pantalla en pausa real. |
| H10 | Implementado | `PlaybackSessionTracker.kt`: serialización con `Mutex`, reloj monotónico (`elapsedRealtime`) para intervalos, reloj de pared solo para timestamps, un único INSERT por segmento, y `capturePendingOnClear()` en `onCleared()`. | Validar concurrencia bajo estrés con Room en dispositivo. |
| H11 | Implementado | `PlaybackEngineState.kt` (`EmbedWatchdogTracker`) + `PlayerNetworkMonitor.kt`: el watchdog solo acumula tiempo si `isLifecycleStarted && isOnline && !isDirectTouch && !isEnded`, y detecta tanto timeout de carga como reproducción estancada (`STALLED`). | Validar en redes lentas con reconexiones intermitentes. |
| H12 | Implementado | `EpisodeCommentsViewModel.kt`: `EpisodeDraftStore` aísla `draftText` e `isSpoiler` por `episodeKey`; al editar no contamina el borrador del episodio. | Probado en `EpisodeCommentsLogicTest.kt`. |
| H13 | Implementado | Se eliminó la recreación de `KoriAnimeRoot` mediante `key(uid)` / `key("guest")`; el `NavController` y la ruta activa permanecen al cambiar invitado → usuario autenticado. | Validar el retorno exacto al episodio en dispositivo real. |
| H14 | Parcial / pendiente de propietario | Existe una `NativeModeAllowlist.allowedHosts` configurable y `VideoPreloadManager.kt` mantiene `Cookie` acotado al origen. Falta confirmar por el propietario qué hosts reales están autorizados y que el cambio de captura no restringe providers legítimos. | Completar pruebas MockWebServer de host cruzado y confirmar derechos/hosts antes de ampliar el modo nativo. |
| H15 | Implementado | `WebEmbedBridge.kt`: comando `Command.SetControlsHidden(hidden)` con fallback en `buildEvaluateJsCommand` y limpieza `removeControlMask()`. `EmbedIframeWebView.kt` lo envía al cambiar `directTouchPassthrough` o `primaryProxyVersion`. | Probar en iframes con controles CSS propios / Shadow DOM. |
| H16 | Implementado | `PlayerViewModel.kt`: efectos secundarios de `repository.setActivePlaybackUrl(...)` movidos fuera de `_uiState.update`. `loadEpisode` preserva posición y estado consistente sin condiciones de carrera al cambiar de episodio. | Revisar bajo cambios rápidos de capítulo en dispositivo. |
| H17 | Implementado | `PlayerScreen.kt` ya no llama `viewModel.repository.*` directamente; usa `setPlaybackSessionActive`, `setActivePlaybackUrl`, `createPlaybackDataSourceFactory`. `PlaybackEngineState` define contrato común para motores. | — |
| H18 | Implementado | `PlayerScreen.kt`: `NativeExoPlayerSurface` reutiliza una única instancia de `ExoPlayer` entre streams (`setMediaSource` en `LaunchedEffect(playback.streamUrl, episodeNumber)`), con `stop()` en `ON_STOP` y `release()` garantizado en `onDispose`. | Verificar fugas y memoria de decodificador en cambios rápidos de servidor. |
| H19 | Implementado | `PlayerScreen.kt`: ticker bajo `repeatOnLifecycle(Lifecycle.State.STARTED)` con `rememberUpdatedState(playbackSpeed)` y `SystemClock.elapsedRealtime()`. | Validar fluidez 60 fps en dispositivo. |
| H20 | Implementado | `EpisodeCommentsViewModel.kt`: `buildThreads` en `Dispatchers.Default`; hidratación solo de `authorIds` faltantes con `inFlightProfileIds`; `syncMyLikes` solo para IDs nuevos. `EpisodeCommentsSection.kt`: respuestas planas en `LazyColumn` con `key` y `contentType`, firma compacta en `snapshotFlow`, `repeatOnLifecycle(STARTED)`. `CommentCardItem.kt`: `AnimatedContent` solo para spoilers. | Medir rendimiento de scroll con >100 comentarios en dispositivo real. |
| H21 | Implementado | `PlayerScreen.kt`: `BoxWithConstraints` con diseño de doble panel (`>= 840.dp`), sin forzar orientación landscape en tablets (`sw >= 600.dp`), `movableContentOf` para comentarios y `rememberSaveable` para `activeSheet`. `PlayerViewModel` admite `SavedStateHandle`. | Probar en tablet/foldable y rotación real. |
| H22 | Implementado | `PlayerScreen.kt`: PiP API 31+ con `setAutoEnterEnabled(isMainPlaybackActivelyPlaying)`, `sourceRectHint`, aspect ratio acotado. `NativePlayerSupport.kt` y `PlayerSheetOverlays.kt`: selección de pistas de audio, subtítulos y calidad nativa (`Player.currentTracks`) + `NativeCueSubtitleOverlay`. | `MediaSessionService` (audio en segundo plano) queda fuera de alcance hasta decisión del propietario. |
| H23 | Implementado | `PlayerLogger.kt`: logger estructurado con `redactUrl` y `redactHeaders` (elimina query/fragment, cookies y tokens). `PlayerScreen.kt` conecta `PlaybackStatsListener` con métricas agregadas sin URLs ni cabeceras. | Probado en `PlayerCoreLogicTest.kt`. |

## 4. Estado de hallazgos M01–M26

| ID | Estado | Evidencia / Cambio realizado |
| --- | --- | --- |
| M01 | Implementado | `PlayerScreen.kt`: `BackHandler` intercepta Back cuando `isLocked == true` y muestra aviso; chip de candado permite desbloquear incluso con UI bloqueada. |
| M02 | Implementado | `PlayerHudOverlay.kt`: `PlayerSeekBar` usa `height(48.dp)`, `progressBarRangeInfo` y `setProgress` para accesibilidad. |
| M03 | Implementado | `PlayerHudOverlay.kt`: declaraciones `remember` movidas antes de `if (isInPipMode) return`. |
| M04 | Implementado | `PlayerHudOverlay.kt`: corregida acumulación y reinicio de temporizador en doble toque. |
| M05 | Implementado | `EmbedIframeWebView.kt`: `renderRecoveryCount` y estado del bridge reiniciados al cambiar `embedUrl`/`episodeNumber`. |
| M06 | Implementado | `EmbedIframeWebView.kt`: reporta `isBridgeDegraded` cuando `DOCUMENT_START_SCRIPT` o `WEB_MESSAGE_LISTENER` no están disponibles; `PlayerHudOverlay.kt` ofrece toque directo. |
| M07 | Implementado | `EmbedIframeWebView.kt`: `WebMessageListener` evalúa `isMainFrame` junto con el origen raíz permitido para ignorar el documento wrapper. |
| M08 | Implementado | `EmbedIframeWebView.kt`: `webView` permanece montado detrás de `customFullscreenView` en lugar de desmontarlo con `if/else`. |
| M09 | Implementado | `EmbedIframeWebView.kt`: `LaunchedEffect(webView, defaultUserAgent)` actualiza `userAgentString` si cambia. |
| M10 | Implementado | `EmbedNavigationPolicy.kt`: `classifyMediaTrafficKind` centralizado (`NONE`, `HLS_MANIFEST`, `DASH_MANIFEST`, `PROGRESSIVE_MP4`, `MEDIA_SEGMENT`). `WebEmbedStreamObserver.kt` delega en él. |
| M11 | Implementado | `PlayerSheetOverlays.kt`: elimina episodios ficticios cuando `episodes.isEmpty()`, muestra estado de carga y desplaza `LazyColumn` al `currentEpisodeNumber`. |
| M12 | Implementado | `PlayerSheetOverlays.kt`: claves seguras ante colisiones (`"${ep.number}_$idx"`, `"${entry.source.url}_$idx"`). |
| M13 | Implementado | Eliminado `testTag("player_comments_slot")` duplicado de `PlayerScreen.kt`; permanece únicamente en `EpisodeCommentsSection.kt`. |
| M14 | Implementado | `EpisodeCommentsSection.kt`: usa `CommentBannerPlaybackPolicy.maxConcurrentVideoSlots(...)`. |
| M15 | Implementado | `CommentComposerBar.kt` y `CommentEmojiCatalog.kt`: reemplazan `Build.VERSION.SDK_INT >= S` por `rememberSupportsRealtimeBlur()`. |
| M16 | Implementado | `CommentComposerBar.kt`: preserva `composition` en `TextFieldValue` dentro de `onValueChange`. |
| M17 | Implementado | `EpisodeCommentsViewModel.kt`: serialización de likes por comentario (`Mutex`) y fusión con `pendingLikeStates` frente a `syncMyLikes`. |
| M18 | Implementado | `EpisodeCommentsSection.kt` y `CommentCardItem.kt`: `timeTick` actualizado cada 60 s solo en estado `STARTED`. |
| M19 | Implementado | `CommentCardItem.kt`, `EpisodeCommentsViewModel.kt` y `CommentComposerBar.kt`: responder a una respuesta muestra el autor real (`replyToAuthorLabel`) manteniendo `parentCommentId` raíz por compatibilidad de esquema. |
| M20 | Implementado | `PlayerScreen.kt`: lee `Settings.System.SCREEN_BRIGHTNESS` como fallback si el override de ventana es `-1f`. |
| M21 | Implementado | `PlayerScreen.kt`: en API < 26 no alterna fullscreen desde el botón PiP; muestra aviso informativo. |
| M22 | Implementado | `PlayerScreen.kt`: `clipToBounds()` añadido al viewport de vídeo para modo recorte (`Crop`). |
| M23 | Implementado | `PlayerHudOverlay.kt`: reemplazado `BoxWithConstraints` innecesario por `Box` en `VerticalBrightnessBar`; `rememberUpdatedState` dentro de `pointerInput(enabled)` en `PlayerSeekBar`. |
| M24 | Implementado | `PlayerViewModel.kt`: preserva `savedPositionMs` y protege cambios rápidos de audio/servidor; limpia `probedCapturedUrlsThisSession`. |
| M25 | Implementado | `PlayerViewModel.kt`: aviso explícito al cambiar de iframe a nativo cuando pueden perderse subtítulos externos embebidos. |
| M26 | Implementado | `EmbedIframeWebView.kt`, `PlayerScreen.kt` y `WebEmbedBridge.kt`: marcas de tiempo de actividad/intervalos migradas a `SystemClock.elapsedRealtime()`. |

## 5. Garantías de seguridad preservadas

- Solo HTTPS público (`UrlSecurity.isPublicHttpsUrl` / `validatePublicHttpsUrl`).
- `mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW`.
- `allowFileAccess = false`, `allowContentAccess = false`.
- Popups bloqueados (`onCreateWindow = false`, `javaScriptCanOpenWindowsAutomatically = false`).
- Errores SSL siempre cancelados (`handler?.cancel()`).
- Orígenes restringidos explícitamente (`EmbedNavigationPolicy.buildAllowedOriginRules`), nunca `"*"`.
- `Cookie` acotado estrictamente al mismo esquema/host/puerto en `VideoPreloadManager`.
- Límite de tamaño de mensajes entrantes del bridge (`MAX_BRIDGE_MESSAGE_CHARS = 8_192`).
- Logs sin query strings, fragmentos, cookies ni tokens (`PlayerLogger`).

## 6. Matriz de verificación manual requerida (pendiente de dispositivo/emulador)

| Área | APIs objetivo | Formatos | Redes | Criterio |
| --- | --- | --- | --- | --- |
| Reproducción nativa HLS/MP4 + reutilización ExoPlayer | 24, 28, 31, 34, 36, 37 | Móvil, Tablet, Foldable | Wi-Fi, Lenta, Cambio Wi-Fi↔Datos, Offline | Sin recreación de decodificador, retry único, espera offline sin penalizar servidor. |
| Iframe WebView + recuperación `renderProcessGone` | 24, 28, 31, 34, 36, 37 | Móvil, Tablet | Wi-Fi, Lenta, Offline | Proxies aislados por instancia, `SetControlsHidden` aplicado, watchdog pausa en background/offline. |
| Ciclo de vida (`ON_STOP` / `ON_START`), PiP y `FLAG_KEEP_SCREEN_ON` | 24 (sin PiP), 28, 31+, 36 | Móvil, Foldable | Wi-Fi | Pantalla se apaga en pausa, audio se silencia en `ON_STOP` (salvo PiP), `autoEnterEnabled` solo reproduciendo en API 31+. |
| Doble panel y `movableContentOf` | 31, 34, 36 | Tablet, Foldable | Wi-Fi | Sin pérdida de estado de comentarios ni reinicio de reproducción al desplegar/rotar. |
| Comentarios (>100 hilos, borradores por episodio, likes concurrentes) | 28, 34, 36 | Móvil, Tablet | Wi-Fi, Lenta | Scroll fluido sin saltos, borrador aislado por capítulo, likes consistentes tras sync. |
| Accesibilidad (TalkBack, áreas 48 dp, `progressBarRangeInfo`) | 31, 34, 36 | Móvil | Wi-Fi | Seek bar operable por gestos y TalkBack, Back bloqueado con candado activo. |

## 7. Métricas

No se reportan métricas de arranque, tiempo hasta el primer frame, rebuffering ni consumo de memoria porque **no existe emulador ni dispositivo físico en este entorno**. Una vez disponible un dispositivo, capturar las líneas `event=exo_stats` emitidas por `PlayerLogger` (`rebufferCount`, `rebufferMs`, `droppedFrames`, `joinMs`) antes y después de pruebas reales.

## 8. Decisiones requeridas del propietario

1. **Allowlist de modo nativo (`NativeModeAllowlist.allowedHosts`)**: definir los hosts autorizados para cambiar de iframe a ExoPlayer nativo y confirmar derechos de distribución de las fuentes configuradas.
2. **`app/google-services.json`**: aportar la configuración real para habilitar la compilación y ejecución de `:app:testDebugUnitTest` (bloqueado hoy por `FirebaseConfigurationTest.kt`).
3. **Autenticación desde comentarios (`H13`)**: decidir si `AppAuthGate` debe conservar la ruta de reproducción activa al iniciar sesión en lugar de recrear `KoriAnimeRoot`.
4. **Audio en segundo plano (`MediaSessionService`)**: confirmar si se requiere reproducción con pantalla apagada (implica servicio en primer plano y notificación multimedia).
5. **Soporte DASH (`.mpd`)**: `media3-exoplayer-dash` no está incluido; confirmar si se agregará la dependencia o se mantiene solo HLS/MP4.
6. **`minSdk`**: confirmar si se mantiene en `24`.
