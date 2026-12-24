# Lista de verificación manual (TV física, DeX y horizontal)

Este entorno de compilación no dispone de emulador Android TV ni ADB. Ejecutar estas pruebas en hardware real tras instalar el APK.

## Android TV / Google TV (ej. Kenwood) + mando físico
- [ ] El icono/banner de 320×180 aparece en el launcher de TV (`LEANBACK_LAUNCHER`).
- [ ] El riel lateral izquierdo y las tarjetas superiores quedan dentro del área segura de overscan (`48 dp H / 27 dp V`).
- [ ] **Ajustes** es accesible directamente desde el riel lateral sin pulsación larga.
- [ ] El hero de Inicio muestra el póster 2:3 sin recortes deformados y botones de ancho contenido (`Reproducir`, `Ficha`, `◀/▶`).
- [ ] Todos los controles responden al D-pad y muestran el anillo visual de foco claramente.
- [ ] En Ficha, los bloques de episodios (`1–50`, `51–100`, ...) y el grid de capítulos son alcanzables sin scroll bloqueado.
- [ ] En Buscador, el teclado virtual opcional y el panel lateral de filtros funcionan con mando.
- [ ] En Reproductor: Play/Pause, `-10s/+10s` agrupados (debounce 300 ms), cambio de episodio, servidores y velocidad funcionan con D-pad.
- [ ] Los comentarios no se abren automáticamente y se abren/cierran manualmente con el botón `Comentarios` o tecla `C`.

## Samsung DeX / Escritorio
- [ ] Conectar/desconectar DeX durante la reproducción no reinicia la `Activity` ni pierde la posición.
- [ ] Redimensionar la ventana adapta dinámicamente las columnas (3–6) y no fuerza rotación.
- [ ] Hover de ratón, rueda de scroll y atajos (`Espacio`, `E`, `C`, `Esc`, flechas) funcionan.

## Dispositivos de bajos recursos (1–2 GB RAM)
- [ ] En perfil `TV_LOW`, no hay blur óptico en tiempo real ni animaciones de escala continuas.
- [ ] En `isLowRamDevice`, ExoPlayer aplica límite de pista 720p.
- [ ] Navegar 15–20 min entre pantallas mantiene memoria estable sin cierres por OOM.

## Regresión vertical
- [ ] Con Modo DEX en `Desactivado` o en teléfono vertical, la app conserva exactamente su navegación, aspecto y sección de comentarios habituales.

## Smart DeX — Transición inteligente (10 escenarios)
- [ ] Abrir la app en teléfono vertical carga directamente la interfaz móvil sin pantalla intermedia.
- [ ] Abrir la app directamente en orientación horizontal activa DeX y muestra `Inicio` en escritorio sin pasar por Ajustes.
- [ ] Pulsar `Modo DeX` en Ajustes móvil cambia inmediatamente a DeX mostrando `"Preparando tu espacio"` sin abrir diálogos.
- [ ] Pulsar `Móvil` en el riel lateral de DeX vuelve inmediatamente al modo móvil con animación inversa sin abrir diálogos.
- [ ] Girar el dispositivo durante el uso alterna automáticamente entre móvil y DeX sin reiniciar la `Activity`.
- [ ] Girar el dispositivo a mitad de una transición automática no bloquea ni deja congelada la pantalla de carga.
- [ ] Abrir en Samsung DeX o pantalla externa de escritorio detecta `AUTO_DEX` independientemente de horizontal simple.
- [ ] En Android TV con mando remoto, el perfil `TV_10FT` mantiene overscan, foco D-pad y sin blur pesado.
- [ ] Tras cualquier cambio manual (ida o vuelta), la app aterriza siempre en `Inicio`.
- [ ] No aparecen diálogos de configuración innecesarios al usar el botón de cambio directo.
