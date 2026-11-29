package dev.krnlco.arcade.ui

import android.content.Context
import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.krnlco.arcade.DownloadItem
import dev.krnlco.arcade.Downloads
import dev.krnlco.arcade.Scanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "MICRO SD · 212 GB LIBRES" de donde vive la carpeta ROMs. */
internal fun storageLabel(ctx: Context): String = runCatching {
    val root = Scanner.romRoots(ctx).firstOrNull() ?: return "SIN CARPETA ROMS"
    val fs = StatFs(root.absolutePath)
    val where = if (root.absolutePath.startsWith("/storage/emulated")) "MEMORIA INTERNA" else "MICRO SD"
    "$where · ${sizeLabel(fs.availableBytes)} LIBRES"
}.getOrDefault("")

internal fun onDownloadsBtn(b: Btn, ctx: Context, goBack: () -> Unit): String? {
    when (b) {
        Btn.Y -> {
            val failed = Downloads.items.filter { it.status == DownloadItem.Status.ERROR }
            if (failed.isEmpty()) return "No hay descargas con error"
            failed.forEach { Downloads.enqueue(ctx, it.entry) }
            return "Reintentando ${failed.size}"
        }
        Btn.B -> goBack()
        else -> {}
    }
    return null
}

@Composable
internal fun DownloadsScreen(revision: Int) {
    val ctx = LocalContext.current
    val storage by produceState("", revision, Downloads.items.size) { value = withContext(Dispatchers.IO) { storageLabel(ctx) } }

    Column(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 26.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(accentTitle("Juegos nuevos,", "sin cables."), style = titleStyle(52), modifier = Modifier.weight(1f))
            Text("$storage\nPORTADAS: AUTOMÁTICAS", style = monoStyle(10), textAlign = TextAlign.End)
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            Column(Modifier.weight(1f)) {
                ColumnHeader("01 — Homebrew", "fuente: homebrew hub")
                if (Downloads.items.isEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Aún no descargas nada. Ve a la Tienda, elige un juego y presiona A. Se guarda solo en su carpeta de ROMs, con portada.",
                        style = bodyStyle(14, K.dim),
                    )
                } else {
                    LazyColumn { items(Downloads.items, key = { it.entry.slug }) { DownloadRow(it) } }
                }
            }
            Column(Modifier.weight(1f)) {
                ColumnHeader("02 — Tu colección", "fuente: tu mac")
                Spacer(Modifier.height(16.dp))
                Text(accentTitle("Próximamente:", "desde tu Mac."), style = titleStyle(30))
                Spacer(Modifier.height(10.dp))
                Text(
                    "Tus propias copias, sincronizadas por Wi-Fi desde una carpeta de tu Mac, junto con tus partidas guardadas.",
                    style = bodyStyle(14, K.dim),
                )
            }
        }
    }
}

@Composable
private fun ColumnHeader(left: String, right: String) {
    Row(Modifier.fillMaxWidth().edges(bottom = true).padding(bottom = 10.dp)) {
        Text(left.uppercase(), style = monoStyle(11, K.fg), modifier = Modifier.weight(1f))
        Text(right.uppercase(), style = monoStyle(10))
    }
}

@Composable
private fun DownloadRow(d: DownloadItem) {
    val status = when (d.status) {
        DownloadItem.Status.EN_COLA -> "EN COLA"
        DownloadItem.Status.DESCARGANDO -> "${(d.progress * 100).toInt()}% · ${sizeLabel(d.bytes)}"
        DownloadItem.Status.LISTO -> "LISTO ✓"
        DownloadItem.Status.ERROR -> "ERROR · Y REINTENTA"
    }
    Column(Modifier.fillMaxWidth().edges(bottom = true).padding(vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(d.entry.title, style = bodyStyle(15), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(status, style = monoStyle(10, if (d.status == DownloadItem.Status.LISTO) K.fg else K.dim))
        }
        Spacer(Modifier.height(8.dp))
        ProgressBar(if (d.status == DownloadItem.Status.LISTO) 1f else d.progress)
        Spacer(Modifier.height(6.dp))
        val detail = when (d.status) {
            DownloadItem.Status.ERROR -> d.error ?: "Error"
            else -> "${d.entry.system.name} · ROMs/${d.entry.system.folders.first()}"
        }
        Text(detail.uppercase(), style = monoStyle(9), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
