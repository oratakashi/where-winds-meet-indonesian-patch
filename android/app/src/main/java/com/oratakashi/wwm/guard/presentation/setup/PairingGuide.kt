package com.oratakashi.wwm.guard.presentation.setup

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.theme.GuardIcons
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentCard
import com.oratakashi.wwm.guard.theme.component.FluentIcon
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.FluentToggle
import kotlinx.coroutines.delay

/** Shows the way on a drawing of the Settings app, to try out or to watch. */
@Composable
fun PairingGuide(actual: GuideStep) {
    val state = remember { GuideState() }
    var playing by remember { mutableStateOf(false) }
    val resolver = LocalContext.current.contentResolver
    val still = remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }

    LaunchedEffect(actual) {
        playing = false
        state.go(actual)
    }
    if (state.finished) {
        LaunchedEffect(state.step) {
            delay(1_200)
            state.next()
        }
    }

    FluentCard {
        FluentText(stringResource(R.string.guide_label), GuardTheme.type.caption, GuardTheme.colors.mutedForeground)
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val (title, text) = words(state.step)
            FluentText("${state.step.ordinal + 1}/${GuideStep.entries.size}. ${stringResource(title)}", GuardTheme.type.bodyStrong)
            FluentText(stringResource(text), color = GuardTheme.colors.mutedForeground)
        }
        Device(state, playing) { playing = false }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Without animations every step is a picture to tap through.
            if (!still) {
                FluentButton(stringResource(if (playing) R.string.guide_pause else R.string.guide_play), ButtonStyle.Standard) {
                    if (!playing && state.step == GuideStep.Done) state.go(GuideStep.Developer)
                    playing = !playing
                }
            }
            FluentButton(stringResource(R.string.back), ButtonStyle.Standard, state.step != GuideStep.Developer) {
                playing = false
                state.back()
            }
            FluentButton(stringResource(R.string.guide_next), ButtonStyle.Standard, state.step != GuideStep.Done) {
                playing = false
                state.next()
            }
        }
    }
}

private fun words(step: GuideStep) = when (step) {
    GuideStep.Developer -> R.string.guide_developer_title to R.string.guide_developer_text
    GuideStep.Debugging -> R.string.guide_debugging_title to R.string.guide_debugging_text
    GuideStep.Code -> R.string.guide_code_title to R.string.guide_code_text
    GuideStep.Reply -> R.string.guide_reply_title to R.string.guide_reply_text
    GuideStep.Done -> R.string.guide_done_title to R.string.guide_done_text
}

