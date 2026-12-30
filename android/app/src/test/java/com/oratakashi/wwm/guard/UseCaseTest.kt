package com.oratakashi.wwm.guard

import com.oratakashi.wwm.guard.domain.models.Change
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.GuardedFile
import com.oratakashi.wwm.guard.domain.models.LastSeen
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.usecase.ConnectGuard
import com.oratakashi.wwm.guard.domain.usecase.EnsureDaemonRunning
import com.oratakashi.wwm.guard.domain.usecase.PairDevice
import com.oratakashi.wwm.guard.domain.usecase.ReportStatus
import com.oratakashi.wwm.guard.domain.usecase.SyncDaemon
import com.oratakashi.wwm.guard.domain.usecase.VerifyInstallation
import com.oratakashi.wwm.guard.domain.usecase.VerifyInstallation.Result
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UseCaseTest {
    private val guard = FakeGuard()
    private val pairing = FakePairing()
    private val prefs = FakePreferences()
    private val device = FakeDevice()
    private val notifier = FakeNotifier()
    private val app = FakeApp()
    private val ensure = EnsureDaemonRunning(guard, guard)
    private val pair = PairDevice(pairing, ensure)
    private val connect = ConnectGuard(guard, ensure, device, device, prefs)
    private val report = ReportStatus(guard, prefs, notifier, app)
    private val sync = SyncDaemon(guard, app)
    private val verify = VerifyInstallation(guard, pairing, prefs, connect, report, sync, notifier)

    @Test
    fun aRunningDaemonIsLeftAlone() = runTest {
        guard.running = true
        assertEquals(Done, ensure())
        assertEquals(0, guard.launches)
    }

    @Test
    fun twoCallersStartOneDaemon() = runTest {
        assertEquals(listOf(Done, Done), listOf(async { ensure() }, async { ensure() }).awaitAll())
        assertEquals(1, guard.launches)
    }

    @Test
    fun codesAreCleanedAndChecked() = runTest {
        assertEquals(Done, pair(1, " 123 456\n"))
        assertEquals(Done, pair(1, "123-456"))
        for (bad in listOf("", "12345", "1234567", "12345a", "١٢٣٤٥٦")) {
            assertEquals(bad, Outcome.Fail(GuardError.PairingRejected), pair(1, bad))
        }
        assertEquals(listOf("123456", "123456"), pairing.codes)
    }

    @Test
    fun theDaemonStartsOnlyAfterPairing() = runTest {
        pairing.result = Outcome.Fail(GuardError.PairingRejected)
        assertEquals(pairing.result, pair(1, "123456"))
        assertEquals(0, guard.launches)
        pairing.result = Done
        guard.launchResult = Outcome.Fail(GuardError.WirelessDebuggingOff)
        assertEquals(guard.launchResult, pair(1, "123456"))
        assertEquals(1, guard.launches)
    }

    @Test
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun wirelessDebuggingIsOnOnlyWhileConnecting() = runTest {
        device.state = device.state.copy(wirelessDebugging = false)
        prefs.autoConnect.value = true
        assertEquals(Done, connect())
        assertEquals(listOf(true, false), device.switched)
        assertFalse(prefs.debuggingIsOurs.value)
        // Not again while the daemon runs.
        connect()
        assertEquals(2, device.switched.size)

        // Also when it fails, and when it is cancelled half way.
        guard.running = false
        guard.launchResult = Outcome.Fail(GuardError.AdbUnreachable)
        assertEquals(guard.launchResult, connect())
        val job = launch { connect() }
        runCurrent()
        assertTrue(device.state.wirelessDebugging)
        job.cancelAndJoin()
        assertFalse(device.state.wirelessDebugging)
        assertFalse(prefs.debuggingIsOurs.value)
    }

    @Test
    fun theUsersOwnSettingIsLeftAlone() = runTest {
        // Already on.
        prefs.autoConnect.value = true
        connect()
        // Not asked for, no Wi-Fi, or USB debugging off, which would end the daemon again.
        val off = device.state.copy(wirelessDebugging = false)
        for ((auto, state) in listOf(false to off, true to off.copy(wifiNetwork = null), true to off.copy(usbDebugging = false))) {
            guard.running = false
            prefs.autoConnect.value = auto
            device.state = state
            connect()
        }
        assertEquals(emptyList<Boolean>(), device.switched)
    }

    @Test
    fun aSwitchLeftOnByADeadAppIsTurnedOff() = runTest {
        guard.running = true
        prefs.debuggingIsOurs.value = true
        connect()
        assertEquals(listOf(false), device.switched)
        assertFalse(prefs.debuggingIsOurs.value)
    }

    @Test
    fun everyChangeIsToldOnce() = runTest {
        guard.running = true
        report(status(incident(1, 1, Change.WaitingForGame)))
        report(status(incident(1, 1, Change.WaitingForGame)))
        report(status(incident(1, 2, Change.Installed), incident(2, 1, Change.NoMatch)))
        report(status(incident(1, 2, Change.Installed), incident(2, 1, Change.NoMatch)))
        assertEquals(listOf("1 CloseGame", "1 ReinstalledOpenGame", "2 NoMatch"), notifier.said)
        // Only what is over may be forgotten by the daemon.
        assertEquals(listOf("ack 1", "ack 1"), guard.calls)
        // Numbered from the start again after the daemon lost its data.
        report(status(incident(1, 1, Change.Installed, at = 900)))
        assertEquals("1 Reinstalled", notifier.said.last())
        assertEquals(3, prefs.incidents.value.size)
    }

    @Test
    fun twoMessengersBringOneNotification() = runTest {
        guard.running = true
        val s = status(incident(1, 1, Change.Installed))
        listOf(async { report(s) }, async { report(s) }).awaitAll()
        assertEquals(listOf("1 Reinstalled"), notifier.said)
    }

    @Test
    fun aGuardThatIsOffIsToldOncePerTime() = runTest {
        assertEquals(Result.GuardOff, verify())
        assertEquals(Result.GuardOff, verify())
        assertEquals(listOf("off"), notifier.said)
        assertEquals(0, guard.launches)
        guard.running = true
        assertEquals(Result.Checked, verify())
        guard.running = false
        verify()
        assertEquals(listOf("off", "on", "off"), notifier.said)
        assertEquals(LastSeen(50, installed = true), prefs.lastSeen.value)
    }

    @Test
    fun nothingIsCheckedBeforeTheSetup() = runTest {
        pairing.paired.value = false
        assertEquals(Result.NotSetUp, verify())
        assertEquals(emptyList<String>(), notifier.said)
    }

    @Test
    fun theGuardComesBackByItselfOnlyIfAllowed() = runTest {
        prefs.autoConnect.value = true
        guard.launchResult = Outcome.Fail(GuardError.WirelessDebuggingOff)
        assertEquals(Result.TryAgain, verify(mayRetry = true))
        assertEquals(emptyList<String>(), notifier.said)
        assertEquals(Result.GuardOff, verify())
        assertEquals(listOf("off"), notifier.said)
        guard.launchResult = Done
        assertEquals(Result.Checked, verify())
    }

    @Test
    fun aNetworkNobodyAllowsIsAskedAboutOnce() = runTest {
        device.state = device.state.copy(wirelessDebugging = false)
        prefs.autoConnect.value = true
        guard.launchResult = Outcome.Fail(GuardError.WirelessDebuggingOff)
        // Told at once: more attempts would only bring up the question again.
        assertEquals(Result.GuardOff, verify(mayRetry = true))
        assertEquals(Result.GuardOff, verify(mayRetry = true))
        assertEquals(listOf(true, false), device.switched)
        assertEquals(listOf("off network"), notifier.said)
        // Another network is another question.
        device.state = device.state.copy(wifiNetwork = 2)
        verify()
        assertEquals(listOf(true, false, true, false), device.switched)
        // The user connects and allows it.
        guard.launchResult = Done
        assertEquals(Done, connect())
        assertNull(prefs.refusedNetwork.value)
    }

    @Test
    fun discoveryThatCannotStartIsRetriedAndNotARefusal() = runTest {
        device.state = device.state.copy(wirelessDebugging = false)
        prefs.autoConnect.value = true
        guard.launchResult = Outcome.Fail(GuardError.DiscoveryFailed)
        assertEquals(Outcome.Fail(GuardError.DiscoveryFailed), connect(byUser = false))
        assertTrue(guard.launches > 1)
        assertNull(prefs.refusedNetwork.value)
    }

    @Test
    fun wifiThatDropsIsNotARefusal() = runTest {
        device.state = device.state.copy(wirelessDebugging = false)
        prefs.autoConnect.value = true
        guard.launchResult = Outcome.Fail(GuardError.WirelessDebuggingOff)
        launch {
            delay(30_000)
            device.state = device.state.copy(wifiNetwork = null)
        }
        assertEquals(Result.TryAgain, verify(mayRetry = true))
        assertNull(prefs.refusedNetwork.value)
    }

    @Test
    fun aSlowCheckIsNotAGuardThatIsOff() = runTest {
        guard.running = true
        guard.slow = true
        prefs.autoConnect.value = true
        assertEquals(Result.Checked, verify())
        assertEquals(emptyList<String>(), notifier.said)
        assertEquals(emptyList<Boolean>(), device.switched)
    }

    @Test
    fun whatTheDaemonDroppedIsWithdrawn() = runTest {
        guard.running = true
        report(status(incident(1, 1, Change.Installed), incident(2, 1, Change.Paused)))
        // Older than the incident.
        report(status())
        assertEquals(2, prefs.incidents.value.size)
        report(status(incident(2, 1, Change.NoMatch, at = 900)).copy(lastCheck = 900))
        assertEquals(listOf("1 Reinstalled", "2 Paused", "2 withdrawn", "2 NoMatch"), notifier.said)
        assertEquals(listOf(100L, 900L), prefs.incidents.value.map { it.incident.at })
    }

    @Test
    fun aLateAnswerStillConnects() = runTest {
        device.state = device.state.copy(wirelessDebugging = false)
        prefs.autoConnect.value = true
        guard.launchResult = Outcome.Fail(GuardError.WirelessDebuggingOff)
        launch {
            delay(30_000)
            guard.launchResult = Done
        }
        assertEquals(Result.Checked, verify())
        assertEquals(listOf(true, false), device.switched)
    }

    @Test
    fun theCheckTidiesUpWhileTheGuardRuns() = runTest {
        guard.running = true
        prefs.debuggingIsOurs.value = true
        assertEquals(Result.Checked, verify())
        assertEquals(listOf(false), device.switched)
    }

    @Test
    fun anOldDaemonIsReplacedOnce() = runTest {
        guard.running = true
        sync(status())
        assertEquals(emptyList<String>(), guard.calls)
        app.language = "en"
        sync(status().copy(version = "0"))
        sync(status().copy(version = "0", language = "en"))
        assertEquals(listOf("configure null null en", "switch"), guard.calls)
    }

    @Test
    fun lastSeenIsNotPrettierThanTheFiles() = runTest {
        report(status(file = GuardedFile.State.Original))
        assertEquals(LastSeen(50, installed = false), prefs.lastSeen.value)
    }
}
