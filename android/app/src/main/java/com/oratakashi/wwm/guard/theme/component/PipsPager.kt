package com.oratakashi.wwm.guard.theme.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import com.oratakashi.wwm.guard.theme.GuardTheme

/** WinUI `PipsPager`, only to look at: which of [count] pages this is. */
@Composable
fun FluentPips(count: Int, selected: Int, description: String) = Row(
    Modifier.clearAndSetSemantics {
        contentDescription = description
        // The button that turns the page keeps the focus, so TalkBack has to say where we are.
        liveRegion = LiveRegionMode.Polite
    },
    verticalAlignment = Alignment.CenterVertically,
) {
    val c = GuardTheme.colors
    repeat(count) { i ->
        Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
            val on = i == selected
            Box(Modifier.size(if (on) 8.dp else 5.dp).background(if (on) c.accent else c.mutedForeground, CircleShape))
        }
    }
}
