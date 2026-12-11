package dev.pyo.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.data.ActivityEvent
import dev.pyo.app.data.Deployment
import dev.pyo.app.data.Project
import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.Service
import dev.pyo.app.data.Snapshot
import dev.pyo.app.ui.Routes
import dev.pyo.app.ui.analytics.AnalyticsResponse
import dev.pyo.app.ui.analytics.change
import dev.pyo.app.ui.analytics.ms
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.CountTag
import dev.pyo.app.ui.components.Tone
import dev.pyo.app.ui.components.Loading
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.TeamSwitcher
import dev.pyo.app.ui.components.ago
import dev.pyo.app.ui.components.deployTitle
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.plural
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.str
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.databases.Remote
import dev.pyo.app.ui.databases.rememberLive
import dev.pyo.app.ui.icons.Marks
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.services.compact
import dev.pyo.app.ui.theme.PyoColors
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

private val BrokenStatuses = setOf("failed", "degraded")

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
    val projects = snap.projects.filter { it.teamId == team }.sortedByDescending { it.updatedAt }
    val broken = services.filter { it.status in BrokenStatuses }
    val clusterIds = snap.clusters.filter { it.teamId == team }.map { it.id }.toSet()
    val servers = snap.servers.filter { it.clusterId in clusterIds }
    val online = servers.count { it.status == "ready" }
    val deployments = snap.deployments.filter { it.teamId == team }
    val dayStart = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val today = deployments.filter { it.createdAt >= dayStart }
    val failedToday = today.filter { it.status == "failed" }
    val lastDeploy = deployments.maxByOrNull { it.createdAt }
    val sites = services.filter { it.domains.isNotEmpty() }
    val traffic = if (sites.isEmpty()) null else homeTraffic(team)
    var grid by rememberSaveable { mutableStateOf(true) }

    Screen(title = "", titleContent = { TeamSwitcher() }) {
        item {
            Hero(
                services = services.size,
                broken = broken.size,
                failedToday = failedToday.size,
                projects = projects.size,
                servers = servers.size,
                online = online,
                deploysToday = today.size,
                lastDeploy = lastDeploy?.createdAt,
            )
        }
        if (traffic != null) item {
            Section("Traffic today") {
                val a = traffic.value
                when {
                    a == null && traffic.error != null -> TrafficUnavailable()
                    a == null -> TrafficLoading()
                    a.summary.requests <= 0 -> TrafficEmpty()
                    else -> TrafficToday(a)
                }
            }
        }
        if (broken.isNotEmpty() || failedToday.isNotEmpty()) item {
            Attention(snap, broken, failedToday)
        }
        item {
            ProjectsSection(
                snap = snap,
                projects = projects,
                grid = grid,
                onGrid = { grid = it },
                onOpen = { nav.navigate(Routes.project(it)) },
            )
        }
    }
}

/** GET /observability for the last day, refreshed while Home is open. */
@Composable
private fun homeTraffic(team: String): Remote<AnalyticsResponse> {
    val session = LocalSession.current
    return rememberLive(60_000, "home-traffic|$team") {
        PyoJson.decodeFromJsonElement(
            AnalyticsResponse.serializer(),
            session.api.get("/observability", mapOf("team" to team, "range" to "24h")),
        )
    }
}

// ── Status hero ─────────────────────────────────────────────────────────

