package com.oratakashi.wwm.guard.presentation.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.presentation.common.animationsOff
import com.oratakashi.wwm.guard.theme.GuardIcons
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.Motion
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentIcon
import com.oratakashi.wwm.guard.theme.component.FluentStatusIcon
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.OverlayShape
import com.oratakashi.wwm.guard.theme.component.Severity

/**
 * What belongs above the text of [page]: the way through Settings, or a picture of what it is for.
 *
 * @param local the setup up to Android 10
 * @param active the page has come to rest on screen
 */
@Composable
internal fun Illustration(page: SetupPage, local: Boolean, active: Boolean) = when (page) {
    SetupPage.Welcome -> Picture(1_700, active) { Reinstall(it) }
    SetupPage.Risk -> Picture(if (local) 600 else 1_100, active) { Risks(it, bank = !local) }
    SetupPage.Notifications -> Picture(1_500, active) { CodeInNotification(it) }
    SetupPage.Wifi -> Picture(1_600, active) { Connect(it) }
    SetupPage.Storage -> Picture(1_100, active) { ReplaceOne(it) }
    SetupPage.Battery -> Picture(1_300, active) { StaysAwake(it) }
    SetupPage.Developer, SetupPage.Usb, SetupPage.Wireless, SetupPage.Pair, SetupPage.Usage -> SettingsScene(page, active)
}

/** How far a movement is that begins at [from] and takes [ms], when the clock shows [now]. */
internal fun part(now: Float, from: Int, ms: Int, easing: Easing = Motion.Enter): Float =
    easing.transform(((now - from) / ms).coerceIn(0f, 1f))

/** Runs [content] once for [ms]; it gets the clock, to be read while drawing. */
@Composable
private fun Picture(ms: Int, active: Boolean, content: @Composable BoxScope.(now: () -> Float) -> Unit) = Column(Modifier.widthIn(max = 480.dp)) {
    val still = animationsOff()
    val clock = remember(still) { Animatable(if (still) ms.toFloat() else 0f) }
    var run by remember { mutableIntStateOf(0) }
    if (!still) {
        LaunchedEffect(active, run) {
            if (!active) return@LaunchedEffect
            clock.snapTo(0f)
            clock.animateTo(ms.toFloat(), tween(ms, LOOK_MS, LinearEasing))
        }
    }
    Box(
        Modifier
            .clearAndSetSemantics {}
            .fillMaxWidth()
            .height(200.dp)
            .clip(OverlayShape)
            .background(GuardTheme.colors.card)
            .border(1.dp, GuardTheme.colors.border, OverlayShape),
        contentAlignment = Alignment.Center,
    ) { content { clock.value } }
    if (!still) {
        Box(Modifier.align(Alignment.End)) {
            FluentButton(stringResource(R.string.guide_replay), ButtonStyle.Subtle, icon = GuardIcons.Replay) { run++ }
        }
    }
}

/** Time to see how it was before anything moves. */
private const val LOOK_MS = 300

/** The game puts its own file over the patch, the guard takes it away again. */
@Composable
private fun BoxScope.Reinstall(now: () -> Float) {
    FileTile("ID", patch = true)
    FileTile(
        "EN", patch = false,
        Modifier.graphicsLayer {
            val come = part(now(), 0, Motion.SLOW)
            val go = part(now(), 1_200, Motion.SLOW, Motion.Exit)
            translationX = ((1 - come) * 120 + 10 - go * 120).dp.toPx()
            translationY = 10.dp.toPx()
            alpha = come * (1 - go)
        },
    )
    Badge(Modifier.offset(38.dp, 44.dp).appear { part(now(), 750, Motion.NORMAL) }) {
        FluentIcon(GuardIcons.Shield, color = GuardTheme.colors.accentForeground, size = 26.dp)
    }
}

