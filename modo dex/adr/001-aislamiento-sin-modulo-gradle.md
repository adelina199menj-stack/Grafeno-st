# ADR 001 — Aislamiento por paquete sin módulo Gradle extra

- **Estado:** Aceptado
- **Contexto:** La app utiliza AGP 9.1.1, Kotlin 2.4.21 y un único módulo `:app`. Añadir un segundo módulo Gradle en v1 aumentaría complejidad de compilación, recursos compartidos y configuración R8 sin beneficio inmediato.
- **Decisión:** Aislar toda la lógica de Modo DEX en `app/src/main/java/com/example/modo_dex/` y su documentación en `modo dex/`, manteniendo una frontera unidireccional (`MainActivity`, `SettingsScreen` y hook genérico en `PlayerScreen`).
- **Consecuencias:** Compilación rápida y bajo acoplamiento. Si en el futuro el tamaño del equipo lo justifica, el paquete puede promoverse a un módulo `:modo-dex`.
