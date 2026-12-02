package dev.krnlco.arcade.ui

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.provider.Settings
import android.view.KeyEvent as AKey
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import dev.krnlco.arcade.BuildConfig
import dev.krnlco.arcade.Cores
import dev.krnlco.arcade.Downloads
import dev.krnlco.arcade.Thumbs
import dev.krnlco.arcade.Transfer
import dev.krnlco.arcade.Updater
import dev.krnlco.arcade.Game
import dev.krnlco.arcade.Launcher
import dev.krnlco.arcade.Meta
import dev.krnlco.arcade.SYSTEMS
import dev.krnlco.arcade.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class ArcadeData(
    val games: List<Game>,
    val scanned: Boolean,
    val hasPermission: Boolean,
    val revision: Int,
    val store: Store,
)

class ArcadeActions(
    /** Devuelve un mensaje de error, o null si abrió el juego. */
    val launchGame: (Game) -> String?,
    val toggleFavorite: (Game) -> Unit,
    val requestPermission: () -> String?,
    val openIntent: (Intent) -> String?,
    val rescan: () -> Unit,
)

private val TABS = listOf("Biblioteca", "Tienda", "Descargas", "Ajustes", "Apps")
private const val T_LIB = 0
private const val T_STORE = 1
private const val T_DL = 2
private const val T_SETTINGS = 3
private const val T_APPS = 4

private data class Filter(val label: String, val games: List<Game>)

private fun buildFilters(games: List<Game>, store: Store): List<Filter> {
    val fav = store.favorites()
    val out = mutableListOf<Filter>()
    val recent = games.filter { store.lastPlayed(it.path) > 0 }.sortedByDescending { store.lastPlayed(it.path) }
    if (recent.isNotEmpty()) out += Filter("Recientes", recent.take(30))
    out += Filter("Todo", games)
    games.filter { it.path in fav }.takeIf { it.isNotEmpty() }?.let { out += Filter("Favoritos", it) }
    SYSTEMS.forEach { s -> games.filter { it.system == s }.takeIf { it.isNotEmpty() }?.let { out += Filter(s.short, it) } }
    return out
}

private data class AppEntry(val label: String, val icon: ImageBitmap?, val intent: Intent)

private fun loadApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val pinned = listOf(
        AppEntry("Ajustes de Android", null, Intent(Settings.ACTION_SETTINGS)),
        AppEntry("Pantalla de inicio", null, Intent(Settings.ACTION_HOME_SETTINGS)),
    )
    @Suppress("DEPRECATION")
    val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map { ri ->
            AppEntry(
                ri.loadLabel(pm).toString(),
                runCatching { ri.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(ri.activityInfo.packageName, ri.activityInfo.name),
            )
        }
        .sortedBy { it.label.lowercase() }
    return pinned + apps
}

/** Escala la UI para que 1.dp = 1 px de la maqueta (1280×720), en cualquier pantalla 16:9. */
@Composable
fun ArcadeApp(data: ArcadeData, actions: ArcadeActions) {
    BoxWithConstraints(Modifier.fillMaxSize().background(K.bg)) {
        val s = min(constraints.maxWidth / 1280f, constraints.maxHeight / 720f)
        // El tamaño del texto se ajusta en Theme.kt (MONO_SCALE, BODY_SCALE, TITLE_SCALE).
        CompositionLocalProvider(LocalDensity provides Density(s, 1f)) {
            Box(Modifier.size(1280.dp, 720.dp).align(Alignment.Center)) {
                Screen(data, actions)
            }
        }
    }
}

