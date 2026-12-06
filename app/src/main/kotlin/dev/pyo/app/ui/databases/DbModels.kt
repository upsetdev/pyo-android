package dev.pyo.app.ui.databases

import dev.pyo.app.data.Snapshot
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// The database part of the snapshot, as the dashboard reads it
// (pyo dash/src/lib/pyo/types.ts at 0.53.0). Every field has a default so
// an older or newer Pyo still decodes.

@Serializable
data class DbEndpoints(
    val primary: String? = null,
    val replicas: String? = null,
    val pooler: String? = null,
    val sentinel: String? = null,
    val rest: String? = null,
    val read: String? = null,
)

@Serializable
data class DbBackupStatus(
    val firstRecoverabilityPoint: String? = null,
    val lastSuccessfulBackup: String? = null,
    val lastArchivedWal: String? = null,
    val lastFailedBackup: String? = null,
    val message: String? = null,
)

@Serializable
data class DbStatus(
    val phase: String? = null,
    val message: String? = null,
    val instances: Int? = null,
    val readyInstances: Int? = null,
    val primary: String? = null,
    val failovers: Int? = null,
    val endpoints: DbEndpoints? = null,
    val backup: DbBackupStatus? = null,
)

@Serializable
data class DbReplicaMember(
    val name: String = "",
    val ready: Boolean = false,
    val server: String = "",
    val lagSeconds: Double? = null,
)

@Serializable
data class DbReadReplicas(
    val instances: Int = 0,
    val ready: Int = 0,
    val reported: Boolean = false,
    val members: List<DbReplicaMember> = emptyList(),
)

@Serializable
data class DbSetup(val state: String = "", val message: String = "")

@Serializable
data class DbImport(
    val id: String = "",
    val state: String = "",
    val phase: String = "",
    val message: String = "",
    val source: String = "",
    val from: String = "",
    val newDatabase: Boolean = false,
    val retryable: Boolean = false,
    val createdAt: Long = 0,
    val finishedAt: Long? = null,
)

@Serializable
data class DbMember(
    val name: String = "",
    val role: String = "",
    val ready: Boolean = false,
    val server: String = "",
)

@Serializable
data class DbConnection(val serviceId: String = "", val variables: List<String> = emptyList())

@Serializable
data class DbVariable(val key: String = "", val value: String = "")

@Serializable
data class DbExtensionState(
    val name: String = "",
    val enabled: Boolean = false,
    val state: String = "",
    val message: String = "",
)

@Serializable
data class DbRestoredFrom(val sourceId: String = "", val sourceName: String = "", val targetTime: String? = null)

@Serializable
data class Db(
    val id: String,
    val teamId: String = "",
    val clusterId: String = "",
    val name: String = "",
    val engine: String = "",
    val version: String = "",
    val size: String = "small",
    val cpu: String = "",
    val memory: String = "",
    val storageGi: Int = 0,
    val instances: Int = 1,
    val pooler: Boolean = false,
    val rest: Boolean = false,
    val deletionProtection: Boolean = false,
    val state: String = "active",
    val status: DbStatus = DbStatus(),
    val backup: JsonObject? = null,
    val readReplicas: DbReadReplicas? = null,
    val extensions: List<DbExtensionState>? = null,
    val setup: DbSetup? = null,
    val restoredFrom: DbRestoredFrom? = null,
    @SerialName("import") val importState: DbImport? = null,
    val members: List<DbMember> = emptyList(),
    val connections: List<DbConnection> = emptyList(),
    val username: String = "",
    val database: String? = null,
    val variables: List<DbVariable> = emptyList(),
    val createdAt: Long = 0,
) {
    /** "Creating", "Ready", "Degraded" or "Failed", from the cluster. */
    val phase: String get() = status.phase ?: state
    val ready: Boolean get() = phase.equals("Ready", ignoreCase = true)
}

/** The team's databases, newest name order. */
fun Snapshot.databases(team: String): List<Db> =
    list<Db>("databases").filter { it.teamId == team }.sortedBy { it.name.lowercase() }

fun Snapshot.database(id: String?): Db? = list<Db>("databases").firstOrNull { it.id == id }

@Serializable
data class ReplicaMember(
    val name: String = "",
    val ready: Boolean = false,
    val server: String = "",
    val lagSeconds: Double? = null,
)

@Serializable
data class BackupDb(
    val id: String = "",
    val clusterId: String = "",
    val serviceId: String? = null,
    val name: String = "",
    val engine: String = "",
    val enabled: Boolean = false,
    val schedule: String = "daily",
    val hour: Int = 3,
    val keep: Int = 14,
    val databaseId: String? = null,
    val runs: List<JsonObject> = emptyList(),
)

@Serializable
data class TeamBackups(
    val teamId: String = "",
    val databases: List<BackupDb> = emptyList(),
    val settings: JsonObject? = null,
    val targets: List<JsonObject> = emptyList(),
    val history: List<JsonObject> = emptyList(),
)

@Serializable
data class VolumeBackup(
    val status: String = "disabled",
    val lastAt: Long? = null,
    val running: Boolean = false,
    val failedAt: Long? = null,
    val error: String? = null,
    val schedule: String? = null,
)

