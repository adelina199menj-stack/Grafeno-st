# Arquitectura — Modo DEX

## Principio de aislamiento
- Las pantallas verticales existentes no importan `com.example.modo_dex.*`.
- Los únicos puntos de integración con la app anfitriona son:
  - `MainActivity.kt` (invoca `DexEntryPoint`, `DexOrientationManager` y `SmartDexTransitionController` para alternar `DexShell` y la UI móvil compartiendo el mismo `ViewModelStoreOwner`, sin recrear la `Activity`).
  - `SettingsScreen.kt` (fila opcional `Modo DeX` que ejecuta el cambio coordinado de entorno).
  - `PlayerScreen.kt`, `PlayerHudOverlay.kt` y `EmbedIframeWebView.kt` (contrato genérico `PlayerExternalHudState` + `LocalPlayerHudExternalConfig`, sin importar `modo_dex`).
- `DexSideRail.kt` contiene exclusivamente las cuatro rutas primarias (`Inicio`, `Buscar`, `Mi Lista`, `Ajustes`). Se eliminó por completo el botón rápido `Móvil` y `onToggleToMobile`.
- Las preferencias de Modo DEX residen en un DataStore aislado (`dex_mode_preferences`). No existe dependencia alguna con Firebase ni sincronización remota (verificado en `data/remote/`, `firestore.rules` y `firebase-blueprint.json`).

## Perfiles diferenciados y autónomos
1. **Entorno (`DexProfile` + `PlatformCapabilities`):**
   - `TV_10FT`: márgenes de seguridad overscan (48×27 dp), riel de 94 dp, foco D-pad inicial, escala 1.05×, sin hover de ratón.
   - `DEX_DESKTOP`: márgenes 20×14 dp, riel de 80 dp, hover y cursor de mano, teclado virtual oculto automáticamente cuando hay teclado físico, soporte de redimensionado de ventana libre.
   - `LANDSCAPE_COMPACT`: márgenes 14×10 dp, riel de 68 dp, hero compacto, tarjetas adaptadas a altura reducida de teléfono horizontal (~360–430 dp), controles táctiles directos.
2. **Rendimiento autónomo (`DexPerformancePolicy`):**
   - Determinado únicamente por capacidades reales detectables (`isLowRamDevice`, `availableRamBytes`, `memoryClassMb`, `cpuCores`, `supportsRenderEffect`, `refreshRateHz` y `DeviceTier`).
   - Gestiona automáticamente: `allowOpticalBlur`, `allowTransparency`, `allowShadows`, `animationDurationMs`, `allowInfiniteDecorativeMotion`, `imageDecodeScale`, `coilAllowRgb565`, resolución máxima de vídeo y búferes de ExoPlayer.
   - Se eliminó la selección manual de blur/efectos (`effectsMode`) del panel de ajustes y se limpia la clave legada en `DexPreferencesStore`.

## Separación estricta de estados (entorno · orientación · presentación)
Para evitar bucles de activación/desactivación al entrar en pantalla completa del reproductor, el sistema distingue tres dimensiones independientes:
1. **Entorno físico (`PlatformEnvironment`)**: teléfono, Android TV, Samsung DeX / escritorio, pantalla externa o multiventana.
2. **Orientación y propiedad (`DexOrientationManager` + `OrientationLeaseOwner`)**: único dueño autorizado de `Activity.requestedOrientation` (`NONE`, `PLAYER_FULLSCREEN`, `DEX_MODE`). Todas las solicitudes son idempotentes y la liberación de `PLAYER_FULLSCREEN` jamás sobrescribe un lease de `DEX_MODE`.
3. **Presentación del reproductor (`DexPresentationContext`)**: `isPlayerActive`, `isPlayerFullscreen`, `isInPipMode` y `playerOwnsOrientation`. La rotación provocada por pantalla completa o la reproducción activa no activan ni desactivan automáticamente Modo DEX / TV.

