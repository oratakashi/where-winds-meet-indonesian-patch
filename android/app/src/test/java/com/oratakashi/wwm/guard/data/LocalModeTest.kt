package com.oratakashi.wwm.guard.data

import com.oratakashi.wwm.guard.FakeGuard
import com.oratakashi.wwm.guard.FakePreferences
import com.oratakashi.wwm.guard.data.device.GameScreenTime
import com.oratakashi.wwm.guard.data.local.LocalDaemonLauncher
import com.oratakashi.wwm.guard.data.local.LocalGuardRepository
import com.oratakashi.wwm.guard.data.local.LocalSetupRepository
import com.oratakashi.wwm.guard.domain.models.Change
import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Notice
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.GameWatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Android 7 to 10, where the app runs the daemon itself. */
class LocalModeTest {
    private val minute = 60_000L

    @Test
    fun theGameIsOpenUntilItWasLeftForTwoMinutes() {
        val s = GameScreenTime()
        fun at(now: Long, booted: Long = 0, closed: Long = 0) = s.state(now, booted, closed)
        assertEquals(GameState.Closed, at(minute))
        s.opened(isGame = true, at = minute)
        assertEquals(GameState.Running, at(60 * minute))
        assertEquals("a reboot ends it", GameState.Closed, at(60 * minute, booted = 2 * minute))
        s.left(60 * minute)
        assertEquals(GameState.Running, at(61 * minute))
        assertEquals("the user had it closed", GameState.Closed, at(61 * minute, closed = 61 * minute))
        assertEquals(GameState.Closed, at(62 * minute))
        // Reopened after that, then gone without a word.
        s.opened(isGame = true, at = 63 * minute)
        assertEquals(GameState.Running, at(64 * minute, closed = 61 * minute))
        s.opened(isGame = false, at = 65 * minute)
        assertEquals(GameState.Running, at(66 * minute))
        s.opened(isGame = false, at = 66 * minute)
        assertEquals(GameState.Closed, at(67 * minute))
    }

    @Test
    fun theAppClosesTheGameBeforeTheInstallation() = runBlocking {
        val daemon = FakeGuard().apply { running = true }
        val game = object : GameWatcher {
            override fun state() = GameState.Running
            override fun close() { daemon.calls += "kill" }
        }
        LocalGuardRepository(daemon, game).closeGameAndInstall()
        assertEquals(listOf("kill", "game Closed", "close"), daemon.calls)
    }

    @Test
    fun withoutTheStoragePermissionTheSetupComesBack() = runBlocking {
        val session = sessionStore()
        val prefs = FakePreferences()
        val setup = LocalSetupRepository(session, prefs)
        setup.finish()
        assertTrue(setup.paired.first() && prefs.autoConnect.value)
        var storage = true
        val launcher = LocalDaemonLauncher(session, TestKey(), "no such file", "x", { storage }, { "id" })
        assertTrue((launcher.launch() as Outcome.Fail).error is GuardError.StartFailed)
        assertTrue(setup.paired.first())
        storage = false
        assertEquals(Outcome.Fail(GuardError.NotPaired), launcher.launch())
        assertTrue(setup.lost.first())
    }

    @Test
    fun theUserIsToldToReopenAGameThatMayStillBeLoaded() {
        assertEquals(Notice.Reinstalled, Notice.of(Change.Installed, null))
        assertEquals(Notice.ReinstalledOpenGame, Notice.of(Change.Installed, null, gameMayBeLoaded = true))
    }
}
