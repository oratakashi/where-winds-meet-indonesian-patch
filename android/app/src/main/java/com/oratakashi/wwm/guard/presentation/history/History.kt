package com.oratakashi.wwm.guard.presentation.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.model.DaemonLink
import com.oratakashi.wwm.guard.domain.model.HistoryLine
import com.oratakashi.wwm.guard.domain.model.Outcome
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.text.IncidentText
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.FluentGroupTitle
import com.oratakashi.wwm.guard.theme.component.FluentHeading
import com.oratakashi.wwm.guard.theme.component.FluentProgressRing
import com.oratakashi.wwm.guard.theme.component.FluentRow
import com.oratakashi.wwm.guard.theme.component.FluentText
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

@Composable
fun HistoryScreen(model: HistoryViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = GuardTheme.colors
    LazyColumn(
        Modifier.fillMaxHeight().widthIn(max = 832.dp).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { FluentHeading(stringResource(R.string.nav_history)) }
        when (val s = state) {
            HistoryViewModel.State.Loading -> item { FluentProgressRing() }
            HistoryViewModel.State.Off -> item { FluentText(stringResource(R.string.history_off), color = c.mutedForeground) }
            is HistoryViewModel.State.Lines -> {
                if (s.lines.isEmpty()) {
                    item { FluentText(stringResource(R.string.history_empty), color = c.mutedForeground) }
                }
                s.lines.groupBy { IncidentText.day(context, it.at) }.forEach { (day, lines) ->
                    item { Box(Modifier.padding(top = 12.dp)) { FluentGroupTitle(day) } }
                    items(lines) {
                        FluentRow(it.text, null) {
                            FluentText(IncidentText.clock(context, it.at), color = c.mutedForeground)
                        }
                    }
                }
            }
        }
    }
}
