package dev.krnlco.arcade

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/** Un juego del catálogo de Homebrew Hub (hh.gbdev.io): homebrew hecho por la comunidad. */
data class HbEntry(
    val slug: String,
    val title: String,
    val developer: String,
    val platform: String,
    val license: String,
    val description: String?,
    val file: String,
    val screenshots: List<String>,
    val tags: List<String>,
    val system: GameSystem,
) {
    fun fileUrl(name: String) = HomebrewHub.base(platform) + "/entries/" + Uri.encode(slug) + "/" + Uri.encode(name)
    val romUrl get() = fileUrl(file)
    val coverUrl get() = screenshots.firstOrNull()?.let { fileUrl(it) }
}

/**
 * Catálogo legal de la Tienda.
 * - Lista: API de Homebrew Hub (hh3.gbdev.io/api/search), solo `typetag=game` (nunca "hackrom").
 * - Archivos: repos públicos de cada base de datos en GitHub.
 * - Regla del proyecto: solo se listan entradas con licencia declarada (ver [allowed]).
 */
object HomebrewHub {
    private const val API = "https://hh3.gbdev.io/api"
    private const val RAW = "https://raw.githubusercontent.com"

    /** Pestañas de la Tienda: null = todo. */
    val PLATFORMS: List<String?> = listOf(null, "GB", "GBC", "GBA", "NES")

    fun base(platform: String) = when (platform.uppercase()) {
        "GBA" -> "$RAW/gbadev-org/games/master"
        "NES" -> "$RAW/nesdev-org/homebrew-db/master"
        else -> "$RAW/gbdev/database/master"
    }

    private fun systemFor(platform: String) = SYSTEMS.firstOrNull { it.id == platform.lowercase() }

    data class Page(val entries: List<HbEntry>, val page: Int, val pageTotal: Int)

    fun fetch(platform: String?, page: Int): Page {
        val url = buildString {
            append("$API/search?typetag=game&results=30&page=$page")
            if (platform != null) append("&platform=$platform")
        }
        val json = JSONObject(Net.text(url))
        val arr = json.optJSONArray("entries") ?: JSONArray()
        val list = (0 until arr.length()).mapNotNull { runCatching { parse(arr.getJSONObject(it)) }.getOrNull() }
        return Page(list, json.optInt("page_current", page), json.optInt("page_total", page))
    }

    private val BLOCKED = Regex("reserved|propriet|unknown|copyright|^none$|^n/?a$", RegexOption.IGNORE_CASE)

    /** Solo homebrew con licencia declarada que permita compartirlo. EDITA aquí la regla si cambia. */
    private fun allowed(license: String) = license.isNotBlank() && !BLOCKED.containsMatchIn(license.trim())

    private fun strings(v: Any?): List<String> = when (v) {
        is JSONArray -> (0 until v.length()).map { v.optString(it) }.filter { it.isNotBlank() }
        is String -> listOf(v).filter { it.isNotBlank() }
        else -> emptyList()
    }

    private fun parse(o: JSONObject): HbEntry? {
        if (o.optString("typetag") != "game") return null
        val platform = o.optString("platform")
        val sys = systemFor(platform) ?: return null
        val license = o.optString("license")
        if (!allowed(license)) return null
        val files = o.optJSONArray("files") ?: return null
        val candidates = (0 until files.length()).map { files.getJSONObject(it) }
            .filter { it.optString("filename").substringAfterLast('.', "").lowercase() in sys.exts }
        val file = (candidates.firstOrNull { it.optBoolean("default") }
            ?: candidates.firstOrNull { it.optBoolean("playable") }
            ?: candidates.firstOrNull())?.optString("filename") ?: return null
        return HbEntry(
            slug = o.optString("slug").ifBlank { return null },
            title = o.optString("title").ifBlank { o.optString("slug") },
            developer = strings(o.opt("developer")).joinToString(", "),
            platform = platform.uppercase(),
            license = license.trim(),
            description = o.optString("description").takeIf { it.isNotBlank() },
            file = file,
            screenshots = strings(o.opt("screenshots")),
            tags = strings(o.opt("tags")),
            system = sys,
        )
    }
}
