package com.oratakashi.wwm.guard.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.GuardStatus
import com.oratakashi.wwm.guard.domain.models.RestoreResult
import com.oratakashi.wwm.guard.domain.repository.AppInfo
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import com.oratakashi.wwm.guard.domain.repository.WirelessDebugging
import com.oratakashi.wwm.guard.presentation.common.Actions
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsState(
    /** `null` while the guard is off: its settings live in the daemon. */
    val status: GuardStatus? = null,
    val autoConnect: Boolean = false,
    val autoConnectSupported: Boolean = true,
    /** The app still holds the permission although automatic connections are off. */
    val permissionLeft: Boolean = false,
    val notifications: Boolean = true,
    /** Nothing about ADB then. */
    val daemonInApp: Boolean = false,
    val usageAccess: Boolean = false,
    val busy: Boolean = false,
    val error: GuardError? = null,
    val restored: RestoreResult? = null,
)

class SettingsViewModel(
    private val guard: GuardRepository,
    private val pairing: PairingRepository,
    private val prefs: PreferencesRepository,
    private val debugging: WirelessDebugging,
    private val device: DeviceStateRepository,
    private val app: AppInfo,
) : ViewModel() {
    private val actions = Actions(viewModelScope)
    private val restored = MutableStateFlow<RestoreResult?>(null)
    private val now = MutableStateFlow(read())

    val state: StateFlow<SettingsState> =
        combine(guard.link, prefs.autoConnect, actions.state, restored, now) { link, auto, a, r, n ->
            SettingsState(
                status = (link as? DaemonLink.Connected)?.status,
                autoConnect = auto,
                autoConnectSupported = debugging.supported,
                permissionLeft = !auto && debugging.allowed(),
                notifications = n.first.notifications,
                daemonInApp = app.daemonInApp,
                usageAccess = n.first.usageAccess,
                busy = a.busy,
                error = a.error,
                restored = r,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    fun refresh() {
        now.value = read()
    }

    /** With the permission: it can be taken from a computer, and [device] would not show that. */
    private fun read() = device.read() to debugging.allowed()

    fun setPaused(on: Boolean) = actions.run({ guard.configure(paused = on) }) { restored.value = null }

    fun setAutoUpdate(on: Boolean) = actions.run({ guard.configure(autoUpdate = on) })

    /** The daemon writes its own texts. If it is off, it hears of it when it is back. */
    fun setLanguage(code: String) {
        viewModelScope.launch { guard.configure(language = code) }
    }

    fun allowAutoConnect() = actions.run({ debugging.allow() }) { prefs.setAutoConnect(true) }

    /** The choice first: taking the permission away may end the app. What stays is shown. */
    fun stopAutoConnect() = actions.run({
        prefs.setAutoConnect(false)
        disallow()
        Done
    })

    fun revokeDebugging() = actions.run({ disallow() })

    /** Not while the switch is ours: without the permission nothing could turn it off again. */
    private suspend fun disallow() = if (prefs.debuggingIsOurs.first()) Done else debugging.disallow()

    fun restore() = actions.run({
        restored.value = null
        guard.restore()
    }) { restored.value = it }

    fun exportLog(save: suspend (String) -> Unit) = actions.run({ guard.log() }) { save(it) }

    /** @param done the app has to end: the library behind ADB keeps the old key until then */
    fun forget(done: () -> Unit) = actions.run({
        // Without a pairing this page, and with it our scope, is gone at once.
        withContext(NonCancellable) {
            guard.stop() // May be off already.
            prefs.setAutoConnect(false)
            disallow() // While there is still a key for ADB; best effort.
            pairing.forget()
            done()
        }
        Done
    })
}
