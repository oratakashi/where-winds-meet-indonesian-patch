package com.oratakashi.wwm.guard.data.daemon

import com.oratakashi.wwm.guard.data.models.DaemonAddress
import com.oratakashi.wwm.guard.data.models.StartReply
import com.oratakashi.wwm.guard.data.settings.SessionStore
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import kotlinx.serialization.SerializationException

/** Remembers the daemon that answered `start` with [line]. */
internal suspend fun SessionStore.accept(line: String): Outcome<Unit> {
    val reply = try {
        wireJson.decodeFromString<StartReply>(line)
    } catch (_: SerializationException) {
        // Not JSON: a message of the shell or the linker.
        return Outcome.Fail(GuardError.StartFailed(line.take(200)))
    }
    val address = DaemonAddress.of(reply)
        ?: return Outcome.Fail(GuardError.StartFailed(reply.error ?: "incomplete answer"))
    setDaemon(address)
    return Done
}
