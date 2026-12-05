package dev.pyo.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.pyo.app.notify.OpenRequests
import dev.pyo.app.data.Account
import dev.pyo.app.data.Session
import dev.pyo.app.data.Vault
import dev.pyo.app.ui.MainShell
import dev.pyo.app.ui.theme.PyoColors
import dev.pyo.app.ui.theme.PyoTheme
import dev.pyo.app.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is dark only: light status and navigation bar icons whatever the phone's setting.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        readOpenRequest(intent)
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        val accounts = (application as PyoApp).accounts
        setContent {
            PyoTheme {
                Box(Modifier.fillMaxSize().background(PyoColors.Background)) {
                    Root(accounts)
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        readOpenRequest(intent)
    }

    private fun readOpenRequest(intent: android.content.Intent?) {
        intent?.getStringExtra(OpenRequests.EXTRA_DEPLOYMENT)?.let { OpenRequests.deployment.value = it }
    }
}

/** Until the saved accounts are read, nothing is drawn, so the welcome page never flashes. */
private object Unread

@Composable
private fun Root(accounts: dev.pyo.app.data.Accounts) {
    val scope = rememberCoroutineScope()
    val current by accounts.current.collectAsState(initial = Unread)
    var adding by remember { mutableStateOf(false) }

    val signedIn: suspend (Account) -> Unit = { a ->
        accounts.add(a)
        adding = false
    }

    when (val a = current) {
        Unread -> Unit
        null -> WelcomeScreen(onSignedIn = signedIn)
        is Account -> {
            if (adding) {
                WelcomeScreen(onSignedIn = signedIn, onCancel = { adding = false })
                return
            }
            val token = remember(a.id) { Vault.open(a.sealedKey) }
            if (token == null) {
                // The phone's key store lost the key (a restore to a new phone): sign in again.
                scope.launch { accounts.remove(a.id) }
                return
            }
            val session = remember(a.id) { Session(a, token, accounts) }
            MainShell(
                session = session,
                accounts = accounts,
                onAddAccount = { adding = true },
            )
        }
    }
}
