package com.oratakashi.wwm.guard.presentation.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.theme.component.FluentContentDialog
import com.oratakashi.wwm.guard.theme.component.FluentTitleSpace
import com.oratakashi.wwm.guard.theme.component.FluentTitledPage
import com.oratakashi.wwm.guard.theme.component.PageWidth
import kotlinx.coroutines.delay

/** Title and content, no wider than one can read. A new [answer] is shown at the top, so go there. */
@Composable
fun Page(title: String, answer: Any? = null, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(answer) { if (answer != null) scroll.animateScrollTo(0) }
    FluentTitledPage(title, scroll, { scroll.value }) {
        Column(
            Modifier.fillMaxHeight().verticalScroll(scroll).widthIn(max = PageWidth).fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FluentTitleSpace(title)
            content()
        }
    }
}

/** For what Android does not announce. Settings may be open right next to the app. */
@Composable
fun EverySecondOnScreen(action: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                action()
                delay(1_000)
            }
        }
    }
}

/** The user turned animations off for the whole system. */
@Composable
fun animationsOff(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var off by remember { mutableStateOf(read()) }
    // Settings can be open next to the app.
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                off = read()
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return off
}

@Composable
fun message(error: GuardError): String = when (error) {
    GuardError.NotPaired -> stringResource(R.string.error_not_paired)
    GuardError.PairingRejected -> stringResource(R.string.pairing_rejected_text)
    GuardError.WirelessDebuggingOff -> stringResource(R.string.error_wireless_off)
    GuardError.NetworkNotTrusted -> stringResource(R.string.error_network)
    GuardError.DiscoveryFailed, GuardError.AdbUnreachable -> stringResource(R.string.error_adb)
    is GuardError.StartFailed -> stringResource(R.string.error_start, error.detail)
    GuardError.DaemonUnavailable -> stringResource(R.string.error_daemon)
    is GuardError.Refused -> error.message
}

@Composable
fun CloseGameDialog(onCancel: () -> Unit, onConfirm: () -> Unit) = FluentContentDialog(
    stringResource(R.string.close_confirm_title),
    stringResource(R.string.close_confirm_text),
    stringResource(R.string.close_and_install),
    stringResource(R.string.later),
    onCancel,
    onConfirm,
)

fun Context.openSettings(action: String, extras: Bundle? = null) {
    val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        // Before Android 8.
        intent.putExtra("app_package", packageName).putExtra("app_uid", applicationInfo.uid)
    }
    if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS || action == Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) {
        intent.data = Uri.fromParts("package", packageName, null)
    }
    extras?.let { intent.putExtras(it) }
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Scrolls to [entry] on the brands that know it; the others just open the page. */
fun Context.openDeveloperOptions(entry: String) {
    val args = Bundle().apply { putString(":settings:fragment_args_key", entry) }
    val extras = Bundle(args).apply { putBundle(":settings:show_fragment_args", args) }
    openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, extras)
}
