package dev.pyo.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.theme.PyoColors
import dev.pyo.app.ui.theme.PyoFonts

// The dashboard's grouped style (pyo dash/src/components/ui/Grouped.tsx):
// a section is a small muted label over one flat rounded group, rows in it
// are divided by hairlines, facts are label and value on one line.

private val GroupShape = RoundedCornerShape(12.dp)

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
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    if (subtitle != null) Text(
                        subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
                        color = PyoColors.Muted,
                    )
                }
            },
            navigationIcon = {
                if (onBack != null) IconButton(onClick = onBack) {
                    Icon(Ph.CaretLeft, contentDescription = "Back", modifier = Modifier.size(22.dp))
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PyoColors.Background),
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            // 108 leaves room for the floating bottom menu. Lists scroll under it.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = content,
        )
    }
}

/**
 * A small label (with an action on its right) over one flat rounded group.
 * [danger] tints both red, for destructive settings.
 */
@Composable
fun Section(
    label: String? = null,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    danger: Boolean = false,
    count: Int? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (label != null || action != null) Row(
            Modifier.fillMaxWidth().heightIn(min = 20.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = if (danger) PyoColors.Red else PyoColors.Muted,
            )
            if (count != null) CountTag(count, Modifier.padding(start = 7.dp))
            Spacer(Modifier.weight(1f))
            if (action != null && onAction != null) Text(
                action,
                style = MaterialTheme.typography.labelMedium,
                color = PyoColors.Info,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onAction).padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        Column(
            Modifier.fillMaxWidth().clip(GroupShape).background(if (danger) PyoColors.Red.copy(alpha = 0.07f) else PyoColors.Card),
            content = content,
        )
    }
}

/** An icon on the accent tile rows use. */
@Composable
fun IconTile(icon: ImageVector, size: Int = 32, tint: Color = PyoColors.Muted, background: Color = PyoColors.Accent) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(8.dp)).background(background),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size((size * 0.47f).dp), tint = tint) }
}

/** One line in a [Section]: icon tile, title, muted line, something on the right. */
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
    danger: Boolean = false,
    tags: List<Pair<String, Tone>>? = null,
    onClick: (() -> Unit)? = null,
) {
    Column {
        Row(
            modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .defaultMinSize(minHeight = 52.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading(); Spacer(Modifier.width(12.dp))
            } else if (icon != null) {
                IconTile(icon, tint = if (danger) PyoColors.Red else PyoColors.Muted, background = if (danger) PyoColors.Red.copy(alpha = 0.12f) else PyoColors.Accent)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    fontFamily = if (mono) PyoFonts.Mono else null,
                    color = if (danger) PyoColors.Red else PyoColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tags != null) {
                    Spacer(Modifier.height(4.dp))
                    TagRow(tags)
                } else if (!subtitle.isNullOrBlank()) Text(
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
            if (chevron) Icon(Ph.CaretRight, null, Modifier.padding(start = 4.dp).size(14.dp), tint = PyoColors.Faint)
        }
        if (divider) HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
    }
}

/** A fact: its label on the left, the value on the right (DetailRow). */
@Composable
fun Field(label: String, value: String, mono: Boolean = false, divider: Boolean = true) {
    Column {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal), color = PyoColors.Muted)
            Spacer(Modifier.width(16.dp))
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                fontFamily = if (mono) PyoFonts.Mono else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
        if (divider) HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
    }
}

/** A number at a glance: an icon tile, the value with its unit, and what it counts. */
@Composable
fun Stat(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier, unit: String? = null, extra: (@Composable () -> Unit)? = null) {
    Column(modifier.clip(GroupShape).background(PyoColors.Card).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, size = 36)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    if (unit != null) Text(
                        " $unit",
                        style = MaterialTheme.typography.bodySmall,
                        color = PyoColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                Text(label, style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (extra != null) {
            Spacer(Modifier.height(10.dp)); extra()
        }
    }
}

/** The dashboard's switch: 38 by 22, green when on, a bar mark on, a ring mark off. */
@Composable
fun PyoSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    val track by animateColorAsState(if (checked) PyoColors.SwitchOn else PyoColors.SwitchOff, label = "track")
    val knob by animateDpAsState(if (checked) 18.dp else 2.dp, label = "knob")
    Box(
        Modifier
            .size(width = 38.dp, height = 22.dp)
            .clip(CircleShape)
            .background(if (enabled) track else track.copy(alpha = 0.5f))
            .then(if (onChange != null) Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange) else Modifier),
    ) {
        if (checked) Box(Modifier.align(Alignment.CenterStart).offset(x = 8.dp).size(width = 1.5.dp, height = 8.dp).background(Color.White, CircleShape))
        else Box(
            Modifier.align(Alignment.CenterEnd).offset(x = (-5).dp).size(8.dp)
                .border(1.5.dp, PyoColors.Muted.copy(alpha = 0.7f), CircleShape),
        )
        Box(
            Modifier.align(Alignment.CenterStart).offset(x = knob).size(18.dp).clip(CircleShape)
                .background(if (checked) Color.White else PyoColors.SwitchKnob),
        )
    }
}

