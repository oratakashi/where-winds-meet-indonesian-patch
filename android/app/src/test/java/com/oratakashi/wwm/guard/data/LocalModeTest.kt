package com.oratakashi.wwm.guard.data

import com.oratakashi.wwm.guard.FakeGuard
import com.oratakashi.wwm.guard.FakePreferences
import com.oratakashi.wwm.guard.data.device.GameScreenTime
import com.oratakashi.wwm.guard.data.local.LocalDaemonLauncher
import com.oratakashi.wwm.guard.data.local.LocalGuardRepository
import com.oratakashi.wwm.guard.data.local.LocalSetupRepository
import com.oratakashi.wwm.guard.data.settings.SessionStore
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
        val s = GameScreenTime(since = 0)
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
    fun aGameThatMayBeOnScreenSinceBeforeWatchingBeganIsNotCalledClosed() {
        val s = GameScreenTime(since = 10 * minute)
        assertEquals(GameState.Unknown, s.state(20 * minute, bootedAt = 0, closedAt = 0))
        assertEquals("booted since", GameState.Closed, s.state(20 * minute, bootedAt = 11 * minute, closedAt = 0))
        s.opened(isGame = false, at = 15 * minute)
        assertEquals("another app came", GameState.Closed, s.state(20 * minute, bootedAt = 0, closedAt = 0))
    }

    /** Without usage access: only closing the game tells anything. */
    private class Unseen(private val daemon: FakeGuard) : GameWatcher {
        var now = GameState.Unknown
        override fun state() = now
        override fun close() {
            daemon.calls += "kill"
            now = GameState.Closed
        }
        override fun closeDone() {
            now = GameState.Unknown
        }
    }

    @Test
    fun theGameCountsAsClosedOnlyWhileTheAppNeedsIt() = runBlocking {
        val daemon = FakeGuard().apply { running = true }
        val guard = LocalGuardRepository(daemon, Unseen(daemon))
        guard.closeGameAndInstall()
        assertEquals(listOf("kill", "game Closed", "close", "game Unknown"), daemon.calls)
        daemon.calls.clear()
        guard.restore()
        assertEquals(listOf("kill", "game Closed", "restore", "game Unknown"), daemon.calls)
    }

    @Test
    fun aGameThatIsStillOnScreenIsNotReportedAsClosed() = runBlocking {
        val daemon = FakeGuard().apply { running = true }
        val visible = object : GameWatcher {
            override fun state() = GameState.Running
            override fun close() = Unit
            override fun closeDone() = Unit
        }
        val guard = LocalGuardRepository(daemon, visible)
        guard.closeGameAndInstall()
        assertEquals(listOf("game Running", "close", "game Running"), daemon.calls)
        daemon.calls.clear()
        guard.restore()
        assertEquals("the daemon says no by itself", listOf("restore"), daemon.calls)
    }

    @Test
    fun aSetupWithoutAdbIsNoPairing() = runBlocking {
        val prefs = memoryStore()
        SessionStore(prefs, inApp = true).setPaired(true)
        val afterTheUpdate = SessionStore(prefs)
        assertTrue(!afterTheUpdate.paired.first() && !afterTheUpdate.lost.first())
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
