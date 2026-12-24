package com.oratakashi.wwm.guard.data

import com.oratakashi.wwm.guard.data.daemon.DaemonConnection
import com.oratakashi.wwm.guard.data.daemon.DaemonGuardRepository
import com.oratakashi.wwm.guard.data.daemon.Handshake
import com.oratakashi.wwm.guard.data.daemon.Transcript
import com.oratakashi.wwm.guard.data.daemon.readFrame
import com.oratakashi.wwm.guard.data.daemon.wireJson
import com.oratakashi.wwm.guard.data.models.DaemonAddress
import com.oratakashi.wwm.guard.data.models.Request
import com.oratakashi.wwm.guard.data.models.SnapshotDto
import com.oratakashi.wwm.guard.data.models.StartReply
import com.oratakashi.wwm.guard.domain.models.AppRelease
import com.oratakashi.wwm.guard.domain.models.Change
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.FileChange
import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.GuardTask
import com.oratakashi.wwm.guard.domain.models.GuardedFile
import com.oratakashi.wwm.guard.domain.models.HistoryLine
import com.oratakashi.wwm.guard.domain.models.Incident
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.models.RestoreResult
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.Base64
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DaemonClientTest {
    private val key = TestKey()

    @Test
    fun theTranscriptIsTheOneTheDaemonSigns() {
        val h = contract.getValue("handshake").jsonObject
        fun text(k: String) = h.getValue(k).jsonPrimitive.content
        fun bytes(k: String) = Base64.getDecoder().decode(text(k))
        val t = Transcript(h.getValue("port").jsonPrimitive.int, bytes("nonce_app"), bytes("nonce_daemon"), bytes("app_pub"), bytes("daemon_pub"))
        for ((role, who) in listOf(Transcript.Role.App to "app", Transcript.Role.Daemon to "daemon")) {
            val message = t.bytes(role)
            assertEquals(text("transcript_$who"), message.joinToString("") { "%02x".format(it) })
            assertTrue(Handshake.verify(bytes("${who}_pub"), message, bytes("sig_$who")))
        }
    }

    @Test
    fun theDaemonsMessagesAreUnderstood() {
        val started = wireJson.decodeFromJsonElement<StartReply>(contract.getValue("started"))
        assertEquals(40123, DaemonAddress.of(started)?.port)
        val s = wireJson.decodeFromJsonElement<SnapshotDto>(contract.getValue("snapshot")).toStatus()
        assertEquals(GameState.Running, s.game)
        assertEquals(listOf(GuardedFile.State.Patched, GuardedFile.State.Busy), s.files.map { it.state })
        assertEquals("why", s.files[1].detail)
        assertEquals(1798073774L, s.lastCheck)
        assertEquals(AppRelease(4, "0.3.0-beta"), s.appRelease)
        assertEquals(GuardTask("Mengunduh 40%", 40), s.task)
        val files = mapOf(
            "translate_words_map_en" to FileChange(Change.NoMatch, "why"),
            "translate_words_map_en_diff" to FileChange(Change.WaitingForGame, ""),
        )
        assertEquals(listOf(Incident(3, 2, 1798073700, Change.WaitingForGame, files)), s.incidents)
    }

    @Test
    fun stateOfANewerDaemonIsSkipped() {
        val text = contract["snapshot"].toString().replace("no_match", "something_new")
        assertEquals(emptyList<Incident>(), wireJson.decodeFromString<SnapshotDto>(text).toStatus().incidents)
    }

    @Test
    fun requestsAreTheOnesTheDaemonReads() {
        fun json(r: Request) = JsonObject(wireJson.encodeToJsonElement(r).jsonObject - "id")
        val ours = listOf(
            Request(1, "snapshot"), Request(1, "subscribe"), Request(1, "check_now"), Request(1, "verify"),
            Request(1, "ack_events", upTo = 3), Request(1, "set_config", paused = true),
            Request(1, "set_config", autoUpdate = false), Request(1, "set_config", lang = "en"),
            Request(1, "force_install", dir = "/storage/emulated/0/Android/data/x"), Request(1, "restore"),
            Request(1, "close_game_and_install"), Request(1, "set_game", state = "closed"), Request(1, "history"),
            Request(1, "clear_history"), Request(1, "read_log"), Request(1, "reexec"), Request(1, "shutdown"),
        )
        assertEquals(contract.getValue("commands").jsonArray.toList(), ours.map(::json))
    }

    @Test
    fun brokenFramesAreRefused() {
        fun read(vararg b: Int) = ByteArrayInputStream(ByteArray(b.size) { b[it].toByte() }).readFrame()
        assertArrayEquals("one".toByteArray(), read(3, 0, 0, 0, 'o'.code, 'n'.code, 'e'.code))
        assertThrows(IOException::class.java) { read(3, 0) }
        assertThrows(IOException::class.java) { read(3, 0, 0, 0, 1) }
        assertThrows(IOException::class.java) { read(255, 255, 255, 255) }
        assertThrows(IOException::class.java) { read(255, 255, 255, 127) }
    }

    @Test
    fun anImpostorGetsNoProof() {
        // Another key, our own role sent back, and a handshake relayed from another port.
        FakeDaemon(key).use { d ->
            val wrong = d.address.copy(publicKey = TestKey().publicBase64)
            assertThrows(Handshake.NotTheDaemon::class.java) { DaemonConnection.open(wrong, key) }
            assertEquals(emptyList<Boolean>(), d.proofs)
        }
        for (d in listOf(FakeDaemon(key, proves = Transcript.Role.App), FakeDaemon(key, claimedPort = 1))) {
            d.use { assertThrows(Handshake.NotTheDaemon::class.java) { DaemonConnection.open(d.address, key) } }
            assertEquals(emptyList<Boolean>(), d.proofs)
        }
    }

    @Test
    fun commandsReachTheDaemon() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val session = sessionStore()
        val repo = DaemonGuardRepository(session, key, scope)
        val off = Outcome.Fail(GuardError.DaemonUnavailable)
        assertEquals(off, repo.status())
        FakeDaemon(key).use { d ->
            session.setDaemon(d.address)
            assertTrue(repo.status() is Outcome.Ok)
            assertEquals(Outcome.Fail(GuardError.Refused("paused", "dijeda")), repo.checkNow())
            assertEquals(Outcome.Ok(listOf(HistoryLine(5, "Dipasang"))), repo.history())
            assertEquals(Outcome.Ok(RestoreResult(listOf("a"), listOf("b: c"), restartGame = true)), repo.restore())
            assertEquals(Outcome.Ok("satu\ndua"), repo.log())
            assertEquals(Done, repo.acknowledge(3))
            assertEquals(Done, repo.clearHistory())
            assertEquals(listOf("snapshot", "check_now", "history", "restore", "read_log", "ack_events", "clear_history"), d.requests)
        }
        assertEquals(off, repo.status())
        assertEquals(off, repo.checkNow())
        scope.cancel()
    }

    @Test
    fun aCancelledQuestionEndsAtOnce() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val session = sessionStore()
        val repo = DaemonGuardRepository(session, key, scope)
        FakeDaemon(key).use { d ->
            session.setDaemon(d.address)
            val took = measureTimeMillis { assertNull(withTimeoutOrNull(1_000) { repo.verify() }) }
            assertEquals(listOf("verify"), d.requests)
            assertTrue("$took ms", took < 10_000)
        }
        scope.cancel()
    }

    @Test
    fun theLinkFollowsTheDaemon() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val session = sessionStore()
        val links = DaemonGuardRepository(session, key, scope, retryMs = 50).link.produceIn(scope)
        suspend fun until(what: (DaemonLink) -> Boolean) = withTimeout(10_000) {
            while (true) if (what(links.receive())) break
        }
        fun paused(p: Boolean): (DaemonLink) -> Boolean = { it is DaemonLink.Connected && it.status.paused == p }
        until { it == DaemonLink.Disconnected }
        val first = FakeDaemon(key)
        session.setDaemon(first.address)
        until(paused(false))
        first.push("""{"snapshot":${contract["snapshot"].toString().replace("\"paused\":false", "\"paused\":true")}}""")
        until(paused(true))
        // A broken connection is made again, a new daemon is found.
        first.dropConnections()
        until { it == DaemonLink.Disconnected }
        until(paused(false))
        first.close()
        until { it == DaemonLink.Disconnected }
        FakeDaemon(key).use {
            session.setDaemon(it.address)
            until(paused(false))
        }
        scope.cancel()
    }
}
