package com.oratakashi.wwm.guard.presentation.home

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.models.GuardStatus
import com.oratakashi.wwm.guard.domain.models.GuardedFile
import com.oratakashi.wwm.guard.domain.models.LastSeen
import com.oratakashi.wwm.guard.domain.models.Notice
import com.oratakashi.wwm.guard.presentation.common.CloseGameDialog
import com.oratakashi.wwm.guard.presentation.common.Page
import com.oratakashi.wwm.guard.presentation.common.message
import com.oratakashi.wwm.guard.text.AppLink
import com.oratakashi.wwm.guard.text.IncidentText
import com.oratakashi.wwm.guard.theme.GuardIcons
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentCard
import com.oratakashi.wwm.guard.theme.component.FluentContentDialog
import com.oratakashi.wwm.guard.theme.component.FluentGroup
import com.oratakashi.wwm.guard.theme.component.FluentInfoBar
import com.oratakashi.wwm.guard.theme.component.FluentProgressBar
import com.oratakashi.wwm.guard.theme.component.FluentRow
import com.oratakashi.wwm.guard.theme.component.FluentStatus
import com.oratakashi.wwm.guard.theme.component.FluentStatusCard
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.Severity

@Composable
fun HomeScreen(model: HomeViewModel, openEvent: (Long) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Page(stringResource(R.string.nav_home), state.error) {
        state.error?.let { FluentInfoBar(Severity.Error, stringResource(R.string.error_title), message(it)) }
        when (val link = state.link) {
            DaemonLink.Checking -> Working(stringResource(R.string.link_checking))
            DaemonLink.Disconnected -> Off(state.busy, state.lastSeen, state.daemonInApp, model::connect)
            is DaemonLink.Connected -> Status(link.status, state.busy, model)
        }
        state.update?.let {
            FluentInfoBar(Severity.Info, stringResource(R.string.update_title), stringResource(R.string.update_text, it.version)) {
                FluentButton(stringResource(R.string.update_download)) {
                    try {
                        context.startActivity(AppLink.releases)
                    } catch (_: ActivityNotFoundException) {
                        // No browser.
                    }
                }
            }
        }
        state.news?.let {
            val severity = if (it.notice.needsAction || it.notice == Notice.NoMatch) Severity.Warning else Severity.Info
            FluentInfoBar(severity, IncidentText.title(context, it.notice), IncidentText.body(context, it)) {
                FluentButton(stringResource(R.string.incident_details), ButtonStyle.Standard) { openEvent(it.incident.id) }
            }
        }
    }
}

@Composable
private fun Working(text: String) = FluentCard {
    FluentText(text, GuardTheme.type.subtitle)
    FluentProgressBar(null)
}

@Composable
private fun Off(busy: Boolean, seen: LastSeen?, inApp: Boolean, connect: () -> Unit) {
    val context = LocalContext.current
    if (busy) {
        Working(stringResource(R.string.link_starting))
        return
    }
    // Nobody can look at the files now, so this must not sound like the present.
    val last = seen?.let {
        val text = if (it.installed) R.string.last_seen_installed else R.string.last_seen_missing
        stringResource(text, IncidentText.time(context, it.at))
    }
    FluentStatusCard(
        Severity.Warning, stringResource(R.string.link_off_title), stringResource(if (inApp) R.string.link_off_local else R.string.link_off_text),
        footnote = last,
    ) { FluentButton(stringResource(if (inApp) R.string.retry else R.string.connect), onClick = connect) }
}

