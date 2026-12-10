package dev.pyo.app.ui.infra

import dev.pyo.app.ui.icons.Ph
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.data.Cluster
import dev.pyo.app.data.Server
import dev.pyo.app.ui.Routes
import dev.pyo.app.ui.components.PyoButton
import dev.pyo.app.ui.components.ConfirmDialog
import dev.pyo.app.ui.components.Code
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.Field
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.Tone
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.Notice
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.StatusLabel
import dev.pyo.app.ui.components.Tag
import dev.pyo.app.ui.components.TeamSwitcher
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.plural
import dev.pyo.app.ui.components.rememberActions
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.str
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.databases.canAdmin
import dev.pyo.app.ui.databases.role
import dev.pyo.app.ui.databases.DbField
import dev.pyo.app.ui.databases.SwitchRow
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// The Servers tab: clusters, the servers in them and joining a new one.
// Mirrors pyo 0.53.0's infrastructure pages. Clusters and servers are
// changed through /ops; everything is read from the snapshot.

object InfraRoutes {
    const val CLUSTER = "cluster/{id}"
    fun cluster(id: String) = "cluster/${dev.pyo.app.ui.enc(id)}"

    const val SERVER = "server/{id}"
    fun server(id: String) = "server/${dev.pyo.app.ui.enc(id)}"

    const val JOIN = "cluster/{id}/join"
    fun join(id: String) = "cluster/${dev.pyo.app.ui.enc(id)}/join"
}

fun NavGraphBuilder.infraGraph() {
    composable(Routes.INFRA) { InfraScreen() }
    composable(InfraRoutes.CLUSTER) { ClusterScreen(it.arguments?.getString("id").orEmpty()) }
    composable(InfraRoutes.SERVER) { ServerScreen(it.arguments?.getString("id").orEmpty()) }
    composable(InfraRoutes.JOIN) { JoinScreen(it.arguments?.getString("id").orEmpty()) }
}

private fun clusterStatus(c: Cluster): String = c.status.ifBlank { "unknown" }

/**
 * A cluster's version is its k3s version, not Pyo's. Shown as the dashboard
 * shows it, without the build suffix: "v1.36.5+k3s1" → "v1.36.5".
 */
internal fun k3sVersion(version: String): String = version.replace(Regex("""\+k3s\d+$"""), "")

