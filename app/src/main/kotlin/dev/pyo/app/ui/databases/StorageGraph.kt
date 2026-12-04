package dev.pyo.app.ui.databases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.Session
import dev.pyo.app.ui.components.ConfirmDialog
import dev.pyo.app.ui.components.Empty
import dev.pyo.app.ui.components.Field
import dev.pyo.app.ui.components.ListRow
import dev.pyo.app.ui.components.Loading
import dev.pyo.app.ui.components.LocalNav
import dev.pyo.app.ui.components.LocalSession
import dev.pyo.app.ui.components.Notice
import dev.pyo.app.ui.components.Screen
import dev.pyo.app.ui.components.Section
import dev.pyo.app.ui.components.StatusDot
import dev.pyo.app.ui.components.Tag
import dev.pyo.app.ui.components.TeamSwitcher
import dev.pyo.app.ui.components.ago
import dev.pyo.app.ui.components.bool
import dev.pyo.app.ui.components.dateTime
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.components.long
import dev.pyo.app.ui.components.plural
import dev.pyo.app.ui.components.rememberActions
import dev.pyo.app.ui.components.snapshot
import dev.pyo.app.ui.components.str
import dev.pyo.app.ui.components.teamId
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// Storage pages of the Databases tab: the team's backups, volumes,
// deployed images and the Pyo registry.

fun NavGraphBuilder.storageGraph() {
    composable(DatabaseRoutes.TEAM_BACKUPS) { TeamBackupsScreen() }
    composable(DatabaseRoutes.VOLUMES) { VolumesScreen() }
    composable(DatabaseRoutes.VOLUME) { VolumeScreen(it.arguments?.getString("id").orEmpty()) }
    composable(DatabaseRoutes.IMAGES) { ImagesScreen() }
    composable(DatabaseRoutes.REGISTRY) { RegistryScreen() }
}

// ── Team backups ───────────────────────────────────────────────────────

