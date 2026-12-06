package dev.pyo.app.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import dev.pyo.app.data.PyoException
import dev.pyo.app.data.PyoJson
import dev.pyo.app.ui.Routes
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.Footnote
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.Loading
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.Notice
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.TeamSwitcher
import dev.pyo.app.ui.components.date
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.components.time
import dev.pyo.app.ui.databases.ChoiceDialog
import dev.pyo.app.ui.databases.Remote
import dev.pyo.app.ui.databases.rememberLive
import dev.pyo.app.ui.enc
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.services.compact
import dev.pyo.app.ui.theme.PyoColors
import dev.pyo.app.ui.theme.PyoFonts
import kotlinx.serialization.Serializable

// Website traffic, as the dashboard's Analytics page shows it
// (pyo dash/src/routes/_app/$team/observability/analytics.tsx), from
// GET /observability: visitors, page views, requests and p95 with their
// change against the period before, the chosen one over time, status codes,
// and the top paths, errors, referrers, locations, browsers, systems and
// devices. For the team's websites, one project's, or one service's.

@Serializable
data class AnalyticsLatency(val p50: Double = 0.0, val p95: Double = 0.0, val p99: Double = 0.0)

@Serializable
data class StatusCount(val code: String = "", val count: Double = 0.0)

@Serializable
data class PathCount(val path: String = "", val requests: Double = 0.0)

@Serializable
data class ErrorPath(val host: String = "", val path: String = "", val errors: Double = 0.0)

@Serializable
data class LabelViews(val label: String = "", val views: Double = 0.0)

@Serializable
data class SourceViews(val source: String = "", val views: Double = 0.0)

@Serializable
data class CountryCount(val code: String = "", val requests: Double = 0.0)

@Serializable
data class PageViews(val host: String = "", val url: String = "", val path: String = "", val views: Double = 0.0)

@Serializable
data class AnalyticsSummary(
    val requests: Double = 0.0,
    val estimatedVisitors: Double = 0.0,
    val pageviews: Double = 0.0,
    val bandwidthMb: Double = 0.0,
    val errorRate: Double = 0.0,
    val latency: AnalyticsLatency = AnalyticsLatency(),
    val statusCodes: List<StatusCount> = emptyList(),
    val topPaths: List<PathCount> = emptyList(),
    val errorPaths: List<ErrorPath> = emptyList(),
    val operatingSystems: List<LabelViews> = emptyList(),
    val referrers: List<SourceViews> = emptyList(),
    val countries: List<CountryCount> = emptyList(),
    val pages: List<PageViews> = emptyList(),
    val devices: List<LabelViews> = emptyList(),
    val browsers: List<LabelViews> = emptyList(),
)

@Serializable
data class AnalyticsPoint(
    val at: Long = 0,
    val requests: Double = 0.0,
    val pageviews: Double = 0.0,
    val visitors: Double = 0.0,
    val errors: Double = 0.0,
    val p95: Double = 0.0,
)

@Serializable
data class AnalyticsPrevious(
    val requests: Double = 0.0,
    val estimatedVisitors: Double = 0.0,
    val pageviews: Double = 0.0,
    val errorRate: Double = 0.0,
    val latency: AnalyticsLatency? = null,
)

@Serializable
data class AnalyticsResponse(
    val summary: AnalyticsSummary = AnalyticsSummary(),
    val series: List<AnalyticsPoint> = emptyList(),
    val previous: AnalyticsPrevious = AnalyticsPrevious(),
)

object AnalyticsRoutes {
    const val TAB = Routes.ANALYTICS
    const val SERVICE = "analytics/service/{id}"
    fun service(id: String) = "analytics/service/${enc(id)}"
}

fun NavGraphBuilder.analyticsGraph() {
    composable(AnalyticsRoutes.TAB) { AnalyticsScreen(serviceId = null) }
    composable(AnalyticsRoutes.SERVICE) { AnalyticsScreen(serviceId = it.arguments?.getString("id").orEmpty()) }
}

