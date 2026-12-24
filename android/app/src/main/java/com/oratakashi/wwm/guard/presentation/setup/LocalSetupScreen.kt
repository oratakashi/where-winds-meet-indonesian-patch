package com.oratakashi.wwm.guard.presentation.setup

import android.Manifest
import android.annotation.SuppressLint
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.presentation.common.EverySecondOnScreen
import com.oratakashi.wwm.guard.presentation.common.Page
import com.oratakashi.wwm.guard.presentation.common.openSettings
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentInfoBar
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.Severity

/** The setup up to Android 10: no ADB, only permissions. */
@SuppressLint("BatteryLife") // Not on Google Play, and useless when Android stops it.
@Composable
fun LocalSetupScreen(model: LocalSetupViewModel) {
    val all by model.state.collectAsStateWithLifecycle()
    val state = all.device
    val context = LocalContext.current
    EverySecondOnScreen(model::refresh)
    val askStorage = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        // Android stops asking after a while.
        if (granted.values.any { !it }) context.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }
    Page(stringResource(R.string.setup_title)) {
        if (all.lost) FluentInfoBar(Severity.Warning, stringResource(R.string.setup_local_lost), null)
        FluentText(stringResource(R.string.setup_local_intro), color = GuardTheme.colors.mutedForeground)
        FluentInfoBar(Severity.Warning, stringResource(R.string.setup_risk_title), stringResource(R.string.setup_local_risk))
        Step(1, R.string.setup_storage_title, R.string.setup_storage_text, state.storage, R.string.allow) {
            askStorage.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
        }
        Step(2, R.string.setup_usage_title, R.string.setup_usage_text, state.usageAccess, R.string.open_settings) {
            context.openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        }
        Step(3, R.string.setup_battery_title, R.string.setup_battery_text, state.unrestricted, R.string.allow) {
            context.openSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        }
        FluentButton(stringResource(R.string.setup_local_start), enabled = state.storage, onClick = model::finish)
    }
}
