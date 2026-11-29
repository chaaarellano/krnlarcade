package dev.krnlco.arcade

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

/**
 * Motor krnl: núcleos libretro que corren dentro de krnl/arcade (con LibretroDroid).
 * Se descargan del servidor oficial de libretro la primera vez y quedan en la memoria de la app.
 * PS2, GameCube, PSP y Dreamcast siguen usando sus emuladores externos.
 */
object Cores {
    // EDITA aquí: qué núcleo usa cada sistema dentro de krnl/arcade (probados con LibretroDroid).
    val INTERNAL = mapOf(
        "nes" to "fceumm",
        "snes" to "snes9x",
        "gb" to "gambatte",
        "gbc" to "gambatte",
        "gba" to "mgba",
        "md" to "genesis_plus_gx",
        "sms" to "genesis_plus_gx",
        "gg" to "genesis_plus_gx",
        "pce" to "mednafen_pce_fast",
        "psx" to "pcsx_rearmed",
        "n64" to "mupen64plus_next_gles3",
        "nds" to "desmume",
    )

    /** Nombre bonito de cada núcleo para la UI. */
    val LABELS = mapOf(
        "fceumm" to "FCEUmm", "snes9x" to "Snes9x", "gambatte" to "Gambatte", "mgba" to "mGBA",
        "genesis_plus_gx" to "Genesis Plus GX", "mednafen_pce_fast" to "Beetle PCE", "pcsx_rearmed" to "PCSX ReARMed",
        "mupen64plus_next_gles3" to "Mupen64Plus", "desmume" to "DeSmuME",
    )

    private fun abi() = Build.SUPPORTED_ABIS.firstOrNull { it in setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86") } ?: "arm64-v8a"
    private fun url(core: String) = "https://buildbot.libretro.com/nightly/android/latest/${abi()}/${core}_libretro_android.so.zip"

    fun coreFor(sys: GameSystem): String? = INTERNAL[sys.id]
    fun all(): List<String> = INTERNAL.values.distinct()

    fun file(ctx: Context, core: String) = File(File(ctx.filesDir, "cores").apply { mkdirs() }, "${core}_libretro_android.so")
    fun installed(ctx: Context, core: String) = file(ctx, core).isFile

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("krnl", Context.MODE_PRIVATE)
    /** Usar el motor krnl cuando el núcleo esté instalado (si no, se usan RetroArch y compañía). */
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("engine_on", true)
    fun setEnabled(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("engine_on", on).apply()

    /** ¿Ya se hizo la instalación inicial automática? */
    fun setupDone(ctx: Context) = prefs(ctx).getBoolean("cores_setup", false)

    /** Núcleo → progreso 0..1 mientras se descarga. */
    val progress = mutableStateMapOf<String, Float>()
    /** Núcleo → mensaje de error. */
    val failed = mutableStateMapOf<String, String>()
    var busy by mutableStateOf(false)
        private set
    /** Sube cada vez que se instala algo, para redibujar. */
    var revision by mutableIntStateOf(0)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Instala los núcleos que falten, uno por uno. */
    fun installMissing(ctx: Context, onDone: (() -> Unit)? = null) {
        if (busy) return
        val app = ctx.applicationContext
        val missing = all().filter { !installed(app, it) }
        if (missing.isEmpty()) { onDone?.invoke(); return }
        busy = true
        scope.launch {
            for (core in missing) {
                failed.remove(core)
                progress[core] = 0f
                try {
                    download(app, core)
                } catch (t: Throwable) {
                    failed[core] = t.message ?: "Error"
                }
                progress.remove(core)
                revision++
            }
            if (failed.isEmpty()) prefs(app).edit().putBoolean("cores_setup", true).apply()
            busy = false
            withContext(Dispatchers.Main) { onDone?.invoke() }
        }
    }

    private fun download(ctx: Context, core: String) {
        val c = Net.open(url(core))
        val out = file(ctx, core)
        val part = File(out.parentFile, out.name + ".part")
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong
            var read = 0L
            ZipInputStream(object : java.io.FilterInputStream(c.inputStream) {
                override fun read(b: ByteArray, off: Int, len: Int): Int =
                    super.read(b, off, len).also { n -> if (n > 0 && total > 0) { read += n; progress[core] = read.toFloat() / total } }
            }).use { zip ->
                var entry = zip.nextEntry
                while (entry != null && !entry.name.endsWith(".so")) entry = zip.nextEntry
                if (entry == null) throw IOException("El paquete no trae el núcleo")
                part.outputStream().use { zip.copyTo(it) }
            }
            if (out.exists()) out.delete()
            if (!part.renameTo(out)) throw IOException("No se pudo guardar")
        } finally {
            part.delete()
            c.disconnect()
        }
    }
}
