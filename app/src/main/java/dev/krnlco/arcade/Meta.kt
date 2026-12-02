package dev.krnlco.arcade

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

data class GameMeta(
    val year: String? = null,
    val genre: String? = null,
    val developer: String? = null,
    val players: String? = null,
    val description: String? = null,
)

/**
 * Ficha completa (año, género, desarrollador, jugadores y, en PS1/PS2/PSP, descripción)
 * desde libretro-database (GitHub). Se descarga solo para las consolas que tengas,
 * se guarda 60 días y se cruza con tus juegos por su nombre oficial (No-Intro / Redump).
 */
object Meta {
    private const val RAW = "https://raw.githubusercontent.com/libretro/libretro-database/master/metadat"

    private val NAMES = mapOf(
        "nes" to listOf("Nintendo - Nintendo Entertainment System"),
        "snes" to listOf("Nintendo - Super Nintendo Entertainment System"),
        "n64" to listOf("Nintendo - Nintendo 64"),
        "gb" to listOf("Nintendo - Game Boy"),
        "gbc" to listOf("Nintendo - Game Boy Color"),
        "gba" to listOf("Nintendo - Game Boy Advance"),
        "nds" to listOf("Nintendo - Nintendo DS"),
        "md" to listOf("Sega - Mega Drive - Genesis"),
        "sms" to listOf("Sega - Master System - Mark III"),
        "gg" to listOf("Sega - Game Gear"),
        "pce" to listOf("NEC - PC Engine - TurboGrafx 16"),
        "psx" to listOf("Sony - PlayStation"),
        "ps2" to listOf("Sony - PlayStation 2"),
        "psp" to listOf("Sony - PlayStation Portable"),
        "gc" to listOf("Nintendo - GameCube", "Nintendo - Wii"),
        "dc" to listOf("Sega - Dreamcast"),
    )

    /** Consolas con un archivo de metadatos completo (con descripción). */
    private val FULL = setOf("Sony - PlayStation", "Sony - PlayStation 2", "Sony - PlayStation Portable")
    private val FIELDS = listOf("releaseyear", "genre", "developer", "maxusers")

    /** Ruta del juego → su ficha. La UI la lee directo. */
    val byPath = mutableStateMapOf<String, GameMeta>()

    private var busy = false
    /** Juegos ya buscados en esta sesión (con o sin resultado), para no volver a leer las bases. */
    private val tried = mutableSetOf<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun load(ctx: Context, games: List<Game>) {
        if (busy) return
        val todo = games.filter { it.path !in byPath && it.path !in tried && NAMES.containsKey(it.system.id) }
        if (todo.isEmpty()) return
        busy = true
        val app = ctx.applicationContext
        scope.launch {
            try {
                todo.groupBy { it.system.id }.forEach { (sysId, list) ->
                    val db = NAMES[sysId].orEmpty().flatMap { runCatching { table(app, it) }.getOrDefault(emptyList()) }
                    if (db.isEmpty()) return@forEach
                    val exact = db.associateBy { it.first }
                    val byKey = db.groupBy { key(it.first) }
                    tried += list.map { it.path }
                    for (g in list) {
                        val base = File(g.path).nameWithoutExtension
                        val hit = exact[base]?.second ?: pick(byKey[key(base)].orEmpty(), base)
                        if (hit != null) byPath[g.path] = hit
                    }
                }
            } finally {
                busy = false
            }
        }
    }

    private fun pick(hits: List<Pair<String, GameMeta>>, base: String): GameMeta? {
        if (hits.isEmpty()) return null
        val disc = Regex("""\(Disc \d\)""").find(base)?.value
        val pool = disc?.let { d -> hits.filter { d in it.first }.ifEmpty { hits } } ?: hits
        return (pool.firstOrNull { "(USA" in it.first } ?: pool.firstOrNull { "(World" in it.first }
            ?: pool.firstOrNull { "(Europe" in it.first } ?: pool.first()).second
    }

    /** Título comparable: sin región/etiquetas, sin "The", solo letras y números. */
    private fun key(s: String): String {
        var t = s.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "").lowercase().trim()
        t = t.replace(Regex(""",\s*the$"""), "").removePrefix("the ")
        return t.filter { it.isLetterOrDigit() }
    }

    /** (nombre oficial, ficha) de una consola. */
    private fun table(ctx: Context, system: String): List<Pair<String, GameMeta>> {
        if (system in FULL) {
            return parse(dat(ctx, system, null)).mapNotNull { m ->
                val name = m["name"] ?: return@mapNotNull null
                name to GameMeta(m["releaseyear"], m["genre"], m["developer"], m["users"], m["description"])
            }
        }
        // Un archivo por dato, unidos por el nombre del juego ("comment").
        val merged = LinkedHashMap<String, GameMeta>()
        for (field in FIELDS) {
            val rows = runCatching { parse(dat(ctx, system, field)) }.getOrDefault(emptyList())
            for (m in rows) {
                val name = m["comment"] ?: m["name"] ?: continue
                val cur = merged[name] ?: GameMeta()
                merged[name] = when (field) {
                    "releaseyear" -> cur.copy(year = m["releaseyear"])
                    "genre" -> cur.copy(genre = m["genre"])
                    "developer" -> cur.copy(developer = m["developer"])
                    else -> cur.copy(players = m["users"])
                }
            }
        }
        return merged.toList()
    }

    /** Descarga (o lee de caché) un archivo .dat. */
    private fun dat(ctx: Context, system: String, field: String?): List<String> {
        val f = File(ctx.filesDir, "meta/${field ?: "full"}/$system.dat")
        val fresh = f.isFile && System.currentTimeMillis() - f.lastModified() < 60L * 24 * 3_600_000
        if (!fresh) {
            runCatching {
                val path = (if (field != null) "$field/" else "") + Uri.encode(system) + ".dat"
                val text = Net.text("$RAW/$path")
                f.parentFile?.mkdirs()
                f.writeText(text)
            }
        }
        return if (f.isFile) f.readLines() else emptyList()
    }

    /** Lector mínimo del formato clrmamepro: bloques `game ( clave "valor" ... )`. */
    private fun parse(lines: List<String>): List<Map<String, String>> {
        val out = mutableListOf<Map<String, String>>()
        var cur: MutableMap<String, String>? = null
        var depth = 0
        val kv = Regex("""^\s*(\w+)\s+"(.*)"\s*$""")
        for (raw in lines) {
            val line = raw.trim()
            if (cur == null) {
                if (line.startsWith("game (") || line == "game (") { cur = mutableMapOf(); depth = 1 }
                continue
            }
            when {
                line == ")" -> { depth--; if (depth == 0) { out += cur; cur = null } }
                line.endsWith("(") -> depth++
                depth == 1 -> {
                    val m = kv.find(line)
                    if (m != null) cur[m.groupValues[1]] = m.groupValues[2]
                }
            }
        }
        return out
    }
}
