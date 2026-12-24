package com.oratakashi.wwm.guard.domain.models

/** What the daemon reports. All decisions about files are made there. */
data class GuardStatus(
    val version: String,
    val game: GameState,
    /** `null` while the game's files were not found. */
    val folder: String?,
    val files: List<GuardedFile>,
    val paused: Boolean,
    val autoUpdate: Boolean,
    /** Language of the daemon's own texts: `id` or `en`. */
    val language: String,
    val task: GuardTask?,
    /** Oldest first. */
    val incidents: List<Incident>,
    /** Unix seconds, `null` before the first check. */
    val lastCheck: Long?,
    /** `null` until the daemon has read it once. */
    val appRelease: AppRelease? = null,
) {
    val allPatched get() = files.isNotEmpty() && files.all { it.state == GuardedFile.State.Patched }

    /** A file could be patched now if only the game were closed. */
    val waitsForGame
        get() = !paused && game != GameState.Closed &&
            files.any { it.state == GuardedFile.State.Busy || it.state == GuardedFile.State.Original }
}
