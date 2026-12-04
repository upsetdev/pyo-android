package dev.pyo.app.ui.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.pyo.app.data.Snapshot
import dev.pyo.app.data.Session
import dev.pyo.app.ui.Routes
import dev.pyo.app.ui.components.ConfirmDialog
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.Field
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.Tag
import dev.pyo.app.ui.components.bool
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.long
import dev.pyo.app.ui.components.rememberActions
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.str
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.databases.ChoiceDialog
import dev.pyo.app.ui.databases.DatabaseRoutes
import dev.pyo.app.ui.databases.DbField
import dev.pyo.app.ui.databases.SwitchRow
import dev.pyo.app.ui.databases.Volume
import dev.pyo.app.ui.databases.canAdmin
import dev.pyo.app.ui.databases.role
import dev.pyo.app.ui.theme.PyoColors
import dev.pyo.app.ui.components.LocalSession
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// The pages under a service's Settings and a project's Settings. Each one
// reads the service's raw object from the snapshot (its env, cron jobs,
// autoscale and WAF are not in the shared model) and changes it with /ops.

@Serializable
data class FirewallRule(
    val id: String = "",
    val serviceId: String = "",
    val action: String = "allow",
    val operator: String = "in",
    val sources: List<String> = emptyList(),
    val requests: Int? = null,
    val per: String? = null,
    val note: String = "",
)

/** The service's object from the snapshot, or null. */
fun Snapshot.serviceRaw(id: String): JsonObject? =
    (raw["services"] as? JsonArray)?.firstOrNull { (it as? JsonObject)?.str("id") == id } as? JsonObject

@Composable
private fun ServiceMissing(title: String, onBack: () -> Unit) {
    Screen(title = title, onBack = onBack) { item { Empty("This service isn't there anymore") } }
}

// ── Variables ──────────────────────────────────────────────────────────

@Composable
fun VariablesScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val session = LocalSession.current
    val actions = rememberActions()
    val s = snap.service(id)
    val raw = snap.serviceRaw(id)
    if (s == null) return ServiceMissing("Variables") { nav.popBackStack() }
    val admin = canAdmin(snap.role(s.teamId, snap.user.email))
    val env = (raw?.get("env") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    var shown by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    Screen(title = "Variables", subtitle = s.name, onBack = { nav.popBackStack() }) {
        item {
            Section("Variables") {
                if (env.isEmpty()) Empty("No variables", "Set them on the dashboard. Pyo sends them on the next deploy.")
                env.forEachIndexed { i, v ->
                    val key = v.str("key").orEmpty()
                    val secret = v.bool("secret") == true
                    val envId = v.str("id").orEmpty()
                    val value = if (secret) shown[envId] ?: (if (v.bool("hasValue") == true) "••••••••" else "Not set")
                    else v.str("value").orEmpty()
                    ListRow(
                        title = key,
                        subtitle = if (secret) "Secret · $value" else value,
                        mono = true,
                        trailing = {
                            if (secret && admin && shown[envId] == null && v.bool("hasValue") == true) TextButton(onClick = {
                                actions.call {
                                    val res = session.api.op("revealSecret", buildJsonObject {
                                        put("serviceId", id)
                                        put("envId", envId)
                                    })
                                    shown = shown + (envId to (res.str("value") ?: ""))
                                }
                            }) { Text("Reveal") }
                        },
                        divider = i < env.lastIndex,
                    )
                }
            }
        }
    }
}

// ── Domains ────────────────────────────────────────────────────────────