## Flujo de resolución (`DexModeResolver`)
1. `FORCE_ON` → Activo (`TV_10FT` en TV, `DEX_DESKTOP` en escritorio/tablet/pantalla externa no compacta, `LANDSCAPE_COMPACT` en teléfono móvil).
2. `FORCE_OFF` → Inactivo (`MobilePortrait`).
3. `autoDetectTv && isTelevision` → `TV_10FT` (`AUTO_TV`).
4. `autoDetectDex && (isDeskMode || (hasExternalDisplay && isWideWindow))` → `DEX_DESKTOP` (`AUTO_DEX`).
5. `presentation.suppressesAutoLandscape` → preserva `currentCommittedMode` (un teléfono móvil en reproductor/pantalla completa permanece en modo móvil adaptado a horizontal; una sesión DeX/Compact activa permanece activa).
6. Coincidencia de `landscapePolicy` → `DEX_DESKTOP` solo en ventanas de clase escritorio/tablet (`widthDp >= 840 && heightDp >= 520` o `sw >= 600dp` en horizontal); de lo contrario `LANDSCAPE_COMPACT` (`AUTO_LANDSCAPE`).
7. Resto → `MobilePortrait`.

## Orientación automática y transiciones (`DexOrientationManager` + `SmartDexTransitionController`)
- `DexOrientationManager` gestiona el lease único de orientación (`NONE`, `PLAYER_FULLSCREEN`, `DEX_MODE`) y expone `StateFlow<DexOrientationState>`.
- Guarda `requestedOrientation` previo antes de solicitar `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` al activar Modo DEX desde vertical en teléfonos portátiles (si `orientationPolicy == AUTO_LANDSCAPE`) o al entrar en pantalla completa móvil.
- Si el usuario activa manualmente Modo DEX mientras `PLAYER_FULLSCREEN` posee la orientación, la propiedad se promueve a `DEX_MODE` para que desmontar el reproductor móvil no revierta el teléfono a vertical.
- Al salir de pantalla completa móvil, `awaitingPlayerPortraitReturn` permanece activo hasta que el sistema confirma el regreso a vertical (con limpieza de seguridad de 900 ms solo tras abandonar el reproductor), evitando parpadeos transitorios hacia Modo DEX.
- `PlayerScreen` delega mediante el callback opcional `onFullscreenOrientationRequest` (sin importar `modo_dex`) y nunca restablece `requestedOrientation` al desmontarse dentro de `DexShell`.
- Nunca fuerza orientación en Android TV, Samsung DeX ni modo multiventana (`isOrientationManagedBySystem`).
- Máquina de estados: `Idle → [AwaitingOrientation] → Exiting → Loading → Entering → Idle`.
  - La fase `AwaitingOrientation` espera estabilización real de ventana (con límite de seguridad de 900 ms ante bloqueo de rotación del sistema) antes de montar el shell horizontal, evitando pantallas mezcladas o parpadeos.
  - Refina automáticamente el perfil objetivo una vez estabilizada la geometría real.
  - Ignora pulsaciones duplicadas y recupera de forma segura ante `ON_STOP`.

## Relaciones de aspecto y `DexWindowMetrics`
- `DexEnvironmentDetector` consulta `WindowManager.currentWindowMetrics` (API 30+) cuando está disponible para soportar ventanas redimensionables de DeX y multiventana.
- `DexShell` calcula `DexWindowMetrics` sobre el **área real de contenido** (descontando overscan, ancho de riel y separación).
- `DexWindowMetrics` determina `gridColumns`, `posterCardWidth`, `heroHeight`, `showHeroSynopsis`, `showHeroPoster`, `filterDrawerWidth`, `sidePanelWidthFraction` y `useStackedLayout` (`< 620 dp`).

## ADRs
- [ADR 001 — Aislamiento por paquete sin módulo Gradle extra](adr/001-aislamiento-sin-modulo-gradle.md)
- [ADR 002 — Perfiles diferenciados TV vs DeX](adr/002-perfiles-tv-vs-dex.md)
- [ADR 003 — Estrategia de foco con Compose BOM 2024.09](adr/003-estrategia-foco-compose-2024.md)
- [ADR 004 — Política de comentarios ocultos en horizontal](adr/004-politica-comentarios-horizontal.md)
- [ADR 005 — Presupuesto de rendimiento para TVs de baja RAM](adr/005-presupuesto-rendimiento-tv.md)
