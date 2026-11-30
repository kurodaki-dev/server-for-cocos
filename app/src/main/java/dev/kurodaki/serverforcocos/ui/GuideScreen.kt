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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Speed

private val sections = listOf(
    "How it works" to "Acode (with the Cocos2d-x Studio plugin) talks to this app on 127.0.0.1. This app contains a complete " +
        "toolchain: clang/lld for ARM64, the Cocos2d-x 4.0 engine prebuilt for arm64-v8a, the NDK r21e sysroot and an APK " +
        "packager + signer. Your game is compiled, packaged, signed and installed on this phone, offline.",
    "First launch" to "The compiler and engine are unpacked once (about a minute, ~500 MB of storage). " +
        "Then allow \"Install unknown apps\" for Server for Cocos so games install in one tap.",
    "Build times" to "Only changed files are recompiled. A small game usually builds in a few seconds to a minute " +
        "depending on your phone. The first build of a project compiles every file.",
    "Keep the server alive" to "The server runs as a foreground service (permanent notification). If your phone kills it, " +
        "disable battery optimisation for Server for Cocos. The Acode plugin also starts it automatically.",
    "Signing" to "Games are signed with a key created on this phone. Android only accepts updates signed with the same key, " +
        "so uninstall versions of your game built elsewhere before installing.",
    "Troubleshooting" to "- Compiler setup failed: Settings > Reinstall compiler.\n" +
        "- \"App not installed\": uninstall the old version (different signing key).\n" +
        "- Build failed: open the build, errors are listed with file and line; Acode shows them too.\n" +
        "- Plugin says server offline: open this app once, or tap \"Start server\" in the plugin.",
    "Privacy" to "Nothing leaves your phone. The server listens on localhost only and needs no account.",
)

@Composable
fun GuideScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Guide", style = MaterialTheme.typography.headlineSmall)
        val icons = listOf(Icons.Filled.Info, Icons.Filled.RocketLaunch, Icons.Filled.Speed, Icons.Filled.Dns,
            Icons.Filled.Key, Icons.Filled.BugReport, Icons.Filled.Lock)
        sections.forEachIndexed { i, (title, body) ->
            SectionCard(title, icons.getOrNull(i)) { Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
