package dev.pyo.app.ui.databases

import dev.pyo.app.ui.components.PyoButton
import dev.pyo.app.ui.components.PyoDialog
import dev.pyo.app.ui.components.PyoGhostButton
import dev.pyo.app.ui.components.Stat
import dev.pyo.app.ui.components.Footnote
import dev.pyo.app.ui.components.mib
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.components.SecondaryButton
import dev.pyo.app.ui.components.PyoSwitch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.Service
import dev.pyo.app.data.Session
import dev.pyo.app.ui.components.ConfirmDialog
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.Field
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.Tone
import dev.pyo.app.ui.components.Loading
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.Notice
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.StatusLabel
import dev.pyo.app.ui.components.Tag
import dev.pyo.app.ui.components.TeamSwitcher
import dev.pyo.app.ui.components.ago
import dev.pyo.app.ui.components.bool
import dev.pyo.app.ui.components.dateTime
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.long
import dev.pyo.app.ui.components.plural
import dev.pyo.app.ui.components.rememberActions
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.str
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.components.time
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// The Databases tab: Postgres, MySQL and KV databases with their connect,
// backup, extension, log, analytics and settings pages, plus team backups,
// volumes, images and the registry. Mirrors pyo 0.53.0's dashboard pages.

fun NavGraphBuilder.databasesGraph() {
    composable(DatabaseRoutes.TAB) { DatabasesScreen() }
    composable(DatabaseRoutes.NEW) { NewDatabaseScreen(it.arguments?.getString("engine") ?: "postgres") }
    composable(DatabaseRoutes.DB) { DatabaseScreen(it.arguments?.getString("id").orEmpty()) }
    composable(DatabaseRoutes.CONNECT) { ConnectScreen(it.arguments?.getString("id").orEmpty()) }
    composable(DatabaseRoutes.BACKUPS) { BackupsScreen(it.arguments?.getString("id").orEmpty()) }
    composable(DatabaseRoutes.EXTENSIONS) { ExtensionsScreen(it.arguments?.getString("id").orEmpty()) }
    composable(DatabaseRoutes.LOGS) { DbLogsScreen(it.arguments?.getString("id").orEmpty()) }
    composable(DatabaseRoutes.ANALYTICS) { AnalyticsScreen(it.arguments?.getString("id").orEmpty()) }
    composable(DatabaseRoutes.SETTINGS) { DatabaseSettingsScreen(it.arguments?.getString("id").orEmpty()) }
    composable(DatabaseRoutes.IMPORT) { ImportScreen(it.arguments?.getString("engine") ?: "postgres") }
    storageGraph()
}

private val EngineOrder = listOf("postgres", "mysql", "valkey")
private val EngineNames = mapOf("postgres" to "Postgres", "mysql" to "MySQL", "valkey" to "KV")

@Composable
private fun DatabasesScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val dbs = snap.databases(team)
    Screen(
        title = "",
        titleContent = { TeamSwitcher() },
        actions = {
            IconButton(onClick = { nav.navigate(DatabaseRoutes.new("postgres")) }) {
                Icon(Ph.Plus, "New database")
            }
        },
    ) {
        if (dbs.isEmpty()) item {
            Section("Databases") {
                Empty("No databases yet", "Create one on a connected cluster.")
                ListRow(
                    title = "New database",
                    icon = Ph.Plus,
                    divider = false,
                    onClick = { nav.navigate(DatabaseRoutes.new("postgres")) },
                )
            }
        }
        EngineOrder.forEach { engine ->
            val list = dbs.filter { it.engine == engine }
            if (list.isNotEmpty()) item {
                Section(EngineNames[engine] ?: humanize(engine)) {
                    list.forEachIndexed { i, d -> DatabaseRow(snap, d, divider = i < list.lastIndex) }
                }
            }
        }
        item {
            Section("Storage") {
                ListRow(title = "Backups", icon = Ph.Archive, chevron = true, onClick = { nav.navigate(DatabaseRoutes.TEAM_BACKUPS) })
                ListRow(title = "Volumes", icon = Ph.HardDrives, chevron = true, onClick = { nav.navigate(DatabaseRoutes.VOLUMES) })
                ListRow(title = "Images", icon = Ph.Info, chevron = true, onClick = { nav.navigate(DatabaseRoutes.IMAGES) })
                ListRow(title = "Registry", icon = Ph.Link, chevron = true, divider = false, onClick = { nav.navigate(DatabaseRoutes.REGISTRY) })
            }
        }
    }
}

@Composable
private fun DatabaseRow(snap: dev.pyo.app.data.Snapshot, d: Db, divider: Boolean) {
    val nav = LocalNav.current
    val cluster = snap.cluster(d.clusterId)?.name
    ListRow(
        title = d.name,
        tags = listOfNotNull(
            d.version.takeIf { it.isNotBlank() },
            humanize(d.size).takeIf { it.isNotBlank() },
            if (d.instances > 1) plural(d.instances, "instance") else "Single server",
            cluster,
        ).map { it to Tone.Neutral }.ifEmpty { null },
        leading = { StatusDot(dbStatusColor(d)) },
        trailing = { if (d.state == "deleting") Tag("Deleting") },
        chevron = true,
        divider = divider,
        onClick = { nav.navigate(DatabaseRoutes.db(d.id)) },
    )
}

// ── New database ───────────────────────────────────────────────────────

