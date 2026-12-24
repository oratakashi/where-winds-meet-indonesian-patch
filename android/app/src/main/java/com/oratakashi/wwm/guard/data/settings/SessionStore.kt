package com.oratakashi.wwm.guard.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.oratakashi.wwm.guard.data.models.DaemonAddress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * What the app remembers about its pairing and the last daemon it started. No secrets.
 *
 * @param inApp the daemon runs in the app: its setup is no pairing, also after an update to Android 11
 */
internal class SessionStore(private val prefs: DataStore<Preferences>, inApp: Boolean = false) {
    private val ready = if (inApp) SET_UP else PAIRED

    val paired: Flow<Boolean> = prefs.data.map { it[ready] == true }.distinctUntilChanged()

    /** Set to false only when the device refused our key; a fresh app has no value at all. */
    val lost: Flow<Boolean> = prefs.data.map { it[ready] == false }.distinctUntilChanged()

    val daemon: Flow<DaemonAddress?> = prefs.data
        .map { p -> DaemonAddress(p[PORT] ?: return@map null, p[DAEMON_KEY] ?: return@map null) }
        .distinctUntilChanged()

    suspend fun setPaired(paired: Boolean) {
        prefs.edit { it[ready] = paired }
    }

    suspend fun setDaemon(address: DaemonAddress) {
        prefs.edit {
            it[PORT] = address.port
            it[DAEMON_KEY] = address.publicKey
        }
    }

    suspend fun clear() {
        prefs.edit {
            it.remove(ready)
            it.remove(PORT)
            it.remove(DAEMON_KEY)
        }
    }

    private companion object {
        val PAIRED = booleanPreferencesKey("paired")
        val SET_UP = booleanPreferencesKey("set_up")
        val PORT = intPreferencesKey("daemon_port")
        val DAEMON_KEY = stringPreferencesKey("daemon_key")
    }
}
