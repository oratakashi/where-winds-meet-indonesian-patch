package com.oratakashi.wwm.guard.presentation.settings

import android.app.LocaleManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.RestoreResult
import com.oratakashi.wwm.guard.presentation.common.EverySecondOnScreen
import com.oratakashi.wwm.guard.presentation.common.Page
import com.oratakashi.wwm.guard.presentation.common.message
import com.oratakashi.wwm.guard.presentation.common.openSettings
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.ButtonStyle
import com.oratakashi.wwm.guard.theme.component.FluentButton
import com.oratakashi.wwm.guard.theme.component.FluentContentDialog
import com.oratakashi.wwm.guard.theme.component.FluentGroup
import com.oratakashi.wwm.guard.theme.component.FluentInfoBar
import com.oratakashi.wwm.guard.theme.component.FluentRadio
import com.oratakashi.wwm.guard.theme.component.FluentRow
import com.oratakashi.wwm.guard.theme.component.FluentText
import com.oratakashi.wwm.guard.theme.component.FluentToggleRow
import com.oratakashi.wwm.guard.theme.component.Severity
import java.io.IOException
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Question { AutoConnect, Restore, Forget }

@Composable
fun SettingsScreen(model: SettingsViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    var question by rememberSaveable { mutableStateOf<Question?>(null) }
    EverySecondOnScreen(model::refresh)
    val saveLog = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { to ->
        to?.let { model.exportLog { text -> context.save(it, text) } }
    }
    val status = state.status
    val ready = status != null && !state.busy

    Page(stringResource(R.string.nav_settings), state.error ?: state.restored) {
        state.error?.let { FluentInfoBar(Severity.Error, stringResource(R.string.error_title), message(it)) }
        state.restored?.let { Restored(it) }

        FluentGroup(stringResource(R.string.settings_guard)) {
            if (status == null) {
                FluentText(stringResource(R.string.settings_needs_guard), color = GuardTheme.colors.mutedForeground)
            }
            FluentToggleRow(
                stringResource(R.string.settings_pause), stringResource(R.string.settings_pause_hint),
                status?.paused == true, ready, model::setPaused,
            )
            FluentToggleRow(
                stringResource(R.string.settings_update), stringResource(R.string.settings_update_hint),
                status?.autoUpdate == true, ready, model::setAutoUpdate,
            )
            if (!state.daemonInApp) {
                val auto = if (state.autoConnectSupported) R.string.settings_auto_hint else R.string.settings_auto_old
                FluentToggleRow(
                    stringResource(R.string.settings_auto), stringResource(auto),
                    state.autoConnect, state.autoConnectSupported && !state.busy,
                ) { if (it) question = Question.AutoConnect else model.stopAutoConnect() }
                if (state.permissionLeft) {
                    FluentRow(stringResource(R.string.settings_permission), stringResource(R.string.settings_permission_hint)) {
                        FluentButton(stringResource(R.string.settings_permission_button), ButtonStyle.Standard, !state.busy) {
                            model.revokeDebugging()
                        }
                    }
                }
            }
        }

        FluentGroup(stringResource(R.string.settings_app)) {
            Language(model::setLanguage)
            val on = if (state.notifications) R.string.settings_notifications_on else R.string.settings_notifications_off
            FluentRow(stringResource(R.string.settings_notifications), stringResource(on)) {
                OpenButton { context.openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS) }
            }
            if (state.daemonInApp) {
                val usage = if (state.usageAccess) R.string.settings_notifications_on else R.string.setup_usage_text
                FluentRow(stringResource(R.string.setup_usage_title), stringResource(usage)) {
                    OpenButton { context.openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
                }
            }
            FluentRow(stringResource(R.string.settings_battery), stringResource(R.string.settings_battery_hint)) {
                OpenButton { context.openSettings(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }
            }
        }

        FluentGroup(stringResource(R.string.settings_files)) {
            FluentRow(stringResource(R.string.settings_restore), stringResource(R.string.settings_restore_hint)) {
                FluentButton(stringResource(R.string.settings_restore_button), ButtonStyle.Standard, ready) {
                    question = Question.Restore
                }
            }
            FluentRow(stringResource(R.string.settings_log), stringResource(R.string.settings_log_hint)) {
                FluentButton(stringResource(R.string.settings_log_button), ButtonStyle.Standard, ready) {
                    saveLog.launch("wwm-patch-guard.log.txt")
                }
            }
            if (!state.daemonInApp) {
                FluentRow(stringResource(R.string.settings_forget), stringResource(R.string.settings_forget_hint)) {
                    FluentButton(stringResource(R.string.settings_forget_button), ButtonStyle.Standard, !state.busy) {
                        question = Question.Forget
                    }
                }
            }
        }
    }

    when (question) {
        Question.AutoConnect -> Ask(
            R.string.settings_auto_title, R.string.settings_auto_text, R.string.allow, { question = null }, model::allowAutoConnect,
        )
        Question.Restore -> Ask(
            R.string.settings_restore_title,
            if (state.daemonInApp && !state.usageAccess) R.string.settings_restore_text_close else R.string.settings_restore_text,
            R.string.settings_restore_button,
            { question = null }, model::restore,
        )
        Question.Forget -> Ask(
            R.string.settings_forget_title, R.string.settings_forget_text, R.string.settings_forget_button, { question = null },
        ) {
            model.forget {
                activity?.finishAndRemoveTask()
                exitProcess(0)
            }
        }
        null -> {}
    }
}

@Composable
private fun Ask(title: Int, text: Int, button: Int, close: () -> Unit, yes: () -> Unit) = FluentContentDialog(
    stringResource(title), stringResource(text), stringResource(button), stringResource(R.string.cancel), close,
) {
    close()
    yes()
}

@Composable
private fun OpenButton(onClick: () -> Unit) =
    FluentButton(stringResource(R.string.settings_open), ButtonStyle.Standard, onClick = onClick)

@Composable
private fun Restored(r: RestoreResult) = when {
    r.failed.isNotEmpty() ->
        FluentInfoBar(Severity.Warning, stringResource(R.string.settings_restored_some, r.failed.joinToString("\n")), null)
    r.restored.isEmpty() -> FluentInfoBar(Severity.Warning, stringResource(R.string.settings_restored_none), null)
    r.restartGame -> FluentInfoBar(Severity.Warning, stringResource(R.string.settings_restored_restart), null)
    else -> FluentInfoBar(Severity.Success, stringResource(R.string.settings_restored), null)
}

@Composable
private fun Language(tellGuard: (String) -> Unit) {
    if (Build.VERSION.SDK_INT < 33) {
        FluentRow(stringResource(R.string.settings_language), stringResource(R.string.settings_language_system)) {}
        return
    }
    val context = LocalContext.current
    val current = stringResource(R.string.language_code)
    FluentRow(stringResource(R.string.settings_language), null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((code, name) in listOf("id" to "Indonesia", "en" to "English")) {
                FluentRadio(name, code == current) {
                    tellGuard(code)
                    context.setLanguage(code)
                }
            }
        }
    }
}

/** Android restarts the screen for it. */
@RequiresApi(33)
private fun Context.setLanguage(code: String) {
    getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(code)
}

private suspend fun Context.save(to: Uri, text: String) {
    val saved = withContext(Dispatchers.IO) {
        try {
            contentResolver.openOutputStream(to, "wt")?.use { it.write(text.toByteArray()) } != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
    val message = if (saved) R.string.settings_log_saved else R.string.settings_log_failed
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
