package dev.krnlco.arcade.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.krnlco.arcade.GameMenuActivity
import dev.krnlco.arcade.GameSystem
import dev.krnlco.arcade.Profile
import kotlin.math.min

/** Misma escala que el launcher: 1.dp = 1 px de la maqueta 1280×720. */
@Composable
private fun Scaled(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val s = min(constraints.maxWidth / 1280f, constraints.maxHeight / 720f)
        CompositionLocalProvider(LocalDensity provides Density(s, 1f)) {
            Box(Modifier.size(1280.dp, 720.dp).align(Alignment.Center)) { content() }
        }
    }
}

/**
 * Marco krnl tipo maquinita: deja libre el centro (donde el motor dibuja el juego con su proporción)
 * y llena los lados con la consola en grande, la portada, el título y el año.
 */
@Composable
fun Bezel(visible: Boolean, aspect: Float, system: GameSystem, title: String, year: String?, art: String?) {
    if (!visible || aspect <= 0f) return
    Scaled {
        val side = ((1280f - 720f * aspect) / 2f)
        if (side < 60f) return@Scaled
        Row(Modifier.fillMaxSize()) {
            // Izquierda: la consola, vertical, sobre la matriz de puntos.
            Box(Modifier.width(side.dp).fillMaxHeight().background(K.bg).dots(13).edges(right = true)) {
                Text("krnl/arcade", style = monoStyle(8), modifier = Modifier.align(Alignment.TopStart).padding(14.dp))
                Text(
                    system.short, style = titleStyle(if (side > 200) 150 else 110),
                    modifier = Modifier.align(Alignment.Center).rotate(-90f),
                    maxLines = 1, softWrap = false,
                )
                Text(system.name.uppercase(), style = monoStyle(8), maxLines = 2,
                    modifier = Modifier.align(Alignment.BottomStart).padding(14.dp))
            }
            Spacer(Modifier.weight(1f))
            // Derecha: portada, título y año.
            Column(
                Modifier.width(side.dp).fillMaxHeight().background(K.bg).dots(13).edges().padding(14.dp),
            ) {
                Text(year?.let { "[ $it ]" } ?: "[ ${system.short} ]", style = monoStyle(8))
                Spacer(Modifier.height(14.dp))
                if (art != null) {
                    Box(Modifier.fillMaxWidth().height((side * 1.25f).dp).background(K.bg)) {
                        FileImage(art, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.height(12.dp))
                }
                Text(title, style = bodyStyle(if (side > 200) 15 else 11), maxLines = 4, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Text("ATRÁS · MENÚ", style = monoStyle(7))
            }
        }
    }
}

/** Aviso encima del juego cuando el motor no pudo abrirlo. */
@Composable
fun GameError(message: String?) {
    if (message == null) return
    Scaled {
        Box(Modifier.fillMaxSize().background(K.bg.copy(alpha = 0.85f)).padding(60.dp), contentAlignment = Alignment.BottomStart) {
            Column {
                Text("[ error ]", style = monoStyle(11))
                Spacer(Modifier.height(14.dp))
                Text(message, style = bodyStyle(18))
            }
        }
    }
}

private data class MenuItem(val label: String, val action: String?, val enabled: Boolean = true)

@Composable
fun GameMenu(system: GameSystem, hasState: Boolean, startProfile: Profile, onResult: (String, Profile?) -> Unit) {
    var profile by remember { mutableStateOf(startProfile) }
    var sel by remember { mutableIntStateOf(0) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var bezel by remember { mutableStateOf(dev.krnlco.arcade.ImageProfiles.bezel(ctx)) }
    val items = listOf(
        MenuItem("Continuar", GameMenuActivity.CONTINUE),
        MenuItem("Guardar estado", GameMenuActivity.SAVE),
        MenuItem("Cargar estado", GameMenuActivity.LOAD, enabled = hasState),
        MenuItem("Imagen: ${profile.label}", null),
        MenuItem("Marco krnl: ${if (bezel) "sí" else "no"}", "bezel"),
        MenuItem("Reiniciar", GameMenuActivity.RESET),
        MenuItem("Salir a la biblioteca", GameMenuActivity.EXIT),
    )
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Scaled {
        Row(
            Modifier
                .fillMaxSize()
                .background(K.bg.copy(alpha = 0.6f))
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { e ->
                    val b = mapKey(e.nativeKeyEvent.keyCode) ?: return@onPreviewKeyEvent false
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                    when (b) {
                        Btn.UP -> sel = (sel - 1 + items.size) % items.size
                        Btn.DOWN -> sel = (sel + 1) % items.size
                        Btn.B, Btn.START -> onResult(GameMenuActivity.CONTINUE, profile)
                        Btn.LEFT, Btn.RIGHT, Btn.A -> {
                            val it = items[sel]
                            when {
                                it.action == "bezel" -> {
                                    bezel = !bezel
                                    dev.krnlco.arcade.ImageProfiles.setBezel(ctx, bezel)
                                }
                                it.action == null -> {
                                    val all = Profile.entries
                                    val step = if (b == Btn.LEFT) -1 else 1
                                    profile = all[(all.indexOf(profile) + step + all.size) % all.size]
                                }
                                b == Btn.A && it.enabled -> it.action?.let { a -> onResult(a, profile) }
                            }
                        }
                        else -> {}
                    }
                    true
                },
        ) {
            Column(Modifier.width(460.dp).fillMaxHeight().background(K.bg).edges(right = true).padding(horizontal = 40.dp, vertical = 40.dp)) {
                Text("[ pausa ] · ${system.short}", style = monoStyle(11))
                Spacer(Modifier.height(14.dp))
                Text(accentTitle("krnl/", "arcade"), style = titleStyle(44))
                Spacer(Modifier.height(30.dp))
                items.forEachIndexed { i, it ->
                    val on = i == sel
                    val color = when { on -> K.bg; !it.enabled -> K.fg.copy(alpha = 0.3f); else -> K.fg }
                    Row(
                        Modifier.fillMaxWidth().background(if (on) K.fg else Color.Transparent).padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(it.label, style = bodyStyle(16, color), modifier = Modifier.weight(1f))
                        if (it.action == null || it.action == "bezel") Text("‹ ›", style = monoStyle(11, color))
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("A ELEGIR · B VOLVER AL JUEGO", style = monoStyle(10))
            }
        }
    }
}
