package dev.kurodaki.serverforcocos.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import dev.kurodaki.serverforcocos.MainActivity

private data class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab("Server", Icons.Filled.Dns),
    Tab("Builds", Icons.Filled.Build),
    Tab("Settings", Icons.Filled.Settings),
    Tab("Guide", Icons.AutoMirrored.Filled.MenuBook),
)

@Composable
fun SfcRoot(activity: MainActivity) {
    val tab by activity.requestedTab
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { activity.requestedTab.value = i },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> HomeScreen(activity)
                1 -> BuildsScreen(activity)
                2 -> SettingsScreen(activity)
                else -> GuideScreen()
            }
        }
    }
}
