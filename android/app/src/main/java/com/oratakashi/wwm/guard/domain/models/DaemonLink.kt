package com.oratakashi.wwm.guard.domain.models

sealed interface DaemonLink {
    data object Checking : DaemonLink
    data object Disconnected : DaemonLink
    data class Connected(val status: GuardStatus) : DaemonLink
}
