package com.oratakashi.wwm.guard.theme.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oratakashi.wwm.guard.theme.GuardIcons
import com.oratakashi.wwm.guard.theme.GuardTheme

internal val ControlShape = RoundedCornerShape(4.dp)

/** Dialogs and the page layer. */
internal val OverlayShape = RoundedCornerShape(8.dp)

@Composable
fun FluentText(
    text: String,
    style: TextStyle = GuardTheme.type.body,
    color: Color = GuardTheme.colors.foreground,
    modifier: Modifier = Modifier,
) = BasicText(text, modifier, style.copy(color = color))

@Composable
fun FluentHeading(text: String, style: TextStyle = GuardTheme.type.title) =
    FluentText(text, style, modifier = Modifier.semantics { heading() })

@Composable
fun FluentIcon(
    icon: ImageVector,
    description: String? = null,
    color: Color = GuardTheme.colors.foreground,
    size: Dp = 20.dp,
) = Image(icon, description, Modifier.size(size), colorFilter = ColorFilter.tint(color))

/** Cards under one heading, stacked like in Windows Settings. */
@Composable
fun FluentGroup(title: String, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().padding(top = 12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    FluentGroupTitle(title)
    content()
}

@Composable
fun FluentGroupTitle(title: String) = Box(Modifier.padding(bottom = 4.dp)) {
    FluentHeading(title, GuardTheme.type.bodyStrong)
}

@Composable
private fun Modifier.card() = fillMaxWidth()
    .background(GuardTheme.colors.card, ControlShape)
    .border(1.dp, GuardTheme.colors.border, ControlShape)

/** Always its own layer: `alpha(1f)` drops it, and a card around it then stayed undrawn until touched. */
private fun Modifier.dimmed(dim: Boolean) = graphicsLayer { alpha = if (dim) 0.4f else 1f }

@Composable
fun FluentCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.card().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
)

/** One card for several rows, with a line between them. */
@Composable
fun <T> FluentListCard(items: List<T>, row: @Composable (T) -> Unit) = Column(Modifier.card()) {
    items.forEachIndexed { i, item ->
        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(GuardTheme.colors.border))
        row(item)
    }
}

@Composable
fun FluentButton(
    text: String,
    style: ButtonStyle = ButtonStyle.Accent,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    /** As wide as [modifier] makes it (dialog footers). */
    wide: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val colors = GuardTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val fill = when (style) {
        ButtonStyle.Accent -> if (pressed) colors.accentPressed else colors.accent
        ButtonStyle.Standard -> if (pressed) colors.controlPressed else colors.control
        ButtonStyle.Subtle -> if (pressed) colors.border else Color.Transparent
    }
    val line = if (style == ButtonStyle.Standard) colors.controlBorder else Color.Transparent
    // 32 dp to look at, 48 dp to hit.
    Box(
        modifier
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .dimmed(!enabled),
        contentAlignment = Alignment.Center,
        propagateMinConstraints = false,
    ) {
        Box(
            (if (wide) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = 32.dp)
                .background(fill, ControlShape)
                .indication(source, LocalIndication.current)
                .border(1.dp, line, ControlShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            val color = if (style == ButtonStyle.Accent) colors.accentForeground else colors.foreground
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                icon?.let { FluentIcon(it, color = color, size = 16.dp) }
                FluentText(text, color = color)
            }
        }
    }
}

/** Only the switch; the row around it is what gets touched. */
@Composable
fun FluentToggle(on: Boolean) {
    val c = GuardTheme.colors
    val at by animateFloatAsState(if (on) 1f else 0f)
    Box(
        Modifier
            .size(40.dp, 20.dp)
            .background(if (on) c.accent else c.control, CircleShape)
            .border(1.dp, if (on) Color.Transparent else c.mutedForeground, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .graphicsLayer { translationX = (4 + 20 * at).dp.toPx() }
                .size(12.dp)
                .background(if (on) c.accentForeground else c.mutedForeground, CircleShape),
        )
    }
}

