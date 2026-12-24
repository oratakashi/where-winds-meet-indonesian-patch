package com.oratakashi.wwm.guard.background

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.oratakashi.wwm.guard.domain.usecase.VerifyInstallation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Brings the guard back after a reboot. Not a worker: WorkManager runs delayed work inside the app
 * process as soon as it is due, before Android's job holds that process, and Samsung freezes it
 * a moment later.
 */
class BootCheckService : JobService(), KoinComponent {
    private val verify: VerifyInstallation by inject()
    private val scope: CoroutineScope by inject()
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = scope.launch {
            // Wi-Fi needs a moment after a reboot. Android gives a job ten minutes.
            for (left in ATTEMPTS - 1 downTo 0) {
                if (verify(mayRetry = left > 0) != VerifyInstallation.Result.TryAgain) break
                delay(PAUSE_MS)
            }
            jobFinished(params, false)
        }
        return true
    }

    /** @return true: again later */
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        /** WorkManager counts its ids up from 0. */
        private const val ID = Int.MAX_VALUE - 1
        private const val ATTEMPTS = 5
        private const val PAUSE_MS = 30_000L

        /** Waiting or running. */
        fun isPending(context: Context) = context.getSystemService(JobScheduler::class.java).getPendingJob(ID) != null

        fun schedule(context: Context) {
            val job = JobInfo.Builder(ID, ComponentName(context, BootCheckService::class.java))
                .setMinimumLatency(20_000)
                .setOverrideDeadline(60_000)
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }
    }
}
