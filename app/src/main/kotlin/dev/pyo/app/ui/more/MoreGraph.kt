package dev.pyo.app.ui.more

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.BuildConfig
import dev.pyo.app.data.Accounts
import dev.pyo.app.ui.Routes
import dev.pyo.app.ui.components.ConfirmDialog
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.TeamSwitcher
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.theme.PyoColors
import dev.pyo.app.ui.vercel.VercelRoutes
import dev.pyo.app.ui.vercel.vercelGraph
import kotlinx.coroutines.launch

// The More tab: team, account and installation pages (members, settings,
// API keys, integrations, notifications, observability, activity and
// audit log, imports), and the accounts on this phone.

/** A page listed on the More tab. */
data class MoreEntry(val label: String, val icon: ImageVector, val route: String)

/** Groups of pages on the More tab, in order: a label and its pages. */
val moreSections: List<Pair<String, List<MoreEntry>>> = listOf(
    "Team" to listOf(
        MoreEntry("Members", Icons.Outlined.People, MoreRoutes.MEMBERS),
        MoreEntry("Teams", Icons.Outlined.Groups, MoreRoutes.TEAMS),
        MoreEntry("Activity", Icons.Outlined.History, Routes.ACTIVITY),
    ),
    "Other platforms" to listOf(
        MoreEntry("Vercel", Icons.Outlined.Cloud, VercelRoutes.HOME),
    ),
)

fun NavGraphBuilder.moreGraph(accounts: Accounts, onAddAccount: () -> Unit) {
    composable(Routes.MORE) { MoreScreen(accounts, onAddAccount) }
    morePages()
}

/** The More tab's own screens. */
fun NavGraphBuilder.morePages() {
    teamPages()
    vercelGraph()
}

@Composable
private fun MoreScreen(accounts: Accounts, onAddAccount: () -> Unit) {
    val nav = LocalNav.current
    val session = LocalSession.current
    val snap = snapshot()
    val all by accounts.all.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var signingOut by remember { mutableStateOf(false) }

    Screen(title = "", titleContent = { TeamSwitcher() }) {
        moreSections.forEach { (label, entries) ->
            item {
                Section(label) {
                    entries.forEachIndexed { i, e ->
                        ListRow(title = e.label, icon = e.icon, chevron = true, divider = i < entries.lastIndex, onClick = { nav.navigate(e.route) })
                    }
                }
            }
        }
        item {
            Section("Accounts on this phone") {
                all.forEach { a ->
                    val open = a.id == session.account.id
                    ListRow(
                        title = a.label,
                        subtitle = a.email.ifBlank { a.userName },
                        trailing = { if (open) Icon(Icons.Outlined.Check, "Open", tint = PyoColors.Text) },
                        onClick = if (open) null else ({ scope.launch { accounts.open(a.id) } }),
                    )
                }
                ListRow(title = "Add an account", icon = Icons.Outlined.Add, onClick = onAddAccount)
                ListRow(
                    title = "Sign out of ${session.account.label}",
                    subtitle = snap.user.email.ifBlank { null },
                    icon = Icons.AutoMirrored.Outlined.Logout,
                    divider = false,
                    onClick = { signingOut = true },
                )
            }
        }
        item {
            Section {
                ListRow(title = "Pyo for Android", subtitle = "Version ${BuildConfig.VERSION_NAME}", divider = false)
            }
        }
    }

    if (signingOut) ConfirmDialog(
        title = "Sign out of ${session.account.label}?",
        body = "The app forgets this account's key. Revoke the key on the API keys page in the dashboard to end it there too.",
        confirm = "Sign out",
        danger = true,
        onConfirm = {
            signingOut = false
            scope.launch { accounts.remove(session.account.id) }
        },
        onDismiss = { signingOut = false },
    )
}
