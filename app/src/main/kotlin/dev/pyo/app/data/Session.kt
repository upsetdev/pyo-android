package dev.pyo.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import java.security.SecureRandom

/** Where the last refresh left things. */
sealed interface Reach {
    data object Ok : Reach
    /** Pyo can't be reached right now. The last snapshot stays on screen. */
    data class Unreachable(val message: String) : Reach
    /** The key was revoked or expired. */
    data object SignedOut : Reach
}

/**
 * The open account: its API, its latest snapshot and the team on screen.
 * Screens read [snapshot] and change things with [op], which refreshes the
 * snapshot once Pyo accepts the change.
 */
class Session(val account: Account, token: String, private val accounts: Accounts) {
    val api = PyoApi(account.url, token)

    private val _snapshot = MutableStateFlow<Snapshot?>(null)
    val snapshot: StateFlow<Snapshot?> = _snapshot.asStateFlow()

    private val _reach = MutableStateFlow<Reach>(Reach.Ok)
    val reach: StateFlow<Reach> = _reach.asStateFlow()

    private val _teamId = MutableStateFlow(account.teamId)
    val teamId: StateFlow<String?> = _teamId.asStateFlow()

    private val lock = Mutex()

    /** Fetches a new snapshot. Errors land in [reach], never thrown. */
    suspend fun refresh() = lock.withLock {
        try {
            val s = Snapshot(api.get("/state") as? JsonObject ?: JsonObject(emptyMap()))
            _snapshot.value = s
            _reach.value = Reach.Ok
            if (s.teams.none { it.id == _teamId.value }) _teamId.value = s.teams.firstOrNull()?.id
        } catch (e: PyoException) {
            _reach.value = if (e.status == 401) Reach.SignedOut else Reach.Unreachable(e.message.orEmpty())
        }
    }

    suspend fun openTeam(id: String) {
        _teamId.value = id
        accounts.setTeam(account.id, id)
    }

    /**
     * Runs an operation, then refreshes. Throws [PyoException] with Pyo's
     * own message when it's refused.
     */
    suspend fun op(name: String, fields: JsonObject = JsonObject(emptyMap())): JsonObject {
        val res = api.op(name, fields)
        refresh()
        return res
    }

    companion object {
        private val rnd = SecureRandom()
        private const val LETTERS = "abcdefghijklmnopqrstuvwxyz0123456789"

        /** A new id for things the client names, such as `dpl_…` for a deployment. */
        fun newId(prefix: String): String =
            prefix + "_" + (1..16).map { LETTERS[rnd.nextInt(LETTERS.length)] }.joinToString("")
    }
}
