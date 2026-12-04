package dev.pyo.app.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.pyo.app.data.LogEntry
import dev.pyo.app.data.PyoException
import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.Session
import dev.pyo.app.ui.Routes
import dev.pyo.app.ui.components.ConfirmDialog
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.Field
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.LocalSnackbar
import dev.pyo.app.ui.components.confirmWithDevice
import dev.pyo.app.ui.components.fragmentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.Notice
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.StatusLabel
import dev.pyo.app.ui.components.ago
import dev.pyo.app.ui.components.dateTime
import dev.pyo.app.ui.components.duration
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.rememberActions
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.time
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

@Composable
fun DeploymentScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val d = snap.deployment(id)
    if (d == null) {
        Screen(title = "Deployment", onBack = { nav.popBackStack() }) { item { Empty("This deployment isn't there anymore") } }
        return
    }
    val service = snap.service(d.serviceId)
    var confirm by remember { mutableStateOf<String?>(null) }
    val isCurrent = service?.currentDeploymentId == d.id

    Screen(
        title = d.revisionLabel.ifBlank { d.id },
        subtitle = service?.name,
        onBack = { nav.popBackStack() },
    ) {
        item {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusLabel(d.status)
                if (isCurrent) {
                    Spacer(Modifier.width(12.dp))
                    Text("Live", style = MaterialTheme.typography.bodySmall, color = PyoColors.Green)
                }
            }
        }
        d.failure?.let { f -> item { Notice("${humanize(f.stage)} failed: ${f.message.ifBlank { f.reason }}") } }
        if (d.autoRolledBack) item { Notice("The previous version was put back.", PyoColors.Amber) }
        d.warnings.forEach { w -> item { Notice(w, PyoColors.Amber) } }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!d.finished) OutlinedButton(onClick = { confirm = "cancel" }, enabled = !actions.busy.value, shape = RoundedCornerShape(12.dp)) {
                    Text("Cancel deployment", color = PyoColors.Text)
                }
                if (d.status == "failed") OutlinedButton(onClick = { confirm = "retry" }, enabled = !actions.busy.value, shape = RoundedCornerShape(12.dp)) {
                    Text("Retry", color = PyoColors.Text)
                }
                if (d.status == "succeeded" && !isCurrent && !d.imageExpired) OutlinedButton(
                    onClick = { confirm = "rollback" },
                    enabled = !actions.busy.value,
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Roll back to this", color = PyoColors.Text) }
            }
        }

        item {
            Section("Details") {
                Field("Started", dateTime(d.createdAt))
                d.finishedAt?.let { Field("Took", duration(it - d.createdAt)) }
                Field("Trigger", humanize(d.trigger))
                if (d.actor.isNotBlank()) Field("By", d.actor)
                Field("Revision", d.revision.ifBlank { "—" }, mono = true, divider = false)
            }
        }
        if (d.stages.isNotEmpty()) item {
            Section("Stages") {
                d.stages.forEachIndexed { i, st ->
                    val took = if (st.startedAt != null && st.finishedAt != null) duration(st.finishedAt - st.startedAt) else null
                    val state = when {
                        st.finishedAt != null -> "succeeded"
                        d.failure?.stage == st.stage -> "failed"
                        st.startedAt != null -> "pending"
                        else -> "unknown"
                    }
                    ListRow(
                        title = humanize(st.stage),
                        leading = { StatusDot(state) },
                        trailing = { if (took != null) Text(took, style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted) },
                        divider = i < d.stages.lastIndex,
                    )
                }
            }
        }
        item {
            Section("Build and deploy log") {
                if (d.logs.isEmpty()) Empty("No log lines yet")
                else Column(Modifier.padding(12.dp)) {
                    d.logs.takeLast(400).forEach { LogLine(it) }
                }
            }
        }
        if (service != null) item {
            Section {
                ListRow(title = "Open ${service.name}", chevron = true, divider = false, onClick = { nav.navigate(Routes.service(service.id)) })
            }
        }
    }

    when (confirm) {
        "cancel" -> ConfirmDialog(
            title = "Cancel this deployment?",
            body = "It stops where it is. The version that's live keeps running.",
            confirm = "Cancel deployment",
            danger = true,
            onConfirm = { confirm = null; actions.run("cancel", buildJsonObject { put("deploymentId", d.id) }, "Deployment cancelled") },
            onDismiss = { confirm = null },
        )
        "retry" -> ConfirmDialog(
            title = "Retry this deployment?",
            body = "Starts it again from the same revision.",
            confirm = "Retry",
            onConfirm = {
                confirm = null
                actions.run("deploy", buildJsonObject {
                    put("serviceId", d.serviceId)
                    put("deploymentId", Session.newId("dpl"))
                    put("trigger", "retry")
                    put("retryOf", d.id)
                }, "Deployment started")
            },
            onDismiss = { confirm = null },
        )
        "rollback" -> ConfirmDialog(
            title = "Roll back ${service?.name.orEmpty()}?",
            body = "Deploys ${d.revisionLabel.ifBlank { d.id }} again, from ${ago(d.createdAt)}.",
            confirm = "Roll back",
            onConfirm = {
                confirm = null
                val activity = context.fragmentActivity()
                if (activity == null) scope.launch { snackbar.showSnackbar("This screen can't ask for your fingerprint. Try again.") }
                else confirmWithDevice(
                    activity,
                    "Roll back ${service?.name.orEmpty()}",
                    onOk = {
                        actions.run("deploy", buildJsonObject {
                            put("serviceId", d.serviceId)
                            put("deploymentId", Session.newId("dpl"))
                            put("trigger", "rollback")
                            put("rollbackOf", d.id)
                        }, "Rolling back")
                    },
                    onError = { scope.launch { snackbar.showSnackbar(it) } },
                )
            },
            onDismiss = { confirm = null },
        )
    }
}

