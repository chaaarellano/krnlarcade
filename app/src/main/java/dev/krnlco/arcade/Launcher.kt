package dev.krnlco.arcade

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider

/** Abre juegos en el emulador que corresponda. */
object Launcher {

    private val RETROARCH = listOf("com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32")

    fun isInstalled(ctx: Context, pkg: String): Boolean = try {
        ctx.packageManager.getPackageInfo(pkg, 0); true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun retroArch(ctx: Context): String? = RETROARCH.firstOrNull { isInstalled(ctx, it) }

    /** El emulador que se usaría para este sistema, o null si no hay ninguno instalado. */
    fun pick(ctx: Context, sys: GameSystem): Emulator? = sys.emulators.firstOrNull {
        when (it) {
            is Standalone -> isInstalled(ctx, it.pkg)
            is RetroArchCore -> retroArch(ctx) != null
        }
    }

    /** ¿Este sistema corre dentro de krnl/arcade (núcleo instalado y motor activo)? */
    fun usesEngine(ctx: Context, sys: GameSystem): Boolean {
        val core = Cores.coreFor(sys) ?: return false
        return Cores.enabled(ctx) && Cores.installed(ctx, core)
    }

    /** Cómo se va a abrir este sistema, para la ficha del juego. */
    fun label(ctx: Context, sys: GameSystem): String =
        if (usesEngine(ctx, sys)) "krnl · " + (Cores.LABELS[Cores.coreFor(sys)] ?: "")
        else pick(ctx, sys)?.label?.substringAfter("· ") ?: "No instalado"

    /** Devuelve null si abrió el juego, o un mensaje para mostrar si no pudo. */
    fun launch(ctx: Context, game: Game): String? {
        if (usesEngine(ctx, game.system)) {
            ctx.startActivity(GameActivity.intent(ctx, game))
            return null
        }
        val emu = pick(ctx, game.system)
            ?: return if (Cores.coreFor(game.system) != null) "Falta el emulador de ${game.system.short}: Ajustes → Emuladores → A"
                      else "Instala ${game.system.emulators.map { it.label.substringBefore(" ·") }.distinct().joinToString(" o ")} para jugar ${game.system.short}"
        val intent = when (emu) {
            is Standalone -> Intent(emu.action).apply {
                component = ComponentName(emu.pkg, emu.activity)
                emu.category?.let { addCategory(it) }
                if (emu.dataUri) {
                    // content:// de nuestro FileProvider + permiso de lectura solo para ese emulador.
                    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", java.io.File(game.path))
                    setDataAndType(uri, "application/octet-stream")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                emu.pathExtra?.let { putExtra(it, game.path) }
            }
            is RetroArchCore -> {
                val pkg = retroArch(ctx)!!
                Intent(Intent.ACTION_MAIN).apply {
                    component = ComponentName(pkg, "com.retroarch.browser.retroactivity.RetroActivityFuture")
                    putExtra("ROM", game.path)
                    putExtra("LIBRETRO", "/data/data/$pkg/cores/${emu.core}_libretro_android.so")
                    // Con perfiles de imagen activos se usa el .cfg de krnl; si no, el de RetroArch.
                    putExtra(
                        "CONFIGFILE",
                        ImageProfiles.configFor(ctx, game.system)
                            ?: "${Environment.getExternalStorageDirectory().absolutePath}/Android/data/$pkg/files/retroarch.cfg",
                    )
                    putExtra("IME", Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD))
                    putExtra("DATADIR", "/data/data/$pkg")
                    putExtra("SDCARD", Environment.getExternalStorageDirectory().absolutePath)
                }
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return try {
            ctx.startActivity(intent); null
        } catch (_: ActivityNotFoundException) {
            "No se pudo abrir ${emu.label}"
        } catch (_: SecurityException) {
            "${emu.label} no permite que otra app lo abra"
        }
    }

    fun openApp(ctx: Context, intent: Intent): String? = try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); null
    } catch (_: Exception) {
        "No se pudo abrir"
    }
}