/** The frame, its screen, and the finger that plays the example. */
@Composable
private fun Device(state: GuideState, playing: Boolean, touched: () -> Unit) {
    val c = GuardTheme.colors
    var screen by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var target by remember { mutableStateOf<Offset?>(null) }
    val finger = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val press = remember { Animatable(1f) }
    val tap: (Spot) -> Unit = {
        touched()
        state.tap(it)
    }
    val located: (LayoutCoordinates) -> Unit = { spot ->
        val s = screen
        if (s != null && s.isAttached && spot.isAttached) {
            target = s.localPositionOf(spot, Offset(spot.size.width / 2f, spot.size.height / 2f))
        }
    }

    LaunchedEffect(playing) {
        while (playing) {
            val spot = state.hot
            if (spot == null) {
                if (state.step == GuideStep.Done) touched()
                delay(200)
                continue
            }
            if (spot == Spot.Send && !state.typeNext()) {
                delay(260)
                continue
            }
            val quick = spot == Spot.Build && state.taps > 0
            delay(if (quick) 80 else 600)
            target?.let { finger.animateTo(it, tween(if (quick) 80 else 600)) }
            press.animateTo(0.65f, tween(90))
            press.animateTo(1f, tween(90))
            state.tap(spot)
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xff2a2a2c))
            .border(1.dp, c.controlBorder, RoundedCornerShape(16.dp))
            .padding(8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.background)
            .heightIn(min = 300.dp)
            .onGloballyPositioned { screen = it },
    ) {
        Screen(state, tap, located, touched)
        if (playing) {
            Box(
                Modifier
                    .offset { IntOffset((finger.value.x - 17.dp.toPx()).toInt(), (finger.value.y - 17.dp.toPx()).toInt()) }
                    .graphicsLayer {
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

@Composable
private fun BoxScope.Screen(state: GuideState, tap: (Spot) -> Unit, located: (LayoutCoordinates) -> Unit, touched: () -> Unit) {
    val hot = state.hot

    @Composable
    fun item(label: String, sub: String, spot: Spot? = null, on: Boolean? = null) =
        Item(label, sub, on, spot != null && spot == hot, located) { spot?.let(tap) }

    when (state.step) {
        GuideStep.Developer -> {
            SettingsPage(stringResource(R.string.menu_software)) {
                item(stringResource(R.string.menu_version), "17")
                item(stringResource(R.string.menu_build), "ABC1.123456.001", Spot.Build)
                item(stringResource(R.string.menu_security), "2026-12-01")
            }
            if (state.taps > 0) {
                val left = GuideState.TAPS - state.taps
                val text = if (left > 0) stringResource(R.string.guide_taps_left, left) else stringResource(R.string.guide_is_developer)
                FluentText(
                    text, GuardTheme.type.caption, GuardTheme.colors.background,
                    Modifier.align(Alignment.BottomCenter).padding(12.dp)
                        .background(GuardTheme.colors.foreground, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        GuideStep.Debugging -> {
            SettingsPage(stringResource(R.string.menu_developer)) {
                item(stringResource(R.string.menu_usb), stringResource(R.string.menu_usb_hint), Spot.Usb, state.usb)
                item(stringResource(R.string.menu_wireless), stringResource(R.string.menu_wireless_hint), Spot.Wireless, state.wireless)
            }
            if (state.asking) {
                val title = if (state.usb) stringResource(R.string.menu_allow_wireless) else stringResource(R.string.menu_allow_usb)
                SystemDialog(title) {
                    val spot = if (state.usb) Spot.AllowWireless else Spot.AllowUsb
                    HotButton(if (state.usb) stringResource(R.string.menu_allow) else "OK", located) { tap(spot) }
                }
            }
        }
        GuideStep.Code, GuideStep.Reply -> {
            SettingsPage(stringResource(R.string.menu_wireless)) {
                item(stringResource(R.string.menu_name), "Galaxy Tab")
                item(stringResource(R.string.menu_pair), stringResource(R.string.menu_pair_hint), Spot.Pair)
                item(stringResource(R.string.menu_address), "192.168.1.20:41235")
            }
            if (state.codeShown) {
                SystemDialog(stringResource(R.string.menu_pair_title)) {
                    FluentText(stringResource(R.string.menu_code), GuardTheme.type.caption, GuardTheme.colors.mutedForeground)
                    FluentText(GuideState.CODE, GuardTheme.type.title.copy(letterSpacing = 6.sp))
                }
            }
            AnimatedVisibility(
                state.step == GuideStep.Reply,
                Modifier.align(Alignment.TopCenter),
                enter = slideInVertically { -it },
            ) { Reply(state, tap, located, touched) }
        }
        GuideStep.Done -> Column(
            Modifier.align(Alignment.Center).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(56.dp).background(GuardTheme.colors.successBackground, CircleShape),
                contentAlignment = Alignment.Center,
            ) { FluentIcon(GuardIcons.Check, color = GuardTheme.colors.success, size = 28.dp) }
            FluentText(stringResource(R.string.guard_ok_title), GuardTheme.type.subtitle)
        }
    }
}

@Composable
private fun SettingsPage(title: String, items: @Composable () -> Unit) = Column(
    Modifier.fillMaxSize().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    FluentText(title, GuardTheme.type.subtitle)
    items()
}

/** The framed part is the one to tap. */
@Composable
private fun Modifier.hot(located: (LayoutCoordinates) -> Unit, shape: RoundedCornerShape, onClick: () -> Unit) = this
    .onGloballyPositioned(located)
    .border(2.dp, GuardTheme.colors.accent, shape)
    .clickable(role = Role.Button, onClick = onClick)

@Composable
private fun Item(label: String, sub: String, on: Boolean?, hot: Boolean, located: (LayoutCoordinates) -> Unit, onClick: () -> Unit) {
    val c = GuardTheme.colors
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .then(if (hot) Modifier.hot(located, shape, onClick) else Modifier)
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

@Composable
private fun BoxScope.SystemDialog(title: String, content: @Composable () -> Unit) {
    val c = GuardTheme.colors
    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.35f)))
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(12.dp)
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FluentText(title, GuardTheme.type.body.copy(fontWeight = FontWeight.SemiBold))
        content()
    }
}

@Composable
private fun HotButton(text: String, located: (LayoutCoordinates) -> Unit, onClick: () -> Unit) =
    FluentButton(text, modifier = Modifier.onGloballyPositioned(located), onClick = onClick)

/** Our own notification, where the code goes. */
@Composable
private fun Reply(state: GuideState, tap: (Spot) -> Unit, located: (LayoutCoordinates) -> Unit, touched: () -> Unit) {
    val c = GuardTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .padding(8.dp)
            .widthIn(max = 400.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(c.background)
            .background(c.card)
            .border(1.dp, c.border, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FluentText(stringResource(R.string.app_name), GuardTheme.type.caption, c.mutedForeground)
        FluentText(stringResource(R.string.pairing_found_title), GuardTheme.type.bodyStrong)
        if (!state.replying) {
            HotButton(stringResource(R.string.guide_type_code), located) { tap(Spot.Reply) }
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(R.string.pairing_code_label)
            BasicTextField(
                state.typed,
                {
                    touched()
                    state.type(it)
                },
                Modifier
                    .weight(1f)
                    .background(c.control, RoundedCornerShape(4.dp))
                    .border(1.dp, c.accent, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .semantics { contentDescription = label },
                textStyle = GuardTheme.type.body.copy(color = c.foreground, letterSpacing = 3.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                cursorBrush = SolidColor(c.foreground),
            )
            HotButton(stringResource(R.string.guide_send), located) { tap(Spot.Send) }
        }
        if (state.wrong) FluentText(stringResource(R.string.guide_wrong_code), GuardTheme.type.caption, c.destructive)
    }
}
