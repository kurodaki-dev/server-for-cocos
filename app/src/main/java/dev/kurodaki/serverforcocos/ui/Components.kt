package dev.kurodaki.serverforcocos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.kurodaki.serverforcocos.core.JobState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
fun SectionCard(title: String? = null, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Surface1),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) androidx.compose.material3.Icon(icon, null, tint = Accent, modifier = Modifier.padding(end = 10.dp).size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
fun StatusDot(on: Boolean, color: Color = if (on) Ok else Bad) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
}

@Composable
fun Pill(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 3.dp)) {
        Text(text, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun KeyValue(key: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(key, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
        Spacer(Modifier.width(8.dp))
        Text(value)
    }
}

fun stateColor(s: JobState) = when (s) {
    JobState.SUCCESS -> Ok
    JobState.FAILED -> Bad
    JobState.CANCELLED -> Color(0xFF9AA0B8)
    else -> Accent
}

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 60) "${s / 60}m ${s % 60}s" else "${s}s"
}

/** Log line "[12:00:01] [ok] text" rendered with a Material icon per level. */
@androidx.compose.runtime.Composable
fun LogLine(raw: String) {
    val m = Regex("""^(\[[0-9:]+\])\s*\[(step|ok|err|warn|info|out)\]\s?(.*)$""").find(raw)
    val time = m?.groupValues?.get(1) ?: ""
    val level = m?.groupValues?.get(2) ?: if (raw.contains("error:")) "err" else "out"
    val text = m?.groupValues?.get(3) ?: raw
    val (icon, color) = when (level) {
        "ok" -> Pair<ImageVector?, Color>(Icons.Filled.CheckCircle, Ok)
        "err" -> Pair<ImageVector?, Color>(Icons.Filled.Error, Bad)
        "warn" -> Pair<ImageVector?, Color>(Icons.Filled.Warning, Gold)
        "step" -> Pair<ImageVector?, Color>(Icons.AutoMirrored.Filled.ArrowForward, Accent)
        "info" -> Pair<ImageVector?, Color>(Icons.Filled.Info, Color(0xFF9AA0B8))
        else -> Pair<ImageVector?, Color>(null, Color(0xFFB8BED6))
    }
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 1.dp)) {
        if (time.isNotEmpty()) Text(time.trim('[', ']') + " ", style = Mono, color = Color(0xFF5E6480))
        if (icon != null) androidx.compose.material3.Icon(icon, null, tint = color, modifier = Modifier.size(14.dp).padding(top = 1.dp))
        else Spacer(Modifier.width(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = Mono, color = if (level == "out") Color(0xFFB8BED6) else color)
    }
}

fun stateIcon(s: JobState): androidx.compose.ui.graphics.vector.ImageVector = when (s) {
    JobState.SUCCESS -> Icons.Filled.CheckCircle
    JobState.FAILED -> Icons.Filled.Error
    JobState.CANCELLED -> Icons.Filled.Cancel
    else -> Icons.Filled.Autorenew
}
