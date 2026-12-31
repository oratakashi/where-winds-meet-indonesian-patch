package com.oratakashi.wwm.guard

import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.oratakashi.wwm.guard.background.BootCheckService
import com.oratakashi.wwm.guard.background.BootReceiver
import com.oratakashi.wwm.guard.background.DaemonEventReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Android has to know and run for the guard to come back after a reboot. */
class BootTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun bootAndUpdateReachTheReceiver() {
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) {
            val found = context.packageManager.queryBroadcastReceivers(Intent(action).setPackage(context.packageName), 0)
            assertTrue(action, found.any { it.activityInfo.name == BootReceiver::class.java.name })
        }
        assertEquals(
            PackageManager.PERMISSION_GRANTED,
            context.checkSelfPermission("android.permission.RECEIVE_BOOT_COMPLETED"),
        )
    }

    @Test
    fun onlyShellAndTheSystemReachTheEventReceiver() {
        val receiver = ComponentName(context, DaemonEventReceiver::class.java)
        assertEquals("android.permission.DUMP", context.packageManager.getReceiverInfo(receiver, 0).permission)
    }

    /** Nothing is set up, so the check ends at once. A service that cannot start crashes the run. */
    @Test
    fun theBootCheckRunsToItsEnd() {
        BootCheckService.schedule(context)
        val job = context.getSystemService(JobScheduler::class.java).allPendingJobs
            .single { it.service.className == BootCheckService::class.java.name }
        assertTrue(shell("cmd jobscheduler run -f ${context.packageName} ${job.id}").contains("Running"))
        // Shorter than the job's own delay: only the forced run can be over by then.
        val end = SystemClock.elapsedRealtime() + 15_000
        while (BootCheckService.isPending(context) && SystemClock.elapsedRealtime() < end) SystemClock.sleep(100)
        assertFalse(BootCheckService.isPending(context))
    }

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader()
            .use { it.readText() }
}
