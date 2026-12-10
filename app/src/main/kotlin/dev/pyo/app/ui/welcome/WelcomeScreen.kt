package dev.pyo.app.ui.welcome

import dev.pyo.app.ui.icons.Marks
import dev.pyo.app.ui.icons.Ph
import dev.pyo.app.ui.theme.PyoFonts
import dev.pyo.app.ui.components.SecondaryButton
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pyo.app.MainActivity
import dev.pyo.app.data.Account
import dev.pyo.app.data.CLOUD_URL
import dev.pyo.app.data.PendingSignIn
import dev.pyo.app.data.PyoException
import dev.pyo.app.data.Session
import dev.pyo.app.data.SignIn
import dev.pyo.app.data.SignInPoll
import dev.pyo.app.data.Vault
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The first page: Pyo Cloud or a self-hosted Pyo's address, both on one
 * screen. Then the code, which stays on screen until the person opens the
 * sign-in page from it, and the wait for their approval there.
 * [onCancel] is set when another account is already signed in.
 */
@Composable
fun WelcomeScreen(onSignedIn: suspend (Account) -> Unit, onCancel: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var address by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    // Saved, so a rotation or the phone closing the app behind the browser
    // doesn't lose a sign-in that is waiting for approval.
    var pending by rememberSaveable(stateSaver = PendingSaver) { mutableStateOf<PendingSignIn?>(null) }

    fun begin(url: String) {
        error = null
        busy = url
        scope.launch {
            try {
                SignIn.check(url)
                // The code comes first. The browser opens from its page, so the
                // person has seen the code before the sign-in page covers it.
                pending = SignIn.start(url)
            } catch (e: PyoException) {
                error = e.message
            } finally {
                busy = null
            }
        }
    }

    val p = pending
    if (p != null) {
        Waiting(
            pending = p,
            onOpen = { openPage(context, p.page) },
            onCancel = { pending = null },
            onDone = { done ->
                val account = Account(
                    id = Session.newId("acc"),
                    url = p.url,
                    userName = done.name,
                    email = done.email,
                    sealedKey = Vault.seal(done.token),
                )
                returnToApp(context)
                onSignedIn(account)
            },
            onError = { pending = null; error = it },
        )
        return
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (onCancel != null) TextButton(onClick = onCancel) { Text("Cancel", color = PyoColors.Muted) }
        Spacer(Modifier.height(24.dp))
        Icon(Marks.Pyo, contentDescription = "Pyo", tint = PyoColors.Text, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(18.dp))
        Text("Sign in to Pyo", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Sign in to see and manage your projects, services, databases and servers.",
            style = MaterialTheme.typography.bodyLarge,
            color = PyoColors.Muted,
        )
        Spacer(Modifier.height(32.dp))

        Choice(
            icon = { Icon(Ph.Cloud, null, tint = PyoColors.Text) },
            title = "Pyo Cloud",
            body = "Sign in at cloud.pyo.dev.",
        ) {
            Button(
                onClick = { begin(CLOUD_URL) },
                enabled = busy == null,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (busy == CLOUD_URL) Spinner() else Text("Continue with Pyo Cloud")
            }
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f), color = PyoColors.Border)
            Text("or", color = PyoColors.Faint, modifier = Modifier.padding(horizontal = 12.dp))
            HorizontalDivider(Modifier.weight(1f), color = PyoColors.Border)
        }

        Choice(
            icon = { Icon(Ph.HardDrives, null, tint = PyoColors.Text) },
            title = "Self-hosted Pyo",
            body = "Enter the address you open your Pyo dashboard at.",
        ) {
            val go = {
                val url = SignIn.normalize(address)
                if (url == null) error = "Enter an address like pyo.example.com." else begin(url)
            }
            OutlinedTextField(
                value = address,
                onValueChange = { address = it; error = null },
                placeholder = { Text("pyo.example.com", color = PyoColors.Faint) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { go() }),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = PyoColors.Border,
                    focusedBorderColor = PyoColors.Blue,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                onClick = go,
                enabled = busy == null && address.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (busy != null && busy != CLOUD_URL) Spinner() else Text("Continue", color = PyoColors.Text)
            }
        }

        if (error != null) {
            Spacer(Modifier.height(16.dp))
            Text(error!!, color = PyoColors.Red, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Choice(
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(PyoColors.Card).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.size(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = PyoColors.Muted)
        Spacer(Modifier.height(14.dp))
        content()
    }
}

/**
 * The code to enter on the sign-in page, while the app polls for the key.
 * Nothing opens by itself: the button copies the code and opens the page.
 * The page is a title, the code, that button and Cancel, with no text to read.
 */
@Composable
private fun Waiting(
    pending: PendingSignIn,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onDone: suspend (SignInPoll.Done) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    BackHandler(onBack = onCancel)
    LaunchedEffect(pending.id) {
        while (true) {
            delay(pending.interval * 1000)
            try {
                when (val r = SignIn.poll(pending)) {
                    is SignInPoll.Done -> { onDone(r); return@LaunchedEffect }
                    SignInPoll.Waiting -> Unit
                }
            } catch (e: PyoException) {
                // A dropped connection is retried. Pyo's own refusals end the wait.
                if (e.status in 400..499) { onError(SignIn.ended(e.status, e.message.orEmpty())); return@LaunchedEffect }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Approve this sign-in", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Text(
            pending.code,
            fontFamily = PyoFonts.Mono,
            fontSize = 32.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 4.sp,
            // Without its own line height the code would sit in the 20 sp
            // line of body text.
            lineHeight = 40.sp,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PyoColors.Card).padding(vertical = 20.dp),
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { copyCode(context, pending.code); onOpen() },
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text("Copy code and open sign-in page")
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onCancel) { Text("Cancel", color = PyoColors.Muted) }
    }
}

@Composable
private fun Spinner() =
    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = PyoColors.Text, trackColor = ButtonDefaults.buttonColors().containerColor)

private fun openPage(context: Context, url: String) {
    CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, Uri.parse(url))
}

private fun copyCode(context: Context, code: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Pyo sign-in code", code))
}

/**
 * Closes the sign-in page the app opened, once the sign-in is approved. The
 * page sits on top of the app in the same task, so opening the app's own
 * screen again clears it away. When the person is already back, nothing changes.
 */
private fun returnToApp(context: Context) {
    runCatching {
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }
}

/** A waiting sign-in as plain values, so it can be saved with the screen. */
private val PendingSaver = listSaver<PendingSignIn?, Any>(
    save = { p -> if (p == null) emptyList() else listOf(p.url, p.id, p.code, p.verifier, p.page, p.interval) },
    restore = { v ->
        if (v.size < 6) null
        else PendingSignIn(
            url = v[0] as String,
            id = v[1] as String,
            code = v[2] as String,
            verifier = v[3] as String,
            page = v[4] as String,
            interval = v[5] as Long,
        )
    },
)
