package dev.krnlco.arcade

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.Inet4Address
import kotlin.random.Random

/**
 * "Tu colección": la consola recibe juegos por Wi-Fi.
 * En cualquier computadora de la misma red se abre http://<ip>:<puerto>, se escribe el PIN
 * que sale en la consola y se arrastran los archivos. Cada uno cae en ROMs/<sistema>/.
 */
object Transfer {
    data class Received(val name: String, val label: String)

    var active by mutableStateOf(false)
        private set
    var address by mutableStateOf<String?>(null)
        private set
    var pin by mutableStateOf("")
        private set
    /** Archivo que se está recibiendo ahora mismo, y cuánto lleva (0..1). */
    var current by mutableStateOf<String?>(null)
    var progress by mutableStateOf(0f)
    val received = mutableStateListOf<Received>()

    /** Se llama (en el hilo principal) al terminar cada archivo, para volver a escanear la Biblioteca. */
    var onReceived: (() -> Unit)? = null

    private var server: Server? = null

    /** Agrega una línea a la lista de "recibidos" (por ejemplo, el resultado de instalar una app). */
    fun note(text: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post { received.add(0, Received(text, "APP")) }
    }

    /** Devuelve null si arrancó, o un mensaje de error. */
    fun start(ctx: Context): String? {
        if (active) return null
        val ip = wifiIp(ctx) ?: return "Conecta la consola al Wi-Fi primero"
        pin = "%04d".format(Random.nextInt(10_000))
        for (port in 8080..8090) {
            val s = Server(ctx.applicationContext, port)
            try {
                s.start(120_000, true)
            } catch (_: Exception) {
                continue
            }
            server = s
            address = "$ip:$port"
            active = true
            return null
        }
        return "No se pudo abrir el puerto"
    }

    fun stop() {
        server?.stop()
        server = null
        active = false
        current = null
    }

    private fun wifiIp(ctx: Context): String? {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return null
        return props.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }

    /* ---------- qué sistema le toca a cada archivo ---------- */

    private val CART = setOf("zip", "7z")

    /** Para extensiones que comparten varios sistemas, cuál se propone primero. */
    private val PREFERRED = mapOf("bin" to "psx", "iso" to "ps2", "chd" to "psx", "cue" to "psx", "m3u" to "psx", "pbp" to "psx", "gb" to "gb")

    fun systemsFor(ext: String): List<GameSystem> =
        if (ext in CART) SYSTEMS.filter { CART.any { c -> c in it.exts } } else SYSTEMS.filter { ext in it.exts }

    fun guess(ext: String): GameSystem? {
        val options = systemsFor(ext)
        if (ext in CART) return null
        return options.firstOrNull { it.id == PREFERRED[ext] } ?: options.singleOrNull() ?: options.firstOrNull()
    }

    /**
     * Destinos de BIOS (archivos del sistema de cada consola, sacados de tu propia consola).
     * PS2 va aparte porque NetherSX2 pide elegir su carpeta; el motor krnl lee ROMs/bios/.
     */
    private val BIOS = linkedMapOf(
        "bios-ps2" to ("BIOS · PS2 (NetherSX2)" to "ps2"),
        "bios-switch" to ("Llaves y firmware · Switch (Eden)" to "switch"),
        "bios" to ("BIOS · PS1, GBA, DS y otras" to ""),
    )

    private fun systemsJson(): String {
        val systems = JSONArray()
        SYSTEMS.forEach { s ->
            systems.put(JSONObject().put("id", s.id).put("short", s.short).put("name", s.name).put("exts", JSONArray(s.exts.toList())))
        }
        val guesses = JSONObject()
        SYSTEMS.flatMap { it.exts }.toSet().forEach { e -> guess(e)?.let { guesses.put(e, it.id) } }
        val bios = JSONArray()
        BIOS.forEach { (id, v) -> bios.put(JSONObject().put("id", id).put("label", v.first)) }
        return JSONObject().put("systems", systems).put("guess", guesses).put("bios", bios).toString()
    }

    /* ---------- servidor ---------- */

    private class Server(private val ctx: Context, port: Int) : NanoHTTPD(port) {

        private fun json(status: Response.Status, o: JSONObject) =
            newFixedLengthResponse(status, "application/json; charset=utf-8", o.toString())

        private fun err(status: Response.Status, msg: String) = json(status, JSONObject().put("ok", false).put("error", msg))

        override fun serve(session: IHTTPSession): Response = try {
            when {
                session.method == Method.GET && session.uri == "/" ->
                    newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page())
                session.method == Method.GET && session.uri == "/api/systems" ->
                    newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", Transfer.systemsJson())
                session.method == Method.PUT && session.uri == "/upload" -> upload(session)
                session.method == Method.PUT && session.uri == "/install" -> install(session)
                else -> err(Response.Status.NOT_FOUND, "No existe")
            }
        } catch (t: Throwable) {
            err(Response.Status.INTERNAL_ERROR, t.message ?: "Error")
        }

        private fun page(): String = ctx.assets.open("transfer.html").bufferedReader().use { it.readText() }

