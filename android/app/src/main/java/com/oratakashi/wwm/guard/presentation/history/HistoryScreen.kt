package com.oratakashi.wwm.guard.presentation.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.HistoryLine
import com.oratakashi.wwm.guard.presentation.common.message
import com.oratakashi.wwm.guard.text.IncidentText
import com.oratakashi.wwm.guard.theme.GuardIcons
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentCard
import com.oratakashi.wwm.guard.theme.component.FluentContentDialog
import com.oratakashi.wwm.guard.theme.component.FluentGroup
import com.oratakashi.wwm.guard.theme.component.FluentIcon
import com.oratakashi.wwm.guard.theme.component.FluentInfoBar
import com.oratakashi.wwm.guard.theme.component.FluentListCard
import com.oratakashi.wwm.guard.theme.component.FluentProgressRing
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.FluentTitleSpace
import com.oratakashi.wwm.guard.theme.component.FluentTitledPage
import com.oratakashi.wwm.guard.theme.component.PageWidth
import com.oratakashi.wwm.guard.theme.component.Severity

/** Laid out like `app/src/pages/history.rs`. */
@Composable
fun HistoryScreen(model: HistoryViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val list = rememberLazyListState()
    var asking by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.nav_history)
    // The first item is higher than what the title can shrink.
    val scrolled = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset else Int.MAX_VALUE }
    FluentTitledPage(title, list, scrolled) {
        LazyColumn(
            Modifier.fillMaxHeight().widthIn(max = PageWidth).fillMaxWidth(),
            list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { FluentTitleSpace(title) }
            state.error?.let {
                item { FluentInfoBar(Severity.Error, stringResource(R.string.error_title), message(it)) }
            }
            when (val content = state.content) {
                HistoryState.Content.Loading -> item { FluentProgressRing() }
                HistoryState.Content.Off -> item {
                    FluentText(stringResource(R.string.history_off), color = GuardTheme.colors.mutedForeground)
                }
                is HistoryState.Content.Lines -> {
                    item { Header(state.lastCheck, content.lines.isNotEmpty() && !state.busy) { asking = true } }
                    if (content.lines.isEmpty()) item { Empty() }
                    items(content.lines.groupBy { IncidentText.day(context, it.at) }.toList()) { (day, lines) ->
                        FluentGroup(day) { FluentListCard(lines) { Line(it) } }
                    }
                }
            }
        }
    }
    if (asking) {
        FluentContentDialog(
            stringResource(R.string.history_clear_title), stringResource(R.string.history_clear_text),
            stringResource(R.string.history_clear_button), stringResource(R.string.cancel), { asking = false },
        ) {
            asking = false
            model.clear()
        }
    }
}

@Composable
private fun Header(lastCheck: Long?, canClear: Boolean, clear: () -> Unit) = Row(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val context = LocalContext.current
    val text = lastCheck?.let { stringResource(R.string.last_check, IncidentText.time(context, it)) }
        ?: stringResource(R.string.history_not_checked)
    FluentText(text, GuardTheme.type.caption, GuardTheme.colors.mutedForeground, Modifier.weight(1f))
    FluentButton(stringResource(R.string.history_clear), ButtonStyle.Subtle, canClear, icon = GuardIcons.Delete, onClick = clear)
}

@Composable
private fun Empty() = FluentCard {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        FluentIcon(GuardIcons.History)
        Column(Modifier.weight(1f)) {
            FluentText(stringResource(R.string.history_empty))
            FluentText(stringResource(R.string.history_empty_hint), GuardTheme.type.caption, GuardTheme.colors.mutedForeground)
        }
    }
}

@Composable
private fun Line(line: HistoryLine) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    val clock = IncidentText.clock(LocalContext.current, line.at)
    FluentText(clock, color = GuardTheme.colors.mutedForeground, modifier = Modifier.widthIn(min = 60.dp))
    FluentText(line.text, modifier = Modifier.weight(1f))
}
