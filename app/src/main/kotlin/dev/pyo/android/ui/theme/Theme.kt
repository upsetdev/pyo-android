package dev.pyo.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Dark only for now, matching the mockups.
private val PyoDark = darkColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    background = Color(0xFF0A0A0A),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF141414),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFFA3A3A3),
    outline = Color(0xFF2A2A2A),
    error = Color(0xFFEF4444),
)

@Composable
fun PyoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PyoDark, content = content)
}
