package dev.krnlco.arcade

/** Cómo se abre un juego: un núcleo de RetroArch o un emulador por separado. */
sealed interface Emulator { val label: String }

data class RetroArchCore(val core: String, override val label: String) : Emulator

data class Standalone(
    val pkg: String,
    val activity: String,
    /** Nombre del extra donde el emulador espera la ruta del juego. */
    val pathExtra: String,
    override val label: String,
) : Emulator

data class GameSystem(
    val id: String,
    /** Etiqueta corta para la UI: "PS1", "GBA"… */
    val short: String,
    val name: String,
    /** Nombres de carpeta aceptados dentro de ROMs/ (sin importar mayúsculas). */
    val folders: List<String>,
    val exts: Set<String>,
    /** En orden de preferencia: se usa el primero que esté instalado. */
    val emulators: List<Emulator>,
)

private val CART = setOf("zip", "7z")

private val DUCKSTATION = Standalone(
    "com.github.stenzek.duckstation", "com.github.stenzek.duckstation.EmulationActivity", "bootPath", "DuckStation",
)
private val NETHERSX2 = Standalone(
    "xyz.aethersx2.android", "xyz.aethersx2.android.EmulationActivity", "bootPath", "NetherSX2",
)
private val DOLPHIN = Standalone(
    "org.dolphinemu.dolphinemu", "org.dolphinemu.dolphinemu.ui.main.MainActivity", "AutoStartFile", "Dolphin",
)

// EDITA aquí para agregar sistemas o cambiar el emulador preferido.
val SYSTEMS: List<GameSystem> = listOf(
    GameSystem("nes", "NES", "Nintendo Entertainment System", listOf("nes", "famicom", "fc"),
        setOf("nes", "fds", "unf") + CART, listOf(RetroArchCore("mesen", "RetroArch · Mesen"))),
    GameSystem("snes", "SNES", "Super Nintendo", listOf("snes", "sfc", "superfamicom"),
        setOf("sfc", "smc") + CART, listOf(RetroArchCore("snes9x", "RetroArch · Snes9x"))),
    GameSystem("n64", "N64", "Nintendo 64", listOf("n64"),
        setOf("n64", "z64", "v64") + CART, listOf(RetroArchCore("mupen64plus_next_gles3", "RetroArch · Mupen64Plus-Next"))),
    GameSystem("gb", "GB", "Game Boy", listOf("gb"),
        setOf("gb") + CART, listOf(RetroArchCore("gambatte", "RetroArch · Gambatte"))),
    GameSystem("gbc", "GBC", "Game Boy Color", listOf("gbc"),
        setOf("gbc", "gb") + CART, listOf(RetroArchCore("gambatte", "RetroArch · Gambatte"))),
    GameSystem("gba", "GBA", "Game Boy Advance", listOf("gba"),
        setOf("gba") + CART, listOf(RetroArchCore("mgba", "RetroArch · mGBA"))),
    GameSystem("nds", "NDS", "Nintendo DS", listOf("nds"),
        setOf("nds") + CART, listOf(RetroArchCore("melonds", "RetroArch · melonDS"))),
    GameSystem("md", "MD", "Mega Drive / Genesis", listOf("md", "megadrive", "genesis"),
        setOf("md", "gen", "bin", "smd") + CART, listOf(RetroArchCore("genesis_plus_gx", "RetroArch · Genesis Plus GX"))),
    GameSystem("sms", "SMS", "Master System", listOf("sms", "mastersystem"),
        setOf("sms") + CART, listOf(RetroArchCore("genesis_plus_gx", "RetroArch · Genesis Plus GX"))),
    GameSystem("gg", "GG", "Game Gear", listOf("gg", "gamegear"),
        setOf("gg") + CART, listOf(RetroArchCore("genesis_plus_gx", "RetroArch · Genesis Plus GX"))),
    GameSystem("pce", "PCE", "PC Engine / TurboGrafx-16", listOf("pce", "pcengine", "tg16"),
        setOf("pce", "cue", "chd") + CART, listOf(RetroArchCore("mednafen_pce_fast", "RetroArch · Beetle PCE Fast"))),
    GameSystem("psx", "PS1", "PlayStation", listOf("psx", "ps1", "playstation"),
        setOf("cue", "chd", "pbp", "m3u", "iso", "img", "bin"),
        listOf(DUCKSTATION, RetroArchCore("swanstation", "RetroArch · SwanStation"))),
    GameSystem("ps2", "PS2", "PlayStation 2", listOf("ps2"),
        setOf("iso", "chd", "cso", "gz"), listOf(NETHERSX2)),
    GameSystem("psp", "PSP", "PlayStation Portable", listOf("psp"),
        setOf("iso", "cso", "pbp", "chd"), listOf(RetroArchCore("ppsspp", "RetroArch · PPSSPP"))),
    GameSystem("gc", "GC", "GameCube / Wii", listOf("gc", "gamecube", "ngc", "wii"),
        setOf("rvz", "iso", "gcm", "gcz", "ciso", "wbfs", "wia"), listOf(DOLPHIN)),
    GameSystem("dc", "DC", "Dreamcast", listOf("dc", "dreamcast"),
        setOf("chd", "gdi", "cdi", "cue", "m3u"), listOf(RetroArchCore("flycast", "RetroArch · Flycast"))),
)