@Composable
private fun NewDatabaseScreen(engineArg: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val actions = rememberActions()
    val all = snap.databases(team)
    val ready = snap.clusters.filter { it.teamId == team && it.status in setOf("connected", "degraded") }

    var engine by remember { mutableStateOf(if (engineArg in EngineOrder) engineArg else "postgres") }
    var name by remember { mutableStateOf(freeName(engine, all)) }
    var clusterId by remember { mutableStateOf(ready.firstOrNull()?.id.orEmpty()) }
    var size by remember { mutableStateOf(sizesFor(engine).first().first) }
    var instances by remember { mutableStateOf(1) }
    var pooler by remember { mutableStateOf(true) }
    var rest by remember { mutableStateOf(false) }
    var pickingEngine by remember { mutableStateOf(false) }
    var pickingCluster by remember { mutableStateOf(false) }
    var pickingSize by remember { mutableStateOf(false) }
    var pickingInstances by remember { mutableStateOf(false) }

    val nameError = when {
        !Regex("^[a-z0-9-]{1,40}$").matches(name) -> "Lowercase letters, digits and dashes, up to 40."
        all.any { it.name == name } -> "The team has a database with this name."
        else -> null
    }
    val valid = nameError == null && clusterId.isNotBlank() && !actions.busy.value

    Screen(title = "New database", onBack = { nav.popBackStack() }) {
        if (ready.isEmpty()) item {
            Notice("No connected cluster yet. Connect a cluster under Servers first.", PyoColors.Amber)
        }
        item {
            Section("Engine") {
                ListRow(
                    title = EngineNames[engine] ?: engine,
                    subtitle = when (engine) {
                        "postgres" -> "Relational SQL database."
                        "mysql" -> "Relational SQL database."
                        else -> "Redis-compatible key-value store."
                    },
                    divider = false,
                    chevron = true,
                    onClick = { pickingEngine = true },
                )
            }
        }
        item {
            Section("Database") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DbField("Name", name, { name = it.lowercase() }, placeholder = if (engine == "valkey") "kv" else "main")
                    if (nameError != null) Text(nameError, style = MaterialTheme.typography.bodySmall, color = PyoColors.Red)
                    Row(
                        Modifier.fillMaxWidth().clickable { if (ready.isNotEmpty()) pickingCluster = true }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Cluster", style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
                            Text(snap.cluster(clusterId)?.name ?: "None connected", style = MaterialTheme.typography.bodyLarge)
                        }
                        Text("Change", color = PyoColors.Blue, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        item {
            Section("Size") {
                ListRow(title = humanize(size), subtitle = sizeDetail(size), chevron = true, onClick = { pickingSize = true })
                ListRow(
                    title = instanceChoices(engine).firstOrNull { it.first == instances }?.second ?: plural(instances, "instance"),
                    subtitle = "Availability",
                    chevron = true,
                    divider = false,
                    onClick = { pickingInstances = true },
                )
            }
        }
        if (engine == "postgres" || engine == "valkey") item {
            Section("Options") {
                SwitchRow(
                    "Connection pooler",
                    "Many service connections share a few database connections.",
                    if (engine == "postgres") pooler else rest,
                    divider = false,
                ) { on -> if (engine == "postgres") pooler = on else rest = on }
            }
        }
        if (engine != "valkey") item {
            Section("Import") {
                ListRow(
                    title = "Import from another database",
                    subtitle = "Copy a Postgres or MySQL database into a new one.",
                    icon = Ph.Archive,
                    chevron = true,
                    divider = false,
                    onClick = { nav.navigate(DatabaseRoutes.importInto(engine)) },
                )
            }
        }
        item {
            PyoButton(
                onClick = {
                    actions.run(
                        "createDatabase",
                        buildJsonObject {
                            put("id", Session.newId("mdb"))
                            put("teamId", team)
                            put("clusterId", clusterId)
                            put("name", name)
                            put("engine", engine)
                            put("size", size)
                            put("instances", instances)
                            if (engine == "postgres") put("pooler", pooler)
                            if (engine == "valkey") put("rest", rest)
                        },
                        success = "Creating $name",
                        done = { res ->
                            val id = (res["id"] as? JsonPrimitive)?.content
                            if (id != null) nav.navigate(DatabaseRoutes.db(id)) else nav.popBackStack(DatabaseRoutes.TAB, false)
                        },
                    )
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (actions.busy.value) "Creating…" else "Create database") }
        }
    }

    if (pickingEngine) ChoiceDialog(
        title = "Engine",
        options = EngineOrder.map { it to (EngineNames[it] ?: it) },
        selected = engine,
        onPick = {
            pickingEngine = false
            if (it != engine) {
                val untouched = name == freeName(engine, all)
                engine = it
                size = sizesFor(it).first().first
                instances = 1
                if (untouched) name = freeName(it, all)
            }
        },
        onDismiss = { pickingEngine = false },
    )
    if (pickingCluster) ChoiceDialog(
        title = "Cluster",
        options = ready.map { it.id to it.name },
        selected = clusterId,
        onPick = { clusterId = it; pickingCluster = false },
        onDismiss = { pickingCluster = false },
    )
    if (pickingSize) ChoiceDialog(
        title = "Size",
        options = sizesFor(engine).map { it.first to "${it.second} · ${sizeDetail(it.first)}" },
        selected = size,
        onPick = { size = it; pickingSize = false },
        onDismiss = { pickingSize = false },
    )
    if (pickingInstances) ChoiceDialog(
        title = "Availability",
        options = instanceChoices(engine).map { it.first.toString() to it.second },
        selected = instances.toString(),
        onPick = { instances = it.toIntOrNull() ?: 1; pickingInstances = false },
        onDismiss = { pickingInstances = false },
    )
}

private fun sizeDetail(size: String): String = when (size) {
    "small" -> "0.25 vCPU · 512 MiB · 5 GiB"
    "medium" -> "0.5 vCPU · 1 GiB · 10 GiB"
    "large" -> "1 vCPU · 2 GiB · 20 GiB"
    "xlarge" -> "2 vCPU · 4 GiB · 50 GiB"
    else -> humanize(size)
}

private fun freeName(engine: String, all: List<Db>): String {
    val base = if (engine == "valkey") "kv" else "main"
    for (i in 1..100) {
        val name = if (i == 1) base else "$base$i"
        if (all.none { it.name == name }) return name
    }
    return base
}

// ── Database overview ──────────────────────────────────────────────────

@Composable
private fun DatabaseScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val uri = LocalUriHandler.current
    val d = snap.database(id)
    if (d == null) {
        Screen(title = "Database", onBack = { nav.popBackStack() }) { item { Empty("This database isn't there anymore") } }
        return
    }
    val team = teamId()
    val admin = canAdmin(snap.role(team, snap.user.email))
    val cluster = snap.cluster(d.clusterId)
    val backup = d.backup

    Screen(title = d.name, subtitle = "${EngineNames[d.engine] ?: d.engine} ${d.version}".trim(), onBack = { nav.popBackStack() }) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                StatusLabel(dbStatusColor(d), humanize(d.phase))
                Spacer(Modifier.width(10.dp))
                cluster?.name?.let { Tag(it) }
                if (d.pooler) { Spacer(Modifier.width(8.dp)); Tag("Pooler") }
                if (d.rest) { Spacer(Modifier.width(8.dp)); Tag("REST") }
            }
        }
        d.setup?.let { setup -> item { Notice("Setting up on this cluster: ${humanize(setup.state).lowercase()}. ${setup.message}", PyoColors.Amber) } }
        if (d.state == "deleting") item { Notice("This database is being deleted.", PyoColors.Amber) }
        d.importState?.let { imp ->
            if (imp.state != "succeeded") item {
                Notice(
                    if (imp.state == "failed") "Import failed: ${imp.message}" else "Import ${humanize(imp.state).lowercase()}: ${humanize(imp.phase).lowercase()}.",
                    if (imp.state == "failed") PyoColors.Red else PyoColors.Amber,
                )
            }
        }
        item {
            Section("Overview") {
                Field("Status", humanize(d.phase))
                Field("Size", "${humanize(d.size)} · ${d.cpu} · ${d.memory}")
                Field("Storage", "${d.storageGi} GB")
                Field("Instances", if (d.instances > 1) plural(d.instances, "instance") else "Single server")
                val rr = d.readReplicas
                if (rr != null) Field("Read replicas", "${rr.ready} of ${rr.instances} ready")
                Field("Cluster", cluster?.name ?: "Unknown")
                Field("Created", dateTime(d.createdAt), divider = false)
            }
        }
        if (d.members.isNotEmpty()) item {
            Section("Instances") {
                d.members.forEachIndexed { i, m ->
                    ListRow(
                        title = m.name,
                        tags = listOf(humanize(m.role), m.server).filter { it.isNotBlank() }.map { it to Tone.Neutral }.ifEmpty { null },
                        leading = { StatusDot(if (m.ready) "running" else "pending") },
                        divider = i < d.members.lastIndex,
                    )
                }
            }
        }
        item {
            Section("Manage") {
                ListRow(title = "Connect", icon = Ph.Link, chevron = true, onClick = { nav.navigate(DatabaseRoutes.connect(d.id)) })
                ListRow(title = "Backups", icon = Ph.Archive, chevron = true, onClick = { nav.navigate(DatabaseRoutes.backups(d.id)) })
                if (d.engine == "postgres" || d.engine == "valkey") ListRow(
                    title = "Extensions",
                    icon = Ph.PuzzlePiece,
                    chevron = true,
                    onClick = { nav.navigate(DatabaseRoutes.extensions(d.id)) },
                )
                ListRow(title = "Logs", icon = Ph.Terminal, chevron = true, onClick = { nav.navigate(DatabaseRoutes.logs(d.id)) })
                ListRow(title = "Analytics", icon = Ph.ChartLine, chevron = true, onClick = { nav.navigate(DatabaseRoutes.analytics(d.id)) })
                ListRow(title = "Settings", icon = Ph.Gear, chevron = true, divider = false, onClick = { nav.navigate(DatabaseRoutes.settings(d.id)) })
            }
        }
        if (backup != null && d.engine != "valkey") item {
            Section("Backups") {
                Field("Schedule", if (backup.bool("enabled") == true) "Daily at ${backup.long("hour") ?: 3}:00 UTC" else "Off")
                Field("Kept", "${backup.long("retentionDays") ?: 7} days")
                d.status.backup?.lastSuccessfulBackup?.let { Field("Last good backup", it, divider = false) }
            }
        }
        if (admin && d.engine != "valkey" && d.importState == null) item {
            Section {
                ListRow(
                    title = "Import into another database",
                    subtitle = "Copy this database into a new one.",
                    icon = Ph.Archive,
                    chevron = true,
                    divider = false,
                    onClick = { nav.navigate(DatabaseRoutes.importInto(d.engine)) },
                )
            }
        }
        if (d.restoredFrom != null) item {
            Section("Restored from") {
                ListRow(
                    title = d.restoredFrom.sourceName.ifBlank { snap.database(d.restoredFrom.sourceId)?.name ?: "A deleted database" },
                    subtitle = d.restoredFrom.targetTime?.let { "At $it" } ?: "At the latest point",
                    divider = false,
                )
            }
        }
        d.extensions?.let { exts ->
            if (exts.isNotEmpty()) item {
                Section("Extensions on") {
                    exts.forEachIndexed { i, e ->
                        ListRow(
                            title = e.name,
                            subtitle = if (e.message.isNotBlank()) e.message else humanize(e.state),
                            leading = { StatusDot(if (e.state == "enabled") "running" else "pending") },
                            divider = i < exts.lastIndex,
                            onClick = { uri.openUri("https://pyo.dev/docs/databases/extensions/") },
                        )
                    }
                }
            }
        }
    }
}

