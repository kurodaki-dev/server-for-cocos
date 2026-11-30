package dev.kurodaki.serverforcocos.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Accent = Color(0xFF45C8FA)
val Gold = Color(0xFFFFC857)
val Ok = Color(0xFF5BD69A)
val Bad = Color(0xFFFF6B6B)
val Surface1 = Color(0xFF181B28)
val Surface2 = Color(0xFF20243A)

private val scheme = darkColorScheme(
    primary = Accent, onPrimary = Color(0xFF00222F),
    secondary = Gold, onSecondary = Color(0xFF2A1E00),
    background = Color(0xFF11131C), onBackground = Color(0xFFE6E8F2),
    surface = Surface1, onSurface = Color(0xFFE6E8F2),
    surfaceVariant = Surface2, onSurfaceVariant = Color(0xFFA9AEC6),
    surfaceContainer = Surface1, surfaceContainerHigh = Surface2,
    error = Bad, outline = Color(0xFF3A3F5C),
)

val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp)

@Composable
fun SfcTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(
            headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp),
            titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        ),
        content = content,
    )
}
