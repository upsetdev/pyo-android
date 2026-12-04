package dev.pyo.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Pyo's colors beyond Material's roles. */
object PyoColors {
    val Background = Color(0xFF0A0A0A)
    val Card = Color(0xFF141414)
    val CardRaised = Color(0xFF1C1C1C)
    val Border = Color(0xFF262626)
    val Text = Color(0xFFF5F5F5)
    val Muted = Color(0xFFA3A3A3)
    val Faint = Color(0xFF737373)
    val Blue = Color(0xFF2563EB)
    val Green = Color(0xFF22C55E)
    val Amber = Color(0xFFF59E0B)
    val Red = Color(0xFFEF4444)
}

// Dark only for now, matching the mockups.
private val PyoDark = darkColorScheme(
    primary = PyoColors.Blue,
    onPrimary = Color.White,
    secondary = PyoColors.CardRaised,
    onSecondary = PyoColors.Text,
    background = PyoColors.Background,
    onBackground = PyoColors.Text,
    surface = PyoColors.Background,
    onSurface = PyoColors.Text,
    surfaceVariant = PyoColors.Card,
    onSurfaceVariant = PyoColors.Muted,
    surfaceContainer = PyoColors.Card,
    surfaceContainerHigh = PyoColors.CardRaised,
    surfaceContainerHighest = PyoColors.CardRaised,
    surfaceContainerLow = PyoColors.Card,
    outline = PyoColors.Border,
    outlineVariant = PyoColors.Border,
    error = PyoColors.Red,
)

private val PyoType = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun PyoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PyoDark, typography = PyoType, content = content)
}