@Composable
private fun Status(status: GuardStatus, busy: Boolean, model: HomeViewModel) {
    val context = LocalContext.current
    var closing by rememberSaveable { mutableStateOf(false) }
    var forcing by rememberSaveable { mutableStateOf(false) }
    val unknown = status.files.any { it.state == GuardedFile.State.Unknown }
    val waiting = stringResource(R.string.guard_waiting_title)
    val checked = status.lastCheck?.let { stringResource(R.string.last_check, IncidentText.time(context, it)) }
    val check = @Composable {
        FluentButton(stringResource(R.string.check_now), ButtonStyle.Standard, !busy, onClick = model::checkNow)
    }
    when {
        status.folder == null ->
            FluentStatusCard(Severity.Warning, waiting, stringResource(R.string.game_missing), footnote = checked, action = check)
        status.paused -> FluentStatusCard(
            Severity.Warning, stringResource(R.string.guard_paused), stringResource(R.string.guard_paused_text),
            GuardIcons.Pause, checked,
        ) { FluentButton(stringResource(R.string.resume_guard), enabled = !busy, onClick = model::resume) }
        status.allPatched -> FluentStatusCard(
            Severity.Success, stringResource(R.string.guard_ok_title), stringResource(R.string.guard_ok_text),
            footnote = checked, action = check,
        )
        status.waitsForGame -> FluentStatusCard(
            Severity.Warning, waiting,
            stringResource(if (status.game == GameState.Unknown) R.string.guard_close_unknown else R.string.guard_close_text), footnote = checked,
        ) { FluentButton(stringResource(R.string.close_and_install), enabled = !busy) { closing = true } }
        unknown -> FluentStatusCard(
            Severity.Warning, waiting, stringResource(R.string.guard_unknown_text), footnote = checked,
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                check()
                FluentButton(stringResource(R.string.force_button), ButtonStyle.Standard, !busy) { forcing = true }
            }
        }
        status.files.any { it.state == GuardedFile.State.Error } -> FluentStatusCard(
            Severity.Error, waiting, stringResource(R.string.guard_waiting_text), footnote = checked, action = check,
        )
        else -> FluentStatusCard(
            Severity.Info, waiting, stringResource(R.string.guard_waiting_text), GuardIcons.Clock, checked, check,
        )
    }
    status.task?.let {
        FluentCard {
            FluentText(it.text)
            FluentProgressBar(it.percent)
        }
    }
    FluentGroup(stringResource(R.string.files_title)) {
        status.files.forEach { file ->
            FluentRow(IncidentText.file(context, file.name), file.detail.ifEmpty { null }) {
                val text = stringResource(label(file.state))
                if (file.state == GuardedFile.State.Busy) {
                    FluentStatus(text, Severity.Info, GuardIcons.Clock)
                } else {
                    FluentStatus(text, severity(file.state))
                }
            }
        }
        val game = when (status.game) {
            GameState.Closed -> R.string.game_closed
            GameState.Running -> R.string.game_open
            GameState.Unknown -> R.string.game_unknown
        }
        FluentText(
            "${stringResource(game)} · ${stringResource(R.string.daemon_version, status.version)}",
            GuardTheme.type.caption, GuardTheme.colors.mutedForeground, Modifier.padding(top = 4.dp),
        )
    }

    if (closing) {
        CloseGameDialog({ closing = false }) {
            closing = false
            model.closeGameAndInstall()
        }
    }
    if (forcing) {
        // The folder on screen now: the daemon refuses if the game has moved since.
        val folder = status.folder
        FluentContentDialog(
            stringResource(R.string.force_title),
            stringResource(R.string.force_text),
            stringResource(R.string.force_button),
            stringResource(R.string.cancel),
            { forcing = false },
        ) {
            forcing = false
            folder?.let(model::forceInstall)
        }
    }
}

private fun label(state: GuardedFile.State): Int = when (state) {
    GuardedFile.State.Patched -> R.string.file_patched
    GuardedFile.State.Original -> R.string.file_original
    GuardedFile.State.Unknown -> R.string.file_unknown
    GuardedFile.State.Missing -> R.string.file_missing
    GuardedFile.State.Busy -> R.string.file_busy
    GuardedFile.State.Error -> R.string.file_error
}

private fun severity(state: GuardedFile.State): Severity? = when (state) {
    GuardedFile.State.Patched -> Severity.Success
    GuardedFile.State.Original, GuardedFile.State.Unknown -> Severity.Warning
    GuardedFile.State.Busy -> Severity.Info
    GuardedFile.State.Error -> Severity.Error
    GuardedFile.State.Missing -> null
}
