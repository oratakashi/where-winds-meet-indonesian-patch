package com.oratakashi.wwm.guard.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.oratakashi.wwm.guard.data.daemon.AppKey
import com.oratakashi.wwm.guard.data.daemon.Handshake
import com.oratakashi.wwm.guard.data.daemon.Transcript
import com.oratakashi.wwm.guard.data.daemon.readFrame
import com.oratakashi.wwm.guard.data.daemon.wireJson
import com.oratakashi.wwm.guard.data.daemon.writeFrame
import com.oratakashi.wwm.guard.data.models.Challenge
import com.oratakashi.wwm.guard.data.models.DaemonAddress
import com.oratakashi.wwm.guard.data.models.Hello
import com.oratakashi.wwm.guard.data.models.Proof
import com.oratakashi.wwm.guard.data.models.Request
import com.oratakashi.wwm.guard.data.settings.SessionStore
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

internal val contract = Json.parseToJsonElement(File("../../app/crates/guardd/testdata/contract.json").readText()).jsonObject

internal class TestKey : AppKey {
    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    override val publicBase64: String = Base64.getEncoder().encodeToString(pair.public.encoded)
    override fun sign(message: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(pair.private)
        update(message)
        sign()
    }
}

/** In memory: the real DataStore cannot replace its file on Windows outside of Android. */
internal fun memoryStore(): DataStore<Preferences> =
    object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
            transform(data.value).toPreferences().also { data.value = it }
    }

internal fun sessionStore(inApp: Boolean = false) = SessionStore(memoryStore(), inApp)

/** Speaks the daemon's side of the protocol, with switches for what an impostor would do. */
internal class FakeDaemon(private val app: AppKey, private val proves: Transcript.Role = Transcript.Role.Daemon, private val claimedPort: Int? = null) : Closeable {
    private val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
    private val key = TestKey()
    private val sockets = CopyOnWriteArrayList<Socket>()
    val requests = CopyOnWriteArrayList<String>()
    val proofs = CopyOnWriteArrayList<Boolean>()
    val address = DaemonAddress(server.localPort, key.publicBase64)

    private val accepting = thread(isDaemon = true) {
        while (true) {
            val s = try { server.accept() } catch (_: IOException) { break }
            sockets += s
            thread(isDaemon = true) { try { serve(s) } catch (_: IOException) {} finally { s.close() } }
        }
    }

    private fun serve(s: Socket) {
        val (input, output) = s.getInputStream() to s.getOutputStream()
        val b64 = Base64.getEncoder()
        val unb64 = Base64.getDecoder()
        val hello = wireJson.decodeFromString<Hello>(input.readFrame().decodeToString())
        val nonce = Handshake.nonce()
        val appPub = unb64.decode(app.publicBase64)
        val t = Transcript(claimedPort ?: address.port, unb64.decode(hello.nonce), nonce, appPub, unb64.decode(address.publicKey))
        val challenge = Challenge(1, b64.encodeToString(nonce), b64.encodeToString(key.sign(t.bytes(proves))))
        output.writeFrame(wireJson.encodeToString(challenge).toByteArray())
        val proof = wireJson.decodeFromString<Proof>(input.readFrame().decodeToString())
        val good = Handshake.verify(appPub, t.bytes(Transcript.Role.App), unb64.decode(proof.sig))
        proofs += good
        if (!good) return
        while (true) {
            val r = wireJson.decodeFromString<Request>(input.readFrame().decodeToString())
            requests += r.cmd
            if (r.cmd == "verify") continue // Still downloading.
            val answer = when (r.cmd) {
                "history" -> """{"id":${r.id},"ok":[{"at":5,"text":"Dipasang"}]}"""
                "restore" -> """{"id":${r.id},"ok":{"restored":["a"],"failed":["b: c"],"restart_game":true}}"""
                "read_log" -> """{"id":${r.id},"ok":"satu\ndua"}"""
                "check_now" -> """{"id":${r.id},"error":{"code":"paused","message":"dijeda"}}"""
                else -> """{"id":${r.id},"ok":${contract["snapshot"]}}"""
            }
            output.writeFrame(answer.toByteArray())
        }
    }

    fun push(json: String) = sockets.last().getOutputStream().writeFrame(json.toByteArray())

    fun dropConnections() = sockets.forEach { it.close() }

    override fun close() {
        server.close()
        // On Linux it may still accept one connection after the close.
        accepting.join()
        dropConnections()
    }
}
