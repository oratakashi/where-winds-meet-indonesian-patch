package com.oratakashi.wwm.guard.presentation.setup

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentCard
import com.oratakashi.wwm.guard.theme.component.FluentStatusIcon
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.Severity

@Composable
internal fun Step(number: Int, title: Int, text: Int, done: Boolean, button: Int, onClick: () -> Unit) =
    if (done) {
        StepCard(null, title, R.string.setup_done)
    } else {
        StepCard(number, title, text) { FluentButton(stringResource(button), ButtonStyle.Standard, onClick = onClick) }
    }

/** @param number `null` when the step is done */
@Composable
internal fun StepCard(number: Int?, title: Int, text: Int, button: (@Composable () -> Unit)? = null) = FluentCard {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        val c = GuardTheme.colors
        if (number == null) {
            FluentStatusIcon(Severity.Success, 24.dp)
        } else {
            Box(Modifier.size(24.dp).border(1.dp, c.mutedForeground, CircleShape), contentAlignment = Alignment.Center) {
                FluentText("$number", GuardTheme.type.caption)
            }
        }
        Column(Modifier.weight(1f)) {
            FluentText(stringResource(title))
            FluentText(stringResource(text), GuardTheme.type.caption, c.mutedForeground)
            button?.invoke()
        }
    }
}