@Composable
private fun TeamBackupsScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val actions = rememberActions()
    val admin = canAdmin(snap.role(team, snap.user.email))
    val tb = snap.list<TeamBackups>("teamBackups").firstOrNull { it.teamId == team }
    val settings = tb?.settings
    var editing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var backupDb by remember { mutableStateOf<BackupDb?>(null) }

    Screen(title = "Backups", onBack = { nav.popBackStack() }) {
        item {
            Section("This team's backups") {
                Field("Destination", when (settings?.str("destination")) {
                    "s3" -> settings?.str("bucket")?.takeIf { it.isNotBlank() }?.let { "S3 · $it" } ?: "S3 bucket"
                    null -> if (settings != null) "Pyo's server" else "Not set up"
                    else -> "Pyo's server"
                })
                Field("Databases", tb?.databases?.size?.let { plural(it, "database") } ?: "None")
                Field("Schedule", settings?.let { if (it.bool("enabled") == true) "${humanize(it.str("schedule") ?: "daily")} at ${it.long("hour") ?: 3}:00 UTC" else "Off" } ?: "Off")
                Field("Kept", settings?.long("keep")?.let { "$it backups" } ?: "Not set", divider = false)
            }
        }
        if (admin) item {
            Section("Settings") {
                ListRow(
                    title = if (settings == null) "Set up backups" else "Edit backup settings",
                    subtitle = "Where backups go, when they run and how many are kept.",
                    icon = Icons.Outlined.Backup,
                    chevron = true,
                    onClick = { editing = true },
                )
                ListRow(
                    title = "Run a backup now",
                    subtitle = "Backs up every database selected for this team.",
                    icon = Icons.Outlined.Refresh,
                    divider = settings != null,
                    onClick = { actions.run("runTeamBackup", buildJsonObject { put("teamId", team) }, success = "Backup started") },
                )
                if (settings != null) ListRow(
                    title = "Remove backup settings",
                    subtitle = "Stops scheduled backups. Existing backups stay in the repository.",
                    icon = Icons.Outlined.Delete,
                    divider = false,
                    onClick = { removing = true },
                )
            }
        }
        item {
            Section("Databases") {
                val dbs = tb?.databases.orEmpty()
                if (dbs.isEmpty()) Empty("No databases selected", "Add them from a database's Backups page, or set up backups above.")
                dbs.forEachIndexed { i, b ->
                    ListRow(
                        title = b.name,
                        subtitle = listOfNotNull(
                            humanize(b.engine),
                            if (b.enabled) "${humanize(b.schedule)} at ${b.hour}:00 UTC" else "Off",
                            plural(b.keep, "kept"),
                        ).joinToString(" · "),
                        leading = { StatusDot(if (b.enabled) "running" else "stopped") },
                        chevron = admin,
                        divider = i < dbs.lastIndex,
                        onClick = if (admin) ({ backupDb = b }) else null,
                    )
                }
            }
        }
        val history = tb?.history.orEmpty()
        if (history.isNotEmpty()) item {
            Section("Recent runs") {
                history.take(15).forEachIndexed { i, r ->
                    val status = r.str("status") ?: if (r.bool("ok") == true) "succeeded" else "unknown"
                    ListRow(
                        title = r.str("target") ?: r.str("destination") ?: humanize(r.str("kind") ?: "Backup"),
                        subtitle = listOfNotNull(
                            humanize(status),
                            r.long("createdAt")?.let { ago(it) },
                            r.long("addedBytes")?.let { bytes(it) },
                            r.str("error"),
                        ).joinToString(" · "),
                        leading = { StatusDot(status) },
                        divider = i < history.take(15).lastIndex,
                    )
                }
            }
        }
        item {
            Text(
                "Team backups copy the team's volumes and databases to a restic repository. A destination of Pyo's server keeps them on a cluster. S3-compatible storage keeps them outside it.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (editing) BackupSettingsDialog(
        team = team,
        settings = settings,
        onDismiss = { editing = false },
    ) { fields ->
        editing = false
        actions.run("saveTeamBackupSettings", fields, success = "Backup settings saved")
    }
    if (removing) ConfirmDialog(
        title = "Remove this team's backup settings?",
        body = "Scheduled backups stop. Backups already made stay in the repository.",
        confirm = "Remove",
        danger = true,
        onConfirm = {
            removing = false
            actions.run("removeTeamBackupSettings", buildJsonObject { put("teamId", team) }, success = "Backup settings removed")
        },
        onDismiss = { removing = false },
    )
    backupDb?.let { b ->
        BackupDbDialog(
            db = b,
            onDismiss = { backupDb = null },
        ) { enabled, schedule, hour, keep ->
            backupDb = null
            actions.run("updateDatabaseBackup", buildJsonObject {
                put("id", b.id)
                put("enabled", enabled)
                put("schedule", schedule)
                put("hour", hour)
                put("keep", keep)
            }, success = "Backup settings saved")
        }
    }
}

@Composable
private fun BackupSettingsDialog(
    team: String,
    settings: JsonObject?,
    onDismiss: () -> Unit,
    onSave: (JsonObject) -> Unit,
) {
    var enabled by remember { mutableStateOf(settings?.bool("enabled") ?: true) }
    var schedule by remember { mutableStateOf(settings?.str("schedule") ?: "daily") }
    var hour by remember { mutableStateOf((settings?.long("hour") ?: 3).toString()) }
    var keep by remember { mutableStateOf((settings?.long("keep") ?: 7).toString()) }
    var destination by remember { mutableStateOf(if (settings?.str("destination") == "s3") "s3" else "local") }
    var endpoint by remember { mutableStateOf(settings?.str("endpoint") ?: "") }
    var region by remember { mutableStateOf(settings?.str("region") ?: "") }
    var bucket by remember { mutableStateOf(settings?.str("bucket") ?: "") }
    var prefix by remember { mutableStateOf(settings?.str("prefix") ?: "") }
    var accessKey by remember { mutableStateOf(settings?.str("accessKey") ?: "") }
    var secretKey by remember { mutableStateOf("") }
    var pickingSchedule by remember { mutableStateOf(false) }
    var pickingDestination by remember { mutableStateOf(false) }
    val s3 = destination == "s3"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Team backup settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwitchRow("Scheduled backups", null, enabled) { enabled = it }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Runs ${humanize(schedule).lowercase()}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { pickingSchedule = true }) { Text("Change") }
                }
                DbField("Hour (UTC)", hour, { if (it.all(Char::isDigit)) hour = it }, numeric = true)
                DbField("Keep", keep, { if (it.all(Char::isDigit)) keep = it }, numeric = true)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (s3) "S3-compatible bucket" else "Pyo's server", modifier = Modifier.weight(1f))
                    TextButton(onClick = { pickingDestination = true }) { Text("Change") }
                }
                if (s3) {
                    DbField("S3 endpoint", endpoint, { endpoint = it }, placeholder = "https://s3.example.com")
                    DbField("Region", region, { region = it }, placeholder = "us-east-1")
                    DbField("Bucket", bucket, { bucket = it }, placeholder = "backups")
                    DbField("Prefix", prefix, { prefix = it }, placeholder = "team")
                    DbField("Access key", accessKey, { accessKey = it })
                    DbField("Secret key", secretKey, { secretKey = it }, secret = true)
                    Text(
                        "A blank secret key keeps the one already saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PyoColors.Muted,
                    )
                } else {
                    Text(
                        "Backups stay on the team's cluster.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PyoColors.Muted,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(buildJsonObject {
                    put("teamId", team)
                    if (s3) put("destination", "s3")
                    put("enabled", enabled)
                    put("schedule", schedule)
                    put("hour", hour.toIntOrNull() ?: 3)
                    put("keep", keep.toIntOrNull() ?: 7)
                    put("endpoint", endpoint)
                    put("region", region)
                    put("bucket", bucket)
                    put("prefix", prefix)
                    put("accessKey", accessKey)
                    if (secretKey.isNotBlank()) put("secretKey", secretKey)
                })
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
    if (pickingSchedule) ChoiceDialog(
        title = "Schedule",
        options = listOf("daily" to "Daily", "weekly" to "Weekly"),
        selected = schedule,
        onPick = { schedule = it; pickingSchedule = false },
        onDismiss = { pickingSchedule = false },
    )
    if (pickingDestination) ChoiceDialog(
        title = "Where backups go",
        options = listOf(
            "local" to "Pyo's server",
            "s3" to "S3-compatible bucket",
        ),
        selected = destination,
        onPick = { destination = it; pickingDestination = false },
        onDismiss = { pickingDestination = false },
    )
}

