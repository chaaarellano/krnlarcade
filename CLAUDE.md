# krnl/arcade — launcher para Retroid Pocket 5

Launcher Android propio para handhelds retro (Retroid Pocket 5 primero), con el estilo de krnlco.dev: sobrio, negro, tipografía protagonista.

## Hardware objetivo
- Retroid Pocket 5: Snapdragon 865, Android 13, pantalla 5.5" AMOLED 1920×1080 (16:9).
- Controles: D-pad, A/B/X/Y, L1/R1, L2/R2, Start/Select. Toda la UI se navega con control, sin touch obligatorio.
- Dueño del proyecto: Charlie, desarrolla en Mac.

## Maqueta (fuente de verdad del diseño)
https://claude.ai/artifact/3eUv6PbwsPSJbPuU6HdBzG
Pantallas 1280×720 (escalar a 1920×1080):
1. **Biblioteca**: arte del juego a la izquierda (580 px), a la derecha sistema/año, título, ficha (género, jugadores, tiempo jugado, última vez), descripción, botones Jugar/Favorito/Partidas y lista de recientes. Al mover la selección, todo cambia.
2. **Tienda**: juego destacado arriba; pestañas por fuente (Todo / itch.io / Homebrew Hub / Tu colección); cuadrícula de 6 columnas.
3. **Descargas**: homebrew gratis a la izquierda; tu colección sincronizando desde la Mac a la derecha (progreso, en cola, listo).
4. **Ajustes · Imagen**: perfiles Original / Nítido / CRT y tabla por sistema (resolución interna, proporción, filtro, marco).
Barra superior: logo `krnl/arcade`, tabs, estado, batería. Pie: ayudas de botones.

## Tokens de diseño (tomados de krnlco.dev)
- Fondo `#000`, texto `#fff`, texto secundario `rgba(255,255,255,.55)`, líneas `rgba(255,255,255,.14)`.
- Fondo de matriz de puntos: `radial-gradient(rgba(255,255,255,.16) 1px, transparent 1.3px)` cada 12–14 px.
- Fuentes (Google Fonts, licencia OFL): **Geist** (títulos 500, tracking negativo fuerte), **Geist Mono** (etiquetas 11–12 px, MAYÚSCULAS, tracking 0.72 px, a veces entre `[ corchetes ]`), **Instrument Serif itálica** para la palabra acento de un título.
- Selección = bloque blanco con texto negro. Sin degradados, sin emoji, esquinas rectas.
- Easing: `cubic-bezier(.7,0,.2,1)`.

## Stack propuesto
- Kotlin + Jetpack Compose, app con categoría HOME (launcher) y navegación por teclado/gamepad.
- Lanza emuladores por intents: RetroArch (cores), DuckStation, Dolphin, NetherSX2/AetherSX2, etc.
- Arte y metadatos: ScreenScraper (u otra base) con caché local.
- Perfiles de imagen: escribir configuraciones por sistema (resolución interna, widescreen, shaders, bezels krnl).

## Reglas de contenido (importante)
- La tienda solo usa fuentes legales: homebrew (itch.io, Homebrew Hub) y la **colección propia del usuario** (sus dumps, en su compu o nube).
- Nunca incluir ni enlazar ROMs comerciales.
- Verificar fuente y licencia de cada homebrew antes de listarlo (los de la maqueta son ejemplos).

## Roadmap
1. Limpiar Android del RP5 por ADB desde la Mac (`pm uninstall --user 0`, reversible) con Depuración USB activada.
2. Esqueleto de la app: Biblioteca escaneando ROMs de la microSD + lanzar emulador.
3. Arte y metadatos automáticos.
4. Tienda (catálogos homebrew) y sincronización de la colección propia.
5. Ajustes de imagen por sistema.
6. Empaquetar APK firmado → GitHub Releases (+ Obtainium) y después itch.io.

## Pendientes
- Comprar microSD de 256 GB (A2/U3; Samsung EVO Select o SanDisk Extreme).
- Opcional: probar ROCKNIX (Linux) desde otra microSD; no toca Android.
