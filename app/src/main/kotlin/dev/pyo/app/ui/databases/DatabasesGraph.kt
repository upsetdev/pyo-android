package dev.pyo.app.ui.databases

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
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.str
import dev.pyo.app.ui.components.teamId

// The databases area: Postgres, MySQL and KV databases, their backups,
// connections, extensions, logs, analytics and settings, plus volumes,
// team backups, images and the registry. Its screens live in this package.

fun NavGraphBuilder.databasesGraph() {
    composable(Routes.DATABASES) { DatabasesScreen() }
}

@Composable
private fun DatabasesScreen() {
    val snap = snapshot()
    val dbs = snap.rawFor("databases", teamId()).sortedBy { it.str("name").orEmpty().lowercase() }
    Screen(title = "", titleContent = { TeamSwitcher() }) {
        item {
            Section("Databases") {
                if (dbs.isEmpty()) Empty("No databases yet")
                dbs.forEachIndexed { i, d ->
                    val state = d.str("status") ?: d.str("state") ?: "unknown"
                    ListRow(
                        title = d.str("name").orEmpty(),
                        subtitle = listOfNotNull(d.str("engine")?.let(::humanize), d.str("version"), humanize(state)).joinToString(" · "),
                        leading = { StatusDot(state) },
                        divider = i < dbs.lastIndex,
                    )
                }
            }
        }
    }
}