// ── Connect ────────────────────────────────────────────────────────────

@Composable
private fun ConnectScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val d = snap.database(id)
    if (d == null) {
        Screen(title = "Connect", onBack = { nav.popBackStack() }) { item { Empty("This database isn't there anymore") } }
        return
    }
    var secret by remember { mutableStateOf<JsonObject?>(null) }
    var connecting by remember { mutableStateOf(false) }
    var disconnecting by remember { mutableStateOf<String?>(null) }

    val host = d.status.endpoints?.primary ?: d.status.primary ?: ""
    val port = when (d.engine) {
        "postgres" -> "5432"
        "mysql" -> "3306"
        else -> "6379"
    }
    val password = (secret?.get("password") as? JsonPrimitive)?.content
    val token = (secret?.get("token") as? JsonPrimitive)?.content
    val readToken = (secret?.get("readonlyToken") as? JsonPrimitive)?.content
    fun shown(v: String): String = when {
        password == null -> v
        v.contains("••••••••") -> v.replace("••••••••", password)
        else -> v
    }

    Screen(title = "Connect ${d.name}", onBack = { nav.popBackStack() }) {
        item {
            Section("Connection details") {
                if (host.isBlank()) Empty("The cluster hasn't reported its address yet.")
                else {
                    Field("Host", host, mono = true)
                    Field("Port", port, mono = true)
                    Field("User", d.username.ifBlank { d.engine }, mono = true)
                    d.database?.let { Field("Database", it, mono = true) }
                    if (password != null) ValueRow("Password", password, divider = false)
                }
            }
        }
        if (password == null) item {
            PyoButton(
                onClick = {
                    actions.call {
                        secret = op("revealDatabasePassword", buildJsonObject { put("id", d.id) })
                    }
                },
                enabled = !actions.busy.value,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Reveal password") }
        }
        if (d.variables.isNotEmpty()) item {
            Section("Variables") {
                d.variables.forEachIndexed { i, v ->
                    val value = when (v.key) {
                        "KV_REST_API_TOKEN" -> token ?: v.value
                        "KV_REST_API_READ_ONLY_TOKEN" -> readToken ?: v.value
                        else -> shown(v.value)
                    }
                    ValueRow(v.key, value, divider = i < d.variables.lastIndex)
                }
            }
        }
        item {
            Section("Connected services") {
                if (d.connections.isEmpty()) Text(
                    "No service uses this database yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PyoColors.Muted,
                    modifier = Modifier.padding(16.dp),
                )
                d.connections.forEach { c ->
                    val service = snap.service(c.serviceId)
                    ListRow(
                        title = service?.name ?: "Deleted service",
                        subtitle = c.variables.joinToString(", "),
                        onClick = if (service != null) ({ nav.navigate(dev.pyo.app.ui.Routes.service(service.id)) }) else null,
                        trailing = {
                            TextButton(onClick = { disconnecting = c.serviceId }) { Text("Disconnect", color = PyoColors.Red) }
                        },
                        divider = true,
                    )
                }
                ListRow(
                    title = "Connect a service",
                    icon = Ph.Plus,
                    chevron = true,
                    divider = false,
                    onClick = { connecting = true },
                )
            }
        }
        if (d.engine == "postgres" || d.engine == "mysql") item {
            Text(
                "Only services on the same cluster can reach this database. They get the connection values on their next deploy.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (connecting) ConnectDialog(
        services = snap.services.filter {
            it.clusterId == d.clusterId && d.connections.none { c -> c.serviceId == it.id } &&
                snap.project(it.projectId)?.teamId == d.teamId
        },
        projects = snap.projects.associate { it.id to it.name },
        prefixHint = when (d.engine) {
            "postgres" -> "POSTGRES"
            "mysql" -> "MYSQL"
            else -> "KV"
        },
        onDismiss = { connecting = false },
    ) { serviceId, prefix ->
        connecting = false
        actions.run("connectDatabase", buildJsonObject {
            put("id", d.id)
            put("serviceId", serviceId)
            if (prefix.isNotBlank()) put("prefix", prefix.uppercase())
        }, success = "Connected. Redeploy the service to apply.")
    }
    if (disconnecting != null) ConfirmDialog(
        title = "Disconnect ${snap.service(disconnecting)?.name ?: "the service"}?",
        body = "Its connection variables are removed. Redeploy the service to apply.",
        confirm = "Disconnect",
        danger = true,
        onConfirm = {
            val serviceId = disconnecting.orEmpty()
            disconnecting = null
            actions.run("disconnectDatabase", buildJsonObject {
                put("id", d.id)
                put("serviceId", serviceId)
            }, success = "Disconnected")
        },
        onDismiss = { disconnecting = null },
    )
}

@Composable
private fun ConnectDialog(
    services: List<Service>,
    projects: Map<String, String>,
    prefixHint: String,
    onDismiss: () -> Unit,
    onConnect: (serviceId: String, prefix: String) -> Unit,
) {
    var serviceId by remember { mutableStateOf(services.firstOrNull()?.id.orEmpty()) }
    var prefix by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    PyoDialog(
        onDismiss = onDismiss,
        title = { Text("Connect a service") },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (services.isEmpty()) Text("No other service of the team runs on this database's cluster.")
                else {
                    Row(
                        Modifier.fillMaxWidth().clickable { picking = true }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Service", style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
                            val s = services.firstOrNull { it.id == serviceId }
                            Text(listOfNotNull(s?.projectId?.let { projects[it] }, s?.name).joinToString(" / "))
                        }
                        Text("Change", color = PyoColors.Blue, style = MaterialTheme.typography.labelMedium)
                    }
                    DbField("Prefix", prefix, { prefix = it.uppercase() }, placeholder = prefixHint)
                }
            }
        },
        confirmButton = {
            PyoButton(small = true, onClick = { onConnect(serviceId, prefix) }, enabled = serviceId.isNotBlank()) { Text("Connect") }
        },
        dismissButton = { PyoGhostButton(small = true, onClick = onDismiss) { Text("Cancel") } },
    )
    if (picking) ChoiceDialog(
        title = "Service",
        options = services.map { it.id to listOfNotNull(projects[it.projectId], it.name).joinToString(" / ") },
        selected = serviceId,
        onPick = { serviceId = it; picking = false },
        onDismiss = { picking = false },
    )
}

