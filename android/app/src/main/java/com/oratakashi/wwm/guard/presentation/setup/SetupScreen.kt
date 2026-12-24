package com.oratakashi.wwm.guard.presentation.setup

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.presentation.common.EverySecondOnScreen
import com.oratakashi.wwm.guard.presentation.common.Page
import com.oratakashi.wwm.guard.presentation.common.openDeveloperOptions
import com.oratakashi.wwm.guard.presentation.common.openSettings
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentCard
import com.oratakashi.wwm.guard.theme.component.FluentInfoBar
import com.oratakashi.wwm.guard.theme.component.FluentStatusIcon
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.Severity

@Composable
fun SetupScreen(model: SetupViewModel, startPairing: () -> Unit) {
    val all by model.state.collectAsStateWithLifecycle()
    val state = all.device
    val context = LocalContext.current
    EverySecondOnScreen(model::refresh)
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Android does not ask a second time.
        if (!granted) context.openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    }

    Page(stringResource(R.string.setup_title)) {
        if (all.lost) FluentInfoBar(Severity.Warning, stringResource(R.string.setup_lost), null)
        FluentText(stringResource(R.string.setup_intro), color = GuardTheme.colors.mutedForeground)
        FluentInfoBar(Severity.Warning, stringResource(R.string.setup_risk_title), stringResource(R.string.setup_risk_text))

        PairingGuide(all.step)
        brandHint()?.let { hint ->
            FluentInfoBar(Severity.Info, stringResource(R.string.hint_title, Build.MANUFACTURER.replaceFirstChar(Char::uppercase)), stringResource(hint))
        }

        Step(1, R.string.setup_developer_title, R.string.setup_developer_text, state.developerOptions, R.string.open_settings) {
            context.openSettings(Settings.ACTION_DEVICE_INFO_SETTINGS)
        }
        Step(2, R.string.setup_usb_title, R.string.setup_usb_text, state.usbDebugging, R.string.open_settings) {
            context.openDeveloperOptions("enable_adb")
        }
        Step(3, R.string.setup_wifi_title, R.string.setup_wifi_text, state.wifi, R.string.open_settings) {
            context.openSettings(Settings.ACTION_WIFI_SETTINGS)
        }
        Step(4, R.string.setup_wireless_title, R.string.setup_wireless_text, state.wirelessDebugging, R.string.open_settings) {
            context.openDeveloperOptions("toggle_adb_wireless")
        }
        Step(5, R.string.setup_notifications_title, R.string.setup_notifications_text, state.notifications, R.string.allow) {
            if (Build.VERSION.SDK_INT >= 33) {
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                context.openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            }
        }
        StepCard(6, R.string.setup_pair_title, R.string.setup_pair_text) {
            FluentButton(stringResource(R.string.setup_pair_button), enabled = state.readyToPair) {
                startPairing()
                context.openDeveloperOptions("toggle_adb_wireless")
            }
        }
    }
}

@Composable
private fun Step(number: Int, title: Int, text: Int, done: Boolean, button: Int, onClick: () -> Unit) =
    if (done) {
        StepCard(null, title, R.string.setup_done)
    } else {
        StepCard(number, title, text) { FluentButton(stringResource(button), ButtonStyle.Standard, onClick = onClick) }
    }

/** @param number `null` when the step is done */
@Composable
private fun StepCard(number: Int?, title: Int, text: Int, button: (@Composable () -> Unit)? = null) = FluentCard {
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

/** What is known to be in the way on some brands. */
private fun brandHint(): Int? = when (Build.MANUFACTURER.lowercase()) {
    "samsung" -> R.string.hint_samsung
    "xiaomi", "redmi", "poco" -> R.string.hint_xiaomi
    "oppo", "realme", "oneplus" -> R.string.hint_oppo
    else -> null
}
