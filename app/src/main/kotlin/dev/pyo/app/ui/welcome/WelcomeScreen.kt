package dev.pyo.app.ui.welcome

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pyo.app.data.Account
import dev.pyo.app.data.CLOUD_URL
import dev.pyo.app.data.PendingSignIn
import dev.pyo.app.data.PyoException
import dev.pyo.app.data.Session
import dev.pyo.app.data.SignIn
import dev.pyo.app.data.SignInPoll
import dev.pyo.app.data.Vault
import dev.pyo.app.data.hostOf
import dev.pyo.app.ui.theme.PyoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The first page: Pyo Cloud or a self-hosted Pyo's address, both on one
 * screen. Then the code to approve in the browser while the app waits.
 * [onCancel] is set when another account is already signed in.
 */
@Composable
fun WelcomeScreen(onSignedIn: suspend (Account) -> Unit, onCancel: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<PendingSignIn?>(null) }

    fun begin(url: String) {
        error = null
        busy = url
        scope.launch {
            try {
                SignIn.check(url)
                val p = SignIn.start(url)
                pending = p
                openPage(context, p.page)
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
        Text("Pyo", fontSize = 40.sp, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Sign in to see and manage your projects, services, databases and servers.",
            style = MaterialTheme.typography.bodyLarge,
            color = PyoColors.Muted,
        )
        Spacer(Modifier.height(32.dp))

        Choice(
            icon = { Icon(Icons.Outlined.Cloud, null, tint = PyoColors.Text) },
            title = "Pyo Cloud",
            body = "Sign in at cloud.pyo.dev.",
        ) {
            Button(
                onClick = { begin(CLOUD_URL) },
                enabled = busy == null,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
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
            icon = { Icon(Icons.Outlined.Dns, null, tint = PyoColors.Text) },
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
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = PyoColors.Border,
                    focusedBorderColor = PyoColors.Blue,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = go,
                enabled = busy == null && address.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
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
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(PyoColors.Card).border(1.dp, PyoColors.Border, shape).padding(16.dp),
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

/** The code to type on the sign-in page, while the app polls for the key. */
@Composable
private fun Waiting(
    pending: PendingSignIn,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onDone: suspend (SignInPoll.Done) -> Unit,
    onError: (String) -> Unit,
) {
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
                if (e.status in 400..499) { onError(e.message.orEmpty()); return@LaunchedEffect }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Approve this sign-in", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "On the page that opened for ${hostOf(pending.url)}, enter this code.",
            style = MaterialTheme.typography.bodyLarge,
            color = PyoColors.Muted,
        )
        Spacer(Modifier.height(28.dp))
        Text(
            pending.code,
            fontFamily = FontFamily.Monospace,
            fontSize = 36.sp,
            letterSpacing = 6.sp,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(PyoColors.Card)
                .border(1.dp, PyoColors.Border, RoundedCornerShape(12.dp)).padding(horizontal = 24.dp, vertical = 14.dp),
        )
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = PyoColors.Muted)
            Spacer(Modifier.size(8.dp))
            Text("Waiting for approval. The code works for 10 minutes.", color = PyoColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(28.dp))
        Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Open the sign-in page again")
        }
        TextButton(onClick = onCancel) { Text("Cancel", color = PyoColors.Muted) }
    }
}

@Composable
private fun Spinner() =
    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = PyoColors.Text, trackColor = ButtonDefaults.buttonColors().containerColor)

private fun openPage(context: Context, url: String) {
    CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, Uri.parse(url))
}