// ── Backups ────────────────────────────────────────────────────────────

@Composable
private fun BackupsScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val d = snap.database(id)
    if (d == null) {
        Screen(title = "Backups", onBack = { nav.popBackStack() }) { item { Empty("This database isn't there anymore") } }
        return
    }
    val backup = d.backup
    var enabled by remember(backup) { mutableStateOf(backup?.bool("enabled") ?: false) }
    var retention by remember(backup) { mutableStateOf((backup?.long("retentionDays") ?: 7).toString()) }
    var hour by remember(backup) { mutableStateOf((backup?.long("hour") ?: 3).toString()) }
    var schedule by remember(backup) { mutableStateOf(backup?.str("schedule") ?: "daily") }
    var keep by remember(backup) { mutableStateOf((backup?.long("keep") ?: 14).toString()) }
    var pickingSchedule by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }

    val isKv = d.engine == "valkey"
    val backupId = backup?.str("backupDatabaseId")

    Screen(title = "Backups of ${d.name}", onBack = { nav.popBackStack() }) {
        item {
            Section("Schedule") {
                SwitchRow("Back up on a schedule", if (isKv) "Snapshots of this KV database." else "Point-in-time backups of this database.", enabled) { enabled = it }
                if (isKv) {
                    ListRow(title = humanize(schedule), subtitle = "Schedule", chevron = true, onClick = { pickingSchedule = true })
                    NumberRow("Snapshots kept", keep) { keep = it }
                } else {
                    NumberRow("Days kept", retention) { retention = it }
                    NumberRow("Hour (UTC)", hour) { hour = it }
                }
            }
        }
        item {
            PyoButton(
                onClick = {
                    actions.run(
                        if (isKv && backupId != null) "updateDatabaseBackup" else "setDatabaseBackups",
                        buildJsonObject {
                            if (isKv && backupId != null) {
                                put("id", backupId)
                                put("enabled", enabled)
                                put("schedule", schedule)
                                put("hour", hour.toIntOrNull() ?: 2)
                                put("keep", keep.toIntOrNull() ?: 14)
                            } else {
                                put("id", d.id)
                                put("enabled", enabled)
                                if (isKv) {
                                    put("schedule", schedule)
                                    put("hour", hour.toIntOrNull() ?: 2)
                                    put("keep", keep.toIntOrNull() ?: 14)
                                } else {
                                    put("retentionDays", retention.toIntOrNull() ?: 7)
                                    put("hour", hour.toIntOrNull() ?: 3)
                                }
                            }
                        },
                        success = "Backup settings saved",
                    )
                },
                enabled = !actions.busy.value,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }
        if (!isKv) item {
            Section("Last backup") {
                val b = d.status.backup
                Field("Last good", b?.lastSuccessfulBackup ?: "None yet")
                Field("Last failed", b?.lastFailedBackup ?: "None")
                Field("Recoverable from", b?.firstRecoverabilityPoint ?: "Not yet")
                if (!b?.message.isNullOrBlank()) Field("Message", b.message!!, divider = false)
            }
        }
        if (isKv && backupId != null) item {
            Section("KV snapshots") {
                Field("Kept", "$keep snapshots", divider = false)
            }
        }
        item {
            Section("Actions") {
                SecondaryButton(
                    onClick = {
                        if (isKv && backupId != null) actions.run("runDatabaseBackup", buildJsonObject { put("id", backupId) }, success = "Backup started")
                        else actions.run("runDatabaseBackup", buildJsonObject { put("id", d.id) }, success = "Backup started")
                    },
                    enabled = !actions.busy.value,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                ) { Text("Back up now") }
                if (!isKv) ListRow(
                    title = "Restore to a new database",
                    subtitle = "Makes a new database from these backups.",
                    icon = Ph.Archive,
                    chevron = true,
                    divider = false,
                    onClick = { restoring = true },
                )
            }
        }
        if (isKv && backupId != null) item {
            Section {
                ListRow(
                    title = "Turn off backups",
                    subtitle = "Removes this database's schedule and its snapshots.",
                    icon = Ph.Archive,
                    divider = false,
                    onClick = {
                        actions.run("deleteDatabaseBackup", buildJsonObject { put("id", backupId) }, success = "Backups turned off")
                    },
                )
            }
        }
    }

    if (pickingSchedule) ChoiceDialog(
        title = "Schedule",
        options = listOf("daily" to "Daily", "weekly" to "Weekly"),
        selected = schedule,
        onPick = { schedule = it; pickingSchedule = false },
        onDismiss = { pickingSchedule = false },
    )
    if (restoring) RestoreDialog(
        source = d,
        onDismiss = { restoring = false },
        onRestore = { name, targetTime ->
            restoring = false
            actions.run("restoreDatabase", buildJsonObject {
                put("id", Session.newId("mdb"))
                put("sourceId", d.id)
                put("name", name)
                if (targetTime.isNotBlank()) put("targetTime", targetTime)
            }, success = "Restoring into $name", done = {
                nav.popBackStack(DatabaseRoutes.TAB, false)
            })
        },
    )
}

