package dev.pyo.app.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer

/**
 * One snapshot of everything the signed-in person can see (GET /state).
 * The shared lists are decoded once. Feature areas read the rest with
 * [list] or [obj].
 */
class Snapshot(val raw: JsonObject) {
    val user: User = decode("user", User.serializer()) ?: User()
    val teams: List<Team> = list("teams")
    val members: List<Member> = list("members")
    val projects: List<Project> = list("projects")
    val services: List<Service> = list("services")
    val deployments: List<Deployment> = list("deployments")
    val clusters: List<Cluster> = list("clusters")
    val servers: List<Server> = list("servers")
    val activity: List<ActivityEvent> = list("activity")

    /** Decodes the list at [key]. Items that don't decode are skipped, so one odd item can't hide the rest. */
    inline fun <reified T> list(key: String): List<T> = listOf(key, serializer())

    fun <T> listOf(key: String, s: KSerializer<T>): List<T> {
        val arr = raw[key] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            runCatching { PyoJson.decodeFromJsonElement(s, el) }
                .onFailure { e -> runCatching { android.util.Log.w("Pyo", "Skipped an item of $key that didn't decode: ${e.message}") } }
                .getOrNull()
        }
    }

    fun <T> decode(key: String, s: KSerializer<T>): T? {
        val el: JsonElement = raw[key] ?: return null
        return runCatching { PyoJson.decodeFromJsonElement(s, el) }.getOrNull()
    }

    /** The raw object at [key], such as `observabilitySettings`. */
    fun obj(key: String): JsonObject? = raw[key] as? JsonObject

    /** The raw items at [key] that belong to [teamId]. */
    fun rawFor(key: String, teamId: String): List<JsonObject> =
        (raw[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .filter { (it["teamId"] as? kotlinx.serialization.json.JsonPrimitive)?.content == teamId }

    fun team(id: String?): Team? = teams.firstOrNull { it.id == id }
    fun project(id: String?): Project? = projects.firstOrNull { it.id == id }
    fun service(id: String?): Service? = services.firstOrNull { it.id == id }
    fun deployment(id: String?): Deployment? = deployments.firstOrNull { it.id == id }
    fun cluster(id: String?): Cluster? = clusters.firstOrNull { it.id == id }

    fun servicesOf(projectId: String) = services.filter { it.projectId == projectId }
    fun deploymentsOf(serviceId: String) =
        deployments.filter { it.serviceId == serviceId }.sortedByDescending { it.createdAt }
}
