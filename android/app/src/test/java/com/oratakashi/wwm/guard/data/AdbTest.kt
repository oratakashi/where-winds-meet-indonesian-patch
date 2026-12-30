package com.oratakashi.wwm.guard.data

import com.oratakashi.wwm.guard.data.adb.AdbDaemonLauncher
import com.oratakashi.wwm.guard.data.adb.AdbIdentityStore
import com.oratakashi.wwm.guard.data.adb.AdbTransport
import com.oratakashi.wwm.guard.data.adb.NotPairedException
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateCrtKey
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbTest {
    private class FakeAdb(val answer: () -> String) : AdbTransport {
        val runs = mutableListOf<Triple<Int, String, String>>()
        override fun pair(port: Int, code: String) = Unit
        override fun run(port: Int, command: String, input: String): String {
            runs += Triple(port, command, input)
            return answer()
        }
    }

    @Test
    fun theCertificateCarriesTheKey() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val id = AdbIdentityStore.identityOf(pair.private as RSAPrivateCrtKey)
        assertEquals(pair.public, id.certificate.publicKey)
        id.certificate.verify(pair.public)
        id.certificate.checkValidity()
    }

    @Test
    fun startingRemembersTheDaemon() = runBlocking {
        val session = sessionStore()
        val key = TestKey()
        val adb = FakeAdb { contract["started"].toString() }
        fun launcher(port: Flow<Int?>) = AdbDaemonLauncher(adb, port, session, key, "/data/app/x==/lib/arm64/libwwmguardd.so", { "id" }, findMs = 200)
        val found = flowOf(null, 5555)

        assertEquals(Outcome.Fail(GuardError.NotPaired), launcher(found).launch())
        session.setPaired(true)
        val nothing = flow<Int?> { emit(null); awaitCancellation() }
        assertEquals(Outcome.Fail(GuardError.WirelessDebuggingOff), launcher(nothing).launch())
        // Discovery that cannot start ends the flow without ever naming a port.
        assertEquals(Outcome.Fail(GuardError.WirelessDebuggingOff), launcher(flowOf(null)).launch())
        assertTrue(adb.runs.isEmpty())

        assertEquals(Done, launcher(found).launch())
        val request = """{"app_pub":"${key.publicBase64}","lang":"id"}"""
        assertEquals(listOf(Triple(5555, "'/data/app/x==/lib/arm64/libwwmguardd.so' start", request)), adb.runs)
        assertEquals(40123, session.daemon.first()?.port)
    }

    @Test
    fun failuresAreToldApart() = runBlocking {
        val session = sessionStore()
        suspend fun launch(answer: () -> String) = AdbDaemonLauncher(FakeAdb(answer), flowOf(1), session, TestKey(), "x", { "en" }).launch()
        session.setPaired(true)
        assertEquals(Outcome.Fail(GuardError.StartFailed("no uid")), launch { """{"error":"no uid"}""" })
        assertEquals(Outcome.Fail(GuardError.StartFailed("sh: not found")), launch { "sh: not found" })
        assertEquals(Outcome.Fail(GuardError.StartFailed("incomplete answer")), launch { """{"proto":1,"port":0}""" })
        assertEquals(Outcome.Fail(GuardError.AdbUnreachable), launch { throw IOException() })
        assertEquals(null, session.daemon.first())
        assertTrue(session.paired.first())
        // The user removed the app under "Paired devices": setup has to come back.
        assertEquals(Outcome.Fail(GuardError.NotPaired), launch { throw NotPairedException(IOException()) })
        assertFalse(session.paired.first())
    }
}
