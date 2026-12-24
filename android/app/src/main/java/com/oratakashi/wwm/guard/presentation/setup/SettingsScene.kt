package com.oratakashi.wwm.guard.presentation.setup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.presentation.common.animationsOff
import com.oratakashi.wwm.guard.theme.GuardIcons
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.Motion
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.FluentToggle
import kotlinx.coroutines.delay

/**
 * Plays once how to do [page] on a drawing of the Settings app. The text of the page says the same.
 *
 * @param active the page has come to rest on screen
 */
@Composable
internal fun SettingsScene(page: SetupPage, active: Boolean) = Column(Modifier.widthIn(max = 480.dp)) {
    // One picture that shows where to tap.
    val still = animationsOff()
    var state by remember(page, still) { mutableStateOf(if (still) SceneState.still(page) else SceneState(page)) }
    var playing by remember(page, still) { mutableStateOf(!still) }
    if (!still) {
        LaunchedEffect(active) {
            // From the beginning, also when the user comes back to this page.
            if (active) {
                state = SceneState(page)
                playing = true
            }
        }
    }
    Device(state, playing && active) { playing = false }
    val label = @Composable { modifier: Modifier ->
        FluentText(stringResource(R.string.guide_label), GuardTheme.type.caption, GuardTheme.colors.mutedForeground, modifier)
    }
    // One button, so that the keyboard focus stays on it when it changes.
    val control = @Composable {
        if (!still) {
            val (text, icon) = when {
                playing -> R.string.guide_pause to GuardIcons.Pause
                state.hot != null -> R.string.guide_resume to GuardIcons.Play
                else -> R.string.guide_replay to GuardIcons.Replay
            }
            FluentButton(stringResource(text), ButtonStyle.Subtle, icon = icon) {
                if (!playing && state.hot == null) state = SceneState(page)
                playing = !playing
            }
        }
    }
    // Next to a large button the text would get one word per line.
    if (LocalDensity.current.fontScale > 1.3f) {
        label(Modifier.padding(top = 8.dp))
        Box(Modifier.align(Alignment.End)) { control() }
    } else {
        Row(Modifier.padding(top = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            label(Modifier.weight(1f).padding(end = 8.dp))
            control()
        }
    }
}

/** The frame, its screen, and the finger. */
@Composable
private fun Device(state: SceneState, playing: Boolean, ended: () -> Unit) {
    val c = GuardTheme.colors
    var screen by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var target by remember { mutableStateOf<Offset?>(null) }
    val finger = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val press = remember { Animatable(1f) }
    val located: (LayoutCoordinates) -> Unit = { spot ->
        val s = screen
        if (s != null && s.isAttached && spot.isAttached) {
            target = s.localPositionOf(spot, Offset(spot.size.width / 2f, spot.size.height / 2f))
        }
    }
    LaunchedEffect(state, playing) {
        if (!playing) return@LaunchedEffect
        press.snapTo(1f)
        // Comes in from the lower edge the first time.
        val edge = screen?.size
        if (finger.value == Offset.Zero && edge != null) finger.snapTo(Offset(edge.width / 2f, edge.height * 1.2f))
        while (true) {
            val spot = state.hot ?: break
            if (spot == Spot.Send && !state.typeNext()) {
                delay(TYPE_MS)
                continue
            }
            if (spot == Spot.Build && state.taps > 0) {
                delay(AGAIN_MS)
            } else {
                delay(LOOK_MS)
                target?.let { finger.animateTo(it, tween(Motion.SLOW, easing = Motion.Move)) }
            }
            press.animateTo(0.65f, tween(Motion.FAST / 2))
            press.animateTo(1f, tween(Motion.FAST / 2))
            state.tap()
        }
        ended()
    }

    // The font decides, so that nothing below moves when a box opens.
    val height = with(LocalDensity.current) { (if (state.page == SetupPage.Pair) 300 else 240).sp.toDp() }
    Box(
        Modifier
            .clearAndSetSemantics {}
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xff2a2a2c))
            .border(1.dp, c.controlBorder, RoundedCornerShape(16.dp))
            .padding(8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.background)
            .heightIn(min = height)
            .onGloballyPositioned { screen = it },
    ) {
        Screen(state, located)
        // Not over the digits while they are typed.
        if (playing && !(state.replying && state.typed != SceneState.CODE)) {
            Box(
                Modifier
                    .graphicsLayer {
                        translationX = finger.value.x - size.width / 2
                        translationY = finger.value.y - size.height / 2
                        scaleX = press.value
                        scaleY = press.value
                    }
                    .size(34.dp)
                    .background(c.accent.copy(alpha = 0.35f), CircleShape)
                    .border(2.dp, c.accent, CircleShape),
            )
        }
    }
}

