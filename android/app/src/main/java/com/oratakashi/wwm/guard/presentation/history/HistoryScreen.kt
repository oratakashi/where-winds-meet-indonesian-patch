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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.text.IncidentText
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.FluentGroupTitle
import com.oratakashi.wwm.guard.theme.component.FluentHeading
import com.oratakashi.wwm.guard.theme.component.FluentProgressRing
import com.oratakashi.wwm.guard.theme.component.FluentRow
import com.oratakashi.wwm.guard.theme.component.FluentText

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
