package com.oratakashi.wwm.guard.data.daemon

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.serialization.json.Json

/** The JSON of `app/crates/guardd/src/proto.rs`. A newer daemon may send fields we do not know. */
internal val wireJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

internal const val PROTO = 1

private const val MAX_FRAME = 256 * 1024

/** Frames of `u32` little-endian length + UTF-8 JSON. */
internal fun OutputStream.writeFrame(body: ByteArray) {
    write(ByteBuffer.allocate(4 + body.size).order(ByteOrder.LITTLE_ENDIAN).putInt(body.size).put(body).array())
    flush()
}

internal fun InputStream.readFrame(): ByteArray {
    val length = ByteBuffer.wrap(readExactly(4)).order(ByteOrder.LITTLE_ENDIAN).getInt()
    if (length !in 0..MAX_FRAME) throw IOException("frame too large")
    return readExactly(length)
}

private fun InputStream.readExactly(n: Int): ByteArray {
    val bytes = ByteArray(n)
    var got = 0
    while (got < n) {
        val r = read(bytes, got, n - got)
        if (r < 0) throw EOFException()
        got += r
    }
    return bytes
}
