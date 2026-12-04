package dev.pyo.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Pyo Cloud's address. */
const val CLOUD_URL = "https://cloud.pyo.dev"

/** A Pyo the app is signed in to. The API key is kept encrypted, see [Vault]. */
@Serializable
data class Account(
    val id: String,
    val url: String,
    val userName: String = "",
    val email: String = "",
    /** The API key, encrypted with the phone's Keystore. */
    val sealedKey: String,
    /** The team last open on this account. */
    val teamId: String? = null,
) {
    val isCloud: Boolean get() = url.trimEnd('/') == CLOUD_URL
    val label: String get() = if (isCloud) "Pyo Cloud" else hostOf(url)
}

@Serializable
private data class Saved(val accounts: List<Account> = emptyList(), val current: String? = null)

private val Context.store by preferencesDataStore("accounts")
private val KEY = stringPreferencesKey("accounts")

/** The accounts on this phone and which one is open. */
class Accounts(private val context: Context) {

    private fun read(raw: String?): Saved =
        raw?.let { runCatching { PyoJson.decodeFromString(Saved.serializer(), it) }.getOrNull() } ?: Saved()

    val all: Flow<List<Account>> = context.store.data.map { read(it[KEY]).accounts }

    val current: Flow<Account?> = context.store.data.map { p ->
        val s = read(p[KEY])
        s.accounts.firstOrNull { it.id == s.current } ?: s.accounts.firstOrNull()
    }

    suspend fun currentNow(): Account? = current.first()

    private suspend fun update(f: (Saved) -> Saved) {
        context.store.edit { p ->
            p[KEY] = PyoJson.encodeToString(Saved.serializer(), f(read(p[KEY])))
        }
    }

    /** Adds or replaces the account for [account]'s address and opens it. */
    suspend fun add(account: Account) = update { s ->
        val rest = s.accounts.filterNot { it.url == account.url && it.email == account.email }
        Saved(rest + account, account.id)
    }

    suspend fun open(id: String) = update { it.copy(current = id) }

    suspend fun setTeam(accountId: String, teamId: String) = update { s ->
        s.copy(accounts = s.accounts.map { if (it.id == accountId) it.copy(teamId = teamId) else it })
    }

    suspend fun remove(id: String) = update { s ->
        val rest = s.accounts.filterNot { it.id == id }
        Saved(rest, if (s.current == id) rest.firstOrNull()?.id else s.current)
    }
}

/**
 * Encrypts API keys with an AES key that lives in the Android Keystore and
 * never leaves it.
 */
object Vault {
    private const val ALIAS = "pyo-api-keys"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    fun seal(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(plain.toByteArray())
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun open(sealed: String): String? = runCatching {
        val all = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all.copyOfRange(0, 12)))
        String(c.doFinal(all.copyOfRange(12, all.size)))
    }.getOrNull()
}
