package dev.pyo.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.pyo.app.ui.theme.PyoColors

/**
 * The dashboard's primary button (pyo dash/src/components/ui/Button.tsx):
 * a pill in the blue, with a lit top edge, a darker ring and a soft glow.
 * [danger] is the solid red. [small] is the dialog size (36 dp).
 */
@Composable
fun PyoButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    small: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val container = when {
        !enabled -> PyoColors.Accent
        danger -> PyoColors.RedSolid
        else -> PyoColors.Blue
    }
    val edge = when {
        !enabled -> PyoColors.Accent
        danger -> Color(0xFF991919)
        else -> Color(0xFF1D51CC)
    }
    Box(
        modifier
            .height(if (small) 36.dp else 40.dp)
            .graphicsLayer(alpha = if (enabled) 1f else 0.6f)
            .shadow(
                elevation = if (enabled) 6.dp else 0.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = if (danger) PyoColors.RedSolid.copy(alpha = 0.35f) else PyoColors.Blue.copy(alpha = 0.45f),
                spotColor = if (danger) PyoColors.RedSolid.copy(alpha = 0.35f) else PyoColors.Blue.copy(alpha = 0.45f),
            )
            .clip(CircleShape)
            .background(container)
            .border(1.dp, edge, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .drawWithContent {
                drawContent()
                drawLine(
                    Color.White.copy(alpha = 0.22f),
                    Offset(size.width * 0.06f, 1.dp.toPx()),
                    Offset(size.width * 0.94f, 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(horizontal = if (small) 16.dp else 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) Color.White else PyoColors.Faint) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, content = content)
        }
    }
}

/** The dashboard's ghost button: plain muted text, no fill. */
@Composable
fun PyoGhostButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    small: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    Box(
        modifier
            .height(if (small) 36.dp else 40.dp)
            .graphicsLayer(alpha = if (enabled) 1f else 0.5f)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) 12.dp else 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides PyoColors.Muted) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, content = content)
        }
    }
}
