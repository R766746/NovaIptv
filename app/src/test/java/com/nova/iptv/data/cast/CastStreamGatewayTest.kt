package com.nova.iptv.data.cast

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CastStreamGatewayTest {

    private var gateway: CastStreamGateway? = null

    @After
    fun tearDown() {
        gateway?.stop()
        gateway = null
        Thread.sleep(10)
    }

    @Test
    fun `slow header client stalls and times out without hanging worker`() {
        val gw = CastStreamGateway(
            context = null,
            okHttp = OkHttpClient(),
            headerTimeoutMs = 250,
        )
        gateway = gw
        assertTrue(gw.ensureServer())

        val socket = Socket("127.0.0.1", gw.serverPort)
        socket.soTimeout = 2_000
        socket.use { s ->
            val writer = OutputStreamWriter(s.getOutputStream(), Charsets.US_ASCII)
            // Send partial request without terminating double-CRLF
            writer.write("GET /cast/test HTTP/1.1\r\nHost: 127.0.0.1\r\n")
            writer.flush()

            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.US_ASCII))
            val line: String? = try {
                reader.readLine()
            } catch (e: SocketException) {
                null
            }
            // The server timeout closed the connection cleanly
            assertTrue(line == null)
        }
    }

    @Test
    fun `oversized single header line responds with 431 and closes`() {
        val gw = CastStreamGateway(
            context = null,
            okHttp = OkHttpClient(),
            headerTimeoutMs = 1_000,
        )
        gateway = gw
        assertTrue(gw.ensureServer())

        val socket = Socket("127.0.0.1", gw.serverPort)
        socket.soTimeout = 2_000
        socket.use { s ->
            val writer = OutputStreamWriter(s.getOutputStream(), Charsets.US_ASCII)
            val oversizedLine = "X-Oversized: " + "A".repeat(CastStreamGateway.MAX_HEADER_LINE + 10)
            writer.write("GET /cast/test HTTP/1.1\r\n$oversizedLine\r\n\r\n")
            writer.flush()

            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.US_ASCII))
            val statusLine = reader.readLine()
            assertTrue("Expected 431 status line, got: $statusLine", statusLine != null && statusLine.contains("431"))
        }
    }

    @Test
    fun `header count exceeding limit responds with 431 and closes`() {
        val gw = CastStreamGateway(
            context = null,
            okHttp = OkHttpClient(),
            headerTimeoutMs = 1_000,
        )
        gateway = gw
        assertTrue(gw.ensureServer())

        val socket = Socket("127.0.0.1", gw.serverPort)
        socket.soTimeout = 2_000
        socket.use { s ->
            val writer = OutputStreamWriter(s.getOutputStream(), Charsets.US_ASCII)
            val sb = java.lang.StringBuilder("GET /cast/test HTTP/1.1\r\n")
            repeat(CastStreamGateway.MAX_HEADER_LINES + 5) { i ->
                sb.append("X-Header-").append(i).append(": value\r\n")
            }
            sb.append("\r\n")
            writer.write(sb.toString())
            writer.flush()

            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.US_ASCII))
            val statusLine = reader.readLine()
            assertTrue(statusLine != null && statusLine.contains("431"))
        }
    }

    @Test
    fun `total header bytes exceeding limit responds with 431 and closes`() {
        val gw = CastStreamGateway(
            context = null,
            okHttp = OkHttpClient(),
            headerTimeoutMs = 1_000,
        )
        gateway = gw
        assertTrue(gw.ensureServer())

        val socket = Socket("127.0.0.1", gw.serverPort)
        socket.soTimeout = 2_000
        socket.use { s ->
            val writer = OutputStreamWriter(s.getOutputStream(), Charsets.US_ASCII)
            val sb = java.lang.StringBuilder("GET /cast/test HTTP/1.1\r\n")
            // 10 headers of 4,000 bytes each = ~40 KiB > 32 KiB cap
            repeat(10) { i ->
                sb.append("X-Header-").append(i).append(": ").append("B".repeat(4_000)).append("\r\n")
            }
            sb.append("\r\n")
            writer.write(sb.toString())
            writer.flush()

            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.US_ASCII))
            val statusLine = reader.readLine()
            assertTrue(statusLine != null && statusLine.contains("431"))
        }
    }

    @Test
    fun `concurrency saturation rejects excess client with 503`() {
        val holdLatch = CountDownLatch(1)
        val startedLatch = CountDownLatch(2)

        val okHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                if (url.contains("holding")) {
                    startedLatch.countDown()
                    holdLatch.await(5, TimeUnit.SECONDS)
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("holding-body".toByteArray().toResponseBody("video/mp4".toMediaType()))
                    .build()
            }
            .build()

        val gw = CastStreamGateway(
            context = null,
            okHttp = okHttp,
            executorCorePoolSize = 2,
            executorMaxPoolSize = 2,
            executorQueueCapacity = 1,
            headerTimeoutMs = 2_000,
        )
        gateway = gw
        assertTrue(gw.ensureServer())

        val token = gw.registerEntry(
            upstreamUrl = "http://example.invalid/holding.mp4",
            isPlaylist = false,
        )

        val sockets = mutableListOf<Socket>()
        try {
            // Socket 1: occupies worker 1
            val s1 = Socket("127.0.0.1", gw.serverPort)
            sockets.add(s1)
            val w1 = OutputStreamWriter(s1.getOutputStream(), Charsets.US_ASCII)
            w1.write("GET /cast/$token.mp4 HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
            w1.flush()

            // Socket 2: occupies worker 2
            val s2 = Socket("127.0.0.1", gw.serverPort)
            sockets.add(s2)
            val w2 = OutputStreamWriter(s2.getOutputStream(), Charsets.US_ASCII)
            w2.write("GET /cast/$token.mp4 HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
            w2.flush()

            // Wait until both workers are active in the OkHttp interceptor
            assertTrue(startedLatch.await(3, TimeUnit.SECONDS))

            // Socket 3: fills the queue of capacity 1
            val s3 = Socket("127.0.0.1", gw.serverPort)
            sockets.add(s3)
            val w3 = OutputStreamWriter(s3.getOutputStream(), Charsets.US_ASCII)
            w3.write("GET /cast/$token.mp4 HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
            w3.flush()

            // Wait until socket 3 is enqueued (queue is full). A deadline rather than a fixed
            // number of 10 ms polls: under a loaded CI machine the accept thread can lag.
            val queuedBy = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (gw.queueSize < 1 && System.nanoTime() < queuedBy) {
                Thread.sleep(10)
            }
            assertEquals(1, gw.queueSize)

            // Socket 4: pool is maxed out and queue is full -> 503 rejection
            val s4 = Socket("127.0.0.1", gw.serverPort)
            sockets.add(s4)
            s4.soTimeout = 5_000
            // Send a request like a real client: the 503 must still arrive intact even though
            // the gateway never reads it (it used to be lost to a connection reset under load).
            val w4 = OutputStreamWriter(s4.getOutputStream(), Charsets.US_ASCII)
            w4.write("GET /cast/$token.mp4 HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
            w4.flush()

            val r4 = BufferedReader(InputStreamReader(s4.getInputStream(), Charsets.US_ASCII))
            val line4 = r4.readLine()
            assertTrue("Expected 503 status line, got: $line4", line4 != null && line4.contains("503"))
        } finally {
            holdLatch.countDown()
            sockets.forEach { runCatching { it.close() } }
        }
    }

    @Test
    fun `valid request succeeds and streams body without premature timeout`() {
        val expectedBody = "sample-media-stream-bytes"
        val okHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(expectedBody.toByteArray().toResponseBody("video/mp4".toMediaType()))
                    .build()
            }
            .build()

        val gw = CastStreamGateway(
            context = null,
            okHttp = okHttp,
            headerTimeoutMs = 1_000,
        )
        gateway = gw
        assertTrue(gw.ensureServer())

        val token = gw.registerEntry(
            upstreamUrl = "http://example.invalid/movie.mp4",
            isPlaylist = false,
        )

        val socket = Socket("127.0.0.1", gw.serverPort)
        socket.soTimeout = 2_000
        socket.use { s ->
            val writer = OutputStreamWriter(s.getOutputStream(), Charsets.US_ASCII)
            writer.write("GET /cast/$token.mp4 HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
            writer.flush()

            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.US_ASCII))
            val statusLine = reader.readLine()
            assertTrue("Status line should be 200, was: $statusLine", statusLine != null && statusLine.contains("200"))

            // Read until empty line separating headers from body
            var headerLine: String?
            while (reader.readLine().also { headerLine = it } != null) {
                if (headerLine!!.isEmpty()) break
            }

            val bodyChars = CharArray(expectedBody.length)
            val read = reader.read(bodyChars)
            assertEquals(expectedBody.length, read)
            assertEquals(expectedBody, String(bodyChars))
        }
    }
}
