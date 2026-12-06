package dev.pyo.app.ui.services

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.Service
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.databases.rememberLive
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.infra.InfraRoutes
import dev.pyo.app.ui.theme.PyoColors
import dev.pyo.app.ui.theme.PyoFonts
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// A service's Traffic section, as the dashboard draws it on a narrow
// screen (pyo dash TrafficCanvas.tsx): the entry server, a line with moving
// dots while requests flow, the replicas' group, then the region's numbers
// over the last 24 hours. Read from GET /services/{id}/traffic.

@Serializable
data class TrafficStats(val requests: Long = 0, val errors: Long = 0, val avgMs: Double = 0.0, val p95Ms: Double = 0.0)

@Serializable
data class TrafficServer(
    val name: String = "",
    val ips: List<String> = emptyList(),
    val ipv4: String? = null,
    val ipv6: String? = null,
    val ready: Boolean = true,
    val publicTraffic: Boolean = false,
    /** This server's own requests over the stats window. */
    val stats: TrafficServerStats? = null,
)

@Serializable
data class TrafficServerStats(val requests: Long = 0, val errors: Long = 0, val p95Ms: Double = 0.0)

@Serializable
data class TrafficReplica(val name: String = "", val server: String = "", val ready: Boolean = false)

@Serializable
data class TrafficRegion(
    val name: String = "",
    val servers: List<TrafficServer> = emptyList(),
    val replicas: List<TrafficReplica> = emptyList(),
    val stats: TrafficStats? = null,
    val series: List<Double>? = null,
)

@Serializable
data class ServiceTraffic(
    val cluster: String = "",
    val mode: String = "region",
    val regions: List<TrafficRegion> = emptyList(),
    val warnings: List<String> = emptyList(),
    val statsAvailable: Boolean = false,
    val statsHours: Int = 24,
)

/** The one-line health summary, as the dashboard words it: tone and label. */
fun trafficHealth(t: ServiceTraffic): Pair<String, String> {
    val reps = t.regions.flatMap { it.replicas }
    val notReady = reps.count { !it.ready }
    val warned = t.warnings.toSet().size
    val count = warned + if (notReady > 0) 1 else 0
    return when {
        reps.isNotEmpty() && reps.none { it.ready } -> "failed" to "No healthy replica"
        warned > 0 -> "pending" to "$count thing${if (count == 1) "" else "s"} worth a look"
        notReady > 0 -> "pending" to "$notReady replica${if (notReady == 1) "" else "s"} not ready"
        else -> "running" to "All good"
    }
}

/**
 * Requests, server errors and the worst p95 over the stats window. Added
 * up from each server's own numbers: Pyo up to 0.53 sends a region's
 * totals as 0 (it reads the servers' decimal counts as whole numbers), but
 * each server's numbers are right. Uses the region's when they're higher.
 */
fun trafficTotals(t: ServiceTraffic): Triple<Long, Long, Double?> {
    val servers = t.regions.flatMap { it.servers }.mapNotNull { it.stats }
    val byServer = servers.sumOf { it.requests }
    val byRegion = t.regions.sumOf { it.stats?.requests ?: 0 }
    val useServers = byServer >= byRegion
    val requests = if (useServers) byServer else byRegion
    val errors = if (useServers) servers.sumOf { it.errors } else t.regions.sumOf { it.stats?.errors ?: 0 }
    val p95 = (if (useServers) servers.filter { it.requests > 0 }.map { it.p95Ms } else t.regions.mapNotNull { it.stats?.takeIf { s -> s.requests > 0 }?.p95Ms })
        .maxOrNull()
    return Triple(requests, errors, p95)
}

/** 182000 → "182k". */
fun compact(n: Long): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0).replace(".0M", "M")
    n >= 10_000 -> "${n / 1000}k"
    n >= 1_000 -> "%.1fk".format(n / 1000.0).replace(".0k", "k")
    else -> n.toString()
}

/** Where other services reach it: its name and first port ("api:8080"). */
private fun internalAddress(raw: JsonObject?, name: String): String {
    val port = (raw?.get("ports") as? JsonArray)?.firstOrNull() as? JsonObject ?: return name
    val exposure = (port["exposure"] as? JsonPrimitive)?.content
    val n = if (exposure == "loadbalancer") (port["publicPort"] as? JsonPrimitive)?.content?.toIntOrNull()
        ?: (port["containerPort"] as? JsonPrimitive)?.content
    else (port["containerPort"] as? JsonPrimitive)?.content
    return if (n == null) name else "$name:$n"
}

