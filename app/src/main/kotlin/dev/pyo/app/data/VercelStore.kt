package dev.pyo.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vercelStore by preferencesDataStore("vercel")
private val SEALED = stringPreferencesKey("token")

/** The Vercel token on this phone, encrypted with the Keystore. */
class VercelStore(private val context: Context) {

    /** The token, or null when none is saved. */
    val token: Flow<String?> = context.vercelStore.data.map { p ->
        p[SEALED]?.let { Vault.open(it) }
    }

    suspend fun save(token: String) {
        val sealed = Vault.seal(token)
        context.vercelStore.edit { it[SEALED] = sealed }
    }

    suspend fun clear() {
        context.vercelStore.edit { it.remove(SEALED) }
    }

    suspend fun current(): String? = token.first()
}
