# ADR 002 — Perfiles diferenciados TV vs DeX

- **Estado:** Aceptado
- **Contexto:** Android TV y Samsung DeX comparten pantallas anchas, pero tienen entradas, distancias de visualización y márgenes distintos.
- **Decisión:** Compartir núcleo, foco y componentes, pero separar `TV_10FT` (overscan `48/27 dp`, D-pad, sin hover, escala 10 pies) de `DEX_DESKTOP` (márgenes compactos `20/16 dp`, hover de ratón, atajos de teclado, mayor densidad de columnas) y `LANDSCAPE_COMPACT`.
- **Consecuencias:** Evita tratar un teléfono en horizontal como un televisor y evita desperdiciar área útil en monitores DeX.
