package dev.pyo.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.theme.PyoColors

// The dashboard's menu (pyo dash/src/components/ui/Menu.tsx): a panel on the
// page color with a 1 dp card edge and 12 dp corners. Its rows have 8 dp
// corners, a small muted heading groups them, a hairline separates groups.
// Every dropdown in the app is built from these.

@Composable
fun PyoMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 220.dp),
        shape = RoundedCornerShape(12.dp),
        containerColor = PyoColors.Background,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, PyoColors.CardBorder),
        content = content,
    )
}

/** A small muted heading over a group of rows, like "Teams". */
@Composable
fun PyoMenuLabel(text: String, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = PyoColors.Muted, modifier = Modifier.weight(1f))
        if (trailing != null) Text(
            trailing,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
            color = PyoColors.Muted,
        )
    }
}

/**
 * One row: something in front, the text, a muted [hint] on the right, and a
 * check when it is the one in use. 40 dp high, so a finger can hit it.
 */
@Composable
fun PyoMenuItem(
    text: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    hint: String? = null,
    current: Boolean = false,
    danger: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (current) PyoColors.Accent else Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (danger) PyoColors.Red else PyoColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (hint != null) Text(
            hint,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
            color = PyoColors.Muted,
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp),
        )
        if (current) Icon(Ph.Check, contentDescription = "Current", tint = PyoColors.Text, modifier = Modifier.padding(start = 8.dp).size(14.dp))
    }
}

/** A hairline between two groups of rows. */
@Composable
fun PyoMenuSeparator() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = PyoColors.Border, thickness = 1.dp)
}

/** A team's initial on a blue-tinted disc, as the dashboard's team menu shows it. */
@Composable
fun TeamAvatar(name: String, size: Int = 20) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(PyoColors.Blue.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
            color = PyoColors.Info,
        )
    }
}