/** One mark for each risk the text names. */
@Composable
private fun Risks(now: () -> Float, bank: Boolean) = Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
    val icons = if (bank) listOf(GuardIcons.Bank, GuardIcons.Account) else listOf(GuardIcons.Account)
    icons.forEachIndexed { i, icon ->
        Box(contentAlignment = Alignment.Center) {
            IconTile(icon)
            Box(Modifier.offset(38.dp, (-38).dp).appear { part(now(), i * 500, Motion.NORMAL) }) {
                FluentStatusIcon(Severity.Warning, 28.dp)
            }
        }
    }
}

/** The notification comes down, and the code goes into it. */
@Composable
private fun CodeInNotification(now: () -> Float) {
    val c = GuardTheme.colors
    Column(
        Modifier
            .graphicsLayer {
                val come = part(now(), 0, Motion.SLOW)
                translationY = (come - 1) * 60.dp.toPx()
                alpha = 0.3f + 0.7f * come
            }
            .background(c.background, OverlayShape)
            .border(1.5.dp, c.mutedForeground, OverlayShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            FluentIcon(GuardIcons.Bell, color = c.accent, size = 24.dp)
            Line(110)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SceneState.CODE.forEachIndexed { i, digit ->
                Box(
                    Modifier.size(26.dp, 34.dp).border(1.dp, c.mutedForeground, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.graphicsLayer { alpha = part(now(), 500 + i * 150, Motion.FAST) }) { Letters("$digit", 18, c.foreground) }
                }
            }
        }
    }
}

/** The signal fills up, then reaches the device. */
@Composable
private fun Connect(now: () -> Float) = Row(verticalAlignment = Alignment.CenterVertically) {
    val c = GuardTheme.colors
    Canvas(Modifier.size(96.dp, 76.dp)) {
        val line = 6.dp.toPx()
        val dot = Offset(size.width / 2, size.height - line)
        for (i in 0..3) {
            val color = lerp(c.border.copy(alpha = 0.25f), c.accent, part(now(), i * 200, Motion.NORMAL))
            if (i == 0) {
                drawCircle(color, line, dot)
            } else {
                val r = i * 20.dp.toPx()
                drawArc(color, 225f, 90f, false, dot - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(line, cap = StrokeCap.Round))
            }
        }
    }
    Canvas(Modifier.size(72.dp, 76.dp)) {
        val y = size.height / 2
        val gap = 8.dp.toPx()
        val end = size.width - gap
        drawLine(c.border.copy(alpha = 0.25f), Offset(gap, y), Offset(end, y), 3.dp.toPx(), StrokeCap.Round)
        val to = gap + (end - gap) * part(now(), 900, Motion.SLOW, Motion.Move)
        if (to > gap) drawLine(c.accent, Offset(gap, y), Offset(to, y), 3.dp.toPx(), StrokeCap.Round)
    }
    Phone {
        Box(Modifier.align(Alignment.Center).appear { part(now(), 1_300, Motion.NORMAL) }) { FluentStatusIcon(Severity.Success, 32.dp) }
    }
}

