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
import dev.kurodaki.serverforcocos.SfcApp
import dev.kurodaki.serverforcocos.server.ServerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TOKEN_URL =
    "https://github.com/settings/tokens/new?scopes=repo,workflow&description=Server%20for%20Cocos"

@Composable
fun SettingsScreen(activity: MainActivity) {
    val app = SfcApp.instance
    val s by app.prefs.state.collectAsState()
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf(s.githubToken) }
    var repo by remember { mutableStateOf(s.buildRepo) }
    var port by remember { mutableStateOf(s.port.toString()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        SectionCard("GitHub (cloud compiler)") {
            Text("1. Create a classic token with the scopes repo and workflow.\n2. Paste it below and tap Connect.\n" +
                "A private repo is created automatically; builds use your free GitHub Actions minutes.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TOKEN_URL))) }) {
                Text("Create token on GitHub")
            }
            OutlinedTextField(token, { token = it }, label = { Text("Personal access token") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(repo, { repo = it.filter { c -> c.isLetterOrDigit() || c in "-_." } },
                label = { Text("Build repository name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(enabled = !busy && token.isNotBlank(), onClick = {
                    busy = true; message = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            runCatching {
                                app.prefs.update { it.copy(buildRepo = repo) }
                                app.builder.connect(token)
                            }
                        }
                        busy = false
                        message = r.fold({ "Connected as $it" }, { "Connection failed: ${it.message}" })
                    }
                }) { Text("Connect") }
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                if (s.githubLogin.isNotBlank()) OutlinedButton(onClick = {
                    app.prefs.update { it.copy(githubToken = "", githubLogin = "") }; token = ""; message = "Disconnected"
                }) { Text("Disconnect") }
            }
            message?.let { Text(it, color = if (it.startsWith("Connected")) Ok else Bad) }
        }

        SectionCard("Server") {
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

        SectionCard("Run (console C++)") {
            Text("Compiler used for quick runs (Wandbox). Compiler Explorer is used automatically as a fallback.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("gcc-head", "clang-head").forEach { c ->
                    if (s.runCompiler == c) Button(onClick = {}) { Text(c) }
                    else OutlinedButton(onClick = { app.prefs.update { it.copy(runCompiler = c) } }) { Text(c) }
                }
            }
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
