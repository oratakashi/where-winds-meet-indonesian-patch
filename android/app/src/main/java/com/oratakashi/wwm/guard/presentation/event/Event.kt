package com.oratakashi.wwm.guard.presentation.event

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.model.Change
import com.oratakashi.wwm.guard.domain.model.Notice
import com.oratakashi.wwm.guard.domain.model.ReportedIncident
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import com.oratakashi.wwm.guard.presentation.common.Actions
import com.oratakashi.wwm.guard.presentation.common.CloseGameDialog
import com.oratakashi.wwm.guard.presentation.common.Page
import com.oratakashi.wwm.guard.presentation.common.message
import com.oratakashi.wwm.guard.text.AppLink
import com.oratakashi.wwm.guard.text.IncidentText
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentGroup
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentInfoBar
import com.oratakashi.wwm.guard.theme.component.FluentRow
import com.oratakashi.wwm.guard.theme.component.FluentStatus
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.Severity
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

/** @param askToClose come here from "close the game and install" in the notification */
@Composable
fun EventScreen(model: EventViewModel, askToClose: Boolean, back: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val action by model.actions.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var closing by rememberSaveable { mutableStateOf(askToClose) }
    val report = state.report
    val title = report?.let { IncidentText.title(context, it.notice) } ?: stringResource(R.string.incident_details)
    Page(title) {
        action.error?.let { FluentInfoBar(Severity.Error, stringResource(R.string.error_title), message(it)) }
        if (report == null) {
            if (state.loaded) FluentText(stringResource(R.string.incident_gone))
        } else {
            FluentText(IncidentText.body(context, report))
            FluentGroup(stringResource(R.string.files_title)) {
                report.incident.files.toSortedMap().forEach { (name, file) ->
                    // Here, and only here, the real name.
                    FluentRow(IncidentText.file(context, name), listOf(name, file.detail).filter { it.isNotEmpty() }.joinToString("\n")) {
                        val (label, severity) = state(file.change)
                        FluentStatus(stringResource(label), severity)
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val free = !action.busy
            when (report?.notice) {
                Notice.CloseGame -> FluentButton(stringResource(R.string.close_and_install), enabled = free) { closing = true }
                Notice.ReinstalledOpenGame -> AppLink.game(context)?.let { game ->
                    FluentButton(stringResource(R.string.open_game)) {
                        try {
                            context.startActivity(game)
                        } catch (_: ActivityNotFoundException) {
                            // Uninstalled a moment ago.
                        }
                    }
                }
                Notice.Failed -> FluentButton(stringResource(R.string.retry), enabled = free, onClick = model::retry)
                Notice.Paused -> FluentButton(stringResource(R.string.resume_guard), enabled = free, onClick = model::resume)
                Notice.Reinstalled, Notice.RestartGame, Notice.NoMatch, null -> {}
            }
            FluentButton(stringResource(R.string.back), ButtonStyle.Standard, onClick = back)
        }
    }
    // The game may have been closed since the notification came.
    if (closing && report?.notice == Notice.CloseGame) {
        CloseGameDialog({ closing = false }) {
            closing = false
            model.closeGameAndInstall()
        }
    }
}

private fun state(change: Change): Pair<Int, Severity> = when (change) {
    Change.Installed, Change.RestartGame -> R.string.file_patched to Severity.Success
    Change.Paused -> R.string.file_original to Severity.Warning
    Change.NoMatch -> R.string.file_unknown to Severity.Warning
    Change.WaitingForGame -> R.string.file_busy to Severity.Info
    Change.Failed -> R.string.file_error to Severity.Error
}