/** The change against the period before, or null when there's nothing to compare. */
fun change(now: Double, before: Double): Double? = if (before > 0) (now - before) / before else null

/** "120 ms" or "1.2 s". */
fun ms(v: Double): String = if (v >= 1000) "%.1f s".format(v / 1000) else "${v.toLong()} ms"

/** A country code as its flag ("DE" → 🇩🇪); unknown codes stay text. */
fun flag(code: String): String =
    if (code.length == 2 && code.all { it in 'A'..'Z' }) code.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("") else "🌐"

private data class Metric(val id: String, val name: String, val value: String, val change: Double?, val lowerIsBetter: Boolean, val values: List<Double>, val fmt: (Double) -> String)

@Composable
private fun AnalyticsScreen(serviceId: String?) {
    val nav = LocalNav.current
    val session = LocalSession.current
    val snap = snapshot()
    val team = teamId()
    val service = serviceId?.let { snap.service(it) }
    var range by rememberSaveable { mutableStateOf(if (serviceId != null) "24h" else "7d") }
    var project by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val projects = snap.projects.filter { it.teamId == team }.sortedBy { it.name.lowercase() }
    val sites = snap.services.filter { it.teamId == team && it.domains.isNotEmpty() }

    val key = listOf(team, range, project, serviceId).joinToString("|")
    val chosen = project
    val loaded: Remote<AnalyticsResponse> = rememberLive(30_000, key) {
        val q = buildMap<String, String?> {
            put("team", team)
            put("range", range)
            if (serviceId != null) put("service", serviceId) else if (chosen != null) put("project", chosen)
        }
        PyoJson.decodeFromJsonElement(AnalyticsResponse.serializer(), session.api.get("/observability", q))
    }

    Screen(
        title = if (serviceId != null) "Analytics" else "",
        subtitle = service?.name,
        onBack = if (serviceId != null) ({ nav.popBackStack() }) else null,
        titleContent = if (serviceId == null) ({ TeamSwitcher() }) else null,
    ) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("1h" to "1 hour", "24h" to "24 hours", "7d" to "7 days", "30d" to "30 days").forEach { (v, label) ->
                    Chip(label, v == range) { range = v }
                }
                if (serviceId == null && projects.size > 1) {
                    Chip(projects.firstOrNull { it.id == project }?.name ?: "All projects", project != null, caret = true) { picking = true }
                }
            }
        }
        val a = loaded.value
        val err = loaded.error
        when {
            serviceId == null && sites.isEmpty() -> item {
                Section { Empty("No websites to analyze yet", "Add a domain to a service. Its visitors show here.") }
            }
            a == null && err != null -> item {
                Notice(if (err.contains("store", ignoreCase = true) || err.contains("503")) "This Pyo doesn't store traffic. Turn on observability in the dashboard to see it here." else err)
            }
            a == null -> item { Box(Modifier.fillMaxWidth().height(320.dp)) { Loading() } }
            a.summary.requests <= 0 -> item {
                Section { Empty("No traffic in this range yet", "Requests show here within two minutes.") }
            }
            else -> {
                if (err != null) item { Notice(err, PyoColors.Amber) }
                analyticsBody(a)
            }
        }
    }
    if (picking) ChoiceDialog(
        title = "Project",
        options = listOf("all" to "All projects") + projects.map { it.id to it.name },
        selected = project ?: "all",
        onPick = { project = it.takeIf { v -> v != "all" }; picking = false },
        onDismiss = { picking = false },
    )
}

