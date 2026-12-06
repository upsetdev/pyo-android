package dev.pyo.app.ui

import android.net.Uri

/**
 * Every screen's route. A route with an id is a pattern (`service/{id}`)
 * plus a function that fills it in (`service("svc_1")`). Each feature area
 * keeps its routes in its own object next to its graph, so areas don't
 * edit the same file.
 */
object Routes {
    // The bottom menu's tabs.
    const val HOME = "home"
    const val PROJECTS = "projects"
    const val DATABASES = "databases"
    const val ANALYTICS = "analytics"
    const val INFRA = "infra"
    const val MORE = "more"

    const val PROJECT = "project/{id}"
    fun project(id: String) = "project/${enc(id)}"

    const val SERVICE = "service/{id}"
    fun service(id: String) = "service/${enc(id)}"

    const val SERVICE_LOGS = "service/{id}/logs"
    fun serviceLogs(id: String) = "service/${enc(id)}/logs"

    const val DEPLOYMENT = "deployment/{id}"
    fun deployment(id: String) = "deployment/${enc(id)}"

    const val ACTIVITY = "activity"
}

fun enc(s: String): String = Uri.encode(s)
