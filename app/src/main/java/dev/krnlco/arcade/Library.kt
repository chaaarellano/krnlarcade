package dev.krnlco.arcade

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import java.io.File

data class Game(
    val path: String,
    val title: String,
    val file: String,
    val ext: String,
    val system: GameSystem,
    /** Portada local: ROMs/<sistema>/media/<juego>.png|jpg (la Tienda la guarda al descargar). */
    val art: String? = null,
)

/** Busca juegos en ROMs/<sistema>/ de la memoria interna y de cada microSD. */
object Scanner {

    fun romRoots(ctx: Context): List<File> {
        val sm = ctx.getSystemService(StorageManager::class.java)
        // microSD primero: todo lo que se guarda (descargas, Wi-Fi, BIOS, partidas) va a la primera carpeta ROMs.
        // La memoria interna queda después; sus juegos se siguen leyendo igual.
        val volumes = sm.storageVolumes.sortedByDescending { it.isRemovable }.mapNotNull { it.directory } +
            Environment.getExternalStorageDirectory()
        return volumes.distinctBy { it.absolutePath }.flatMap { base ->
            base.listFiles()?.filter { it.isDirectory && it.name.equals("roms", ignoreCase = true) }.orEmpty()
        }
    }

    /**
     * Crea ROMs/ con una carpeta por sistema, para que nadie tenga que hacerlas a mano.
     * Si ya existe una carpeta ROMs, solo agrega las de sistemas que falten.
     * Si no existe, la crea en la microSD (o en la memoria interna si no hay microSD).
     */
    fun ensureFolders(ctx: Context): File? {
        val root = romRoots(ctx).firstOrNull() ?: run {
            val sm = ctx.getSystemService(StorageManager::class.java)
            val base = sm.storageVolumes.firstOrNull { it.isRemovable && it.directory != null }?.directory
                ?: Environment.getExternalStorageDirectory()
            File(base, "ROMs")
        }
        if (!root.isDirectory && !root.mkdirs()) return null
        val existing = root.listFiles()?.filter { it.isDirectory }?.map { it.name.lowercase() }.orEmpty().toSet()
        for (sys in SYSTEMS) {
            if (sys.folders.none { it in existing }) File(root, sys.folders.first()).mkdirs()
        }
        val readme = File(root, "LEEME.txt")
        if (!readme.exists()) runCatching {
            readme.writeText(
                "krnl/arcade\n\n" +
                    "Pon tus juegos en la carpeta de cada sistema (solo homebrew o tus propias copias).\n" +
                    "Luego, en krnl/arcade, presiona SELECT para buscarlos.\n\n" +
                    SYSTEMS.joinToString("\n") { "${it.folders.first().padEnd(6)} ${it.name}" } + "\n",
            )
        }
        return root
    }

    /** Carpeta de un sistema dentro de ROMs/ (la crea si hace falta). */
    fun systemDir(ctx: Context, sys: GameSystem): File {
        val root = ensureFolders(ctx) ?: throw java.io.IOException("No se pudo crear la carpeta ROMs")
        return root.listFiles()?.firstOrNull { d -> d.isDirectory && sys.folders.any { it.equals(d.name, ignoreCase = true) } }
            ?: File(root, sys.folders.first()).also { it.mkdirs() }
    }

    fun scan(ctx: Context): List<Game> {
        runCatching { ensureFolders(ctx) }
        val games = mutableListOf<Game>()
        for (root in romRoots(ctx)) {
            val dirs = root.listFiles()?.filter { it.isDirectory }.orEmpty()
            for (dir in dirs) {
                val sys = SYSTEMS.firstOrNull { s -> s.folders.any { it.equals(dir.name, ignoreCase = true) } } ?: continue
                walk(dir, sys, 0, games)
            }
        }
        return games.distinctBy { it.path }.sortedBy { it.title.lowercase() }
    }

    private fun walk(dir: File, sys: GameSystem, depth: Int, out: MutableList<Game>) {
        val files = dir.listFiles()?.filter { !it.name.startsWith(".") }.orEmpty()
        val names = files.map { it.name.lowercase() }
        val hasM3u = names.any { it.endsWith(".m3u") }
        val hasCue = names.any { it.endsWith(".cue") || it.endsWith(".gdi") }
        for (f in files) {
            if (f.isDirectory) {
                if (depth < 2 && f.name.lowercase() !in SKIP_DIRS) walk(f, sys, depth + 1, out)
                continue
            }
            val ext = f.extension.lowercase()
            if (ext !in sys.exts) continue
            // Archivos de BIOS que alguien dejó entre los juegos: no son juegos.
            if (BIOS_NAME.containsMatchIn(f.name)) continue
            // Juegos de varios discos: si hay .m3u se muestra solo esa lista; si hay .cue, se ocultan sus .bin.
            if (hasM3u && ext in setOf("cue", "chd", "iso", "bin", "img")) continue
            if (hasCue && ext in setOf("bin", "img") && sys.id in setOf("psx", "pce", "dc")) continue
            val art = listOf("png", "jpg", "jpeg").map { File(dir, "media/${f.nameWithoutExtension}.$it") }.firstOrNull { it.isFile }
            out += Game(f.absolutePath, cleanTitle(f.nameWithoutExtension), f.name, ext, sys, art?.absolutePath)
        }
    }

    private val BIOS_NAME = Regex("""bios|^scph""", RegexOption.IGNORE_CASE)

    private val SKIP_DIRS = setOf("media", "images", "covers", "bios", "saves", "states", "manuals", "videos")

    /** "Mi Juego (USA) [!]" → "Mi Juego" */
    fun cleanTitle(name: String): String =
        name.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "")
            .replace('_', ' ')
            .trim()
            .ifEmpty { name }
}

/** Favoritos, tiempo jugado y última vez, guardados en el dispositivo. */
class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("krnl", Context.MODE_PRIVATE)

    fun favorites(): Set<String> = p.getStringSet("fav", emptySet())!!.toSet()

    fun toggleFavorite(path: String) {
        val s = favorites().toMutableSet()
        if (!s.add(path)) s.remove(path)
        p.edit().putStringSet("fav", s).apply()
    }

    fun playtime(path: String): Long = p.getLong("t:$path", 0)
    fun lastPlayed(path: String): Long = p.getLong("l:$path", 0)

    /** Se llama justo antes de abrir el emulador. */
    fun begin(path: String) {
        val now = System.currentTimeMillis()
        p.edit().putString("pend", path).putLong("pendAt", now).putLong("l:$path", now).apply()
    }

    /** Se llama cuando el launcher vuelve al frente: cierra la sesión de juego y suma el tiempo. */
    fun finishPending() {
        val path = p.getString("pend", null) ?: return
        val elapsed = (System.currentTimeMillis() - p.getLong("pendAt", 0)).coerceIn(0, 12 * 3_600_000L)
        p.edit().putLong("t:$path", playtime(path) + elapsed).remove("pend").remove("pendAt").apply()
    }
}
