package dev.pyo.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import dev.pyo.app.ui.components.PyoSnackbarHost
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontWeight
import dev.pyo.app.ui.icons.Marks
import dev.pyo.app.ui.icons.Ph
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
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
            snackbarHost = { PyoSnackbarHost(snackbar, Modifier.padding(bottom = 88.dp)) },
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
                        // The page runs under the floating menu, fading out under it.
                        Box(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(128.dp)
                                .background(Brush.verticalGradient(listOf(Color.Transparent, PyoColors.Background))),
                        )
                        BottomMenu(
                            nav, tab,
                            onSelect = { tab = it },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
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
 * The bottom menu: a floating bar, as the dashboard's sidebar marks the open
 * page with a soft fill. A screen opened from a tab stays in that tab's
 * stack, so a service opened from Home keeps Home selected. Tapping the
 * open tab goes back to its first screen.
 */
@Composable
private fun BottomMenu(
    nav: androidx.navigation.NavHostController,
    current: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(31.dp)
    Row(
        modifier
            .padding(horizontal = 14.dp)
            .navigationBarsPadding()
            .padding(bottom = 6.dp)
            .fillMaxWidth()
            .height(62.dp)
            .shadow(elevation = 12.dp, shape = shape, clip = false)
            .clip(shape)
            .background(PyoColors.Raised.copy(alpha = 0.96f))
            .border(1.dp, PyoColors.CardBorder, shape)
            .padding(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { tab ->
            val selected = tab == current
            val tint = if (selected) PyoColors.Text else PyoColors.Text.copy(alpha = 0.5f)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(if (selected) Color.White.copy(alpha = 0.09f) else Color.Transparent)
                    .clickable(role = Role.Tab) {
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
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(if (selected) tab.openIcon() else tab.icon(), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(3.dp))
                Text(
                    tab.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                    color = tint,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}