        /** Recibe un .apk y lo manda a instalar (actualización de krnl/arcade u otra app). */
        private fun install(session: IHTTPSession): Response {
            if (session.headers["x-krnl-pin"] != Transfer.pin) return err(Response.Status.FORBIDDEN, "PIN incorrecto")
            val len = session.headers["content-length"]?.toLongOrNull() ?: return err(Response.Status.BAD_REQUEST, "Falta el tamaño")
            if (len > 1024L * 1024 * 1024) return err(Response.Status.BAD_REQUEST, "El APK es demasiado grande")
            val apk = File(ctx.cacheDir, "incoming.apk")
            Transfer.current = session.parameters["name"]?.firstOrNull() ?: "app.apk"
            Transfer.progress = 0f
            try {
                val input = session.inputStream
                apk.outputStream().use { output ->
                    val buf = ByteArray(256 * 1024)
                    var left = len
                    while (left > 0) {
                        val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                        if (n < 0) throw java.io.IOException("Se cortó la conexión")
                        output.write(buf, 0, n)
                        left -= n
                        Transfer.progress = 1f - left.toFloat() / len
                    }
                }
            } finally {
                Transfer.current = null
            }
            return try {
                val msg = Installer.install(ctx, apk)
                Transfer.note(msg)
                json(Response.Status.OK, JSONObject().put("ok", true).put("message", msg))
            } catch (e: java.io.IOException) {
                apk.delete()
                err(Response.Status.BAD_REQUEST, e.message ?: "No se pudo instalar")
            }
        }

        private fun upload(session: IHTTPSession): Response {
            if (session.headers["x-krnl-pin"] != Transfer.pin) return err(Response.Status.FORBIDDEN, "PIN incorrecto")
            val rawName = session.parameters["name"]?.firstOrNull().orEmpty()
            // Solo el nombre del archivo: nada de rutas ni archivos ocultos.
            val name = rawName.substringAfterLast('/').substringAfterLast('\\').filter { it >= ' ' }.trim()
            if (name.isEmpty() || name.startsWith(".")) return err(Response.Status.BAD_REQUEST, "Nombre de archivo inválido")
            val ext = name.substringAfterLast('.', "").lowercase()
            val sysId = session.parameters["system"]?.firstOrNull()
            val bios = BIOS[sysId]
            val sys = SYSTEMS.firstOrNull { it.id == sysId && it in systemsFor(ext) }
            if (bios == null && sys == null) return err(Response.Status.BAD_REQUEST, "Elige la consola de $name")
            val len = session.headers["content-length"]?.toLongOrNull() ?: return err(Response.Status.BAD_REQUEST, "Falta el tamaño")
            // El firmware de Switch (.zip) pesa cientos de MB; una BIOS normal, pocos MB.
            val biosMax = if (sysId == "bios-switch") 1024L * 1024 * 1024 else 64L * 1024 * 1024
            if (bios != null && len > biosMax) return err(Response.Status.BAD_REQUEST, "$name es muy grande para ser una BIOS")

            val dir = if (bios != null) {
                val root = Scanner.ensureFolders(ctx) ?: return err(Response.Status.INTERNAL_ERROR, "No se pudo crear la carpeta ROMs")
                File(root, "bios/" + bios.second).apply { mkdirs() }
            } else Scanner.systemDir(ctx, sys!!)
            val label = bios?.first?.substringBefore(" (") ?: sys!!.short
            if (dir.usableSpace in 0 until len) return err(Response.Status.BAD_REQUEST, "No hay espacio en la memoria")
            val out = File(dir, name)
            if (!out.canonicalPath.startsWith(dir.canonicalPath + File.separator)) return err(Response.Status.BAD_REQUEST, "Nombre de archivo inválido")
            val part = File(dir, ".$name.krnl-tmp")

            Transfer.current = name
            Transfer.progress = 0f
            try {
                val input = session.inputStream
                part.outputStream().use { output ->
                    val buf = ByteArray(256 * 1024)
                    var left = len
                    while (left > 0) {
                        val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                        if (n < 0) throw java.io.IOException("Se cortó la conexión")
                        output.write(buf, 0, n)
                        left -= n
                        Transfer.progress = 1f - left.toFloat() / len
                    }
                }
                if (out.exists()) out.delete()
                if (!part.renameTo(out)) throw java.io.IOException("No se pudo guardar")
            } catch (t: Throwable) {
                part.delete()
                throw t
            } finally {
                Transfer.current = null
            }
            // Algunas BIOS de PS2 traen la principal como .ROM0; AetherSX2/NetherSX2 solo reconocen .bin.
            if (bios != null && ext == "rom0") {
                val bin = File(dir, out.nameWithoutExtension + ".bin")
                if (!bin.exists()) runCatching { out.copyTo(bin) }
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Transfer.received.add(0, Received(name, label))
                Transfer.onReceived?.invoke()
            }
            val shown = dir.absolutePath.substringAfter("/ROMs/", dir.name)
            return json(Response.Status.OK, JSONObject().put("ok", true).put("path", "ROMs/$shown/$name"))
        }
    }
}
