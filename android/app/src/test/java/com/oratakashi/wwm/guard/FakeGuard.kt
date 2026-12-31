package com.oratakashi.wwm.guard

import com.oratakashi.wwm.guard.domain.models.Change
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.DeviceReadiness
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.FileChange
import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.GuardStatus
import com.oratakashi.wwm.guard.domain.models.GuardedFile
import com.oratakashi.wwm.guard.domain.models.HistoryLine
import com.oratakashi.wwm.guard.domain.models.Incident
import com.oratakashi.wwm.guard.domain.models.LastSeen
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.models.ReportedIncident
import com.oratakashi.wwm.guard.domain.models.RestoreResult
import com.oratakashi.wwm.guard.domain.repository.AppInfo
import com.oratakashi.wwm.guard.domain.repository.DaemonLauncher
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository
import com.oratakashi.wwm.guard.domain.repository.GuardNotifier
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import com.oratakashi.wwm.guard.domain.repository.WirelessDebugging
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

fun incident(id: Long, rev: Int, change: Change, at: Long = 100) =
    Incident(id, rev, at, change, mapOf("translate_words_map_en" to FileChange(change, "")))

fun status(vararg incidents: Incident, file: GuardedFile.State = GuardedFile.State.Patched) = GuardStatus(
    version = "1", game = GameState.Closed, folder = "/x", files = listOf(GuardedFile("a", file, "")),
    paused = false, autoUpdate = true, language = "id", task = null, incidents = incidents.toList(), lastCheck = 50,
)

class FakeGuard : GuardRepository, DaemonLauncher {
    var running = false

    /** Alive, but a check takes longer than the app waits. */
    var slow = false
    var now: GuardStatus = com.oratakashi.wwm.guard.status()
    var launches = 0
    var launchResult: Outcome<Unit> = Done
    val calls = mutableListOf<String>()

    private fun answer(): Outcome<GuardStatus> =
        if (running) Outcome.Ok(now) else Outcome.Fail(GuardError.DaemonUnavailable)

    private fun note(call: String): Outcome<Unit> {
        calls += call
        return if (running) Done else Outcome.Fail(GuardError.DaemonUnavailable)
    }

    override val link: Flow<DaemonLink> = flowOf(DaemonLink.Checking)
    override suspend fun status() = answer()
    override suspend fun verify() = if (slow) Outcome.Fail(GuardError.DaemonUnavailable) else answer()
    override suspend fun checkNow() = note("check")
    override suspend fun tellGame(state: GameState) = note("game $state")
    override suspend fun closeGameAndInstall() = note("close")
    override suspend fun forceInstall(folder: String) = note("force $folder")
    override suspend fun restore(): Outcome<RestoreResult> {
        calls += "restore"
        return Outcome.Ok(RestoreResult(emptyList(), emptyList(), false))
    }
    override suspend fun configure(paused: Boolean?, autoUpdate: Boolean?, language: String?) =
        note("configure $paused $autoUpdate $language")
    override suspend fun acknowledge(upTo: Long) = note("ack $upTo")
    override suspend fun history() = Outcome.Ok(emptyList<HistoryLine>())
    override suspend fun clearHistory() = note("clear history")
    override suspend fun log() = Outcome.Ok("")
    override suspend fun switchVersion() = note("switch")
    override suspend fun stop() = note("stop")

    override suspend fun launch(): Outcome<Unit> {
        launches++
        delay(1_000)
        running = launchResult is Outcome.Ok
        return launchResult
    }
}

class FakePairing(override val paired: MutableStateFlow<Boolean> = MutableStateFlow(true)) : PairingRepository {
    var result: Outcome<Unit> = Done
    val codes = mutableListOf<String>()
    override val lost = flowOf(false)
    override val dialogPort = flowOf<Int?>(null)
    override suspend fun pair(port: Int, code: String): Outcome<Unit> {
        codes += code
        return result
    }
    override suspend fun forget() {
        paired.value = false
    }
}

class FakePreferences : PreferencesRepository {
    override val autoConnect = MutableStateFlow(false)
    override val lastSeen = MutableStateFlow<LastSeen?>(null)
    override val incidents = MutableStateFlow<List<ReportedIncident>>(emptyList())
    override val offReported = MutableStateFlow(false)
    override val debuggingIsOurs = MutableStateFlow(false)
    override val refusedNetwork = MutableStateFlow<Long?>(null)
    override suspend fun setAutoConnect(on: Boolean) { autoConnect.value = on }
    override suspend fun setLastSeen(seen: LastSeen) { lastSeen.value = seen }
    override suspend fun setIncidents(list: List<ReportedIncident>) { incidents.value = list }
    override suspend fun setOffReported(reported: Boolean) { offReported.value = reported }
    override suspend fun setDebuggingIsOurs(ours: Boolean) { debuggingIsOurs.value = ours }
    override suspend fun setRefusedNetwork(network: Long?) { refusedNetwork.value = network }
}

/** The device's switches, seen from both sides. */
class FakeDevice : DeviceStateRepository, WirelessDebugging {
    var state = DeviceReadiness(true, true, true, 1, true)
    var granted = true
    val switched = mutableListOf<Boolean>()
    override fun read() = state
    override val supported = true
    override fun allowed() = granted
    override suspend fun allow() = Done
    /** `false`: ADB cannot be reached. */
    var revocable = true
    var onDisallow: suspend () -> Unit = {}
    override suspend fun disallow(): Outcome<Unit> {
        onDisallow()
        if (!revocable) return Outcome.Fail(GuardError.WirelessDebuggingOff)
        granted = false
        return Done
    }
    override fun set(on: Boolean): Boolean {
        if (!granted) return false
        switched += on
        state = state.copy(wirelessDebugging = on)
        return true
    }
}

class FakeNotifier : GuardNotifier {
    val said = mutableListOf<String>()
    override fun show(report: ReportedIncident) { said += "${report.incident.id} ${report.notice}" }
    override fun withdraw(incident: Long) { said += "$incident withdrawn" }
    override fun guardOff(network: Boolean) { said += if (network) "off network" else "off" }
    override fun guardOn() { said += "on" }
}

class FakeApp(override val versionCode: Int = 1, override val daemonVersion: String = "1", override var language: String = "id", override val daemonInApp: Boolean = false) : AppInfo
