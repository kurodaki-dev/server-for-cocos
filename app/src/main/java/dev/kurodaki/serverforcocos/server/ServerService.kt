package dev.kurodaki.serverforcocos.server

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.kurodaki.serverforcocos.R
import dev.kurodaki.serverforcocos.SfcApp
import dev.kurodaki.serverforcocos.core.Notifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Foreground service hosting the local HTTP server so Acode can reach it while the app is in background. */
class ServerService : Service() {
    private var server: HttpServer? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        val port = SfcApp.instance.prefs.value.port
        val n = NotificationCompat.Builder(this, Notifications.CH_SERVER)
            .setSmallIcon(R.drawable.ic_stat_server)
            .setContentTitle("Cocos server running")
            .setContentText("Acode can build on http://127.0.0.1:$port")
            .setOngoing(true)
            .setContentIntent(Notifications.openAppIntent(this))
            .build()
        ServiceCompat.startForeground(this, Notifications.ID_SERVER, n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)

        if (server?.isAlive != true || server?.listeningPort != port) {
            server?.stop()
            server = try {
                HttpServer(port).also { it.start(30_000, false) }
            } catch (e: Exception) {
                _error.value = "Port $port unavailable: ${e.message}"; null
            }
        }
        _running.value = server?.isAlive == true
        if (_running.value) _error.value = null
        if (wakeLock == null) {
            wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sfc:server").apply { setReferenceCounted(false); acquire(6 * 60 * 60 * 1000L) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        server?.stop(); server = null
        wakeLock?.let { if (it.isHeld) it.release() }; wakeLock = null
        _running.value = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "stop"
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
        private val _error = MutableStateFlow<String?>(null)
        val error: StateFlow<String?> = _error

        fun start(ctx: Context) = ContextCompat.startForegroundService(ctx, Intent(ctx, ServerService::class.java))
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, ServerService::class.java)) }
        fun restart(ctx: Context) { stop(ctx); start(ctx) }
    }
}
