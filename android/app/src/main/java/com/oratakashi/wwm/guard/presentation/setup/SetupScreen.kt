package com.oratakashi.wwm.guard.presentation.setup

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.presentation.common.EverySecondOnScreen
import com.oratakashi.wwm.guard.presentation.common.openDeveloperOptions
import com.oratakashi.wwm.guard.presentation.common.openSettings
import com.oratakashi.wwm.guard.theme.component.FluentInfoBar
import com.oratakashi.wwm.guard.theme.component.Severity

@Composable
fun SetupScreen(model: SetupViewModel, startPairing: () -> Unit) {
    EverySecondOnScreen(model::refresh)
    val state = model.state.collectAsStateWithLifecycle(null).value ?: return
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Android does not ask a second time.
        if (!granted) context.openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    }

    Onboarding(SetupPage.ADB, state, R.string.setup_lost, hint = { BrandHint(it) }) { page ->
        when (page) {
            SetupPage.Notifications -> PageAction(R.string.allow) {
                if (Build.VERSION.SDK_INT >= 33) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                }
            }
            SetupPage.Wifi -> PageAction(R.string.open_settings) { context.openSettings(Settings.ACTION_WIFI_SETTINGS) }
            SetupPage.Developer -> PageAction(R.string.open_settings) { context.openSettings(Settings.ACTION_DEVICE_INFO_SETTINGS) }
            SetupPage.Usb -> PageAction(R.string.open_settings) { context.openDeveloperOptions("enable_adb") }
            SetupPage.Wireless -> PageAction(R.string.open_settings) { context.openDeveloperOptions("toggle_adb_wireless") }
            SetupPage.Pair -> PageAction(R.string.setup_pair_button, state.device.readyToPair) {
                startPairing()
                context.openDeveloperOptions("toggle_adb_wireless")
            }
            else -> error("$page is not part of this setup")
        }
    }
}

/** What is known to be in the way on some brands, where it gets in the way. */
@Composable
private fun BrandHint(page: SetupPage) {
    val hint = when (Build.MANUFACTURER.lowercase()) {
        "samsung" -> R.string.hint_samsung.takeIf { page == SetupPage.Usb }
        "xiaomi", "redmi", "poco" -> R.string.hint_xiaomi.takeIf { page == SetupPage.Usb }
        "oppo", "realme", "oneplus" -> R.string.hint_oppo.takeIf { page == SetupPage.Pair }
        else -> null
    } ?: return
    FluentInfoBar(Severity.Info, stringResource(R.string.hint_title, Build.MANUFACTURER.replaceFirstChar(Char::uppercase)), stringResource(hint))
}
