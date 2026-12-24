package com.oratakashi.wwm.guard.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.usecase.VerifyInstallation
import java.util.concurrent.TimeUnit

/** The second layer: survives reboots, but runs every 15 minutes at best. */
class InstallCheckWorker(
    context: Context,
    params: WorkerParameters,
    private val guard: GuardRepository,
    private val verify: VerifyInstallation,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        when (inputData.getString(FIRST)) {
            RESUME -> guard.configure(paused = false)
            CHECK -> guard.checkNow()
        }
        // A daemon that is off is a result, not a failure: no retries that eat up the quota.
        verify(mayRetry = BootCheckService.isPending(applicationContext))
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "install-check"
        private const val ONCE = "install-check-once"
        private const val FIRST = "first"

        /** Before the check: let the guard work again. */
        const val RESUME = "resume"

        /** Before the check: look for a new release. */
        const val CHECK = "check"

        /**
         * Every time the app starts: after a force stop nothing is left of it. KEEP, because the
         * start may be this very check, and an update would cancel its job.
         */
        fun schedule(context: Context) {
            val work = PeriodicWorkRequestBuilder<InstallCheckWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, work)
        }

        fun now(context: Context, first: String? = null) {
            val work = OneTimeWorkRequestBuilder<InstallCheckWorker>().setInputData(workDataOf(FIRST to first)).build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, work)
        }
    }
}
