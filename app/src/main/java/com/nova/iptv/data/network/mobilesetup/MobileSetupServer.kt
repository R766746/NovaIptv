package com.nova.iptv.data.network.mobilesetup

import com.nova.iptv.data.network.GracefulSocketClose
import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class MobileSetupServer internal constructor(
    private val context: Context?,
    private val bindHost: String? = null,
    private val onPayloadReceived: (MobileSetupPayload) -> Unit,
) {
    constructor(
        context: Context,
        onPayloadReceived: (MobileSetupPayload) -> Unit,
    ) : this(context, null, onPayloadReceived)

    var onStopped: (() -> Unit)? = null
    var onLockedOut: (() -> Unit)? = null

    internal class ClientRateState {
        val failures = AtomicInteger(0)
        @Volatile var blockedUntilMs: Long = 0L
    }

    private val secureRandom = SecureRandom()
    private val globalFailedAttempts = AtomicInteger(0)
    internal val clientLimits = ConcurrentHashMap<String, ClientRateState>()
    private val clientPermits = Semaphore(MobileSetupPairingPolicy.MAX_CONCURRENT_CLIENTS)
    internal val sessionConsumed = AtomicBoolean(false)

    internal var serverKeyPair: MobileSetupCrypto.KeyPair? = null
    var sessionNonce: String? = null
        internal set

    val serverPublicKeyHex: String?
        get() = serverKeyPair?.publicKey?.let(MobileSetupCrypto::toHex)

    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private var autoStopJob: Job? = null
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var serverUrl: String? = null
        private set

    var pairingCode: String? = null
        private set

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false && serverJob?.isActive == true

    fun start(): String? {
        if (isRunning) return serverUrl

        if (!scope.isActive) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        }

        globalFailedAttempts.set(0)
        clientLimits.clear()
        sessionConsumed.set(false)
        pairingCode = MobileSetupPairingPolicy.generateCode(secureRandom)
        serverKeyPair = MobileSetupCrypto.generateKeyPair(secureRandom)
        sessionNonce = MobileSetupCrypto.generateSessionNonce(secureRandom)

        val ip = bindHost ?: context?.let(::getLocalIpAddress) ?: return null
        var boundSocket: ServerSocket? = null
        var selectedPort = 8080

        // Prefer binding to resolved local IP, keeping wildcard fallback for multi-homed devices (e.g. Ethernet + Wi-Fi)
        for (port in 8080..8095) {
            try {
                val socket = ServerSocket()
                socket.reuseAddress = true
                try {
                    socket.bind(InetSocketAddress(ip, port))
                } catch (_: Exception) {
                    socket.bind(InetSocketAddress(port))
                }
                boundSocket = socket
                selectedPort = port
                break
            } catch (e: Exception) {
                Timber.d("Port %d unavailable, trying next", port)
            }
        }

        if (boundSocket == null) {
            try {
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(0))
                boundSocket = socket
                selectedPort = socket.localPort
            } catch (e: Exception) {
                Timber.e(e, "Failed to bind to any port for MobileSetupServer")
                pairingCode = null
                return null
            }
        }

        serverSocket = boundSocket
        val url = "http://$ip:$selectedPort/"
        serverUrl = url
        Timber.i("MobileSetupServer started")

        autoStopJob?.cancel()
        autoStopJob = scope.launch {
            kotlinx.coroutines.delay(10 * 60 * 1000L)
            Timber.i("MobileSetupServer: 10-minute auto-stop timer reached")
            stop()
        }

        serverJob = scope.launch {
            while (isActive && !boundSocket.isClosed) {
                try {
                    val client = boundSocket.accept()
                    if (!clientPermits.tryAcquire()) {
                        runCatching { client.close() }
                        continue
                    }
                    launch {
                        try {
                            handleClient(client)
                        } finally {
                            clientPermits.release()
                        }
                    }
                } catch (e: Exception) {
                    if (boundSocket.isClosed) break
                    Timber.d(e, "Error accepting client")
                }
            }
        }

        return url
    }

    fun stop() {
        val wasRunning = isRunning
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            Timber.d(e, "Error closing server socket")
        }
        serverSocket = null
        autoStopJob?.cancel()
        autoStopJob = null
        serverJob?.cancel()
        serverJob = null
        serverUrl = null
        pairingCode = null
        serverKeyPair = null
        sessionNonce = null
        sessionConsumed.set(false)
        clientLimits.clear()
        globalFailedAttempts.set(0)
        scope.cancel()
        Timber.i("MobileSetupServer stopped")
        if (wasRunning) {
            onStopped?.invoke()
        }
    }

    private fun handleClient(client: Socket) {
        var triggerLockoutStop = false
        try {
            client.soTimeout = 10_000
            val clientIp = client.inetAddress?.hostAddress ?: "unknown"
            val now = System.currentTimeMillis()
            val rateState = clientLimits.computeIfAbsent(clientIp) { ClientRateState() }

            val output = client.getOutputStream()

            if (now < rateState.blockedUntilMs) {
                val retrySeconds = ((rateState.blockedUntilMs - now + 999) / 1000).coerceAtLeast(1)
                sendJsonResponse(
                    output,
                    429,
                    """{"error":"Too many failed attempts. Try again in $retrySeconds seconds."}""",
                    listOf("Retry-After: $retrySeconds"),
                )
                return
            }

            when (val parsed = MobileSetupHttpParser.read(client.getInputStream())) {
                MobileSetupHttpParser.ParseOutcome.EmptyOrMalformed -> {
                    sendJsonResponse(output, 400, """{"error":"Bad Request"}""")
                }
                MobileSetupHttpParser.ParseOutcome.HeadersTooLarge -> {
                    sendJsonResponse(output, 431, """{"error":"Request header fields too large"}""")
                }
                MobileSetupHttpParser.ParseOutcome.BodyTooLarge -> {
                    sendJsonResponse(output, 413, """{"error":"Payload too large"}""")
                }
                is MobileSetupHttpParser.ParseOutcome.Valid -> {
                    val req = parsed.request
                    when {
                        req.method == "OPTIONS" -> {
                            sendResponse(output, 405, "Method Not Allowed", "text/plain; charset=UTF-8", "Method Not Allowed")
                        }
                        req.method == "GET" && (req.path == "/" || req.path == "/index.html") -> {
                            val pubKey = serverPublicKeyHex.orEmpty()
                            val nonce = sessionNonce.orEmpty()
                            val pageHtml = HTML_PAGE
                                .replace("__SERVER_PUB_KEY__", pubKey)
                                .replace("__SESSION_NONCE__", nonce)
                            sendHtmlResponse(output, pageHtml)
                        }
                        req.method == "GET" && req.path == "/api/status" -> {
                            sendJsonResponse(output, 200, """{"status":"ready","app":"Vesper"}""")
                        }
                        req.method == "POST" && req.path == "/api/playlist" -> {
                            if (!MobileSetupPairingPolicy.isSameOrigin(req.originHeader, req.hostHeader)) {
                                Timber.w("MobileSetupServer: cross-origin setup request rejected")
                                sendJsonResponse(output, 403, """{"error":"Forbidden"}""")
                                return
                            }

                            if (sessionConsumed.get()) {
                                sendJsonResponse(output, 410, """{"error":"Pairing session already consumed"}""")
                                return
                            }

                            val encReq = EncryptedSetupRequest.fromJson(req.bodyUtf8)
                            val expectedNonce = sessionNonce
                            val serverKeys = serverKeyPair
                            val expectedPin = pairingCode

                            if (encReq == null || expectedNonce == null || serverKeys == null || expectedPin == null) {
                                sendJsonResponse(output, 400, """{"error":"Invalid request format"}""")
                                return
                            }

                            if (!MobileSetupPairingPolicy.isAuthorized(expectedNonce, encReq.sessionNonce)) {
                                val failCount = rateState.failures.incrementAndGet()
                                val totalFails = globalFailedAttempts.incrementAndGet()
                                if (failCount >= MobileSetupPairingPolicy.MAX_FAILED_ATTEMPTS) {
                                    rateState.blockedUntilMs = System.currentTimeMillis() + MobileSetupPairingPolicy.CLIENT_BLOCK_DURATION_MS
                                    rateState.failures.set(0)
                                }
                                if (totalFails >= MobileSetupPairingPolicy.GLOBAL_MAX_FAILED_ATTEMPTS) {
                                    triggerLockoutStop = true
                                }
                                sendJsonResponse(output, 401, """{"error":"Invalid session or replayed request"}""")
                                return
                            }

                            val pinCandidate = req.setupCodeHeader?.trim().takeUnless { it.isNullOrBlank() }

                            val decryptedPayload = if (pinCandidate != null) {
                                try {
                                    val clientPubBytes = MobileSetupCrypto.fromHex(encReq.clientPublicKey)
                                    val ivBytes = MobileSetupCrypto.fromHex(encReq.iv)
                                    val cipherBytes = MobileSetupCrypto.fromHex(encReq.ciphertext)
                                    val tagBytes = MobileSetupCrypto.fromHex(encReq.tag)

                                    val sharedSecret = MobileSetupCrypto.computeSharedSecret(serverKeys.privateKey, clientPubBytes)
                                    val aesKey = MobileSetupCrypto.deriveAesKey(sharedSecret, pinCandidate, expectedNonce)
                                    val decryptedBytes = MobileSetupCrypto.decrypt(aesKey, ivBytes, cipherBytes, tagBytes)
                                    MobileSetupPayload.fromJson(String(decryptedBytes, Charsets.UTF_8))
                                } catch (_: Exception) {
                                    null
                                }
                            } else {
                                null
                            }

                            if (pinCandidate == null || decryptedPayload == null || !MobileSetupPairingPolicy.isAuthorized(expectedPin, pinCandidate)) {
                                val failCount = rateState.failures.incrementAndGet()
                                val totalFails = globalFailedAttempts.incrementAndGet()
                                if (failCount >= MobileSetupPairingPolicy.MAX_FAILED_ATTEMPTS) {
                                    rateState.blockedUntilMs = System.currentTimeMillis() + MobileSetupPairingPolicy.CLIENT_BLOCK_DURATION_MS
                                    rateState.failures.set(0)
                                }
                                if (totalFails >= MobileSetupPairingPolicy.GLOBAL_MAX_FAILED_ATTEMPTS) {
                                    triggerLockoutStop = true
                                }
                                val errorMsg = if (triggerLockoutStop) {
                                    """{"error":"Too many failed attempts. Restart Mobile Setup on TV."}"""
                                } else {
                                    """{"error":"Invalid pairing PIN or corrupted payload"}"""
                                }
                                sendJsonResponse(output, 401, errorMsg)
                            } else if (!sessionConsumed.compareAndSet(false, true)) {
                                // Another valid send won the race while this one was decrypting:
                                // the pairing is single-use, so only the first one is imported.
                                sendJsonResponse(output, 410, """{"error":"Pairing session already consumed"}""")
                            } else {
                                rateState.failures.set(0)
                                onPayloadReceived(decryptedPayload)
                                sendJsonResponse(output, 200, """{"success":true,"message":"Playlist received by Vesper"}""")
                                scope.launch {
                                    kotlinx.coroutines.delay(100L)
                                    stop()
                                }
                            }
                        }
                        else -> {
                            sendResponse(output, 404, "Not Found", "text/plain; charset=UTF-8", "Not Found")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.d(e, "Error handling client connection")
        } finally {
            // Some answers (e.g. 429 to a throttled client) are sent before the request is read;
            // a plain close would then reset the connection and the phone could lose the answer.
            GracefulSocketClose.closeAfterResponse(client)
            if (triggerLockoutStop) {
                onLockedOut?.invoke()
                stop()
            }
        }
    }

    private fun sendHtmlResponse(output: OutputStream, html: String) {
        sendResponse(output, 200, "OK", "text/html; charset=UTF-8", html)
    }

    private fun sendJsonResponse(
        output: OutputStream,
        code: Int,
        json: String,
        extraHeaders: List<String> = emptyList(),
    ) {
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            410 -> "Gone"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            431 -> "Request Header Fields Too Large"
            else -> "Error"
        }
        sendResponse(output, code, statusText, "application/json; charset=UTF-8", json, extraHeaders)
    }

    private fun sendResponse(
        output: OutputStream,
        code: Int,
        statusText: String,
        contentType: String,
        content: String,
        extraHeaders: List<String> = emptyList(),
    ) {
        val bodyBytes = content.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(statusText).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            for (header in extraHeaders) {
                append(header).append("\r\n")
            }
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.ISO_8859_1)
        output.write(headers)
        output.write(bodyBytes)
        output.flush()
    }

    companion object {
        fun getLocalIpAddress(context: Context): String? {
            try {
                val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val ipInt = wifiManager?.connectionInfo?.ipAddress ?: 0
                if (ipInt != 0) {
                    val ip = String.format(
                        Locale.US,
                        "%d.%d.%d.%d",
                        ipInt and 0xff,
                        ipInt shr 8 and 0xff,
                        ipInt shr 16 and 0xff,
                        ipInt shr 24 and 0xff
                    )
                    if (!ip.startsWith("0.") && !ip.startsWith("127.")) return ip
                }
            } catch (_: Exception) {}

            try {
                val interfaces = NetworkInterface.getNetworkInterfaces()
                for (intf in interfaces) {
                    if (intf.isLoopback || !intf.isUp) continue
                    for (addr in intf.inetAddresses) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            val host = addr.hostAddress
                            if (!host.isNullOrBlank() && !host.startsWith("127.") && !host.startsWith("169.254.")) {
                                return host
                            }
                        }
                    }
                }
            } catch (_: Exception) {}

            return null
        }

        private const val HTML_PAGE = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
  <title>Vesper TV • Mobile Setup</title>
  <style>
    :root {
      --bg: #08070C;
      --card: #13111B;
      --border: rgba(255, 255, 255, 0.1);
      --accent: #E91E63;
      --accent-glow: rgba(233, 30, 99, 0.25);
      --text: #F4F0E8;
      --muted: #8E8A99;
      --success: #4CAF50;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      background: var(--bg);
      color: var(--text);
      font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
      padding: 16px;
      line-height: 1.5;
      min-height: 100vh;
      display: flex;
      justify-content: center;
      align-items: flex-start;
    }
    .container {
      width: 100%;
      max-width: 480px;
      margin-top: 8px;
    }
    .header {
      text-align: center;
      margin-bottom: 20px;
    }
    .logo {
      font-size: 24px;
      font-weight: 800;
      letter-spacing: 2px;
      color: var(--accent);
      margin-bottom: 4px;
    }
    .subtitle {
      font-size: 13px;
      color: var(--muted);
    }
    .card {
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 16px;
      padding: 20px;
      box-shadow: 0 8px 32px rgba(0, 0, 0, 0.6);
    }
    .tabs {
      display: flex;
      gap: 6px;
      margin-bottom: 20px;
      background: rgba(255, 255, 255, 0.04);
      padding: 4px;
      border-radius: 12px;
      overflow-x: auto;
    }
    .tab {
      flex: 1;
      padding: 8px 10px;
      font-size: 12px;
      font-weight: 600;
      color: var(--muted);
      background: transparent;
      border: none;
      border-radius: 8px;
      cursor: pointer;
      text-align: center;
      white-space: nowrap;
      transition: 0.2s;
    }
    .tab.active {
      background: var(--accent);
      color: #fff;
      box-shadow: 0 2px 8px var(--accent-glow);
    }
    .form-group {
      margin-bottom: 14px;
    }
    label {
      display: block;
      font-size: 12px;
      font-weight: 600;
      color: var(--muted);
      margin-bottom: 6px;
    }
    input {
      width: 100%;
      background: rgba(255, 255, 255, 0.05);
      border: 1px solid var(--border);
      border-radius: 10px;
      padding: 12px 14px;
      font-size: 14px;
      color: var(--text);
      outline: none;
      transition: 0.2s;
    }
    input:focus {
      border-color: var(--accent);
      box-shadow: 0 0 0 2px var(--accent-glow);
    }
    .btn {
      width: 100%;
      background: var(--accent);
      color: #fff;
      border: none;
      border-radius: 12px;
      padding: 14px;
      font-size: 15px;
      font-weight: 700;
      letter-spacing: 0.5px;
      cursor: pointer;
      margin-top: 10px;
      transition: 0.2s;
      box-shadow: 0 4px 16px var(--accent-glow);
    }
    .btn:active {
      transform: scale(0.98);
    }
    .btn:disabled {
      opacity: 0.5;
      cursor: not-allowed;
    }
    .status-msg {
      margin-top: 16px;
      padding: 12px;
      border-radius: 10px;
      font-size: 13px;
      text-align: center;
      display: none;
    }
    .status-msg.success {
      display: block;
      background: rgba(76, 175, 80, 0.15);
      border: 1px solid var(--success);
      color: #81C784;
    }
    .status-msg.error {
      display: block;
      background: rgba(244, 67, 54, 0.15);
      border: 1px solid #F44336;
      color: #E57373;
    }
    .hint {
      font-size: 11px;
      color: var(--muted);
      margin-top: 4px;
    }
  </style>
</head>
<body>
  <div class="container">
    <div class="header">
      <div class="logo">VESPER</div>
      <div class="subtitle">Quick Mobile TV Setup</div>
    </div>
    <div class="card">
      <div class="tabs">
        <button class="tab active" onclick="setTab('m3u')">M3U URL</button>
        <button class="tab" onclick="setTab('xtream')">Xtream</button>
        <button class="tab" onclick="setTab('1stream')">1-Stream</button>
        <button class="tab" onclick="setTab('stalker')">Stalker</button>
        <button class="tab" onclick="setTab('stream')">Stream</button>
      </div>

      <form id="setupForm" onsubmit="sendToTv(event)">
        <div class="form-group" id="group-code">
          <label for="pairing-code">Pairing Code (shown on TV) *</label>
          <input type="text" id="pairing-code" inputmode="numeric" maxlength="6" pattern="[0-9]{6}" placeholder="6-digit code" required>
        </div>

        <div class="form-group" id="group-name">
          <label for="name">Playlist Name</label>
          <input type="text" id="name" placeholder="My IPTV (Optional)">
        </div>

        <!-- M3U Fields -->
        <div id="fields-m3u">
          <div class="form-group">
            <label for="m3u-url">M3U Playlist URL *</label>
            <input type="url" id="m3u-url" placeholder="http://provider.com/playlist.m3u">
          </div>
          <div class="form-group">
            <label for="m3u-epg">EPG URL (Optional)</label>
            <input type="url" id="m3u-epg" placeholder="http://provider.com/epg.xml">
          </div>
        </div>

        <!-- Xtream / 1-Stream Fields -->
        <div id="fields-xtream" style="display:none;">
          <div class="form-group">
            <label for="xtream-server">Server Portal URL *</label>
            <input type="text" id="xtream-server" placeholder="http://portal.domain.com:8080">
          </div>
          <div class="form-group">
            <label for="xtream-user">Username *</label>
            <input type="text" id="xtream-user" placeholder="username">
          </div>
          <div class="form-group">
            <label for="xtream-pass">Password *</label>
            <input type="password" id="xtream-pass" placeholder="password">
          </div>
        </div>

        <!-- Stalker Fields -->
        <div id="fields-stalker" style="display:none;">
          <div class="form-group">
            <label for="stalker-url">Portal URL *</label>
            <input type="url" id="stalker-url" placeholder="http://mag.server.com/c/">
          </div>
          <div class="form-group">
            <label for="stalker-mac">MAC Address *</label>
            <input type="text" id="stalker-mac" placeholder="00:1A:79:XX:XX:XX">
          </div>
        </div>

        <!-- Single Stream Fields -->
        <div id="fields-stream" style="display:none;">
          <div class="form-group">
            <label for="stream-url">Stream URL *</label>
            <input type="url" id="stream-url" placeholder="http://domain.com/live.m3u8">
          </div>
          <div class="form-group">
            <label for="stream-title">Stream Title (Optional)</label>
            <input type="text" id="stream-title" placeholder="Direct Channel Name">
          </div>
        </div>

        <button type="submit" id="submitBtn" class="btn">Send to TV</button>
        <div id="statusMsg" class="status-msg"></div>
      </form>
    </div>
  </div>

  <script>
    const SERVER_PUB_KEY = '__SERVER_PUB_KEY__';
    const SESSION_NONCE = '__SESSION_NONCE__';

    const P25519 = 2n ** 255n - 19n;
    const A24 = 121665n;
    function mod(n, m) { let rem = n % m; return rem >= 0n ? rem : rem + m; }
    function modPow(base, exp, m) {
      let res = 1n; base = mod(base, m);
      while (exp > 0n) {
        if (exp & 1n) res = mod(res * base, m);
        base = mod(base * base, m);
        exp >>= 1n;
      }
      return res;
    }
    function modInverse(a, m) { return modPow(a, m - 2n, m); }
    function clampKey(k) { k[0] &= 248; k[31] = (k[31] & 127) | 64; return k; }
    function decodeLE(bytes) {
      let val = 0n;
      for (let i = 0; i < bytes.length; i++) val |= BigInt(bytes[i]) << BigInt(8 * i);
      return val;
    }
    function encodeLE(val) {
      let bytes = new Uint8Array(32);
      let v = mod(val, P25519);
      for (let i = 0; i < 32; i++) { bytes[i] = Number(v & 0xffn); v >>= 8n; }
      return bytes;
    }
    function x25519(scalarBytes, uPointBytes) {
      const kBytes = new Uint8Array(scalarBytes);
      clampKey(kBytes);
      const k = decodeLE(kBytes);
      let uBytes = new Uint8Array(uPointBytes);
      uBytes[31] &= 127;
      const x1 = mod(decodeLE(uBytes), P25519);
      let x2 = 1n, z2 = 0n, x3 = x1, z3 = 1n, swap = 0n;
      for (let t = 254; t >= 0; t--) {
        const kt = (k >> BigInt(t)) & 1n;
        swap ^= kt;
        if (swap === 1n) {
          let tx = x2; x2 = x3; x3 = tx;
          let tz = z2; z2 = z3; z3 = tz;
        }
        swap = kt;
        let a = mod(x2 + z2, P25519), aa = mod(a * a, P25519);
        let b = mod(x2 - z2, P25519), bb = mod(b * b, P25519);
        let e = mod(aa - bb, P25519);
        let c = mod(x3 + z3, P25519), d = mod(x3 - z3, P25519);
        let da = mod(d * a, P25519), cb = mod(c * b, P25519);
        x3 = mod(mod(da + cb, P25519) ** 2n, P25519);
        let diff = mod(da - cb, P25519);
        z3 = mod(x1 * mod(diff * diff, P25519), P25519);
        x2 = mod(aa * bb, P25519);
        z2 = mod(e * mod(aa + A24 * e, P25519), P25519);
      }
      if (swap === 1n) {
        let tx = x2; x2 = x3; x3 = tx;
        let tz = z2; z2 = z3; z3 = tz;
      }
      return encodeLE(mod(x2 * modInverse(z2, P25519), P25519));
    }

    const { H: INIT_H, K: SHA_K } = (() => {
      const primes = [];
      let n = 2;
      while (primes.length < 64) {
        let isP = true;
        for (let p of primes) {
          if (n % p === 0) { isP = false; break; }
        }
        if (isP) primes.push(n);
        n++;
      }
      const H = primes.slice(0, 8).map(p => Math.floor((Math.sqrt(p) - Math.floor(Math.sqrt(p))) * 0x100000000) >>> 0);
      const K = primes.map(p => Math.floor((Math.cbrt(p) - Math.floor(Math.cbrt(p))) * 0x100000000) >>> 0);
      return { H, K };
    })();

    function rotr(x, n) { return ((x >>> n) | (x << (32 - n))) >>> 0; }

    function sha256(bytes) {
      const bitLen = bytes.length * 8;
      const withPadLen = ((bytes.length + 9 + 63) >>> 6) << 6;
      const padded = new Uint8Array(withPadLen);
      padded.set(bytes);
      padded[bytes.length] = 0x80;
      const view = new DataView(padded.buffer);
      view.setBigUint64(withPadLen - 8, BigInt(bitLen), false);

      let [h0, h1, h2, h3, h4, h5, h6, h7] = INIT_H;
      const w = new Uint32Array(64);

      for (let chunk = 0; chunk < withPadLen; chunk += 64) {
        for (let i = 0; i < 16; i++) w[i] = view.getUint32(chunk + i * 4, false);
        for (let i = 16; i < 64; i++) {
          const s0 = (rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >>> 3)) >>> 0;
          const s1 = (rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >>> 10)) >>> 0;
          w[i] = (w[i - 16] + s0 + w[i - 7] + s1) >>> 0;
        }

        let a = h0, b = h1, c = h2, d = h3, e = h4, f = h5, g = h6, h = h7;
        for (let i = 0; i < 64; i++) {
          const s1 = (rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25)) >>> 0;
          const ch = ((e & f) ^ ((~e) & g)) >>> 0;
          const t1 = (h + s1 + ch + SHA_K[i] + w[i]) >>> 0;
          const s0 = (rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22)) >>> 0;
          const maj = ((a & b) ^ (a & c) ^ (b & c)) >>> 0;
          const t2 = (s0 + maj) >>> 0;
          h = g; g = f; f = e; e = (d + t1) >>> 0;
          d = c; c = b; b = a; a = (t1 + t2) >>> 0;
        }

        h0 = (h0 + a) >>> 0; h1 = (h1 + b) >>> 0; h2 = (h2 + c) >>> 0; h3 = (h3 + d) >>> 0;
        h4 = (h4 + e) >>> 0; h5 = (h5 + f) >>> 0; h6 = (h6 + g) >>> 0; h7 = (h7 + h) >>> 0;
      }

      const out = new Uint8Array(32);
      const outView = new DataView(out.buffer);
      [h0, h1, h2, h3, h4, h5, h6, h7].forEach((val, i) => outView.setUint32(i * 4, val, false));
      return out;
    }

    const SBOX = new Uint8Array(256);
    {
      const inv = new Uint8Array(256);
      for (let a = 1; a < 256; a++) {
        for (let b = 1; b < 256; b++) {
          let p = 0, aa = a, bb = b;
          for (let i = 0; i < 8; i++) {
            if (bb & 1) p ^= aa;
            const hi = aa & 0x80;
            aa = (aa << 1) & 0xff;
            if (hi) aa ^= 0x1b;
            bb >>= 1;
          }
          if (p === 1) { inv[a] = b; break; }
        }
      }
      for (let i = 0; i < 256; i++) {
        const b = inv[i];
        const s = b ^ ((b << 1) | (b >> 7)) ^ ((b << 2) | (b >> 6)) ^ ((b << 3) | (b >> 5)) ^ ((b << 4) | (b >> 4)) ^ 0x63;
        SBOX[i] = s & 0xff;
      }
    }

    const RCON = new Uint32Array(15);
    {
      let rc = 1;
      for (let i = 1; i <= 14; i++) {
        RCON[i] = (rc << 24) >>> 0;
        rc = ((rc << 1) ^ (rc & 0x80 ? 0x11b : 0)) & 0xff;
      }
    }

    function subWord(w) {
      return ((SBOX[(w >>> 24) & 0xff] << 24) |
              (SBOX[(w >>> 16) & 0xff] << 16) |
              (SBOX[(w >>> 8) & 0xff] << 8) |
              (SBOX[w & 0xff])) >>> 0;
    }
    function rotWord(w) { return ((w << 8) | (w >>> 24)) >>> 0; }

    function expandKey256(keyBytes) {
      const w = new Uint32Array(60);
      const view = new DataView(keyBytes.buffer, keyBytes.byteOffset, keyBytes.byteLength);
      for (let i = 0; i < 8; i++) w[i] = view.getUint32(i * 4, false);
      for (let i = 8; i < 60; i++) {
        let temp = w[i - 1];
        if (i % 8 === 0) temp = (subWord(rotWord(temp)) ^ RCON[i / 8]) >>> 0;
        else if (i % 8 === 4) temp = subWord(temp);
        w[i] = (w[i - 8] ^ temp) >>> 0;
      }
      return w;
    }

    function xtime(b) { return ((b << 1) ^ (b & 0x80 ? 0x1b : 0)) & 0xff; }

    function aesEncryptBlock(block16, expKey) {
      const state = new Uint8Array(16);
      state.set(block16);
      for (let i = 0; i < 4; i++) {
        const k = expKey[i];
        state[i * 4] ^= (k >>> 24) & 0xff;
        state[i * 4 + 1] ^= (k >>> 16) & 0xff;
        state[i * 4 + 2] ^= (k >>> 8) & 0xff;
        state[i * 4 + 3] ^= k & 0xff;
      }
      for (let round = 1; round <= 13; round++) {
        for (let i = 0; i < 16; i++) state[i] = SBOX[state[i]];
        let t = state[1]; state[1] = state[5]; state[5] = state[9]; state[9] = state[13]; state[13] = t;
        t = state[2]; state[2] = state[10]; state[10] = t; t = state[6]; state[6] = state[14]; state[14] = t;
        t = state[15]; state[15] = state[11]; state[11] = state[7]; state[7] = state[3]; state[3] = t;
        for (let c = 0; c < 4; c++) {
          const idx = c * 4;
          const s0 = state[idx], s1 = state[idx + 1], s2 = state[idx + 2], s3 = state[idx + 3];
          state[idx] = (xtime(s0) ^ xtime(s1) ^ s1 ^ s2 ^ s3) & 0xff;
          state[idx + 1] = (s0 ^ xtime(s1) ^ xtime(s2) ^ s2 ^ s3) & 0xff;
          state[idx + 2] = (s0 ^ s1 ^ xtime(s2) ^ xtime(s3) ^ s3) & 0xff;
          state[idx + 3] = (xtime(s0) ^ s0 ^ s1 ^ s2 ^ xtime(s3)) & 0xff;
        }
        for (let i = 0; i < 4; i++) {
          const k = expKey[round * 4 + i];
          state[i * 4] ^= (k >>> 24) & 0xff;
          state[i * 4 + 1] ^= (k >>> 16) & 0xff;
          state[i * 4 + 2] ^= (k >>> 8) & 0xff;
          state[i * 4 + 3] ^= k & 0xff;
        }
      }
      for (let i = 0; i < 16; i++) state[i] = SBOX[state[i]];
      let t = state[1]; state[1] = state[5]; state[5] = state[9]; state[9] = state[13]; state[13] = t;
      t = state[2]; state[2] = state[10]; state[10] = t; t = state[6]; state[6] = state[14]; state[14] = t;
      t = state[15]; state[15] = state[11]; state[11] = state[7]; state[7] = state[3]; state[3] = t;
      for (let i = 0; i < 4; i++) {
        const k = expKey[14 * 4 + i];
        state[i * 4] ^= (k >>> 24) & 0xff;
        state[i * 4 + 1] ^= (k >>> 16) & 0xff;
        state[i * 4 + 2] ^= (k >>> 8) & 0xff;
        state[i * 4 + 3] ^= k & 0xff;
      }
      return state;
    }

    function ghashMultiply(X, Y) {
      let z0 = 0n, z1 = 0n;
      const viewX = new DataView(X.buffer, X.byteOffset, 16);
      const viewY = new DataView(Y.buffer, Y.byteOffset, 16);
      let x0 = viewX.getBigUint64(0, false);
      let x1 = viewX.getBigUint64(8, false);
      const R = 0xe100000000000000n;
      for (let i = 0; i < 16; i++) {
        const byte = Y[i];
        for (let bit = 7; bit >= 0; bit--) {
          if ((byte >>> bit) & 1) { z0 ^= x0; z1 ^= x1; }
          const lsb = x1 & 1n;
          x1 = (x1 >> 1n) | ((x0 & 1n) << 63n);
          x0 = x0 >> 1n;
          if (lsb) x0 ^= R;
        }
      }
      const out = new Uint8Array(16);
      const outView = new DataView(out.buffer);
      outView.setBigUint64(0, z0, false);
      outView.setBigUint64(8, z1, false);
      return out;
    }

    function aesGcmEncrypt(keyBytes, ivBytes, plaintextBytes) {
      const expKey = expandKey256(keyBytes);
      const H = aesEncryptBlock(new Uint8Array(16), expKey);
      const J0 = new Uint8Array(16);
      J0.set(ivBytes);
      J0[15] = 1;

      const ciphertext = new Uint8Array(plaintextBytes.length);
      const cb = new Uint8Array(16);
      cb.set(ivBytes);
      const cbView = new DataView(cb.buffer);
      let counter = 2;
      for (let offset = 0; offset < plaintextBytes.length; offset += 16) {
        cbView.setUint32(12, counter++, false);
        const stream = aesEncryptBlock(cb, expKey);
        const blockLen = Math.min(16, plaintextBytes.length - offset);
        for (let i = 0; i < blockLen; i++) ciphertext[offset + i] = plaintextBytes[offset + i] ^ stream[i];
      }

      let S = new Uint8Array(16);
      for (let offset = 0; offset < ciphertext.length; offset += 16) {
        const block = new Uint8Array(16);
        const blockLen = Math.min(16, ciphertext.length - offset);
        block.set(ciphertext.subarray(offset, offset + blockLen));
        for (let i = 0; i < 16; i++) block[i] ^= S[i];
        S = ghashMultiply(block, H);
      }

      const lenBlock = new Uint8Array(16);
      const lenView = new DataView(lenBlock.buffer);
      lenView.setBigUint64(8, BigInt(ciphertext.length * 8), false);
      for (let i = 0; i < 16; i++) lenBlock[i] ^= S[i];
      S = ghashMultiply(lenBlock, H);

      const tagMask = aesEncryptBlock(J0, expKey);
      const tag = new Uint8Array(16);
      for (let i = 0; i < 16; i++) tag[i] = S[i] ^ tagMask[i];
      return { ciphertext, tag };
    }

    function toHex(bytes) {
      return Array.from(bytes).map(b => b.toString(16).padStart(2, '0')).join('');
    }
    function fromHex(hex) {
      const clean = hex.replace(/\s+/g, '');
      const out = new Uint8Array(clean.length / 2);
      for (let i = 0; i < clean.length; i += 2) {
        out[i / 2] = parseInt(clean.substring(i, i + 2), 16);
      }
      return out;
    }

    let currentTab = 'm3u';
    function setTab(tab) {
      currentTab = tab;
      document.querySelectorAll('.tab').forEach(b => b.classList.remove('active'));
      event.target.classList.add('active');

      document.getElementById('fields-m3u').style.display = (tab === 'm3u') ? 'block' : 'none';
      document.getElementById('fields-xtream').style.display = (tab === 'xtream' || tab === '1stream') ? 'block' : 'none';
      document.getElementById('fields-stalker').style.display = (tab === 'stalker') ? 'block' : 'none';
      document.getElementById('fields-stream').style.display = (tab === 'stream') ? 'block' : 'none';
      document.getElementById('group-name').style.display = (tab === 'stream') ? 'none' : 'block';

      const status = document.getElementById('statusMsg');
      status.className = 'status-msg';
      status.style.display = 'none';
    }

    window.addEventListener('DOMContentLoaded', () => {
      const params = new URLSearchParams(window.location.search);
      const code = params.get('code');
      if (code) {
        const input = document.getElementById('pairing-code');
        if (input) input.value = code;
      }
    });

    async function sendToTv(e) {
      e.preventDefault();
      const codeInput = document.getElementById('pairing-code');
      const pairingCode = codeInput ? codeInput.value.trim() : '';
      if (!pairingCode) {
        return showError('Please enter the 6-digit Pairing Code shown on your TV');
      }

      const btn = document.getElementById('submitBtn');
      const status = document.getElementById('statusMsg');
      btn.disabled = true;
      btn.textContent = 'Sending to TV...';
      status.style.display = 'none';

      let payload = {
        name: document.getElementById('name').value.trim(),
        type: currentTab.toUpperCase(),
        code: pairingCode
      };

      if (currentTab === 'm3u') {
        payload.url = document.getElementById('m3u-url').value.trim();
        payload.epgUrl = document.getElementById('m3u-epg').value.trim();
        if (!payload.url) return showError('Please enter an M3U URL');
      } else if (currentTab === 'xtream' || currentTab === '1stream') {
        payload.type = (currentTab === '1stream') ? 'ONE_STREAM' : 'XTREAM';
        payload.server = document.getElementById('xtream-server').value.trim();
        payload.username = document.getElementById('xtream-user').value.trim();
        payload.password = document.getElementById('xtream-pass').value.trim();
        if (!payload.server || !payload.username || !payload.password) {
          return showError('Please enter Server URL, Username, and Password');
        }
      } else if (currentTab === 'stalker') {
        payload.type = 'STALKER';
        payload.server = document.getElementById('stalker-url').value.trim();
        payload.macAddress = document.getElementById('stalker-mac').value.trim();
        if (!payload.server || !payload.macAddress) {
          return showError('Please enter Portal URL and MAC Address');
        }
      } else if (currentTab === 'stream') {
        payload.type = 'SINGLE_STREAM';
        payload.url = document.getElementById('stream-url').value.trim();
        payload.title = document.getElementById('stream-title').value.trim();
        if (!payload.url) return showError('Please enter a Stream URL');
      }

      try {
        const plainJson = JSON.stringify(payload);
        const clientPriv = new Uint8Array(32);
        window.crypto.getRandomValues(clientPriv);
        const basePoint = new Uint8Array(32);
        basePoint[0] = 9;
        const clientPub = x25519(clientPriv, basePoint);

        const serverPubBytes = fromHex(SERVER_PUB_KEY);
        const sharedSecret = x25519(clientPriv, serverPubBytes);

        const enc = new TextEncoder();
        const pinBytes = enc.encode(pairingCode.trim());
        const nonceBytes = enc.encode(SESSION_NONCE.trim());
        const kdfInput = new Uint8Array(sharedSecret.length + pinBytes.length + nonceBytes.length);
        kdfInput.set(sharedSecret, 0);
        kdfInput.set(pinBytes, sharedSecret.length);
        kdfInput.set(nonceBytes, sharedSecret.length + pinBytes.length);
        const aesKey = sha256(kdfInput);

        const iv = new Uint8Array(12);
        window.crypto.getRandomValues(iv);

        const plainBytes = enc.encode(plainJson);
        const { ciphertext, tag } = aesGcmEncrypt(aesKey, iv, plainBytes);

        const encryptedBody = JSON.stringify({
          clientPublicKey: toHex(clientPub),
          sessionNonce: SESSION_NONCE,
          iv: toHex(iv),
          ciphertext: toHex(ciphertext),
          tag: toHex(tag)
        });

        const res = await fetch('/api/playlist', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'X-Setup-Code': pairingCode
          },
          body: encryptedBody
        });
        const data = await res.json();
        if (res.ok && data.success) {
          status.textContent = '✓ Successfully sent to TV! Watch your TV screen as Vesper imports your playlist.';
          status.className = 'status-msg success';
        } else {
          showError(data.error || 'Failed to send to TV. Please try again.');
        }
      } catch (err) {
        showError('Could not reach TV. Ensure phone and TV are on the same Wi-Fi.');
      } finally {
        btn.disabled = false;
        btn.textContent = 'Send to TV';
      }

      function showError(msg) {
        status.textContent = '✕ ' + msg;
        status.className = 'status-msg error';
        btn.disabled = false;
        btn.textContent = 'Send to TV';
      }
    }
  </script>
</body>
</html>"""
    }
}
