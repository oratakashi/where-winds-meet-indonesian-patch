package com.oratakashi.wwm.guard.domain.models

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
