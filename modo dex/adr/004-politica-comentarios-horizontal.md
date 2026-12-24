# ADR 004 — Política de comentarios ocultos en horizontal

- **Estado:** Aceptado
- **Contexto:** `PlayerScreen` abría el panel lateral de comentarios automáticamente cuando `maxWidth >= 840.dp`, ocupando el 38 % del ancho e instanciando listeners de Firestore durante la reproducción en TV/DeX.
- **Decisión:** En Modo DEX, `CommentsPanelPolicy.shouldAutoOpenTwoPane()` devuelve siempre `false`. `EpisodeCommentsSection` y su `ViewModel` solo se componen si el usuario abre manualmente el panel `Comentarios` (botón del HUD o tecla `C`).
- **Consecuencias:** Reproducción a pantalla completa desde el primer instante, menor uso de RAM/red y comentarios aún disponibles bajo demanda.