@Composable
private fun RestoreDialog(
    source: Db,
    onDismiss: () -> Unit,
    onRestore: (name: String, targetTime: String) -> Unit,
) {
    var name by remember { mutableStateOf("${source.name}-restored") }
    var at by remember { mutableStateOf("") }
    PyoDialog(
        onDismiss = onDismiss,
        title = { Text("Restore ${source.name}") },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Makes a new database with the same size and availability.")
                DbField("New name", name, { name = it.lowercase() })
                DbField("Point in time (optional)", at, { at = it }, placeholder = "2026-12-05T03:00:00Z")
                Text(
                    "Leave it empty for the latest backup. Postgres can go back to any time the backups cover. MySQL goes to its last good backup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PyoColors.Muted,
                )
            }
        },
        confirmButton = {
            PyoButton(small = true, onClick = { onRestore(name, at) }, enabled = Regex("^[a-z0-9-]{1,40}$").matches(name)) { Text("Restore") }
        },
        dismissButton = { PyoGhostButton(small = true, onClick = onDismiss) { Text("Cancel") } },
    )
}

// ── Extensions ─────────────────────────────────────────────────────────

@Composable
private fun ExtensionsScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val session = LocalSession.current
    val d = snap.database(id)
    if (d == null) {
        Screen(title = "Extensions", onBack = { nav.popBackStack() }) { item { Empty("This database isn't there anymore") } }
        return
    }
    val loaded = rememberRemote(d.id) {
        PyoJson.decodeFromJsonElement(Extensions.serializer(), session.api.get("/database-extensions"))
    }
    val on = d.extensions.orEmpty().filter { it.enabled }.map { it.name }.toMutableSet()
    var working by remember(d.extensions) { mutableStateOf(on.toSet()) }

    Screen(title = "Extensions of ${d.name}", onBack = { nav.popBackStack() }) {
        if (loaded.loading && loaded.value == null) item { Loading() }
        loaded.error?.let { item { Notice(it) } }
        val available = loaded.value?.extensions.orEmpty().filter {
            it.engine == d.engine && it.section == "pyo" && (!it.hidden || working.contains(it.name))
        }
        if (available.isEmpty() && !loaded.loading) item { Empty("No extensions to choose") }
        if (available.isNotEmpty()) item {
            Section("Extensions") {
                available.forEachIndexed { i, e ->
                    val enabled = working.contains(e.name)
                    SwitchRow(e.name, e.description, enabled, divider = i < available.lastIndex) {
                        working = if (it) working + e.name else working - e.name
                    }
                }
            }
        }
        if (available.isNotEmpty()) item {
            PyoButton(
                onClick = {
                    actions.run("setDatabaseExtensions", buildJsonObject {
                        put("id", d.id)
                        put("extensions", kotlinx.serialization.json.JsonArray(working.sorted().map { kotlinx.serialization.json.JsonPrimitive(it) }))
                    }, success = "Extensions saved")
                },
                enabled = !actions.busy.value,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save extensions") }
        }
        item {
            Text(
                "Turning an extension on or off restarts the database. Extensions marked additional are added by the database's owner with CREATE EXTENSION.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

// ── Logs ───────────────────────────────────────────────────────────────

@Composable
private fun DbLogsScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val session = LocalSession.current
    val d = snap.database(id)
    if (d == null) {
        Screen(title = "Logs", onBack = { nav.popBackStack() }) { item { Empty("This database isn't there anymore") } }
        return
    }
    val loaded = rememberLive(3_000, d.id) {
        PyoJson.decodeFromJsonElement(DbLogs.serializer(), session.api.get("/databases/${d.id}/logs", mapOf("range" to "live")))
    }
    Screen(title = "Logs of ${d.name}", onBack = { nav.popBackStack() }) {
        if (loaded.loading && loaded.value == null) item { Loading() }
        loaded.error?.let { item { Notice(it) } }
        val logs = loaded.value?.logs.orEmpty()
        if (logs.isEmpty() && !loaded.loading) item { Empty("No log lines yet", "They appear as the database runs.") }
        if (logs.isNotEmpty()) item {
            Section("Recent output") {
                val text = logs.takeLast(300).joinToString("\n") { l ->
                    "${time(l.at)} ${l.level.take(4).uppercase()} ${l.role.takeIf { r -> r.isNotBlank() } ?: l.source}: ${l.message}"
                }
                dev.pyo.app.ui.components.Code(text)
            }
        }
        val events = loaded.value?.events.orEmpty()
        if (events.isNotEmpty()) item {
            Section("Events") {
                events.take(20).forEachIndexed { i, e ->
                    ListRow(
                        title = e.str("message")?.takeIf { it.isNotBlank() } ?: e.str("reason") ?: humanize(e.str("type") ?: "event"),
                        subtitle = e.long("at")?.let { ago(it) },
                        divider = i < events.take(20).lastIndex,
                    )
                }
            }
        }
    }
}

// ── Analytics ──────────────────────────────────────────────────────────

@Composable
private fun AnalyticsScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val session = LocalSession.current
    val d = snap.database(id)
    if (d == null) {
        Screen(title = "Analytics", onBack = { nav.popBackStack() }) { item { Empty("This database isn't there anymore") } }
        return
    }
    var range by remember { mutableStateOf("24h") }
    val loaded = rememberLive(30_000, "${d.id}|$range") {
        PyoJson.decodeFromJsonElement(DbAnalytics.serializer(), session.api.get("/databases/${d.id}/analytics", mapOf("range" to range)))
    }
    Screen(title = "Analytics", subtitle = d.name, onBack = { nav.popBackStack() }) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("1h" to "1 hour", "24h" to "24 hours", "7d" to "7 days", "30d" to "30 days").forEach { (v, label) ->
                    val on = v == range
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (on) PyoColors.Info else PyoColors.Muted,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) PyoColors.Blue.copy(alpha = 0.15f) else PyoColors.Card)
                            .clickable { range = v }.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                }
            }
        }
        val a = loaded.value
        if (loaded.loading && a == null) item { Loading() }
        loaded.error?.let { item { Notice(it) } }
        if (a != null && a.times.isEmpty()) item {
            Empty("No figures yet", "They appear a minute or two after the database starts, once its cluster reports them.")
        }
        if (a != null && a.times.isNotEmpty()) {
            val c = a.connections
            val perSecond = when (d.engine) { "postgres" -> a.transactions; "mysql" -> a.queries; else -> a.commands }
            val perLabel = when (d.engine) { "postgres" -> "Transactions/s"; "mysql" -> "Queries/s"; else -> "Commands/s" }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat(Ph.PlugsConnected, num(c?.primary.latest()), "Connections", Modifier.weight(1f),
                            unit = c?.limit?.let { "of ${it.toLong()}" }) { SeriesLine(c?.primary, PyoColors.Green) }
                        Stat(Ph.Lightning, num(perSecond.latest(), 1), perLabel, Modifier.weight(1f)) { SeriesLine(perSecond, PyoColors.Blue) }
                    }
                    val ratio = if (d.engine == "valkey") a.keyHitRatio else a.cacheHitRatio
                    val size = a.storage?.sizeBytes ?: a.storage?.memoryUsedBytes
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat(Ph.Gauge, ratio.latest()?.let { "%.1f".format(it * 100) } ?: "—", if (d.engine == "valkey") "Key hits" else "Cache hits",
                            Modifier.weight(1f), unit = if (ratio.latest() != null) "%" else null) { SeriesLine(ratio, PyoColors.Amber) }
                        Stat(Ph.HardDrive, size.latest()?.let { bytes(it.toLong()) } ?: "—", if (d.engine == "valkey") "Memory" else "Size",
                            Modifier.weight(1f)) { SeriesLine(size, Color(0xFF8D62F2)) }
                    }
                }
            }
            item {
                Section("Connections now") {
                    Field("Primary", num(c?.primary.latest()))
                    if (c?.replicas.latest() != null) Field("Replicas", num(c?.replicas.latest()))
                    Field("Limit", c?.limit?.let { num(it) } ?: "—", divider = c?.poolerActive.latest() != null)
                    c?.poolerActive.latest()?.let { Field("Pooler active", num(it)) }
                    c?.poolerWaiting.latest()?.let { Field("Pooler waiting", num(it), divider = false) }
                }
            }
            val st = a.storage
            if (st != null && (st.keys.latest() != null || st.maxmemoryBytes != null)) item {
                Section("Storage") {
                    st.keys.latest()?.let { Field("Keys", num(it)) }
                    st.memoryUsedBytes.latest()?.let { Field("Memory used", bytes(it.toLong())) }
                    Field("Memory limit", st.maxmemoryBytes?.let { bytes(it.toLong()) } ?: "None", divider = false)
                }
            }
            if (a.members.isNotEmpty()) item {
                Section("Members") {
                    a.members.forEachIndexed { i, m ->
                        ListRow(
                            title = m.name,
                            tags = listOfNotNull(
                                humanize(m.role.ifBlank { m.component }),
                                m.server.takeIf { it.isNotBlank() },
                                m.cpu.latest()?.let { "CPU %.2f".format(it) },
                                m.memoryMi.latest()?.let { mib(it) },
                                m.lagSeconds.latest()?.let { "lag %.1fs".format(it) },
                            ).filter { it.isNotBlank() }.map { it to Tone.Neutral }.ifEmpty { null },
                            leading = { StatusDot(if (m.cpu.latest() != null) "running" else "unknown") },
                            divider = i < a.members.lastIndex,
                        )
                    }
                }
            }
            item { Footnote("Sampled about every 30 seconds. Numbers are the newest sample, lines the whole range.") }
        }
    }
}

