package com.oratakashi.wwm.guard

import com.oratakashi.wwm.guard.domain.models.AppRelease
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.HistoryLine
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.models.RestoreResult
import com.oratakashi.wwm.guard.domain.models.then
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import com.oratakashi.wwm.guard.domain.usecase.ConnectGuard
import com.oratakashi.wwm.guard.domain.usecase.EnsureDaemonRunning
import com.oratakashi.wwm.guard.domain.usecase.ReportStatus
import com.oratakashi.wwm.guard.domain.usecase.SyncDaemon
import com.oratakashi.wwm.guard.presentation.history.HistoryState
import com.oratakashi.wwm.guard.presentation.history.HistoryViewModel
import com.oratakashi.wwm.guard.presentation.home.HomeViewModel
import com.oratakashi.wwm.guard.presentation.settings.SettingsViewModel
import com.oratakashi.wwm.guard.theme.component.titleShrink
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReleasePresentationTest {
    // Around `runTest`: it still finishes coroutines on Main after the test body.
    @Before
    fun setMain() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun connector(prefs: PreferencesRepository, device: FakeDevice) =
        FakeGuard().let { ConnectGuard(it, EnsureDaemonRunning(it, it), device, device, prefs) }

    @Test
    fun updateAppearsOnlyForANewerConnectedRelease() = runTest {
        val fake = FakeGuard().apply { running = true }
        val links = MutableStateFlow<DaemonLink>(DaemonLink.Checking)
        val guard = object : GuardRepository by fake { override val link = links }
        val prefs = FakePreferences()
        val device = FakeDevice()
        val app = FakeApp(versionCode = 4)
        val connect = ConnectGuard(guard, EnsureDaemonRunning(guard, fake), device, device, prefs)
        val model = HomeViewModel(guard, connect, prefs, device, ReportStatus(guard, prefs, FakeNotifier(), app), SyncDaemon(guard, app), app)
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        assertNull(model.state.value.update)

        for (offer in listOf(null, AppRelease(3, "old"), AppRelease(4, "same"))) {
            links.value = DaemonLink.Connected(status().copy(appRelease = offer))
            runCurrent()
            assertNull("offer $offer", model.state.value.update)
        }
        val newer = AppRelease(5, "0.4.0-beta")
        links.value = DaemonLink.Connected(status().copy(appRelease = newer))
        runCurrent()
        assertEquals(newer, model.state.value.update)

        links.value = DaemonLink.Disconnected
        runCurrent()
        assertNull(model.state.value.update)
        links.value = DaemonLink.Connected(status().copy(appRelease = newer))
        runCurrent()
        assertEquals(newer, model.state.value.update)
        links.value = DaemonLink.Connected(status())
        runCurrent()
        assertNull(model.state.value.update)
    }

    @Test
    fun aNewRestoreClearsTheOldResultEvenWhenItFails() = runTest {
        val fake = FakeGuard()
        val pending = CompletableDeferred<Outcome<RestoreResult>>()
        val first = RestoreResult(listOf("a"), emptyList(), true)
        var calls = 0
        val guard = object : GuardRepository by fake {
            override suspend fun restore(): Outcome<RestoreResult> =
                if (calls++ == 0) Outcome.Ok(first) else pending.await()
        }
        val device = FakeDevice()
        val model = SettingsViewModel(guard, FakePairing(), FakePreferences(), device, device, FakeApp(), connector(FakePreferences(), device))
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        model.restore()
        runCurrent()
        assertEquals(first, model.state.value.restored)

        model.restore()
        runCurrent()
        assertNull(model.state.value.restored)
        assertTrue(model.state.value.busy)
        pending.complete(Outcome.Fail(GuardError.DaemonUnavailable))
        runCurrent()
        assertNull(model.state.value.restored)
        assertFalse(model.state.value.busy)
        assertEquals(GuardError.DaemonUnavailable, model.state.value.error)
    }

    @Test
    fun turningAutomaticConnectionsOffRemovesThePermission() = runTest {
        val prefs = FakePreferences().apply { autoConnect.value = true }
        val device = FakeDevice()
        // Removing it may end the app: the choice has to be saved before that.
        var savedFirst = false
        device.onDisallow = { savedFirst = !prefs.autoConnect.value }
        val model = SettingsViewModel(FakeGuard(), FakePairing(), prefs, device, device, FakeApp(), connector(prefs, device))
        backgroundScope.launch { model.state.collect {} }
        model.stopAutoConnect()
        runCurrent()
        assertTrue(savedFirst)
        assertFalse(device.granted)
        assertFalse(model.state.value.permissionLeft)
    }

    @Test
    fun aPermissionThatCannotBeRemovedIsShownUntilItIs() = runTest {
        val prefs = FakePreferences().apply { autoConnect.value = true }
        val device = FakeDevice().apply { revocable = false }
        val model = SettingsViewModel(FakeGuard(), FakePairing(), prefs, device, device, FakeApp(), connector(prefs, device))
        backgroundScope.launch { model.state.collect {} }
        model.stopAutoConnect()
        runCurrent()
        assertFalse(prefs.autoConnect.value)
        assertTrue(model.state.value.permissionLeft)
        assertNull("the row says it", model.state.value.error)

        model.revokeDebugging()
        runCurrent()
        assertEquals(GuardError.WirelessDebuggingOff, model.state.value.error)

        device.revocable = true
        model.revokeDebugging()
        runCurrent()
        assertFalse(model.state.value.permissionLeft)
        assertNull(model.state.value.error)
    }

    @Test
    fun forgettingRemovesThePermissionWhileThereIsStillAKey() = runTest {
        val device = FakeDevice()
        var grantedAtForget: Boolean? = null
        val pairing = object : PairingRepository by FakePairing() {
            override suspend fun forget() { grantedAtForget = device.granted }
        }
        val model = SettingsViewModel(FakeGuard(), pairing, FakePreferences(), device, device, FakeApp(), connector(FakePreferences(), device))
        model.forget {}
        runCurrent()
        assertEquals(false, grantedAtForget)
    }

    @Test
    fun aPermissionRemovedFromAComputerClearsTheWarning() = runTest {
        val device = FakeDevice()
        val model = SettingsViewModel(FakeGuard(), FakePairing(), FakePreferences(), device, device, FakeApp(), connector(FakePreferences(), device))
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        assertTrue(model.state.value.permissionLeft)

        device.granted = false
        model.refresh()
        runCurrent()
        assertFalse(model.state.value.permissionLeft)
    }

    @Test
    fun thePermissionStaysWhileTheSwitchIsOurs() = runTest {
        // A connection is being made: without the permission the switch would stay on.
        val prefs = FakePreferences().apply {
            autoConnect.value = true
            debuggingIsOurs.value = true
        }
        val device = FakeDevice()
        val model = SettingsViewModel(FakeGuard(), FakePairing(), prefs, device, device, FakeApp(), connector(prefs, device))
        backgroundScope.launch { model.state.collect {} }
        model.stopAutoConnect()
        runCurrent()
        model.revokeDebugging()
        runCurrent()
        model.forget {}
        runCurrent()
        assertFalse(prefs.autoConnect.value)
        assertTrue(device.granted)
    }

    @Test
    fun theSwitchCannotBeTakenWhileThePermissionIsBeingRemoved() = runTest {
        val saved = FakePreferences().apply { autoConnect.value = true }
        val marking = CompletableDeferred<Unit>()
        val prefs = object : PreferencesRepository by saved {
            override suspend fun setDebuggingIsOurs(ours: Boolean) {
                if (ours) marking.await()
                saved.setDebuggingIsOurs(ours)
            }
        }
        val adb = CompletableDeferred<Unit>()
        val device = FakeDevice().apply {
            state = state.copy(wirelessDebugging = false)
            onDisallow = { adb.await() }
        }
        val guard = FakeGuard()
        val connect = ConnectGuard(guard, EnsureDaemonRunning(guard, guard), device, device, prefs)
        val model = SettingsViewModel(guard, FakePairing(), prefs, device, device, FakeApp(), connect)

        launch { connect() }
        runCurrent() // It has read the choice; the switch is not marked as ours yet.
        model.stopAutoConnect()
        runCurrent()
        marking.complete(Unit)
        runCurrent() // The switch is on and the daemon is starting.
        adb.complete(Unit)
        advanceUntilIdle()
        assertFalse("left on", device.state.wirelessDebugging)
    }

    @Test
    fun theHistoryIsReadAgainOnceItIsCleared() = runTest {
        val fake = FakeGuard().apply { running = true }
        val links = MutableStateFlow<DaemonLink>(DaemonLink.Connected(status()))
        var lines = listOf(HistoryLine(1, "old"), HistoryLine(2, "new"))
        val guard = object : GuardRepository by fake {
            override val link = links
            override suspend fun history() = Outcome.Ok(lines)
            override suspend fun clearHistory() = fake.clearHistory().then { lines = emptyList(); Done }
        }
        val model = HistoryViewModel(guard)
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        val before = HistoryState.Content.Lines(lines.asReversed())
        assertEquals(HistoryState(before, lastCheck = 50), model.state.value)

        // It failed: nothing on the screen may look cleared.
        fake.running = false
        model.clear()
        runCurrent()
        assertEquals(HistoryState(before, 50, error = GuardError.DaemonUnavailable), model.state.value)

        fake.running = true
        model.clear()
        runCurrent()
        assertEquals(HistoryState(HistoryState.Content.Lines(emptyList()), 50), model.state.value)
    }

    @Test
    fun theTitleShrinksWithTheScrollAndStops() {
        assertEquals(listOf(0f, 0.5f, 1f, 1f), listOf(0, 20, 40, Int.MAX_VALUE).map { titleShrink(it, 40) })
        assertEquals(0f, titleShrink(5, 0), 0f)
    }
}
