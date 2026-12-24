package com.oratakashi.wwm.guard.theme.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.oratakashi.wwm.guard.theme.GuardTheme

/** A question before something that cannot simply be undone. */
@Composable
fun FluentContentDialog(
    title: String,
    text: String,
    primary: String,
    cancel: String,
    onCancel: () -> Unit,
    onPrimary: () -> Unit,
) = Dialog(onCancel) {
    val c = GuardTheme.colors
    Column(
        Modifier
            .widthIn(max = 480.dp)
            .clip(OverlayShape)
            .background(c.background)
            .background(c.card)
            .border(1.dp, c.border, OverlayShape),
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FluentHeading(title, GuardTheme.type.subtitle)
            FluentText(text)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        Row(
            Modifier.fillMaxWidth().background(c.background).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FluentButton(primary, modifier = Modifier.weight(1f), wide = true, onClick = onPrimary)
            FluentButton(cancel, ButtonStyle.Standard, modifier = Modifier.weight(1f), wide = true, onClick = onCancel)
        }
    }
}
