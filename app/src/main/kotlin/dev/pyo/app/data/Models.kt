package dev.pyo.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// The shared parts of Pyo's snapshot (GET /state). Field names follow the
// dashboard's types (pyo dash/src/lib/pyo/types.ts). Every field has a
// default, so an older or newer Pyo still decodes. Feature areas decode
// their own lists from Snapshot.raw with Snapshot.list().

@Serializable
data class User(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val timezone: String = "",
    val isAdmin: Boolean = false,
)

@Serializable
data class Team(
    val id: String,
    val name: String = "",
    val slug: String = "",
    val description: String = "",
    val createdAt: Long = 0,
    val defaultClusterId: String? = null,
)

@Serializable
data class Member(
    val id: String,
    val teamId: String,
    val name: String = "",
    val email: String = "",
    val role: String = "viewer",
    val status: String = "active",
    val joinedAt: Long = 0,
)

@Serializable
data class Project(
    val id: String,
    val teamId: String,
    val name: String = "",
    val namespace: String = "",
    val description: String = "",
    val networkIsolation: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Serializable
data class Domain(
    val id: String = "",
    val hostname: String = "",
    val portName: String = "",
    val status: String = "",
    val tls: String = "",
    val redirectHttps: Boolean = false,
    val error: String? = null,
)

@Serializable
data class ServiceRuntime(
    val desired: Int? = null,
    val readyReplicas: Int = 0,
    /** Pyo sends these as decimals (f64), e.g. 245.5 and 612.0. */
    val cpuMillis: Double = 0.0,
    val memoryMi: Double = 0.0,
    val restarts: Int = 0,
)

@Serializable
data class Service(
    val id: String,
    val teamId: String,
    val projectId: String,
    val clusterId: String = "",
    val name: String = "",
    val description: String = "",
    val kind: String = "application",
    val workloadKind: String = "Deployment",
    val schedule: String? = null,
    val status: String = "running",
    val currentDeploymentId: String? = null,
    val replicas: Int = 1,
    val domains: List<Domain> = emptyList(),
    val runtime: ServiceRuntime = ServiceRuntime(),
    /** Where it's built from: git, image, template or upload. */
    val source: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class DeploymentStageTime(
    val stage: String,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
)

@Serializable
data class LogEntry(
    val id: String = "",
    val at: Long = 0,
    val level: String = "info",
    val source: String = "",
    val message: String = "",
)

@Serializable
data class Failure(val stage: String = "", val reason: String = "", val message: String = "")

@Serializable
data class Deployment(
    val id: String,
    val teamId: String,
    val projectId: String = "",
    val serviceId: String,
    val clusterId: String = "",
    val revision: String = "",
    val revisionLabel: String = "",
    val trigger: String = "manual",
    val actor: String = "",
    val status: String = "queued",
    val stages: List<DeploymentStageTime> = emptyList(),
    val createdAt: Long = 0,
    val finishedAt: Long? = null,
    val logs: List<LogEntry> = emptyList(),
    val failure: Failure? = null,
    val rollbackOf: String? = null,
    val autoRolledBack: Boolean = false,
    val warnings: List<String> = emptyList(),
    val imageExpired: Boolean = false,
) {
    val finished: Boolean get() = status in setOf("succeeded", "failed", "cancelled")
}

@Serializable
data class Cluster(
    val id: String,
    val teamId: String,
    val name: String = "",
    val description: String = "",
    val status: String = "",
    val location: String = "",
    val version: String = "",
)

@Serializable
data class Server(
    val id: String,
    val clusterId: String,
    val name: String = "",
    val location: String? = null,
    val roles: List<String> = emptyList(),
    val status: String = "unknown",
    val schedulable: Boolean = true,
    val maintenance: Boolean = false,
    val arch: String = "",
    val tags: List<String> = emptyList(),
    val removal: ServerRemoval? = null,
)

@Serializable
data class ServerRemoval(val state: String = "", val message: String? = null)

@Serializable
data class Actor(val name: String = "", val kind: String = "user")

@Serializable
data class ActivityEvent(
    val id: String,
    val teamId: String,
    val type: String = "",
    val at: Long = 0,
    val actor: Actor = Actor(),
    val status: String = "info",
    val title: String = "",
    val projectId: String? = null,
    val serviceId: String? = null,
    val clusterId: String? = null,
)
