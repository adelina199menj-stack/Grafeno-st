# ADR 003 — Estrategia de foco con Compose BOM 2024.09.00

- **Estado:** Aceptado
- **Contexto:** El proyecto fija `composeBom = 2024.09.00` y no incluye `tv-material`/`tv-foundation`. Subir el BOM podría introducir cambios no deseados en la UI vertical.
- **Decisión:** Encapsular foco, hover y restauración en `modo_dex/focus/` usando APIs estables (`FocusRequester`, `focusProperties`, `onFocusChanged`, `clickable` sin duplicar nodos `focusable`).
- **Consecuencias:** Cero regresiones en vertical, cero dependencias adicionales y foco predecible con mando y ratón.
