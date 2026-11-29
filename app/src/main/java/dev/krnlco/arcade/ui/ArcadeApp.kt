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
import dev.krnlco.arcade.Game
import dev.krnlco.arcade.Launcher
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

private enum class Btn { UP, DOWN, LEFT, RIGHT, A, B, X, Y, L1, R1, L2, R2, START, SELECT }

// Control del RP5 + teclado (para probar en emulador o con teclado USB).
private fun mapKey(code: Int): Btn? = when (code) {
    AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_W -> Btn.UP
    AKey.KEYCODE_DPAD_DOWN, AKey.KEYCODE_S -> Btn.DOWN
    AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_A -> Btn.LEFT
    AKey.KEYCODE_DPAD_RIGHT, AKey.KEYCODE_D -> Btn.RIGHT
    AKey.KEYCODE_BUTTON_A, AKey.KEYCODE_ENTER, AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_SPACE -> Btn.A
    AKey.KEYCODE_BUTTON_B, AKey.KEYCODE_ESCAPE, AKey.KEYCODE_BACK -> Btn.B
    AKey.KEYCODE_BUTTON_X, AKey.KEYCODE_F -> Btn.X
    AKey.KEYCODE_BUTTON_Y -> Btn.Y
    AKey.KEYCODE_BUTTON_L1, AKey.KEYCODE_Q -> Btn.L1
    AKey.KEYCODE_BUTTON_R1, AKey.KEYCODE_E -> Btn.R1
    AKey.KEYCODE_BUTTON_L2, AKey.KEYCODE_1 -> Btn.L2
    AKey.KEYCODE_BUTTON_R2, AKey.KEYCODE_2 -> Btn.R2
    AKey.KEYCODE_BUTTON_START, AKey.KEYCODE_TAB -> Btn.START
    AKey.KEYCODE_BUTTON_SELECT -> Btn.SELECT
    else -> null
}

private val TABS = listOf("Biblioteca", "Apps", "Tienda", "Descargas", "Ajustes")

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

/** Cuánto más grande va el texto respecto a la maqueta. EDITA aquí si se ve chico o grande. */
private const val TEXT_SCALE = 1.3f

/** Escala la UI para que 1.dp = 1 px de la maqueta (1280×720), en cualquier pantalla 16:9. */
@Composable
fun ArcadeApp(data: ArcadeData, actions: ArcadeActions) {
    BoxWithConstraints(Modifier.fillMaxSize().background(K.bg)) {
        val s = min(constraints.maxWidth / 1280f, constraints.maxHeight / 720f)
        // TEXT_SCALE: la maqueta está pensada a tamaño de monitor; en 5.5" el texto necesita ser más grande.
        CompositionLocalProvider(LocalDensity provides Density(s, TEXT_SCALE)) {
            Box(Modifier.size(1280.dp, 720.dp).align(Alignment.Center)) {
                Screen(data, actions)
            }
        }
    }
}

