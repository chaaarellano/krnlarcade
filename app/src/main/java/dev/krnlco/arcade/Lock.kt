package dev.krnlco.arcade

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.krnlco.arcade.ui.LockScreen
import java.io.File

/**
 * Pantalla de bloqueo krnl. Android no deja reemplazar su bloqueo real (el del PIN), así que:
 * al apagarse la pantalla, krnl/arcade pone su propia pantalla encima; al prenderla se ve la de krnl
 * y con A se entra. Para que no salga después la de Android, su bloqueo va en "Ninguno" o "Deslizar".
 * Necesita el permiso "Mostrar sobre otras apps" (para abrirse con la pantalla apagada).
 */
object Lock {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("krnl", Context.MODE_PRIVATE)

    fun enabled(ctx: Context) = prefs(ctx).getBoolean("lock_on", false)
    fun canShow(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("lock_on", on).apply()
        sync(ctx)
    }

    /** Arranca o detiene el servicio según el ajuste. Se llama al abrir la app. */
    fun sync(ctx: Context) {
        val svc = Intent(ctx, LockService::class.java)
        if (enabled(ctx) && canShow(ctx)) ContextCompat.startForegroundService(ctx, svc) else ctx.stopService(svc)
    }

    /** El último juego que se jugó (para mostrar su portada en el bloqueo). */
    fun lastGame(ctx: Context): Pair<String, String?>? {
        val all = prefs(ctx).all.filterKeys { it.startsWith("l:") }
        val path = all.maxByOrNull { (it.value as? Long) ?: 0L }?.key?.removePrefix("l:") ?: return null
        val f = File(path)
        if (!f.exists()) return null
        val art = listOf("png", "jpg", "jpeg").map { File(f.parentFile, "media/${f.nameWithoutExtension}.$it") }.firstOrNull { it.isFile }
        return Scanner.cleanTitle(f.nameWithoutExtension) to art?.absolutePath
    }
}

/** Servicio en primer plano que escucha cuando se apaga la pantalla. */
class LockService : Service() {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                runCatching {
                    startActivity(
                        Intent(ctx, LockActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    )
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("lock", "Pantalla de bloqueo", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, "lock")
            .setSmallIcon(R.drawable.ic_launcher_fg)
            .setContentTitle("krnl/arcade")
            .setContentText("Pantalla de bloqueo activa")
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        runCatching { unregisterReceiver(receiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

/** La pantalla de bloqueo en sí. A (o Start) para entrar. */
class LockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() {} })
        val last = Lock.lastGame(this)
        setContent { LockScreen(lastTitle = last?.first, lastArt = last?.second, onUnlock = { unlock() }) }
    }

    private fun unlock() {
        val km = getSystemService(KeyguardManager::class.java)
        if (km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { finish() }
            })
        } else {
            finish()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP && event.keyCode in setOf(
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER,
            )
        ) {
            unlock()
            return true
        }
        // El volumen sigue funcionando; lo demás se ignora para no tocar nada por accidente.
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(event)
        return true
    }
}