@Composable
fun LogLine(l: LogEntry, showSource: Boolean = false) {
    val color = when (l.level) {
        "error" -> PyoColors.Red
        "warn" -> PyoColors.Amber
        "debug" -> PyoColors.Faint
        else -> PyoColors.Text
    }
    Text(
        buildString {
            if (l.at > 0) append(time(l.at)).append("  ")
            if (showSource && l.source.isNotBlank()) append(l.source.takeLast(5)).append("  ")
            append(l.message)
        },
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.padding(vertical = 1.dp),
    )
}

/** How many lines the screen keeps. */
private const val MAX_LINES = 2000

/**
 * A service's output: the last lines, then new ones as they're printed,
 * over the API's WebSocket. Scrolls with new lines while you're at the end.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(serviceId: String) {
    val nav = LocalNav.current
    val session = LocalSession.current
    val snap = snapshot()
    val service = snap.service(serviceId)
    val lines = remember { mutableStateListOf<LogEntry>() }
    var error by remember { mutableStateOf<String?>(null) }
    var live by remember { mutableStateOf(false) }
    val list = rememberLazyListState()

    DisposableEffect(serviceId) {
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                live = true
                error = null
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val msg = runCatching { PyoJson.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                when ((msg["type"] as? JsonPrimitive)?.content) {
                    "lines" -> {
                        val arr = msg["lines"] as? JsonArray ?: return
                        val got = runCatching { PyoJson.decodeFromJsonElement(ListSerializer(LogEntry.serializer()), arr) }.getOrNull().orEmpty()
                        lines.addAll(got)
                        if (lines.size > MAX_LINES) lines.subList(0, lines.size - MAX_LINES).clear()
                    }
                    "error" -> error = (msg["message"] as? JsonPrimitive)?.content
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                live = false
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                live = false
                error = "The log stream stopped. Go back and open the logs again."
            }
        }
        val ws = try {
            session.api.webSocket("/services/$serviceId/logs/follow", mapOf("tail" to "300"), listener)
        } catch (e: PyoException) {
            error = e.message; null
        }
        onDispose { ws?.close(1000, null) }
    }

    // Follow new lines while the list is at its end.
    val atEnd = !list.canScrollForward
    LaunchedEffect(lines.size) {
        if (atEnd && lines.isNotEmpty()) list.scrollToItem(lines.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Logs", style = MaterialTheme.typography.titleLarge)
                    Text(
                        listOfNotNull(service?.name, if (live) "Live" else null).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = PyoColors.Muted,
                    )
                }
            },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PyoColors.Background),
        )
        error?.let { Column(Modifier.padding(horizontal = 16.dp)) { Notice(it) } }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().padding(12.dp).clip(RoundedCornerShape(12.dp)).background(PyoColors.Card),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
        ) {
            if (lines.isEmpty()) item {
                Text(if (live) "No output yet." else "Connecting…", color = PyoColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            itemsIndexed(lines) { _, l -> LogLine(l, showSource = (service?.replicas ?: 1) > 1) }
        }
    }
}
