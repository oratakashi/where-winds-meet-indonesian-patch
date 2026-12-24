package com.oratakashi.wwm.guard.domain.models

data class GuardedFile(val name: String, val state: State, val detail: String) {
    enum class State { Patched, Original, Unknown, Missing, Busy, Error }
}
