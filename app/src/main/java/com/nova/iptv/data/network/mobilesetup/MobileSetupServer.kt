package com.nova.iptv.data.network.mobilesetup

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
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicInteger

class MobileSetupServer(
    private val context: Context,
    private val onPayloadReceived: (MobileSetupPayload) -> Unit,
) {
    var onStopped: (() -> Unit)? = null
    var onLockedOut: (() -> Unit)? = null

    private val secureRandom = SecureRandom()
    private val failedAttempts = AtomicInteger(0)
    private val clientPermits = Semaphore(MobileSetupPairingPolicy.MAX_CONCURRENT_CLIENTS)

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

        failedAttempts.set(0)
        pairingCode = MobileSetupPairingPolicy.generateCode(secureRandom)

        val ip = getLocalIpAddress(context) ?: return null
        var boundSocket: ServerSocket? = null
        var selectedPort = 8080

        for (port in 8080..8095) {
            try {
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(port))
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
            val output = client.getOutputStream()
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
                            sendHtmlResponse(output, HTML_PAGE)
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

                            val payload = MobileSetupPayload.fromJson(req.bodyUtf8)
                            val expectedCode = pairingCode
                            val submittedCode = req.setupCodeHeader?.takeIf { it.isNotBlank() }
                                ?: payload?.code?.takeIf { it.isNotBlank() }

                            if (!MobileSetupPairingPolicy.isAuthorized(expectedCode, submittedCode)) {
                                val attempts = failedAttempts.incrementAndGet()
                                val lockedOut = attempts >= MobileSetupPairingPolicy.MAX_FAILED_ATTEMPTS
                                Timber.w("MobileSetupServer: unauthorized setup request (%d/%d)", attempts, MobileSetupPairingPolicy.MAX_FAILED_ATTEMPTS)
                                val errorJson = if (lockedOut) {
                                    """{"error":"Too many failed PIN attempts. Restart Mobile Setup on your TV."}"""
                                } else {
                                    """{"error":"Invalid or missing pairing code"}"""
                                }
                                sendJsonResponse(output, 403, errorJson)
                                triggerLockoutStop = lockedOut
                            } else if (payload != null) {
                                failedAttempts.set(0)
                                onPayloadReceived(payload)
                                sendJsonResponse(output, 200, """{"success":true,"message":"Playlist received by Vesper"}""")
                            } else {
                                sendJsonResponse(output, 400, """{"error":"Invalid payload"}""")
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
            try {
                client.close()
            } catch (_: Exception) {}
            if (triggerLockoutStop) {
                onLockedOut?.invoke()
                stop()
            }
        }
    }

    private fun sendHtmlResponse(output: OutputStream, html: String) {
        sendResponse(output, 200, "OK", "text/html; charset=UTF-8", html)
    }

    private fun sendJsonResponse(output: OutputStream, code: Int, json: String) {
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            413 -> "Payload Too Large"
            431 -> "Request Header Fields Too Large"
            else -> "Error"
        }
        sendResponse(output, code, statusText, "application/json; charset=UTF-8", json)
    }

    private fun sendResponse(output: OutputStream, code: Int, statusText: String, contentType: String, content: String) {
        val bodyBytes = content.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(statusText).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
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
        const res = await fetch('/api/playlist', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'X-Setup-Code': pairingCode
          },
          body: JSON.stringify(payload)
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
