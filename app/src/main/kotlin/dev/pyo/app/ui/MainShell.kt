package dev.pyo.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontWeight
import dev.pyo.app.ui.icons.Marks
import dev.pyo.app.ui.icons.Ph
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import dev.pyo.app.notify.OpenRequests
import androidx.navigation.compose.rememberNavController
import dev.pyo.app.data.Accounts
import dev.pyo.app.data.Reach
import dev.pyo.app.data.Session
import dev.pyo.app.ui.components.PyoButton
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.LocalSnackbar
import dev.pyo.app.ui.components.Loading
import dev.pyo.app.ui.components.Notice
import dev.pyo.app.ui.analytics.analyticsGraph
import dev.pyo.app.ui.databases.databasesGraph
import dev.pyo.app.ui.home.homeGraph
import dev.pyo.app.ui.infra.infraGraph
import dev.pyo.app.ui.more.moreGraph
import dev.pyo.app.ui.projects.projectsGraph
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The bottom menu's tabs. Each is the start of its own back stack. */
/** The bottom bar's tabs: Phosphor icons as the dashboard, filled while open. */
enum class Tab(val route: String, val label: String, val icon: () -> ImageVector, val openIcon: () -> ImageVector) {
    Home(Routes.HOME, "Home", { Ph.House }, { Ph.HouseFill }),
    Projects(Routes.PROJECTS, "Projects", { Marks.Project }, { Marks.ProjectFill }),
    Databases(Routes.DATABASES, "Databases", { Ph.Database }, { Ph.DatabaseFill }),
    Analytics(Routes.ANALYTICS, "Analytics", { Ph.ChartLineUp }, { Ph.ChartLineUpFill }),
    More(Routes.MORE, "More", { Ph.DotsThreeCircle }, { Ph.DotsThreeCircleFill }),
}

/** How often the snapshot refreshes while the app is open. */
private const val POLL_MS = 5_000L

@Composable
fun MainShell(session: Session, accounts: Accounts, onAddAccount: () -> Unit) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val snapshot by session.snapshot.collectAsState()
    val reach by session.reach.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }

    // Refresh while the app is on screen, stop in the background.
    LaunchedEffect(session) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                session.refresh()
                delay(POLL_MS)
            }
        }
    }

    CompositionLocalProvider(
        LocalSession provides session,
        LocalNav provides nav,
        LocalSnackbar provides snackbar,
    ) {
        Scaffold(
            containerColor = PyoColors.Background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = { BottomMenu(nav, tab) { tab = it } },
            contentWindowInsets = WindowInsets(0),
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                val r = reach
                when {
                    r is Reach.SignedOut -> Box(Modifier.fillMaxSize()) {
                        Empty("Your sign-in has ended", "The key for ${session.account.label} was revoked or expired.")
                        PyoButton(
                            onClick = { scope.launch { accounts.remove(session.account.id) } },
                            modifier = Modifier.padding(24.dp),
                        ) { Text("Sign in again") }
                    }
                    snapshot == null && r is Reach.Unreachable -> Box(Modifier.fillMaxSize().padding(16.dp)) {
                        Notice(r.message)
                    }
                    snapshot == null -> Loading()
                    snapshot!!.teams.isEmpty() -> Empty("No teams", "This account isn't in any team on ${session.account.label}.")
                    else -> {
                        // Screens swap at once. The default fade and slide reads
                        // as lag on a phone, especially between tabs.
                        NavHost(
                            nav,
                            startDestination = Routes.HOME,
                            modifier = Modifier.fillMaxSize(),
                            enterTransition = { EnterTransition.None },
                            exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None },
                            popExitTransition = { ExitTransition.None },
                        ) {
                            homeGraph()
                            projectsGraph()
                            databasesGraph()
                            analyticsGraph()
                            infraGraph()
                            moreGraph(accounts = accounts, onAddAccount = onAddAccount)
                        }
                        LaunchedEffect(Unit) {
                            OpenRequests.deployment.collect { id ->
                                if (id != null) {
                                    OpenRequests.deployment.value = null
                                    nav.navigate(Routes.deployment(id))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The bottom menu. A screen opened from a tab stays in that tab's stack,
 * so a service opened from Home keeps Home selected. Tapping the open tab
 * goes back to its first screen.
 */
@Composable
private fun BottomMenu(nav: androidx.navigation.NavHostController, current: Tab, onSelect: (Tab) -> Unit) {
    Column {
    HorizontalDivider(color = PyoColors.ShellBorder, thickness = 1.dp)
    NavigationBar(containerColor = PyoColors.Sidebar, tonalElevation = 0.dp) {
        Tab.entries.forEach { tab ->
            val selected = tab == current
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (selected) {
                        nav.popBackStack(tab.route, inclusive = false)
                    } else {
                        onSelect(tab)
                        nav.navigate(tab.route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = { Icon(if (selected) tab.openIcon() else tab.icon(), contentDescription = null, modifier = Modifier.size(22.dp)) },
                label = {
                    Text(
                        tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = PyoColors.Text,
                    selectedTextColor = PyoColors.Text,
                    indicatorColor = PyoColors.Accent,
                    unselectedIconColor = PyoColors.Muted,
                    unselectedTextColor = PyoColors.Muted,
                ),
            )
        }
    }
    }
}