/** A secondary action: a pill on the accent fill, no border. */
@Composable
fun SecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    // The dashboard's secondary button: the card's surface with the field's edge.
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        border = BorderStroke(1.dp, PyoColors.Input),
        colors = ButtonDefaults.buttonColors(
            containerColor = PyoColors.Raised,
            contentColor = PyoColors.Text,
            disabledContainerColor = PyoColors.Accent.copy(alpha = 0.5f),
            disabledContentColor = PyoColors.Faint,
        ),
        content = content,
    )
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
        Spacer(Modifier.width(7.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = PyoColors.Text)
    }
}

/** How a badge reads. */
enum class Tone { Neutral, Success, Warning, Danger, Info }

/** A small rounded badge, like "Live" or "5 servers". */
@Composable
fun Tag(text: String, tone: Tone = Tone.Neutral, modifier: Modifier = Modifier, mono: Boolean = false) {
    val (bg, fg) = when (tone) {
        // The accent fill, a step above a card, so a tag shows on one.
        Tone.Neutral -> PyoColors.Accent to PyoColors.Muted
        Tone.Success -> PyoColors.Green.copy(alpha = 0.12f) to PyoColors.Green
        Tone.Warning -> PyoColors.Amber.copy(alpha = 0.12f) to PyoColors.Amber
        Tone.Danger -> PyoColors.Red.copy(alpha = 0.12f) to PyoColors.Red
        Tone.Info -> PyoColors.Blue.copy(alpha = 0.12f) to PyoColors.Info
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = if (mono) PyoFonts.Mono else null,
        color = fg,
        maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Facts as tags, under a row's title. They scroll sideways rather than wrap. */
@Composable
fun TagRow(tags: List<Pair<String, Tone>>, modifier: Modifier = Modifier) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tags.forEach { (text, tone) -> Tag(text, tone) }
    }
}

/** A count next to a heading, as the dashboard's tab counts read. */
@Composable
fun CountTag(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 17.dp).widthIn(min = 17.dp).clip(RoundedCornerShape(5.dp)).background(PyoColors.Accent).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("$count", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = PyoColors.Muted, maxLines = 1)
    }
}

/** Shown in place of a list that has nothing in it. */
@Composable
fun Empty(title: String, body: String? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (body != null) {
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = PyoColors.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** A red, amber or blue notice: a flat tinted block. */
@Composable
fun Notice(text: String, color: Color = PyoColors.Red) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = PyoColors.Text,
        modifier = Modifier.fillMaxWidth().clip(GroupShape).background(color.copy(alpha = 0.09f)).padding(12.dp),
    )
}

/** Muted notes under a group, with a small icon (Footnotes). */
@Composable
fun Footnote(text: String, icon: ImageVector = Ph.Info) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Icon(icon, null, Modifier.padding(top = 2.dp).size(13.dp), tint = PyoColors.Muted)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
    }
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
        fontFamily = PyoFonts.Mono,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 18.sp),
        color = Color(0xFFD6D6D6),
        modifier = modifier.fillMaxWidth().clip(GroupShape).background(PyoColors.Card).padding(12.dp),
    )
}

/** "waiting_ready" → "Waiting ready". */
fun humanize(s: String): String =
    s.replace('_', ' ').replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase().replaceFirstChar { it.uppercase() }

/** For callers that set a font family per text: the app's mono font. */
val MonoFamily: FontFamily get() = PyoFonts.Mono
