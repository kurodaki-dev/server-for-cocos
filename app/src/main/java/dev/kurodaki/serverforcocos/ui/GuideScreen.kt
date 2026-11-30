package dev.kurodaki.serverforcocos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val sections = listOf(
    "How it works" to "Acode (with the Cocos2d-x plugin) talks to this app on 127.0.0.1. Console programs are compiled " +
        "and run in an online sandbox. Cocos2d-x games are committed to a private GitHub repo and compiled by GitHub " +
        "Actions with the official Cocos2d-x 4.0 engine and NDK r21e. The APK comes back here and installs in one tap.",
    "First-time setup (2 minutes)" to "1. Settings > Create token on GitHub (scopes: repo, workflow).\n" +
        "2. Paste the token and tap Connect.\n3. Allow \"Install unknown apps\" when asked.\n" +
        "4. In Acode, install the Cocos2d-x plugin. Done: nothing else to install.",
    "Build times" to "The first build downloads and compiles the whole engine (about 15-25 min). Next builds reuse the " +
        "cache and usually take 3-6 minutes. You can leave Acode; you get a notification when the APK is ready.",
    "Keep the server alive" to "The server runs as a foreground service (permanent notification). If your phone kills it, " +
        "disable battery optimisation for Server for Cocos. The Acode plugin can also start it automatically.",
    "Signing" to "Your games are signed with a key generated in your build repo (signing/game.jks). Keep it: Android only " +
        "accepts updates signed with the same key.",
    "Troubleshooting" to "• \"Workflow did not start\": your token is missing the workflow scope.\n" +
        "• \"App not installed\": uninstall the old version (different signing key).\n" +
        "• Build failed: open the build, errors are listed with file and line; Acode shows them too.\n" +
        "• Plugin says server offline: open this app once, or tap \"Start server\" in the plugin.",
    "Privacy" to "Your token is stored only on this phone. The server listens on localhost only. Your code goes to your own " +
        "private GitHub repository and, for quick runs, to Wandbox / Compiler Explorer.",
)

@Composable
fun GuideScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Guide", style = MaterialTheme.typography.headlineSmall)
        sections.forEach { (title, body) ->
            SectionCard(title) { Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
