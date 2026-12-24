package com.oratakashi.wwm.guard.theme.component

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.oratakashi.wwm.guard.theme.GuardTheme
import kotlin.math.roundToInt

/** What lies over the window background where the page is. */
internal val LocalPageLayer = staticCompositionLocalOf { Color.Transparent }

/** The widest a page gets, margins included. */
val PageWidth = 832.dp

/** From `title` to the size of `bodyStrong`. */
private const val SMALL = 0.5f

/** How far the title has shrunk, 0 to 1, after scrolling [scrolled] of the [range] it can lose. */
internal fun titleShrink(scrolled: Int, range: Int): Float = if (range <= 0) 0f else (scrolled.toFloat() / range).coerceIn(0f, 1f)

/**
 * A page whose large title shrinks into a bar while [content] scrolls below it. The content has
 * to start with [FluentTitleSpace].
 *
 * @param scrolled how far from the top, in pixels
 */
@Composable
fun FluentTitledPage(title: String, scroll: ScrollableState, scrolled: () -> Int, content: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
        content()
        val c = GuardTheme.colors
        Layout(
            content = {
                FluentHeading(title)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            },
            // What scrolled below must not be touched through the bar, but the page can be dragged by it.
            modifier = Modifier
                .semantics { traversalIndex = -1f }
                .scrollable(scroll, Orientation.Vertical, reverseDirection = true)
                .background(LocalPageLayer.current.compositeOver(c.background))
                .clipToBounds(),
        ) { (text, line), constraints ->
            val side = 16.dp.roundToPx()
            val width = minOf(constraints.maxWidth, PageWidth.roundToPx()) - 2 * side
            val t = text.measure(Constraints(maxWidth = width))
            val l = line.measure(Constraints.fixedWidth(constraints.maxWidth))
            val (above, margin) = 20.dp.roundToPx() to 12.dp.roundToPx()
            val large = above + t.height + margin
            val small = margin + (t.height * SMALL).roundToInt() + margin
            val shrink = titleShrink(scrolled(), large - small)
            val height = lerp(large, small, shrink)
            layout(constraints.maxWidth, height) {
                t.placeWithLayer(side, lerp(above, margin, shrink)) {
                    scaleX = lerp(1f, SMALL, shrink)
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                l.placeWithLayer(0, height - l.height) { alpha = shrink }
            }
        }
    }

/** As high as the large title, which is drawn over it. 12 dp have to follow. */
@Composable
fun FluentTitleSpace(title: String) =
    FluentText(title, GuardTheme.type.title, modifier = Modifier.padding(top = 20.dp).alpha(0f).clearAndSetSemantics {})
