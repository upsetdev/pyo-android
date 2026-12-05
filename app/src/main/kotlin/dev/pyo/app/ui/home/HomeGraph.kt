package dev.pyo.app.ui.home

import dev.pyo.app.ui.components.deployTitle
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.data.ActivityEvent
import dev.pyo.app.data.Deployment
import dev.pyo.app.data.Snapshot
import dev.pyo.app.ui.Routes
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.TeamSwitcher
import dev.pyo.app.ui.components.ago
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.theme.PyoColors

fun NavGraphBuilder.homeGraph() {
    composable(Routes.HOME) { HomeScreen() }
    composable(Routes.ACTIVITY) { ActivityScreen() }
}

@Composable
private fun HomeScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val services = snap.services.filter { it.teamId == team }
    val running = services.count { it.status == "running" }
    val broken = services.filter { it.status in setOf("failed", "degraded") }
    val deployments = snap.deployments.filter { it.teamId == team }.sortedByDescending { it.createdAt }
    val dayAgo = System.currentTimeMillis() - 86_400_000
    val failedDeploys = deployments.filter { it.status == "failed" && it.createdAt > dayAgo }
    val activity = snap.activity.filter { it.teamId == team }.sortedByDescending { it.at }

    Screen(title = "", titleContent = { TeamSwitcher() }) {
        item {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusDot(if (broken.isEmpty()) "running" else "failed")
                Spacer(Modifier.width(6.dp))
                Text("$running of ${services.size} services running", style = MaterialTheme.typography.bodyMedium, color = PyoColors.Muted)
                if (failedDeploys.isNotEmpty()) {
                    Spacer(Modifier.width(14.dp))
                    StatusDot("pending")
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${failedDeploys.size} failed deploy${if (failedDeploys.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PyoColors.Muted,
                    )
                }
            }
        }

        if (broken.isNotEmpty()) item {
            Section("Needs attention") {
                broken.forEachIndexed { i, s ->
                    ListRow(
                        title = s.name,
                        subtitle = "${humanize(s.status)} · ${snap.project(s.projectId)?.name.orEmpty()}",
                        leading = { StatusDot(s.status) },
                        chevron = true,
                        divider = i < broken.lastIndex,
                        onClick = { nav.navigate(Routes.service(s.id)) },
                    )
                }
            }
        }

        item {
            Section("Recent deployments") {
                val recent = deployments.take(8)
                if (recent.isEmpty()) Empty("No deployments yet")
                recent.forEachIndexed { i, d -> DeploymentRow(snap, d, divider = i < recent.lastIndex) }
            }
        }

        item {
            val projects = snap.projects.filter { it.teamId == team }.sortedByDescending { it.updatedAt }.take(5)
            Section("Projects", action = "All", onAction = { nav.navigate(Routes.PROJECTS) }) {
                if (projects.isEmpty()) Empty("No projects yet")
                projects.forEachIndexed { i, p ->
                    val ps = snap.servicesOf(p.id)
                    ListRow(
                        title = p.name,
                        subtitle = "${ps.size} service${if (ps.size == 1) "" else "s"}",
                        leading = { StatusDot(if (ps.any { it.status in setOf("failed", "degraded") }) "failed" else "running") },
                        chevron = true,
                        divider = i < projects.lastIndex,
                        onClick = { nav.navigate(Routes.project(p.id)) },
                    )
                }
            }
        }

        if (activity.isNotEmpty()) item {
            val top = activity.take(6)
            Section("Activity", action = "All", onAction = { nav.navigate(Routes.ACTIVITY) }) {
                top.forEachIndexed { i, e -> ActivityRow(e, divider = i < top.lastIndex) }
            }
        }
    }
}

/** A deployment in a list: its service, status, revision and when. */
@Composable
fun DeploymentRow(snap: Snapshot, d: Deployment, divider: Boolean = true, showService: Boolean = true) {
    val nav = LocalNav.current
    val service = snap.service(d.serviceId)
    val what = listOfNotNull(
        humanize(d.status),
        d.revisionLabel.ifBlank { d.revision.take(7) }.ifBlank { null },
        humanize(d.trigger),
    ).joinToString(" · ")
    ListRow(
        title = if (showService) service?.name ?: "Deleted service" else deployTitle(d),
        subtitle = what,
        leading = { StatusDot(d.status) },
        trailing = { Text(ago(d.createdAt), style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted) },
        divider = divider,
        onClick = { nav.navigate(Routes.deployment(d.id)) },
    )
}

@Composable
fun ActivityRow(e: ActivityEvent, divider: Boolean = true) {
    val nav = LocalNav.current
    ListRow(
        title = e.title,
        subtitle = listOf(e.actor.name, ago(e.at)).filter { it.isNotBlank() }.joinToString(" · "),
        leading = { StatusDot(e.status) },
        divider = divider,
        onClick = e.serviceId?.let { id -> { nav.navigate(Routes.service(id)) } },
    )
}

@Composable
private fun ActivityScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val events = snap.activity.filter { it.teamId == team }.sortedByDescending { it.at }
    Screen(title = "Activity", onBack = { nav.popBackStack() }) {
        item {
            Section {
                if (events.isEmpty()) Empty("Nothing yet")
                events.forEachIndexed { i, e -> ActivityRow(e, divider = i < events.lastIndex) }
            }
        }
    }
}
