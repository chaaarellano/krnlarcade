package dev.krnlco.arcade.ui

import android.content.Context
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.krnlco.arcade.BuildConfig
import dev.krnlco.arcade.Cores
import dev.krnlco.arcade.Game
import dev.krnlco.arcade.GameSystem
import dev.krnlco.arcade.ImageProfiles
import dev.krnlco.arcade.Launcher
import dev.krnlco.arcade.Lock
import dev.krnlco.arcade.Updater
import dev.krnlco.arcade.Profile
import dev.krnlco.arcade.RetroArchCore
import dev.krnlco.arcade.SYSTEMS
import dev.krnlco.arcade.Scanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private val SECTIONS = listOf("Imagen", "Emuladores", "Sistema", "Almacenamiento", "Acerca de")
private const val S_ENGINE = 1
internal const val S_SYSTEM = 2
private const val S_STORAGE = 3
internal const val S_ABOUT = 4

/**
 * Enlace de "regálame un café" (Ko-fi, Buy Me a Coffee, GitHub Sponsors…).
 * EDITA aquí cuando exista la cuenta; vacío = se muestra "pronto".
 */
internal const val DONATE_URL = "https://www.regalameuncafe.com/krnlco"

/** Opciones por sistema: null = usa el perfil general. */
private val OVERRIDES: List<Profile?> = listOf(null) + Profile.entries

internal class SettingsModel {
    var section by mutableIntStateOf(0)
    /** 0 = tarjetas de perfil, 1 = tabla por sistema. */
    var zone by mutableIntStateOf(0)
    var card by mutableIntStateOf(0)
    var row by mutableIntStateOf(0)
    /** Sube cuando cambia un ajuste guardado, para redibujar. */
    var rev by mutableIntStateOf(0)
}

private fun usesRetroArch(ctx: Context, sys: GameSystem) = Launcher.usesEngine(ctx, sys) || Launcher.pick(ctx, sys) is RetroArchCore

internal fun onSettingsBtn(b: Btn, m: SettingsModel, ctx: Context, goBack: () -> Unit): String? {
    when (b) {
        Btn.L1 -> { m.section = (m.section - 1 + SECTIONS.size) % SECTIONS.size; return null }
        Btn.R1 -> { m.section = (m.section + 1) % SECTIONS.size; return null }
        Btn.B -> { goBack(); return null }
        else -> {}
    }
    if (m.section == S_ENGINE) {
        when (b) {
            Btn.A -> {
                if (Cores.busy) return "Ya se están instalando"
                if (Cores.all().all { Cores.installed(ctx, it) }) return "Todos los emuladores ya están instalados"
                Cores.installMissing(ctx) { m.rev++ }
                return "Instalando emuladores…"
            }
            Btn.Y -> {
                Cores.setEnabled(ctx, !Cores.enabled(ctx)); m.rev++
                return if (Cores.enabled(ctx)) "Los juegos abren con el motor krnl" else "Los juegos abren con RetroArch y compañía"
            }
            else -> return null
        }
    }
    if (m.section == S_SYSTEM) {
        when (b) {
            Btn.A -> {
                if (Lock.enabled(ctx)) { Lock.setEnabled(ctx, false); m.rev++; return "Pantalla de bloqueo krnl apagada" }
                Lock.setEnabled(ctx, true); m.rev++
                if (!Lock.canShow(ctx)) {
                    Launcher.openApp(ctx, android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}")))
                    return "Activa \"Mostrar sobre otras apps\" y regresa"
                }
                return "Pantalla de bloqueo krnl activa"
            }
            Btn.Y -> {
                if (Updater.available != null) { Updater.install(ctx); return "Descargando la versión nueva…" }
                Updater.check(); return "Buscando actualizaciones…"
            }
            Btn.X -> return Launcher.openApp(ctx, android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
                ?: "Pon el bloqueo de pantalla en \"Ninguno\" o \"Deslizar\""
            else -> return null
        }
    }
    if (m.section == S_ABOUT && b == Btn.A && DONATE_URL.isNotEmpty()) {
        return Launcher.openApp(ctx, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(DONATE_URL)))
    }
    if (m.section != 0) return null
    if (m.zone == 0) when (b) {
        Btn.LEFT -> m.card = max(0, m.card - 1)
        Btn.RIGHT -> m.card = min(Profile.entries.lastIndex, m.card + 1)
        Btn.DOWN -> { m.zone = 1; m.row = 0 }
        Btn.A -> {
            val p = Profile.entries[m.card]
            ImageProfiles.setGlobal(ctx, p); ImageProfiles.setOn(ctx, true); m.rev++
            return "Perfil ${p.label} activo para RetroArch"
        }
        Btn.Y -> {
            ImageProfiles.setOn(ctx, false); m.rev++
            return "Perfiles apagados: RetroArch usa su propia configuración"
        }
        else -> {}
    } else when (b) {
        Btn.UP -> if (m.row == 0) m.zone = 0 else m.row--
        Btn.DOWN -> m.row = min(SYSTEMS.lastIndex, m.row + 1)
        Btn.LEFT, Btn.RIGHT, Btn.A -> {
            val sys = SYSTEMS[m.row]
            if (!usesRetroArch(ctx, sys)) return "${sys.short}: se ajusta dentro de su emulador"
            val cur = OVERRIDES.indexOf(ImageProfiles.override(ctx, sys))
            val next = OVERRIDES[(cur + (if (b == Btn.LEFT) -1 else 1) + OVERRIDES.size) % OVERRIDES.size]
            ImageProfiles.setOverride(ctx, sys, next); m.rev++
            if (!ImageProfiles.isOn(ctx) && !Launcher.usesEngine(ctx, sys)) return "Activa un perfil arriba (A) para que RetroArch lo use"
        }
        else -> {}
    }
    return null
}