@Composable
private fun Screen(data: ArcadeData, actions: ArcadeActions) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var filterIdx by remember { mutableIntStateOf(0) }
    var selPath by remember { mutableStateOf<String?>(null) }
    var appSel by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }

    val filters = remember(data.games, data.revision) { buildFilters(data.games, data.store) }
    val fi = filterIdx.coerceIn(0, max(0, filters.lastIndex))
    val filter = filters.getOrNull(fi)
    val list = filter?.games.orEmpty()
    val selIdx = list.indexOfFirst { it.path == selPath }.let { if (it < 0) 0 else it }
    val game = list.getOrNull(selIdx)
    val apps by produceState(emptyList<AppEntry>(), data.revision) {
        value = withContext(Dispatchers.IO) { loadApps(ctx) }
    }

    LaunchedEffect(msg) { if (msg != null) { delay(3500); msg = null } }
    LaunchedEffect(data.revision) { runCatching { focus.requestFocus() } }

    fun onBtn(b: Btn) {
        if (b == Btn.L2) { tab = (tab + TABS.size - 1) % TABS.size; return }
        if (b == Btn.R2) { tab = (tab + 1) % TABS.size; return }
        when (tab) {
            0 -> when (b) {
                Btn.UP -> list.getOrNull(selIdx - 1)?.let { selPath = it.path }
                Btn.DOWN -> list.getOrNull(selIdx + 1)?.let { selPath = it.path }
                Btn.LEFT, Btn.L1 -> if (filters.isNotEmpty()) { filterIdx = (fi - 1 + filters.size) % filters.size; selPath = null }
                Btn.RIGHT, Btn.R1 -> if (filters.isNotEmpty()) { filterIdx = (fi + 1) % filters.size; selPath = null }
                Btn.A -> if (!data.hasPermission) msg = actions.requestPermission() else game?.let { msg = actions.launchGame(it) }
                Btn.X -> game?.let { actions.toggleFavorite(it) }
                Btn.SELECT -> { actions.rescan(); msg = "Buscando juegos…" }
                Btn.START -> tab = 1
                else -> {}
            }
            1 -> when (b) {
                Btn.LEFT -> appSel = max(0, appSel - 1)
                Btn.RIGHT -> appSel = min(apps.lastIndex, appSel + 1)
                Btn.UP -> appSel = max(0, appSel - 6)
                Btn.DOWN -> appSel = min(apps.lastIndex, appSel + 6)
                Btn.A -> apps.getOrNull(appSel)?.let { msg = actions.openIntent(it.intent) }
                Btn.B, Btn.START -> tab = 0
                else -> {}
            }
            else -> if (b == Btn.B || b == Btn.START) tab = 0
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
                0 -> LibraryScreen(data, filter, list, selIdx, game)
                1 -> AppsScreen(apps, appSel)
                2 -> Notice("[ próximamente ]", "Tienda", "legal.", "Homebrew de itch.io y Homebrew Hub, y tu propia colección. Nunca ROMs comerciales.")
                3 -> Notice("[ próximamente ]", "Tus", "descargas.", "Homebrew gratis a la izquierda; tu colección sincronizando desde la Mac a la derecha.")
                else -> Notice("[ próximamente ]", "Ajustes de", "imagen.", "Perfiles Original, Nítido y CRT, con resolución interna, proporción, filtro y marco por sistema.")
            }
        }
        val hints = when (tab) {
            0 -> if (data.hasPermission) listOf("A" to "Jugar", "X" to "Favorito", "L1 R1" to "Lista", "L2 R2" to "Sección", "SELECT" to "Buscar")
                 else listOf("A" to "Dar permiso", "L2 R2" to "Sección")
            1 -> listOf("A" to "Abrir", "B" to "Volver", "L2 R2" to "Sección")
            else -> listOf("B" to "Volver", "L2 R2" to "Sección")
        }
        val right = when (tab) {
            0 -> "${data.games.size} juegos"
            1 -> "${apps.size} apps"
            else -> ""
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
            style = TextStyle(fontFamily = Geist, fontWeight = FontWeight(600), fontSize = 20.sp, letterSpacing = (-0.6).sp, color = K.fg),
        )
        Spacer(Modifier.width(48.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TABS.forEachIndexed { i, t ->
                val on = i == tab
                val color = when { on -> K.bg; i >= 2 -> K.fg.copy(alpha = 0.3f); else -> K.dim }
                Text(
                    t.uppercase(), style = monoStyle(11, color),
                    modifier = Modifier.background(if (on) K.fg else Color.Transparent).padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(status, style = monoStyle(11))
    }
    Hairline()
}

@Composable
private fun Footer(hints: List<Pair<String, String>>, msg: String?, right: String) {
    Hairline()
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        hints.forEach { (k, label) ->
            Text(k, style = monoStyle(10, K.bg), modifier = Modifier.background(K.fg).padding(horizontal = 5.dp, vertical = 2.dp))
            Spacer(Modifier.width(8.dp))
            Text(label.uppercase(), style = monoStyle(11))
            Spacer(Modifier.width(24.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(msg ?: right, style = monoStyle(11, if (msg != null) K.fg else K.dim), maxLines = 1)
    }
}

@Composable
private fun Hairline() = Box(Modifier.fillMaxWidth().height(1.dp).background(K.line))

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
        else -> Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 24.dp, bottom = 24.dp)) {
            ArtPanel(game)
            Spacer(Modifier.width(40.dp))
            Details(data, filter, list, selIdx, game)
        }
    }
}

