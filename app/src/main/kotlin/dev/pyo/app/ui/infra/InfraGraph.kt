package dev.pyo.app.ui.infra

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.ui.Routes
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.TeamSwitcher
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.plural
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.teamId

// The infrastructure area: clusters, servers, builders, sandboxes and
// sandbox servers, domains, certificates and DNS. Its screens live in
// this package.

fun NavGraphBuilder.infraGraph() {
    composable(Routes.INFRA) { InfraScreen() }
}

@Composable
private fun InfraScreen() {
    val snap = snapshot()
    val team = teamId()
    val clusters = snap.clusters.filter { it.teamId == team }.sortedBy { it.name.lowercase() }
    Screen(title = "", titleContent = { TeamSwitcher() }) {
        item {
            Section("Clusters") {
                if (clusters.isEmpty()) Empty("No clusters yet")
                clusters.forEachIndexed { i, c ->
                    val servers = snap.servers.filter { it.clusterId == c.id }
                    ListRow(
                        title = c.name,
                        subtitle = listOf(humanize(c.status), plural(servers.size, "server"), c.location).filter { it.isNotBlank() }.joinToString(" · "),
                        leading = { StatusDot(c.status) },
                        divider = i < clusters.lastIndex,
                    )
                }
            }
        }
    }
}
