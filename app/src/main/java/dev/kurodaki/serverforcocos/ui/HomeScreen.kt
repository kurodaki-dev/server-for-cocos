package dev.kurodaki.serverforcocos.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kurodaki.serverforcocos.BuildConfig
import dev.kurodaki.serverforcocos.MainActivity
import dev.kurodaki.serverforcocos.SfcApp
import dev.kurodaki.serverforcocos.core.ApkInstaller
import dev.kurodaki.serverforcocos.server.ServerService

@Composable
fun HomeScreen(activity: MainActivity) {
    val app = SfcApp.instance
    val running by ServerService.running.collectAsState()
    val error by ServerService.error.collectAsState()
    val settings by app.prefs.state.collectAsState()
    val version by app.jobs.version.collectAsState()
    val active = remember(version) { app.jobs.active() }
    val last = remember(version) { app.jobs.all().firstOrNull() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Server for Cocos", style = MaterialTheme.typography.headlineSmall)
        Text("Build Cocos2d-x C++ games from Acode — no SDK, no NDK, no setup on your phone.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionCard("Local server") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusDot(running)
                Text(if (running) "Running on 127.0.0.1:${settings.port}" else "Stopped")
            }
            error?.let { Text(it, color = Bad) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (running) OutlinedButton(onClick = { ServerService.stop(activity) }) {
                    Icon(Icons.Filled.Stop, null); Text(" Stop")
                } else Button(onClick = { ServerService.start(activity) }) {
                    Icon(Icons.Filled.PlayArrow, null); Text(" Start")
                }
                OutlinedButton(onClick = {
                    (activity.packageManager.getLaunchIntentForPackage("com.foxdebug.acodefree")
                        ?: activity.packageManager.getLaunchIntentForPackage("com.foxdebug.acode"))
                        ?.let { activity.startActivity(it) }
                        ?: activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.foxdebug.acodefree")))
                }) { Text("Open Acode") }
            }
        }

        SectionCard("Cloud builder") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val connected = settings.githubToken.isNotBlank() && settings.githubLogin.isNotBlank()
                StatusDot(connected, if (connected) Ok else Gold)
                Text(if (connected) "GitHub: ${settings.githubLogin}/${settings.buildRepo}" else "GitHub not connected")
            }
            if (settings.githubLogin.isBlank()) {
                Text("Connect a GitHub token once (free account). Builds run on GitHub Actions and the APK comes back here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { activity.requestedTab.value = 2 }) { Text("Connect GitHub") }
            }
            if (!ApkInstaller.canInstall(activity)) {
                Text("Allow installing apps so your games can be installed in one tap.", color = Gold)
                OutlinedButton(onClick = { activity.startActivity(ApkInstaller.permissionIntent(activity)) }) { Text("Allow installs") }
            }
        }

        (active ?: last)?.let { job ->
            SectionCard(if (active != null) "Building now" else "Last build") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(job.appName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Pill(job.state.name.lowercase(), stateColor(job.state))
                }
                Text(job.stage, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!job.state.finished) LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (job.apkPath.isNotEmpty()) Button(onClick = { activity.installJob(job.id) }) { Text("Install") }
                    OutlinedButton(onClick = { activity.requestedJob.value = job.id; activity.requestedTab.value = 1 }) { Text("Details") }
                }
            }
        }

        Text("v${BuildConfig.VERSION_NAME} · Cocos2d-x 4.0 · NDK r21e", color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall)
    }
}
