package dev.pyo.app.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavHostController
import dev.pyo.app.data.PyoException
import dev.pyo.app.data.Session
import dev.pyo.app.data.Snapshot
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The open account. Every screen under the main shell can read it. */
val LocalSession = staticCompositionLocalOf<Session> { error("No session") }

/** The app's navigation. */
val LocalNav = staticCompositionLocalOf<NavHostController> { error("No nav") }

/** Short messages at the bottom of the screen. */
val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("No snackbar") }

/** The latest snapshot (never null under the main shell, which waits for the first one). */
@Composable
fun snapshot(): Snapshot = LocalSession.current.snapshot.collectAsState().value!!

/** The team on screen. */
@Composable
fun teamId(): String = LocalSession.current.teamId.collectAsState().value.orEmpty()

/**
 * Runs Pyo operations from a screen: shows Pyo's message when one is
 * refused, asks before repeating one that needs confirming, and tracks
 * whether one is running so buttons can wait.
 */
class Actions(
    private val session: Session,
    private val scope: CoroutineScope,
    private val snackbar: SnackbarHostState,
    val busy: MutableState<Boolean>,
    private val confirm: MutableState<Pending?>,
) {
    class Pending(val message: String, val run: () -> Unit)

    /**
     * Runs [op] with [fields]. [done] gets Pyo's answer, [success] is shown
     * as a short message.
     */
    fun run(
        op: String,
        fields: JsonObject = JsonObject(emptyMap()),
        success: String? = null,
        done: (JsonObject) -> Unit = {},
    ) {
        if (busy.value) return
        busy.value = true
        scope.launch {
            try {
                val res = session.op(op, fields)
                (res["warning"] as? JsonPrimitive)?.content?.let { snackbar.showSnackbar(it) }
                    ?: success?.let { snackbar.showSnackbar(it) }
                done(res)
            } catch (e: PyoException) {
                if (e.needsConfirm) {
                    confirm.value = Pending(e.message.orEmpty()) {
                        this@Actions.run(op, JsonObject(fields + ("confirm" to JsonPrimitive(true))), success, done)
                    }
                } else snackbar.showSnackbar(e.message.orEmpty())
            } finally {
                busy.value = false
            }
        }
    }

    /** Runs any suspend call against the API with the same error handling. */
    fun call(success: String? = null, block: suspend Session.() -> Unit) {
        if (busy.value) return
        busy.value = true
        scope.launch {
            try {
                session.block()
                success?.let { snackbar.showSnackbar(it) }
            } catch (e: PyoException) {
                snackbar.showSnackbar(e.message.orEmpty())
            } finally {
                busy.value = false
            }
        }
    }
}

@Composable
fun rememberActions(): Actions {
    val session = LocalSession.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val busy = remember { mutableStateOf(false) }
    val confirm = remember { mutableStateOf<Actions.Pending?>(null) }
    confirm.value?.let { p ->
        ConfirmDialog(
            title = "Are you sure?",
            body = p.message,
            confirm = "Continue",
            onConfirm = { confirm.value = null; p.run() },
            onDismiss = { confirm.value = null },
        )
    }
    return remember(session) { Actions(session, scope, snackbar, busy, confirm) }
}

/** Asks before something that can't be undone. Name the thing in [title]. */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (danger) PyoColors.Red else PyoColors.Blue)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = PyoColors.Muted) } },
        containerColor = PyoColors.CardRaised,
    )
}
