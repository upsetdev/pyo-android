package dev.pyo.app.ui.vercel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import dev.pyo.app.data.VercelProject
import dev.pyo.app.ui.components.CountTag
import dev.pyo.app.ui.components.IconTile
import dev.pyo.app.ui.components.PyoGhostButton
import dev.pyo.app.ui.components.SecondaryButton
import dev.pyo.app.ui.components.Tag
import dev.pyo.app.ui.components.statusColor
import dev.pyo.app.ui.icons.Marks
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.theme.PyoFonts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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

    Screen(title = "Vercel", onBack = { nav.popBackStack() }, titleContent = { ReadOnlyTitle("Vercel") }) {
        when (val s = saved) {
            Saved.Loading -> item { Loading() }
            Saved.None -> item { ConnectSection(store) }
            is Saved.Set -> {
                item { MoveCard { nav.navigate(VercelRoutes.MOVE) } }
                item { ProjectsSection(s.token) }
                item { DisconnectButton(store) }
            }
        }
    }
}

/** A screen's title with "Read only" as a tag next to it. */
@Composable
private fun ReadOnlyTitle(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(8.dp))
        Tag("Read only")
    }
}

/** The way into moving Vercel projects to Pyo: one card with the Pyo mark. */
@Composable
private fun MoveCard(onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .drawBehind {
                drawRect(PyoColors.Card)
                drawRect(
                    Brush.radialGradient(
                        listOf(PyoColors.Blue.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(size.width, 0f),
                        radius = size.width,
                    ),
                )
            }
            .border(1.dp, PyoColors.Border, shape)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(Marks.Pyo, size = 36, tint = PyoColors.Text, background = Color.White.copy(alpha = 0.08f))
        Spacer(Modifier.width(12.dp))
        Text(
            "Move projects to Pyo",
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp, letterSpacing = (-0.3).sp),
            color = PyoColors.Text,
            modifier = Modifier.weight(1f),
        )
        Icon(Ph.CaretRight, contentDescription = null, tint = PyoColors.Muted, modifier = Modifier.size(14.dp))
    }
}

/** A Vercel project as a card, like a Pyo project's: mark, name, address, state, tags, last commit. */
@Composable
private fun VercelProjectCard(p: VercelProject, title: String, line: String?, onClick: (() -> Unit)? = null) {
    val state = statusFor(p.state)
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(PyoColors.Card)
            .border(1.dp, if (state == "failed") PyoColors.Red.copy(alpha = 0.3f) else PyoColors.Border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(if (p.gitHost == "github") Marks.GitHub else Ph.Cloud, size = 36)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
                    color = PyoColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!line.isNullOrBlank()) Text(
                    line,
                    fontFamily = PyoFonts.Mono,
                    fontSize = 12.sp,
                    color = PyoColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (p.state.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(8.dp))
                StatusDot(state, 7)
                Spacer(Modifier.width(6.dp))
                Text(
                    humanize(p.state),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state == "running") PyoColors.Muted else statusColor(state),
                    maxLines = 1,
                )
            }
        }
        val framework = p.frameworkName
        val branch = p.branch
        if (framework != null || branch != null) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (framework != null) Tag(framework)
                if (branch != null) Tag(branch, mono = true)
            }
        }
        val commit = p.commit
        val whenText = ago(p.deployedAt.takeIf { it > 0 } ?: p.updatedAt)
        if (commit != null || whenText.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    commit.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = PyoColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (whenText.isNotBlank()) Text(
                    whenText,
                    style = MaterialTheme.typography.bodySmall,
                    color = PyoColors.Muted,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 12.dp),
                )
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.height(20.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Projects", style = MaterialTheme.typography.labelMedium, color = PyoColors.Muted)
            if (projects.isNotEmpty()) CountTag(projects.size, Modifier.padding(start = 7.dp))
        }
        if (projects.isEmpty() && !loaded.loading) {
            Section { Empty("No projects", "Vercel shows the projects of the account this token belongs to.") }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                projects.forEach { p ->
                    VercelProjectCard(p, title = p.name, line = p.address) { nav.navigate(VercelRoutes.project(p.id, p.name)) }
                }
            }
        }
    }
}

@Composable
private fun DisconnectButton(store: VercelStore) {
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        PyoGhostButton(onClick = { scope.launch { store.clear() } }) {
            Text("Disconnect Vercel", color = PyoColors.Red)
        }
    }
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
    // The card on top. Without it the page still lists the deployments.
    val project: Remote<VercelProject?> = rememberRemote("project", id) {
        val token = store.current() ?: return@rememberRemote null
        try {
            VercelApi(token).project(id)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    Screen(title = name.ifBlank { "Project" }, onBack = { nav.popBackStack() }, titleContent = { ReadOnlyTitle(name.ifBlank { "Project" }) }) {
        project.value?.let { p ->
            val address = p.address
            item { VercelProjectCard(p, title = address ?: p.name, line = p.repo) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (address != null) SecondaryButton(onClick = { uri.openUri("https://$address") }, modifier = Modifier.weight(1f)) {
                        Icon(Ph.ArrowUpRight, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open site")
                    }
                    SecondaryButton(onClick = { nav.navigate(VercelRoutes.MOVE) }, modifier = Modifier.weight(1f)) {
                        Icon(Marks.Pyo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Move to Pyo")
                    }
                }
            }
        }
        if (loaded.loading && loaded.value == null) item { Loading() }
        loaded.error?.let { item { Notice(it) } }
        val list = loaded.value.orEmpty()
        if (list.isEmpty() && !loaded.loading && loaded.error == null) item {
            Empty("No deployments yet")
        }
        if (list.isNotEmpty()) item {
            Section("Deployments", count = list.size) {
                list.forEachIndexed { i, d ->
                    val state = statusFor(d.state)
                    ListRow(
                        title = d.title,
                        tags = listOfNotNull(
                            humanize(d.state).takeIf { it.isNotBlank() }?.let {
                                it to when (state) {
                                    "running" -> Tone.Success
                                    "failed" -> Tone.Danger
                                    else -> Tone.Neutral
                                }
                            },
                            if (d.target == "production") "Production" to Tone.Info else "Preview" to Tone.Neutral,
                            d.branch?.let { it to Tone.Neutral },
                        ),
                        leading = { StatusDot(state) },
                        trailing = {
                            val whenText = ago(d.created)
                            if (whenText.isNotBlank()) Text(whenText, style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
                        },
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
