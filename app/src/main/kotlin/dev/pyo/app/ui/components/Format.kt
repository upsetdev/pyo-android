package dev.pyo.app.ui.components

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "just now", "14m ago", "3h ago", "2d ago", then the date. [ms] is milliseconds since 1970. */
fun ago(ms: Long?, now: Long = System.currentTimeMillis()): String {
    if (ms == null || ms <= 0) return ""
    val s = (now - ms) / 1000
    return when {
        s < 45 -> "just now"
        s < 3600 -> "${s / 60}m ago"
        s < 86_400 -> "${s / 3600}h ago"
        s < 30 * 86_400 -> "${s / 86_400}d ago"
        else -> date(ms)
    }
}

fun date(ms: Long): String = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(ms))

fun dateTime(ms: Long): String = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))

fun time(ms: Long): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))

/** "1m 20s" for a duration in milliseconds. */
fun duration(ms: Long): String {
    val s = ms / 1000
    return when {
        s < 60 -> "${s}s"
        s < 3600 -> "${s / 60}m ${s % 60}s"
        else -> "${s / 3600}h ${(s % 3600) / 60}m"
    }
}

/** 1536 → "1.5 GB" for a size in MiB. */
fun mib(v: Number): String {
    val m = v.toDouble()
    return if (m >= 1024) "%.1f GB".format(m / 1024) else "${m.toInt()} MB"
}

/** A deployment's name: its commit or tag, else how and when it started ("Manual deploy, 5 Dec 2026, 09:36"). */
fun deployTitle(d: dev.pyo.app.data.Deployment): String =
    d.revisionLabel.ifBlank { "${humanize(d.trigger)} deploy, ${dateTime(d.createdAt)}" }

fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

/** Reads a string field from raw JSON, or null. */
fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString || it.content != "null" }?.content

fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong()

fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()

fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
