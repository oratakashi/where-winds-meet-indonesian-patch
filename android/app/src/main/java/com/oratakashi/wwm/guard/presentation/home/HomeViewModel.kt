package com.oratakashi.wwm.guard.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.models.AppRelease
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.LastSeen
import com.oratakashi.wwm.guard.domain.models.ReportedIncident
import com.oratakashi.wwm.guard.domain.repository.AppInfo
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import com.oratakashi.wwm.guard.domain.usecase.ConnectGuard
import com.oratakashi.wwm.guard.domain.usecase.ReportStatus
import com.oratakashi.wwm.guard.domain.usecase.SyncDaemon
import com.oratakashi.wwm.guard.presentation.common.Actions
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(
    val link: DaemonLink = DaemonLink.Checking,
    val busy: Boolean = false,
    val error: GuardError? = null,
    val lastSeen: LastSeen? = null,
    /** Shown here only when it could not be a notification. */
    val news: ReportedIncident? = null,
    /** A newer version of this app. */
    val update: AppRelease? = null,
    val daemonInApp: Boolean = false,
)

class HomeViewModel(
    private val guard: GuardRepository,
    private val connect: ConnectGuard,
    prefs: PreferencesRepository,
    device: DeviceStateRepository,
    report: ReportStatus,
    sync: SyncDaemon,
    app: AppInfo,
) : ViewModel() {
    private val actions = Actions(viewModelScope)

    /** The app on screen is another chance to hear what a broadcast did not bring. */
    private val link = guard.link.onEach {
        if (it is DaemonLink.Connected) {
            viewModelScope.launch {
                report(it.status)
                sync(it.status)
            }
        }
    }
    val state: StateFlow<HomeState> =
        combine(link, actions.state, prefs.lastSeen, prefs.incidents) { link, a, seen, incidents ->
            // A working connection answers whatever went wrong before it.
            val stale = link is DaemonLink.Connected && a.error !is GuardError.Refused
            val news = incidents.lastOrNull().takeUnless { device.read().notifications }
            val offered = (link as? DaemonLink.Connected)?.status?.appRelease
            val update = offered?.takeIf { it.versionCode > app.versionCode }
            HomeState(link, a.busy, a.error.takeUnless { stale }, seen, news, update, app.daemonInApp)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    init {
        connect()
    }

    fun connect() = actions.run({ connect.invoke() })

    fun checkNow() = actions.run({ guard.checkNow() })

    fun resume() = actions.run({ guard.configure(paused = false) })

    fun closeGameAndInstall() = actions.run({ guard.closeGameAndInstall() })

    fun forceInstall(folder: String) = actions.run({ guard.forceInstall(folder) })
}
