package com.nova.iptv.data.recordings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import com.nova.iptv.R
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.player.StreamHeaders
import com.nova.iptv.core.perf.ConnectionLease
import com.nova.iptv.core.perf.ConnectionSource
import com.nova.iptv.core.perf.LeaseAcquireResult
import com.nova.iptv.core.perf.ProviderConnectionCoordinator
import com.nova.iptv.core.util.RecordingSettingsPolicy
import com.nova.iptv.data.player.headersFor
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingFailureReason
import com.nova.iptv.domain.model.RecordingStatus
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Records the live HLS/TS stream to a SAF tree URI using a simple HTTP DataSink.
 * Quality equals the live stream — no transcode on Fire Stick.
 */
@AndroidEntryPoint
class RecordingService : Service() {

    @Inject lateinit var repo: RecordingRepository
    @Inject lateinit var playlists: PlaylistRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var client: OkHttpClient
    @Inject lateinit var sessionRegistry: RecordingSessionRegistry
    @Inject lateinit var providerCoordinator: ProviderConnectionCoordinator
    @Inject lateinit var streamResolver: com.nova.iptv.data.player.StreamResolver

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val endRequests = ConcurrentHashMap<String, RecordingEndRequest>()
    private val sessions = ConcurrentHashMap<String, RecordingSession>()
    private var networkCallbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            // A recording that is already stopping (user stop, end time, cancel) is not going to
            // reconnect. Announcing "interrupted" there only raises an alert that cleanup cancels
            // a moment later. retryDelay() skips these sessions the same way (stopRequested).
            sessions.forEach { (id, session) ->
                if (!shouldStop(id)) markRecoveryStarted(id, session)
            }
        }
    }

    private class RecordingSession {
        lateinit var job: Job
        @Volatile var activeCall: okhttp3.Call? = null
        @Volatile var streamHeaders: Map<String, String> = emptyMap()
        @Volatile var title: String = ""
        @Volatile var lease: ConnectionLease? = null
        val recoveryNotice = RecordingRecoveryNoticeState()
    }

    override fun onCreate() {
        super.onCreate()
        networkCallbackRegistered = runCatching {
            getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkCallback)
            true
        }.getOrElse { error ->
            Timber.w(error, "recording connectivity observer unavailable")
            false
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground(
            getString(
                if (intent?.action == ACTION_STOP) R.string.rec_notification_finishing
                else R.string.rec_notification_starting,
            ),
        )
        if (intent?.action == ACTION_STOP) {
            val id = intent.getStringExtra(EXTRA_ID)
            if (id != null) stopAndKeepRecording(id) else stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_CANCEL) {
            val id = intent.getStringExtra(EXTRA_ID)
            if (id != null) cancelRecording(id) else stopSelf(startId)
            return START_NOT_STICKY
        }
        val id = intent?.getStringExtra(EXTRA_ID) ?: run {
            if (sessions.isEmpty()) {
                stopSelf(startId)
            }
            return START_STICKY
        }
        if (sessions[id]?.job?.isActive == true) {
            return START_STICKY
        }
        val concurrentLimit = RecordingSettingsPolicy.concurrent(settings.settings.value.recConcurrentLimit)
        if (sessions.size >= concurrentLimit) {
            scope.launch {
                runCatching {
                    val recording = repo.get(id)
                    val failed = repo.markFailedIfActive(id, RecordingFailureReason.CONFLICT)
                    recording?.takeIf { failed }?.let {
                        notifyRecordingFailure(it.id, it.title, RecordingFailureReason.CONFLICT, hasPartial = false)
                    }
                }
            }
            return START_STICKY
        }
        endRequests.remove(id)
        val session = RecordingSession()
        session.job = scope.launch(start = CoroutineStart.LAZY) { record(id, session) }
        val existing = sessions.putIfAbsent(id, session)
        if (existing == null) {
            sessionRegistry.markActive(id)
            session.job.start()
            refreshForegroundOrStop()
        } else {
            session.job.cancel()
        }
        return START_STICKY
    }

    private fun cancelRecording(id: String) {
        val session = sessions[id]
        if (session != null) {
            endRequests[id] = RecordingEndRequest.CANCEL
            session.activeCall?.cancel()
            session.job.cancel()
        } else {
            endRequests.remove(id)
        }
        refreshForegroundOrStop()
    }

    private fun stopAndKeepRecording(id: String) {
        val session = sessions[id]
        if (session != null) {
            endRequests.compute(id) { _, current ->
                if (current == RecordingEndRequest.CANCEL) current else RecordingEndRequest.STOP
            }
            // Interrupt the HTTP read only. Cancelling [job] would also cancel
            // finalization after the writer flushes.
            session.activeCall?.cancel()
        } else {
            scope.launch {
                withContext(NonCancellable) {
                    val rec = repo.get(id) ?: return@withContext
                    if (rec.status == RecordingStatus.RECORDING) {
                        repo.completeIfActive(id, rec.fileUri, rec.bytes)
                    }
                }
                refreshForegroundOrStop()
            }
        }
    }

    override fun onTimeout(startId: Int) {
        Timber.w("RecordingService foreground timeout (startId=%d); finalizing active sessions", startId)
        handleForegroundTimeout(startId)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Timber.w("RecordingService foreground timeout (startId=%d, fgsType=%d); finalizing active sessions", startId, fgsType)
        handleForegroundTimeout(startId)
    }

    private fun handleForegroundTimeout(startId: Int) {
        val activeIds = sessions.keys.toList()
        if (activeIds.isEmpty()) {
            stopSelf(startId)
        } else {
            activeIds.forEach(::stopAndKeepRecording)
        }
    }

    override fun onDestroy() {
        sessions.values.forEach { it.activeCall?.cancel() }
        if (networkCallbackRegistered) {
            runCatching {
                getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
            }
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun shouldStop(id: String): Boolean = endRequests.containsKey(id)

    private suspend fun record(id: String, session: RecordingSession) {
        try {
            recordSession(id, session)
        } finally {
            releaseThenCleanup(
                release = { session.lease?.let { providerCoordinator.release(it) } },
                onReleaseFailure = { Timber.w(it, "Recording lease release failed") },
            ) {
                sessions.remove(id, session)
                clearRecoveryNotification(id, session)
                sessionRegistry.markInactive(id)
                endRequests.remove(id)
                refreshForegroundOrStop()
            }
        }
    }

    private suspend fun recordSession(id: String, session: RecordingSession) {
        val rec = repo.get(id) ?: return
        session.title = rec.title
        // Recurring rules always keep one future alarm queued. Advancing here,
        // before opening the stream, makes the next occurrence independent of
        // whether this recording completes cleanly or the process later dies.
        repo.advanceRecurringFor(rec.programId)
        repo.advanceSeriesFor(rec)
        val channel = playlists.getChannel(rec.channelId)
        val playlistId = channel?.playlistId.orEmpty()
        val leaseResult = providerCoordinator.acquire(
            playlistId = playlistId,
            source = ConnectionSource.BACKGROUND_RECORDING,
            channelId = rec.channelId,
            label = rec.title,
        )
        if (leaseResult is LeaseAcquireResult.Denied) {
            val failed = repo.failIfActive(id, RecordingFailureReason.CONFLICT, fileUri = "", bytes = 0L)
            if (failed) notifyRecordingFailure(id, rec.title, RecordingFailureReason.CONFLICT, hasPartial = false)
            return
        }
        session.lease = leaseResult.lease
        val playlist = channel?.let { playlists.getPlaylist(it.playlistId) }
        val rawUrl = channel?.streamUrl.orEmpty()
        val url = runCatching { streamResolver.resolveUrl(playlist, rawUrl) }.getOrNull() ?: rawUrl
        session.streamHeaders = headersFor(
            channel?.userAgent?.ifBlank { null } ?: playlist?.userAgent,
            channel?.referrer?.ifBlank { null } ?: playlist?.referrer,
        )
        if (url.isBlank()) {
            val failed = repo.failIfActive(
                id,
                RecordingFailureReason.CHANNEL_UNAVAILABLE,
                fileUri = "",
                bytes = 0L,
            )
            if (failed) {
                notifyRecordingFailure(id, rec.title, RecordingFailureReason.CHANNEL_UNAVAILABLE, hasPartial = false)
            }
            return
        }
        val tree = settings.settings.value.recTreeUri
        val outUri = try {
            openOutput(tree, rec.title)
        } catch (error: Throwable) {
            val reason = RecordingFailureClassifier.classify(error)
                .takeIf { it == RecordingFailureReason.STORAGE_FULL || it == RecordingFailureReason.STORAGE_PERMISSION }
                ?: RecordingFailureReason.OUTPUT_UNAVAILABLE
            val failed = repo.failIfActive(id, reason, fileUri = "", bytes = 0L)
            if (failed) notifyRecordingFailure(id, rec.title, reason, hasPartial = false)
            return
        }
        if (outUri == null) {
            val failed = repo.failIfActive(
                id,
                RecordingFailureReason.OUTPUT_UNAVAILABLE,
                fileUri = "",
                bytes = 0L,
            )
            if (failed) {
                notifyRecordingFailure(id, rec.title, RecordingFailureReason.OUTPUT_UNAVAILABLE, hasPartial = false)
            }
            return
        }
        var bytes = 0L
        val outputUri = outUri.toString()
        try {
            persistProgress(id, outputUri, 0L)
            val deadline = rec.endMs
            val output = contentResolver.openOutputStream(outUri) ?: error("cannot open recording output")
            output.use { os: OutputStream ->
                bytes = recordSource(id, session, url, os, deadline) { current ->
                    val previous = bytes
                    bytes = current
                    persistProgress(id, outputUri, current)
                    if (current > previous) markRecoveryFinished(id, session)
                }
                if (endRequests[id] != RecordingEndRequest.CANCEL) {
                    persistProgress(id, outputUri, bytes)
                }
                flushOutput(os)
            }
            when (RecordingTerminationPolicy.action(consumeEndRequest(id), streamFailed = false)) {
                RecordingEndAction.DISCARD -> deleteOutput(outUri)
                RecordingEndAction.COMPLETE -> repo.completeIfActive(id, outputUri, bytes)
                RecordingEndAction.FAIL -> Unit
            }
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                when (RecordingTerminationPolicy.action(consumeEndRequest(id), streamFailed = true)) {
                    RecordingEndAction.DISCARD -> deleteOutput(outUri)
                    RecordingEndAction.COMPLETE -> repo.completeIfActive(id, outputUri, bytes)
                    RecordingEndAction.FAIL -> {
                        Timber.e(t, "record failed")
                        val reason = RecordingFailureClassifier.classify(t)
                        val keepPartial = bytes > 0L && reason != RecordingFailureReason.ENCRYPTED_STREAM
                        if (!keepPartial) deleteOutput(outUri)
                        val failed = repo.failIfActive(
                            id = id,
                            reason = reason,
                            fileUri = outputUri.takeIf { keepPartial }.orEmpty(),
                            bytes = bytes.takeIf { keepPartial } ?: 0L,
                        )
                        if (failed) notifyRecordingFailure(id, rec.title, reason, hasPartial = keepPartial)
                    }
                }
            }
            if (t is kotlinx.coroutines.CancellationException) throw t
        }
    }

    private suspend fun recordSource(
        id: String,
        session: RecordingSession,
        url: String,
        output: OutputStream,
        deadline: Long,
        onProgress: suspend (Long) -> Unit,
    ): Long {
        var failures = 0
        while (System.currentTimeMillis() < deadline && !shouldStop(id)) {
            var sourceAccepted = false
            try {
                return executeWithActive(session, streamRequest(session, url)) { response ->
                    if (!response.isSuccessful) throw RecordingHttpException(response.code)
                    val body = response.body ?: error("empty recording stream")
                    val isHls = url.contains(".m3u8", ignoreCase = true) ||
                        response.header("Content-Type").orEmpty().contains("mpegurl", ignoreCase = true)
                    sourceAccepted = true
                    if (isHls) {
                        val playlist = body.readHlsPlaylist()
                        if (RecordingStorage.isEncryptedHls(playlist)) error("encrypted")
                        recordHls(id, session, response.request.url, playlist, output, deadline, onProgress)
                    } else {
                        recordDirect(
                            id = id,
                            session = session,
                            url = response.request.url,
                            initialBody = body,
                            output = output,
                            deadline = deadline,
                            onProgress = onProgress,
                        )
                    }
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (sourceAccepted) throw error
                failures++
                val waitMs = retryDelay(session, id, error, failures, deadline) ?: throw error
                Timber.w(
                    error,
                    "recording source unavailable; retry %d/%d id=%s",
                    failures,
                    RecordingStreamRetryPolicy.MAX_CONSECUTIVE_FAILURES,
                    id,
                )
                waitInterruptibly(id, waitMs)
            }
        }
        return 0L
    }

    private suspend fun recordDirect(
        id: String,
        session: RecordingSession,
        url: okhttp3.HttpUrl,
        initialBody: ResponseBody,
        output: OutputStream,
        deadline: Long,
        onProgress: suspend (Long) -> Unit,
    ): Long {
        var written = 0L
        var pendingBody: ResponseBody? = initialBody
        var failures = 0
        while (System.currentTimeMillis() < deadline && !shouldStop(id)) {
            var failure: Throwable? = null
            val copied = try {
                val body = pendingBody.also { pendingBody = null }
                if (body != null) {
                    copyBody(id, body.byteStream(), output, deadline) { current ->
                        onProgress(written + current)
                    }
                } else {
                    executeWithActive(session, streamRequest(session, url.toString())) { response ->
                        if (!response.isSuccessful) throw RecordingHttpException(response.code)
                        val reconnectBody = response.body ?: error("empty recording stream")
                        copyBody(id, reconnectBody.byteStream(), output, deadline) { current ->
                            onProgress(written + current)
                        }
                    }
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Throwable) {
                failure = error
                error.copyBytesWritten()
            }
            written += copied
            if (shouldStop(id) || System.currentTimeMillis() >= deadline) break
            if (failure != null || copied <= 0L) {
                val retryError = failure ?: IllegalStateException("empty recording stream")
                failures++
                val waitMs = retryDelay(session, id, retryError, failures, deadline) ?: throw retryError
                Timber.w(
                    retryError,
                    "recording stream interrupted; retry %d/%d id=%s",
                    failures,
                    RecordingStreamRetryPolicy.MAX_CONSECUTIVE_FAILURES,
                    id,
                )
                waitInterruptibly(id, waitMs)
            } else {
                failures = 0
                waitInterruptibly(id, cappedDelay(DIRECT_RECONNECT_MS, deadline))
            }
        }
        return written
    }

    private suspend fun recordHls(
        id: String,
        session: RecordingSession,
        initialUrl: okhttp3.HttpUrl,
        initialText: String,
        output: OutputStream,
        deadline: Long,
        onProgress: suspend (Long) -> Unit,
    ): Long {
        var mediaUrl = initialUrl
        var playlist = initialText
        if (playlist.contains("#EXT-X-STREAM-INF")) {
            val variants = playlist.lineSequence().toList().mapIndexedNotNull { index, line ->
                if (!line.startsWith("#EXT-X-STREAM-INF")) return@mapIndexedNotNull null
                val bandwidth = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val uri = playlist.lineSequence().drop(index + 1).firstOrNull { it.isNotBlank() && !it.startsWith('#') }
                    ?: return@mapIndexedNotNull null
                bandwidth to (mediaUrl.resolve(uri) ?: return@mapIndexedNotNull null)
            }
            mediaUrl = variants.maxByOrNull { it.first }?.second ?: error("HLS master has no variants")
            playlist = fetchTextWithRetry(id, session, mediaUrl, deadline)
        }
        if (RecordingStorage.isEncryptedHls(playlist)) error("encrypted")

        val deduplicator = HlsSegmentDeduplicator()
        var written = 0L
        var consecutiveFailures = 0
        while (RecordingStorage.shouldContinueLiveHls(
                beforeDeadline = System.currentTimeMillis() < deadline,
                stopRequested = shouldStop(id),
                vendorEndList = playlist.lineSequence().any { it.trim() == "#EXT-X-ENDLIST" },
            )
        ) {
            val lines = playlist.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
            val initMedia = mutableListOf<okhttp3.HttpUrl>()
            lines.filter { it.startsWith("#EXT-X-MAP") }.forEach { line ->
                val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1) ?: return@forEach
                mediaUrl.resolve(uri)?.let(initMedia::add)
            }
            val segmentMedia = mutableListOf<okhttp3.HttpUrl>()
            lines.filter { !it.startsWith('#') }.forEach { uri ->
                mediaUrl.resolve(uri)?.let(segmentMedia::add)
            }
            val unseen = deduplicator.filterUnseen(initMedia, segmentMedia)
            var waitedForStall = false
            if (unseen.isEmpty()) {
                consecutiveFailures++
                val error = IllegalStateException(
                    if (initMedia.isEmpty() && segmentMedia.isEmpty()) "empty HLS playlist" else "empty HLS progress window",
                )
                val waitMs = retryDelay(session, id, error, consecutiveFailures, deadline) ?: throw error
                waitInterruptibly(id, waitMs)
                waitedForStall = true
            }
            unseen.forEach { resolved ->
                if (shouldStop(id)) return@forEach
                try {
                    val copied = download(id, session, resolved, output, deadline, written, onProgress)
                    written += copied
                    if (copied > 0L) consecutiveFailures = 0
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    written += error.copyBytesWritten()
                    consecutiveFailures++
                    val waitMs = retryDelay(
                        session,
                        id,
                        error,
                        consecutiveFailures,
                        deadline,
                        allowExpiredHlsSegment = true,
                    ) ?: throw error
                    Timber.w(
                        error,
                        "HLS segment unavailable; retry %d/%d id=%s",
                        consecutiveFailures,
                        RecordingStreamRetryPolicy.MAX_CONSECUTIVE_FAILURES,
                        id,
                    )
                    waitInterruptibly(id, waitMs)
                }
            }
            if (shouldStop(id)) break
            // A number of IPTV servers incorrectly publish each short live
            // window as a complete VOD playlist with EXT-X-ENDLIST. Recording
            // that marker as terminal stops after only the current 30-90 second
            // window. This method records a scheduled live channel, so only the
            // recording deadline or an explicit Stop/Cancel may end the loop.
            val targetSeconds = lines.firstNotNullOfOrNull {
                it.removePrefix("#EXT-X-TARGETDURATION:").takeIf { _ -> it.startsWith("#EXT-X-TARGETDURATION:") }?.toLongOrNull()
            } ?: 4L
            if (!waitedForStall) {
                waitInterruptibly(
                    id,
                    cappedDelay((targetSeconds * 500L).coerceIn(1_000L, 10_000L), deadline),
                )
            }
            if (shouldStop(id)) break
            playlist = fetchTextWithRetry(id, session, mediaUrl, deadline)
        }
        return written
    }

    private suspend fun fetchTextWithRetry(
        id: String,
        session: RecordingSession,
        url: okhttp3.HttpUrl,
        deadline: Long,
    ): String {
        var failures = 0
        while (true) {
            try {
                return fetchText(session, url)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Throwable) {
                failures++
                val waitMs = retryDelay(session, id, error, failures, deadline) ?: throw error
                Timber.w(
                    error,
                    "HLS playlist unavailable; retry %d/%d id=%s",
                    failures,
                    RecordingStreamRetryPolicy.MAX_CONSECUTIVE_FAILURES,
                    id,
                )
                if (!waitInterruptibly(id, waitMs)) throw error
            }
        }
    }

    /**
     * Reads an HLS playlist with a size cap. A server that answers a playlist request with an
     * endless or very large body would otherwise be buffered whole into memory by `string()`.
     */
    private fun ResponseBody.readHlsPlaylist(): String {
        val source = source()
        // request() buffers up to the asked size and reports whether that many bytes exist.
        if (source.request(MAX_HLS_PLAYLIST_BYTES + 1)) error("HLS playlist too large")
        return source.readUtf8().removePrefix("\uFEFF")
    }

    private suspend fun fetchText(session: RecordingSession, url: okhttp3.HttpUrl): String {
        return executeWithActive(session, streamRequest(session, url.toString())) { response ->
            if (!response.isSuccessful) throw RecordingHttpException(response.code)
            response.body?.readHlsPlaylist() ?: error("empty HLS playlist")
        }
    }

    private suspend fun download(
        id: String,
        session: RecordingSession,
        url: okhttp3.HttpUrl,
        output: OutputStream,
        deadline: Long,
        baseBytes: Long,
        onProgress: suspend (Long) -> Unit,
    ): Long {
        return executeWithActive(session, streamRequest(session, url.toString())) { response ->
            if (!response.isSuccessful) throw RecordingHttpException(response.code)
            copyBody(id, response.body?.byteStream() ?: error("empty HLS segment"), output, deadline) { segmentBytes ->
                onProgress(baseBytes + segmentBytes)
            }
        }
    }

    private suspend fun copyBody(
        id: String,
        input: java.io.InputStream,
        output: OutputStream,
        deadline: Long,
        onProgress: suspend (Long) -> Unit,
    ): Long {
        var written = 0L
        var lastProgressAt = 0L
        var lastProgressBytes = 0L
        try {
            input.use { source ->
                val buffer = ByteArray(32 * 1024)
                while (System.currentTimeMillis() < deadline && !shouldStop(id)) {
                    val count = source.read(buffer)
                    if (count <= 0) break
                    try {
                        output.write(buffer, 0, count)
                    } catch (error: Throwable) {
                        throw RecordingOutputException(error)
                    }
                    written += count
                    val now = System.currentTimeMillis()
                    if (written - lastProgressBytes >= PROGRESS_BYTES || now - lastProgressAt >= PROGRESS_MS) {
                        onProgress(written)
                        lastProgressAt = now
                        lastProgressBytes = written
                    }
                }
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Throwable) {
            onProgress(written)
            throw RecordingStreamCopyException(written, error)
        }
        onProgress(written)
        return written
    }

    private fun streamRequest(session: RecordingSession, url: String): Request {
        val builder = Request.Builder().url(url)
        StreamHeaders.applyTo(builder, session.streamHeaders)
        return builder.build()
    }

    private suspend fun <T> executeWithActive(
        session: RecordingSession,
        request: Request,
        block: suspend (Response) -> T,
    ): T {
        val call = client.newCall(request)
        session.activeCall = call
        return try {
            call.execute().use { response -> block(response) }
        } finally {
            if (session.activeCall === call) session.activeCall = null
        }
    }

    private suspend fun persistProgress(id: String, outputUri: String, bytes: Long) {
        if (RecordingStorage.isCriticallyLow(repo.availableRecordingBytes())) {
            throw RecordingStorageFullException()
        }
        if (!repo.updateProgress(id, RecordingStatus.RECORDING, outputUri, bytes)) throw RecordingStateException()
    }

    private fun retryDelay(
        session: RecordingSession,
        id: String,
        error: Throwable,
        failures: Int,
        deadline: Long,
        allowExpiredHlsSegment: Boolean = false,
    ): Long? {
        val delayMs = RecordingStreamRetryPolicy.delayBeforeRetry(
            error = error,
            consecutiveFailures = failures,
            beforeDeadline = System.currentTimeMillis() < deadline,
            stopRequested = shouldStop(id),
            allowExpiredHlsSegment = allowExpiredHlsSegment,
        ) ?: return null
        markRecoveryStarted(id, session)
        return cappedDelay(delayMs, deadline)
    }

    private fun cappedDelay(requestedMs: Long, deadline: Long): Long =
        requestedMs.coerceAtMost((deadline - System.currentTimeMillis()).coerceAtLeast(0L))

    private suspend fun waitInterruptibly(id: String, waitMs: Long): Boolean {
        var remaining = waitMs
        while (remaining > 0L && !shouldStop(id)) {
            val slice = remaining.coerceAtMost(RETRY_STOP_POLL_MS)
            delay(slice)
            remaining -= slice
        }
        return !shouldStop(id)
    }

    private fun flushOutput(output: OutputStream) {
        try {
            output.flush()
        } catch (error: Throwable) {
            throw RecordingOutputException(error)
        }
    }

    private fun consumeEndRequest(id: String): RecordingEndRequest =
        endRequests.remove(id) ?: RecordingEndRequest.NONE

    private fun deleteOutput(uri: Uri) {
        runCatching {
            if (uri.scheme == "file") {
                uri.path?.let { java.io.File(it).delete() } ?: false
            } else {
                DocumentFile.fromSingleUri(this, uri)?.delete()
                    ?: (contentResolver.delete(uri, null, null) > 0)
            }
        }.onFailure {
            Timber.w(it, "Recording output delete failed scheme=%s", uri.scheme)
        }.onSuccess { deleted ->
            if (!deleted) Timber.d("Recording output not deleted (already gone?) scheme=%s", uri.scheme)
        }
    }

    private fun openOutput(tree: String, title: String): Uri? {
        val safe = title.replace(Regex("[^A-Za-z0-9._-]+"), "_").take(48)
        val name = "${safe}_${System.currentTimeMillis()}.ts"
        return if (tree.isNotBlank()) {
            val root = DocumentFile.fromTreeUri(this, Uri.parse(tree)) ?: return null
            root.createFile("video/MP2T", name)?.uri
        } else {
            val f = java.io.File(getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES), name)
            f.parentFile?.mkdirs()
            Uri.fromFile(f)
        }
    }

    /**
     * Synchronized because recordings finish on IO threads. Two recordings ending together (programmes
     * end on the hour) could otherwise interleave: A counts 1 session, B counts 0 and calls stopSelf(),
     * then A posts "1 active". A notification posted after the service stops is no longer tied to it,
     * so it would stay on screen as a stuck ongoing notification.
     */
    @Synchronized
    private fun refreshForegroundOrStop() {
        val count = sessions.size
        if (count == 0) {
            stopSelf()
            return
        }
        val text = resources.getQuantityString(R.plurals.rec_notification_active, count, count)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notif(text))
    }

    private fun notif(text: String) = NotificationCompat.Builder(this, CH)
        .setContentTitle(getString(R.string.app_name))
        .setContentText(text)
        .setSmallIcon(android.R.drawable.ic_menu_save)
        .setOngoing(true)
        .build()
        .also {
            if (Build.VERSION.SDK_INT >= 26) {
                getSystemService(NotificationManager::class.java).createNotificationChannel(
                    NotificationChannel(CH, getString(R.string.rec_notification_channel), NotificationManager.IMPORTANCE_LOW),
                )
            }
        }

    private fun notifyRecordingFailure(
        id: String,
        title: String,
        reason: RecordingFailureReason,
        hasPartial: Boolean,
    ) {
        ensureAlertChannel()
        val reasonText = getString(
            when (reason) {
                RecordingFailureReason.STORAGE_FULL -> R.string.rec_failure_storage_full
                RecordingFailureReason.STORAGE_PERMISSION -> R.string.rec_failure_storage_permission
                RecordingFailureReason.CHANNEL_UNAVAILABLE -> R.string.rec_failure_channel_unavailable
                RecordingFailureReason.OUTPUT_UNAVAILABLE -> R.string.rec_failure_output_unavailable
                RecordingFailureReason.ENCRYPTED_STREAM -> R.string.rec_failure_encrypted
                RecordingFailureReason.STREAM_HTTP -> R.string.rec_failure_http
                RecordingFailureReason.STREAM_EMPTY -> R.string.rec_failure_empty
                RecordingFailureReason.STREAM_INTERRUPTED -> R.string.rec_failure_interrupted
                RecordingFailureReason.CONFLICT -> R.string.rec_failure_conflict
                else -> R.string.rec_failure_unknown
            },
        )
        val text = if (hasPartial) {
            "$reasonText ${getString(R.string.rec_notification_partial_saved)}"
        } else {
            reasonText
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                id.hashCode(),
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notification = NotificationCompat.Builder(this, RESULT_CH)
            .setContentTitle(getString(R.string.rec_notification_failed_title, title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setAutoCancel(true)
            .setOngoing(false)
            .apply { if (contentIntent != null) setContentIntent(contentIntent) }
            .build()
        runCatching {
            getSystemService(NotificationManager::class.java).notify(resultNotificationId(id), notification)
        }
    }

    private fun markRecoveryStarted(id: String, session: RecordingSession) {
        if (!session.recoveryNotice.begin()) return
        notifyRecoveryStatus(id, session.title, resumed = false)
    }

    private fun markRecoveryFinished(id: String, session: RecordingSession) {
        if (!session.recoveryNotice.finishAfterProgress()) return
        notifyRecoveryStatus(id, session.title, resumed = true)
    }

    private fun clearRecoveryNotification(id: String, session: RecordingSession) {
        session.recoveryNotice.clear()
        runCatching {
            getSystemService(NotificationManager::class.java).cancel(recoveryNotificationId(id))
        }
    }

    private fun notifyRecoveryStatus(id: String, rawTitle: String, resumed: Boolean) {
        ensureAlertChannel()
        val title = rawTitle.ifBlank { getString(R.string.app_name) }
        val notification = NotificationCompat.Builder(this, RESULT_CH)
            .setContentTitle(
                getString(
                    if (resumed) R.string.rec_notification_resumed_title
                    else R.string.rec_notification_interrupted_title,
                    title,
                ),
            )
            .setContentText(
                getString(
                    if (resumed) R.string.rec_notification_resumed_body
                    else R.string.rec_notification_interrupted_body,
                ),
            )
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(!resumed)
            .setAutoCancel(true)
            .setOngoing(false)
            .apply {
                packageManager.getLaunchIntentForPackage(packageName)?.let { launchIntent ->
                    setContentIntent(
                        PendingIntent.getActivity(
                            this@RecordingService,
                            id.hashCode(),
                            launchIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                }
                if (resumed) setTimeoutAfter(RECOVERY_RESUMED_NOTICE_MS)
            }
            .build()
        runCatching {
            getSystemService(NotificationManager::class.java).notify(recoveryNotificationId(id), notification)
        }
    }

    private fun ensureAlertChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    RESULT_CH,
                    getString(R.string.rec_notification_alert_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
    }

    private fun startAsForeground(text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notif(text),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notif(text))
        }
    }

    companion object {
        private const val CH = "nova_rec"
        private const val RESULT_CH = "nova_rec_alerts"
        internal const val NOTIFICATION_ID = 99
        private const val EXTRA_ID = "id"
        private const val ACTION_START = "com.nova.iptv.action.START_RECORDING"
        private const val ACTION_CANCEL = "com.nova.iptv.action.CANCEL_RECORDING"
        private const val ACTION_STOP = "com.nova.iptv.action.STOP_RECORDING"
        private const val PROGRESS_BYTES = 2L * 1024L * 1024L
        private const val PROGRESS_MS = 5_000L
        private const val MAX_HLS_PLAYLIST_BYTES = 4L * 1024L * 1024L
        private const val DIRECT_RECONNECT_MS = 1_000L
        private const val RETRY_STOP_POLL_MS = 250L
        private const val RECOVERY_RESUMED_NOTICE_MS = 8_000L
        private const val RESULT_NOTIFICATION_BASE = 10_000
        private const val RECOVERY_NOTIFICATION_BASE = 30_000

        private fun resultNotificationId(id: String): Int =
            RESULT_NOTIFICATION_BASE + (id.hashCode() and 0x3FFF)

        private fun recoveryNotificationId(id: String): Int =
            RECOVERY_NOTIFICATION_BASE + (id.hashCode() and 0x3FFF)

        fun startIntent(context: Context, id: String): Intent =
            Intent(context, RecordingService::class.java)
                .setAction(ACTION_START)
                .setData(Uri.parse("nova://recording/$id"))
                .putExtra(EXTRA_ID, id)

        fun cancelIntent(context: Context, id: String): Intent =
            Intent(context, RecordingService::class.java)
                .setAction(ACTION_CANCEL)
                .putExtra(EXTRA_ID, id)

        fun stopIntent(context: Context, id: String): Intent =
            Intent(context, RecordingService::class.java)
                .setAction(ACTION_STOP)
                .putExtra(EXTRA_ID, id)
    }
}

internal class RecordingStorageFullException : IOException("recording storage reserve reached")
internal class RecordingHttpException(val code: Int) : IOException("recording HTTP $code")
internal class RecordingOutputException(cause: Throwable) : IOException("recording output write failed", cause)
internal class RecordingStateException : IllegalStateException("recording row is no longer active")
internal class RecordingStreamCopyException(val bytesWritten: Long, cause: Throwable) :
    IOException("recording stream copy interrupted", cause)

internal class RecordingRecoveryNoticeState {
    private val recovering = AtomicBoolean(false)

    fun begin(): Boolean = recovering.compareAndSet(false, true)

    fun finishAfterProgress(): Boolean = recovering.compareAndSet(true, false)

    fun clear() {
        recovering.set(false)
    }
}

private fun Throwable.copyBytesWritten(): Long =
    generateSequence(this as Throwable?) { it.cause }
        .filterIsInstance<RecordingStreamCopyException>()
        .firstOrNull()
        ?.bytesWritten
        ?: 0L

internal object RecordingFailureClassifier {
    /** Converts provider/network exceptions to a fixed code; raw messages never enter Room. */
    fun classify(error: Throwable): RecordingFailureReason {
        val causes = generateSequence(error as Throwable?) { it.cause }.toList()
        val message = causes.joinToString(" ") { it.message.orEmpty() }.lowercase(java.util.Locale.ROOT)
        return when {
            causes.any { it is RecordingStorageFullException } ||
                "no space left" in message || "enospc" in message || "disk full" in message ->
                RecordingFailureReason.STORAGE_FULL
            causes.any { it is SecurityException } ||
                "permission denied" in message || "eacces" in message || "read-only file system" in message ->
                RecordingFailureReason.STORAGE_PERMISSION
            causes.any { it is RecordingOutputException } -> RecordingFailureReason.OUTPUT_UNAVAILABLE
            "encrypted" in message -> RecordingFailureReason.ENCRYPTED_STREAM
            "cannot open recording output" in message -> RecordingFailureReason.OUTPUT_UNAVAILABLE
            causes.any { it is RecordingHttpException } -> RecordingFailureReason.STREAM_HTTP
            causes.any { it is IOException } -> RecordingFailureReason.STREAM_INTERRUPTED
            "http" in message -> RecordingFailureReason.STREAM_HTTP
            "empty" in message || "no variants" in message -> RecordingFailureReason.STREAM_EMPTY
            else -> RecordingFailureReason.UNKNOWN
        }
    }
}
