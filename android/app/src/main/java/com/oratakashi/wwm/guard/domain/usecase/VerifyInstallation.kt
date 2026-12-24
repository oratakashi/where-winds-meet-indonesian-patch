package com.oratakashi.wwm.guard.domain.usecase

import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.GuardStatus
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.models.then
import com.oratakashi.wwm.guard.domain.repository.GuardNotifier
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.first

/** The scheduled check: the daemon looks at the files, the app makes sure there is a daemon. */
class VerifyInstallation(
    private val guard: GuardRepository,
    private val pairing: PairingRepository,
    private val prefs: PreferencesRepository,
    private val connect: ConnectGuard,
    private val report: ReportStatus,
    private val sync: SyncDaemon,
    private val notifier: GuardNotifier,
) {
    enum class Result {
        Checked,

        /** Nothing to check before the setup. */
        NotSetUp,
        GuardOff,

        /** The guard may still come back by itself, so the user was not bothered. */
        TryAgain,
    }

    /** @param mayRetry there will be another attempt soon */
    suspend operator fun invoke(mayRetry: Boolean = false): Result {
        if (!pairing.paired.first()) return Result.NotSetUp
        connect.tidy()
        var status = check()
        if (status == Outcome.Fail(GuardError.DaemonUnavailable) && prefs.autoConnect.first()) {
            status = connect(byUser = false).then { check() }
        }
        return when (status) {
            is Outcome.Ok -> {
                report(status.value)
                sync(status.value)
                Result.Checked
            }
            is Outcome.Fail -> when {
                mayRetry && !asksForNetwork(status) && prefs.autoConnect.first() -> Result.TryAgain
                else -> {
                    if (!prefs.offReported.first()) {
                        notifier.guardOff(asksForNetwork(status))
                        prefs.setOffReported(true)
                    }
                    Result.GuardOff
                }
            }
        }
    }

    /** The answer can take longer than we wait, while a release is downloaded. That is not off. */
    private suspend fun check(): Outcome<GuardStatus> {
        val checked = guard.verify()
        return if (checked == Outcome.Fail(GuardError.DaemonUnavailable)) guard.status() else checked
    }

    private fun asksForNetwork(fail: Outcome.Fail) = fail.error == GuardError.NetworkNotTrusted
}
