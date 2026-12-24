package com.oratakashi.wwm.guard.domain.model

/** The game replaced patched files. One incident is one notification, updated in place. */
data class Incident(
    val id: Long,
    /** Goes up with every change. */
    val rev: Int,
    /** Unix seconds. */
    val at: Long,
    val change: Change,
    val files: Map<String, FileChange>,
) {
    /** Ids start over when the daemon's data is deleted, the time does not. */
    fun isSame(other: Incident) = id == other.id && at == other.at

    val isOpen get() = change != Change.Installed
}

data class FileChange(val change: Change, val detail: String)

enum class Change { Installed, RestartGame, Paused, NoMatch, WaitingForGame, Failed }

/** What the user is told about an incident. */
enum class Notice {
    /** Nothing to do. */
    Reinstalled,

    /** The game was closed for it. */
    ReinstalledOpenGame,
    CloseGame,
    RestartGame,
    NoMatch,
    Failed,
    Paused;

    val needsAction get() = this == CloseGame || this == RestartGame || this == Failed || this == Paused

    companion object {
        /** @param before what the user was told last about the same incident */
        fun of(now: Change, before: Change?): Notice = when (now) {
            Change.Installed ->
                if (before == Change.WaitingForGame || before == Change.RestartGame) ReinstalledOpenGame else Reinstalled
            Change.RestartGame -> RestartGame
            Change.Paused -> Paused
            Change.NoMatch -> NoMatch
            Change.WaitingForGame -> CloseGame
            Change.Failed -> Failed
        }
    }
}

/** An incident as the user knows it. */
data class ReportedIncident(val incident: Incident, val notice: Notice)
