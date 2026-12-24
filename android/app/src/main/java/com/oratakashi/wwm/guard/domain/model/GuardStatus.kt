package com.oratakashi.wwm.guard.domain.model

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
) {
    val allPatched get() = files.isNotEmpty() && files.all { it.state == GuardedFile.State.Patched }

    /** A file could be patched now if only the game were closed. */
    val waitsForGame
        get() = !paused && game != GameState.Closed &&
            files.any { it.state == GuardedFile.State.Busy || it.state == GuardedFile.State.Original }
}

/** What the guard is doing right now. [text] is in the user's language. */
data class GuardTask(val text: String, val percent: Int?)

enum class GameState { Closed, Running, Unknown }

data class GuardedFile(val name: String, val state: State, val detail: String) {
    enum class State { Patched, Original, Unknown, Missing, Busy, Error }
}

sealed interface DaemonLink {
    data object Checking : DaemonLink
    data object Disconnected : DaemonLink
    data class Connected(val status: GuardStatus) : DaemonLink
}

data class HistoryLine(val at: Long, val text: String)

data class RestoreResult(val restored: List<String>, val failed: List<String>, val restartGame: Boolean)

/** The last thing known about the files, for when the daemon cannot be asked. */
data class LastSeen(val at: Long, val installed: Boolean)

/** Device settings the ADB connection depends on. */
data class DeviceReadiness(
    val developerOptions: Boolean = false,
    /** Keeps `adbd`, and with it the daemon, alive when Wi-Fi drops. */
    val usbDebugging: Boolean = false,
    val wirelessDebugging: Boolean = false,
    val wifi: Boolean = false,
    /** The pairing code is typed into a notification. */
    val notifications: Boolean = false,
) {
    val readyToPair get() = developerOptions && usbDebugging && wirelessDebugging && wifi && notifications
}