@Composable
fun DomainsScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val s = snap.service(id)
    if (s == null) return ServiceMissing("Domains") { nav.popBackStack() }
    val admin = canAdmin(snap.role(s.teamId, snap.user.email))
    var removing by remember { mutableStateOf<dev.pyo.app.data.Domain?>(null) }

    Screen(title = "Domains", subtitle = s.name, onBack = { nav.popBackStack() }) {
        if (s.domains.isEmpty()) item { Empty("No domains yet", "Add one on the dashboard. Pyo checks its DNS here once it's there.") }
        s.domains.forEach { d ->
            item {
                Section(d.hostname) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(d.status)
                        Text(
                            listOfNotNull(humanize(d.status), d.tls.takeIf { it.isNotBlank() }?.let { "TLS $it" }, d.error?.takeIf { it.isNotBlank() })
                                .joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = PyoColors.Muted,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    ListRow(
                        title = "Check DNS now",
                        onClick = if (admin) ({ actions.run("verifyDomain", buildJsonObject {
                            put("serviceId", s.id)
                            put("domainId", d.id)
                        }, success = "Checking ${d.hostname}") }) else null,
                    )
                    if (admin) ListRow(
                        title = "Remove domain",
                        icon = Icons.Outlined.Delete,
                        divider = false,
                        onClick = { removing = d },
                    )
                }
            }
        }
    }

    removing?.let { d ->
        ConfirmDialog(
            title = "Remove ${d.hostname}?",
            body = "Traffic to it stops right away. Its DNS record stays unless you remove it at your DNS provider.",
            confirm = "Remove",
            danger = true,
            onConfirm = {
                removing = null
                actions.run("removeDomain", buildJsonObject {
                    put("serviceId", s.id)
                    put("domainId", d.id)
                }, success = "Domain removed")
            },
            onDismiss = { removing = null },
        )
    }
}

// ── Volumes ────────────────────────────────────────────────────────────

@Composable
fun ServiceVolumesScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val s = snap.service(id)
    if (s == null) return ServiceMissing("Volumes") { nav.popBackStack() }
    val admin = canAdmin(snap.role(s.teamId, snap.user.email))
    val volumes = snap.list<Volume>("volumes").filter { it.serviceId == id }
    var adding by remember { mutableStateOf(false) }
    var detaching by remember { mutableStateOf<Volume?>(null) }

    Screen(
        title = "Volumes",
        subtitle = s.name,
        onBack = { nav.popBackStack() },
    ) {
        item {
            Section("Attached", action = if (admin) "Add" else null, onAction = { adding = true }) {
                if (volumes.isEmpty()) Empty("No volumes", "A volume keeps the service's files between deploys.")
                volumes.forEachIndexed { i, v ->
                    ListRow(
                        title = v.name,
                        subtitle = listOfNotNull(
                            "${v.sizeGi} GB",
                            v.mountPath?.let { "at $it" },
                            humanize(v.status),
                        ).joinToString(" · "),
                        chevron = true,
                        divider = i < volumes.lastIndex || admin,
                        onClick = { nav.navigate(DatabaseRoutes.volume(v.id)) },
                    )
                    if (admin) ListRow(
                        title = "Detach",
                        subtitle = "Unmounted on the next deploy. The data stays.",
                        icon = Icons.Outlined.Delete,
                        divider = i < volumes.lastIndex,
                        onClick = { detaching = v },
                    )
                }
            }
        }
    }

    if (adding) AddVolumeDialog(onDismiss = { adding = false }) { name, mountPath, size ->
        adding = false
        actions.run("addVolume", buildJsonObject {
            put("id", Session.newId("vol"))
            put("serviceId", s.id)
            put("name", name)
            put("mountPath", mountPath)
            put("sizeGi", size)
        }, success = "Volume added. It mounts on the next deploy.")
    }
    detaching?.let { v ->
        ConfirmDialog(
            title = "Detach ${v.name}?",
            body = "The volume keeps its data. ${s.name} stops using it on the next deploy.",
            confirm = "Detach",
            danger = true,
            onConfirm = {
                detaching = null
                actions.run("detachVolume", buildJsonObject { put("id", v.id) }, success = "Detached")
            },
            onDismiss = { detaching = null },
        )
    }
}

@Composable
private fun AddVolumeDialog(onDismiss: () -> Unit, onAdd: (name: String, mountPath: String, sizeGi: Int) -> Unit) {
    var name by remember { mutableStateOf("data") }
    var mountPath by remember { mutableStateOf("/data") }
    var size by remember { mutableStateOf("10") }
    val n = size.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New volume") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DbField("Name", name, { name = it.lowercase() })
                DbField("Mount path", mountPath, { mountPath = it }, placeholder = "/data")
                DbField("Size (GB)", size, { if (it.all(Char::isDigit)) size = it }, numeric = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(name.trim(), mountPath.trim(), n) },
                enabled = name.isNotBlank() && mountPath.startsWith("/") && n > 0,
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
}

// ── Scaling ────────────────────────────────────────────────────────────

