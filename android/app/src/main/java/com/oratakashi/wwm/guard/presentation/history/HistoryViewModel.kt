package com.oratakashi.wwm.guard.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.HistoryLine
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

class HistoryViewModel(guard: GuardRepository) : ViewModel() {
    sealed interface State {
        data object Loading : State
        data object Off : State

        /** Newest first. */
        data class Lines(val lines: List<HistoryLine>) : State
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<State> = guard.link
        // Asked again when a line may have been added, or its language changed.
        .map { l -> if (l is DaemonLink.Connected) Triple(l.status.files, l.status.incidents, l.status.language) else l }
        .distinctUntilChanged()
        .mapLatest {
            when (it) {
                DaemonLink.Checking -> State.Loading
                DaemonLink.Disconnected -> State.Off
                else -> when (val r = guard.history()) {
                    is Outcome.Ok -> State.Lines(r.value.asReversed())
                    is Outcome.Fail -> State.Off
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State.Loading)
}
