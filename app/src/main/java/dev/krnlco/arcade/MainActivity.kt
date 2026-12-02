package dev.krnlco.arcade

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import dev.krnlco.arcade.ui.ArcadeApp
import dev.krnlco.arcade.ui.ArcadeActions
import dev.krnlco.arcade.ui.ArcadeData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val store by lazy { Store(this) }
    private var games by mutableStateOf<List<Game>>(emptyList())
    private var scanned by mutableStateOf(false)
    private var hasPermission by mutableStateOf(false)
    /** Sube cada vez que cambian favoritos/tiempos o la app vuelve al frente, para refrescar la UI. */
    private var revision by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        // Es la pantalla de inicio: "atrás" no debe sacarnos a ningún lado.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {}
        })

        // Al terminar una descarga de la Tienda, el juego aparece solo en la Biblioteca.
        Downloads.onFinished = { if (hasPermission) rescan() }
        Transfer.onReceived = { if (hasPermission) rescan() }

        // Instalación inicial: baja solos los emuladores (núcleos) del motor krnl la primera vez.
        if (!Cores.setupDone(this)) Cores.installMissing(this) { revision++ }
        // ¿Hay versión nueva de krnl/arcade? (GitHub Releases)
        Updater.check()

        val actions = ArcadeActions(
            launchGame = { game ->
                store.begin(game.path)
                Launcher.launch(this, game)
            },
            toggleFavorite = { game -> store.toggleFavorite(game.path); revision++ },
            requestPermission = {
                Launcher.openApp(
                    this,
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")),
                )
            },
            openIntent = { intent -> Launcher.openApp(this, intent) },
            rescan = { Thumbs.forgetMisses(this); rescan() },
        )

        setContent {
            ArcadeApp(
                data = ArcadeData(games, scanned, hasPermission, revision, store),
                actions = actions,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        store.finishPending()
        hasPermission = Environment.isExternalStorageManager()
        Lock.sync(this) // arranca/detiene la pantalla de bloqueo krnl según el ajuste y el permiso
        revision++
        if (hasPermission) rescan()
    }

    private fun rescan() {
        lifecycleScope.launch {
            games = withContext(Dispatchers.IO) { Scanner.scan(this@MainActivity) }
            scanned = true
            revision++
            // Portadas automáticas para los juegos que no tienen (se guardan en media/ y se vuelve a escanear).
            Thumbs.fetchMissing(this@MainActivity, games) { rescan() }
            // Ficha completa (año, género, desarrollador, jugadores, descripción).
            Meta.load(this@MainActivity, games)
        }
    }
}
