package dev.pyo.app.ui.vercel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.pyo.app.data.PyoException
import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.VercelStore
import dev.pyo.app.data.hostOf
import dev.pyo.app.ui.components.PyoButton
import dev.pyo.app.ui.components.ConfirmDialog
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.Tone
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.Notice
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.databases.ChoiceDialog
import dev.pyo.app.ui.databases.SwitchRow
import dev.pyo.app.ui.databases.canAdmin
import dev.pyo.app.ui.databases.role
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// Move to Pyo: Pyo reads the Vercel account with the phone's token and
// creates projects, services and databases from it. The token goes to Pyo
// for this import only, after the person confirms. Pyo doesn't store it.

@Serializable
data class ImportService(
    val key: String = "",
    val sourceName: String = "",
    val warnings: List<String> = emptyList(),
    val importable: Boolean = false,
    val existingId: String? = null,
)

@Serializable
data class ImportStack(
    val key: String = "",
    val sourceName: String = "",
    val warnings: List<String> = emptyList(),
    val importable: Boolean = false,
    val existingProjectId: String? = null,
)

@Serializable
data class ImportDatabase(
    val key: String = "",
    val sourceName: String = "",
    val engine: String = "",
    val action: String = "manual",
    val warnings: List<String> = emptyList(),
    val existingId: String? = null,
)

@Serializable
data class ImportProject(
    val key: String = "",
    val name: String = "",
    val services: List<ImportService> = emptyList(),
    val stacks: List<ImportStack> = emptyList(),
    val databases: List<ImportDatabase> = emptyList(),
    val existingProjectId: String? = null,
)

@Serializable
data class ImportPlan(val projects: List<ImportProject> = emptyList(), val warnings: List<String> = emptyList())

@Serializable
data class ImportItem(val key: String = "", val name: String = "", val kind: String = "")

@Serializable
data class ImportResult(val key: String = "", val name: String = "", val state: String = "", val message: String? = null)

@Serializable
data class ImportRun(
    val id: String = "",
    val status: String = "",
    val items: List<ImportItem> = emptyList(),
    val results: List<ImportResult> = emptyList(),
    val error: String? = null,
) {
    val running: Boolean get() = status == "reading" || status == "importing"
}

/** One thing in the plan that can be picked, with why it can't when it can't. */
data class Pick(val key: String, val name: String, val detail: String, val can: Boolean, val warnings: List<String>)

fun ImportProject.picks(): List<Pick> =
    services.map { s ->
        Pick(s.key, s.sourceName, if (s.existingId != null) "Imported before" else "Service", s.importable && s.existingId == null, s.warnings)
    } + stacks.map { s ->
        Pick(s.key, s.sourceName, if (s.existingProjectId != null) "Imported before" else "Compose stack", s.importable && s.existingProjectId == null, s.warnings)
    } + databases.map { d ->
        val what = when (d.action) {
            "import" -> "${humanize(d.engine)} · data copied"
            "create" -> "${humanize(d.engine)} · made empty"
            else -> "${humanize(d.engine)} · not imported"
        }
        Pick(d.key, d.sourceName, if (d.existingId != null) "Imported before" else what, d.action != "manual" && d.existingId == null, d.warnings)
    }

/** What's picked when the plan arrives: everything that can be. */
fun ImportPlan.defaultPicks(): Set<String> = projects.flatMap { it.picks() }.filter { it.can }.map { it.key }.toSet()

