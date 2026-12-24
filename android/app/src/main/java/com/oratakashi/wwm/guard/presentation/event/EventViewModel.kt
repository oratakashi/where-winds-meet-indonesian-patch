package com.oratakashi.wwm.guard.presentation.event

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.models.ReportedIncident
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import com.oratakashi.wwm.guard.presentation.common.Actions
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class EventViewModel(private val id: Long, private val guard: GuardRepository, prefs: PreferencesRepository) : ViewModel() {
    data class State(val loaded: Boolean = false, val report: ReportedIncident? = null)

    val state: StateFlow<State> = prefs.incidents
        .map { all -> State(true, all.lastOrNull { it.incident.id == id }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())
    val actions = Actions(viewModelScope)

    fun closeGameAndInstall() = actions.run({ guard.closeGameAndInstall() })

    fun retry() = actions.run({ guard.checkNow() })

    fun resume() = actions.run({ guard.configure(paused = false) })
}
