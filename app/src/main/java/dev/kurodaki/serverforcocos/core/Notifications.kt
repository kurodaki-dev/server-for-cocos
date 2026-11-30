package dev.kurodaki.serverforcocos.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.kurodaki.serverforcocos.MainActivity
import dev.kurodaki.serverforcocos.R

object Notifications {
    const val CH_SERVER = "server"
    const val CH_BUILDS = "builds"
    const val ID_SERVER = 1

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SERVER, "Server status", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_BUILDS, "Build results", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openAppIntent(ctx: Context, uri: String? = null): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (uri != null) { action = Intent.ACTION_VIEW; data = Uri.parse(uri) }
        }
        return PendingIntent.getActivity(ctx, uri?.hashCode() ?: 0, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun buildResult(ctx: Context, job: BuildJob) {
        if (!canPost(ctx) || !dev.kurodaki.serverforcocos.SfcApp.instance.prefs.value.autoInstall) return
        val ok = job.state == JobState.SUCCESS
        val n = NotificationCompat.Builder(ctx, CH_BUILDS)
            .setSmallIcon(R.drawable.ic_stat_server)
            .setContentTitle(if (ok) "${job.appName} is ready" else "${job.appName}: build failed")
            .setContentText(if (ok) "Tap to install the APK" else job.error.ifBlank { "Open to see the errors" })
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent(ctx, if (ok) "sfc://install/${job.id}" else "sfc://job/${job.id}"))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(job.id.hashCode(), n) }
    }
}