@Composable
private fun ArtPanel(game: Game?) {
    Box(
        Modifier
            .width(580.dp)
            .fillMaxHeight()
            .border(1.dp, K.line)
            .drawBehind {
                // Matriz de puntos, como el fondo de krnlco.dev
                val step = 13.dp.toPx(); val r = 1.dp.toPx()
                var y = step / 2
                while (y < size.height) {
                    var x = step / 2
                    while (x < size.width) { drawCircle(K.dot, r, Offset(x, y)); x += step }
                    y += step
                }
            },
    ) {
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
                    Text("[ sin arte ]", style = monoStyle(11), modifier = Modifier.align(Alignment.TopStart).padding(20.dp))
                    Text(g.system.short, style = titleStyle(190), modifier = Modifier.align(Alignment.Center))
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
        val emu = remember(game.system, data.revision) { Launcher.pick(ctx, game.system)?.label ?: "No instalado" }
        val fav = remember(game.path, data.revision) { game.path in data.store.favorites() }

        Text("[ ${game.system.short} ] · ${game.system.name.uppercase()}", style = monoStyle(11))
        Spacer(Modifier.height(14.dp))
        Text(game.title, style = titleStyle(46), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(22.dp))

        Row(Modifier.fillMaxWidth().hairlines()) {
            Spec("Formato", game.ext.uppercase())
            Spec("Emulador", emu.substringAfter("· "))
            Spec("Tiempo jugado", playtime(data.store.playtime(game.path)))
            Spec("Última vez", ago(data.store.lastPlayed(game.path)))
        }
        Spacer(Modifier.height(20.dp))

        Row {
            ActionButton("A", "Jugar", filled = true)
            Spacer(Modifier.width(10.dp))
            ActionButton("X", if (fav) "En favoritos" else "Favorito", filled = fav)
        }
        Spacer(Modifier.height(26.dp))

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
    Column(Modifier.weight(1f).padding(vertical = 14.dp).padding(end = 12.dp)) {
        Text(label.uppercase(), style = monoStyle(10))
        Spacer(Modifier.height(8.dp))
        Text(value, style = bodyStyle(15), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ActionButton(key: String, label: String, filled: Boolean) {
    val fg = if (filled) K.bg else K.fg
    Row(
        Modifier
            .background(if (filled) K.fg else Color.Transparent)
            .border(1.dp, K.fg)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("[$key]", style = monoStyle(11, if (filled) K.bg.copy(alpha = 0.6f) else K.dim))
        Spacer(Modifier.width(10.dp))
        Text(label.uppercase(), style = monoStyle(12, fg))
    }
}

@Composable
private fun GameRow(i: Int, g: Game, selected: Boolean) {
    val fg = if (selected) K.bg else K.fg
    val dim = if (selected) K.bg.copy(alpha = 0.6f) else K.dim
    Column {
        Row(
            Modifier.fillMaxWidth().height(38.dp).background(if (selected) K.fg else Color.Transparent).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("%02d".format(i + 1), style = monoStyle(10, dim), modifier = Modifier.width(36.dp))
            Text(g.title, style = bodyStyle(16, fg), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
            .height(124.dp)
            .background(if (selected) K.fg else Color.Transparent)
            .border(1.dp, if (selected) K.fg else K.line)
            .padding(14.dp),
    ) {
        if (a.icon != null) Image(a.icon, contentDescription = null, modifier = Modifier.size(44.dp))
        else Box(Modifier.size(44.dp).border(1.dp, if (selected) K.bg else K.dim), contentAlignment = Alignment.Center) {
            Text("SYS", style = monoStyle(10, if (selected) K.bg else K.dim))
        }
        Spacer(Modifier.weight(1f))
        Text(a.label, style = bodyStyle(13, if (selected) K.bg else K.fg), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/* ---------------- piezas comunes ---------------- */

private fun serifSpan() = SpanStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)

@Composable
private fun Notice(kicker: String, title: String, accent: String, body: String) {
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 48.dp), verticalArrangement = Arrangement.Bottom) {
        Text(kicker, style = monoStyle(11))
        Spacer(Modifier.height(20.dp))
        Text(buildAnnotatedString { append("$title "); withStyle(serifSpan()) { append(accent) } }, style = titleStyle(84))
        if (body.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(body, style = bodyStyle(17, K.dim).copy(lineHeight = 26.sp), modifier = Modifier.widthIn(max = 760.dp))
        }
    }
}

private fun Modifier.hairlines() = drawBehind {
    val w = 1.dp.toPx()
    drawRect(K.line, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(size.width, w))
    drawRect(K.line, topLeft = Offset(0f, size.height - w), size = androidx.compose.ui.geometry.Size(size.width, w))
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
