package dev.krnlco.arcade.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.krnlco.arcade.DownloadItem
import dev.krnlco.arcade.Downloads
import dev.krnlco.arcade.Game
import dev.krnlco.arcade.HbEntry
import dev.krnlco.arcade.HomebrewHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private const val COLS = 6

internal class StoreTab {
    var entries by mutableStateOf<List<HbEntry>>(emptyList())
    var page by mutableIntStateOf(0)
    var pageTotal by mutableIntStateOf(1)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    val more get() = page < pageTotal
}

internal class StoreModel {
    var tab by mutableIntStateOf(0)
    var sel by mutableIntStateOf(0)
    val tabs = List(HomebrewHub.PLATFORMS.size) { StoreTab() }
    val current get() = tabs[tab]
    val selected get() = current.entries.getOrNull(sel)

    /** Pide páginas hasta sumar al menos 12 juegos nuevos (el filtro de licencia descarta algunos). */
    fun loadMore(scope: CoroutineScope) {
        val t = current
        val idx = tab
        if (t.loading || !t.more) return
        t.loading = true
        t.error = null
        scope.launch {
            try {
                var added = 0
                while (added < 12) {
                    val next = t.page + 1
                    val p = withContext(Dispatchers.IO) { HomebrewHub.fetch(HomebrewHub.PLATFORMS[idx], next) }
                    val fresh = p.entries.filter { e -> t.entries.none { it.slug == e.slug } }
                    t.entries = t.entries + fresh
                    added += fresh.size
                    t.page = next
                    t.pageTotal = p.pageTotal
                    if (next >= p.pageTotal) break
                }
            } catch (_: Exception) {
                t.error = "Sin conexión al catálogo. Revisa el Wi-Fi y presiona Y."
            } finally {
                t.loading = false
            }
        }
    }
}

internal fun installedKeys(games: List<Game>) = games.map { it.system.id + "/" + it.file.lowercase() }.toSet()
private fun HbEntry.key() = system.id + "/" + file.lowercase()

/** Devuelve un mensaje para el pie, o null. */
internal fun onStoreBtn(b: Btn, m: StoreModel, ctx: Context, scope: CoroutineScope, installed: Set<String>, goBack: () -> Unit): String? {
    val n = m.current.entries.size
    when (b) {
        Btn.L1 -> { m.tab = (m.tab - 1 + m.tabs.size) % m.tabs.size; m.sel = 0 }
        Btn.R1 -> { m.tab = (m.tab + 1) % m.tabs.size; m.sel = 0 }
        Btn.LEFT -> m.sel = max(0, m.sel - 1)
        Btn.RIGHT -> m.sel = min(max(0, n - 1), m.sel + 1)
        Btn.UP -> m.sel = max(0, m.sel - COLS)
        Btn.DOWN -> m.sel = min(max(0, n - 1), m.sel + COLS)
        Btn.Y -> { m.current.error = null; m.loadMore(scope) }
        Btn.B -> goBack()
        Btn.A -> {
            val e = m.selected ?: return null
            if (e.key() in installed) return "${e.title} ya está en tu Biblioteca"
            val d = Downloads.find(e.slug)
            if (d != null && d.status != DownloadItem.Status.ERROR) return "${e.title} ya está en Descargas"
            Downloads.enqueue(ctx, e)
            return "Descargando ${e.title} → ROMs/${e.system.folders.first()}"
        }
        else -> {}
    }
    if (m.sel >= m.current.entries.size - COLS) m.loadMore(scope)
    return null
}

