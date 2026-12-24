package com.oratakashi.wwm.guard

import com.oratakashi.wwm.guard.domain.model.AppRelease
import com.oratakashi.wwm.guard.domain.model.DaemonLink
import com.oratakashi.wwm.guard.domain.model.GuardError
import com.oratakashi.wwm.guard.domain.model.Outcome
import com.oratakashi.wwm.guard.domain.model.RestoreResult
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.usecase.ConnectGuard
import com.oratakashi.wwm.guard.domain.usecase.EnsureDaemonRunning
import com.oratakashi.wwm.guard.domain.usecase.ReportStatus
import com.oratakashi.wwm.guard.domain.usecase.SyncDaemon
import com.oratakashi.wwm.guard.presentation.home.HomeViewModel
import com.oratakashi.wwm.guard.presentation.settings.SettingsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReleasePresentationTest {
    @Test
    fun updateAppearsOnlyForANewerConnectedRelease() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeGuard().apply { running = true }
            val links = MutableStateFlow<DaemonLink>(DaemonLink.Checking)
            val guard = object : GuardRepository by fake { override val link = links }
            val prefs = FakePreferences()
            val device = FakeDevice()
            val app = FakeApp(versionCode = 4)
            val connect = ConnectGuard(guard, EnsureDaemonRunning(guard, fake), device, device, prefs)
            val model = HomeViewModel(guard, connect, prefs, device, ReportStatus(guard, prefs, FakeNotifier()), SyncDaemon(guard, app), app)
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
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun aNewRestoreClearsTheOldResultEvenWhenItFails() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeGuard()
            val pending = CompletableDeferred<Outcome<RestoreResult>>()
            val first = RestoreResult(listOf("a"), emptyList(), true)
            var calls = 0
            val guard = object : GuardRepository by fake {
                override suspend fun restore(): Outcome<RestoreResult> =
                    if (calls++ == 0) Outcome.Ok(first) else pending.await()
            }
            val device = FakeDevice()
            val model = SettingsViewModel(guard, FakePairing(), FakePreferences(), device, device)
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
        } finally {
            Dispatchers.resetMain()
        }
    }
}