/** Time to see what changed before the finger moves on. */
private const val LOOK_MS = 700L
private const val AGAIN_MS = 120L
private const val TYPE_MS = 260L

@Composable
private fun BoxScope.Screen(state: SceneState, located: (LayoutCoordinates) -> Unit) {
    val hot = state.hot

    @Composable
    fun item(label: Int, sub: String, spot: Spot? = null, on: Boolean? = null) =
        Item(stringResource(label), sub, on, spot != null && spot == hot, located)

    when (state.page) {
        SetupPage.Developer -> {
            SettingsPage(R.string.menu_software) {
                item(R.string.menu_version, "17")
                item(R.string.menu_build, "ABC1.123456.001", Spot.Build)
                item(R.string.menu_security, "2026-12-01")
            }
            Overlay(state.taps > 0, Alignment.BottomCenter) {
                val left = SceneState.TAPS - state.taps
                FluentText(
                    if (left > 0) stringResource(R.string.guide_taps_left, "$left") else stringResource(R.string.guide_is_developer),
                    GuardTheme.type.caption, GuardTheme.colors.background,
                    Modifier.background(GuardTheme.colors.foreground, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        SetupPage.Usb, SetupPage.Wireless -> {
            val usb = state.page == SetupPage.Usb
            SettingsPage(R.string.menu_developer) {
                item(R.string.menu_usb, stringResource(R.string.menu_usb_hint), Spot.Toggle.takeIf { usb }, if (usb) state.on else true)
                item(R.string.menu_wireless, stringResource(R.string.menu_wireless_hint), Spot.Toggle.takeIf { !usb }, !usb && state.on)
            }
            Scrim(state.asking)
            Overlay(state.asking, Alignment.BottomCenter) {
                Panel {
                    FluentText(stringResource(if (usb) R.string.menu_allow_usb else R.string.menu_allow_wireless), GuardTheme.type.bodyStrong)
                    Key(if (usb) "OK" else stringResource(R.string.menu_allow), hot == Spot.Allow, located)
                }
            }
        }
        SetupPage.Pair -> {
            Crossfade(state.opened, animationSpec = tween(Motion.NORMAL)) { opened ->
                if (opened) {
                    SettingsPage(R.string.menu_wireless) {
                        item(R.string.menu_name, "Galaxy Tab")
                        item(R.string.menu_pair, stringResource(R.string.menu_pair_hint), Spot.Pair)
                        item(R.string.menu_address, "192.168.1.20:41235")
                    }
                } else {
                    SettingsPage(R.string.menu_developer) {
                        item(R.string.menu_usb, stringResource(R.string.menu_usb_hint), on = true)
                        item(R.string.menu_wireless, stringResource(R.string.menu_wireless_hint), Spot.Wireless, true)
                    }
                }
            }
            Scrim(state.codeShown && !state.sent)
            Overlay(state.codeShown && !state.sent, Alignment.BottomCenter) {
                Panel {
                    FluentText(stringResource(R.string.menu_pair_title), GuardTheme.type.bodyStrong)
                    FluentText(stringResource(R.string.menu_code), GuardTheme.type.caption, GuardTheme.colors.mutedForeground)
                    FluentText(SceneState.CODE, GuardTheme.type.title.copy(letterSpacing = 6.sp))
                }
            }
            // After the code, as in reality.
            Overlay(state.codeShown, Alignment.TopCenter, wait = Motion.SLOW) { Notification(state, located) }
        }
        SetupPage.Usage -> Crossfade(state.opened, animationSpec = tween(Motion.NORMAL)) { opened ->
            if (opened) {
                SettingsPage(R.string.app_name) {
                    item(R.string.menu_usage_allow, stringResource(R.string.menu_usage_text), Spot.Toggle, state.on)
                }
            } else {
                SettingsPage(R.string.setup_usage_title) {
                    item(R.string.app_name, stringResource(R.string.menu_usage_hint), Spot.App)
                }
            }
        }
        else -> {}
    }
}

/** Dims the page behind a box of the system. */
@Composable
private fun BoxScope.Scrim(visible: Boolean) = AnimatedVisibility(
    visible, Modifier.matchParentSize(), enter = fadeIn(tween(Motion.NORMAL)), exit = fadeOut(tween(Motion.FAST)),
) { Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))) }

/** Something over the page, from the edge it stands at. */
@Composable
private fun BoxScope.Overlay(visible: Boolean, at: Alignment, wait: Int = 0, content: @Composable () -> Unit) {
    val from = if (at == Alignment.TopCenter) -1 else 1
    AnimatedVisibility(
        visible,
        Modifier.align(at).padding(8.dp),
        enter = slideInVertically(tween(Motion.NORMAL, wait, Motion.Enter)) { from * it / 2 } + fadeIn(tween(Motion.NORMAL, wait)),
        exit = slideOutVertically(tween(Motion.FAST, easing = Motion.Exit)) { from * it / 2 } + fadeOut(tween(Motion.FAST)),
    ) { content() }
}

@Composable
private fun SettingsPage(title: Int, items: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    FluentText(stringResource(title), GuardTheme.type.subtitle)
    items()
}

/** @param hot the one to tap, framed */
@Composable
private fun Item(label: String, sub: String, on: Boolean?, hot: Boolean, located: (LayoutCoordinates) -> Unit) {
    val c = GuardTheme.colors
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.card, shape)
            .then(if (hot) Modifier.onGloballyPositioned(located).border(2.dp, c.accent, shape) else Modifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            FluentText(label)
            FluentText(sub, GuardTheme.type.caption, c.mutedForeground)
        }
        on?.let { FluentToggle(it) }
    }
}