@Composable
private fun Chip(label: String, on: Boolean, caret: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(if (on) PyoColors.Blue.copy(alpha = 0.15f) else PyoColors.Card)
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) PyoColors.Info else PyoColors.Muted, maxLines = 1)
        if (caret) Icon(Ph.CaretUpDown, null, Modifier.padding(start = 4.dp).size(11.dp), tint = if (on) PyoColors.Info else PyoColors.Muted)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.analyticsBody(a: AnalyticsResponse) {
    val s = a.summary
    val p = a.previous
    val metrics = listOf(
        Metric("visitors", "Visitors", compact(s.estimatedVisitors.toLong()), change(s.estimatedVisitors, p.estimatedVisitors), false, a.series.map { it.visitors }) { compact(it.toLong()) },
        Metric("pageviews", "Page views", compact(s.pageviews.toLong()), change(s.pageviews, p.pageviews), false, a.series.map { it.pageviews }) { compact(it.toLong()) },
        Metric("requests", "Requests", compact(s.requests.toLong()), change(s.requests, p.requests), false, a.series.map { it.requests }) { compact(it.toLong()) },
        Metric("p95", "p95", ms(s.latency.p95), change(s.latency.p95, p.latency?.p95 ?: 0.0), true, a.series.map { it.p95 }, ::ms),
    )
    item {
        var selected by rememberSaveable { mutableStateOf("visitors") }
        val current = metrics.first { it.id == selected }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PyoColors.Card)) {
            metrics.chunked(2).forEachIndexed { r, pair ->
                Row(Modifier.fillMaxWidth()) {
                    pair.forEach { m -> MetricTab(m, m.id == selected, Modifier.weight(1f)) { selected = m.id } }
                }
                if (r == 0) HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
            }
            HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
            Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
                AreaChart(current.values)
                if (a.series.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    val first = a.series.first().at
                    val last = a.series.last().at
                    val sameDay = last - first < 86_400_000
                    Text(if (sameDay) time(first).dropLast(3) else date(first), fontSize = 11.sp, color = PyoColors.Faint)
                    Spacer(Modifier.weight(1f))
                    Text("${current.name}: peak ${current.fmt(current.values.maxOrNull() ?: 0.0)}", fontSize = 11.sp, color = PyoColors.Faint)
                    Spacer(Modifier.weight(1f))
                    Text(if (sameDay) time(last).dropLast(3) else date(last), fontSize = 11.sp, color = PyoColors.Faint)
                }
            }
            StatusBar(s.statusCodes)
        }
    }
    item { Footnote("Visitors are estimated from address and browser per day, not exact people. Changes compare with the period before.") }

    val paths = s.pages.groupBy { it.path }.map { (path, list) -> path to list.sumOf { it.views } }.sortedByDescending { it.second }
    topList("Paths", "Views", paths.map { Bar(it.first, it.second, mono = true) })
    topList("Errors", "5xx", s.errorPaths.sortedByDescending { it.errors }.map { Bar(it.path, it.errors, sub = it.host, mono = true, bad = true) })
    topList("Referrers", "Views", s.referrers.map { Bar(it.source.ifBlank { "Direct" }, it.views) })
    topList("Locations", "Requests", s.countries.map { Bar("${flag(it.code)}  ${countryName(it.code)}", it.requests) })
    topList("Browsers", "Views", s.browsers.map { Bar(it.label, it.views) })
    topList("Operating systems", "Views", s.operatingSystems.map { Bar(it.label, it.views) })
    topList("Devices", "Views", s.devices.map { Bar(it.label, it.views) })
}

private fun countryName(code: String): String =
    if (code == "??" || code.isBlank()) "Unknown" else java.util.Locale("", code).displayCountry.ifBlank { code }

@Composable
private fun MetricTab(m: Metric, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.background(if (on) PyoColors.Accent.copy(alpha = 0.5f) else Color.Transparent).clickable(onClick = onClick)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(m.name, style = MaterialTheme.typography.labelMedium, color = PyoColors.Muted)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text(m.value, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, maxLines = 1)
                m.change?.let { ChangeBadge(it, m.lowerIsBetter) }
            }
        }
        if (on) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(PyoColors.Text))
    }
}

