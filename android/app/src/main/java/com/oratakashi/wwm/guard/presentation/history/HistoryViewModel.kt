package com.oratakashi.wwm.guard.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.HistoryLine
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.presentation.common.Actions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class HistoryState(
    val content: Content = Content.Loading,
    val lastCheck: Long? = null,
    val busy: Boolean = false,
    val error: GuardError? = null,
) {
    sealed interface Content {
        data object Loading : Content
        data object Off : Content

        /** Newest first. */
        data class Lines(val lines: List<HistoryLine>) : Content
    }
}

class HistoryViewModel(private val guard: GuardRepository) : ViewModel() {
    private val actions = Actions(viewModelScope)

    /** Nothing in the status tells that the history was cleared. */
    private val cleared = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val content = guard.link
        // Asked again when a line may have been added, or its language changed.
        .map { l -> if (l is DaemonLink.Connected) Triple(l.status.files, l.status.incidents, l.status.language) else l }
        .distinctUntilChanged()
        .combine(cleared, ::Pair)
        .mapLatest { (link, _) ->
            when (link) {
                DaemonLink.Checking -> HistoryState.Content.Loading
                DaemonLink.Disconnected -> HistoryState.Content.Off
                else -> when (val r = guard.history()) {
                    is Outcome.Ok -> HistoryState.Content.Lines(r.value.asReversed())
                    is Outcome.Fail -> HistoryState.Content.Off
                }
            }
        }

    val state: StateFlow<HistoryState> = combine(content, guard.link, actions.state) { content, link, a ->
        HistoryState(content, (link as? DaemonLink.Connected)?.status?.lastCheck, a.busy, a.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryState())

    fun clear() = actions.run({ guard.clearHistory() }) { cleared.update { it + 1 } }
}
