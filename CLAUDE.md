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
1. Limpiar Android del RP5 por ADB desde la Mac (`pm uninstall --user 0`, reversible) con Depuración USB activada. *(pendiente: falta la lista de paquetes del usuario)*
2. ✅ Esqueleto: Biblioteca escaneando ROMs + lanzar emulador; launcher HOME; crea `ROMs/<sistema>/` sola.
3. Arte y metadatos automáticos. ✅ Portadas: `Thumbs.kt` busca en libretro-thumbnails (GitHub) y guarda en `ROMs/<sistema>/media/`. Pendiente: año, género y descripción.
4. Tienda: ✅ Homebrew Hub (GB/GBC/GBA/NES, solo `typetag=game` con licencia declarada) + Descargas. Pendiente: itch.io y sincronización de la colección desde la Mac.
5. ✅ Ajustes de imagen (Original/Nítido/CRT) para RetroArch vía `CONFIGFILE` propio + shaders krnl. Apagado por defecto. Falta probarlo en el RP5.
6. ✅ Tu colección: la consola recibe juegos por Wi-Fi (servidor local + PIN, página `assets/transfer.html`).
7. 🚧 Motor krnl: LibretroDroid 0.14.0 (GPL-3.0) corre los núcleos dentro de la app (`GameActivity`, menú `GameMenuActivity`). Núcleos de buildbot.libretro.com en `filesDir/cores`, instalación inicial automática. PS2/GC/PSP/DC siguen externos. Falta probar en el RP5.
8. ✅ Actualizar por Wi-Fi: la página acepta `.apk` (krnl/arcade u otras apps) → `Installer.kt` (PackageInstaller, Android pide confirmar).
9. ✅ Pantalla de bloqueo krnl (`Lock.kt`): servicio que escucha SCREEN_OFF y abre `LockActivity` encima del bloqueo; requiere "Mostrar sobre otras apps". Apagada por defecto (Ajustes → Sistema).
10. ✅ Releases: cada push a `main` publica `krnl-arcade.apk` en GitHub Releases (tag `v0.2.<commits>`), firmado con la llave privada de krnlco (secretos `KRNL_*`; respaldo del .p12 en el iCloud de Charlie). Repo público. krnlco.dev/proyectos/krnl-arcade enlaza a la última.
11. ✅ Actualizador dentro de la app (`Updater.kt`): revisa Releases al abrir; Ajustes → Sistema → Y.
12. ✅ Ficha completa (`Meta.kt`): año, género, desarrollador, jugadores; descripción en PS1/PS2/PSP (libretro-database).
13. ✅ Switch vía Eden (externo): `ROMs/switch` (.nsp .xci .nca .nro .nso); el juego se pasa como content:// (FileProvider `${applicationId}.files`) con acción `android.nfc.action.TECH_DISCOVERED`, igual que ES-DE. prod.keys/firmware: de la Switch propia del usuario, se configuran dentro de Eden (no ayudar a conseguirlos de otro lado). Sin portadas/ficha (libretro no tiene Switch).
14. Pendiente: limpiar Android por ADB, itch.io, sincronizar partidas.

## Flujo de trabajo
- Rama de trabajo `app-biblioteca` (compila APK de prueba). Pasar a `main` = versión pública nueva.
- Desde la sesión en la nube no se pueden empujar tags ni cambiar ajustes del repo; por eso el release se dispara con push a `main`.

## Licencia
krnl/arcade es GPL-3.0 (por LibretroDroid). Si se distribuye, el código debe publicarse. Donaciones: `DONATE_URL` en `ui/SettingsScreen.kt`.

## Cómo está hecho
- Builds: GitHub Actions compila el APK en cada push (`.github/workflows/apk.yml`), versión `0.1.<run>`.
- Escala: la UI se diseña en px de la maqueta (1280×720); el texto se agranda en `ui/Theme.kt` (`MONO_SCALE`, `BODY_SCALE`, `TITLE_SCALE`).
- Pestañas: Biblioteca · Tienda · Descargas · Ajustes · Apps (L2/R2). Apps incluye acceso a Ajustes de Android y a Pantalla de inicio.

## Pendientes
- Comprar microSD de 256 GB (A2/U3; Samsung EVO Select o SanDisk Extreme).
- Opcional: probar ROCKNIX (Linux) desde otra microSD; no toca Android.
