# Modo DEX — Grafeno ST

Arquitectura independiente y desacoplada para **Android TV / Google TV**, **Samsung DeX**, **entornos de escritorio** y **horizontal compacto**, manteniendo intacta la experiencia móvil vertical.

## Estructura
- **Código fuente:** `app/src/main/java/com/example/modo_dex/`
  - `core/`: configuración simplificada (`DexModeConfig`), `DexPreferencesStore` (DataStore local aislado), `DexModeResolver`, `SmartDexTransitionController`, contratos y `DexEntryPoint`.
  - `platform/`: `DexEnvironmentDetector` (`WindowMetrics` API 30+, TV, DeX, multiventana y telemetría de memoria/tasa de refresco), `DexOrientationManager` (rotación horizontal automática y restauración), `PlatformCapabilities`, `DexWindowMetrics`.
  - `performance/`: `DexPerformancePolicy` (perfiles autónomos `TV_LOW`, `TV_STANDARD`, `DESKTOP_STANDARD`, `DESKTOP_HIGH`), `DexRenderEffects`, `DexMediaBudget`.
  - `focus/`: `DexFocusModifiers`, `DexFocusMemory`, `DexFocusCoordinator`.
  - `navigation/`: `DexBackCoordinator`, `DexKeyDispatcher`.
  - `ux/`: `DpadSeekDebouncer`, `ControlsAutoHideController`, `CommentsPanelPolicy`.
  - `ui/`: `components/`, `shell/` (`DexSideRail` sin botón Móvil, `DexShell`), `home/`, `collection/`, `detail/`, `settings/`.
  - `search/`: `DexSearchScreen`, `DexSearchKeyboard`, `DexFilterDrawer`.
  - `player/`: `DexPlayerHost`, `DexPlayerSidePanels`.
- **Pruebas unitarias:** `app/src/test/java/com/example/modo_dex/`
- **Documentación y ADRs:** `modo dex/`

## Activación y orientación
- Desde la app vertical: **Ajustes → Modo DeX** (activa y gira automáticamente a horizontal en teléfonos si `Orientación` está en *Horizontal automática*).
- Desde el Modo DEX: riel lateral izquierdo → **Ajustes → Activación** (*Automático* / *Siempre activo* / *Desactivado*). Al desactivar se restaura la orientación previa.
- El rendimiento visual (blur, transparencias, sombras, animaciones, escala de decodificación de imágenes y vídeo) se ajusta automáticamente según las capacidades reales del dispositivo.
