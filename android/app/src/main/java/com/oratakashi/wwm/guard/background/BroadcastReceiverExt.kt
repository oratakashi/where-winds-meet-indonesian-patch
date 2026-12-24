package com.oratakashi.wwm.guard.background

import android.content.BroadcastReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Longer than this and Android may call the app unresponsive. */
private const val PATIENCE_MS = 9_000L

internal fun BroadcastReceiver.inBackground(scope: CoroutineScope, work: suspend () -> Unit) {
    val pending = goAsync()
    scope.launch {
        try {
            withTimeoutOrNull(PATIENCE_MS) { work() }
        } finally {
            pending.finish()
        }
    }
}
