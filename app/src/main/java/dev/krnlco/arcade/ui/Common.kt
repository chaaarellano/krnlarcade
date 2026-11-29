package dev.krnlco.arcade.ui

import android.view.KeyEvent as AKey
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.krnlco.arcade.Images

internal enum class Btn { UP, DOWN, LEFT, RIGHT, A, B, X, Y, L1, R1, L2, R2, START, SELECT }

// Control del RP5 + teclado (para probar en emulador o con teclado USB).
internal fun mapKey(code: Int): Btn? = when (code) {
    AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_W -> Btn.UP
    AKey.KEYCODE_DPAD_DOWN, AKey.KEYCODE_S -> Btn.DOWN
    AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_A -> Btn.LEFT
    AKey.KEYCODE_DPAD_RIGHT, AKey.KEYCODE_D -> Btn.RIGHT
    AKey.KEYCODE_BUTTON_A, AKey.KEYCODE_ENTER, AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_SPACE -> Btn.A
    AKey.KEYCODE_BUTTON_B, AKey.KEYCODE_ESCAPE, AKey.KEYCODE_BACK -> Btn.B
    AKey.KEYCODE_BUTTON_X, AKey.KEYCODE_F -> Btn.X
    AKey.KEYCODE_BUTTON_Y, AKey.KEYCODE_R -> Btn.Y
    AKey.KEYCODE_BUTTON_L1, AKey.KEYCODE_Q -> Btn.L1
    AKey.KEYCODE_BUTTON_R1, AKey.KEYCODE_E -> Btn.R1
    AKey.KEYCODE_BUTTON_L2, AKey.KEYCODE_1 -> Btn.L2
    AKey.KEYCODE_BUTTON_R2, AKey.KEYCODE_2 -> Btn.R2
    AKey.KEYCODE_BUTTON_START, AKey.KEYCODE_TAB -> Btn.START
    AKey.KEYCODE_BUTTON_SELECT -> Btn.SELECT
    else -> null
}

@Composable
internal fun Hairline() = Box(Modifier.fillMaxWidth().height(1.dp).background(K.line))

internal fun serifSpan() = SpanStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)

/** Título con la palabra acento en Instrument Serif itálica, como en krnlco.dev. */
internal fun accentTitle(title: String, accent: String) =
    buildAnnotatedString { append("$title "); withStyle(serifSpan()) { append(accent) } }

@Composable
internal fun Notice(kicker: String, title: String, accent: String, body: String) {
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 48.dp), verticalArrangement = Arrangement.Bottom) {
        Text(kicker, style = monoStyle(11))
        Spacer(Modifier.height(20.dp))
        Text(accentTitle(title, accent), style = titleStyle(76))
        if (body.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(body, style = bodyStyle(16, K.dim), modifier = Modifier.widthIn(max = 1000.dp))
        }
    }
}

/** Líneas finas arriba/abajo/derecha. */
internal fun Modifier.edges(top: Boolean = false, bottom: Boolean = false, right: Boolean = false) = drawBehind {
    val w = 1.dp.toPx()
    if (top) drawRect(K.line, Offset.Zero, Size(size.width, w))
    if (bottom) drawRect(K.line, Offset(0f, size.height - w), Size(size.width, w))
    if (right) drawRect(K.line, Offset(size.width - w, 0f), Size(w, size.height))
}

internal fun Modifier.hairlines() = edges(top = true, bottom = true)

/** Matriz de puntos, como el fondo de krnlco.dev. */
internal fun Modifier.dots(stepDp: Int = 13) = drawBehind {
    val step = stepDp.dp.toPx(); val r = 1.dp.toPx()
    var y = step / 2
    while (y < size.height) {
        var x = step / 2
        while (x < size.width) { drawCircle(K.dot, r, Offset(x, y)); x += step }
        y += step
    }
}

@Composable
internal fun ActionButton(key: String, label: String, filled: Boolean) {
    val fg = if (filled) K.bg else K.fg
    Row(
        Modifier
            .background(if (filled) K.fg else Color.Transparent)
            .border(1.dp, K.fg)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("[$key]", style = monoStyle(10, if (filled) K.bg.copy(alpha = 0.6f) else K.dim))
        Spacer(Modifier.width(10.dp))
        Text(label.uppercase(), style = monoStyle(11, fg))
    }
}

/** Pestaña tipo chip: bloque blanco si está activa. */
@Composable
internal fun Chip(label: String, on: Boolean) {
    Text(
        label.uppercase(), style = monoStyle(10, if (on) K.bg else K.fg),
        modifier = Modifier
            .background(if (on) K.fg else Color.Transparent)
            .border(1.dp, if (on) K.fg else K.fg.copy(alpha = 0.3f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
internal fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(2.dp).background(K.line)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(K.fg))
    }
}

/** Imagen de internet (portadas de la Tienda). Píxel nítido para capturas de consolas retro. */
@Composable
internal fun NetImage(url: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, url) { value = url?.let { Images.url(ctx, it) } }
    img?.let { Image(it, contentDescription = null, modifier = modifier, contentScale = contentScale, filterQuality = FilterQuality.None) }
}

/** Imagen local (portadas guardadas en ROMs/<sistema>/media/). */
@Composable
internal fun FileImage(path: String?, modifier: Modifier = Modifier) {
    val img by produceState<ImageBitmap?>(null, path) { value = path?.let { Images.file(it) } }
    img?.let { Image(it, contentDescription = null, modifier = modifier, contentScale = ContentScale.Fit, filterQuality = FilterQuality.None) }
}

internal fun sizeLabel(bytes: Long): String = when {
    bytes < 0 -> "—"
    bytes < 1024 * 1024 -> "${(bytes + 1023) / 1024} KB"
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1048576.0)
    else -> "%.1f GB".format(bytes / 1073741824.0)
}
