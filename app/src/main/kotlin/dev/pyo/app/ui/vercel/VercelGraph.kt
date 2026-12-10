package dev.pyo.app.ui.vercel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.data.PyoException
import dev.pyo.app.data.VercelApi
import dev.pyo.app.data.VercelStore
import dev.pyo.app.ui.components.PyoButton
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.Tone
import dev.pyo.app.ui.components.Loading
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.Notice
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.ago
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.databases.DbField
import dev.pyo.app.ui.databases.Remote
import dev.pyo.app.ui.databases.rememberRemote
import dev.pyo.app.ui.enc
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// Vercel, read only: projects and their recent deployments. The token is
// kept on this phone and sent only to api.vercel.com. Pyo never sees it.
// Move to Pyo is in MoveToPyo.kt.

object VercelRoutes {
    const val HOME = "vercel"
    const val MOVE = "vercel/move"
    const val PROJECT = "vercel/project/{id}/{name}"
    fun project(id: String, name: String) = "vercel/project/${enc(id)}/${enc(name)}"
}

fun NavGraphBuilder.vercelGraph() {
    composable(VercelRoutes.HOME) { VercelScreen() }
    composable(VercelRoutes.MOVE) { MoveToPyoScreen() }
    composable(VercelRoutes.PROJECT) {
        VercelProjectScreen(
            id = it.arguments?.getString("id").orEmpty(),
            name = it.arguments?.getString("name").orEmpty(),
        )
    }
}

private sealed interface Saved {
    data object Loading : Saved
    data object None : Saved
    data class Set(val token: String) : Saved
}

@Composable
private fun VercelScreen() {
    val nav = LocalNav.current
    val context = LocalContext.current
    val store = remember { VercelStore(context.applicationContext) }
    val saved by store.token.map { if (it == null) Saved.None else Saved.Set(it) }.collectAsState(initial = Saved.Loading)

    Screen(title = "Vercel", subtitle = "Read only", onBack = { nav.popBackStack() }) {
        when (val s = saved) {
            Saved.Loading -> item { Loading() }
            Saved.None -> item { ConnectSection(store) }
            is Saved.Set -> {
                item {
                    Section("Move to Pyo") {
                        ListRow(
                            title = "Import Vercel projects into Pyo",
                            subtitle = "Pick projects, services and databases. Vercel stays as it is.",
                            chevron = true,
                            divider = false,
                            onClick = { nav.navigate(VercelRoutes.MOVE) },
                        )
                    }
                }
                item { ProjectsSection(s.token) }
                item { DisconnectButton(store) }
            }
        }
    }
}

@Composable
private fun ConnectSection(store: VercelStore) {
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Section("Connect") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Create a token in your Vercel account settings, under Tokens. This app reads your projects and deployments. It can't change them.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
            )
            DbField("Token", token, { token = it.trim(); error = null }, secret = true)
            error?.let { Notice(it) }
            PyoButton(
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            VercelApi(token).projects()
                            store.save(token)
                        } catch (e: PyoException) {
                            error = e.message
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = token.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (busy) "Checking…" else "Connect") }
        }
    }
}

@Composable
private fun ProjectsSection(token: String) {
    val nav = LocalNav.current
    val loaded = rememberRemote(token) { VercelApi(token).projects() }
    if (loaded.loading && loaded.value == null) {
        Loading()
        return
    }
    loaded.error?.let { Notice(it) }
    val projects = loaded.value.orEmpty().sortedBy { it.name.lowercase() }
    Section("Projects") {
        if (projects.isEmpty() && !loaded.loading) Empty("No projects", "Vercel shows the projects of the account this token belongs to.")
        projects.forEachIndexed { i, p ->
            ListRow(
                title = p.name,
                tags = listOfNotNull(p.framework?.let { humanize(it) }, ago(p.updatedAt).takeIf { it.isNotBlank() }?.let { "Updated $it" })
                    .filter { it.isNotBlank() }.map { it to Tone.Neutral }.ifEmpty { null }
                    .ifBlank { null },
                chevron = true,
                divider = i < projects.lastIndex,
                onClick = { nav.navigate(VercelRoutes.project(p.id, p.name)) },
            )
        }
    }
}

@Composable
private fun DisconnectButton(store: VercelStore) {
    val scope = rememberCoroutineScope()
    PyoButton(
        onClick = { scope.launch { store.clear() } },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Disconnect Vercel") }
}

@Composable
private fun VercelProjectScreen(id: String, name: String) {
    val nav = LocalNav.current
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val store = remember { VercelStore(context.applicationContext) }
    val loaded: Remote<List<dev.pyo.app.data.VercelDeployment>> = rememberRemote(id) {
        val token = store.current() ?: throw PyoException("Connect Vercel first.")
        VercelApi(token).deployments(id)
    }

    Screen(title = name.ifBlank { "Project" }, subtitle = "Read only", onBack = { nav.popBackStack() }) {
        if (loaded.loading && loaded.value == null) item { Loading() }
        loaded.error?.let { item { Notice(it) } }
        val list = loaded.value.orEmpty()
        if (list.isEmpty() && !loaded.loading && loaded.error == null) item {
            Empty("No deployments yet")
        }
        if (list.isNotEmpty()) item {
            Section("Recent deployments") {
                list.forEachIndexed { i, d ->
                    ListRow(
                        title = d.title,
                        tags = listOfNotNull(humanize(d.state), d.target?.let { humanize(it) }, ago(d.created).takeIf { it.isNotBlank() })
                            .filter { it.isNotBlank() }.map { it to Tone.Neutral }.ifEmpty { null },
                        leading = { StatusDot(statusFor(d.state)) },
                        chevron = d.url != null,
                        divider = i < list.lastIndex,
                        onClick = d.url?.let { url -> { uri.openUri("https://$url") } },
                    )
                }
            }
        }
    }
}

/** Vercel's deployment states as the app's status colors. */
private fun statusFor(state: String): String = when (state.uppercase()) {
    "READY" -> "running"
    "ERROR" -> "failed"
    "CANCELED", "DELETED" -> "stopped"
    else -> "pending"
}
