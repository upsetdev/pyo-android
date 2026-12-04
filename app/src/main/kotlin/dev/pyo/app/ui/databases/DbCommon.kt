package dev.pyo.app.ui.databases

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.pyo.app.data.PyoException
import dev.pyo.app.ui.Routes
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.LocalSnackbar
import dev.pyo.app.ui.enc
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Every screen of the databases and storage area. */
object DatabaseRoutes {
    const val TAB = Routes.DATABASES

    const val NEW = "databases/new/{engine}"
    fun new(engine: String) = "databases/new/${enc(engine)}"

    const val DB = "database/{id}"
    fun db(id: String) = "database/${enc(id)}"

    const val CONNECT = "database/{id}/connect"
    fun connect(id: String) = "database/${enc(id)}/connect"

    const val BACKUPS = "database/{id}/backups"
    fun backups(id: String) = "database/${enc(id)}/backups"

    const val EXTENSIONS = "database/{id}/extensions"
    fun extensions(id: String) = "database/${enc(id)}/extensions"

    const val LOGS = "database/{id}/logs"
    fun logs(id: String) = "database/${enc(id)}/logs"

    const val ANALYTICS = "database/{id}/analytics"
    fun analytics(id: String) = "database/${enc(id)}/analytics"

    const val SETTINGS = "database/{id}/settings"
    fun settings(id: String) = "database/${enc(id)}/settings"

    const val IMPORT = "databases/import/{engine}"
    fun importInto(engine: String) = "databases/import/${enc(engine)}"

    const val TEAM_BACKUPS = "databases/backups"
    const val VOLUMES = "databases/volumes"
    const val IMAGES = "databases/images"
    const val REGISTRY = "databases/registry"

    const val VOLUME = "databases/volume/{id}"
    fun volume(id: String) = "databases/volume/${enc(id)}"
}

/** The result of a fetch, kept on screen while it refreshes. */
class Remote<T>(val value: T? = null, val error: String? = null, val loading: Boolean = true)

/**
 * Fetches something from Pyo while the screen is open. The old value stays
 * until the new one arrives, so the screen doesn't flash.
 */
@Composable
fun <T> rememberRemote(vararg keys: Any?, load: suspend () -> T): Remote<T> {
    val session = LocalSession.current
    var state by remember { mutableStateOf(Remote<T>()) }
    val key = keys.joinToString("|") { it?.toString().orEmpty() }
    LaunchedEffect(session, key) {
        try {
            state = Remote(load(), null, false)
        } catch (e: PyoException) {
            state = Remote(state.value, e.message, false)
        }
    }
    return state
}

/** Fetches again every [everyMs] while the screen is open, without clearing the old value. */
@Composable
fun <T> rememberLive(everyMs: Long = 5_000, key: String = "", load: suspend () -> T): Remote<T> {
    val session = LocalSession.current
    var state by remember { mutableStateOf(Remote<T>()) }
    LaunchedEffect(session, key) {
        while (true) {
            try {
                state = Remote(load(), null, false)
            } catch (e: PyoException) {
                state = Remote(state.value, e.message, false)
            }
            delay(everyMs)
        }
    }
    return state
}

/** Copies [text] and says so. */
@Composable
fun CopyButton(text: String, label: String = "Copy") {
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    IconButton(onClick = {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Pyo", text))
        scope.launch { snackbar.showSnackbar("Copied") }
    }) { Icon(Icons.Outlined.ContentCopy, label, tint = PyoColors.Faint, modifier = Modifier.height(18.dp)) }
}

/** A value with its label and a copy button. */
@Composable
fun ValueRow(label: String, value: String, divider: Boolean = true) {
    ListRow(title = value, subtitle = label, trailing = { CopyButton(value) }, mono = true, divider = divider)
}

@Composable
fun DbField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String? = null,
    numeric: Boolean = false,
    secret: Boolean = false,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Picks one of [options]: value to label. */
@Composable
fun ChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    val on = value == selected
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (on) PyoColors.Text else PyoColors.Muted,
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) PyoColors.CardRaised else Color.Transparent)
                            .clickable { onPick(value) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
}

/** A small line chart from a series that may have gaps. */
@Composable
fun Sparkline(values: List<Double?>, modifier: Modifier = Modifier, color: Color = PyoColors.Blue) {
    Canvas(modifier.fillMaxWidth().height(44.dp)) {
        val clean = values.mapNotNull { it?.toFloat() }
        if (clean.size < 2) return@Canvas
        val min = clean.min()
        val max = clean.max()
        val span = (max - min).takeIf { it > 0f } ?: 1f
        val step = size.width / (clean.size - 1)
        val pad = 2.dp.toPx()
        val path = Path()
        clean.forEachIndexed { i, v ->
            val x = i * step
            val y = size.height - pad - ((v - min) / span) * (size.height - pad * 2)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
    }
}

/** A number with its label and an optional sparkline. */
@Composable
fun Metric(
    label: String,
    value: String,
    values: List<Double?> = emptyList(),
    color: Color = PyoColors.Blue,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PyoColors.Card)
            .border(1.dp, PyoColors.Border, RoundedCornerShape(12.dp))
            .padding(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
        Text(value, style = MaterialTheme.typography.titleMedium)
        if (values.count { it != null } > 1) {
            Sparkline(values, Modifier.padding(top = 6.dp), color)
        }
    }
}

/** "1.5 GB" for a byte count. */
fun bytes(v: Long?): String = when {
    v == null -> ""
    v >= 1_000_000_000 -> "%.1f GB".format(v / 1_000_000_000.0)
    v >= 1_000_000 -> "%.1f MB".format(v / 1_000_000.0)
    v >= 1_000 -> "%.1f KB".format(v / 1_000.0)
    else -> "$v B"
}

/** "0.25 vCPU" from millicores, like the dashboard. */
fun vcpu(millis: Int): String = "${if (millis % 1000 == 0) millis / 1000 else "%.3f".format(millis / 1000.0).trimEnd('0').trimEnd('.')} vCPU"

/** "512 MiB" or "1.5 GiB", from MiB. */
fun mibText(mi: Int): String = if (mi < 1024) "$mi MiB" else "%.1f GiB".format(mi / 1024.0)

/** The default size presets. */
val DbSizes = listOf(
    "small" to "Small",
    "medium" to "Medium",
    "large" to "Large",
    "xlarge" to "Extra large",
)

/** Presets each engine allows: MySQL needs at least 1 GiB. */
fun sizesFor(engine: String): List<Pair<String, String>> =
    if (engine == "mysql") DbSizes.filter { it.first != "small" } else DbSizes

/** The number of instances a high-availability choice means. */
fun instanceChoices(engine: String): List<Pair<Int, String>> = when (engine) {
    "postgres" -> listOf(1 to "Single server", 3 to "High availability, 2 replicas", 5 to "High availability, 4 replicas", 7 to "High availability, 6 replicas", 9 to "High availability, 8 replicas")
    "valkey" -> listOf(1 to "Single server", 3 to "High availability, 2 replicas", 5 to "High availability, 4 replicas")
    else -> listOf(1 to "Single server", 3 to "High availability, 2 replicas", 5 to "High availability, 4 replicas")
}

/** The status dot color for a database. */
fun dbStatusColor(d: Db): String = when {
    d.phase.equals("Ready", true) -> "running"
    d.phase.equals("Failed", true) -> "failed"
    d.phase.equals("Degraded", true) -> "degraded"
    else -> "pending"
}
