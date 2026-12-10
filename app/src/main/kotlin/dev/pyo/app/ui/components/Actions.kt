package dev.pyo.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pyo.app.ui.icons.Ph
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
                (res["warning"] as? JsonPrimitive)?.content?.let { snackbar.showSnackbar(it, actionLabel = ToastWarn) }
                    ?: success?.let { snackbar.showSnackbar(it, actionLabel = ToastOk) }
                done(res)
            } catch (e: PyoException) {
                if (e.needsConfirm) {
                    confirm.value = Pending(e.message.orEmpty()) {
                        this@Actions.run(op, JsonObject(fields + ("confirm" to JsonPrimitive(true))), success, done)
                    }
                } else snackbar.showSnackbar(e.message.orEmpty(), actionLabel = ToastErr)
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
                success?.let { snackbar.showSnackbar(it, actionLabel = ToastOk) }
            } catch (e: PyoException) {
                snackbar.showSnackbar(e.message.orEmpty(), actionLabel = ToastErr)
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

// Message kinds, carried on the snackbar's action label, which the toast host
// reads and never shows. Plain showSnackbar calls keep working without one.
private const val ToastOk = "pyo-toast-ok"
private const val ToastWarn = "pyo-toast-warn"
private const val ToastErr = "pyo-toast-err"

/**
 * The dashboard's toast (pyo dash/src/components/ui/Toaster.tsx): a dark pill
 * with a coloured mark, at the bottom of the screen.
 */
@Composable
fun PyoSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        val kind = data.visuals.actionLabel
        val (icon, tint) = when (kind) {
            ToastErr -> Ph.WarningCircleFill to PyoColors.Red
            ToastWarn -> Ph.WarningCircleFill to PyoColors.Amber
            else -> Ph.CheckCircleFill to PyoColors.Green
        }
        Snackbar(
            containerColor = Color(0xFF171717),
            contentColor = Color.White,
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    data.visuals.message,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    color = Color.White,
                )
            }
        }
    }
}

/**
 * The dashboard's dialog (pyo dash/src/components/ui/Dialog.tsx): a panel on
 * the page color with a thin edge and 16 dp corners, its actions on the
 * right in a footer. A [title] with text, fields or lists in [content].
 */
@Composable
fun PyoDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String? = null,
    danger: Boolean = false,
    confirmEnabled: Boolean = true,
    onConfirm: (() -> Unit)? = null,
    content: @Composable () -> Unit = {},
) {
    PyoDialog(
        title = { Text(title) },
        onDismiss = onDismiss,
        content = content,
        confirmButton = {
            if (confirmLabel != null) {
                PyoButton(small = true, danger = danger, enabled = confirmEnabled, onClick = { onConfirm?.invoke() }) {
                    Text(confirmLabel, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                }
            }
        },
        dismissButton = {
            PyoGhostButton(small = true, onClick = onDismiss) {
                Text("Cancel", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            }
        },
    )
}

/** [PyoDialog] with its own title and buttons, for dialogs that need them. */
@Composable
fun PyoDialog(
    title: @Composable () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
    confirmButton: @Composable () -> Unit = {},
    dismissButton: @Composable () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.border(1.dp, PyoColors.CardBorder, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        containerColor = PyoColors.Background,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        title = {
            CompositionLocalProvider(
                LocalTextStyle provides MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                ),
            ) { title() }
        },
        text = {
            Box(Modifier.fillMaxWidth()) { content() }
        },
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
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
    PyoDialog(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (danger) {
                    Icon(Ph.WarningFill, contentDescription = null, tint = PyoColors.Red, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(title)
            }
        },
        onDismiss = onDismiss,
        content = {
            Text(body, style = MaterialTheme.typography.bodyMedium, color = PyoColors.Muted)
        },
        confirmButton = {
            PyoButton(small = true, danger = danger, onClick = { onConfirm(); onDismiss() }) {
                Text(confirm, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            }
        },
        dismissButton = {
            PyoGhostButton(small = true, onClick = onDismiss) {
                Text("Cancel", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            }
        },
    )
}