/** Our own notification, where the code goes. */
@Composable
private fun Notification(state: SceneState, located: (LayoutCoordinates) -> Unit) = Panel {
    val c = GuardTheme.colors
    FluentText(stringResource(R.string.app_name), GuardTheme.type.caption, c.mutedForeground)
    if (state.sent) {
        FluentText(stringResource(R.string.pairing_done_title), GuardTheme.type.bodyStrong)
        return@Panel
    }
    FluentText(stringResource(R.string.pairing_found_title), GuardTheme.type.bodyStrong)
    if (!state.replying) {
        Key(stringResource(R.string.pairing_enter_code), state.hot == Spot.Reply, located)
        return@Panel
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(4.dp)
        Box(Modifier.weight(1f).background(c.control, shape).border(1.dp, c.accent, shape).padding(horizontal = 12.dp, vertical = 6.dp)) {
            FluentText(state.typed, GuardTheme.type.body.copy(letterSpacing = 3.sp))
        }
        Key(stringResource(R.string.guide_send), state.hot == Spot.Send, located)
    }
}

/** Looks like a button, but only the finger in the picture taps it. */
@Composable
private fun Key(text: String, hot: Boolean, located: (LayoutCoordinates) -> Unit) {
    val c = GuardTheme.colors
    Box(
        Modifier
            .then(if (hot) Modifier.onGloballyPositioned(located) else Modifier)
            .background(c.accent, RoundedCornerShape(4.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) { FluentText(text, color = c.accentForeground) }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    val c = GuardTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().background(c.background, shape).background(c.card, shape).border(1.dp, c.controlBorder, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}
