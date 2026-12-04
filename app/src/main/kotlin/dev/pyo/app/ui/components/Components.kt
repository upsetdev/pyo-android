package dev.pyo.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.pyo.app.ui.theme.PyoColors

private val CardShape = RoundedCornerShape(16.dp)

/** A screen: top bar with an optional back arrow, then a scrolling list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    titleContent: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                if (titleContent != null) titleContent() else Column {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                    if (subtitle != null) Text(
                        subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = PyoColors.Muted,
                    )
                }
            },
            navigationIcon = {
                if (onBack != null) IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PyoColors.Background),
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** A card with an optional label and action above it. */
@Composable
fun Section(
    label: String? = null,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (label != null) Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = PyoColors.Muted, modifier = Modifier.weight(1f))
            if (action != null && onAction != null) Text(
                action,
                style = MaterialTheme.typography.labelMedium,
                color = PyoColors.Blue,
                modifier = Modifier.clickable(onClick = onAction).padding(4.dp),
            )
        }
        Column(
            Modifier.fillMaxWidth().clip(CardShape).background(PyoColors.Card).border(1.dp, PyoColors.Border, CardShape),
            content = content,
        )
    }
}

/** One line in a [Section]: icon, title, muted line, something on the right. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    mono: Boolean = false,
    chevron: Boolean = false,
    divider: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    Column {
        Row(
            modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading(); Spacer(Modifier.width(12.dp))
            } else if (icon != null) {
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(PyoColors.CardRaised),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, null, Modifier.size(18.dp), tint = PyoColors.Muted) }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = if (mono) FontFamily.Monospace else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PyoColors.Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp)); trailing()
            }
            if (chevron) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = PyoColors.Faint)
        }
        if (divider) HorizontalDivider(color = PyoColors.Border, modifier = Modifier.padding(start = 16.dp))
    }
}

/** A label and its value, for detail cards. */
@Composable
fun Field(label: String, value: String, mono: Boolean = false, divider: Boolean = true) {
    ListRow(title = value, subtitle = null, leading = {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = PyoColors.Muted, modifier = Modifier.width(110.dp))
    }, mono = mono, divider = divider)
}

/** The color for a status word Pyo uses (running, failed, pending…). */
fun statusColor(status: String): Color = when (status.lowercase()) {
    "running", "ready", "succeeded", "active", "issued", "success", "healthy", "connected", "ok" -> PyoColors.Green
    "failed", "error", "unreachable", "not_ready", "failure", "degraded" -> PyoColors.Red
    "stopped", "cancelled", "paused", "disabled", "off", "unknown" -> PyoColors.Faint
    else -> PyoColors.Amber
}

@Composable
fun StatusDot(status: String, size: Int = 8) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(statusColor(status)))
}

/** A dot and a word, like "● Running". */
@Composable
fun StatusLabel(status: String, text: String = humanize(status)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(status)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
    }
}

/** A small rounded tag, like "5 servers". */
@Composable
fun Tag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = PyoColors.Muted,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(PyoColors.CardRaised).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Shown in place of a list that has nothing in it. */
@Composable
fun Empty(title: String, body: String? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (body != null) {
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = PyoColors.Muted)
        }
    }
}

/** A red or amber notice inside a list. */
@Composable
fun Notice(text: String, color: Color = PyoColors.Red) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = PyoColors.Text,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).padding(12.dp),
    )
}

/** Fills the screen while the first snapshot loads. Nothing else is drawn, so nothing jumps. */
@Composable
fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = PyoColors.Muted, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
    }
}

/** Monospace text block for logs and commands. */
@Composable
fun Code(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodySmall,
        color = PyoColors.Text,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PyoColors.Card)
            .border(1.dp, PyoColors.Border, RoundedCornerShape(12.dp)).padding(12.dp),
    )
}

/** "waiting_ready" → "Waiting ready". */
fun humanize(s: String): String =
    s.replace('_', ' ').replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase().replaceFirstChar { it.uppercase() }