@Composable
private fun ChangeBadge(c: Double, lowerIsBetter: Boolean) {
    val flat = kotlin.math.abs(c) < 0.005
    val good = if (lowerIsBetter) c <= 0 else c >= 0
    val (bg, fg) = when {
        flat -> PyoColors.Secondary to PyoColors.Muted
        good -> PyoColors.Green.copy(alpha = 0.12f) to PyoColors.Green
        else -> PyoColors.Red.copy(alpha = 0.12f) to PyoColors.Red
    }
    Row(
        Modifier.padding(start = 8.dp).clip(CircleShape).background(bg).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!flat) Icon(if (c > 0) Ph.ArrowUpRight else Ph.ArrowDownRight, null, Modifier.size(10.dp), tint = fg)
        Text("%.0f%%".format(kotlin.math.abs(c * 100)), fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fg)
    }
}

/** The chosen figure over the range: a line with a soft fill under it. */
@Composable
private fun AreaChart(values: List<Double>) {
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val grid = PyoColors.Border
        for (i in 0..3) {
            val y = size.height * i / 3f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        if (values.size < 2) return@Canvas
        val max = values.max().coerceAtLeast(1.0)
        val pad = 2.dp.toPx()
        fun pt(i: Int) = Offset(i / (values.size - 1f) * size.width, (size.height - pad - (values[i] / max).toFloat() * (size.height - pad * 2)))
        val line = Path().apply { values.indices.forEach { i -> val o = pt(i); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        val area = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(area, Brush.verticalGradient(listOf(PyoColors.Blue.copy(alpha = 0.28f), PyoColors.Blue.copy(alpha = 0f))))
        drawPath(line, PyoColors.Blue, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
    }
}

/** Status codes as one stacked bar, with their counts under it. */
@Composable
private fun StatusBar(codes: List<StatusCount>) {
    val total = codes.sumOf { it.count }
    if (total <= 0) return
    val colors = mapOf("2xx" to PyoColors.Green, "3xx" to PyoColors.Info, "4xx" to PyoColors.Amber, "5xx" to PyoColors.Red)
    HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)) {
            codes.filter { it.count > 0 }.forEach { c ->
                Box(Modifier.weight((c.count / total).toFloat()).fillMaxHeight().background(colors[c.code] ?: PyoColors.Faint))
            }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            codes.forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(colors[c.code] ?: PyoColors.Faint))
                    Text(" ${c.code} ", fontSize = 11.5.sp, color = PyoColors.Muted)
                    Text(compact(c.count.toLong()), fontSize = 11.5.sp, color = PyoColors.Text)
                }
            }
        }
    }
}

private data class Bar(val label: String, val value: Double, val sub: String? = null, val mono: Boolean = false, val bad: Boolean = false)

private const val TOP = 6

/** A top list: rows with a faint bar behind them, as the dashboard's cards. */
private fun androidx.compose.foundation.lazy.LazyListScope.topList(title: String, column: String, rows: List<Bar>) {
    if (rows.isEmpty()) return
    item {
        var all by remember { mutableStateOf(false) }
        val shown = if (all) rows.take(30) else rows.take(TOP)
        val max = rows.maxOf { it.value }.coerceAtLeast(1.0)
        Section(title, action = if (rows.size > TOP) (if (all) "Fewer" else "All ${rows.size.coerceAtMost(30)}") else column, onAction = if (rows.size > TOP) ({ all = !all }) else null) {
            Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                shown.forEach { b ->
                    val fill = if (b.bad) PyoColors.Red.copy(alpha = 0.1f) else PyoColors.Blue.copy(alpha = 0.09f)
                    val fraction = (b.value / max).toFloat().coerceIn(0.02f, 1f)
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).drawBehind {
                        drawRect(fill, size = androidx.compose.ui.geometry.Size(size.width * fraction, size.height))
                    }) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    b.label,
                                    fontSize = if (b.mono) 12.5.sp else 13.sp,
                                    fontFamily = if (b.mono) PyoFonts.Mono else null,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (b.sub != null) Text(b.sub, fontSize = 11.sp, color = PyoColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(compact(b.value.toLong()), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = if (b.bad) PyoColors.Red else PyoColors.Text)
                        }
                    }
                }
            }
        }
    }
}
