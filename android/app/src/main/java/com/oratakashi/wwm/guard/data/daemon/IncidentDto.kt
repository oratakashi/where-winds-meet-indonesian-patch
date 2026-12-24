package com.oratakashi.wwm.guard.data.daemon

import com.oratakashi.wwm.guard.domain.model.Change
import com.oratakashi.wwm.guard.domain.model.FileChange
import com.oratakashi.wwm.guard.domain.model.Incident
import kotlinx.serialization.Serializable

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
