package dev.pyo.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Request
import java.io.IOException

// Vercel's API, read only. The token stays on this phone: requests go from
// the app to api.vercel.com and never through Pyo.

@Serializable
data class VercelProject(
    val id: String = "",
    val name: String = "",
    val framework: String? = null,
    val updatedAt: Long = 0,
)

@Serializable
data class VercelDeployment(
    val uid: String = "",
    val name: String = "",
    val url: String? = null,
    val state: String = "",
    val created: Long = 0,
    val target: String? = null,
    /** Git details Vercel keeps, such as githubCommitMessage. */
    val meta: JsonObject = JsonObject(emptyMap()),
) {
    private fun metaLine(key: String) =
        (meta[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }

    /** What to call it: its commit message, else its address, else its project's name. */
    val title: String get() = metaLine("githubCommitMessage") ?: metaLine("gitlabCommitMessage") ?: url ?: name
}

@Serializable
private data class VercelProjects(val projects: List<VercelProject> = emptyList())

@Serializable
private data class VercelDeployments(val deployments: List<VercelDeployment> = emptyList())

class VercelApi(private val token: String) {

    suspend fun projects(): List<VercelProject> = get("/v10/projects?limit=100") { el ->
        if (el is JsonArray) PyoJson.decodeFromJsonElement(ListSerializer(VercelProject.serializer()), el)
        else PyoJson.decodeFromJsonElement(VercelProjects.serializer(), el).projects
    }

    suspend fun deployments(projectId: String): List<VercelDeployment> =
        get("/v7/deployments?projectId=$projectId&limit=30") { el ->
            PyoJson.decodeFromJsonElement(VercelDeployments.serializer(), el).deployments
        }

    private suspend fun <T> get(path: String, decode: (JsonElement) -> T): T = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://api.vercel.com$path")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        val res = try {
            Http.newCall(req).execute()
        } catch (e: IOException) {
            throw PyoException("Can't reach Vercel. Check your connection.")
        }
        res.use { r ->
            val text = r.body.string()
            when {
                r.code == 401 || r.code == 403 -> throw PyoException("Vercel rejected this token. Check it and try again.", r.code)
                !r.isSuccessful -> throw PyoException("Vercel didn't answer. Try again in a moment.", r.code)
            }
            decode(PyoJson.parseToJsonElement(text))
        }
    }
}
