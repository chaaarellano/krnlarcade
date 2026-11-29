package dev.krnlco.arcade

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.krnlco.arcade.ui.GameMenu

/**
 * Menú de pausa del motor krnl. Es su propia pantalla (transparente) para que el juego
 * se pause solo mientras está abierto, y devuelve la acción elegida.
 */
class GameMenuActivity : ComponentActivity() {

    companion object {
        const val RESULT_ACTION = "action"
        const val RESULT_PROFILE = "profile"
        const val CONTINUE = "continue"
        const val SAVE = "save"
        const val LOAD = "load"
        const val RESET = "reset"
        const val EXIT = "exit"
        private const val EXTRA_SYSTEM = "system"
        private const val EXTRA_HAS_STATE = "has_state"

        fun intent(ctx: Context, sys: GameSystem, hasState: Boolean) = Intent(ctx, GameMenuActivity::class.java)
            .putExtra(EXTRA_SYSTEM, sys.id)
            .putExtra(EXTRA_HAS_STATE, hasState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sys = SYSTEMS.firstOrNull { it.id == intent.getStringExtra(EXTRA_SYSTEM) } ?: run { finish(); return }
        val start = ImageProfiles.effective(this, sys)
        setContent {
            GameMenu(
                system = sys,
                hasState = intent.getBooleanExtra(EXTRA_HAS_STATE, false),
                startProfile = start,
                onResult = { action, profile ->
                    setResult(RESULT_OK, Intent().putExtra(RESULT_ACTION, action).putExtra(RESULT_PROFILE, profile?.takeIf { it != start }?.id))
                    finish()
                },
            )
        }
    }
}
