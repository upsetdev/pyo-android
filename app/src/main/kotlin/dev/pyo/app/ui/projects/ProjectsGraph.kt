package dev.pyo.app.ui.projects

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.data.Service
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
import dev.pyo.app.ui.components.StatusLabel
import dev.pyo.app.ui.components.Tag
import dev.pyo.app.ui.components.TeamSwitcher
import dev.pyo.app.ui.components.ago
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.mib
import dev.pyo.app.ui.components.plural
import dev.pyo.app.ui.components.rememberActions
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.str
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.home.DeploymentRow
import dev.pyo.app.ui.services.projectPages
import dev.pyo.app.ui.services.projectActions
import dev.pyo.app.ui.services.serviceActions
import dev.pyo.app.ui.services.servicePages
import dev.pyo.app.ui.services.servicesGraph
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun NavGraphBuilder.projectsGraph() {
    composable(Routes.PROJECTS) { ProjectsScreen() }
    composable(Routes.PROJECT) { ProjectScreen(it.arguments?.getString("id").orEmpty()) }
    composable(Routes.SERVICE) { ServiceScreen(it.arguments?.getString("id").orEmpty()) }
    composable(Routes.SERVICE_LOGS) { LogsScreen(it.arguments?.getString("id").orEmpty()) }
    composable(Routes.DEPLOYMENT) { DeploymentScreen(it.arguments?.getString("id").orEmpty()) }
    servicesGraph()
}

