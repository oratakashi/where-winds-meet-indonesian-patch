package com.oratakashi.wwm.guard.data.daemon

import com.oratakashi.wwm.guard.data.models.Challenge
import com.oratakashi.wwm.guard.data.models.DaemonAddress
import com.oratakashi.wwm.guard.data.models.Hello
import com.oratakashi.wwm.guard.data.models.Message
import com.oratakashi.wwm.guard.data.models.Request
import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64
import kotlinx.serialization.SerializationException

/** One authenticated connection. Blocking; closing it from another thread ends a read. */
internal class DaemonConnection private constructor(private val socket: Socket) : Closeable {
    fun send(request: Request) = socket.getOutputStream().writeFrame(wireJson.encodeToString(request).toByteArray())

    /** @param timeoutMs 0 waits forever */
    fun receive(timeoutMs: Int): Message {
        socket.soTimeout = timeoutMs
        return decode(socket.getInputStream().readFrame())
    }

    override fun close() = socket.close()

    companion object {
        private const val PATIENCE_MS = 3_000

        /** @throws IOException when nobody answers, or somebody who is not the daemon */
        fun open(address: DaemonAddress, key: AppKey): DaemonConnection {
            val socket = Socket()
            try {
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress("127.0.0.1", address.port), PATIENCE_MS)
                socket.soTimeout = PATIENCE_MS
                val nonce = Handshake.nonce()
                val out = socket.getOutputStream()
                val hello = Hello(PROTO, Base64.getEncoder().encodeToString(nonce))
                out.writeFrame(wireJson.encodeToString(hello).toByteArray())
                val challenge = decode<Challenge>(socket.getInputStream().readFrame())
                val proof = Handshake.answer(address, key, nonce, challenge)
                out.writeFrame(wireJson.encodeToString(proof).toByteArray())
                return DaemonConnection(socket)
            } catch (e: IOException) {
                socket.close()
                throw e
            }
        }

        private inline fun <reified T> decode(frame: ByteArray): T = try {
            wireJson.decodeFromString<T>(frame.decodeToString())
        } catch (e: SerializationException) {
            throw IOException("malformed message", e)
        }
    }
}
