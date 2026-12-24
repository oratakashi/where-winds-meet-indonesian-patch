package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.model.LastSeen
import com.oratakashi.wwm.guard.domain.model.ReportedIncident
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    /** Connect without the user, also after a reboot. */
    val autoConnect: Flow<Boolean>

    val lastSeen: Flow<LastSeen?>

    /** The latest incidents the user was told about, oldest first. */
    val incidents: Flow<List<ReportedIncident>>

    /** The user knows that the guard is off. */
    val offReported: Flow<Boolean>

    /** The app turned Wireless debugging on and has to turn it off again. */
    val debuggingIsOurs: Flow<Boolean>

    /** Android asked about this Wi-Fi network in vain. Not asked again without the user. */
    val networkRefused: Flow<Boolean>

    suspend fun setAutoConnect(on: Boolean)

    suspend fun setLastSeen(seen: LastSeen)

    suspend fun setIncidents(list: List<ReportedIncident>)

    suspend fun setOffReported(reported: Boolean)

    suspend fun setDebuggingIsOurs(ours: Boolean)

    suspend fun setNetworkRefused(refused: Boolean)
}
