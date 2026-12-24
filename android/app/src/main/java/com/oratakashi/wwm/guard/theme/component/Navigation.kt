package com.oratakashi.wwm.guard.theme.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oratakashi.wwm.guard.theme.GuardTheme

class NavigationItem(val label: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)

enum class NavigationShape { BottomBar, Rail, Pane }

fun navigationShape(width: Dp) = when {
    width < 600.dp -> NavigationShape.BottomBar
    width < 840.dp -> NavigationShape.Rail
    else -> NavigationShape.Pane
}

/**
 * One navigation in three shapes, so turning the tablet does not move the user. The last item is
 * the settings: a pane keeps it at the bottom.
 */
@Composable
fun FluentNavigation(title: String, items: List<NavigationItem>, content: @Composable () -> Unit) {
    val current = rememberUpdatedState(content)
    // Keeps its state when the shape around it changes.
    val body = remember { movableContentOf { current.value() } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        when (val shape = navigationShape(maxWidth)) {
            NavigationShape.BottomBar -> Column {
                Box(Modifier.weight(1f)) { body() }
                Box(Modifier.fillMaxWidth().height(1.dp).background(GuardTheme.colors.border))
                Row(Modifier.fillMaxWidth()) { items.forEach { BarItem(it, Modifier.weight(1f)) } }
            }
            else -> Row {
                val wide = shape == NavigationShape.Pane
                Column(Modifier.width(if (wide) 240.dp else 56.dp).fillMaxHeight().padding(4.dp)) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (wide) FluentText(title, GuardTheme.type.bodyStrong, modifier = Modifier.padding(14.dp))
                        items.dropLast(1).forEach { PaneItem(it, wide) }
                    }
                    PaneItem(items.last(), wide)
                }
                val c = GuardTheme.colors
                val page = RoundedCornerShape(topStart = 8.dp)
                Box(Modifier.weight(1f).fillMaxHeight().background(c.layer, page).border(1.dp, c.border, page)) { body() }
            }
        }
    }
}

private fun Modifier.item(i: NavigationItem) = selectable(i.selected, role = Role.Tab, onClick = i.onClick)

@Composable
private fun BarItem(i: NavigationItem, modifier: Modifier) = Column(
    modifier.item(i).heightIn(min = 56.dp).padding(vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
) {
    val c = GuardTheme.colors
    FluentIcon(i.icon, color = if (i.selected) c.accent else c.mutedForeground)
    FluentText(i.label, GuardTheme.type.caption, if (i.selected) c.foreground else c.mutedForeground)
    Box(Modifier.size(16.dp, 3.dp).background(if (i.selected) c.accent else Color.Transparent, CircleShape))
}

@Composable
private fun PaneItem(i: NavigationItem, wide: Boolean) = Row(
    Modifier
        .fillMaxWidth()
        .clip(ControlShape)
        .background(if (i.selected) GuardTheme.colors.border else Color.Transparent)
        .item(i)
        .heightIn(min = 48.dp),
    horizontalArrangement = Arrangement.spacedBy(11.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(3.dp, 16.dp).background(if (i.selected) GuardTheme.colors.accent else Color.Transparent, CircleShape))
    // The label is read out even when only the icon fits.
    FluentIcon(i.icon, i.label.takeUnless { wide })
    if (wide) FluentText(i.label)
}