@Composable
fun AutoscaleScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val s = snap.service(id)
    val raw = snap.serviceRaw(id)
    if (s == null) return ServiceMissing("Scaling") { nav.popBackStack() }
    val current = raw?.get("autoscale") as? JsonObject
    var min by remember(s.id) { mutableStateOf((current?.long("min") ?: 1L).toString()) }
    var max by remember(s.id) { mutableStateOf((current?.long("max") ?: 3L).toString()) }
    var cpu by remember(s.id) { mutableStateOf((current?.long("targetCpu") ?: 70L).toString()) }
    var memory by remember(s.id) { mutableStateOf((current?.long("targetMemory") ?: 0L).takeIf { it > 0 }?.toString().orEmpty()) }
    val lo = min.toIntOrNull() ?: 0
    val hi = max.toIntOrNull() ?: 0
    val target = cpu.toIntOrNull() ?: 0
    val valid = lo >= 1 && hi >= lo && target in 1..100

    Screen(title = "Scaling", subtitle = s.name, onBack = { nav.popBackStack() }) {
        item {
            Section("Autoscaling") {
                SwitchRow(
                    "Scale on load",
                    if (current == null) "Off. The service runs its set number of replicas." else "On. Replicas follow the load between the limits.",
                    current != null,
                    divider = false,
                ) { on ->
                    if (!on) actions.run("setAutoscale", buildJsonObject {
                        put("id", s.id)
                        put("autoscale", JsonNull)
                    }, success = "Autoscaling off")
                }
            }
        }
        item {
            Section("Limits") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DbField("Fewest replicas", min, { if (it.all(Char::isDigit)) min = it }, numeric = true)
                    DbField("Most replicas", max, { if (it.all(Char::isDigit)) max = it }, numeric = true)
                    DbField("Target CPU (%)", cpu, { if (it.all(Char::isDigit)) cpu = it }, numeric = true)
                    DbField("Target memory (%, optional)", memory, { if (it.all(Char::isDigit)) memory = it }, numeric = true)
                    if (!valid) Text(
                        "Fewest is at least 1, most is at least fewest, and the CPU target is 1 to 100.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PyoColors.Muted,
                    )
                    Button(
                        onClick = {
                            actions.run("setAutoscale", buildJsonObject {
                                put("id", s.id)
                                put("autoscale", buildJsonObject {
                                    put("min", lo)
                                    put("max", hi)
                                    put("targetCpu", target)
                                    memory.toIntOrNull()?.let { put("targetMemory", it) }
                                })
                            }, success = "Scaling saved")
                        },
                        enabled = valid && !actions.busy.value,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Save") }
                }
            }
        }
    }
}

// ── Cron jobs ──────────────────────────────────────────────────────────