@Composable
internal fun SettingsScreen(m: SettingsModel, games: List<Game>) {
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(250.dp).fillMaxHeight().edges(right = true).padding(top = 24.dp)) {
            SECTIONS.forEachIndexed { i, s ->
                val on = i == m.section
                Text(
                    "%02d %s".format(i + 1, s).uppercase(), style = monoStyle(11, if (on) K.bg else K.dim),
                    modifier = Modifier.fillMaxWidth().background(if (on) K.fg else Color.Transparent).padding(horizontal = 28.dp, vertical = 12.dp),
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(start = 36.dp, end = 40.dp, top = 22.dp)) {
            when (m.section) {
                0 -> ImageSection(m)
                S_ENGINE -> EngineSection(m)
                S_SYSTEM -> SystemSection(m)
                S_STORAGE -> StorageSection(games)
                else -> AboutSection()
            }
        }
    }
}

@Composable
private fun ImageSection(m: SettingsModel) {
    val ctx = LocalContext.current
    val rev = m.rev // se lee para redibujar al cambiar un ajuste
    val on = ImageProfiles.isOn(ctx)
    val global = ImageProfiles.global(ctx)

    Column(Modifier.fillMaxSize()) {
        Text(accentTitle("Cómo se ve,", "tú decides."), style = titleStyle(40))
        Spacer(Modifier.height(8.dp))
        Text(
            "[ motor krnl: ${global.label} ] · " + if (on) "RetroArch también usa el perfil" else "RetroArch: su propia configuración (A para aplicarle el perfil)",
            style = monoStyle(10, K.fg), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Profile.entries.forEachIndexed { i, p ->
                ProfileCard(p, focused = m.zone == 0 && m.card == i, active = on && global == p, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().edges(bottom = true).padding(bottom = 8.dp)) {
            HeaderCell("Sistema", 0.9f); HeaderCell("Perfil", 1.4f); HeaderCell("Escala", 0.9f); HeaderCell("Filtro", 1.3f); HeaderCell("Emulador", 1.5f)
        }
        val state = rememberLazyListState()
        LaunchedEffect(m.row, m.zone) {
            if (m.zone != 1) return@LaunchedEffect
            val vis = state.layoutInfo.visibleItemsInfo
            if (vis.isEmpty() || m.row <= vis.first().index || m.row >= vis.last().index) state.animateScrollToItem(max(0, m.row - 2))
        }
        LazyColumn(state = state, modifier = Modifier.weight(1f)) {
            itemsIndexed(SYSTEMS, key = { _, s -> s.id }) { i, s -> SystemRow(s, focused = m.zone == 1 && m.row == i, on = on, global = global, rev = rev) }
        }
    }
}

@Composable
private fun RowScope.HeaderCell(label: String, w: Float) =
    Text(label.uppercase(), style = monoStyle(9), modifier = Modifier.weight(w))

@Composable
@Suppress("UNUSED_PARAMETER")
private fun SystemRow(s: GameSystem, focused: Boolean, on: Boolean, global: Profile, rev: Int) {
    val ctx = LocalContext.current
    val engine = Launcher.usesEngine(ctx, s)
    val ra = engine || Launcher.pick(ctx, s) is RetroArchCore
    val ov = ImageProfiles.override(ctx, s)
    val eff = ov ?: global
    val fg = if (focused) K.bg else if (engine || (ra && on)) K.fg else K.dim
    Row(
        Modifier.fillMaxWidth().height(40.dp).background(if (focused) K.fg else Color.Transparent).edges(bottom = true),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cell(s.short, 0.9f, fg)
        Cell(if (!ra) "—" else ov?.label ?: "${global.label} · general", 1.4f, fg)
        Cell(if (!ra) "—" else eff.scale, 0.9f, fg)
        Cell(if (!ra) "—" else eff.filter, 1.3f, fg)
        Cell(Launcher.label(ctx, s), 1.5f, fg)
    }
}

@Composable
private fun RowScope.Cell(text: String, w: Float, color: Color) =
    Text(text, style = bodyStyle(12, color), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(w).padding(end = 8.dp))

@Composable
private fun ProfileCard(p: Profile, focused: Boolean, active: Boolean, modifier: Modifier) {
    val fg = if (focused) K.bg else K.fg
    Column(modifier.height(150.dp).border(1.dp, if (focused) K.fg else K.line).background(if (focused) K.fg else Color.Transparent)) {
        Box(Modifier.fillMaxWidth().height(54.dp).background(K.bg).drawBehind { preview(p) })
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.label, style = bodyStyle(15, fg), modifier = Modifier.weight(1f))
                if (active) Text("[ activo ]", style = monoStyle(9, fg))
            }
            Spacer(Modifier.height(4.dp))
            Text(p.desc, style = bodyStyle(11, if (focused) K.bg.copy(alpha = 0.7f) else K.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Muestra de cómo se ve cada perfil: píxeles, píxeles grandes y suaves, o líneas de barrido. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.preview(p: Profile) {
    val cell = (if (p == Profile.NITIDO) 18 else 12).dp.toPx()
    var y = 0f; var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) 0f else cell
        while (x < size.width) {
            drawRect(Color.White.copy(alpha = if (p == Profile.NITIDO) 0.85f else 1f), Offset(x, y), Size(cell, cell))
            x += cell * 2
        }
        y += cell; row++
    }
    if (p == Profile.CRT) {
        val line = 3.dp.toPx()
        var sy = 0f
        while (sy < size.height) { drawRect(Color.Black.copy(alpha = 0.6f), Offset(0f, sy), Size(size.width, line / 2)); sy += line }
    }
}

@Composable
private fun EngineSection(m: SettingsModel) {
    val ctx = LocalContext.current
    val rev = m.rev + Cores.revision
    val cores = Cores.all()
    val done = cores.count { Cores.installed(ctx, it) }
    val on = Cores.enabled(ctx)
    Column(Modifier.fillMaxSize()) {
        Text(accentTitle("Los emuladores,", "adentro."), style = titleStyle(40))
        Spacer(Modifier.height(8.dp))
        Text(
            "[ $done de ${cores.size} instalados ] · " + if (on) "motor krnl activo" else "motor krnl apagado: se usa RetroArch",
            style = monoStyle(10, if (on) K.fg else K.dim),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Los juegos corren dentro de krnl/arcade: sin apps extra, con menú de pausa (Atrás o Select + Start), estados guardados y regreso directo a la Biblioteca. Los núcleos se bajan del servidor oficial de libretro. PS2, GameCube, PSP y Dreamcast siguen con su emulador externo.",
            style = bodyStyle(12, K.dim),
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().edges(bottom = true).padding(bottom = 8.dp)) {
            HeaderCell("Sistemas", 1.6f); HeaderCell("Núcleo", 1.4f); HeaderCell("Estado", 1.2f)
        }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(cores, key = { _, c -> c }) { _, core ->
                val systems = Cores.INTERNAL.filterValues { it == core }.keys.mapNotNull { id -> SYSTEMS.firstOrNull { it.id == id }?.short }
                val p = Cores.progress[core]
                val status = when {
                    p != null -> "${(p * 100).toInt()}%"
                    Cores.failed[core] != null -> "Error · A reintenta"
                    Cores.installed(ctx, core) -> "Instalado"
                    else -> "No instalado"
                }
                Row(Modifier.fillMaxWidth().height(38.dp).edges(bottom = true), verticalAlignment = Alignment.CenterVertically) {
                    Cell(systems.joinToString(" · "), 1.6f, K.fg)
                    Cell(Cores.LABELS[core] ?: core, 1.4f, K.dim)
                    Cell(status, 1.2f, if (status == "Instalado") K.fg else K.dim)
                }
                check(rev >= 0) // redibuja la fila cuando cambia una instalación
            }
        }
    }
}

@Composable
private fun SystemSection(m: SettingsModel) {
    val ctx = LocalContext.current
    check(m.rev >= 0) // redibuja al cambiar un ajuste
    val on = Lock.enabled(ctx)
    val perm = Lock.canShow(ctx)
    Column(Modifier.fillMaxSize()) {
        Text(accentTitle("Tu", "sistema."), style = titleStyle(40))
        Spacer(Modifier.height(18.dp))
        listOf(
            "Pantalla de bloqueo" to when {
                on && perm -> "krnl · activa. Al prender la pantalla sale la de krnl; A para entrar."
                on -> "Falta el permiso \"Mostrar sobre otras apps\". Presiona A para darlo."
                else -> "Apagada: se usa la de Android. Presiona A para usar la de krnl."
            },
            "Bloqueo de Android" to "Para que no salga después de la de krnl, ponlo en \"Ninguno\" o \"Deslizar\" (X abre esos ajustes).",
            "Actualizar" to (Updater.progress?.let { "Descargando ${(it * 100).toInt()}%…" }
                ?: Updater.status?.let { "$it." }
                ?: "Presiona Y para buscar una versión nueva. También puedes arrastrar el .apk en la página de Wi-Fi.") ,
            "Versión" to "krnl/arcade ${BuildConfig.VERSION_NAME}",
        ).forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().edges(bottom = true).padding(vertical = 12.dp)) {
                Text(k.uppercase(), style = monoStyle(10), modifier = Modifier.width(230.dp))
                Text(v, style = bodyStyle(13, if ((k == "Pantalla de bloqueo" && on && perm) || (k == "Actualizar" && Updater.available != null)) K.fg else K.dim), modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StorageSection(games: List<Game>) {
    val ctx = LocalContext.current
    val volumes by produceState(emptyList<Triple<String, Long, Long>>()) {
        value = withContext(Dispatchers.IO) {
            val sm = ctx.getSystemService(StorageManager::class.java)
            sm.storageVolumes.mapNotNull { v ->
                val dir = v.directory ?: return@mapNotNull null
                runCatching { StatFs(dir.absolutePath).let { Triple(v.getDescription(ctx), it.availableBytes, it.totalBytes) } }.getOrNull()
            }
        }
    }
    val roms by produceState("") { value = withContext(Dispatchers.IO) { Scanner.romRoots(ctx).firstOrNull()?.absolutePath ?: "—" } }

    Column(Modifier.fillMaxSize()) {
        Text(accentTitle("Tu", "espacio."), style = titleStyle(40))
        Spacer(Modifier.height(18.dp))
        volumes.forEach { (name, free, total) ->
            Column(Modifier.fillMaxWidth().edges(bottom = true).padding(vertical = 12.dp)) {
                Row {
                    Text(name, style = bodyStyle(15), modifier = Modifier.weight(1f))
                    Text("${sizeLabel(free)} LIBRES DE ${sizeLabel(total)}", style = monoStyle(10))
                }
                Spacer(Modifier.height(8.dp))
                ProgressBar(if (total > 0) 1f - free.toFloat() / total else 0f)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("CARPETA DE JUEGOS", style = monoStyle(9))
        Spacer(Modifier.height(4.dp))
        Text(roms, style = bodyStyle(13, K.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(16.dp))
        Text("JUEGOS POR SISTEMA", style = monoStyle(9))
        Spacer(Modifier.height(4.dp))
        val counts = SYSTEMS.mapNotNull { s -> games.count { it.system == s }.takeIf { it > 0 }?.let { "${s.short} · $it" } }
        Text(if (counts.isEmpty()) "Ninguno todavía" else counts.joinToString("    "), style = bodyStyle(13, K.dim))
    }
}

@Composable
private fun AboutSection() {
    Column(Modifier.fillMaxSize()) {
        Text(accentTitle("krnl/", "arcade"), style = titleStyle(52))
        Spacer(Modifier.height(10.dp))
        Text("VERSIÓN ${BuildConfig.VERSION_NAME} · HECHO POR KRNLCO · KRNLCO.DEV", style = monoStyle(10))
        Spacer(Modifier.height(22.dp))
        listOf(
            "Tienda" to "Homebrew Hub (hh.gbdev.io): solo juegos con licencia declarada, nunca hacks de juegos comerciales.",
            "Tu colección" to "Solo tus propias copias. krnl/arcade nunca incluye ni enlaza ROMs comerciales.",
            "Imagen" to "Perfiles para RetroArch con shaders krnl. Los demás emuladores se ajustan dentro de cada uno.",
            "Fuentes" to "Geist, Geist Mono e Instrument Serif, con licencia SIL Open Font License 1.1.",
            "Apoya el proyecto" to if (DONATE_URL.isEmpty()) "Pronto: un enlace para regalarnos un café." else "Regálanos un café: presiona A · $DONATE_URL",
        ).forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().edges(bottom = true).padding(vertical = 12.dp)) {
                Text(k.uppercase(), style = monoStyle(10), modifier = Modifier.width(190.dp))
                Text(v, style = bodyStyle(13, K.dim), modifier = Modifier.weight(1f))
            }
        }
    }
}