@Composable
internal fun StoreScreen(m: StoreModel, installed: Set<String>) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(m.tab) { if (m.current.entries.isEmpty()) m.loadMore(scope) }
    val t = m.current
    val e = m.selected

    Column(Modifier.fillMaxSize()) {
        // Seleccionado: al moverte en la cuadrícula, todo cambia aquí arriba.
        Row(Modifier.fillMaxWidth().height(220.dp).edges(bottom = true)) {
            Box(Modifier.width(300.dp).fillMaxHeight().dots().edges(right = true), contentAlignment = Alignment.Center) {
                if (e?.coverUrl != null) NetImage(e.coverUrl, Modifier.fillMaxSize().padding(18.dp))
                else Text(e?.title?.take(1) ?: "k", style = titleStyle(150).copy(fontFamily = Serif))
                Text("[ homebrew hub ]", style = monoStyle(9), modifier = Modifier.align(Alignment.TopStart).padding(12.dp))
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 32.dp, vertical = 20.dp)) {
                if (e == null) {
                    Text("[ catálogo legal ]", style = monoStyle(11))
                    Spacer(Modifier.height(10.dp))
                    Text(accentTitle("Juegos nuevos,", "hechos hoy."), style = titleStyle(44))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Homebrew creado por la comunidad para GB, GBC, GBA y NES, con licencia declarada. Nunca ROMs comerciales.",
                        style = bodyStyle(13, K.dim), maxLines = 3,
                    )
                } else {
                    Text(
                        "[ ${e.system.short} ] · ${e.developer.ifBlank { "autor desconocido" }.uppercase()}",
                        style = monoStyle(11), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(e.title, style = titleStyle(44), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        e.description ?: e.tags.joinToString(" · "),
                        style = bodyStyle(13, K.dim), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val d = Downloads.find(e.slug)
                        val inLib = e.key() in installed
                        val label = when {
                            inLib -> "En tu biblioteca"
                            d?.status == DownloadItem.Status.DESCARGANDO -> "Bajando ${(d.progress * 100).toInt()}%"
                            d?.status == DownloadItem.Status.EN_COLA -> "En cola"
                            d?.status == DownloadItem.Status.LISTO -> "Listo"
                            d?.status == DownloadItem.Status.ERROR -> "Reintentar"
                            else -> "Instalar · gratis"
                        }
                        ActionButton("A", label, filled = !inLib && d?.status != DownloadItem.Status.LISTO)
                        Spacer(Modifier.width(18.dp))
                        Text("LICENCIA ${e.license.uppercase()}", style = monoStyle(10), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            HomebrewHub.PLATFORMS.forEachIndexed { i, p ->
                Chip(p ?: "Todo", i == m.tab)
                Spacer(Modifier.width(8.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(if (t.loading) "[ cargando… ]" else "[ ${t.entries.size} juegos ]", style = monoStyle(10))
        }

        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp)) {
            when {
                t.entries.isEmpty() && t.error != null -> Text(t.error!!, style = bodyStyle(15, K.dim))
                t.entries.isEmpty() && (t.loading || t.more) -> Text("Cargando catálogo…", style = bodyStyle(15, K.dim))
                t.entries.isEmpty() -> Text("No hay juegos con licencia declarada en esta sección.", style = bodyStyle(15, K.dim))
                else -> {
                    val state = rememberLazyGridState()
                    LaunchedEffect(m.sel, m.tab) {
                        val vis = state.layoutInfo.visibleItemsInfo
                        if (vis.isEmpty() || m.sel < vis.first().index || m.sel > vis.last().index) {
                            state.animateScrollToItem(max(0, m.sel - m.sel % COLS))
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(COLS), state = state,
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(t.entries, key = { _, x -> x.slug }) { i, x -> StoreTile(x, i == m.sel, x.key() in installed) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreTile(e: HbEntry, selected: Boolean, inLib: Boolean) {
    val fg = if (selected) K.bg else K.fg
    val d = Downloads.find(e.slug)
    val status = when {
        inLib -> "INSTALADO"
        d?.status == DownloadItem.Status.DESCARGANDO -> "${(d.progress * 100).toInt()}%"
        d?.status == DownloadItem.Status.EN_COLA -> "EN COLA"
        d?.status == DownloadItem.Status.LISTO -> "LISTO"
        else -> e.platform
    }
    Column(Modifier.fillMaxWidth().height(148.dp).border(1.dp, if (selected) K.fg else K.line)) {
        Box(Modifier.fillMaxWidth().height(92.dp).dots(), contentAlignment = Alignment.Center) {
            if (e.coverUrl != null) NetImage(e.coverUrl, Modifier.fillMaxSize().padding(6.dp))
            else Text(e.title.take(1), style = titleStyle(70).copy(fontFamily = Serif))
        }
        Column(
            Modifier.fillMaxSize().background(if (selected) K.fg else Color.Transparent).edges(top = true).padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(e.title, style = bodyStyle(12, fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, style = monoStyle(8, if (selected) K.bg.copy(alpha = 0.6f) else K.dim), maxLines = 1)
        }
    }
}
