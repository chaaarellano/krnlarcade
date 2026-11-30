package dev.krnlco.arcade.ui

import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

private data class LockState(val time: String, val date: String, val battery: String, val drift: Int)

/** Bloqueo con el estilo krnl: hora gigante, fecha en serif, batería y el último juego. */
@Composable
fun LockScreen(lastTitle: String?, lastArt: String?, onUnlock: () -> Unit) {
    val ctx = LocalContext.current
    val es = remember { Locale("es", "MX") }
    val state by produceState(LockState("", "", "", 0)) {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val tf = SimpleDateFormat("HH:mm", es)
        val df = SimpleDateFormat("EEEE d 'de' MMMM", es)
        while (true) {
            val now = Date()
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            value = LockState(
                time = tf.format(now),
                date = df.format(now),
                battery = "$pct%" + if (bm.isCharging) " · cargando" else "",
                // Se mueve unos píxeles cada minuto para no marcar la pantalla AMOLED.
                drift = ((now.time / 60_000) % 5).toInt(),
            )
            delay(1_000)
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(K.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onUnlock() },
    ) {
        val s = min(constraints.maxWidth / 1280f, constraints.maxHeight / 720f)
        CompositionLocalProvider(LocalDensity provides Density(s, 1f)) {
            Box(Modifier.size(1280.dp, 720.dp).align(Alignment.Center).dots(14)) {
                Column(
                    Modifier
                        .fillMaxHeight()
                        .offset(x = (state.drift * 3).dp, y = (state.drift * 2).dp)
                        .padding(start = 64.dp, top = 52.dp, bottom = 52.dp, end = 64.dp),
                ) {
                    Text(accentTitle("krnl/", "arcade"), style = titleStyle(30))
                    Spacer(Modifier.weight(1f))
                    Text("[ bloqueado ]", style = monoStyle(11))
                    Spacer(Modifier.height(6.dp))
                    Text(state.time, style = titleStyle(240))
                    Text(state.date, style = titleStyle(64).copy(fontFamily = Serif))
                    Spacer(Modifier.height(30.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(state.battery.uppercase(), style = monoStyle(11, K.fg))
                        Spacer(Modifier.width(32.dp))
                        Text("[A] ENTRAR", style = monoStyle(11))
                    }
                }
                if (lastTitle != null) {
                    Column(
                        Modifier.align(Alignment.BottomEnd).padding(end = 64.dp, bottom = 52.dp).width(300.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        if (lastArt != null) {
                            Box(Modifier.size(300.dp, 230.dp).border(1.dp, K.line).background(K.bg)) {
                                FileImage(lastArt, Modifier.fillMaxSize().padding(12.dp))
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        Text("ÚLTIMO JUEGO", style = monoStyle(9))
                        Spacer(Modifier.height(4.dp))
                        Text(lastTitle, style = bodyStyle(15), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