@Composable
private fun Screen(data: ArcadeData, actions: ArcadeActions) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(T_LIB) }
    var filterIdx by remember { mutableIntStateOf(0) }
    var selPath by remember { mutableStateOf<String?>(null) }
    var appSel by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val store = remember { StoreModel() }
    val settings = remember { SettingsModel() }

    val filters = remember(data.games, data.revision) { buildFilters(data.games, data.store) }
    val fi = filterIdx.coerceIn(0, max(0, filters.lastIndex))
    val filter = filters.getOrNull(fi)
    val list = filter?.games.orEmpty()
    val selIdx = list.indexOfFirst { it.path == selPath }.let { if (it < 0) 0 else it }
    val game = list.getOrNull(selIdx)
    val installed = remember(data.games) { installedKeys(data.games) }
    val apps by produceState(emptyList<AppEntry>(), data.revision) {
        value = withContext(Dispatchers.IO) { loadApps(ctx) }
    }

    LaunchedEffect(msg) { if (msg != null) { delay(3500); msg = null } }
    LaunchedEffect(data.revision) { runCatching { focus.requestFocus() } }

    val goLibrary = { tab = T_LIB }

    fun onBtn(b: Btn) {
        if (b == Btn.L2) { tab = (tab + TABS.size - 1) % TABS.size; return }
        if (b == Btn.R2) { tab = (tab + 1) % TABS.size; return }
        if (b == Btn.START && tab != T_LIB) { tab = T_LIB; return }
        when (tab) {
            T_LIB -> when (b) {
                Btn.UP -> list.getOrNull(selIdx - 1)?.let { selPath = it.path }
                Btn.DOWN -> list.getOrNull(selIdx + 1)?.let { selPath = it.path }
                Btn.LEFT, Btn.L1 -> if (filters.isNotEmpty()) { filterIdx = (fi - 1 + filters.size) % filters.size; selPath = null }
                Btn.RIGHT, Btn.R1 -> if (filters.isNotEmpty()) { filterIdx = (fi + 1) % filters.size; selPath = null }
                Btn.A -> if (!data.hasPermission) msg = actions.requestPermission() else game?.let { msg = actions.launchGame(it) }
                Btn.X -> game?.let { actions.toggleFavorite(it) }
                Btn.SELECT -> { actions.rescan(); msg = "Buscando juegos y portadas…" }
                Btn.START -> tab = T_APPS
                else -> {}
            }
            T_STORE -> onStoreBtn(b, store, ctx, scope, installed, goLibrary)?.let { msg = it }
            T_DL -> onDownloadsBtn(b, ctx, goLibrary)?.let { msg = it }
            T_SETTINGS -> onSettingsBtn(b, settings, ctx, goLibrary)?.let { msg = it }
            T_APPS -> when (b) {
                Btn.LEFT -> appSel = max(0, appSel - 1)
                Btn.RIGHT -> appSel = min(apps.lastIndex, appSel + 1)
                Btn.UP -> appSel = max(0, appSel - 6)
                Btn.DOWN -> appSel = min(apps.lastIndex, appSel + 6)
                Btn.A -> apps.getOrNull(appSel)?.let { msg = actions.openIntent(it.intent) }
                Btn.B -> tab = T_LIB
                else -> {}
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                val b = mapKey(e.nativeKeyEvent.keyCode) ?: return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown) onBtn(b)
                true
            },
    ) {
        TopBar(tab)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                T_LIB -> LibraryScreen(data, filter, list, selIdx, game)
                T_STORE -> StoreScreen(store, installed)
                T_DL -> DownloadsScreen(data.revision)
                T_SETTINGS -> SettingsScreen(settings, data.games)
                else -> AppsScreen(apps, appSel)
            }
        }
        val hints = when (tab) {
            T_LIB -> if (data.hasPermission) listOf("A" to "Jugar", "X" to "Favorito", "L1 R1" to "Lista", "L2 R2" to "Sección", "SELECT" to "Buscar")
                     else listOf("A" to "Dar permiso", "L2 R2" to "Sección")
            T_STORE -> listOf("A" to "Instalar", "L1 R1" to "Consola", "Y" to "Recargar", "B" to "Volver")
            T_DL -> listOf("X" to if (Transfer.active) "Dejar de recibir" else "Recibir por Wi-Fi", "Y" to "Reintentar", "B" to "Volver")
            T_SETTINGS -> when {
                settings.section == 1 -> listOf("A" to "Instalar", "Y" to if (Cores.enabled(ctx)) "Usar RetroArch" else "Usar motor krnl", "L1 R1" to "Apartado", "B" to "Volver")
                settings.section == S_SYSTEM -> listOf("Y" to "Actualizar", "A" to "Bloqueo krnl", "X" to "Bloqueo Android", "B" to "Volver")
                settings.section == S_ABOUT && DONATE_URL.isNotEmpty() -> listOf("A" to "Apoyar", "L1 R1" to "Apartado", "B" to "Volver")
                settings.section != 0 -> listOf("L1 R1" to "Apartado", "B" to "Volver")
                settings.zone == 0 -> listOf("A" to "Activar", "Y" to "Apagar", "L1 R1" to "Apartado", "B" to "Volver")
                else -> listOf("A" to "Cambiar", "L1 R1" to "Apartado", "B" to "Volver")
            }
            else -> listOf("A" to "Abrir", "B" to "Volver", "L2 R2" to "Sección")
        }
        val right = when (tab) {
            T_LIB -> Thumbs.status ?: Updater.available?.let { "Nueva versión ${it.name} · Ajustes → Sistema → Y" } ?: "${data.games.size} juegos"
            T_STORE -> "Homebrew Hub"
            T_DL -> "${Downloads.items.size} descargas"
            T_APPS -> "${apps.size} apps"
            else -> "v${BuildConfig.VERSION_NAME}"
        }
        Footer(hints, msg, right)
    }
}

