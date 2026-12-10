package dev.pyo.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pyo.app.R

/**
 * The Pyo dashboard's dark tokens (pyo dash/src/styles.css) and its grouped
 * style (dash/src/components/ui/Grouped.tsx): a page, flat groups a step
 * above it, hairline dividers, one blue accent.
 */
object PyoColors {
    /** The page (--canvas). */
    val Background = Color(0xFF0B0B0B)
    /** Under the bottom bar (--sidebar). */
    val Sidebar = Color(0xFF050505)
    /** Where the bottom bar meets the page (--shell-border). */
    val ShellBorder = Color(0xFF1C1C1C)
    /** A group of rows, a stat tile (--muted). */
    val Card = Color(0xFF131313)
    /** A node on a canvas, a selected segment (--card). */
    val Raised = Color(0xFF0F0F0F)
    /** Dialogs, menus, sheets (--popover). */
    val CardRaised = Color(0xFF1A1A1A)
    /** Icon tiles, the open tab's pill, secondary buttons (--accent). */
    val Accent = Color(0xFF202020)
    /** Badges (--secondary). */
    val Secondary = Color(0xFF161616)
    /** Rows in a group (--divider). */
    val Border = Color(0xFF242424)
    /** Card edges on a canvas (--card-border). */
    val CardBorder = Color(0xFF333333)
    /** Dashed group outlines (--border-strong). */
    val BorderStrong = Color(0xFF424242)
    /** Text fields (--field, --input). */
    val Field = Color(0xFF0C0C0C)
    val Input = Color(0xFF383838)
    /** A field's edge on hover (the dashboard's --input-hover). */
    val InputHover = Color(0xFF525252)
    val Text = Color(0xFFF5F5F5)
    val Muted = Color(0xFFABABAB)
    val Faint = Color(0xFF6F6F6F)
    /** --primary and, for text on dark, --info. */
    val Blue = Color(0xFF2465FF)
    val Info = Color(0xFF4D82FF)
    val Green = Color(0xFF31C47F)
    val Amber = Color(0xFFF6AA28)
    val Red = Color(0xFFE75555)
    /** Fills under white text (--destructive-solid). */
    val RedSolid = Color(0xFFCC2424)
    val SwitchOn = Color(0xFF30D158)
    val SwitchOff = Color(0xFF3B3B3B)
    val SwitchKnob = Color(0xFFDBDBDB)
}

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Inter and JetBrains Mono, the dashboard's fonts. */
object PyoFonts {
    val Sans = FontFamily(
        variable(R.font.inter, 400),
        variable(R.font.inter, 500),
        variable(R.font.inter, 600),
        variable(R.font.inter, 700),
    )
    val Mono = FontFamily(
        variable(R.font.jetbrains_mono, 400),
        variable(R.font.jetbrains_mono, 500),
        variable(R.font.jetbrains_mono, 600),
    )
}

private val PyoDark = darkColorScheme(
    primary = PyoColors.Blue,
    onPrimary = Color.White,
    secondary = PyoColors.Accent,
    onSecondary = PyoColors.Text,
    background = PyoColors.Background,
    onBackground = PyoColors.Text,
    surface = PyoColors.Background,
    onSurface = PyoColors.Text,
    surfaceVariant = PyoColors.Card,
    onSurfaceVariant = PyoColors.Muted,
    surfaceContainer = PyoColors.Card,
    surfaceContainerHigh = PyoColors.Background,
    surfaceContainerHighest = PyoColors.Background,
    surfaceContainerLow = PyoColors.Card,
    outline = PyoColors.Input,
    outlineVariant = PyoColors.Border,
    error = PyoColors.Red,
)

private fun style(size: Float, weight: Int = 400, line: Float = size * 1.4f, tracking: Float = 0f) =
    TextStyle(fontFamily = PyoFonts.Sans, fontSize = size.sp, fontWeight = FontWeight(weight), lineHeight = line.sp, letterSpacing = tracking.sp)

// Sizes from the grouped dashboard: 20 for a tab's title, 17 for a page's,
// 13.5 for a row, 12.5 for section labels, 12 for muted lines.
private val PyoType = Typography(
    headlineMedium = style(24f, 600, 30f, -0.4f),
    titleLarge = style(20f, 600, 26f, -0.3f),
    titleMedium = style(17f, 600, 22f, -0.2f),
    titleSmall = style(15f, 600, 20f),
    bodyLarge = style(14f, 400, 20f),
    bodyMedium = style(13.5f, 400, 19f),
    bodySmall = style(12f, 400, 17f),
    labelLarge = style(14f, 600, 20f),
    labelMedium = style(12.5f, 500, 17f),
    labelSmall = style(11f, 500, 14f),
)

@Composable
fun PyoTheme(content: @Composable () -> Unit) {
    // Dialogs and menus take the dashboard's corners from here.
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(16.dp),
    )
    MaterialTheme(colorScheme = PyoDark, typography = PyoType, shapes = shapes) {
        // Text outside a Material surface reads light, not the default black.
        CompositionLocalProvider(LocalContentColor provides PyoColors.Text, content = content)
    }
}