@Serializable
data class Volume(
    val id: String,
    val teamId: String = "",
    val clusterId: String = "",
    val serviceId: String? = null,
    val name: String = "",
    val storageClass: String = "",
    val sizeGi: Int = 0,
    val usedGi: Double? = null,
    val mountPath: String? = null,
    val accessMode: String = "",
    val status: String = "",
    val statusMessage: String? = null,
    val backup: VolumeBackup? = null,
    val server: String? = null,
    val deleting: Boolean = false,
    val resizeTo: Int? = null,
    val resizeError: String? = null,
    val createdAt: Long = 0,
)

@Serializable
data class ImageRepo(
    val repository: String = "",
    val built: Boolean = false,
    val pushed: Boolean = false,
    val versions: List<JsonObject> = emptyList(),
)

@Serializable
data class Images(val images: List<ImageRepo> = emptyList())

@Serializable
data class RegistryRepo(
    val repository: String = "",
    val tailnetRepository: String? = null,
    val kind: String = "",
    val serviceId: String? = null,
    val tags: Int = 0,
    val bytes: Long? = null,
    val lastPushAt: Long? = null,
)

@Serializable
data class RegistryToken(
    val id: String = "",
    val name: String = "",
    val scope: String? = null,
    val createdBy: String = "",
    val createdAt: Long = 0,
    val expiresAt: Long? = null,
    val lastUsedAt: Long? = null,
)

@Serializable
data class Registry(
    val address: String = "",
    val reachable: Boolean = false,
    val usedBytes: Long = 0,
    val repositories: List<RegistryRepo> = emptyList(),
    val pushAddress: String? = null,
    val teamPath: String? = null,
    val tokens: List<RegistryToken> = emptyList(),
    val retainDeployments: Int? = null,
    val lastCleanupAt: Long? = null,
)

@Serializable
data class RegistryLogin(
    val id: String,
    val teamId: String = "",
    val host: String = "",
    val username: String = "",
    val verified: Boolean = false,
    val createdAt: Long = 0,
)

@Serializable
data class VolumeSnapshot(
    val id: String = "",
    val shortId: String? = null,
    val time: Long = 0,
    val sizeBytes: Long? = null,
)

@Serializable
data class VolumeSnapshots(val snapshots: List<VolumeSnapshot> = emptyList())

@Serializable
data class DbLogLine(
    val at: Long = 0,
    val level: String = "info",
    val source: String = "",
    val role: String = "",
    val message: String = "",
)

@Serializable
data class DbLogs(
    val logs: List<DbLogLine> = emptyList(),
    val events: List<JsonObject> = emptyList(),
    val fetchedAt: Long = 0,
)

/** A series: one value per time bucket, null where nothing was measured. */
typealias Series = List<Double?>

/** The newest measured value of a series. */
fun Series?.latest(): Double? = this?.lastOrNull { it != null }

/** GET /databases/{id}/analytics (pyo dash backend.ts DatabaseAnalytics). */
@Serializable
data class DbConnections(
    val primary: Series? = null,
    val replicas: Series? = null,
    /** The engine's connection limit: one number, not a series. */
    val limit: Double? = null,
    val poolerActive: Series? = null,
    val poolerWaiting: Series? = null,
)

@Serializable
data class DbStorage(
    val sizeBytes: Series? = null,
    val memoryUsedBytes: Series? = null,
    /** One number, not a series. */
    val maxmemoryBytes: Double? = null,
    val keys: Series? = null,
)

/** One instance, read replica, pooler or KV endpoint, with its own series. */
@Serializable
data class DbMemberSeries(
    val name: String = "",
    val component: String = "",
    val role: String = "",
    val server: String = "",
    val cpu: Series? = null,
    val memoryMi: Series? = null,
    val connections: Series? = null,
    val lagSeconds: Series? = null,
)

@Serializable
data class DbAnalytics(
    val range: String = "",
    val stepMs: Long = 0,
    val times: List<Long?> = emptyList(),
    val members: List<DbMemberSeries> = emptyList(),
    val transactions: Series? = null,
    val queries: Series? = null,
    val poolerQueries: Series? = null,
    val commands: Series? = null,
    val connections: DbConnections? = null,
    val cacheHitRatio: Series? = null,
    val keyHitRatio: Series? = null,
    val evictions: Series? = null,
    val storage: DbStorage? = null,
)

@Serializable
data class Extensions(val extensions: List<AvailableExtension> = emptyList())

@Serializable
data class AvailableExtension(
    val name: String = "",
    val engine: String = "",
    val section: String = "",
    val description: String = "",
    val docs: String = "",
    val edition: String? = null,
    val hidden: Boolean = false,
    val restart: Boolean = false,
)

/** The role of the signed-in person in [team], or null when unknown. */
fun Snapshot.role(team: String, email: String): String? =
    members.firstOrNull { it.teamId == team && it.email.equals(email, ignoreCase = true) }?.role

fun canManage(role: String?): Boolean = role == null || role in setOf("owner", "admin", "developer")

fun canAdmin(role: String?): Boolean = role == null || role in setOf("owner", "admin")
