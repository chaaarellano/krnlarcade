@file:OptIn(ExperimentalTextApi::class)

package dev.krnlco.arcade.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.krnlco.arcade.R

// Tokens tomados de krnlco.dev. Todas las medidas de la UI están en "px de maqueta" (1280×720):
// ArcadeApp escala la densidad para que 1.dp = 1 px de la maqueta en cualquier pantalla.
object K {
    val bg = Color.Black
    val fg = Color.White
    val dim = Color(0x8CFFFFFF)     // rgba(255,255,255,.55)
    val line = Color(0x24FFFFFF)    // rgba(255,255,255,.14)
    val dot = Color(0x29FFFFFF)     // rgba(255,255,255,.16)
    val ease = CubicBezierEasing(0.7f, 0f, 0.2f, 1f)
}

private fun geist(w: Int) = Font(
    R.font.geist, FontWeight(w), FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)
private fun mono(w: Int) = Font(
    R.font.geist_mono, FontWeight(w), FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)

val Geist = FontFamily(geist(400), geist(500), geist(600))
val GeistMono = FontFamily(mono(400), mono(500))
val Serif = FontFamily(Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic))

// La maqueta está pensada a tamaño de monitor. En la pantalla de 5.5" del RP5 el texto chico
// necesita crecer mucho más que el grande, así que cada estilo tiene su propio factor.
// EDITA estos números si algo se ve chico o grande en la consola.
const val MONO_SCALE = 1.8f    // etiquetas: 11 px de maqueta → ~20
const val BODY_SCALE = 1.55f   // texto normal: 15 → ~23
const val TITLE_SCALE = 1.2f   // títulos medianos (los gigantes de 100+ se quedan igual)

/** Etiqueta mono: MAYÚSCULAS, tracking .72 px. `size` en px de la maqueta. */
fun monoStyle(size: Int = 11, color: Color = K.dim) =
    TextStyle(fontFamily = GeistMono, fontWeight = FontWeight(400), fontSize = (size * MONO_SCALE).sp, letterSpacing = 0.72.sp, color = color)

fun titleStyle(size: Int, color: Color = K.fg): TextStyle {
    val px = if (size >= 100) size.toFloat() else size * TITLE_SCALE
    return TextStyle(
        fontFamily = Geist, fontWeight = FontWeight(500), fontSize = px.sp,
        letterSpacing = (-px * 0.045f).sp, lineHeight = (px * 0.98f).sp, color = color,
    )
}

fun bodyStyle(size: Int = 15, color: Color = K.fg): TextStyle {
    val px = size * BODY_SCALE
    return TextStyle(
        fontFamily = Geist, fontWeight = FontWeight(400), fontSize = px.sp,
        letterSpacing = (-0.01f * px).sp, lineHeight = (px * 1.4f).sp, color = color,
    )
}
