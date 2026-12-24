package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.model.DaemonLink
import com.oratakashi.wwm.guard.domain.model.DeviceReadiness
import com.oratakashi.wwm.guard.domain.model.GuardStatus
import com.oratakashi.wwm.guard.domain.model.HistoryLine
import com.oratakashi.wwm.guard.domain.model.LastSeen
import com.oratakashi.wwm.guard.domain.model.Outcome
import com.oratakashi.wwm.guard.domain.model.ReportedIncident
import com.oratakashi.wwm.guard.domain.model.RestoreResult
import kotlinx.coroutines.flow.Flow

interface GuardRepository {
    /** Stays connected to the daemon while collected. */
    val link: Flow<DaemonLink>

    suspend fun status(): Outcome<GuardStatus>

    /** One ordinary pass over the files. */
    suspend fun verify(): Outcome<GuardStatus>

    /** Also looks for a new release, whatever is cached. */
    suspend fun checkNow(): Outcome<Unit>

    /** Only ever after the user confirmed it. */
    suspend fun closeGameAndInstall(): Outcome<Unit>

    /** Over files of an unknown version. [folder] is the one the user saw when confirming. */
    suspend fun forceInstall(folder: String): Outcome<Unit>

    /** Pauses the guard and puts the game's own files back. */
    suspend fun restore(): Outcome<RestoreResult>

    /** What is `null` stays as it is. */
    suspend fun configure(paused: Boolean? = null, autoUpdate: Boolean? = null, language: String? = null): Outcome<Unit>

    suspend fun acknowledge(upTo: Long): Outcome<Unit>

    suspend fun history(): Outcome<List<HistoryLine>>

    suspend fun log(): Outcome<String>

    /** Continue as the daemon of the installed app version. */
    suspend fun switchVersion(): Outcome<Unit>

    suspend fun stop(): Outcome<Unit>
}

interface DaemonLauncher {
    /** Starts the daemon over ADB, replacing one that is running. */
    suspend fun launch(): Outcome<Unit>
}

interface PairingRepository {
    val paired: Flow<Boolean>

    /** The device stopped accepting a pairing that used to work. */
    val lost: Flow<Boolean>

    /** Port of the system's open pairing dialog, `null` while there is none. */
    val dialogPort: Flow<Int?>

    suspend fun pair(port: Int, code: String): Outcome<Unit>

    /** Deletes the ADB key. The app has to be restarted before it can pair again. */
    suspend fun forget()
}

interface DeviceStateRepository {
    fun read(): DeviceReadiness
}

/** The switch of Wireless debugging. The app may only use it when the user allowed that. */
interface WirelessDebugging {
    /** Android can remember which networks to trust. */
    val supported: Boolean

    fun allowed(): Boolean

    /** Gives the app that right over ADB, which has to be reachable. */
    suspend fun allow(): Outcome<Unit>

    /** Whether it worked. */
    fun set(on: Boolean): Boolean
}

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

interface AppInfo {
    /** Version of the daemon that came with this app. */
    val daemonVersion: String

    /** The app's language: `id` or `en`. */
    val language: String
}

interface GuardNotifier {
    fun show(report: ReportedIncident)

    /** @param network the user has to allow this Wi-Fi network first */
    fun guardOff(network: Boolean)

    fun guardOn()
}
