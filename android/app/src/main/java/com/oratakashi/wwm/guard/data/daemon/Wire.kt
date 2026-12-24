package com.oratakashi.wwm.guard.data.daemon

import com.oratakashi.wwm.guard.domain.model.Change
import com.oratakashi.wwm.guard.domain.model.FileChange
import com.oratakashi.wwm.guard.domain.model.GameState
import com.oratakashi.wwm.guard.domain.model.GuardStatus
import com.oratakashi.wwm.guard.domain.model.GuardTask
import com.oratakashi.wwm.guard.domain.model.GuardedFile
import com.oratakashi.wwm.guard.domain.model.Incident
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** The JSON of `app/crates/guardd/src/proto.rs`. A newer daemon may send fields we do not know. */
internal val wireJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

internal const val PROTO = 1
private const val MAX_FRAME = 256 * 1024

@Serializable
internal data class StartRequest(@SerialName("app_pub") val appPub: String, val lang: String)

@Serializable
internal data class StartReply(
    val proto: Int? = null,
    val port: Int? = null,
    @SerialName("daemon_pub") val daemonPub: String? = null,
    val error: String? = null,
)

@Serializable
internal data class Hello(val v: Int, val nonce: String)

@Serializable
internal data class Challenge(val v: Int, val nonce: String, val sig: String)

@Serializable
internal data class Proof(val sig: String)

@Serializable
internal data class Request(
    val id: Long,
    val cmd: String,
    @SerialName("up_to") val upTo: Long? = null,
    val paused: Boolean? = null,
    @SerialName("auto_update") val autoUpdate: Boolean? = null,
    val lang: String? = null,
    val dir: String? = null,
)

@Serializable
internal data class HistoryDto(val at: Long, val text: String)

@Serializable
internal data class RestoreDto(
    val restored: List<String>,
    val failed: List<String> = emptyList(),
    @SerialName("restart_game") val restartGame: Boolean = false,
)

/** Also how the app keeps the incidents it reported. */
@Serializable
internal data class IncidentDto(
    val id: Long,
    val rev: Int,
    val at: Long,
    val state: String,
    val files: Map<String, FileDto>,
) {
    @Serializable
    data class FileDto(val state: String, val detail: String = "")

    /** `null` for a state only a newer daemon knows. */
    fun toIncident(): Incident? {
        val files = files.mapValues { (_, f) -> FileChange(STATES[f.state] ?: return null, f.detail) }
        return Incident(id, rev, at, STATES[state] ?: return null, files)
    }

    companion object {
        private val STATES = mapOf(
            "installed" to Change.Installed,
            "restart_game" to Change.RestartGame,
            "paused" to Change.Paused,
            "no_match" to Change.NoMatch,
            "waiting_for_game" to Change.WaitingForGame,
            "failed" to Change.Failed,
        )

        private fun name(change: Change) = STATES.entries.first { it.value == change }.key

        fun of(i: Incident) = IncidentDto(
            i.id, i.rev, i.at, name(i.change), i.files.mapValues { (_, f) -> FileDto(name(f.change), f.detail) },
        )
    }
}

/** An answer to a request (`id`), or a pushed snapshot. */
@Serializable
internal data class Message(
    val id: Long? = null,
    val ok: JsonElement? = null,
    val error: RefusalDto? = null,
    val snapshot: JsonElement? = null,
)

@Serializable
internal data class RefusalDto(val code: String, val message: String)

@Serializable
internal data class SnapshotDto(
    val version: String,
    val game: String,
    val dir: String? = null,
    val files: List<FileDto>,
    val paused: Boolean,
    @SerialName("auto_update") val autoUpdate: Boolean = true,
    val lang: String = "id",
    val task: TaskDto? = null,
    val incidents: List<IncidentDto> = emptyList(),
    @SerialName("last_check") val lastCheck: Long = 0,
) {
    @Serializable
    data class FileDto(val name: String, val status: String, val detail: String = "")

    @Serializable
    data class TaskDto(val text: String, val percent: Int? = null)

    fun toStatus() = GuardStatus(
        version = version,
        game = when (game) {
            "closed" -> GameState.Closed
            "running" -> GameState.Running
            else -> GameState.Unknown
        },
        folder = dir,
        files = files.map { f ->
            val state = GuardedFile.State.entries.firstOrNull { it.name.equals(f.status, ignoreCase = true) }
            GuardedFile(f.name, state ?: GuardedFile.State.Unknown, f.detail)
        },
        paused = paused,
        autoUpdate = autoUpdate,
        language = lang,
        task = task?.let { GuardTask(it.text, it.percent) },
        incidents = incidents.mapNotNull { it.toIncident() },
        lastCheck = lastCheck.takeIf { it > 0 },
    )
}

/** Frames of `u32` little-endian length + UTF-8 JSON. */
internal fun OutputStream.writeFrame(body: ByteArray) {
    write(ByteBuffer.allocate(4 + body.size).order(ByteOrder.LITTLE_ENDIAN).putInt(body.size).put(body).array())
    flush()
}

internal fun InputStream.readFrame(): ByteArray {
    val length = ByteBuffer.wrap(readExactly(4)).order(ByteOrder.LITTLE_ENDIAN).getInt()
    if (length !in 0..MAX_FRAME) throw IOException("frame too large")
    return readExactly(length)
}

private fun InputStream.readExactly(n: Int): ByteArray {
    val bytes = ByteArray(n)
    var got = 0
    while (got < n) {
        val r = read(bytes, got, n - got)
        if (r < 0) throw EOFException()
        got += r
    }
    return bytes
}
