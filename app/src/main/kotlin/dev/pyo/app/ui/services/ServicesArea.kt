package dev.pyo.app.ui.services

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Language
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.data.Service
import dev.pyo.app.ui.enc

// The services area: a service's and a project's pages beyond what the
// Projects tab shows (variables, domains, volumes, cron jobs, firewall,
// web firewall, autoscale) and project settings. Its screens live in
// ServicePages.kt.

object ServiceRoutes {
    const val VARIABLES = "service/{id}/variables"
    fun variables(id: String) = "service/${enc(id)}/variables"

    const val DOMAINS = "service/{id}/domains"
    fun domains(id: String) = "service/${enc(id)}/domains"

    const val VOLUMES = "service/{id}/volumes"
    fun volumes(id: String) = "service/${enc(id)}/volumes"

    const val CRON = "service/{id}/cron"
    fun cron(id: String) = "service/${enc(id)}/cron"

    const val FIREWALL = "service/{id}/firewall"
    fun firewall(id: String) = "service/${enc(id)}/firewall"

    const val WAF = "service/{id}/waf"
    fun waf(id: String) = "service/${enc(id)}/waf"

    const val AUTOSCALE = "service/{id}/autoscale"
    fun autoscale(id: String) = "service/${enc(id)}/autoscale"

    const val PROJECT_SETTINGS = "project/{id}/settings"
    fun projectSettings(id: String) = "project/${enc(id)}/settings"
}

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
val servicePages: List<ServicePage> = listOf(
    ServicePage("Variables", Icons.Outlined.Tune, ServiceRoutes::variables),
    ServicePage("Domains", Icons.Outlined.Language, ServiceRoutes::domains) { it.domains.isNotEmpty() },
    ServicePage("Volumes", Icons.Outlined.Storage, ServiceRoutes::volumes),
    ServicePage("Scaling", Icons.Outlined.Refresh, ServiceRoutes::autoscale),
    ServicePage("Cron jobs", Icons.Outlined.Schedule, ServiceRoutes::cron),
    ServicePage("Firewall", Icons.Outlined.Lock, ServiceRoutes::firewall),
    ServicePage("Web firewall", Icons.Outlined.Security, ServiceRoutes::waf) { it.domains.isNotEmpty() },
)

/** The project's pages, in the order they're listed. */
val projectPages: List<ProjectPage> = listOf(
    ProjectPage("Settings", Icons.Outlined.Settings, ServiceRoutes::projectSettings),
)

/** Buttons in the top bar of a service's screen. */
fun serviceActions(@Suppress("UNUSED_PARAMETER") s: Service): @Composable RowScope.() -> Unit = {}

/** Buttons in the top bar of the Projects tab, such as New project. */
fun projectActions(): @Composable RowScope.() -> Unit = {}

/** The area's screens. */
fun NavGraphBuilder.servicesGraph() {
    composable(ServiceRoutes.VARIABLES) { VariablesScreen(it.arguments?.getString("id").orEmpty()) }
    composable(ServiceRoutes.DOMAINS) { DomainsScreen(it.arguments?.getString("id").orEmpty()) }
    composable(ServiceRoutes.VOLUMES) { ServiceVolumesScreen(it.arguments?.getString("id").orEmpty()) }
    composable(ServiceRoutes.AUTOSCALE) { AutoscaleScreen(it.arguments?.getString("id").orEmpty()) }
    composable(ServiceRoutes.CRON) { CronScreen(it.arguments?.getString("id").orEmpty()) }
    composable(ServiceRoutes.FIREWALL) { FirewallScreen(it.arguments?.getString("id").orEmpty()) }
    composable(ServiceRoutes.WAF) { WafScreen(it.arguments?.getString("id").orEmpty()) }
    composable(ServiceRoutes.PROJECT_SETTINGS) { ProjectSettingsScreen(it.arguments?.getString("id").orEmpty()) }
}
