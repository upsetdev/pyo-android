package dev.pyo.app.ui.projects

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import dev.pyo.app.data.Project
import dev.pyo.app.data.Snapshot
import dev.pyo.app.ui.analytics.flag
import dev.pyo.app.ui.components.CountTag
import dev.pyo.app.ui.components.Tone
import dev.pyo.app.ui.components.statusColor
import dev.pyo.app.ui.icons.Marks
import dev.pyo.app.ui.components.PyoButton
import dev.pyo.app.ui.components.PyoDialog
import dev.pyo.app.ui.components.PyoGhostButton
import dev.pyo.app.ui.components.IconTile
import dev.pyo.app.ui.components.Stat
import dev.pyo.app.ui.services.TrafficSection
import dev.pyo.app.ui.theme.PyoFonts
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.components.SecondaryButton
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Projects", style = MaterialTheme.typography.labelMedium, color = PyoColors.Muted)
                    if (projects.isNotEmpty()) CountTag(projects.size, Modifier.padding(start = 7.dp))
                }
                if (projects.isEmpty()) {
                    Section { Empty("No projects yet", "Create one in the dashboard, or deploy with the pyo CLI.") }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        projects.forEach { p -> ProjectListCard(snap, p) }
                    }
                }
            }
        }
    }
}

private val BrokenStatuses = setOf("failed", "degraded")

/** Where a project's services run, as flags. */
private fun placeFlags(snap: Snapshot, projectId: String): String {
    val services = snap.servicesOf(projectId)
    val clusterIds = services.map { it.clusterId }.toSet()
    val fromServers = snap.servers.filter { it.clusterId in clusterIds }.mapNotNull { countryCode(it.location) }
    val codes = if (fromServers.isNotEmpty()) fromServers else services.mapNotNull { countryCode(snap.cluster(it.clusterId)?.location) }
    return codes.distinct().joinToString(" ") { flag(it) }
}

private fun countryCode(location: String?): String? {
    val code = location?.substringAfterLast(',')?.trim()?.uppercase().orEmpty()
    return code.takeIf { it.length == 2 && it.all(Char::isLetter) }
}

