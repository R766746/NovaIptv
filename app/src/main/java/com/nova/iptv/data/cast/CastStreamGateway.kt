package com.nova.iptv.data.cast

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * A tiny HTTP server on the phone that re-serves the provider stream to a Cast receiver.
 *
 * Two things force this to exist. First, the receiver fetches the stream itself, so the playlist's
 * `User-Agent`/`Referer` (and any provider token that only works from the app's client) never reach it
 * — the gateway adds those headers on the way out. Second, the Cast receiver requires CORS headers on
 * HLS, which IPTV providers do not send. Both are fixed by proxying through the phone, which also means
 * local recordings can be cast because they become plain HTTP URLs on the LAN.
 *
 * Scope: HLS playlists (with their segments, keys and init maps) and progressive MP4. Raw MPEG-TS
 * endpoints are handled by casting their HLS twin instead — see [CastStreamUrls.hlsVariant].
 */
@Singleton
class CastStreamGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttp: OkHttpClient,
) {

    private enum class Kind { PLAYLIST, MEDIA, PROGRESSIVE }

    private class Entry(
        val upstreamUrl: String,
        val headers: Map<String, String>,
        val kind: Kind,
    )

    private val entries = ConcurrentHashMap<String, Entry>()
    private val worker = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "cast-gateway").apply { isDaemon = true }
    }
    private val running = AtomicBoolean(false)

    // Ground truth for "is the TV still playing": the receiver fetches every segment here, so activity
    // that stops means playback stopped — regardless of what the Cast SDK reports. Both signals count as
    // activity: an HLS receiver makes a request per segment, while a progressive stream makes exactly one
    // request and then streams bytes for hours, so the byte loop below advances the same stamp.
    // serveGeneration bumps on every share(); activity is tagged with the generation that was current
    // when the byte/request landed, so a draining progressive socket cannot confirm the next load.
    private val requestCount = AtomicLong(0L)
    private val lastActivityAtMs = AtomicLong(0L)
    private val serveGeneration = AtomicLong(0L)
    private val lastActivityGeneration = AtomicLong(0L)

    @Volatile
    private var server: ServerSocket? = null

    @Volatile
    private var port: Int = 0

    /** The address the receiver will use, or null when the phone is not on a network it can reach. */
    fun localAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedByDescending { it.name.startsWith("wlan") }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .map { it.hostAddress.orEmpty() }
            .firstOrNull { it.isNotEmpty() }
    }.getOrNull()

    fun canServe(): Boolean = localAddress() != null

    /**
     * Publishes [upstreamUrl] and returns the LAN URL the receiver should play, or null when the phone
     * has no reachable address (or the server could not start).
     */
    fun share(upstreamUrl: String, headers: Map<String, String>, title: String): String? {
        val address = localAddress() ?: return null
        if (!ensureServer()) return null
        // New root stream: bump generation so leftover progressive bytes on a prior socket cannot
        // confirm the watcher for this load. Segment rewrites under the same share keep the generation.
        serveGeneration.incrementAndGet()
        val kind = if (CastStreamUrls.mimeFor(upstreamUrl) == CastStreamUrls.HLS_MIME) {
            Kind.PLAYLIST
        } else {
            Kind.PROGRESSIVE
        }
        val token = register(upstreamUrl, headers, kind)
        CastGatewayService.start(context, title)
        val ext = CastStreamUrls.extension(upstreamUrl)
        val extSuffix = if (ext.isNotEmpty()) ".$ext" else ""
        val lanUrl = "http://$address:$port/cast/$token$extSuffix"
        Log.d(TAG, "Shared stream at $lanUrl for $upstreamUrl (kind=$kind)")
        return lanUrl
    }

    /** How many requests the receiver has made since the app started; a baseline makes it per-load. */
    fun requestCount(): Long = requestCount.get()

    /** Last time the receiver did anything — a request, or bytes it accepted — or 0 if never. */
    fun lastActivityAtMs(): Long = lastActivityAtMs.get()

    /** Serve generation that last stamped activity (0 if the relay has never been hit). */
    fun lastActivityGeneration(): Long = lastActivityGeneration.get()

    /**
     * Capture liveness signals **before** a load is accepted (and before [share] bumps the
     * generation). The watcher only treats post-share activity as belonging to this load.
     */
    internal fun loadBaseline(): CastLivenessPolicy.LoadBaseline = CastLivenessPolicy.LoadBaseline(
        requestCount = requestCount.get(),
        lastActivityAtMs = lastActivityAtMs.get(),
        serveGeneration = serveGeneration.get(),
    )

    /** Milliseconds since the receiver was last active, or Long.MAX_VALUE when it never has been. */
    fun idleMs(nowMs: Long = System.currentTimeMillis()): Long =
        lastActivityAtMs.get().takeIf { it > 0L }?.let { nowMs - it } ?: Long.MAX_VALUE

    /** Stops serving; the receiver keeps whatever it already buffered. */
    fun stop() {
        entries.clear()
        running.set(false)
        runCatching { server?.close() }
        server = null
        port = 0
        CastGatewayService.stop(context)
    }

    private fun register(upstreamUrl: String, headers: Map<String, String>, kind: Kind): String {
        val token = tokenFor(upstreamUrl, headers, kind)
        entries.putIfAbsent(token, Entry(upstreamUrl, headers.toMap(), kind))
        return token
    }

    private fun tokenFor(url: String, headers: Map<String, String>, kind: Kind): String {
        val material = kind.name + "|" + url + "|" + headers.entries.sortedBy { it.key }
            .joinToString("&") { "${it.key}=${it.value}" }
        val digest = MessageDigest.getInstance("SHA-1").digest(material.toByteArray())
        // Deterministic, so a live playlist refresh reuses its tokens instead of growing the map.
        return digest.joinToString("") { String.format(Locale.US, "%02x", it) }.take(20)
    }

    private fun ensureServer(): Boolean {
        if (running.get()) return true
        return runCatching {
            val socket = ServerSocket(0)
            server = socket
            port = socket.localPort
            running.set(true)
            worker.execute {
                while (running.get()) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    worker.execute { runCatching { handle(client) }.onFailure { Log.w(TAG, "cast request failed", it) } }
                }
            }
            true
        }.getOrElse {
            Log.w(TAG, "cast gateway could not start", it)
            false
        }
    }

    private fun handle(client: Socket) {
        client.use { socket ->
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())
            val requestLine = readLine(input) ?: return
            Log.d(TAG, "Incoming cast request: $requestLine")
            val headers = LinkedHashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
            val parts = requestLine.split(' ')
            // Pin generation at request open: a progressive body can drain for hours after the next
            // share() bumps serveGeneration, and those leftover chunks must keep the old tag.
            val requestGeneration = serveGeneration.get()
            markActivity(generation = requestGeneration, countRequest = true)
            val method = parts.getOrNull(0)?.uppercase() ?: ""
            if (method == "OPTIONS") {
                respond(output, 204, "text/plain", ByteArray(0), null)
                return
            }
            val path = parts.getOrNull(1).orEmpty()
            val tokenWithExt = path.substringAfterLast('/')
            val token = tokenWithExt.substringBefore('.')
            val entry = entries[token]
            if (entry == null) {
                respond(output, 404, "text/plain", "unknown stream".toByteArray(), null)
                return
            }
            serve(entry, headers, output, requestGeneration)
        }
    }

    private fun serve(
        entry: Entry,
        requestHeaders: Map<String, String>,
        output: OutputStream,
        requestGeneration: Long,
    ) {
        if (entry.kind == Kind.PROGRESSIVE || entry.kind == Kind.MEDIA) {
            proxyMedia(entry, requestHeaders, output, requestGeneration)
            return
        }
        // Manifests are small; segments are a few megabytes. Buffering them keeps this readable and
        // costs one buffer per in-flight request, which is why the executor is cached and daemon.
        val body = fetch(entry, requestHeaders, ranged = false) ?: run {
            respond(output, 502, "text/plain", "upstream failed".toByteArray(), null)
            return
        }
        body.use { response ->
            val bytes = runCatching { response.body?.bytes() }.getOrNull()
            if (bytes == null) {
                respond(output, 502, "text/plain", "upstream empty".toByteArray(), null)
                return
            }
            val text = String(bytes, Charsets.UTF_8)
            val upstreamUrl = response.request.url.toString()
            if (CastStreamUrls.isHlsPlaylist(text)) {
                val rewritten = CastStreamUrls.rewritePlaylist(text, upstreamUrl) { uri ->
                    val kind = if (CastStreamUrls.mimeFor(uri) == CastStreamUrls.HLS_MIME) Kind.PLAYLIST else Kind.MEDIA
                    val address = localAddress() ?: return@rewritePlaylist uri
                    val ext = CastStreamUrls.extension(uri)
                    val extSuffix = if (ext.isNotEmpty()) ".$ext" else ""
                    "http://$address:$port/cast/${register(uri, entry.headers, kind)}$extSuffix"
                }
                respond(output, 200, CastStreamUrls.HLS_MIME, rewritten.toByteArray(), null)
            } else {
                // A provider that serves something else under an .m3u8 name: hand the bytes over as-is.
                respond(output, 200, "application/octet-stream", bytes, null)
            }
        }
    }

    private fun proxyMedia(
        entry: Entry,
        requestHeaders: Map<String, String>,
        output: OutputStream,
        requestGeneration: Long,
    ) {
        val response = fetch(entry, requestHeaders, ranged = true) ?: run {
            respond(output, 502, "text/plain", "upstream failed".toByteArray(), null)
            return
        }
        response.use { live ->
            val body = live.body ?: run {
                respond(output, 502, "text/plain", "upstream empty".toByteArray(), null)
                return
            }
            val extra = LinkedHashMap<String, String>()
            live.header("Content-Range")?.let { extra["Content-Range"] = it }
            live.header("Accept-Ranges")?.let { extra["Accept-Ranges"] = it }
            val contentType = live.header("Content-Type")?.takeIf { it.isNotBlank() } ?: "video/mp4"
            writeHeaders(output, live.code, contentType, body.contentLength().takeIf { it >= 0 }, extra)
            runCatching {
                // Streaming the body by hand (rather than copyTo) is what makes a progressive cast
                // self-evidently alive: every accepted chunk is proof the receiver is still playing,
                // even though it will never send a second request. Chunks keep the generation pinned
                // at request open so a later share() cannot re-tag a draining socket as "this load".
                val input = body.byteStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    markActivity(generation = requestGeneration, countRequest = false)
                }
                output.flush()
            }
        }
    }

    /**
     * @param generation serve generation that owned this request when it opened
     * @param countRequest true for a new HTTP request line (HLS segment / progressive open);
     * false for progressive body chunks so one long stream does not inflate [requestCount]
     */
    private fun markActivity(generation: Long, countRequest: Boolean = true) {
        if (countRequest) requestCount.incrementAndGet()
        // Only the latest share()'s traffic moves the liveness clock. A progressive body pinned to an
        // older generation can drain for a long time after the next share; those bytes must not keep
        // a new load "confirmed" or hide a NEVER_STARTED handoff.
        if (generation != serveGeneration.get()) return
        lastActivityAtMs.set(System.currentTimeMillis())
        lastActivityGeneration.set(generation)
    }

    private fun fetch(entry: Entry, requestHeaders: Map<String, String>, ranged: Boolean): Response? = runCatching {
        val builder = Request.Builder().url(entry.upstreamUrl)
        entry.headers.forEach { (key, value) -> builder.header(key, value) }
        if (ranged) {
            requestHeaders["range"]?.let { builder.header("Range", it) }
        }
        okHttp.newCall(builder.build()).execute()
    }.getOrNull()

    private fun respond(
        output: OutputStream,
        code: Int,
        contentType: String,
        body: ByteArray,
        extra: Map<String, String>?,
    ) {
        writeHeaders(output, code, contentType, body.size.toLong(), extra.orEmpty())
        runCatching {
            output.write(body)
            output.flush()
        }
    }

    private fun writeHeaders(
        output: OutputStream,
        code: Int,
        contentType: String,
        length: Long?,
        extra: Map<String, String>,
    ) {
        val reason = when (code) {
            200 -> "OK"
            204 -> "No Content"
            206 -> "Partial Content"
            else -> "Not Found"
        }
        val head = StringBuilder()
            .append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
            .append("Content-Type: ").append(contentType).append("\r\n")
            // The receiver refuses HLS without these, which is half the reason this gateway exists.
            .append("Access-Control-Allow-Origin: *\r\n")
            .append("Access-Control-Allow-Headers: *\r\n")
            .append("Access-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n")
        extra.forEach { (key, value) -> head.append(key).append(": ").append(value).append("\r\n") }
        if (length != null) head.append("Content-Length: ").append(length).append("\r\n")
        head.append("Connection: close\r\n\r\n")
        runCatching {
            output.write(head.toString().toByteArray(Charsets.US_ASCII))
            output.flush()
        }
    }

    private fun readLine(input: InputStream): String? {
        val out = StringBuilder()
        while (true) {
            val next = input.read()
            if (next < 0) return out.takeIf { it.isNotEmpty() }?.toString()
            if (next == '\n'.code) return out.toString().trimEnd('\r')
            out.append(next.toChar())
            if (out.length > MAX_HEADER_LINE) return null
        }
    }

    private companion object {
        const val TAG = "CastStreamGateway"
        const val MAX_HEADER_LINE = 8 * 1024
    }
}
