package com.oratakashi.wwm.guard.data.daemon

import com.oratakashi.wwm.guard.data.models.DaemonAddress
import com.oratakashi.wwm.guard.data.models.HistoryDto
import com.oratakashi.wwm.guard.data.models.Request
import com.oratakashi.wwm.guard.data.models.RestoreDto
import com.oratakashi.wwm.guard.data.models.SnapshotDto
import com.oratakashi.wwm.guard.data.settings.SessionStore
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.HistoryLine
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.models.RestoreResult
import com.oratakashi.wwm.guard.domain.models.then
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive

internal class DaemonGuardRepository(
    private val session: SessionStore,
    private val key: AppKey,
    scope: CoroutineScope,
    private val retryMs: Long = 3_000,
) : GuardRepository {
    @OptIn(ExperimentalCoroutinesApi::class)
    override val link: Flow<DaemonLink> = session.daemon
        .flatMapLatest { if (it == null) flowOf(DaemonLink.Disconnected) else follow(it) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), DaemonLink.Checking)

    /** Connected as long as possible, and again when the connection breaks. */
    private fun follow(address: DaemonAddress): Flow<DaemonLink> = callbackFlow {
        val open = AtomicReference<DaemonConnection?>()
        launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    DaemonConnection.open(address, key).use { c ->
                        open.set(c)
                        // Cancelled while connecting: nobody else will close it.
                        if (!isActive) return@launch
                        c.send(Request(ID, "subscribe"))
                        while (true) {
                            val m = c.receive(timeoutMs = 0)
                            (m.snapshot ?: m.ok)?.let { send(DaemonLink.Connected(statusOf(it))) }
                        }
                    }
                } catch (_: IOException) {
                    send(DaemonLink.Disconnected)
                }
                delay(retryMs)
            }
        }
        // Ends the read above, which does not notice a cancellation by itself.
        awaitClose { open.get()?.close() }
    }.flowOn(Dispatchers.IO)

    override suspend fun status() = ask(Request(ID, "snapshot"), ::statusOf)

    override suspend fun verify() = ask(Request(ID, "verify"), ::statusOf)

    override suspend fun checkNow() = tell(Request(ID, "check_now"))

    override suspend fun tellGame(state: GameState) = tell(Request(ID, "set_game", state = state.name.lowercase()))

    override suspend fun closeGameAndInstall() = tell(Request(ID, "close_game_and_install"))

    override suspend fun forceInstall(folder: String) = tell(Request(ID, "force_install", dir = folder))

    override suspend fun restore() = ask(Request(ID, "restore")) {
        val r = wireJson.decodeFromJsonElement<RestoreDto>(it)
        RestoreResult(r.restored, r.failed, r.restartGame)
    }

    override suspend fun configure(paused: Boolean?, autoUpdate: Boolean?, language: String?) =
        tell(Request(ID, "set_config", paused = paused, autoUpdate = autoUpdate, lang = language))

    override suspend fun acknowledge(upTo: Long) = tell(Request(ID, "ack_events", upTo = upTo))

    override suspend fun history() = ask(Request(ID, "history")) { all ->
        wireJson.decodeFromJsonElement<List<HistoryDto>>(all).map { HistoryLine(it.at, it.text) }
    }

    override suspend fun clearHistory() = tell(Request(ID, "clear_history"))

    override suspend fun log() = ask(Request(ID, "read_log")) { it.jsonPrimitive.content }

    override suspend fun switchVersion() = tell(Request(ID, "reexec"))

    override suspend fun stop() = tell(Request(ID, "shutdown"))

    private suspend fun tell(request: Request): Outcome<Unit> = send(request).then { Done }

    private suspend fun <T> ask(request: Request, read: (JsonElement) -> T): Outcome<T> = send(request).then {
        try {
            Outcome.Ok(read(it ?: throw IOException("empty answer")))
        } catch (_: IOException) {
            Outcome.Fail(GuardError.DaemonUnavailable)
        } catch (_: IllegalArgumentException) { // Also SerializationException.
            Outcome.Fail(GuardError.DaemonUnavailable)
        }
    }

    private suspend fun send(request: Request): Outcome<JsonElement?> {
        val address = session.daemon.first() ?: return Outcome.Fail(GuardError.DaemonUnavailable)
        return withContext(Dispatchers.IO) {
            try {
                DaemonConnection.open(address, key).use { c ->
                    // The read below does not notice a cancellation by itself.
                    val closer = launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            awaitCancellation()
                        } finally {
                            c.close()
                        }
                    }
                    try {
                        c.send(request)
                        val m = c.receive(ANSWER_MS)
                        if (m.error != null) Outcome.Fail(GuardError.Refused(m.error.code, m.error.message)) else Outcome.Ok(m.ok)
                    } finally {
                        closer.cancel()
                    }
                }
            } catch (_: IOException) {
                Outcome.Fail(GuardError.DaemonUnavailable)
            }
        }
    }

    private fun statusOf(json: JsonElement) = try {
        wireJson.decodeFromJsonElement<SnapshotDto>(json).toStatus()
    } catch (e: SerializationException) {
        throw IOException("malformed snapshot", e)
    }

    private companion object {
        /** One request per connection. */
        const val ID = 1L

        /** A check may first download a release. */
        const val ANSWER_MS = 120_000
    }
}
