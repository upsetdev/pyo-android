package dev.pyo.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One JSON parser for the whole app. Newer Pyos add fields, so unknown keys are fine. */
val PyoJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
    isLenient = true
}

/**
 * What went wrong, in words a person can act on. [needsConfirm] is a 409
 * that goes through when the same request is sent again with `confirm: true`.
 */
class PyoException(
    message: String,
    val status: Int = 0,
    val needsConfirm: Boolean = false,
) : Exception(message)

private val JSON = "application/json".toMediaType()

/** Shared by every account: one connection pool. */
val Http: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .pingInterval(30, TimeUnit.SECONDS)
    .build()

/**
 * Pyo's API at [baseUrl] (for example `https://cloud.pyo.dev`), with an API
 * key. Paths are under `/api/v1` unless they start with `/api/`.
 */
class PyoApi(val baseUrl: String, private val token: String?) {

    fun url(path: String, query: Map<String, String?> = emptyMap()): HttpUrl {
        val full = if (path.startsWith("/api/")) path else "/api/v1$path"
        val b = (baseUrl.trimEnd('/') + full).toHttpUrlOrNull()?.newBuilder()
            ?: throw PyoException("That address isn't valid.")
        query.forEach { (k, v) -> if (v != null) b.addQueryParameter(k, v) }
        return b.build()
    }

    suspend fun get(path: String, query: Map<String, String?> = emptyMap()): JsonElement =
        send("GET", path, query, null)

    suspend fun post(path: String, body: JsonElement? = null, query: Map<String, String?> = emptyMap()): JsonElement =
        send("POST", path, query, body ?: JsonObject(emptyMap()))

    suspend fun patch(path: String, body: JsonElement): JsonElement = send("PATCH", path, emptyMap(), body)

    suspend fun put(path: String, body: JsonElement): JsonElement = send("PUT", path, emptyMap(), body)

    suspend fun delete(path: String, query: Map<String, String?> = emptyMap()): JsonElement =
        send("DELETE", path, query, null)

    /**
     * Runs one of Pyo's operations (`POST /ops`): [op] is its name, such as
     * `restartService`, and [fields] the rest of its body.
     */
    suspend fun op(op: String, fields: JsonObject = JsonObject(emptyMap())): JsonObject {
        val body = buildJsonObject {
            put("op", op)
            fields.forEach { (k, v) -> put(k, v) }
        }
        return post("/ops", body).let { it as? JsonObject ?: JsonObject(emptyMap()) }
    }

    /** Opens a WebSocket (logs that follow, terminals). The key goes in the header. */
    fun webSocket(path: String, query: Map<String, String?>, listener: WebSocketListener): WebSocket {
        val http = url(path, query)
        val ws = http.newBuilder().scheme(if (http.isHttps) "https" else "http").build()
        val req = Request.Builder().url(ws).apply {
            if (token != null) header("Authorization", "Bearer $token")
        }.build()
        return Http.newWebSocket(req, listener)
    }

    private suspend fun send(
        method: String,
        path: String,
        query: Map<String, String?>,
        body: JsonElement?,
    ): JsonElement = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url(path, query))
            .method(method, body?.toString()?.toRequestBody(JSON))
            .header("Accept", "application/json")
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .build()
        val res: Response = try {
            Http.newCall(req).execute()
        } catch (e: IOException) {
            throw PyoException("Can't reach ${hostOf(baseUrl)}. Check the address and your connection.")
        }
        res.use { r ->
            val text = r.body.string()
            if (!r.isSuccessful) throw errorFrom(r.code, text)
            if (text.isBlank()) JsonNull else try {
                wholeNumbers(PyoJson.parseToJsonElement(text))
            } catch (e: Exception) {
                throw PyoException("${hostOf(baseUrl)} didn't answer like a Pyo. Check the address.")
            }
        }
    }

    private fun errorFrom(code: Int, text: String): PyoException {
        val obj = runCatching { PyoJson.parseToJsonElement(text).jsonObject }.getOrNull()
        val message = (obj?.get("error") as? JsonPrimitive)?.content
        val confirm = (obj?.get("needsConfirm") as? JsonPrimitive)?.booleanOrNull == true
        return PyoException(
            message ?: when (code) {
                401 -> "Your sign-in has ended. Sign in again."
                403 -> "You don't have access to this."
                404 -> "This isn't there anymore."
                in 500..599 -> "Pyo had a problem. Try again in a moment."
                else -> "The request failed. Try again."
            },
            code,
            confirm,
        )
    }
}

fun hostOf(url: String): String = url.toHttpUrlOrNull()?.host ?: url

/**
 * Pyo writes some counts it gets from Rust as decimals ("612.0"). The app
 * reads those as whole numbers, which fail on a decimal point and would drop
 * the whole item. Whole-valued decimals become plain integers here; real
 * fractions stay as they are.
 */
fun wholeNumbers(el: JsonElement): JsonElement = when (el) {
    is JsonObject -> JsonObject(el.mapValues { wholeNumbers(it.value) })
    is kotlinx.serialization.json.JsonArray -> kotlinx.serialization.json.JsonArray(el.map { wholeNumbers(it) })
    is JsonPrimitive -> {
        val c = el.content
        if (!el.isString && c.endsWith(".0") && c.dropLast(2).let { it.isNotEmpty() && it.trimStart('-').all(Char::isDigit) }) {
            JsonPrimitive(c.dropLast(2).toLong())
        } else el
    }
    else -> el
}