/** One file of the folder is replaced, the others stay as they are. */
@Composable
private fun ReplaceOne(now: () -> Float) {
    val c = GuardTheme.colors
    Box(Modifier.size(252.dp, 150.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 8.dp.toPx()
            val tab = 16.dp.toPx()
            val inset = 1.dp.toPx()
            val (w, h) = size.width - inset to size.height - inset
            val path = Path().apply {
                moveTo(inset, h - r)
                lineTo(inset, inset + r)
                quadraticTo(inset, inset, inset + r, inset)
                lineTo(w * 0.32f, inset)
                lineTo(w * 0.32f + tab, inset + tab)
                lineTo(w - r, inset + tab)
                quadraticTo(w, inset + tab, w, inset + tab + r)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(inset + r, h)
                quadraticTo(inset, h, inset, h - r)
            }
            drawPath(path, c.background)
            drawPath(path, c.mutedForeground, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
        }
        Row(Modifier.padding(top = 16.dp).clipToBounds(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FileTile(null, patch = false)
            Box {
                FileTile(
                    "EN", patch = false,
                    Modifier.graphicsLayer {
                        val go = part(now(), 0, Motion.NORMAL, Motion.Exit)
                        translationY = go * size.height
                        alpha = 1 - go
                    },
                )
                FileTile(
                    "ID", patch = true,
                    Modifier.graphicsLayer {
                        val come = part(now(), 350, Motion.SLOW)
                        translationY = (come - 1) * size.height
                        alpha = come
                    },
                )
            }
            FileTile(null, patch = false)
        }
    }
}

/** The screen goes to sleep, the guard does not. */
@Composable
private fun BoxScope.StaysAwake(now: () -> Float) {
    val c = GuardTheme.colors
    Phone {
        Column(Modifier.align(Alignment.TopCenter).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Line(48)
            Line(48)
            Line(30)
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = (part(now(), 0, Motion.SLOW + Motion.FAST, Motion.Move) - 1) * size.height }
                .background(Color(0xff2a2a2c)),
            contentAlignment = Alignment.TopCenter,
        ) { Box(Modifier.padding(top = 18.dp)) { FluentIcon(GuardIcons.Moon, color = Color.White, size = 28.dp) } }
    }
    Badge(
        Modifier.offset(y = 26.dp).graphicsLayer {
            // Shows itself once more when the rest is dark.
            val up = part(now(), 700, Motion.NORMAL) - part(now(), 950, Motion.NORMAL, Motion.Move)
            scaleX = 1 + 0.2f * up
            scaleY = scaleX
        },
    ) { FluentIcon(GuardIcons.Shield, color = c.accentForeground, size = 26.dp) }
}

private fun Modifier.appear(progress: () -> Float) = graphicsLayer {
    val p = progress()
    alpha = p
    scaleX = 0.6f + 0.4f * p
    scaleY = scaleX
}

@Composable
private fun Badge(modifier: Modifier, content: @Composable () -> Unit) = Box(
    modifier.size(44.dp).background(GuardTheme.colors.accent, CircleShape),
    contentAlignment = Alignment.Center,
) { content() }

/** @param language `null` for a file that is not about language */
@Composable
private fun FileTile(language: String?, patch: Boolean, modifier: Modifier = Modifier) {
    val c = GuardTheme.colors
    val color = if (patch) c.accent else c.mutedForeground
    Column(
        modifier.size(66.dp, 84.dp).background(c.card, OverlayShape).border(if (patch) 2.dp else 1.5.dp, color, OverlayShape),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (language == null) Line(38) else Letters(language, 24, color)
        Line(38)
        Line(38)
    }
}

@Composable
private fun IconTile(icon: ImageVector) {
    val c = GuardTheme.colors
    Box(
        Modifier.size(84.dp).background(c.background, OverlayShape).border(1.5.dp, c.mutedForeground, OverlayShape),
        contentAlignment = Alignment.Center,
    ) { FluentIcon(icon, size = 44.dp) }
}

@Composable
private fun Phone(content: @Composable BoxScope.() -> Unit) {
    val c = GuardTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.size(88.dp, 152.dp).clip(shape).background(c.background).border(2.dp, c.mutedForeground, shape).padding(2.dp),
        content = content,
    )
}

/** Stands for a line of text. */
@Composable
private fun Line(width: Int) =
    Box(Modifier.width(width.dp).height(4.dp).background(GuardTheme.colors.mutedForeground.copy(alpha = 0.4f), CircleShape))

/** Part of the drawing: does not grow with the font. */
@Composable
private fun Letters(text: String, dp: Int, color: Color) {
    val size = with(LocalDensity.current) { dp.dp.toSp() }
    FluentText(text, GuardTheme.type.bodyStrong.copy(fontSize = size, lineHeight = size), color)
}
