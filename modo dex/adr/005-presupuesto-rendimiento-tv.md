# ADR 005 — Presupuesto de rendimiento para TVs de baja RAM

- **Estado:** Aceptado
- **Contexto:** Muchos televisores Android cuentan con 1–2 GB de RAM y GPUs modestas donde el blur óptico en tiempo real, los bitmaps `ARGB_8888` sobredimensionados y el seek continuo provocan jank u OOM.
- **Decisión:** Introducir `DexPerformancePolicy` (`TV_LOW`, `TV_STANDARD`, `DESKTOP_STANDARD`, `DESKTOP_HIGH`) con: blur desactivado en perfiles TV, `RGB_565` y tamaño explícito en Coil, cap `720p` en `isLowRamDevice`, buffers ExoPlayer reducidos y debounce de `300 ms` en seek por D-pad.
- **Consecuencias:** Mayor estabilidad y fluidez en hardware limitado manteniendo la estética translúcida de la app.