/** A whole number for counts, or one decimal for rates; "—" when nothing was measured. */
private fun num(v: Double?, decimals: Int = 0): String = when {
    v == null -> "—"
    decimals == 0 -> "%,d".format(v.toLong())
    else -> "%.${decimals}f".format(v)
}

@Composable
private fun SeriesLine(values: Series?, color: Color) {
    if (values != null && values.count { it != null } > 1) Sparkline(values, color = color)
}

// ── Settings ───────────────────────────────────────────────────────────

@Composable
private fun DatabaseSettingsScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val d = snap.database(id)
    if (d == null) {
        Screen(title = "Settings", onBack = { nav.popBackStack() }) { item { Empty("This database isn't there anymore") } }
        return
    }
    var size by remember(d.size) { mutableStateOf(d.size) }
    var instances by remember(d.instances) { mutableStateOf(d.instances) }
    var storage by remember(d.storageGi) { mutableStateOf(d.storageGi.toString()) }
    var pooler by remember(d.pooler) { mutableStateOf(d.pooler) }
    var rest by remember(d.rest) { mutableStateOf(d.rest) }
    var protection by remember(d.deletionProtection) { mutableStateOf(d.deletionProtection) }
    var readReplicas by remember(d.readReplicas) { mutableStateOf((d.readReplicas?.instances ?: 0).toString()) }
    var pickingSize by remember { mutableStateOf(false) }
    var pickingInstances by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Screen(title = "Settings of ${d.name}", onBack = { nav.popBackStack() }) {
        item {
            Section("Size") {
                ListRow(title = humanize(size), subtitle = "Size", chevron = true, onClick = { pickingSize = true })
                ListRow(
                    title = instanceChoices(d.engine).firstOrNull { it.first == instances }?.second ?: plural(instances, "instance"),
                    subtitle = "Availability",
                    chevron = true,
                    divider = false,
                    onClick = { pickingInstances = true },
                )
            }
        }
        item {
            Section("Resources") {
                NumberRow("Storage (GB)", storage) { storage = it }
                if (d.engine != "mysql") NumberRow("Read replicas", readReplicas) { readReplicas = it }
                if (d.engine == "postgres") SwitchRow("Connection pooler", "Share a few database connections.", pooler) { pooler = it }
                if (d.engine == "valkey") SwitchRow("REST API", "For serverless and edge code.", rest) { rest = it }
                SwitchRow(
                    "Deletion protection",
                    "Refuses to delete this database until it's turned off.",
                    protection,
                    divider = false,
                ) { protection = it }
            }
        }
        item {
            PyoButton(
                onClick = {
                    actions.run("updateDatabase", buildJsonObject {
                        put("id", d.id)
                        put("size", size)
                        put("instances", instances)
                        storage.toIntOrNull()?.let { put("storageGi", it) }
                        put("deletionProtection", protection)
                        if (d.engine == "postgres") put("pooler", pooler)
                        if (d.engine == "valkey") put("rest", rest)
                        if (d.engine != "mysql") readReplicas.toIntOrNull()?.let { put("readReplicas", it) }
                    }, success = "Settings saved")
                },
                enabled = !actions.busy.value,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }
        item {
            Section("Danger") {
                ListRow(
                    title = "Delete database",
                    subtitle = if (protection) "Turn off deletion protection first." else "Its data is deleted and can't be brought back.",
                    icon = Ph.Gear,
                    divider = false,
                    onClick = if (protection) null else ({ deleting = true }),
                )
            }
        }
    }

    if (pickingSize) ChoiceDialog(
        title = "Size",
        options = sizesFor(d.engine).map { it.first to "${it.second} · ${sizeDetail(it.first)}" },
        selected = size,
        onPick = { size = it; pickingSize = false },
        onDismiss = { pickingSize = false },
    )
    if (pickingInstances) ChoiceDialog(
        title = "Availability",
        options = instanceChoices(d.engine).map { it.first.toString() to it.second },
        selected = instances.toString(),
        onPick = { instances = it.toIntOrNull() ?: 1; pickingInstances = false },
        onDismiss = { pickingInstances = false },
    )
    if (deleting) ConfirmDialog(
        title = "Delete database ${d.name}?",
        body = "Its data and backups are deleted. This can't be undone.",
        confirm = "Delete",
        danger = true,
        onConfirm = {
            deleting = false
            actions.run("deleteDatabase", buildJsonObject { put("id", d.id) }, success = "${d.name} deleted", done = {
                nav.popBackStack(DatabaseRoutes.TAB, false)
            })
        },
        onDismiss = { deleting = false },
    )
}

