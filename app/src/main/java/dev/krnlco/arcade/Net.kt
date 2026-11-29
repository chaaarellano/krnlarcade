package dev.krnlco.arcade

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object Net {
    private val UA = "krnl-arcade/${BuildConfig.VERSION_NAME} (Android)"

    fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
        }

    fun text(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun bytes(url: String): ByteArray {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }
}

/** Carga imágenes (portadas, capturas) con caché en memoria y en disco. */
object Images {
    private val mem = LruCache<String, ImageBitmap>(120)

    private fun key(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    suspend fun url(ctx: Context, url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        mem.get(url) ?: runCatching {
            val f = File(ctx.cacheDir, "img/" + key(url))
            val data = if (f.exists()) f.readBytes() else Net.bytes(url).also { f.parentFile?.mkdirs(); f.writeBytes(it) }
            BitmapFactory.decodeByteArray(data, 0, data.size)?.asImageBitmap()
        }.getOrNull()?.also { mem.put(url, it) }
    }

    suspend fun file(path: String): ImageBitmap? = withContext(Dispatchers.IO) {
        mem.get(path) ?: runCatching {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        }.getOrNull()?.also { mem.put(path, it) }
    }
}
