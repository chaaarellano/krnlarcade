package dev.krnlco.arcade

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * Portadas automáticas para la Biblioteca, de libretro-thumbnails (las mismas que usa RetroArch).
 * Solo imágenes de las cajas. Se guardan en ROMs/<sistema>/media/<juego>.png, donde ya las busca el escáner.
 *
 * Cómo encuentra la portada:
 * 1. Lista de nombres oficiales de cada consola (API de GitHub, una vez al mes, en caché).
 * 2. Busca el nombre exacto del archivo y, si no, el mismo título sin región ni etiquetas,
 *    prefiriendo USA, luego World, luego Europa.
 */
object Thumbs {
    private const val RAW = "https://raw.githubusercontent.com/libretro-thumbnails"
    private const val API = "https://api.github.com/repos/libretro-thumbnails"

    private val REPOS = mapOf(
        "nes" to listOf("Nintendo_-_Nintendo_Entertainment_System"),
        "snes" to listOf("Nintendo_-_Super_Nintendo_Entertainment_System"),
        "n64" to listOf("Nintendo_-_Nintendo_64"),
        "gb" to listOf("Nintendo_-_Game_Boy"),
        "gbc" to listOf("Nintendo_-_Game_Boy_Color"),
        "gba" to listOf("Nintendo_-_Game_Boy_Advance"),
        "nds" to listOf("Nintendo_-_Nintendo_DS"),
        "md" to listOf("Sega_-_Mega_Drive_-_Genesis"),
        "sms" to listOf("Sega_-_Master_System_-_Mark_III"),
        "gg" to listOf("Sega_-_Game_Gear"),
        "pce" to listOf("NEC_-_PC_Engine_-_TurboGrafx_16"),
        "psx" to listOf("Sony_-_PlayStation"),
        "ps2" to listOf("Sony_-_PlayStation_2"),
        "psp" to listOf("Sony_-_PlayStation_Portable"),
        "gc" to listOf("Nintendo_-_GameCube", "Nintendo_-_Wii"),
        "dc" to listOf("Sega_-_Dreamcast"),
    )

    /** "Buscando portadas 3/12" mientras trabaja; null si no. */
    var status by mutableStateOf<String?>(null)
        private set

    private var busy = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("krnl", Context.MODE_PRIVATE)

    /** Juegos para los que ya se buscó y no hubo portada (no se vuelve a intentar). */
    private fun misses(ctx: Context) = prefs(ctx).getStringSet("thumb_miss", emptySet())!!.toMutableSet()

    /** Busca portadas para los juegos que no tienen. `onFound` corre en el hilo principal. */
    fun fetchMissing(ctx: Context, games: List<Game>, onFound: () -> Unit) {
        if (busy) return
        val app = ctx.applicationContext
        val missed = misses(app)
        val todo = games.filter { it.art == null && it.path !in missed && REPOS.containsKey(it.system.id) }
        if (todo.isEmpty()) return
        busy = true
        scope.launch {
            var found = 0
            try {
                todo.forEachIndexed { i, g ->
                    status = "Buscando portadas ${i + 1}/${todo.size}"
                    // Error de red: se reintenta la próxima vez. "No hay portada": se recuerda para no insistir.
                    val r = runCatching { fetch(app, g) }
                    if (r.getOrNull() == true) {
                        found++
                        if (found % 4 == 0) main.post { onFound() }
                    } else if (r.isSuccess) {
                        missed += g.path
                        prefs(app).edit().putStringSet("thumb_miss", missed.toSet()).apply()
                    }
                }
            } finally {
                busy = false
                status = null
                if (found > 0) main.post { onFound() }
            }
        }
    }

    /** Vuelve a intentar los que no encontró (por ejemplo, después de renombrar archivos). */
    fun forgetMisses(ctx: Context) = prefs(ctx).edit().remove("thumb_miss").apply()

    private fun fetch(ctx: Context, g: Game): Boolean {
        val rom = File(g.path)
        val base = sanitize(rom.nameWithoutExtension)
        for (repo in REPOS[g.system.id].orEmpty()) {
            val names = index(ctx, repo)
            val name = if (names.isEmpty()) guess(repo, base, g.title) else match(names, base)
            if (name != null) {
                val bytes = Net.bytes(url(repo, name))
                val media = File(rom.parentFile, "media").apply { mkdirs() }
                File(media, rom.nameWithoutExtension + ".png").writeBytes(bytes)
                return true
            }
        }
        return false
    }

    private fun url(repo: String, name: String) = "$RAW/$repo/master/Named_Boxarts/" + Uri.encode(name) + ".png"

    /** libretro reemplaza estos caracteres por "_" en los nombres de archivo. */
    private fun sanitize(s: String) = s.replace(Regex("""[&*/:`<>?\\|"]"""), "_")

    /** Título comparable: sin región/etiquetas, sin "The", solo letras y números. */
    private fun key(s: String): String {
        var t = s.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "").lowercase().trim()
        t = t.replace(Regex(""",\s*the$"""), "").removePrefix("the ")
        return t.filter { it.isLetterOrDigit() }
    }

    private fun match(names: List<String>, base: String): String? {
        if (base in names) return base
        val k = key(base)
        if (k.isEmpty()) return null
        val hits = names.filter { key(it) == k }
        if (hits.isEmpty()) return null
        val disc = Regex("""\(Disc \d\)""").find(base)?.value
        val pool = disc?.let { d -> hits.filter { d in it }.ifEmpty { hits } } ?: hits
        return pool.firstOrNull { "(USA" in it } ?: pool.firstOrNull { "(World" in it } ?: pool.firstOrNull { "(Europe" in it } ?: pool.first()
    }

    /** Sin lista (por ejemplo, sin acceso a la API): prueba nombres probables directamente. */
    private fun guess(repo: String, base: String, title: String): String? {
        val t = sanitize(title)
        for (name in listOf(base, "$t (USA)", "$t (World)", "$t (USA, Europe)", "$t (Europe)", "$t (Japan)").distinct()) {
            val c = Net.open(url(repo, name)).apply { requestMethod = "HEAD" }
            val ok = try { c.responseCode == 200 } finally { c.disconnect() }
            if (ok) return name
        }
        return null
    }

    /** Nombres de portada de una consola, en caché por 30 días. */
    private fun index(ctx: Context, repo: String): List<String> {
        val f = File(ctx.filesDir, "thumbs/$repo.txt")
        val fresh = f.isFile && System.currentTimeMillis() - f.lastModified() < 30L * 24 * 3_600_000
        if (fresh) return f.readLines()
        return runCatching {
            val tree = JSONObject(Net.text("$API/$repo/git/trees/master?recursive=1")).getJSONArray("tree")
            val prefix = "Named_Boxarts/"
            val names = (0 until tree.length()).mapNotNull { i ->
                tree.getJSONObject(i).optString("path").takeIf { it.startsWith(prefix) && it.endsWith(".png") }
                    ?.removePrefix(prefix)?.removeSuffix(".png")
            }
            if (names.isNotEmpty()) { f.parentFile?.mkdirs(); f.writeText(names.joinToString("\n")) }
            names
        }.getOrElse { if (f.isFile) f.readLines() else emptyList() }
    }
}
