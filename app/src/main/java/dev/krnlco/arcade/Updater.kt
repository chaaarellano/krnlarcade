package dev.krnlco.arcade

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Actualizador dentro de la app: revisa la última versión oficial en GitHub Releases
 * (chaaarellano/krnlarcade), la baja y la instala. Android pide confirmar.
 * Versión: tag v0.2.<build>; la app instalada tiene versionCode = build + 1.
 */
object Updater {
    private const val API = "https://api.github.com/repos/chaaarellano/krnlarcade/releases/latest"

    data class Release(val name: String, val build: Int, val url: String, val size: Long)

    /** Versión nueva disponible (null si ya tienes la última o no se ha revisado). */
    var available by mutableStateOf<Release?>(null)
        private set
    /** Texto de estado para Ajustes → Sistema. */
    var status by mutableStateOf<String?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    /** 0..1 mientras descarga. */
    var progress by mutableStateOf<Float?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun currentBuild() = BuildConfig.VERSION_CODE - 1

    fun check() {
        if (checking || progress != null) return
        checking = true
        scope.launch {
            try {
                val o = JSONObject(Net.text(API))
                val tag = o.optString("tag_name")
                val build = tag.substringAfterLast('.').toIntOrNull() ?: throw IOException("Versión sin número")
                val assets = o.optJSONArray("assets")
                val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
                    .firstOrNull { it.optString("name") == "krnl-arcade.apk" } ?: throw IOException("La versión no trae APK")
                val rel = Release(tag.removePrefix("v"), build, apk.optString("browser_download_url"), apk.optLong("size"))
                if (build > currentBuild()) {
                    available = rel
                    status = "Nueva versión ${rel.name} · presiona Y para actualizar"
                } else {
                    available = null
                    status = "Tienes la última versión (${BuildConfig.VERSION_NAME})"
                }
            } catch (_: Exception) {
                status = "No se pudo revisar. ¿Hay Wi-Fi?"
            } finally {
                checking = false
            }
        }
    }

    /** Baja la versión nueva y abre la instalación. */
    fun install(ctx: Context) {
        val rel = available ?: return check()
        if (progress != null) return
        val app = ctx.applicationContext
        progress = 0f
        status = "Descargando ${rel.name}…"
        scope.launch {
            val f = File(app.cacheDir, "update.apk")
            try {
                val c = Net.open(rel.url)
                try {
                    if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
                    val total = c.contentLengthLong.takeIf { it > 0 } ?: rel.size
                    c.inputStream.use { input ->
                        f.outputStream().use { out ->
                            val buf = ByteArray(256 * 1024)
                            var done = 0L
                            var n: Int
                            while (input.read(buf).also { n = it } >= 0) {
                                out.write(buf, 0, n)
                                done += n
                                if (total > 0) progress = done.toFloat() / total
                            }
                        }
                    }
                } finally {
                    c.disconnect()
                }
                status = Installer.install(app, f)
            } catch (e: Exception) {
                f.delete()
                status = "No se pudo actualizar: ${e.message ?: "error"}"
            } finally {
                progress = null
            }
        }
    }
}
