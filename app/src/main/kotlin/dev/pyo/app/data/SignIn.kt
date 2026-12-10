package dev.pyo.app.data

import android.os.Build
import dev.pyo.app.BuildConfig
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import java.security.SecureRandom

/** A sign-in waiting for approval in the browser. */
data class PendingSignIn(
    val url: String,
    val id: String,
    val code: String,
    val verifier: String,
    /** The page where the code is typed. */
    val page: String,
    /** Seconds between polls. */
    val interval: Long,
)

/** The outcome of one poll. */
sealed interface SignInPoll {
    data object Waiting : SignInPoll
    data class Done(val token: String, val name: String, val email: String) : SignInPoll
}

/**
 * Signs in the way `pyo login` does: the phone asks for a sign-in, the
 * person approves it in the browser with the code shown on the phone, and
 * the phone polls until it gets its API key.
 */
object SignIn {

    /** Turns what someone typed into a Pyo address, or null when it can't be one. */
    fun normalize(input: String): String? {
        val t = input.trim().trimEnd('/')
        if (t.isEmpty()) return null
        val withScheme = if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
        val u = withScheme.toHttpUrlOrNull() ?: return null
        if (u.host.isBlank()) return null
        val port = if (u.port == 443 && u.isHttps || u.port == 80 && !u.isHttps) "" else ":${u.port}"
        return "${u.scheme}://${u.host}$port"
    }

    /** Checks [url] answers like a Pyo and returns its version. */
    suspend fun check(url: String): String {
        val meta = PyoApi(url, null).get("/meta") as? JsonObject
        return (meta?.get("version") as? JsonPrimitive)?.content
            ?: throw PyoException("${hostOf(url)} didn't answer like a Pyo. Check the address.")
    }

    suspend fun start(url: String): PendingSignIn {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = bytes.joinToString("") { "%02x".format(it) }
        val challenge = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val body = buildJsonObject {
            put("challenge", challenge)
            put("name", deviceName())
            put("client", "pyo-android ${BuildConfig.VERSION_NAME} on Android ${Build.VERSION.RELEASE}")
        }
        val res = PyoApi(url, null).post("/api/cli/start", body).jsonObject
        val id = res["id"]!!.jsonPrimitive.content
        return PendingSignIn(
            url = url,
            id = id,
            code = res["code"]!!.jsonPrimitive.content,
            verifier = verifier,
            page = "$url/cli-login?id=${java.net.URLEncoder.encode(id, "UTF-8")}",
            interval = (res["interval"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 2,
        )
    }

    suspend fun poll(p: PendingSignIn): SignInPoll {
        val body = buildJsonObject {
            put("id", p.id)
            put("verifier", p.verifier)
        }
        val res = PyoApi(p.url, null).post("/api/cli/token", body).jsonObject
        val token = (res["token"] as? JsonPrimitive)?.content ?: return SignInPoll.Waiting
        val user = res["user"] as? JsonObject
        return SignInPoll.Done(
            token = token,
            name = (user?.get("name") as? JsonPrimitive)?.content.orEmpty(),
            email = (user?.get("email") as? JsonPrimitive)?.content.orEmpty(),
        )
    }

    /**
     * Why a waiting sign-in ended, in words for the phone. Pyo's own messages
     * tell the person to run `pyo login` again.
     */
    fun ended(status: Int, message: String): String = when (status) {
        410 -> "This sign-in expired. Start again."
        403 -> "This sign-in was refused in the browser."
        else -> message.ifBlank { "This sign-in ended. Start again." }
    }

    private fun deviceName(): String {
        val model = Build.MODEL.orEmpty().take(30)
        return if (model.isBlank()) "Android phone" else "$model (Android)"
    }
}