@Composable
private fun BackupDbDialog(
    db: BackupDb,
    onDismiss: () -> Unit,
    onSave: (enabled: Boolean, schedule: String, hour: Int, keep: Int) -> Unit,
) {
    var enabled by remember { mutableStateOf(db.enabled) }
    var schedule by remember { mutableStateOf(db.schedule) }
    var hour by remember { mutableStateOf(db.hour.toString()) }
    var keep by remember { mutableStateOf(db.keep.toString()) }
    var pickingSchedule by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(db.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwitchRow("Back it up", null, enabled) { enabled = it }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(humanize(schedule), modifier = Modifier.weight(1f))
                    TextButton(onClick = { pickingSchedule = true }) { Text("Change") }
                }
                DbField("Hour (UTC)", hour, { if (it.all(Char::isDigit)) hour = it }, numeric = true)
                DbField("Keep", keep, { if (it.all(Char::isDigit)) keep = it }, numeric = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(enabled, schedule, hour.toIntOrNull() ?: 3, keep.toIntOrNull() ?: 14)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
    if (pickingSchedule) ChoiceDialog(
        title = "Schedule",
        options = listOf("daily" to "Daily", "weekly" to "Weekly"),
        selected = schedule,
        onPick = { schedule = it; pickingSchedule = false },
        onDismiss = { pickingSchedule = false },
    )
}

// ── Volumes ────────────────────────────────────────────────────────────

@Composable
private fun VolumesScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val team = teamId()
    val actions = rememberActions()
    val volumes = snap.list<Volume>("volumes").filter { it.teamId == team }.sortedBy { it.name.lowercase() }
    var adding by remember { mutableStateOf(false) }

    Screen(
        title = "Volumes",
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(onClick = { adding = true }) { Icon(Icons.Outlined.Add, "New volume") }
        },
    ) {
        if (volumes.isEmpty()) item {
            Section("Volumes") {
                Empty("No volumes yet", "A volume keeps a service's files between deploys.")
                ListRow(title = "New volume", icon = Icons.Outlined.Add, divider = false, onClick = { adding = true })
            }
        }
        if (volumes.isNotEmpty()) item {
            Section("Volumes") {
                volumes.forEachIndexed { i, v ->
                    val service = snap.service(v.serviceId)
                    ListRow(
                        title = v.name,
                        subtitle = listOfNotNull(
                            "${v.sizeGi} GB",
                            v.usedGi?.let { "%.1f GB used".format(it) },
                            service?.name ?: (v.server ?: "Not attached"),
                            humanize(v.status),
                        ).joinToString(" · "),
                        leading = { StatusDot(v.status) },
                        trailing = { if (v.deleting) Tag("Deleting") },
                        chevron = true,
                        divider = i < volumes.lastIndex,
                        onClick = { nav.navigate(DatabaseRoutes.volume(v.id)) },
                    )
                }
            }
        }
        item {
            Text(
                "Volumes keep data between deploys. Attach one to a service at a mount path.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (adding) AddVolumeDialog(
        services = snap.services.filter { snap.project(it.projectId)?.teamId == team },
        projects = snap.projects.associate { it.id to it.name },
        onDismiss = { adding = false },
    ) { fields ->
        adding = false
        actions.run("addVolume", fields, success = "Volume created")
    }
}

@Composable
private fun AddVolumeDialog(
    services: List<dev.pyo.app.data.Service>,
    projects: Map<String, String>,
    onDismiss: () -> Unit,
    onAdd: (JsonObject) -> Unit,
) {
    var serviceId by remember { mutableStateOf(services.firstOrNull()?.id.orEmpty()) }
    var name by remember { mutableStateOf("data") }
    var mountPath by remember { mutableStateOf("/data") }
    var size by remember { mutableStateOf("10") }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New volume") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (services.isEmpty()) Text("No service to attach it to yet.")
                else Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Service", style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted)
                        val s = services.firstOrNull { it.id == serviceId }
                        Text(listOfNotNull(s?.projectId?.let { projects[it] }, s?.name).joinToString(" / "))
                    }
                    TextButton(onClick = { picking = true }) { Text("Change") }
                }
                DbField("Name", name, { name = it.lowercase() })
                DbField("Mount path", mountPath, { mountPath = it })
                DbField("Size (GB)", size, { if (it.all(Char::isDigit)) size = it }, numeric = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onAdd(buildJsonObject {
                        put("id", Session.newId("vol"))
                        put("serviceId", serviceId)
                        put("name", name)
                        put("mountPath", mountPath)
                        put("sizeGi", size.toIntOrNull() ?: 10)
                    })
                },
                enabled = serviceId.isNotBlank() && name.isNotBlank() && mountPath.startsWith("/"),
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
    if (picking) ChoiceDialog(
        title = "Service",
        options = services.map { it.id to listOfNotNull(projects[it.projectId], it.name).joinToString(" / ") },
        selected = serviceId,
        onPick = { serviceId = it; picking = false },
        onDismiss = { picking = false },
    )
}