/** WinUI `RadioButton`, for a few choices that all fit on screen. */
@Composable
fun FluentRadio(text: String, selected: Boolean, onClick: () -> Unit) = Row(
    Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(end = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val c = GuardTheme.colors
    Box(
        Modifier
            .size(20.dp)
            .background(if (selected) c.accent else Color.Transparent, CircleShape)
            .border(1.dp, if (selected) Color.Transparent else c.mutedForeground, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(10.dp).background(c.accentForeground, CircleShape))
    }
    FluentText(text)
}

@Composable
private fun RowText(title: String, hint: String?, modifier: Modifier) = Column(modifier) {
    FluentText(title)
    hint?.let { FluentText(it, GuardTheme.type.caption, GuardTheme.colors.mutedForeground) }
}

@Composable
private fun CardRow(title: String, hint: String?, modifier: Modifier, end: @Composable () -> Unit) = Row(
    modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    RowText(title, hint, Modifier.weight(1f))
    end()
}

/** A card with one setting and its switch. All of it can be touched. */
@Composable
fun FluentToggleRow(title: String, hint: String?, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = CardRow(
    title,
    hint,
    Modifier
        .card()
        .toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
        .dimmed(!enabled),
) { FluentToggle(on) }

/** A card with one thing and something at its end. */
@Composable
fun FluentRow(title: String, hint: String?, end: @Composable () -> Unit) = CardRow(title, hint, Modifier.card(), end)

@Composable
private fun Severity?.color(): Color {
    val c = GuardTheme.colors
    return when (this) {
        Severity.Info -> c.info
        Severity.Success -> c.success
        Severity.Warning -> c.warning
        Severity.Error -> c.destructive
        null -> c.mutedForeground
    }
}

private val Severity?.mark
    get() = when (this) {
        Severity.Info, null -> GuardIcons.Info
        Severity.Success -> GuardIcons.Check
        Severity.Warning -> GuardIcons.Important
        Severity.Error -> GuardIcons.Dismiss
    }

/** A filled circle with a mark in it, as in `InfoBar` and Windows Update. */
@Composable
fun FluentStatusIcon(severity: Severity?, size: Dp = 16.dp, mark: ImageVector = severity.mark) = Box(
    Modifier.size(size).background(severity.color(), CircleShape),
    contentAlignment = Alignment.Center,
) { FluentIcon(mark, color = GuardTheme.colors.accentForeground, size = size) }

/** The state of one thing: mark and word. */
@Composable
fun FluentStatus(text: String, severity: Severity?, mark: ImageVector = severity.mark) = Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    FluentStatusIcon(severity, mark = mark)
    FluentText(text)
}

/** How things are, first on the page. Read out by TalkBack when it changes. */
@Composable
fun FluentStatusCard(
    severity: Severity?,
    title: String,
    text: String?,
    mark: ImageVector = severity.mark,
    footnote: String? = null,
    action: (@Composable () -> Unit)? = null,
) = Row(
    Modifier.card().padding(horizontal = 16.dp, vertical = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    FluentStatusIcon(severity, 40.dp, mark)
    Column(Modifier.weight(1f)) {
        FluentText(title, GuardTheme.type.subtitle)
        text?.let { FluentText(it, color = GuardTheme.colors.mutedForeground) }
        footnote?.let { FluentText(it, GuardTheme.type.caption, GuardTheme.colors.mutedForeground) }
        action?.let { Box(Modifier.padding(top = 8.dp)) { it() } }
    }
}

/** Read out by TalkBack when it changes. */
@Composable
fun FluentInfoBar(severity: Severity, title: String, text: String?, actions: (@Composable () -> Unit)? = null) {
    val c = GuardTheme.colors
    val back = when (severity) {
        Severity.Info -> c.infoBackground
        Severity.Success -> c.successBackground
        Severity.Warning -> c.warningBackground
        Severity.Error -> c.destructiveBackground
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(back, ControlShape)
            .border(1.dp, c.border, ControlShape)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.padding(top = 2.dp)) { FluentStatusIcon(severity) }
        Column(Modifier.weight(1f)) {
            FluentText(title, GuardTheme.type.bodyStrong)
            text?.let { FluentText(it) }
            actions?.let { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { it() } }
        }
    }
}
