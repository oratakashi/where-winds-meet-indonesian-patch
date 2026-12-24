package com.oratakashi.wwm.guard.domain.models

/** The last thing known about the files, for when the daemon cannot be asked. */
data class LastSeen(val at: Long, val installed: Boolean)
