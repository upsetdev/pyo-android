package dev.pyo.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.Constraints
import dev.pyo.app.MainActivity
import dev.pyo.app.PyoApp
import dev.pyo.app.data.Deployment
import dev.pyo.app.data.PyoApi
import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.Vault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.TimeUnit

// Failed deploys. A background check runs about every 15 minutes, asks each
// account's Pyo for its deployments, and shows a notification for each new
// failure. Tapping it opens that deployment. The first check only records
// what has already failed, so installing the app doesn't flood the phone.

/** A deployment the app should open, set by a notification tap. */
object OpenRequests {
    const val EXTRA_DEPLOYMENT = "deployment"
    val deployment = MutableStateFlow<String?>(null)
}

private const val CHANNEL = "deploys"
private const val WORK = "failed-deploy-check"
private const val MAX_NOTICES = 3
private const val MAX_SEEN = 500

private val Context.failureStore by preferencesDataStore("failures")
private val SEEN = stringSetPreferencesKey("seen")
private val PRIMED = booleanPreferencesKey("primed")

fun createDeployChannel(context: Context) {
    val channel = NotificationChannel(CHANNEL, "Failed deploys", NotificationManager.IMPORTANCE_DEFAULT)
    channel.description = "Shown when a deployment of one of your services fails."
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
}

fun scheduleFailureChecks(context: Context) {
    val work = PeriodicWorkRequestBuilder<FailureWorker>(15, TimeUnit.MINUTES)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, work)
}

class FailureWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as PyoApp
        val store = applicationContext.failureStore
        val prefs = store.data.first()
        val seen = (prefs[SEEN] ?: emptySet()).toMutableSet()
        val primed = prefs[PRIMED] == true
        var shown = 0

        for (account in app.accounts.all.first()) {
            val token = Vault.open(account.sealedKey) ?: continue
            val state = runCatching { PyoApi(account.url, token).get("/state") as? JsonObject }.getOrNull() ?: continue
            val names = (state["services"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                .associate { (it["id"]?.jsonPrimitive?.content.orEmpty()) to (it["name"]?.jsonPrimitive?.content.orEmpty()) }
            val failed = (state["deployments"] as? JsonArray).orEmpty().mapNotNull { el ->
                runCatching { PyoJson.decodeFromJsonElement(Deployment.serializer(), el) }.getOrNull()
            }.filter { it.status == "failed" }

            if (!primed) {
                failed.forEach { seen += it.id }
                continue
            }
            for (d in failed) {
                val key = account.id + ":" + d.id
                if (key in seen) continue
                seen += key
                if (shown < MAX_NOTICES) {
                    notifyFailure(applicationContext, account.label, names[d.serviceId] ?: "A service", d)
                    shown++
                }
            }
        }

        store.edit {
            it[SEEN] = seen.toList().takeLast(MAX_SEEN).toSet()
            it[PRIMED] = true
        }
        return Result.success()
    }
}

private fun notifyFailure(context: Context, account: String, service: String, d: Deployment) {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
    val open = Intent(context, MainActivity::class.java)
        .putExtra(OpenRequests.EXTRA_DEPLOYMENT, d.id)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val pending = PendingIntent.getActivity(
        context,
        d.id.hashCode(),
        open,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val text = d.failure?.message?.takeIf { it.isNotBlank() } ?: "Open the deployment to see its logs."
    val note = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_notify_error)
        .setContentTitle("Deploy failed: $service")
        .setContentText("$account · $text")
        .setStyle(NotificationCompat.BigTextStyle().bigText("$account · $text"))
        .setContentIntent(pending)
        .setAutoCancel(true)
        .build()
    NotificationManagerCompat.from(context).notify(d.id.hashCode(), note)
}
