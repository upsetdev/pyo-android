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
    // Read loosely. Vercel's reference leaves the shape of these open, and
    // one odd value must not hide the whole list.
    val link: JsonElement? = null,
    val latestDeployments: JsonElement? = null,
    val targets: JsonElement? = null,
    val alias: JsonElement? = null,
) {
    private val latest: JsonObject? get() = (latestDeployments as? JsonArray)?.firstOrNull() as? JsonObject
    private val production: JsonObject? get() = (targets as? JsonObject)?.get("production") as? JsonObject
    private val repoLink: JsonObject? get() = link as? JsonObject

    /** Where the project is served: its production address, without the scheme. */
    val address: String?
        get() = (
            firstText(production?.get("alias"))
                ?: (alias as? JsonArray)?.mapNotNull { it as? JsonObject }
                    ?.firstOrNull { text(it["target"])?.uppercase() == "PRODUCTION" }
                    ?.let { text(it["domain"]) }
                ?: text(production?.get("url"))
                ?: text(latest?.get("url"))
            )?.let { bare(it) }

    /** The newest deployment's state (READY, BUILDING, ERROR…), or empty when Vercel sent none. */
    val state: String get() = text(latest?.get("readyState")) ?: text(production?.get("readyState")) ?: ""

    /** When the newest deployment was made, or 0. */
    val deployedAt: Long get() = number(latest?.get("createdAt")) ?: 0

    /** The first line of the newest deployment's commit message. */
    val commit: String?
        get() = (latest?.get("meta") as? JsonObject)?.let { meta ->
            COMMIT_KEYS.firstNotNullOfOrNull { key -> text(meta[key])?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() } }
        }

    /** The Git host it deploys from ("github"), or null when it has no repo. */
    val gitHost: String? get() = text(repoLink?.get("type"))

    /** Its repo as "org/repo". */
    val repo: String?
        get() = listOfNotNull(text(repoLink?.get("org")), text(repoLink?.get("repo"))).joinToString("/").takeIf { it.isNotBlank() }

    /** The branch that goes to production. */
    val branch: String? get() = text(repoLink?.get("productionBranch"))

    /** The framework's own name ("Next.js"), where the slug alone would read wrong ("Nextjs"). */
    val frameworkName: String?
        get() = framework?.takeIf { it.isNotBlank() }?.let { slug ->
            FRAMEWORKS[slug] ?: slug.replace('-', ' ').replaceFirstChar { it.uppercase() }
        }
}

private val COMMIT_KEYS = listOf("githubCommitMessage", "gitlabCommitMessage", "bitbucketCommitMessage")

private val FRAMEWORKS = mapOf(
    "nextjs" to "Next.js",
    "nuxtjs" to "Nuxt",
    "sveltekit" to "SvelteKit",
    "sveltekit-1" to "SvelteKit",
    "solidstart" to "SolidStart",
    "solidstart-1" to "SolidStart",
    "create-react-app" to "Create React App",
    "react-router" to "React Router",
    "tanstack-start" to "TanStack Start",
    "redwoodjs" to "RedwoodJS",
    "nestjs" to "NestJS",
    "fastapi" to "FastAPI",
    "vitepress" to "VitePress",
    "vuepress" to "VuePress",
    "docusaurus-2" to "Docusaurus",
    "blitzjs" to "Blitz.js",
    "umijs" to "UmiJS",
    "node" to "Node.js",
)

private fun text(e: JsonElement?): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

private fun number(e: JsonElement?): Long? = (e as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()?.toLong()

private fun firstText(e: JsonElement?): String? = (e as? JsonArray)?.firstNotNullOfOrNull { text(it) }

private fun bare(url: String): String = url.removePrefix("https://").removePrefix("http://").trimEnd('/')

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

    /** The branch it was built from. */
    val branch: String? get() = metaLine("githubCommitRef") ?: metaLine("gitlabCommitRef") ?: metaLine("bitbucketCommitRef")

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

    /** One project, for the card on its page. */
    suspend fun project(id: String): VercelProject = get("/v9/projects/$id") { el ->
        PyoJson.decodeFromJsonElement(VercelProject.serializer(), el)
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
