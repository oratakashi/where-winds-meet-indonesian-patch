package com.oratakashi.wwm.guard.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.oratakashi.wwm.guard.data.daemon.wireJson
import com.oratakashi.wwm.guard.data.models.IncidentDto
import com.oratakashi.wwm.guard.domain.models.LastSeen
import com.oratakashi.wwm.guard.domain.models.Notice
import com.oratakashi.wwm.guard.domain.models.ReportedIncident
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

internal class PreferencesStore(private val prefs: DataStore<Preferences>) : PreferencesRepository {
    @Serializable
    private data class Saved(val incident: IncidentDto, val notice: Notice)

    override val autoConnect: Flow<Boolean> = flag(AUTO_CONNECT)
    override val offReported: Flow<Boolean> = flag(OFF_REPORTED)
    override val debuggingIsOurs: Flow<Boolean> = flag(DEBUGGING_IS_OURS)
    override val refusedNetwork: Flow<Long?> = prefs.data.map { it[REFUSED_NETWORK] }.distinctUntilChanged()

    override val lastSeen: Flow<LastSeen?> = prefs.data
        .map { p -> LastSeen(p[SEEN_AT] ?: return@map null, p[SEEN_INSTALLED] == true) }
        .distinctUntilChanged()

    override val incidents: Flow<List<ReportedIncident>> = prefs.data
        .map { it[INCIDENTS].orEmpty() }
        .distinctUntilChanged()
        .map(::read)

    private fun flag(key: Preferences.Key<Boolean>) = prefs.data.map { it[key] == true }.distinctUntilChanged()

    private fun read(json: String): List<ReportedIncident> = try {
        if (json.isEmpty()) {
            emptyList()
        } else {
            wireJson.decodeFromString<List<Saved>>(json).mapNotNull { s ->
                s.incident.toIncident()?.let { ReportedIncident(it, s.notice) }
            }
        }
    } catch (_: SerializationException) {
        emptyList() // Of another app version; the daemon still has the open ones.
    }

    override suspend fun setAutoConnect(on: Boolean) = set(AUTO_CONNECT, on)

    override suspend fun setOffReported(reported: Boolean) = set(OFF_REPORTED, reported)

    override suspend fun setDebuggingIsOurs(ours: Boolean) = set(DEBUGGING_IS_OURS, ours)

    override suspend fun setRefusedNetwork(network: Long?) {
        prefs.edit { if (network == null) it.remove(REFUSED_NETWORK) else it[REFUSED_NETWORK] = network }
    }

    override suspend fun setIncidents(list: List<ReportedIncident>) =
        set(INCIDENTS, wireJson.encodeToString(list.map { Saved(IncidentDto.of(it.incident), it.notice) }))

    override suspend fun setLastSeen(seen: LastSeen) {
        prefs.edit {
            it[SEEN_AT] = seen.at
            it[SEEN_INSTALLED] = seen.installed
        }
    }

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        prefs.edit { it[key] = value }
    }

    private companion object {
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val OFF_REPORTED = booleanPreferencesKey("off_reported")
        val DEBUGGING_IS_OURS = booleanPreferencesKey("debugging_is_ours")
        val REFUSED_NETWORK = longPreferencesKey("refused_network")
        val SEEN_AT = longPreferencesKey("seen_at")
        val SEEN_INSTALLED = booleanPreferencesKey("seen_installed")
        val INCIDENTS = stringPreferencesKey("incidents")
    }
}