@Composable
fun CronScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val s = snap.service(id)
    val raw = snap.serviceRaw(id)
    if (s == null) return ServiceMissing("Cron jobs") { nav.popBackStack() }
    val admin = canAdmin(snap.role(s.teamId, snap.user.email))
    val jobs = (raw?.get("cronJobs") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<JsonObject?>(null) }

    Screen(
        title = "Cron jobs",
        subtitle = s.name,
        onBack = { nav.popBackStack() },
    ) {
        item {
            Section("Jobs", action = if (admin) "Add" else null, onAction = { adding = true }) {
                if (jobs.isEmpty()) Empty("No cron jobs", "A job runs a command on a schedule, in UTC, with the service's image and variables.")
                jobs.forEachIndexed { i, j ->
                    val paused = j.bool("paused") == true
                    ListRow(
                        title = j.str("name").orEmpty(),
                        subtitle = listOfNotNull(j.str("schedule"), j.str("command"), if (paused) "Paused" else null).joinToString(" · "),
                        trailing = { if (paused) Tag("Paused") },
                        divider = true,
                    )
                    if (admin) {
                        ListRow(
                            title = "Run now",
                            onClick = {
                                actions.run("runCronJob", buildJsonObject {
                                    put("serviceId", s.id)
                                    put("id", j.str("id").orEmpty())
                                }, success = "Job started")
                            },
                        )
                        ListRow(
                            title = if (paused) "Resume" else "Pause",
                            onClick = {
                                actions.run("saveCronJob", buildJsonObject {
                                    put("serviceId", s.id)
                                    put("id", j.str("id").orEmpty())
                                    put("name", j.str("name").orEmpty())
                                    put("schedule", j.str("schedule").orEmpty())
                                    put("command", j.str("command").orEmpty())
                                    put("paused", !paused)
                                }, success = if (paused) "Resumed" else "Paused")
                            },
                        )
                        ListRow(
                            title = "Remove",
                            icon = Icons.Outlined.Delete,
                            divider = i < jobs.lastIndex,
                            onClick = { removing = j },
                        )
                    }
                }
            }
        }
    }

    if (adding) AddCronDialog(onDismiss = { adding = false }) { name, schedule, command ->
        adding = false
        actions.run("saveCronJob", buildJsonObject {
            put("serviceId", s.id)
            put("name", name)
            put("schedule", schedule)
            put("command", command)
            put("paused", false)
        }, success = "Cron job added")
    }
    removing?.let { j ->
        ConfirmDialog(
            title = "Remove ${j.str("name").orEmpty()}?",
            body = "Its scheduled runs stop. Past runs stay in the logs.",
            confirm = "Remove",
            danger = true,
            onConfirm = {
                removing = null
                actions.run("removeCronJob", buildJsonObject {
                    put("serviceId", s.id)
                    put("id", j.str("id").orEmpty())
                }, success = "Cron job removed")
            },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun AddCronDialog(onDismiss: () -> Unit, onAdd: (name: String, schedule: String, command: String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var schedule by remember { mutableStateOf("0 3 * * *") }
    var command by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New cron job") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DbField("Name", name, { name = it.lowercase() }, placeholder = "cleanup")
                DbField("Schedule (UTC)", schedule, { schedule = it }, placeholder = "0 3 * * *")
                DbField("Command", command, { command = it }, placeholder = "./cleanup.sh")
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(name.trim(), schedule.trim(), command.trim()) },
                enabled = name.isNotBlank() && schedule.isNotBlank() && command.isNotBlank(),
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
}

// ── Firewall ───────────────────────────────────────────────────────────

@Composable
fun FirewallScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val s = snap.service(id)
    if (s == null) return ServiceMissing("Firewall") { nav.popBackStack() }
    val admin = canAdmin(snap.role(s.teamId, snap.user.email))
    val rules = snap.list<FirewallRule>("firewallRules").filter { it.serviceId == id }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<FirewallRule?>(null) }

    Screen(title = "Firewall", subtitle = s.name, onBack = { nav.popBackStack() }) {
        item {
            Section("Access rules", action = if (admin) "Add" else null, onAction = { adding = true }) {
                if (rules.isEmpty()) Empty("No rules", "Without rules, every client can reach the service. Rules are checked from the first one.")
                rules.forEachIndexed { i, r ->
                    ListRow(
                        title = "${humanize(r.action)} ${if (r.operator == "notIn") "all except" else "from"} ${r.sources.ifEmpty { listOf("anyone") }.joinToString(", ")}",
                        subtitle = listOfNotNull(
                            r.requests?.let { "$it per ${r.per ?: "second"}" },
                            r.note.takeIf { it.isNotBlank() },
                        ).joinToString(" · ").ifBlank { null },
                        divider = i < rules.lastIndex || admin,
                    )
                    if (admin) ListRow(
                        title = "Remove rule",
                        icon = Icons.Outlined.Delete,
                        divider = i < rules.lastIndex,
                        onClick = { removing = r },
                    )
                }
            }
        }
    }

    if (adding) AddRuleDialog(onDismiss = { adding = false }) { action, sources, note ->
        adding = false
        actions.run("addFirewallRule", buildJsonObject {
            put("id", Session.newId("fwr"))
            put("serviceId", s.id)
            put("action", action)
            put("operator", "in")
            put("sources", JsonArray(sources.map { JsonPrimitive(it) }))
            put("note", note)
        }, success = "Rule added")
    }
    removing?.let { r ->
        ConfirmDialog(
            title = "Remove this rule?",
            body = "Traffic it covered is checked against the rules after it.",
            confirm = "Remove",
            danger = true,
            onConfirm = {
                removing = null
                actions.run("removeFirewallRule", buildJsonObject { put("id", r.id) }, success = "Rule removed")
            },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun AddRuleDialog(onDismiss: () -> Unit, onAdd: (action: String, sources: List<String>, note: String) -> Unit) {
    var action by remember { mutableStateOf("allow") }
    var sources by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    val list = sources.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(humanize(action), modifier = Modifier.weight(1f))
                    TextButton(onClick = { picking = true }) { Text("Change") }
                }
                DbField("Addresses or countries", sources, { sources = it }, placeholder = "203.0.113.0/24, DE")
                DbField("Note (optional)", note, { note = it })
                Text(
                    "Leave addresses empty to match any client.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PyoColors.Muted,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(action, list, note.trim()) }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
    if (picking) ChoiceDialog(
        title = "Action",
        options = listOf("allow" to "Allow", "block" to "Block"),
        selected = action,
        onPick = { action = it; picking = false },
        onDismiss = { picking = false },
    )
}

// ── Web firewall ───────────────────────────────────────────────────────

@Composable
fun WafScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val s = snap.service(id)
    val raw = snap.serviceRaw(id)
    if (s == null) return ServiceMissing("Web firewall") { nav.popBackStack() }
    val waf = raw?.get("waf") as? JsonObject
    val mode = waf?.str("mode") ?: "off"
    var picking by remember { mutableStateOf(false) }

    Screen(title = "Web firewall", subtitle = s.name, onBack = { nav.popBackStack() }) {
        item {
            Section("Web application firewall") {
                Field("Mode", humanize(mode))
                Field("Strictness", waf?.long("level")?.let { "Level $it of 4" } ?: "Level 1 of 4", divider = false)
            }
        }
        item {
            Section("Change") {
                ListRow(title = "Mode", subtitle = "Off, log only, or block. Log lets you see what would be blocked first.", chevron = true, divider = false, onClick = { picking = true })
            }
        }
        item {
            Text(
                "The firewall runs on the service's cluster and covers all of the service's domains.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (picking) ChoiceDialog(
        title = "Web firewall mode",
        options = listOf("off" to "Off", "log" to "Log only", "block" to "Block"),
        selected = mode,
        onPick = {
            picking = false
            actions.run("setServiceWaf", buildJsonObject {
                put("serviceId", s.id)
                put("mode", it)
            }, success = "Web firewall ${humanize(it).lowercase()}")
        },
        onDismiss = { picking = false },
    )
}

// ── Project settings ───────────────────────────────────────────────────

@Composable
fun ProjectSettingsScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val project = snap.project(id)
    if (project == null) {
        Screen(title = "Settings", onBack = { nav.popBackStack() }) { item { Empty("This project isn't there anymore") } }
        return
    }
    val admin = canAdmin(snap.role(project.teamId, snap.user.email))
    val isolated = (snap.raw["projects"] as? JsonArray).orEmpty()
        .firstOrNull { (it as? JsonObject)?.str("id") == id }
        ?.let { (it as JsonObject).bool("networkIsolation") } == true
    var name by remember(project.id) { mutableStateOf(project.name) }
    var description by remember(project.id) { mutableStateOf(project.description) }
    var deleting by remember { mutableStateOf(false) }
    var isolate by remember(isolated) { mutableStateOf(isolated) }

    Screen(title = "Project settings", subtitle = project.name, onBack = { nav.popBackStack() }) {
        item {
            Section("Project") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DbField("Name", name, { name = it }, placeholder = "shop")
                    DbField("Description", description, { description = it })
                    Button(
                        onClick = {
                            actions.run("updateProject", buildJsonObject {
                                put("id", project.id)
                                put("name", name.trim())
                                put("description", description.trim())
                            }, success = "Project saved")
                        },
                        enabled = admin && name.isNotBlank() && !actions.busy.value,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Save") }
                }
            }
        }
        item {
            Section("Network") {
                SwitchRow(
                    "Isolate the network",
                    "Only the project's own services and the web server reach them.",
                    isolate,
                    divider = false,
                ) { on ->
                    if (admin) {
                        isolate = on
                        actions.run("setProjectIsolation", buildJsonObject {
                            put("id", project.id)
                            put("isolate", on)
                        }, success = if (on) "Network isolated" else "Network open")
                    }
                }
            }
        }
        if (admin) item {
            Section("Danger") {
                ListRow(
                    title = "Delete project",
                    subtitle = "Deletes its services. Their volumes are kept, detached.",
                    icon = Icons.Outlined.Delete,
                    divider = false,
                    onClick = { deleting = true },
                )
            }
        }
    }

    if (deleting) ConfirmDialog(
        title = "Delete ${project.name}?",
        body = "Its services stop and are deleted. Their volumes are kept, detached. This can't be undone.",
        confirm = "Delete",
        danger = true,
        onConfirm = {
            deleting = false
            actions.run("deleteProject", buildJsonObject {
                put("id", project.id)
                put("deleteVolumes", false)
            }, success = "${project.name} deleted", done = { nav.popBackStack(Routes.PROJECTS, false) })
        },
        onDismiss = { deleting = false },
    )
}
