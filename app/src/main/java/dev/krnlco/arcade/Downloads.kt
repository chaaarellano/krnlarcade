package dev.krnlco.arcade

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class DownloadItem(val entry: HbEntry) {
    enum class Status { EN_COLA, DESCARGANDO, LISTO, ERROR }

    var status by mutableStateOf(Status.EN_COLA)
    var progress by mutableFloatStateOf(0f)
    var bytes by mutableLongStateOf(0L)
    var total by mutableLongStateOf(-1L)
    var error by mutableStateOf<String?>(null)
}

/** Cola de descargas de la Tienda: una a la vez, directo a ROMs/<sistema>/ con su portada en media/. */
object Downloads {
    val items = mutableStateListOf<DownloadItem>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    /** Se llama (en el hilo principal) cuando termina una descarga, para volver a escanear la Biblioteca. */
    var onFinished: (() -> Unit)? = null

    fun find(slug: String) = items.lastOrNull { it.entry.slug == slug }

    fun enqueue(ctx: Context, entry: HbEntry) {
        val existing = find(entry.slug)
        if (existing != null && existing.status != DownloadItem.Status.ERROR) return
        val item = DownloadItem(entry)
        existing?.let { items.remove(it) }
        items.add(0, item)
        val app = ctx.applicationContext
        scope.launch {
            lock.withLock { run(app, item) }
            withContext(Dispatchers.Main) { onFinished?.invoke() }
        }
    }

    private fun targetDir(ctx: Context, sys: GameSystem): File {
        val root = Scanner.ensureFolders(ctx) ?: throw IOException("No se pudo crear la carpeta ROMs")
        return root.listFiles()?.firstOrNull { d -> d.isDirectory && sys.folders.any { it.equals(d.name, ignoreCase = true) } }
            ?: File(root, sys.folders.first()).also { it.mkdirs() }
    }

    private fun run(ctx: Context, item: DownloadItem) {
        val e = item.entry
        item.status = DownloadItem.Status.DESCARGANDO
        var tmp: File? = null
        try {
            val dir = targetDir(ctx, e.system)
            val out = File(dir, e.file)
            val part = File(dir, ".${e.file}.krnl-tmp")
            tmp = part
            val c = Net.open(e.romUrl)
            try {
                if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
                item.total = c.contentLengthLong
                c.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var n: Int
                        var done = 0L
                        while (input.read(buf).also { n = it } >= 0) {
                            output.write(buf, 0, n)
                            done += n
                            item.bytes = done
                            if (item.total > 0) item.progress = done.toFloat() / item.total
                        }
                    }
                }
            } finally {
                c.disconnect()
            }
            if (out.exists()) out.delete()
            if (!part.renameTo(out)) throw IOException("No se pudo guardar el archivo")
            // Portada para la Biblioteca: ROMs/<sistema>/media/<juego>.<png|jpg>
            e.coverUrl?.let { url ->
                runCatching {
                    val ext = url.substringAfterLast('.', "png").lowercase().takeIf { it in setOf("png", "jpg", "jpeg") } ?: "png"
                    val media = File(dir, "media").apply { mkdirs() }
                    File(media, out.nameWithoutExtension + "." + ext).writeBytes(Net.bytes(url))
                }
            }
            item.progress = 1f
            item.status = DownloadItem.Status.LISTO
        } catch (t: Throwable) {
            tmp?.delete()
            item.error = t.message ?: "Error de descarga"
            item.status = DownloadItem.Status.ERROR
        }
    }
}