@Composable
private fun VolumeScreen(id: String) {
    val nav = LocalNav.current
    val snap = snapshot()
    val session = LocalSession.current
    val actions = rememberActions()
    val v = snap.list<Volume>("volumes").firstOrNull { it.id == id }
    if (v == null) {
        Screen(title = "Volume", onBack = { nav.popBackStack() }) { item { Empty("This volume isn't there anymore") } }
        return
    }
    var reload by remember { mutableIntStateOf(0) }
    val snapshots = rememberRemote(v.id, reload) {
        PyoJson.decodeFromJsonElement(VolumeSnapshots.serializer(), session.api.get("/volumes/${v.id}/snapshots"))
    }
    var resizing by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf<VolumeSnapshot?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var detaching by remember { mutableStateOf(false) }
    val service = snap.service(v.serviceId)

    Screen(title = v.name, subtitle = service?.name ?: "Not attached", onBack = { nav.popBackStack() }) {
        item {
            Section("Overview") {
                Field("Size", "${v.sizeGi} GB" + (v.resizeTo?.let { " (growing to $it GB)" } ?: ""))
                Field("Used", v.usedGi?.let { "%.1f GB".format(it) } ?: "Unknown")
                Field("Status", humanize(v.status))
                Field("Storage class", v.storageClass.ifBlank { "Default" })
                Field("Access", v.accessMode.ifBlank { "ReadWriteOnce" })
                Field("Mount path", v.mountPath ?: "Not attached")
                Field("Backups", v.backup?.status?.let { humanize(it) } ?: "Not backed up", divider = false)
            }
        }
        if (!v.statusMessage.isNullOrBlank() || !v.resizeError.isNullOrBlank() || v.backup?.error != null) item {
            Notice(listOfNotNull(v.statusMessage, v.resizeError, v.backup?.error).joinToString("\n"))
        }
        item {
            Section("Actions") {
                ListRow(title = "Resize", subtitle = "Grow the volume. It can't shrink.", icon = Icons.Outlined.Dns, chevron = true, onClick = { resizing = true })
                if (v.serviceId != null) ListRow(title = "Detach from ${service?.name ?: "its service"}", icon = Icons.Outlined.Delete, chevron = true, onClick = { detaching = true })
                ListRow(title = "Delete volume", subtitle = "Its data is deleted.", icon = Icons.Outlined.Delete, divider = false, onClick = { deleting = true })
            }
        }
        item {
            Section("Snapshots", action = if (snapshots.loading) null else "Refresh", onAction = { reload++ }) {
                if (snapshots.loading && snapshots.value == null) {
                    Text("Reading snapshots from the cluster. This can take up to two minutes.", style = MaterialTheme.typography.bodySmall, color = PyoColors.Muted, modifier = Modifier.padding(16.dp))
                }
                snapshots.error?.let { Notice(it) }
                val list = snapshots.value?.snapshots.orEmpty()
                if (list.isEmpty() && !snapshots.loading && snapshots.error == null) Text(
                    "No snapshots yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PyoColors.Muted,
                    modifier = Modifier.padding(16.dp),
                )
                list.forEachIndexed { i, s ->
                    ListRow(
                        title = s.shortId ?: s.id,
                        subtitle = listOfNotNull(dateTime(s.time), s.sizeBytes?.let { bytes(it) }).joinToString(" · "),
                        icon = Icons.Outlined.Backup,
                        trailing = { TextButton(onClick = { restoring = s }) { Text("Restore") } },
                        divider = i < list.lastIndex,
                    )
                }
            }
        }
    }

    if (resizing) ResizeDialog(v, onDismiss = { resizing = false }) { size ->
        resizing = false
        actions.run("resizeVolume", buildJsonObject { put("id", v.id); put("sizeGi", size) }, success = "Growing ${v.name} to $size GB")
    }
    restoring?.let { s ->
        ConfirmDialog(
            title = "Restore ${v.name} from ${s.shortId ?: s.id}?",
            body = "The volume goes back to this snapshot. Its service stops while it restores and the data after the snapshot is lost.",
            confirm = "Restore",
            danger = true,
            onConfirm = {
                restoring = null
                actions.run("restoreVolume", buildJsonObject { put("id", v.id); put("snapshotId", s.id) }, success = "Restore started")
            },
            onDismiss = { restoring = null },
        )
    }
    if (detaching) ConfirmDialog(
        title = "Detach ${v.name}?",
        body = "The volume keeps its data but its service stops using it at ${v.mountPath ?: "its mount path"}.",
        confirm = "Detach",
        danger = true,
        onConfirm = {
            detaching = false
            actions.run("detachVolume", buildJsonObject { put("id", v.id) }, success = "Detached")
        },
        onDismiss = { detaching = false },
    )
    if (deleting) ConfirmDialog(
        title = "Delete volume ${v.name}?",
        body = "Its data is deleted and can't be brought back.",
        confirm = "Delete",
        danger = true,
        onConfirm = {
            deleting = false
            actions.run("deleteVolume", buildJsonObject {
                put("id", v.id)
                if (v.clusterId.isNotBlank()) put("clusterId", v.clusterId)
            }, success = "${v.name} deleted", done = { nav.popBackStack() })
        },
        onDismiss = { deleting = false },
    )
}

