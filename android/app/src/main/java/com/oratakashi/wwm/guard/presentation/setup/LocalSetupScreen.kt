package com.oratakashi.wwm.guard.presentation.setup

import android.Manifest
import android.annotation.SuppressLint
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.presentation.common.EverySecondOnScreen
import com.oratakashi.wwm.guard.presentation.common.openSettings

/** The setup up to Android 10: no ADB, only permissions. */
@SuppressLint("BatteryLife") // Not on Google Play, and useless when Android stops it.
@Composable
fun LocalSetupScreen(model: LocalSetupViewModel) {
    EverySecondOnScreen(model::refresh)
    val state = model.state.collectAsStateWithLifecycle(null).value ?: return
    val context = LocalContext.current
    val askStorage = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        // Android stops asking after a while.
        if (granted.values.any { !it }) context.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }
    val finish = PageAction(R.string.setup_local_start, state.device.storage, model::finish)
    Onboarding(SetupPage.LOCAL, state, R.string.setup_local_lost, finish = finish) { page ->
        when (page) {
            SetupPage.Storage -> PageAction(R.string.allow) {
                askStorage.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
            }
            SetupPage.Usage -> PageAction(R.string.open_settings) { context.openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
            SetupPage.Battery -> PageAction(R.string.allow) {
                context.openSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            }
            else -> error("$page is not part of this setup")
        }
    }
}
