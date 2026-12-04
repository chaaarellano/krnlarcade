package dev.krnlco.arcade

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ShaderConfig
import dev.krnlco.arcade.ui.Bezel
import dev.krnlco.arcade.ui.GameError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Juega dentro de krnl/arcade con el motor libretro (LibretroDroid).
 * Menú: botón Atrás, o Select + Start. Al salir regresa directo a la Biblioteca.
 * Partidas: ROMs/saves/<sistema>/<juego>.srm  ·  Estado: <juego>.state  ·  BIOS: ROMs/bios/
 */
class GameActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_PATH = "path"
        private const val EXTRA_SYSTEM = "system"

        fun intent(ctx: Context, game: Game) = Intent(ctx, GameActivity::class.java)
            .putExtra(EXTRA_PATH, game.path)
            .putExtra(EXTRA_SYSTEM, game.system.id)

        fun shaderFor(p: Profile): ShaderConfig = when (p) {
            Profile.ORIGINAL -> ShaderConfig.Default
            Profile.NITIDO -> ShaderConfig.Sharp
            Profile.CRT -> ShaderConfig.CRT
        }
    }

    private lateinit var retro: GLRetroView
    private lateinit var sys: GameSystem
    private lateinit var sramFile: File
    private lateinit var stateFile: File
    private val error = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val bezelOn = androidx.compose.runtime.mutableStateOf(true)
    private val pressed = mutableSetOf<Int>()
    /** Acción del menú que se ejecuta cuando el juego vuelve a correr. */
    private var pending: Pair<String, String?>? = null
    private var exiting = false

    private val menu = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val action = r.data?.getStringExtra(GameMenuActivity.RESULT_ACTION) ?: GameMenuActivity.CONTINUE
        pending = action to r.data?.getStringExtra(GameMenuActivity.RESULT_PROFILE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra(EXTRA_PATH)
        sys = SYSTEMS.firstOrNull { it.id == intent.getStringExtra(EXTRA_SYSTEM) } ?: run { finish(); return }
        val core = Cores.coreFor(sys)?.let { Cores.file(this, it) }
        if (path == null || core == null || !core.isFile) { finish(); return }

        // Carpetas hermanas de ROMs/<sistema>: ROMs/saves/<sistema> y ROMs/bios (el escáner las ignora).
        val roots = Scanner.romRoots(this).ifEmpty { listOfNotNull(File(path).parentFile?.parentFile, filesDir) }
        val name = File(path).nameWithoutExtension
        // Si ya hay partida de este juego en alguna carpeta ROMs (interna o microSD), se sigue usando esa.
        val romsRoot = roots.firstOrNull { File(it, "saves/${sys.id}/$name.srm").isFile || File(it, "saves/${sys.id}/$name.state").isFile }
            ?: roots.first()
        val saves = File(romsRoot, "saves/${sys.id}").apply { mkdirs() }
        // BIOS: la primera carpeta que ya tenga BIOS; si ninguna, la principal (microSD).
        val bios = (roots.map { File(it, "bios") }.firstOrNull { it.listFiles()?.any { f -> f.isFile } == true }
            ?: File(roots.first(), "bios")).apply { mkdirs() }
        sramFile = File(saves, "$name.srm")
        stateFile = File(saves, "$name.state")

        val data = GLRetroViewData(this).apply {
            coreFilePath = core.absolutePath
            gameFilePath = path
            systemDirectory = bios.absolutePath
            savesDirectory = saves.absolutePath
            saveRAMState = sramFile.takeIf { it.isFile }?.readBytes()
            shader = shaderFor(ImageProfiles.effective(this@GameActivity, sys))
            rumbleEventsEnabled = false
            preferLowLatencyAudio = true
        }
        retro = GLRetroView(this, data)
        lifecycle.addObserver(retro)

        val root = FrameLayout(this)
        root.addView(retro, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val game = File(path)
        val art = listOf("png", "jpg", "jpeg").map { File(game.parentFile, "media/${game.nameWithoutExtension}.$it") }.firstOrNull { it.isFile }?.absolutePath
        val gameTitle = Scanner.cleanTitle(game.nameWithoutExtension)
        val year = Meta.byPath[path]?.year
        root.addView(ComposeView(this).apply {
            setContent {
                Bezel(bezelOn.value, ImageProfiles.aspect(sys), sys, gameTitle, year, art)
                GameError(error.value)
            }
        })
        setContentView(root)
        retro.isFocusable = true
        retro.isFocusableInTouchMode = true
        retro.requestFocus()

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        lifecycleScope.launch {
            retro.getGLRetroErrors().collect { code ->
                error.value = "Este juego no abrió con el motor krnl (error $code). Prueba otro archivo o usa RetroArch en Ajustes → Emuladores."
                delay(5000)
                exiting = true
                finish()
            }
        }
    }

    private fun openMenu() {
        pressed.clear()
        menu.launch(GameMenuActivity.intent(this, sys, stateFile.isFile))
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_MODE) {
            if (event.action == KeyEvent.ACTION_UP) openMenu()
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN) pressed += code else if (event.action == KeyEvent.ACTION_UP) pressed -= code
        if (KeyEvent.KEYCODE_BUTTON_START in pressed && KeyEvent.KEYCODE_BUTTON_SELECT in pressed) {
            openMenu()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        bezelOn.value = ImageProfiles.bezel(this) // se puede cambiar desde el menú de pausa
        val action = pending ?: return
        pending = null
        // Espera a que el motor vuelva a correr antes de pedirle algo.
        lifecycleScope.launch {
            delay(150)
            when (action.first) {
                GameMenuActivity.SAVE -> withContext(Dispatchers.IO) { runCatching { stateFile.writeBytes(retro.serializeState()) } }
                GameMenuActivity.LOAD -> withContext(Dispatchers.IO) { runCatching { retro.unserializeState(stateFile.readBytes()) } }
                GameMenuActivity.RESET -> withContext(Dispatchers.IO) { runCatching { retro.reset() } }
                GameMenuActivity.EXIT -> { exiting = true; finish() }
            }
            action.second?.let { Profile.of(it) }?.let { p ->
                ImageProfiles.setOverride(this@GameActivity, sys, p)
                retro.shader = shaderFor(p)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Aquí el motor ya está en pausa: se guarda la partida (SRAM) directo, sin esperar a su hilo.
        if (::retro.isInitialized && error.value == null) {
            runCatching { retro.serializeSRAM(false).takeIf { it.isNotEmpty() }?.let { sramFile.writeBytes(it) } }
        }
    }
}
