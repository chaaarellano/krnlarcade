package dev.krnlco.arcade

import android.content.Context
import android.os.Environment
import java.io.File

enum class Profile(val id: String, val label: String, val desc: String, val scale: String, val filter: String) {
    ORIGINAL("original", "Original", "Píxel exacto, escala entera. Para puristas.", "Entera", "Ninguno"),
    NITIDO("nitido", "Nítido", "Llena la pantalla sin perder nitidez.", "Llenar", "Sharp bilinear"),
    CRT("crt", "CRT", "Líneas de barrido y brillo de tele vieja.", "Entera", "CRT krnl");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/**
 * Perfiles de imagen para los juegos que abren en RetroArch.
 *
 * Cuando están activos, krnl/arcade le pasa a RetroArch su propio archivo de configuración
 * (/krnl/retroarch/retroarch.cfg en la memoria interna) y antes de cada juego reescribe solo
 * las claves de imagen. Todo lo demás que el usuario cambie dentro de RetroArch se respeta.
 * Apagados (por defecto), RetroArch usa su configuración de siempre.
 *
 * DuckStation, NetherSX2 y Dolphin guardan su configuración en su propia carpeta privada,
 * así que sus ajustes de imagen se cambian dentro de cada emulador.
 */
object ImageProfiles {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("krnl", Context.MODE_PRIVATE)

    fun isOn(ctx: Context) = prefs(ctx).getBoolean("img_on", false)
    fun setOn(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("img_on", on).apply()

    fun global(ctx: Context) = Profile.of(prefs(ctx).getString("img_global", null)) ?: Profile.ORIGINAL
    fun setGlobal(ctx: Context, p: Profile) = prefs(ctx).edit().putString("img_global", p.id).apply()

    /** Perfil propio de un sistema, o null si usa el general. */
    fun override(ctx: Context, sys: GameSystem) = Profile.of(prefs(ctx).getString("img:${sys.id}", null))
    fun setOverride(ctx: Context, sys: GameSystem, p: Profile?) = prefs(ctx).edit().apply {
        if (p == null) remove("img:${sys.id}") else putString("img:${sys.id}", p.id)
    }.apply()

    fun effective(ctx: Context, sys: GameSystem) = override(ctx, sys) ?: global(ctx)

    /** Marco krnl alrededor del juego (motor krnl). Prendido por defecto. */
    fun bezel(ctx: Context) = prefs(ctx).getBoolean("bezel_on", true)
    fun setBezel(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("bezel_on", on).apply()

    /** Proporción de la pantalla de cada consola (ancho / alto) para dibujar el marco. */
    fun aspect(sys: GameSystem): Float = when (sys.id) {
        "gba" -> 3f / 2f
        "gb", "gbc", "gg" -> 10f / 9f
        "nds" -> 0f // dos pantallas: sin marco
        else -> 4f / 3f
    }

    private fun dir() = File(Environment.getExternalStorageDirectory(), "krnl/retroarch")

    /** Ruta del archivo de configuración para RetroArch, o null si los perfiles están apagados. */
    fun configFor(ctx: Context, sys: GameSystem): String? {
        if (!isOn(ctx)) return null
        return runCatching {
            val d = dir()
            val shaders = File(d, "shaders").apply { mkdirs() }
            writeShaders(ctx, shaders)
            val cfg = File(d, "retroarch.cfg")
            merge(cfg, keys(effective(ctx, sys), shaders))
            cfg.absolutePath
        }.getOrNull()
    }

    private fun writeShaders(ctx: Context, dir: File) {
        for ((name, linear) in listOf("krnl-nitido" to true, "krnl-crt" to false)) {
            val glsl = ctx.assets.open("shaders/$name.glsl").use { it.readBytes() }
            File(dir, "$name.glsl").writeBytes(glsl)
            File(dir, "$name.glslp").writeText(
                "shaders = 1\nshader0 = $name.glsl\nfilter_linear0 = $linear\nscale_type0 = viewport\n",
            )
        }
    }

    private fun keys(p: Profile, shaders: File): Map<String, String> {
        val common = mapOf(
            "video_shader_dir" to shaders.absolutePath,
            "video_aspect_ratio_auto" to "true",
            "video_smooth" to "false",
        )
        return common + when (p) {
            Profile.ORIGINAL -> mapOf(
                "video_scale_integer" to "true",
                "video_shader_enable" to "false",
            )
            Profile.NITIDO -> mapOf(
                "video_scale_integer" to "false",
                "video_shader_enable" to "true",
                "video_shader" to File(shaders, "krnl-nitido.glslp").absolutePath,
                "video_driver" to "gl",
            )
            Profile.CRT -> mapOf(
                "video_scale_integer" to "true",
                "video_shader_enable" to "true",
                "video_shader" to File(shaders, "krnl-crt.glslp").absolutePath,
                "video_driver" to "gl",
            )
        }
    }

    /** Reescribe solo nuestras claves en el .cfg y deja todas las demás como estén. */
    private fun merge(cfg: File, keys: Map<String, String>) {
        val lines = if (cfg.exists()) cfg.readLines() else emptyList()
        val seen = mutableSetOf<String>()
        val out = lines.map { line ->
            val k = line.substringBefore('=').trim()
            if (k in keys) { seen += k; "$k = \"${keys[k]}\"" } else line
        }.toMutableList()
        keys.filterKeys { it !in seen }.forEach { (k, v) -> out += "$k = \"$v\"" }
        cfg.parentFile?.mkdirs()
        cfg.writeText(out.joinToString("\n") + "\n")
    }
}