/* ---------------- barra superior y pie ---------------- */

@Composable
private fun TopBar(tab: Int) {
    val ctx = LocalContext.current
    val status by produceState("") {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            value = "${fmt.format(Date())}    ${if (bm.isCharging) "+" else ""}$pct%"
            delay(15_000)
        }
    }
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                append("krnl"); withStyle(SpanStyle(color = K.dim)) { append("/") }; append("arcade")
            },
            style = TextStyle(fontFamily = Geist, fontWeight = FontWeight(600), fontSize = 28.sp, letterSpacing = (-0.9).sp, color = K.fg),
        )
        Spacer(Modifier.width(48.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TABS.forEachIndexed { i, t ->
                val on = i == tab
                val color = if (on) K.bg else K.dim
                Text(
                    t.uppercase(), style = monoStyle(11, color),
                    modifier = Modifier.background(if (on) K.fg else Color.Transparent).padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text("v${BuildConfig.VERSION_NAME}", style = monoStyle(10, K.fg.copy(alpha = 0.3f)))
        Spacer(Modifier.width(20.dp))
        Text(status, style = monoStyle(11))
    }
    Hairline()
}

@Composable
private fun Footer(hints: List<Pair<String, String>>, msg: String?, right: String) {
    Hairline()
    Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        hints.forEach { (k, label) ->
            Text(k, style = monoStyle(10, K.bg), modifier = Modifier.background(K.fg).padding(horizontal = 5.dp, vertical = 2.dp))
            Spacer(Modifier.width(8.dp))
            Text(label.uppercase(), style = monoStyle(11))
            Spacer(Modifier.width(22.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(msg ?: right, style = monoStyle(11, if (msg != null) K.fg else K.dim), maxLines = 1)
    }
}

/* ---------------- biblioteca ---------------- */

@Composable
private fun LibraryScreen(data: ArcadeData, filter: Filter?, list: List<Game>, selIdx: Int, game: Game?) {
    when {
        !data.hasPermission -> Notice(
            "[ permiso ]", "Necesito ver", "tus juegos.",
            "krnl/arcade lee la carpeta ROMs de tu microSD. Presiona A, activa \"Permitir acceso para administrar todos los archivos\" y regresa.",
        )
        !data.scanned -> Notice("[ buscando ]", "Buscando", "juegos…", "")
        data.games.isEmpty() -> Notice(
            "[ biblioteca vacía ]", "Aún no hay", "juegos.",
            "Ya preparé la carpeta ROMs en tu memoria, con una carpeta por sistema. Pon tus juegos en la que corresponda " +
                "(homebrew o tus propias copias) y presiona SELECT.\n\n" +
                SYSTEMS.joinToString("   ") { it.folders.first() },
        )
        else -> Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 20.dp, bottom = 20.dp)) {
            ArtPanel(game)
            Spacer(Modifier.width(40.dp))
            Details(data, filter, list, selIdx, game)
        }
    }
}

@Composable
private fun ArtPanel(game: Game?) {
    Box(Modifier.width(580.dp).fillMaxHeight().border(1.dp, K.line).dots()) {
        AnimatedContent(
            targetState = game,
            contentKey = { it?.path },
            transitionSpec = {
                (fadeIn(tween(450, easing = K.ease)) + slideInVertically(tween(650, easing = K.ease)) { it / 14 }) togetherWith
                    fadeOut(tween(200))
            },
            label = "art",
        ) { g ->
            Box(Modifier.fillMaxSize()) {
                if (g != null) {
                    if (g.art != null) {
                        FileImage(g.art, Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 48.dp))
                    } else {
                        Text("[ sin arte ]", style = monoStyle(11), modifier = Modifier.align(Alignment.TopStart).padding(20.dp))
                        Text(g.system.short, style = titleStyle(190), modifier = Modifier.align(Alignment.Center))
                    }
                    Text(
                        g.file, style = monoStyle(10), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.Details(data: ArcadeData, filter: Filter?, list: List<Game>, selIdx: Int, game: Game?) {
    val ctx = LocalContext.current
    Column(Modifier.weight(1f).fillMaxHeight()) {
        if (game == null) return@Column
        val emu = remember(game.system, data.revision, Cores.revision) { Launcher.label(ctx, game.system) }
        val fav = remember(game.path, data.revision) { game.path in data.store.favorites() }

        val meta = Meta.byPath[game.path]
        val head = listOfNotNull("[ ${game.system.short} ]", meta?.year, meta?.genre?.let { genreEs(it) }) .joinToString(" · ")
        Text(head.uppercase(), style = monoStyle(11), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Text(game.title, style = titleStyle(44), maxLines = 2, overflow = TextOverflow.Ellipsis)
        val byline = listOfNotNull(meta?.developer, meta?.players?.let { playersEs(it) }).joinToString(" · ")
        if (byline.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(byline, style = bodyStyle(13, K.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        meta?.description?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = bodyStyle(11, K.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth().hairlines()) {
            Spec("Jugado", playtime(data.store.playtime(game.path)))
            Spec("Última vez", ago(data.store.lastPlayed(game.path)))
            Spec("Emulador", emu)
        }
        Spacer(Modifier.height(16.dp))

        Row {
            ActionButton("A", "Jugar", filled = true)
            Spacer(Modifier.width(10.dp))
            ActionButton("X", if (fav) "En favoritos" else "Favorito", filled = fav)
        }
        Spacer(Modifier.height(18.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹ L1", style = monoStyle(11))
            Spacer(Modifier.width(12.dp))
            Text("${filter?.label?.uppercase()} · ${list.size}", style = monoStyle(11, K.fg))
            Spacer(Modifier.width(12.dp))
            Text("R1 ›", style = monoStyle(11))
            Spacer(Modifier.weight(1f))
            Text("${selIdx + 1}/${list.size}", style = monoStyle(11))
        }
        Spacer(Modifier.height(10.dp))

        val state = rememberLazyListState()
        LaunchedEffect(selIdx, filter?.label) {
            val vis = state.layoutInfo.visibleItemsInfo
            if (vis.isEmpty() || selIdx <= vis.first().index || selIdx >= vis.last().index) {
                state.animateScrollToItem(max(0, selIdx - 2))
            }
        }
        LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxWidth()) {
            itemsIndexed(list, key = { _, g -> g.path }) { i, g -> GameRow(i, g, i == selIdx) }
        }
    }
}

@Composable
private fun RowScope.Spec(label: String, value: String) {
    Column(Modifier.weight(1f).padding(vertical = 12.dp).padding(end = 12.dp)) {
        Text(label.uppercase(), style = monoStyle(10))
        Spacer(Modifier.height(4.dp))
        Text(value, style = bodyStyle(14), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun GameRow(i: Int, g: Game, selected: Boolean) {
    val fg = if (selected) K.bg else K.fg
    val dim = if (selected) K.bg.copy(alpha = 0.6f) else K.dim
    Column {
        Row(
            Modifier.fillMaxWidth().height(46.dp).background(if (selected) K.fg else Color.Transparent).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("%02d".format(i + 1), style = monoStyle(10, dim), modifier = Modifier.width(48.dp))
            Text(g.title, style = bodyStyle(15, fg), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(g.system.short, style = monoStyle(10, dim))
        }
        Hairline()
    }
}

/* ---------------- apps ---------------- */

@Composable
private fun AppsScreen(apps: List<AppEntry>, sel: Int) {
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                buildAnnotatedString { append("Tus "); withStyle(serifSpan()) { append("apps") } },
                style = titleStyle(44),
            )
            Spacer(Modifier.weight(1f))
            Text("[ ${apps.size} ]", style = monoStyle(11))
        }
        Spacer(Modifier.height(20.dp))
        val state = rememberLazyGridState()
        LaunchedEffect(sel) {
            val vis = state.layoutInfo.visibleItemsInfo
            if (vis.isEmpty() || sel < vis.first().index || sel > vis.last().index) state.animateScrollToItem(max(0, sel - 6))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(6), state = state,
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(apps) { i, a -> AppTile(a, i == sel) }
        }
    }
}

@Composable
private fun AppTile(a: AppEntry, selected: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .background(if (selected) K.fg else Color.Transparent)
            .border(1.dp, if (selected) K.fg else K.line)
            .padding(14.dp),
    ) {
        if (a.icon != null) Image(a.icon, contentDescription = null, modifier = Modifier.size(44.dp))
        else Box(Modifier.size(44.dp).border(1.dp, if (selected) K.bg else K.dim), contentAlignment = Alignment.Center) {
            Text("SYS", style = monoStyle(10, if (selected) K.bg else K.dim))
        }
        Spacer(Modifier.weight(1f))
        Text(a.label, style = bodyStyle(12, if (selected) K.bg else K.fg), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/* ---------------- piezas comunes ---------------- */

/** Géneros de libretro-database en español. */
private fun genreEs(g: String): String = mapOf(
    "action" to "Acción", "adventure" to "Aventura", "shooter" to "Disparos", "sports" to "Deportes",
    "racing" to "Carreras", "driving" to "Carreras", "platform" to "Plataformas", "puzzle" to "Puzzle",
    "fighting" to "Pelea", "strategy" to "Estrategia", "simulation" to "Simulación", "role-playing" to "RPG",
    "rpg" to "RPG", "beat'em up" to "Beat 'em up", "beat 'em up" to "Beat 'em up", "music" to "Música",
    "board game" to "Mesa", "party" to "Fiesta", "educational" to "Educativo", "pinball" to "Pinball",
    "compilation" to "Compilación", "flight simulator" to "Simulador de vuelo", "horror" to "Terror",
).entries.firstOrNull { g.lowercase().startsWith(it.key) }?.value ?: g

private fun playersEs(p: String): String = when (p.trim()) {
    "1" -> "1 jugador"
    else -> "$p jugadores"
}

private fun playtime(ms: Long): String {
    if (ms < 60_000) return "—"
    val h = ms / 3_600_000; val m = (ms / 60_000) % 60
    return if (h > 0) "$h h $m min" else "$m min"
}

private fun ago(ts: Long): String {
    if (ts <= 0) return "Nunca"
    val d = ChronoUnit.DAYS.between(Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate(), LocalDate.now())
    return when (d) { 0L -> "Hoy"; 1L -> "Ayer"; else -> "Hace $d días" }
}