@Composable
private fun Hero(
    services: Int,
    broken: Int,
    failedToday: Int,
    projects: Int,
    servers: Int,
    online: Int,
    deploysToday: Int,
    lastDeploy: Long?,
) {
    val anyBad = broken > 0 || failedToday > 0
    val status = when {
        services == 0 -> "unknown"
        anyBad -> "failed"
        else -> "running"
    }
    val headline = when {
        services == 0 -> "Nothing deployed yet"
        anyBad -> "Needs attention"
        else -> "Everything's running"
    }
    val title = when {
        services == 0 -> "No services\nyet"
        broken == 1 -> "1 service\nneeds attention"
        broken > 1 -> "$broken services\nneed attention"
        failedToday == 1 -> "1 deploy\nfailed today"
        failedToday > 1 -> "$failedToday deploys\nfailed today"
        services == 1 -> "1 service,\nall healthy"
        else -> "$services services,\nall healthy"
    }
    val sub = buildList {
        if (projects > 0) add(plural(projects, "project"))
        if (servers > 0) add(if (online == servers) "${plural(servers, "server")} online" else "$online of $servers servers online")
    }
    val shape = RoundedCornerShape(16.dp)

    Column(
        Modifier.fillMaxWidth().clip(shape).drawBehind {
            drawRect(PyoColors.Card)
            drawRect(
                Brush.radialGradient(
                    listOf(PyoColors.Blue.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width, 0f),
                    radius = size.width * 1.2f,
                ),
            )
        }.padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = if (services > 0) 0.dp else 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(status)
            Spacer(Modifier.width(8.dp))
            Text(headline, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(5.dp))
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp, letterSpacing = (-0.6).sp)
        if (sub.isNotEmpty()) {
            Row(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sub.forEach { part ->
                    Box(
                        Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(part, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                    }
                }
            }
        }
        if (services > 0) {
            HorizontalDivider(Modifier.padding(top = 15.dp), color = PyoColors.Border, thickness = 1.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HeroNum(deploysToday.toString(), "deploy${if (deploysToday == 1) "" else "s"} today", false, 0)
                HeroDivider()
                HeroNum(failedToday.toString(), "failed deploy${if (failedToday == 1) "" else "s"}", failedToday > 0, 12)
                HeroDivider()
                HeroNum(lastDeploy?.let { ago(it).removeSuffix(" ago") } ?: "—", "since last deploy", false, 12)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.HeroNum(value: String, label: String, bad: Boolean, start: Int) {
    Column(Modifier.weight(1f).padding(start = start.dp, top = 6.dp, bottom = 8.dp)) {
        Text(
            value,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (bad) PyoColors.Red else PyoColors.Text,
        )
        Text(
            label,
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (bad) PyoColors.Red.copy(alpha = 0.85f) else PyoColors.Muted,
        )
    }
}

@Composable
private fun HeroDivider() {
    Box(Modifier.width(1.dp).height(30.dp).background(PyoColors.Border))
}

// ── Traffic today ───────────────────────────────────────────────────────

@Composable
private fun TrafficToday(a: AnalyticsResponse) {
    val s = a.summary
    val delta = change(s.estimatedVisitors, a.previous.estimatedVisitors)
    val stats = listOf(
        compact(s.requests.toLong()) to "requests",
        errorRate(s.errorRate) to "errors",
        ms(s.latency.p95) to "p95",
    )
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            compact(s.estimatedVisitors.toLong()),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 26.sp,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                        )
                        Text(" visitors", fontSize = 12.sp, color = PyoColors.Muted, modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Text("vs. yesterday", fontSize = 11.5.sp, color = PyoColors.Muted)
                }
                if (delta != null) TrafficDelta(delta)
            }
            TrafficArea(a.series.map { it.visitors }, Modifier.fillMaxWidth().padding(top = 9.dp).height(58.dp))
        }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = PyoColors.Border, thickness = 1.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            stats.forEachIndexed { i, (value, label) ->
                if (i > 0) Box(Modifier.width(1.dp).height(28.dp).background(PyoColors.Border))
                Column(Modifier.weight(1f).padding(start = if (i == 0) 14.dp else 12.dp, end = 8.dp, top = 8.dp, bottom = 10.dp)) {
                    Text(value, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(label, fontSize = 10.5.sp, color = PyoColors.Muted, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TrafficDelta(c: Double) {
    val flat = abs(c) < 0.005
    val (bg, fg) = when {
        flat -> PyoColors.Secondary to PyoColors.Muted
        c > 0 -> PyoColors.Green.copy(alpha = 0.12f) to PyoColors.Green
        else -> PyoColors.Red.copy(alpha = 0.12f) to PyoColors.Red
    }
    Row(
        Modifier.padding(top = 3.dp).clip(CircleShape).background(bg).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!flat) Icon(if (c > 0) Ph.ArrowUpRight else Ph.ArrowDownRight, null, Modifier.size(10.dp), tint = fg)
        Text(
            "%.0f%%".format(abs(c) * 100),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            modifier = if (flat) Modifier else Modifier.padding(start = 3.dp),
        )
    }
}

/** The chosen figure over the range: a line with a soft fill under it. */
@Composable
private fun TrafficArea(values: List<Double>, modifier: Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val max = values.max().coerceAtLeast(1.0)
        val pad = 2.dp.toPx()
        fun pt(i: Int) = Offset(
            i / (values.size - 1f) * size.width,
            size.height - pad - (values[i] / max).toFloat() * (size.height - pad * 2),
        )
        val line = Path().apply {
            values.indices.forEach { i -> val o = pt(i); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(PyoColors.Blue.copy(alpha = 0.30f), PyoColors.Blue.copy(alpha = 0f))))
        drawPath(line, PyoColors.Blue, style = Stroke(1.8.dp.toPx(), join = StrokeJoin.Round))
    }
}

@Composable
private fun TrafficLoading() {
    Box(Modifier.fillMaxWidth().height(194.dp), contentAlignment = Alignment.Center) { Loading() }
}

@Composable
private fun TrafficEmpty() {
    Column(Modifier.padding(14.dp)) {
        Text("No traffic in the last 24 hours", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
        Text(
            "Requests show here once a service with a domain gets visitors.",
            style = MaterialTheme.typography.bodySmall,
            color = PyoColors.Muted,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun TrafficUnavailable() {
    Column(Modifier.padding(14.dp)) {
        Text("Couldn't load traffic", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
        Text(
            "It'll try again in a minute.",
            style = MaterialTheme.typography.bodySmall,
            color = PyoColors.Muted,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

private fun errorRate(v: Double): String = if (v <= 0) "0%" else "%.2f%%".format(v * 100)

// ── Needs attention ─────────────────────────────────────────────────────

private data class AttentionItem(
    val title: String,
    val tags: List<Pair<String, Tone>>,
    val status: String,
    val at: Long?,
    val open: () -> Unit,
)

@Composable
private fun Attention(snap: Snapshot, broken: List<Service>, failed: List<Deployment>) {
    val nav = LocalNav.current
    val brokenIds = broken.map { it.id }.toSet()
    val items = buildList {
        broken.forEach { s ->
            add(
                AttentionItem(
                    title = s.name.ifBlank { "Service" },
                    tags = listOfNotNull(
                        humanize(s.status).takeIf { it.isNotBlank() }?.let { it to toneForStatus(s.status) },
                        snap.project(s.projectId)?.name?.takeIf { it.isNotBlank() }?.let { it to Tone.Neutral },
                    ),
                    status = s.status,
                    at = null,
                    open = { nav.navigate(Routes.service(s.id)) },
                ),
            )
        }
        failed.filter { it.serviceId !in brokenIds }.forEach { d ->
            add(
                AttentionItem(
                    title = snap.service(d.serviceId)?.name ?: "Deploy",
                    tags = listOf("Deploy failed" to Tone.Danger, "Last version still live" to Tone.Neutral),
                    status = "failed",
                    at = d.createdAt,
                    open = { nav.navigate(Routes.deployment(d.id)) },
                ),
            )
        }
    }
    Section("Needs attention") {
        items.forEachIndexed { i, item ->
            val at = item.at
            ListRow(
                title = item.title,
                tags = item.tags.ifEmpty { null },
                leading = { StatusDot(item.status) },
                trailing = {
                    if (at != null) Text(ago(at), style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
                },
                chevron = true,
                divider = i < items.lastIndex,
                onClick = item.open,
            )
        }
    }
}

// ── Projects ────────────────────────────────────────────────────────────

@Composable
private fun ProjectsSection(
    snap: Snapshot,
    projects: List<Project>,
    grid: Boolean,
    onGrid: (Boolean) -> Unit,
    onOpen: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 24.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Projects", style = MaterialTheme.typography.labelMedium, color = PyoColors.Muted)
            if (projects.isNotEmpty()) CountTag(projects.size, Modifier.padding(start = 7.dp))
            Spacer(Modifier.weight(1f))
            ViewToggle(grid, onGrid)
        }
        Spacer(Modifier.height(8.dp))
        when {
            projects.isEmpty() -> Section { Empty("No projects yet", "Create one in the dashboard.") }
            grid -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                projects.chunked(2).forEach { pair ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        pair.forEach { p ->
                            ProjectCard(snap, p, Modifier.weight(1f).fillMaxHeight()) { onOpen(p.id) }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            else -> Section {
                projects.forEachIndexed { i, p ->
                    ProjectListRow(snap, p, divider = i < projects.lastIndex) { onOpen(p.id) }
                }
            }
        }
    }
}

@Composable
private fun ProjectCard(snap: Snapshot, p: Project, modifier: Modifier, onClick: () -> Unit) {
    val services = snap.servicesOf(p.id)
    val bad = services.count { it.status in BrokenStatuses }
    val latest = services.mapNotNull { s -> snap.deploymentsOf(s.id).firstOrNull() }.maxByOrNull { it.createdAt }
    val whenText = latest?.let { ago(it.createdAt) } ?: ago(p.updatedAt)
    val shape = RoundedCornerShape(16.dp)
    val edge = if (bad > 0) PyoColors.Red.copy(alpha = 0.3f) else PyoColors.Border

    Column(
        modifier.heightIn(min = 136.dp).clip(shape).background(PyoColors.Card).border(1.dp, edge, shape)
            .clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ProjectMark(services)
                Spacer(Modifier.weight(1f))
                StatusDot(if (bad > 0) "failed" else "running", 7)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                p.name,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(plural(services.size, "service"), fontSize = 12.sp, color = PyoColors.Muted, maxLines = 1)
        }
        Column {
            HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StatusDot(if (bad > 0) "failed" else "running", 6)
                Text(
                    if (bad > 0) "$bad failed" else "All running",
                    fontSize = 11.sp,
                    color = PyoColors.Muted,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp),
                )
                Spacer(Modifier.weight(1f))
                if (whenText.isNotEmpty()) Text(
                    whenText,
                    fontSize = 11.sp,
                    color = PyoColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProjectListRow(snap: Snapshot, p: Project, divider: Boolean, onClick: () -> Unit) {
    val services = snap.servicesOf(p.id)
    val bad = services.count { it.status in BrokenStatuses }
    val latest = services.mapNotNull { s -> snap.deploymentsOf(s.id).firstOrNull() }.maxByOrNull { it.createdAt }
    val whenText = latest?.let { ago(it.createdAt) } ?: ago(p.updatedAt)
    ListRow(
        title = p.name,
        tags = listOf(
            (if (bad > 0) "$bad failed" else "All running") to (if (bad > 0) Tone.Danger else Tone.Neutral),
            plural(services.size, "service") to Tone.Neutral,
        ),
        leading = { ProjectMark(services, 32) },
        trailing = if (whenText.isEmpty()) null else ({ Text(whenText, style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted) }),
        chevron = true,
        divider = divider,
        onClick = onClick,
    )
}

/** What a project is built from decides its mark: GitHub, a registry image,
 *  an uploaded folder, or the project mark when they're mixed. */
@Composable
private fun ProjectMark(services: List<Service>, size: Int = 36) {
    val kinds = services.mapNotNull { it.source.str("type") }.distinct()
    val icon = when {
        kinds.size == 1 && kinds[0] == "git" -> Marks.GitHub
        kinds.size == 1 && kinds[0] == "image" -> Ph.Package
        kinds.size == 1 && kinds[0] == "upload" -> Ph.Folder
        else -> Marks.Project
    }
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(8.dp)).background(PyoColors.Accent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size((size * 0.55f).dp), tint = PyoColors.Muted)
    }
}

/** Grid or list, as the header's two small buttons. */
@Composable
private fun ViewToggle(grid: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(8.dp)).background(PyoColors.Accent).padding(2.dp)) {
        ViewToggleItem(Ph.SquaresFour, "Grid view", grid) { onChange(true) }
        Spacer(Modifier.width(2.dp))
        ViewToggleItem(Ph.ListBullets, "List view", !grid) { onChange(false) }
    }
}

@Composable
private fun ViewToggleItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 27.dp, height = 25.dp).clip(RoundedCornerShape(6.dp))
            .background(if (on) PyoColors.CardRaised else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(15.dp), tint = if (on) PyoColors.Text else PyoColors.Muted)
    }
}

// ── Deployment and activity rows, shared with other screens ─────────────

/** The tag tone a status word takes. */
private fun toneForStatus(status: String): Tone = when (status.lowercase()) {
    "running", "ready", "succeeded", "active", "issued", "success", "healthy", "connected", "ok" -> Tone.Success
    "failed", "error", "unreachable", "not_ready", "failure", "degraded" -> Tone.Danger
    else -> Tone.Neutral
}

/** A deployment in a list: its service, status, revision and when. */
@Composable
fun DeploymentRow(snap: Snapshot, d: Deployment, divider: Boolean = true, showService: Boolean = true) {
    val nav = LocalNav.current
    val service = snap.service(d.serviceId)
    val tags = listOfNotNull(
        humanize(d.status).takeIf { it.isNotBlank() }?.let { it to toneForStatus(d.status) },
        d.revisionLabel.ifBlank { d.revision.take(7) }.ifBlank { null }?.let { it to Tone.Neutral },
        humanize(d.trigger).takeIf { it.isNotBlank() }?.let { it to Tone.Neutral },
    ).ifEmpty { null }
    ListRow(
        title = if (showService) service?.name ?: "Deleted service" else deployTitle(d),
        tags = tags,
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
        tags = listOf(e.actor.name, ago(e.at)).filter { it.isNotBlank() }.map { it to Tone.Neutral }.ifEmpty { null },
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
