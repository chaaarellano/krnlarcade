package dev.krnlco.arcade

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File
import java.io.IOException

/**
 * Instala APKs que llegan por Wi-Fi: actualizaciones de krnl/arcade u otras apps (emuladores).
 * Android siempre pide confirmar en la consola; la primera vez también pide permitir
 * "instalar apps desconocidas" para krnl/arcade.
 */
object Installer {

    /** Revisa el APK y lanza la instalación. Devuelve un texto para mostrar, o lanza IOException. */
    fun install(ctx: Context, apk: File): String {
        val pm = ctx.packageManager
        @Suppress("DEPRECATION")
        val info = pm.getPackageArchiveInfo(apk.absolutePath, 0) ?: throw IOException("No es un APK válido")
        val label = info.applicationInfo?.let { ai ->
            ai.sourceDir = apk.absolutePath; ai.publicSourceDir = apk.absolutePath
            pm.getApplicationLabel(ai).toString()
        } ?: info.packageName
        val newCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()

        if (info.packageName == ctx.packageName) {
            val current = BuildConfig.VERSION_CODE.toLong()
            if (newCode <= current) throw IOException("Ya tienes la versión ${BuildConfig.VERSION_NAME} o una más nueva")
        } else {
            runCatching { pm.getPackageInfo(info.packageName, 0) }.getOrNull()?.let { old ->
                val oldCode = if (Build.VERSION.SDK_INT >= 28) old.longVersionCode else @Suppress("DEPRECATION") old.versionCode.toLong()
                if (newCode < oldCode) throw IOException("$label ya tiene una versión más nueva")
            }
        }

        val pi = pm.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(info.packageName)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("app.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                s.fsync(out)
            }
            val intent = Intent(ctx, InstallReceiver::class.java).putExtra(InstallReceiver.EXTRA_LABEL, label)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            s.commit(PendingIntent.getBroadcast(ctx, id, intent, flags).intentSender)
        }
        apk.delete()
        return if (info.packageName == ctx.packageName) "krnl/arcade ${info.versionName}: confirma en la consola"
        else "$label: confirma en la consola"
    }
}

/** Recibe el resultado de la instalación y, si hace falta, abre la confirmación de Android. */
class InstallReceiver : BroadcastReceiver() {
    companion object { const val EXTRA_LABEL = "label" }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Transfer.note("${intent.getStringExtra(EXTRA_LABEL) ?: "App"} instalada")
            else -> Transfer.note("No se instaló: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "cancelado"}")
        }
    }
}
