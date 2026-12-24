package com.oratakashi.wwm.guard.theme.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.oratakashi.wwm.guard.theme.GuardTheme

@Composable
private fun turn(ms: Int): Float {
    val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)))
    return t
}

/** @param percent `null` while nobody knows how long it takes */
@Composable
fun FluentProgressBar(percent: Int?) {
    val c = GuardTheme.colors
    val t = if (percent == null) turn(1_500) else 0f
    val semantics = if (percent == null) Modifier.progressSemantics() else Modifier.progressSemantics(percent / 100f)
    Canvas(semantics.fillMaxWidth().height(3.dp).clipToBounds()) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(c.border, cornerRadius = round)
        val width = size.width * (percent?.div(100f) ?: 0.4f)
        val x = if (percent == null) (size.width + width) * t - width else 0f
        drawRoundRect(c.accent, Offset(x, 0f), Size(width, size.height), round)
    }
}

@Composable
fun FluentProgressRing() {
    val color = GuardTheme.colors.accent
    val t = turn(1_000)
    Canvas(Modifier.progressSemantics().size(20.dp)) {
        val line = 2.dp.toPx()
        drawArc(
            color, 360 * t, 100f, false, Offset(line / 2, line / 2), Size(size.width - line, size.height - line),
            style = Stroke(line, cap = StrokeCap.Round),
        )
    }
}
