package com.oratakashi.wwm.guard.domain.models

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
