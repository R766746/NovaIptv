package com.nova.iptv.data.network

import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Closes a server-side socket after a response without losing that response.
 *
 * Closing a socket that still holds unread request bytes makes the OS send a reset (RST) rather
 * than a normal close, and the client then loses the response it has not read yet ("Connection
 * reset"). That happens when a server answers before reading the whole request: a 503 from a full
 * worker pool, a 429 to a throttled client. A fixed sleep before closing only made it less likely.
 *
 * Instead: read and discard what the client sent until it closes its side or a short deadline
 * passes, then half-close (a FIN after the response) and close. The drain must come first: after
 * `shutdownOutput()` a read can return end-of-stream at once (seen with JDK 21 on Windows), which
 * would leave the unread bytes in place. The deadline is short because callers may run this on an
 * accept thread.
 */
internal object GracefulSocketClose {
    private const val READ_TIMEOUT_MS = 100
    private const val TOTAL_MS = 300L
    private const val MAX_BYTES = 64 * 1024

    fun closeAfterResponse(socket: Socket) {
        runCatching {
            socket.soTimeout = READ_TIMEOUT_MS
            val input = socket.getInputStream()
            val buf = ByteArray(4096)
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TOTAL_MS)
            var drained = 0
            while (drained < MAX_BYTES && System.nanoTime() < deadline) {
                val n = try {
                    input.read(buf)
                } catch (_: SocketTimeoutException) {
                    break // nothing more is arriving; whatever was sent has been read
                }
                if (n < 0) break
                drained += n
            }
        }
        runCatching { socket.shutdownOutput() }
        runCatching { socket.close() }
    }
}
