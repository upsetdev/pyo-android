package dev.pyo.app.ui.services

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraphBuilder
import dev.pyo.app.data.Service

// The services area: a service's and a project's pages beyond what the
// Projects tab shows (variables, domains, networking, volumes, resources,
// previews, firewall, analytics, cron jobs, settings), and creating
// projects and services. Its screens live in this package.

/** A page of a service, listed under Settings on the service's screen. */
data class ServicePage(
    val label: String,
    val icon: ImageVector,
    val route: (serviceId: String) -> String,
    val visible: (Service) -> Boolean = { true },
)

/** A page of a project, listed on the project's screen. */
data class ProjectPage(
    val label: String,
    val icon: ImageVector,
    val route: (projectId: String) -> String,
)

/** The service's pages, in the order they're listed. */
val servicePages: List<ServicePage> = emptyList()

/** The project's pages, in the order they're listed. */
val projectPages: List<ProjectPage> = emptyList()

/** Buttons in the top bar of a service's screen. */
fun serviceActions(@Suppress("UNUSED_PARAMETER") s: Service): @Composable RowScope.() -> Unit = {}

/** Buttons in the top bar of the Projects tab, such as New project. */
fun projectActions(): @Composable RowScope.() -> Unit = {}

/** The area's screens. */
fun NavGraphBuilder.servicesGraph() {}