/** A project as a card: mark, name, its address, its services by name, and when it last deployed. */
@Composable
private fun ProjectListCard(snap: Snapshot, p: Project) {
    val nav = LocalNav.current
    val services = snap.servicesOf(p.id)
    val failing = services.count { it.status in BrokenStatuses }
    val state = when {
        services.isEmpty() -> "unknown"
        failing > 0 -> "failed"
        else -> "running"
    }
    val stateText = when {
        services.isEmpty() -> "No services"
        failing > 0 -> "$failing failing"
        else -> "All running"
    }
    val host = services.flatMap { it.domains }.firstOrNull { it.hostname.isNotBlank() }?.hostname
    val latest = services.flatMap { snap.deploymentsOf(it.id) }.maxByOrNull { it.createdAt }
    val shape = RoundedCornerShape(16.dp)
    val kinds = services.mapNotNull { it.source.str("type") }.distinct()
    val mark = when {
        kinds.size == 1 && kinds[0] == "git" -> Marks.GitHub
        kinds.size == 1 && kinds[0] == "image" -> Ph.Package
        kinds.size == 1 && kinds[0] == "upload" -> Ph.Folder
        else -> Marks.Project
    }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(PyoColors.Card)
            .border(1.dp, if (failing > 0) PyoColors.Red.copy(alpha = 0.3f) else PyoColors.Border, shape)
            .clickable { nav.navigate(Routes.project(p.id)) }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(mark, size = 36)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    p.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
                    color = PyoColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (host != null) Text(
                    host,
                    fontFamily = PyoFonts.Mono,
                    fontSize = 12.sp,
                    color = PyoColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(state, 7)
                Spacer(Modifier.width(6.dp))
                Text(stateText, style = MaterialTheme.typography.bodySmall, color = statusColor(state), maxLines = 1)
            }
        }
        if (services.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                services.forEach { svc ->
                    Row(
                        Modifier.height(26.dp).clip(RoundedCornerShape(13.dp)).background(PyoColors.Accent).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(statusColor(svc.status)))
                        Spacer(Modifier.width(6.dp))
                        Text(svc.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = PyoColors.Text, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(plural(services.size, "service"), style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
            val whenText = when {
                latest != null -> ago(latest.createdAt)
                p.updatedAt > 0 -> ago(p.updatedAt)
                else -> ""
            }
            if (whenText.isNotEmpty()) Text(
                "${if (latest != null) "Deployed" else "Updated"} $whenText",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(start = 14.dp),
            )
            val flags = placeFlags(snap, p.id)
            if (flags.isNotEmpty()) Text(
                flags,
                fontSize = 13.sp,
                letterSpacing = 2.sp,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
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
    val bad = services.count { it.status in BrokenStatuses } > 0
    val clusterName = services.firstOrNull()?.clusterId?.let { snap.cluster(it)?.name }
    Screen(title = project.name, onBack = { nav.popBackStack() }) {
        item {
            Row(
                Modifier.padding(horizontal = 4.dp).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(if (bad) "failed" else "running", 7)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (bad) "Needs attention" else "All running",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = PyoColors.Text,
                        maxLines = 1,
                    )
                }
                if (services.isNotEmpty()) Tag(plural(services.size, "service"))
                if (!clusterName.isNullOrBlank()) Tag(clusterName)
                val flags = placeFlags(snap, id)
                if (flags.isNotEmpty()) Text(flags, fontSize = 13.sp, letterSpacing = 2.sp)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Services",
                    style = MaterialTheme.typography.labelMedium,
                    color = PyoColors.Muted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                if (services.isEmpty()) {
                    Section { Empty("No services yet") }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        services.forEach { svc -> ServiceCard(snap, svc) }
                    }
                }
            }
        }
        if (deployments.isNotEmpty()) item {
            Section("Recent deployments", count = deployments.size) {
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

/** A service as a card: kind, name, address, state, then replicas, CPU, memory and its last deploy. */
@Composable
private fun ServiceCard(snap: Snapshot, s: Service) {
    val nav = LocalNav.current
    val cron = s.workloadKind == "CronJob"
    val primary = s.domains.firstOrNull()
    val latest = snap.deploymentsOf(s.id).firstOrNull()
    val shape = RoundedCornerShape(16.dp)
    val cpu = "%.2f".format(s.runtime.cpuMillis / 1000.0).trimEnd('0').trimEnd('.')
    val cells = listOf(
        (if (cron) (s.schedule ?: "—") else "${s.runtime.readyReplicas}/${s.runtime.desired ?: s.replicas}") to if (cron) "schedule" else "replicas",
        cpu to "vCPU",
        mib(s.runtime.memoryMi) to "memory",
        (latest?.createdAt?.let { ago(it).removeSuffix(" ago") } ?: "—") to "since deploy",
    )
    Column(
        Modifier.fillMaxWidth().clip(shape).background(PyoColors.Card).border(1.dp, PyoColors.Border, shape)
            .clickable { nav.navigate(Routes.service(s.id)) }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(
                if (cron) Ph.Timer else if (primary != null) Ph.Globe else Ph.Cube,
                size = 40,
                tint = PyoColors.Text.copy(alpha = 0.85f),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        s.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
                        color = PyoColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (primary == null) Tag("Internal", modifier = Modifier.padding(start = 8.dp))
                }
                val hostLine = primary?.hostname ?: snap.cluster(s.clusterId)?.name
                if (!hostLine.isNullOrBlank()) Text(
                    hostLine,
                    fontFamily = PyoFonts.Mono,
                    fontSize = 12.sp,
                    color = PyoColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(s.status)
                Spacer(Modifier.width(6.dp))
                Text(humanize(s.status), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = statusColor(s.status), maxLines = 1)
            }
        }
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            cells.forEachIndexed { index, (value, label) ->
                if (index > 0) Box(Modifier.width(1.dp).height(28.dp).background(PyoColors.Border))
                Column(Modifier.weight(1f).padding(start = if (index == 0) 0.dp else 12.dp, top = 6.dp, bottom = 2.dp)) {
                    Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp), color = PyoColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = PyoColors.Muted, maxLines = 1)
                }
            }
        }
    }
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

    val cron = s.workloadKind == "CronJob"
    val primary = s.domains.firstOrNull()
    Screen(
        title = project?.name.orEmpty(),
        onBack = { nav.popBackStack() },
        actions = serviceActions(s),
    ) {
        // The dashboard's service header: icon, name, address, status line, actions.
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(if (cron) Ph.Timer else if (primary != null) Ph.Globe else Ph.Cube, size = 44, tint = PyoColors.Text.copy(alpha = 0.85f))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (primary != null) Row(
                            Modifier.clickable { uri.openUri("https://${primary.hostname}") },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(primary.hostname, fontFamily = PyoFonts.Mono, fontSize = 12.5.sp, color = PyoColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Ph.ArrowUpRight, null, Modifier.padding(start = 3.dp).size(11.dp), tint = PyoColors.Muted)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    StatusLabel(s.status)
                    val parts = listOfNotNull(
                        if (cron) "Runs ${s.schedule.orEmpty()} UTC" else plural(s.runtime.desired ?: s.replicas, "replica"),
                        snap.cluster(s.clusterId)?.name,
                        deployments.firstOrNull()?.let { "Deployed ${ago(it.createdAt)}" },
                    )
                    parts.forEach {
                        Spacer(Modifier.width(14.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal), color = PyoColors.Muted, maxLines = 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    PyoButton(onClick = { confirm = "deploy" }, enabled = !actions.busy.value, modifier = Modifier.weight(1f)) {
                        Icon(Ph.Rocket, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Deploy")
                    }
                    SecondaryButton(onClick = { confirm = "restart" }, enabled = !actions.busy.value, modifier = Modifier.weight(1f)) { Text("Restart") }
                    if (!cron) SecondaryButton(onClick = { scaling = true }, enabled = !actions.busy.value, modifier = Modifier.weight(1f)) { Text("Scale") }
                }
            }
        }
        if (!cron) item { TrafficSection(s) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(Ph.Cpu, "%.2f".format(s.runtime.cpuMillis / 1000.0).trimEnd('0').trimEnd('.'), "CPU", Modifier.weight(1f), unit = "vCPU")
                Stat(Ph.HardDrive, mib(s.runtime.memoryMi), "Memory", Modifier.weight(1f))
            }
        }
        item {
            Section("Live") {
                Field("Replicas", if (cron) "Runs ${s.schedule.orEmpty()} (UTC)" else "${s.runtime.readyReplicas} of ${s.runtime.desired ?: s.replicas} ready")
                Field("Restarts", s.runtime.restarts.toString())
                Field("Source", sourceLabel(s), mono = true)
                ListRow(title = "Logs", icon = Ph.Terminal, chevron = true, divider = s.domains.isNotEmpty(), onClick = { nav.navigate(Routes.serviceLogs(s.id)) })
                if (s.domains.isNotEmpty()) ListRow(
                    title = "Analytics",
                    subtitle = "Visitors, pages, referrers and locations",
                    icon = Ph.ChartLineUp,
                    chevron = true,
                    divider = false,
                    onClick = { nav.navigate(dev.pyo.app.ui.analytics.AnalyticsRoutes.service(s.id)) },
                )
            }
        }
        if (s.domains.isNotEmpty()) item {
            Section("Domains") {
                s.domains.forEachIndexed { i, d ->
                    ListRow(
                        title = d.hostname,
                        tags = listOfNotNull(
                            humanize(d.status).takeIf { it.isNotBlank() }?.let { it to Tone.Neutral },
                            "Certificate ${humanize(d.tls).lowercase()}".takeIf { d.tls.isNotBlank() }?.let { it to Tone.Neutral },
                            d.error?.takeIf { it.isNotBlank() }?.let { it to Tone.Danger },
                        ).ifEmpty { null },
                        icon = Ph.Globe,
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
        if (s.status != "stopped") item {
            Section("Danger", danger = true) {
                ListRow(
                    title = "Stop ${s.name}",
                    subtitle = "Its replicas stop. Deploy it again to start it.",
                    icon = Ph.Stop,
                    danger = true,
                    divider = false,
                    onClick = { if (!actions.busy.value) confirm = "stop" },
                )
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
    SecondaryButton(onClick = onClick, enabled = enabled) {
        Icon(icon, null, tint = PyoColors.Text)
        Spacer(Modifier.width(6.dp))
        Text(label, color = PyoColors.Text)
    }
}

@Composable
private fun ScaleDialog(name: String, current: Int, onDismiss: () -> Unit, onScale: (Int) -> Unit) {
    var n by remember { mutableIntStateOf(current.coerceAtLeast(1)) }
    PyoDialog(
        onDismiss = onDismiss,
        title = { Text("Scale $name") },
        content = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { if (n > 1) n-- }) { Text("−", style = MaterialTheme.typography.titleLarge) }
                Text(plural(n, "replica"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
                IconButton(onClick = { n++ }) { Text("+", style = MaterialTheme.typography.titleLarge) }
            }
        },
        confirmButton = { PyoButton(small = true, onClick = { onScale(n) }, enabled = n != current) { Text("Scale") } },
        dismissButton = { PyoGhostButton(small = true, onClick = onDismiss) { Text("Cancel") } },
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