@Composable
fun TrafficSection(s: Service) {
    val session = LocalSession.current
    val snap = snapshot()
    val loaded = rememberLive(15_000, s.id) {
        PyoJson.decodeFromJsonElement(ServiceTraffic.serializer(), session.api.get("/services/${s.id}/traffic"))
    }
    val t = loaded.value
    val deployed = s.currentDeploymentId != null || t?.regions?.any { it.replicas.isNotEmpty() } == true
    val address = internalAddress(snap.serviceRaw(s.id), s.name)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Traffic", style = MaterialTheme.typography.labelMedium, color = PyoColors.Muted)
            if (t != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    when (t.mode) { "spread" -> "Global"; "local" -> "Local"; else -> "Regional" },
                    style = MaterialTheme.typography.labelSmall,
                    color = PyoColors.Muted,
                    modifier = Modifier.clip(CircleShape).background(PyoColors.Card).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (t != null) {
                val (tone, label) = if (deployed) trafficHealth(t) else "stopped" to "Not deployed yet"
                Box(Modifier.size(8.dp).clip(CircleShape).background(dev.pyo.app.ui.components.statusColor(tone)))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = PyoColors.Text)
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PyoColors.Card)) {
            when {
                t == null && loaded.error != null -> Message("Couldn't load traffic: ${loaded.error}")
                t == null -> Box(Modifier.fillMaxWidth().height(180.dp).dots())
                !deployed -> Message("Not deployed yet.")
                else -> {
                    Column(Modifier.fillMaxWidth().dots().padding(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        var n = 0
                        t.regions.filter { it.replicas.isNotEmpty() || it.servers.isNotEmpty() }.forEach { r ->
                            val first = n
                            n += r.replicas.size
                            RegionFlow(t, r, address, first, multi = t.regions.size > 1) { name ->
                                snap.servers.firstOrNull { it.name == name && snap.cluster(it.clusterId)?.let { c -> c.id == t.cluster || c.name == t.cluster } != false }?.id
                            }
                        }
                    }
                    HorizontalDivider(color = PyoColors.Border, thickness = 1.dp)
                    Numbers(t)
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = PyoColors.Muted, modifier = Modifier.padding(16.dp))
}

/** The canvas's dot grid, 16dp apart. */
private fun Modifier.dots(): Modifier = drawBehind {
    val step = 16.dp.toPx()
    val dot = Color(0xFFF5F5F5).copy(alpha = 0.1f)
    var y = step / 2
    while (y < size.height) {
        var x = step / 2
        while (x < size.width) {
            drawCircle(dot, radius = 0.5.dp.toPx(), center = Offset(x, y)); x += step
        }
        y += step
    }
}

@Composable
private fun RegionFlow(
    t: ServiceTraffic,
    r: TrafficRegion,
    address: String,
    firstIndex: Int,
    multi: Boolean,
    serverId: (String) -> String?,
) {
    val nav = LocalNav.current
    val entries = r.servers.filter { it.publicTraffic }.ifEmpty { r.servers.take(1) }
    val healthy = r.replicas.count { it.ready }
    val live = (r.stats?.requests ?: 0) > 0
    Column {
        if (multi && r.name.isNotBlank()) Text(
            r.name,
            style = MaterialTheme.typography.labelMedium,
            color = PyoColors.Muted,
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
        )
        entries.forEachIndexed { i, sv ->
            val id = serverId(sv.name)
            Node(
                icon = Ph.HardDrives,
                hot = sv.ready,
                bad = !sv.ready,
                role = if (sv.publicTraffic) "Entry server" else "Private entry",
                region = r.name.takeIf { it.isNotBlank() && !multi },
                name = sv.name + if (!sv.ready) " · offline" else "",
                lines = listOfNotNull(sv.ipv4, sv.ipv6).ifEmpty { sv.ips.take(2) },
                onClick = id?.let { { nav.navigate(InfraRoutes.server(it)) } },
            )
            if (i < entries.lastIndex) Spacer(Modifier.height(6.dp))
        }
        if (entries.isNotEmpty() && r.replicas.isNotEmpty()) Rail(live = live && t.statsAvailable, bad = healthy == 0)
        if (r.replicas.isNotEmpty()) ReplicaGroup(r.replicas, healthy, address, firstIndex)
    }
}

@Composable
private fun Node(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    name: String,
    hot: Boolean = false,
    bad: Boolean = false,
    small: Boolean = false,
    role: String? = null,
    region: String? = null,
    lines: List<String> = emptyList(),
    dot: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PyoColors.Raised)
            .border(1.dp, if (bad) PyoColors.Red.copy(alpha = 0.45f) else PyoColors.CardBorder, RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = if (small) 9.dp else 11.dp, vertical = if (small) 7.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tile = if (small) 28.dp else 32.dp
        Box(
            Modifier.size(tile).clip(RoundedCornerShape(8.dp))
                .background(if (hot) PyoColors.Blue.copy(alpha = 0.1f) else PyoColors.Card)
                .border(1.dp, if (hot) PyoColors.Blue.copy(alpha = 0.3f) else PyoColors.Border, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(if (small) 14.dp else 16.dp), tint = if (hot) PyoColors.Info else PyoColors.Muted) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (role != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(role.uppercase(), fontSize = 10.sp, letterSpacing = 0.6.sp, color = PyoColors.Muted, fontWeight = FontWeight.Medium)
                if (region != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(region, fontSize = 10.sp, color = PyoColors.Text, modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(PyoColors.Accent).padding(horizontal = 4.dp))
                }
            }
            Text(name, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = if (bad && !small) PyoColors.Red else PyoColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            lines.forEach {
                Text(it, fontFamily = PyoFonts.Mono, fontSize = 11.sp, color = PyoColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (dot != null) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        }
    }
}

/** The line from the entry server down to its replicas, with moving dots while requests flow. */
@Composable
private fun Rail(live: Boolean, bad: Boolean) {
    val phase by rememberInfiniteTransition(label = "flow").animateFloat(
        initialValue = 0f,
        targetValue = -16f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    Canvas(Modifier.padding(start = 26.dp).width(8.dp).height(30.dp)) {
        val x = 1.dp.toPx()
        val muted = PyoColors.Muted.copy(alpha = 0.7f)
        drawLine(if (bad) PyoColors.Red.copy(alpha = 0.75f) else muted, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        if (live) drawLine(
            if (bad) PyoColors.Red.copy(alpha = 0.75f) else PyoColors.Blue.copy(alpha = 0.7f),
            Offset(x, 0f), Offset(x, size.height),
            strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 15.dp.toPx()), phase.dp.toPx()),
        )
        drawCircle(PyoColors.Raised, radius = 2.75.dp.toPx(), center = Offset(x, size.height))
        drawCircle(muted, radius = 2.75.dp.toPx(), center = Offset(x, size.height), style = Stroke(1.25.dp.toPx()))
    }
}

private const val MAX_SHOWN = 4

@Composable
private fun ReplicaGroup(replicas: List<TrafficReplica>, healthy: Int, address: String, firstIndex: Int) {
    val tone = when {
        healthy == replicas.size -> PyoColors.Green
        healthy > 0 -> PyoColors.Amber
        else -> PyoColors.Red
    }
    Column(
        Modifier.fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    PyoColors.BorderStrong,
                    cornerRadius = CornerRadius(14.dp.toPx()),
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.padding(start = 3.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${replicas.size} replica${if (replicas.size == 1) "" else "s"}", fontSize = 11.sp, color = PyoColors.Muted)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(6.dp).clip(CircleShape).background(tone))
            Spacer(Modifier.width(5.dp))
            Text("$healthy healthy", fontSize = 11.sp, color = if (tone == PyoColors.Green) PyoColors.Muted else tone)
        }
        replicas.take(MAX_SHOWN).forEachIndexed { i, x ->
            Node(
                icon = Ph.Cube,
                small = true,
                bad = !x.ready,
                name = "Replica ${firstIndex + i + 1}",
                lines = listOf(if (x.server.isNotBlank()) "$address · on ${x.server}" else address),
                dot = if (x.ready) PyoColors.Green else PyoColors.Red,
            )
        }
        if (replicas.size > MAX_SHOWN) Text(
            "+${replicas.size - MAX_SHOWN} more",
            fontSize = 12.sp,
            color = PyoColors.Muted,
            modifier = Modifier.fillMaxWidth()
                .border(1.dp, PyoColors.BorderStrong, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}

/** The region's numbers as small stats, with the 24-hour sparkline (all regions added up). */
@Composable
private fun Numbers(t: ServiceTraffic) {
    if (!t.statsAvailable) {
        Text(
            "Request numbers need observability storage.",
            style = MaterialTheme.typography.bodySmall,
            color = PyoColors.Muted,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
        return
    }
    val (requests, errors, p95) = trafficTotals(t)
    val rate = if (requests > 0) errors.toDouble() / requests else 0.0
    val series = t.regions.mapNotNull { it.series }.takeIf { it.isNotEmpty() }?.let { all ->
        List(all.maxOf { it.size }) { i -> all.sumOf { it.getOrElse(i) { 0.0 } } }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.Bottom) {
        Num("Requests ${t.statsHours}h", compact(requests))
        Spacer(Modifier.width(16.dp))
        Num("Errors", "%.1f%%".format(rate * 100), bad = requests > 0 && rate > 0.05)
        Spacer(Modifier.width(16.dp))
        Num("p95", if (p95 != null) "${p95.toInt()} ms" else "—")
        Spacer(Modifier.weight(1f))
        if (series != null && series.any { it > 0 }) Spark(series)
    }
}

@Composable
private fun Num(label: String, value: String, bad: Boolean = false) {
    Column {
        Text(label.uppercase(), fontSize = 9.5.sp, letterSpacing = 0.6.sp, color = PyoColors.Muted.copy(alpha = 0.8f), maxLines = 1)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium), color = if (bad) PyoColors.Red else PyoColors.Text, maxLines = 1)
    }
}

@Composable
private fun Spark(values: List<Double>) {
    Canvas(Modifier.width(64.dp).height(22.dp)) {
        val max = values.max().coerceAtLeast(1.0)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = i / (values.size - 1f) * size.width
            val y = (size.height - (v / max).toFloat() * (size.height - 2.dp.toPx()) - 1.dp.toPx())
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, PyoColors.Blue.copy(alpha = 0.7f), style = Stroke(1.25.dp.toPx(), join = StrokeJoin.Round))
    }
}
