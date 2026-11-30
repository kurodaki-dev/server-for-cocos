package dev.kurodaki.serverforcocos.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.kurodaki.serverforcocos.MainActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Storage
import dev.kurodaki.serverforcocos.SfcApp
import dev.kurodaki.serverforcocos.server.ServerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(activity: MainActivity) {
    val app = SfcApp.instance
    val s by app.prefs.state.collectAsState()
    val scope = rememberCoroutineScope()
    var port by remember { mutableStateOf(s.port.toString()) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        SectionCard("Server", Icons.Filled.Dns) {
            OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Port (Acode plugin uses 8787)") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = {
                val p = port.toIntOrNull()?.takeIf { it in 1024..65535 }
                if (p == null) { Toast.makeText(activity, "Port must be 1024-65535", Toast.LENGTH_SHORT).show(); return@OutlinedButton }
                app.prefs.update { it.copy(port = p) }; ServerService.restart(activity)
            }) { Text("Apply & restart server") }
            ToggleRow("Start server when the app opens", s.autoStart) { v -> app.prefs.update { it.copy(autoStart = v) } }
            ToggleRow("Notify when an APK is ready", s.autoInstall) { v -> app.prefs.update { it.copy(autoInstall = v) } }
        }

        SectionCard("Storage", Icons.Filled.Storage) {
            Text("Build cache makes rebuilds fast. Clearing it forces a full rebuild of every project.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    java.io.File(activity.filesDir, "projects").deleteRecursively()
                    Toast.makeText(activity, "Build cache cleared", Toast.LENGTH_SHORT).show()
                }) { Text("Clear build cache") }
                OutlinedButton(onClick = {
                    scope.launch(Dispatchers.IO) {
                        java.io.File(activity.filesDir, "kit/.version").delete()
                        dev.kurodaki.serverforcocos.local.Kit.init(activity); app.installKit()
                    }
                    Toast.makeText(activity, "Re-installing the compiler…", Toast.LENGTH_SHORT).show()
                }) { Text("Reinstall compiler") }
            }
            Text("Signing key: games are signed with a key stored only on this phone (Settings never shows it). " +
                "Keep the app installed to update your games without uninstalling them.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}