@Composable
private fun ResizeDialog(v: Volume, onDismiss: () -> Unit, onResize: (Int) -> Unit) {
    var size by remember { mutableStateOf((v.resizeTo ?: v.sizeGi).toString()) }
    val n = size.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Resize ${v.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("It's ${v.sizeGi} GB now. Volumes only grow.")
                DbField("Size (GB)", size, { if (it.all(Char::isDigit)) size = it }, numeric = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (n != null) onResize(n) }, enabled = n != null && n > v.sizeGi) { Text("Resize") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
}

// ── Images ─────────────────────────────────────────────────────────────

@Composable
private fun ImagesScreen() {
    val nav = LocalNav.current
    val session = LocalSession.current
    val team = teamId()
    val loaded = rememberRemote(team) {
        PyoJson.decodeFromJsonElement(Images.serializer(), session.api.get("/images", mapOf("team" to team)))
    }
    Screen(title = "Images", onBack = { nav.popBackStack() }) {
        if (loaded.loading && loaded.value == null) item { Loading() }
        loaded.error?.let { item { Notice(it) } }
        val images = loaded.value?.images.orEmpty()
        if (images.isEmpty() && !loaded.loading) item { Empty("No images yet", "They appear after a service deploys.") }
        if (images.isNotEmpty()) item {
            Section("Images") {
                images.forEachIndexed { i, img ->
                    val labels = img.versions.mapNotNull { it.str("label") }.take(3)
                    val live = img.versions.count { it.bool("live") == true }
                    ListRow(
                        title = img.repository,
                        subtitle = listOfNotNull(
                            when {
                                img.built && img.pushed -> "Built and pushed"
                                img.built -> "Built by Pyo"
                                img.pushed -> "Pushed by the team"
                                else -> null
                            },
                            plural(img.versions.size, "version"),
                            live.takeIf { it > 0 }?.let { "$it live" },
                            labels.takeIf { it.isNotEmpty() }?.joinToString(", "),
                        ).joinToString(" · "),
                        icon = Icons.Outlined.Image,
                        divider = i < images.lastIndex,
                    )
                }
            }
        }
    }
}

// ── Registry ───────────────────────────────────────────────────────────

@Composable
private fun RegistryScreen() {
    val nav = LocalNav.current
    val snap = snapshot()
    val session = LocalSession.current
    val team = teamId()
    val actions = rememberActions()
    val loaded = rememberRemote(team) {
        PyoJson.decodeFromJsonElement(Registry.serializer(), session.api.get("/registry", mapOf("team" to team)))
    }
    val logins = snap.list<RegistryLogin>("registryLogins").filter { it.teamId == team }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<RegistryLogin?>(null) }
    var creating by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf<JsonObject?>(null) }
    var revoking by remember { mutableStateOf<RegistryToken?>(null) }

    Screen(
        title = "Registry",
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(onClick = { adding = true }) { Icon(Icons.Outlined.Add, "Add a registry login") }
        },
    ) {
        if (loaded.loading && loaded.value == null) item { Loading() }
        loaded.error?.let { item { Notice(it) } }
        val reg = loaded.value
        if (reg != null) {
            item {
                Section("Pyo registry") {
                    Field("Address", reg.address.ifBlank { "Not set up" }, mono = true)
                    Field("Reachable", if (reg.reachable) "Yes" else "No")
                    Field("Used", bytes(reg.usedBytes))
                    Field("Kept per service", reg.retainDeployments?.let { plural(it, "deployment") } ?: "Unknown", divider = false)
                }
            }
            if (reg.pushAddress != null) item {
                Section("Push address") {
                    ValueRow("Push and pull here", reg.pushAddress, divider = false)
                }
            }
            if (reg.repositories.isNotEmpty()) item {
                Section("Repositories") {
                    reg.repositories.forEachIndexed { i, r ->
                        ListRow(
                            title = r.repository,
                            subtitle = listOfNotNull(
                                humanize(r.kind),
                                plural(r.tags, "tag"),
                                r.bytes?.let { bytes(it) },
                            ).joinToString(" · "),
                            icon = Icons.Outlined.Dns,
                            divider = i < reg.repositories.lastIndex,
                        )
                    }
                }
            }
            item {
                Section("Tokens", action = "New token", onAction = { creating = true }) {
                    if (reg.tokens.isEmpty()) Text(
                        "No tokens. Make one to push from a pipeline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PyoColors.Muted,
                        modifier = Modifier.padding(16.dp),
                    )
                    reg.tokens.forEach { t ->
                        ListRow(
                            title = t.name.ifBlank { t.id },
                            subtitle = listOfNotNull(
                                t.scope?.let(::humanize),
                                t.expiresAt?.let { "Expires ${dateTime(it)}" } ?: "No expiry",
                                "Made by ${t.createdBy.ifBlank { "someone" }}",
                            ).joinToString(" · "),
                            icon = Icons.Outlined.Key,
                            trailing = { TextButton(onClick = { revoking = t }) { Text("Revoke", color = PyoColors.Red) } },
                        )
                    }
                }
            }
        }
        item {
            Section("Private registries", action = "Add", onAction = { adding = true }) {
                if (logins.isEmpty()) Text(
                    "No private registry logins. Services can pull private images with one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PyoColors.Muted,
                    modifier = Modifier.padding(16.dp),
                )
                logins.forEach { l ->
                    ListRow(
                        title = l.host,
                        subtitle = listOf(l.username, if (l.verified) "Verified" else "Not verified").joinToString(" · "),
                        icon = Icons.Outlined.Link,
                        trailing = { TextButton(onClick = { removing = l }) { Text("Remove", color = PyoColors.Red) } },
                    )
                }
            }
        }
        item {
            Text(
                "Tokens are shown once. Copy yours before closing the dialog.",
                style = MaterialTheme.typography.bodySmall,
                color = PyoColors.Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (adding) RegistryLoginDialog(onDismiss = { adding = false }) { host, username, password ->
        adding = false
        actions.run("saveRegistryLogin", buildJsonObject {
            put("id", Session.newId("reg"))
            put("teamId", team)
            put("host", host)
            put("username", username)
            put("password", password)
        }, success = "Registry login saved")
    }
    removing?.let { l ->
        ConfirmDialog(
            title = "Remove the login for ${l.host}?",
            body = "Services stop being able to pull private images from it.",
            confirm = "Remove",
            danger = true,
            onConfirm = {
                removing = null
                actions.run("removeRegistryLogin", buildJsonObject { put("id", l.id) }, success = "Login removed")
            },
            onDismiss = { removing = null },
        )
    }
    if (creating) RegistryTokenDialog(onDismiss = { creating = false }) { name, scope, days ->
        creating = false
        actions.call {
            val res = api.op("createRegistryToken", buildJsonObject {
                put("id", Session.newId("rtk"))
                put("teamId", team)
                put("name", name)
                put("scope", scope)
                if (days != null) put("expiresInDays", days) else put("expiresInDays", JsonNull)
            })
            token = res
        }
    }
    token?.let { res ->
        TokenDialog(
            token = res.str("token") ?: "",
            username = res.str("username"),
            address = res.str("address"),
            path = res.str("path"),
            onDismiss = { token = null },
        )
    }
    revoking?.let { t ->
        ConfirmDialog(
            title = "Revoke ${t.name.ifBlank { t.id }}?",
            body = "Pipelines using it can't push or pull with it anymore.",
            confirm = "Revoke",
            danger = true,
            onConfirm = {
                revoking = null
                actions.run("revokeRegistryToken", buildJsonObject { put("id", t.id) }, success = "Token revoked")
            },
            onDismiss = { revoking = null },
        )
    }
}

@Composable
private fun RegistryLoginDialog(onDismiss: () -> Unit, onSave: (host: String, username: String, password: String) -> Unit) {
    var host by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Private registry login") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DbField("Host", host, { host = it }, placeholder = "ghcr.io")
                DbField("Username", username, { username = it })
                DbField("Password or token", password, { password = it }, secret = true)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(host.trim(), username, password) },
                enabled = host.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
}

@Composable
private fun RegistryTokenDialog(onDismiss: () -> Unit, onCreate: (name: String, scope: String, days: Int?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf("push") }
    var expiry by remember { mutableStateOf("90") }
    var pickingScope by remember { mutableStateOf(false) }
    var pickingExpiry by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New registry token") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DbField("Name", name, { name = it }, placeholder = "ci")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Can ${scope.lowercase()}", modifier = Modifier.weight(1f))
                    TextButton(onClick = { pickingScope = true }) { Text("Change") }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (expiry == "never") "Never expires" else "Expires in $expiry days", modifier = Modifier.weight(1f))
                    TextButton(onClick = { pickingExpiry = true }) { Text("Change") }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name.trim(), scope, expiry.toIntOrNull()) },
                enabled = name.isNotBlank(),
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
    if (pickingScope) ChoiceDialog(
        title = "Token access",
        options = listOf("push" to "Push and pull", "pull" to "Pull only"),
        selected = scope,
        onPick = { scope = it; pickingScope = false },
        onDismiss = { pickingScope = false },
    )
    if (pickingExpiry) ChoiceDialog(
        title = "Token expiry",
        options = listOf("30" to "30 days", "90" to "90 days", "never" to "Never expires"),
        selected = expiry,
        onPick = { expiry = it; pickingExpiry = false },
        onDismiss = { pickingExpiry = false },
    )
}

@Composable
private fun TokenDialog(token: String, username: String?, address: String?, path: String?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your new token") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Copy it now. Pyo doesn't show it again.")
                ValueRow("Token", token, divider = false)
                username?.let { Field("Username", it, mono = true) }
                address?.let { Field("Address", it, mono = true) }
                path?.let { Field("Path", it, mono = true, divider = false) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        containerColor = PyoColors.CardRaised,
    )
}
