package dev.kurodaki.serverforcocos.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.layout.size
import androidx.core.content.FileProvider
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.kurodaki.serverforcocos.MainActivity
import dev.kurodaki.serverforcocos.SfcApp
import dev.kurodaki.serverforcocos.core.BuildJob
import dev.kurodaki.serverforcocos.core.ApkInstaller
import java.text.DateFormat
import java.util.Date

@Composable
fun BuildsScreen(activity: MainActivity) {
    val app = SfcApp.instance
    val version by app.jobs.version.collectAsState()
    val selected by activity.requestedJob
    val jobs = remember(version) { app.jobs.all() }

    val job = selected?.let { id -> jobs.firstOrNull { it.id == id } }
    if (job != null) { JobDetail(activity, job, version); return }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Builds", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = { app.jobs.clearFinished() }) { Icon(Icons.Filled.DeleteSweep, "Clear history") }
        }
        if (jobs.isEmpty()) {
            Spacer(Modifier.height(40.dp))
            Text("No builds yet.\nIn Acode, open a Cocos2d-x project and press Build & install APK (Ctrl+Alt+B).",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(jobs, key = { it.id }) { j ->
                Box(Modifier.clip(RoundedCornerShape(18.dp)).clickable { activity.requestedJob.value = j.id }) {
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(stateIcon(j.state), null, tint = stateColor(j.state), modifier = Modifier.padding(end = 12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(j.appName, style = MaterialTheme.typography.titleMedium)
                                Text("${j.packageName} · ${j.buildType}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Pill(j.state.name.lowercase(), stateColor(j.state))
                        }
                        if (!j.state.finished) LinearProgressIndicator(progress = { j.progress }, modifier = Modifier.fillMaxWidth())
                        Text("${j.stage} · ${formatDuration(j.durationMs)} · " +
                            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(j.createdAt)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun JobDetail(activity: MainActivity, job: BuildJob, version: Long) {
    val app = SfcApp.instance
    val logState = rememberLazyListState()
    val lines = remember(version) { synchronized(job) { job.log.toList() } }
    val problems = remember(version) { synchronized(job) { job.problems.toList() } }
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) logState.scrollToItem(lines.size - 1) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { activity.requestedJob.value = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text(job.appName, style = MaterialTheme.typography.titleMedium)
                Text("#${job.id} · ${job.stage}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Pill(job.state.name.lowercase(), stateColor(job.state))
        }
        if (!job.state.finished) LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth())
        if (job.error.isNotEmpty()) Text(job.error, color = Bad)

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (job.apkPath.isNotEmpty()) {
                Button(onClick = { activity.installJob(job.id) }) { Icon(Icons.Filled.InstallMobile, null); Text(" Install") }
                OutlinedButton(onClick = { ApkInstaller.launchApp(activity, job.packageName) }) { Icon(Icons.Filled.RocketLaunch, null); Text(" Launch") }
                OutlinedButton(onClick = { shareApk(activity, job) }) { Icon(Icons.Filled.Share, null); Text(" Share") }
            }
            if (!job.state.finished) OutlinedButton(onClick = { app.builder.cancel(job.id) }) { Icon(Icons.Filled.Stop, null); Text(" Cancel") }
            if (job.state.finished) OutlinedButton(onClick = { app.jobs.delete(job.id); activity.requestedJob.value = null }) { Icon(Icons.Filled.Delete, null); Text(" Delete") }
        }

        if (problems.isNotEmpty()) {
            SectionCard("Problems (${problems.size})") {
                Column(Modifier.heightIn(max = 220.dp).padding(0.dp)) {
                    LazyColumn {
                        items(problems) { p ->
                            Row(Modifier.padding(vertical = 3.dp)) {
                                Icon(if (p.severity == "warning") Icons.Filled.Warning else Icons.Filled.Error, null,
                                    tint = if (p.severity == "warning") Gold else Bad, modifier = Modifier.padding(end = 6.dp).size(16.dp))
                                Text((if (p.file.isNotEmpty()) "${p.file}:${p.line}:${p.column}  " else "") + p.message, style = Mono)
                            }
                        }
                    }
                }
            }
        }

        Text("Log", style = MaterialTheme.typography.titleMedium)
        LazyColumn(
            state = logState,
            modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.dp))
                .background(androidx.compose.ui.graphics.Color(0xFF0B0D14)).padding(10.dp),
        ) {
            items(lines) { l -> LogLine(l) }
        }
    }
}

/** Shares the APK (send it to another phone, a friend, a store...). */
private fun shareApk(activity: MainActivity, job: BuildJob) {
    val f = java.io.File(job.apkPath)
    if (!f.exists()) return
    val copy = java.io.File(activity.filesDir, "apks/${job.appName.replace(Regex("[^A-Za-z0-9_-]"), "_")}.apk")
    f.copyTo(copy, overwrite = true)
    val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.files", copy)
    val send = Intent(Intent.ACTION_SEND).setType("application/vnd.android.package-archive")
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    activity.startActivity(Intent.createChooser(send, "Share ${job.appName}"))
}
