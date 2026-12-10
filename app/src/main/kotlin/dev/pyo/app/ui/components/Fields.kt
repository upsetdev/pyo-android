package dev.pyo.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.Role
import dev.pyo.app.ui.icons.Ph
import androidx.compose.ui.unit.dp
import dev.pyo.app.ui.theme.PyoColors

/**
 * The dashboard's single-line field (pyo dash/src/components/ui/fieldStyles.ts):
 * a pill on the field surface with a 1 dp edge. Focused, the edge turns blue
 * with a soft 3 dp ring around it. [error] does the same in red. A [label]
 * sits above the field, as the dashboard's Field puts it.
 *
 * It is 48 dp high where the dashboard's is 36, so a finger can hit it.
 */
@Composable
fun PyoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    error: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var focused by remember { mutableStateOf(false) }
    val edge = when {
        error -> PyoColors.Red
        focused -> PyoColors.Blue
        else -> PyoColors.Input
    }
    val ring = when {
        error -> PyoColors.Red.copy(alpha = 0.2f)
        focused -> PyoColors.Blue.copy(alpha = 0.2f)
        else -> Color.Transparent
    }
    val style = MaterialTheme.typography.bodyLarge
    Column(modifier.fillMaxWidth()) {
        if (label != null) Text(
            label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = PyoColors.Muted,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = style.copy(color = PyoColors.Text),
            cursorBrush = SolidColor(PyoColors.Text),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            decorationBox = { field ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .drawBehind {
                            // The ring sits outside the edge, as it does in the dashboard.
                            val w = 3.dp.toPx()
                            drawRoundRect(
                                color = ring,
                                topLeft = Offset(-w, -w),
                                size = Size(size.width + w * 2, size.height + w * 2),
                                cornerRadius = CornerRadius((size.height + w * 2) / 2),
                            )
                        }
                        .clip(CircleShape)
                        .background(PyoColors.Field)
                        .border(1.dp, edge, CircleShape)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(placeholder, style = style, color = PyoColors.Faint, maxLines = 1)
                    }
                    field()
                }
            },
        )
    }
}

/**
 * The dashboard's select field (pyo dash/src/components/ui/Select.tsx): the
 * same pill as [PyoTextField], with the chosen value and a caret. [open]
 * draws the focused edge while its menu is up.
 */
@Composable
fun PyoSelectField(
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    open: Boolean = false,
    error: Boolean = false,
) {
    val edge = when {
        error -> PyoColors.Red
        open -> PyoColors.Blue
        else -> PyoColors.Input
    }
    Column(modifier.fillMaxWidth()) {
        if (label != null) Text(
            label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = PyoColors.Muted,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .drawBehind {
                    if (open || error) {
                        val w = 3.dp.toPx()
                        drawRoundRect(
                            color = (if (error) PyoColors.Red else PyoColors.Blue).copy(alpha = 0.2f),
                            topLeft = Offset(-w, -w),
                            size = Size(size.width + w * 2, size.height + w * 2),
                            cornerRadius = CornerRadius((size.height + w * 2) / 2),
                        )
                    }
                }
                .clip(CircleShape)
                .background(PyoColors.Field)
                .border(1.dp, edge, CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge,
                color = PyoColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(Ph.CaretUpDown, contentDescription = "Choose", tint = PyoColors.Muted, modifier = Modifier.size(14.dp))
        }
    }
}