@Composable
private fun ProjectsScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val projects = snap.projects.filter { it.teamId == team }.sortedBy { it.name.lowercase() }
    Screen(title = "", titleContent = { TeamSwitcher() }, actions = projectActions()) {
        item {
            Section("Projects") {
                if (projects.isEmpty()) Empty("No projects yet", "Create one in the dashboard, or deploy with the pyo CLI.")
                projects.forEachIndexed { i, p ->
                    val services = snap.servicesOf(p.id)
                    val failing = services.count { it.status in setOf("failed", "degraded") }
                    ListRow(
                        title = p.name,
                        subtitle = buildString {
                            append(plural(services.size, "service"))
                            if (failing > 0) append(" · $failing failing")
                            if (p.description.isNotBlank()) append(" · ${p.description}")
                        },
                        leading = { StatusDot(if (failing > 0) "failed" else if (services.isEmpty()) "unknown" else "running") },
                        chevron = true,
                        divider = i < projects.lastIndex,
                        onClick = { nav.navigate(Routes.project(p.id)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val project = snap.project(id)
    if (project == null) {
        Screen(title = "Project", onBack = { nav.popBackStack() }) { item { Empty("This project isn't there anymore") } }
        return
    }
    val services = snap.servicesOf(id).sortedBy { it.name.lowercase() }
    val deployments = snap.deployments.filter { it.projectId == id }.sortedByDescending { it.createdAt }.take(5)
    Screen(title = project.name, subtitle = project.description.ifBlank { null }, onBack = { nav.popBackStack() }) {
        item {
            Section("Services") {
                if (services.isEmpty()) Empty("No services yet")
                services.forEachIndexed { i, s -> ServiceRow(s, divider = i < services.lastIndex) }
            }
        }
        if (deployments.isNotEmpty()) item {
            Section("Recent deployments") {
                deployments.forEachIndexed { i, d -> DeploymentRow(snap, d, divider = i < deployments.lastIndex) }
            }
        }
        val pages = projectPages
        if (pages.isNotEmpty()) item {
            Section("Project") {
                pages.forEachIndexed { i, p -> PageRow(p.label, p.icon, divider = i < pages.lastIndex) { nav.navigate(p.route(id)) } }
            }
        }
    }
}

@Composable
fun ServiceRow(s: Service, divider: Boolean = true) {
    val nav = LocalNav.current
    ListRow(
        title = s.name,
        subtitle = listOfNotNull(
            humanize(s.status),
            s.domains.firstOrNull()?.hostname,
            if (s.workloadKind == "CronJob") s.schedule else "${s.runtime.readyReplicas} of ${s.replicas} ready",
        ).joinToString(" · "),
        leading = { StatusDot(s.status) },
        chevron = true,
        divider = divider,
        onClick = { nav.navigate(Routes.service(s.id)) },
    )
}

@Composable
private fun PageRow(label: String, icon: ImageVector, divider: Boolean, onClick: () -> Unit) =
    ListRow(title = label, icon = icon, chevron = true, divider = divider, onClick = onClick)

@Composable
private fun ServiceScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val actions = rememberActions()
    val uri = LocalUriHandler.current
    val s = snap.service(id)
    if (s == null) {
        Screen(title = "Service", onBack = { nav.popBackStack() }) { item { Empty("This service isn't there anymore") } }
        return
    }
    var confirm by remember { mutableStateOf<String?>(null) }
    var scaling by remember { mutableStateOf(false) }
    val project = snap.project(s.projectId)
    val deployments = snap.deploymentsOf(id)

    Screen(
        title = s.name,
        subtitle = project?.name,
        onBack = { nav.popBackStack() },
        actions = serviceActions(s),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                StatusLabel(s.status)
                Spacer(Modifier.width(12.dp))
                snap.cluster(s.clusterId)?.let { Tag(it.name) }
                deployments.firstOrNull()?.let {
                    Spacer(Modifier.width(12.dp))
                    Text("Deployed ${ago(it.createdAt)}", style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { confirm = "deploy" }, enabled = !actions.busy.value, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Outlined.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Deploy")
                }
                ActionButton("Restart", Icons.Outlined.Refresh, !actions.busy.value) { confirm = "restart" }
                if (s.workloadKind != "CronJob") ActionButton("Scale", Icons.Outlined.UnfoldMore, !actions.busy.value) { scaling = true }
                ActionButton("Logs", Icons.Outlined.Terminal, true) { nav.navigate(Routes.serviceLogs(s.id)) }
                if (s.status != "stopped") ActionButton("Stop", Icons.Outlined.Stop, !actions.busy.value) { confirm = "stop" }
            }
        }
        item {
            Section("Overview") {
                Field("Replicas", if (s.workloadKind == "CronJob") "Runs ${s.schedule.orEmpty()} (UTC)" else "${s.runtime.readyReplicas} of ${s.runtime.desired ?: s.replicas} ready")
                Field("CPU", "${s.runtime.cpuMillis}m")
                Field("Memory", mib(s.runtime.memoryMi))
                Field("Restarts", s.runtime.restarts.toString())
                Field("Source", sourceLabel(s), mono = true, divider = false)
            }
        }
        if (s.domains.isNotEmpty()) item {
            Section("Domains") {
                s.domains.forEachIndexed { i, d ->
                    ListRow(
                        title = d.hostname,
                        subtitle = listOfNotNull(humanize(d.status), "Certificate ${humanize(d.tls).lowercase()}", d.error).joinToString(" · "),
                        icon = Icons.Outlined.Language,
                        divider = i < s.domains.lastIndex,
                        onClick = { uri.openUri("https://${d.hostname}") },
                    )
                }
            }
        }
        item {
            Section("Deployments") {
                val top = deployments.take(6)
                if (top.isEmpty()) Empty("No deployments yet")
                top.forEachIndexed { i, d -> DeploymentRow(snap, d, divider = i < top.lastIndex, showService = false) }
            }
        }
        val pages = servicePages.filter { it.visible(s) }
        if (pages.isNotEmpty()) item {
            Section("Settings") {
                pages.forEachIndexed { i, p -> PageRow(p.label, p.icon, divider = i < pages.lastIndex) { nav.navigate(p.route(s.id)) } }
            }
        }
    }

    when (confirm) {
        "deploy" -> ConfirmDialog(
            title = "Deploy ${s.name}?",
            body = "Starts a new deployment from its source. The current version keeps running until the new one is ready.",
            confirm = "Deploy",
            onConfirm = {
                confirm = null
                actions.run("deploy", buildJsonObject {
                    put("serviceId", s.id)
                    put("deploymentId", Session.newId("dpl"))
                    put("trigger", "manual")
                }, success = "Deployment started")
            },
            onDismiss = { confirm = null },
        )
        "restart" -> ConfirmDialog(
            title = "Restart ${s.name}?",
            body = "Restarts its replicas one by one with the same configuration.",
            confirm = "Restart",
            onConfirm = {
                confirm = null
                actions.run("restartService", buildJsonObject { put("id", s.id) }, success = "Restarting ${s.name}")
            },
            onDismiss = { confirm = null },
        )
        "stop" -> ConfirmDialog(
            title = "Stop ${s.name}?",
            body = "Its replicas stop and its domains stop answering. Deploy it again to start it.",
            confirm = "Stop",
            danger = true,
            onConfirm = {
                confirm = null
                actions.run("stopService", buildJsonObject { put("id", s.id) }, success = "${s.name} stopped")
            },
            onDismiss = { confirm = null },
        )
    }
    if (scaling) ScaleDialog(s.name, s.replicas, onDismiss = { scaling = false }) { n ->
        scaling = false
        actions.run("scaleService", buildJsonObject {
            put("id", s.id)
            put("replicas", n)
        }, success = "Scaled ${s.name} to ${plural(n, "replica")}")
    }
}

@Composable
private fun ActionButton(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(12.dp)) {
        Icon(icon, null, tint = PyoColors.Text)
        Spacer(Modifier.width(6.dp))
        Text(label, color = PyoColors.Text)
    }
}

@Composable
private fun ScaleDialog(name: String, current: Int, onDismiss: () -> Unit, onScale: (Int) -> Unit) {
    var n by remember { mutableIntStateOf(current.coerceAtLeast(1)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scale $name") },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { if (n > 1) n-- }) { Text("−", style = MaterialTheme.typography.titleLarge) }
                Text(plural(n, "replica"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
                IconButton(onClick = { n++ }) { Text("+", style = MaterialTheme.typography.titleLarge) }
            }
        },
        confirmButton = { TextButton(onClick = { onScale(n) }, enabled = n != current) { Text("Scale") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
}

/** "github.com/acme/api@main", "nginx:1.27" and the like. */
fun sourceLabel(s: Service): String {
    val src = s.source
    return when (src.str("type")) {
        "git" -> listOfNotNull(
            src.str("repoUrl")?.removePrefix("https://")?.removeSuffix(".git"),
            src.str("branch"),
        ).joinToString("@")
        "image" -> listOfNotNull(src.str("image"), src.str("reference")?.ifBlank { null }).joinToString(":")
        "template" -> "Template ${src.str("templateId").orEmpty()}"
        "upload" -> "Uploaded files"
        else -> (src["image"] as? JsonPrimitive)?.content ?: "Unknown"
    }
}
