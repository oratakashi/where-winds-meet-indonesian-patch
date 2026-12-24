package com.oratakashi.wwm.guard.domain.models

/** What the guard is doing right now. [text] is in the user's language. */
data class GuardTask(val text: String, val percent: Int?)