@Composable
private fun InfraScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val clusters = snap.clusters.filter { it.teamId == team }.sortedBy { it.name.lowercase() }
    Screen(title = "", onBack = { nav.popBackStack() }, titleContent = { TeamSwitcher() }) {
        if (clusters.isEmpty()) item {
            Section("Clusters") {
                Empty("No clusters yet", "A cluster is a set of servers that run your services. Add one on the dashboard first.")
            }
        }
        clusters.forEach { c ->
            item {
                Section(c.name.ifBlank { "Cluster" }) {
                    val servers = snap.servers.filter { it.clusterId == c.id }
                    ListRow(
                        title = humanize(clusterStatus(c)),
                        tags = listOfNotNull(
                            plural(servers.size, "server"),
                            c.location.takeIf { it.isNotBlank() },
                            c.version.takeIf { it.isNotBlank() }?.let { "k3s ${k3sVersion(it)}" },
                        ).map { it to Tone.Neutral }.ifEmpty { null },
                        leading = { StatusDot(clusterStatus(c)) },
                        chevron = true,
                        divider = false,
                        onClick = { nav.navigate(InfraRoutes.cluster(c.id)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ClusterScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val c = snap.cluster(id)
    if (c == null) {
        Screen(title = "Cluster", onBack = { nav.popBackStack() }) { item { Empty("This cluster isn't there anymore") } }
        return
    }
    val admin = canAdmin(snap.role(c.teamId, snap.user.email))
    val servers = snap.servers.filter { it.clusterId == c.id }.sortedBy { it.name.lowercase() }
    var removing by remember { mutableStateOf(false) }

    Screen(title = c.name, subtitle = humanize(clusterStatus(c)), onBack = { nav.popBackStack() }) {
        item {
            Section("Cluster") {
                Field("Status", humanize(clusterStatus(c)))
                Field("Location", c.location.ifBlank { "Not set" })
                if (c.version.isNotBlank()) Field("k3s", k3sVersion(c.version))
                Field("Servers", plural(servers.size, "server"), divider = c.description.isNotBlank())
                if (c.description.isNotBlank()) Field("About", c.description, divider = false)
            }
        }
        item {
            Section("Servers", action = if (admin) "Add" else null, onAction = { nav.navigate(InfraRoutes.join(c.id)) }) {
                if (servers.isEmpty()) Empty("No servers yet", "Add one with the join command.")
                servers.forEachIndexed { i, s ->
                    ListRow(
                        title = s.name.ifBlank { "Unnamed server" },
                        tags = buildList {
                            s.roles.forEach { add(humanize(it) to Tone.Neutral) }
                            s.location?.takeIf { it.isNotBlank() }?.let { add(it to Tone.Neutral) }
                            s.arch.takeIf { it.isNotBlank() }?.let { add(it to Tone.Neutral) }
                        }.ifEmpty { null },
                        leading = { StatusDot(serverState(s)) },
                        trailing = {
                            if (s.maintenance) Tag("Maintenance")
                            else if (!s.schedulable) Tag("Paused")
                        },
                        chevron = true,
                        divider = i < servers.lastIndex,
                        onClick = { nav.navigate(InfraRoutes.server(s.id)) },
                    )
                }
            }
        }
        if (admin) item {
            Section("Danger") {
                ListRow(
                    title = "Remove cluster",
                    subtitle = "Pyo forgets the cluster. Its servers keep running.",
                    icon = Ph.Trash,
                    divider = false,
                    onClick = { removing = true },
                )
            }
        }
    }

    if (removing) ConfirmDialog(
        title = "Remove ${c.name}?",
        body = "Pyo forgets this cluster. Its servers keep running, but its services stop being managed here.",
        confirm = "Remove",
        danger = true,
        onConfirm = {
            removing = false
            actions.run("removeCluster", buildJsonObject { put("id", c.id) }, success = "Cluster removed", done = { nav.popBackStack() })
        },
        onDismiss = { removing = false },
    )
}

private fun serverState(s: Server): String = when {
    s.removal?.state == "failed" -> "failed"
    s.removal != null || s.maintenance -> "pending"
    s.status.isBlank() -> "unknown"
    else -> s.status
}

@Composable
private fun ServerScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val s = snap.servers.firstOrNull { it.id == id }
    if (s == null) {
        Screen(title = "Server", onBack = { nav.popBackStack() }) { item { Empty("This server isn't there anymore") } }
        return
    }
    val c = snap.cluster(s.clusterId)
    val admin = canAdmin(snap.role(c?.teamId ?: teamId(), snap.user.email))
    var tags by remember(s.id) { mutableStateOf(s.tags.joinToString(", ")) }
    var location by remember(s.id) { mutableStateOf(s.location.orEmpty()) }
    var removing by remember { mutableStateOf(false) }

    Screen(title = s.name.ifBlank { "Server" }, subtitle = c?.name, onBack = { nav.popBackStack() }) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                StatusLabel(serverState(s), humanize(serverState(s)))
                if (s.arch.isNotBlank()) {
                    Spacer(Modifier.width(10.dp))
                    Tag(s.arch)
                }
            }
        }
        s.removal?.let { r -> item {
            Notice(
                if (r.state == "failed") "Removing this server failed. ${r.message.orEmpty()}".trim()
                else "This server is being removed (${humanize(r.state).lowercase()}). Its services are moving off it.",
                if (r.state == "failed") PyoColors.Red else PyoColors.Amber,
            )
        } }
        item {
            Section("Placement") {
                SwitchRow(
                    "Take new work",
                    "Off keeps services from being placed here. Services already here keep running.",
                    s.schedulable,
                ) { on ->
                    if (admin) actions.run("setServerSchedulable", buildJsonObject {
                        put("serverId", s.id)
                        put("schedulable", on)
                    })
                }
                SwitchRow(
                    "Maintenance",
                    "Moves its services to other servers so it can be updated or repaired.",
                    s.maintenance,
                    divider = false,
                ) { on ->
                    if (admin) actions.run("setServerMaintenance", buildJsonObject {
                        put("serverId", s.id)
                        put("on", on)
                    }, success = if (on) "Moving services off ${s.name}" else "${s.name} is back in service")
                }
            }
        }
        if (admin) item {
            Section("Details") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DbField("Location", location, { location = it }, placeholder = "US East")
                    DbField("Tags", tags, { tags = it }, placeholder = "gpu, eu")
                    PyoButton(
                        onClick = {
                            val list = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                            actions.run("setServerTags", buildJsonObject {
                                put("serverId", s.id)
                                put("tags", kotlinx.serialization.json.JsonArray(list.map { JsonPrimitive(it) }))
                            }, success = "Tags saved")
                            if (location != s.location.orEmpty()) actions.run("setServerLocation", buildJsonObject {
                                put("serverId", s.id)
                                put("location", location)
                            }, success = "Location saved")
                        },
                        enabled = !actions.busy.value,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Save") }
                }
            }
        }
        item {
            Section("Server") {
                Field("Roles", s.roles.takeIf { it.isNotEmpty() }?.joinToString(", ") { humanize(it) } ?: "None", divider = true)
                Field("Architecture", s.arch.ifBlank { "Unknown" }, mono = true, divider = s.tags.isNotEmpty())
                if (s.tags.isNotEmpty()) Field("Tags", s.tags.joinToString(", "), divider = false)
            }
        }
        if (admin) item {
            Section("Danger") {
                if (s.removal != null) ListRow(
                    title = "Cancel removal",
                    subtitle = "The server takes work again.",
                    icon = Ph.Trash,
                    divider = false,
                    onClick = { actions.run("cancelServerRemoval", buildJsonObject { put("serverId", s.id) }, success = "Removal cancelled") },
                ) else ListRow(
                    title = "Remove server",
                    subtitle = "Its services move to other servers first.",
                    icon = Ph.Trash,
                    divider = false,
                    onClick = { removing = true },
                )
            }
        }
    }

    if (removing) ConfirmDialog(
        title = "Remove ${s.name}?",
        body = "Its services move to other servers first. The server leaves the cluster.",
        confirm = "Remove",
        danger = true,
        onConfirm = {
            removing = false
            actions.run("removeServer", buildJsonObject { put("serverId", s.id) }, success = "Removing ${s.name}")
        },
        onDismiss = { removing = false },
    )
}

@Composable
private fun JoinScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val c = snap.cluster(id)
    var name by remember { mutableStateOf("") }
    var command by remember { mutableStateOf<String?>(null) }
    val valid = Regex("^[a-z0-9-]{1,40}$").matches(name)

    Screen(title = "Add a server", subtitle = c?.name, onBack = { nav.popBackStack() }) {
        item {
            Section("Server") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DbField("Name", name, { name = it.lowercase() }, placeholder = "server-2")
                    Text(
                        "Lowercase letters, digits and dashes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PyoColors.Muted,
                    )
                }
            }
        }
        item {
            PyoButton(
                onClick = {
                    actions.call {
                        val res = op("joinServer", buildJsonObject {
                            put("clusterId", id)
                            put("serverName", name)
                        })
                        command = res.str("command") ?: res.str("join") ?: res.toString()
                    }
                },
                enabled = valid && !actions.busy.value && c != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (actions.busy.value) "Making the command…" else "Make the join command") }
        }
        command?.let { cmd ->
            item {
                Section("Run this on the new machine") {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Code(cmd)
                        Text(
                            "The command works once, for an hour. Run it on a Linux machine with root access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PyoColors.Muted,
                        )
                    }
                }
            }
        }
    }
}