@Composable
fun MoveToPyoScreen() {
    val nav = LocalNav.current
    val session = LocalSession.current
    val snap = snapshot()
    val team = teamId()
    val context = LocalContext.current
    val store = remember { VercelStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val admin = canAdmin(snap.role(team, snap.user.email))
    val clusters = snap.clusters.filter { it.teamId == team && it.status in setOf("connected", "degraded") }
    val host = hostOf(session.account.url)

    var confirming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var plan by remember { mutableStateOf<ImportPlan?>(null) }
    var picks by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clusterId by remember { mutableStateOf(snap.team(team)?.defaultClusterId ?: clusters.firstOrNull()?.id.orEmpty()) }
    var deploy by remember { mutableStateOf(false) }
    var pickingCluster by remember { mutableStateOf(false) }
    var run by remember { mutableStateOf<ImportRun?>(null) }

    fun body(extra: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) = { token: String ->
        buildJsonObject {
            put("teamId", team)
            put("platform", "vercel")
            put("token", token)
            extra()
        }
    }

    fun withToken(block: suspend (String) -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                val token = store.current() ?: throw PyoException("Connect Vercel first.")
                block(token)
            } catch (e: PyoException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    // Follows the import until it ends.
    val runId = run?.id
    val live = run?.running == true
    LaunchedEffect(runId, live) {
        while (runId != null && live) {
            delay(2_000)
            try {
                val next = PyoJson.decodeFromJsonElement(ImportRun.serializer(), session.api.get("/platform-imports/$runId"))
                run = next
                if (!next.running) session.refresh()
            } catch (_: PyoException) {
            }
        }
    }

    Screen(title = "Move to Pyo", subtitle = "From Vercel to ${session.account.label}", onBack = { nav.popBackStack() }) {
        if (!admin) item { Notice("Only the team's owners and admins can import.", PyoColors.Amber) }
        error?.let { item { Notice(it) } }

        val r = run
        if (r != null) {
            item {
                Section("Import") {
                    ListRow(
                        title = humanize(r.status),
                        subtitle = r.error ?: if (r.running) "Pyo keeps going if you leave this page." else null,
                        leading = { StatusDot(if (r.status == "done") "running" else if (r.running) "pending" else "failed") },
                        divider = r.items.isNotEmpty(),
                    )
                    r.items.forEachIndexed { i, it ->
                        val res = r.results.firstOrNull { x -> x.key == it.key }
                        ListRow(
                            title = it.name,
                            tags = listOfNotNull(humanize(it.kind), res?.let { x -> humanize(x.state) } ?: "Waiting", res?.message?.takeIf { m -> m.isNotBlank() })
                                .filter { it.isNotBlank() }.map { it to Tone.Neutral }.ifEmpty { null },
                            leading = { StatusDot(res?.state?.let { s -> if (s == "failed") "failed" else if (s == "created" || s == "skipped") "running" else "pending" } ?: "pending") },
                            divider = i < r.items.lastIndex,
                        )
                    }
                }
            }
            return@Screen
        }

        val p = plan
        if (p == null) {
            item {
                Section("How it works") {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Pyo reads your Vercel projects and shows what it would create. You pick what to import. Pyo makes a project for each Vercel project, with its services, variables and domains.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "To read Vercel, your token is sent to $host for this import. Pyo keeps it in memory and doesn't store it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PyoColors.Muted,
                        )
                    }
                }
            }
            item {
                PyoButton(
                    onClick = { confirming = true },
                    enabled = admin && !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "Reading Vercel…" else "Read my Vercel projects") }
            }
            return@Screen
        }

        if (p.warnings.isNotEmpty()) item { Notice(p.warnings.joinToString("\n"), PyoColors.Amber) }
        if (p.projects.isEmpty()) item { Empty("Nothing to import", "This Vercel token sees no projects.") }
        p.projects.forEach { proj ->
            item {
                Section(proj.name + if (proj.existingProjectId != null) " · imported before" else "") {
                    val list = proj.picks()
                    if (list.isEmpty()) Empty("Nothing in this project to import")
                    list.forEachIndexed { i, x ->
                        ListRow(
                            title = x.name,
                            tags = (listOf(x.detail) + x.warnings).filter { it.isNotBlank() }.map { it to Tone.Neutral }.ifEmpty { null },
                            leading = {
                                Checkbox(
                                    checked = x.can && x.key in picks,
                                    enabled = x.can,
                                    onCheckedChange = { on -> picks = if (on) picks + x.key else picks - x.key },
                                )
                            },
                            divider = i < list.lastIndex,
                        )
                    }
                }
            }
        }
        item {
            Section("Where") {
                ListRow(
                    title = snap.cluster(clusterId)?.name ?: "The team's default cluster",
                    subtitle = "Cluster",
                    chevron = clusters.isNotEmpty(),
                    onClick = if (clusters.isNotEmpty()) ({ pickingCluster = true }) else null,
                )
                SwitchRow(
                    "Deploy after importing",
                    "Off: services are saved, stopped, to deploy when you like.",
                    deploy,
                ) { deploy = it }
            }
        }
        item {
            PyoButton(
                onClick = {
                    withToken { token ->
                        val req = body {
                            if (clusterId.isNotBlank()) put("clusterId", clusterId)
                            put("items", JsonArray(picks.map { JsonPrimitive(it) }))
                            put("deploy", deploy)
                        }(token)
                        run = PyoJson.decodeFromJsonElement(ImportRun.serializer(), session.api.post("/platform-imports", req))
                    }
                },
                enabled = admin && picks.isNotEmpty() && !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (busy) "Starting…" else "Import ${picks.size} ${if (picks.size == 1) "item" else "items"}") }
        }
        item {
            Text(
                "Vercel stays as it is. Nothing there is changed or deleted.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (confirming) ConfirmDialog(
        title = "Send your Vercel token to $host?",
        body = "Pyo uses it to read your Vercel projects for this import, and doesn't store it. You'll pick what to import next.",
        confirm = "Send and read",
        onConfirm = {
            confirming = false
            withToken { token ->
                val got = PyoJson.decodeFromJsonElement(ImportPlan.serializer(), session.api.post("/platform-imports/preview", body {}(token)))
                plan = got
                picks = got.defaultPicks()
            }
        },
        onDismiss = { confirming = false },
    )
    if (pickingCluster) ChoiceDialog(
        title = "Cluster",
        options = clusters.map { it.id to it.name },
        selected = clusterId,
        onPick = { clusterId = it; pickingCluster = false },
        onDismiss = { pickingCluster = false },
    )
}