// ── Import ─────────────────────────────────────────────────────────────

@Composable
private fun ImportScreen(engineArg: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val actions = rememberActions()
    val engine = if (engineArg == "mysql") "mysql" else "postgres"
    val ready = snap.clusters.filter { it.teamId == team && it.status in setOf("connected", "degraded") }
    val all = snap.databases(team)

    var name by remember { mutableStateOf(freeName(engine, all)) }
    var clusterId by remember { mutableStateOf(ready.firstOrNull()?.id.orEmpty()) }
    var size by remember { mutableStateOf(sizesFor(engine).first().first) }
    var url by remember { mutableStateOf("") }
    var pickingCluster by remember { mutableStateOf(false) }
    var pickingSize by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf<String?>(null) }
    val newId = remember { Session.newId("mdb") }

    fun body() = buildJsonObject {
        put("teamId", team)
        put("engine", engine)
        put("url", url)
        put("newDatabase", buildJsonObject {
            put("id", newId)
            put("clusterId", clusterId)
            put("name", name)
            put("size", size)
            put("instances", 1)
            if (engine == "postgres") put("pooler", true)
        })
    }

    Screen(title = "Import into ${EngineNames[engine]}", onBack = { nav.popBackStack() }) {
        if (ready.isEmpty()) item { Notice("No connected cluster yet. Connect one under Servers first.", PyoColors.Amber) }
        item {
            Section("Source") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DbField("Database URL", url, { url = it; check = null }, placeholder = if (engine == "postgres") "postgres://user:password@db.example.com:5432/shop" else "mysql://user:password@db.example.com:3306/shop")
                    Text(
                        "The URL must be reachable from the cluster. Include sslmode=require or verify-full for TLS.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PyoColors.Muted,
                    )
                }
            }
        }
        item {
            Section("New database") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DbField("Name", name, { name = it.lowercase(); check = null }, placeholder = "main")
                    Row(
                        Modifier.fillMaxWidth().clickable { if (ready.isNotEmpty()) pickingCluster = true }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Cluster", style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
                            Text(snap.cluster(clusterId)?.name ?: "None connected", style = MaterialTheme.typography.bodyLarge)
                        }
                        Text("Change", color = PyoColors.Blue, style = MaterialTheme.typography.labelMedium)
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { pickingSize = true }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Size", style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
                            Text("${humanize(size)} · ${sizeDetail(size)}", style = MaterialTheme.typography.bodyLarge)
                        }
                        Text("Change", color = PyoColors.Blue, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton(
                    onClick = {
                        actions.call {
                            check = describeCheck(api.post("/database-imports/check", body()))
                        }
                    },
                    enabled = url.isNotBlank() && clusterId.isNotBlank() && !actions.busy.value,
                    modifier = Modifier.weight(1f),
                ) { Text("Check") }
                PyoButton(
                    onClick = {
                        actions.call {
                            val res = api.post("/database-imports", body()) as? JsonObject
                            val id = (res?.get("databaseId") as? JsonPrimitive)?.content
                            if (id != null) nav.navigate(DatabaseRoutes.db(id)) else nav.popBackStack(DatabaseRoutes.TAB, false)
                        }
                    },
                    enabled = check != null && !actions.busy.value,
                    modifier = Modifier.weight(1f),
                ) { Text("Import") }
            }
        }
        check?.let { item { Notice(it, PyoColors.Green) } }
        item {
            Text(
                "Writes made to the source while it imports aren't copied. A dump file upload is available in the dashboard.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (pickingCluster) ChoiceDialog(
        title = "Cluster",
        options = ready.map { it.id to it.name },
        selected = clusterId,
        onPick = { clusterId = it; pickingCluster = false; check = null },
        onDismiss = { pickingCluster = false },
    )
    if (pickingSize) ChoiceDialog(
        title = "Size",
        options = sizesFor(engine).map { it.first to "${it.second} · ${sizeDetail(it.first)}" },
        selected = size,
        onPick = { size = it; pickingSize = false; check = null },
        onDismiss = { pickingSize = false },
    )
}

private fun describeCheck(el: kotlinx.serialization.json.JsonElement): String {
    val obj = el as? JsonObject ?: return "The source can be imported."
    val source = obj["source"] as? JsonObject
    val version = source?.str("version")
    val size = source?.long("sizeBytes")
    val exts = (obj["extensions"] as? JsonObject)
    val turnedOn = (exts?.get("turnedOn") as? kotlinx.serialization.json.JsonArray)?.size ?: 0
    return buildString {
        append("Ready to import")
        if (version != null) append(" · source $version")
        if (size != null) append(" · ${bytes(size)}")
        if (turnedOn > 0) append(" · turns on $turnedOn ${if (turnedOn == 1) "extension" else "extensions"}")
    }
}

// ── Small rows ─────────────────────────────────────────────────────────

@Composable
fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, divider: Boolean = false, onChange: (Boolean) -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
            }
            Spacer(Modifier.width(12.dp))
            PyoSwitch(checked, onChange)
        }
        if (divider) HorizontalDivider(color = PyoColors.Border, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
fun NumberRow(label: String, value: String, onChange: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        DbField(label, value, { if (it.all(Char::isDigit) || it.isBlank()) onChange(it) }, numeric = true)
    }
}
