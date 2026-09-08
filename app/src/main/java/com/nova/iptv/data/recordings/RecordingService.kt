package com.nova.iptv.data.recordings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import com.nova.iptv.R
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.player.StreamHeaders
import com.nova.iptv.data.player.headersFor
import com.nova.iptv.data.playlist.PlaylistRepository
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
import timber.log.Timber
import java.io.OutputStream
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cancelledIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val stoppedIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val sessions = ConcurrentHashMap<String, RecordingSession>()

    private class RecordingSession {
        lateinit var job: Job
        @Volatile var activeCall: okhttp3.Call? = null
        @Volatile var streamHeaders: Map<String, String> = emptyMap()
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
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (sessions[id]?.job?.isActive == true) {
            return START_NOT_STICKY
        }
        if (sessions.size >= RecordingCapacityPolicy.MAX_CONCURRENT) {
            scope.launch {
                runCatching { repo.markFailedIfActive(id, RecordingFailureReason.CONFLICT) }
            }
            return START_NOT_STICKY
        }
        cancelledIds.remove(id)
        stoppedIds.remove(id)
        val session = RecordingSession()
        session.job = scope.launch(start = CoroutineStart.LAZY) { record(id, session) }
        val existing = sessions.putIfAbsent(id, session)
        if (existing == null) {
            session.job.start()
            refreshForegroundOrStop()
        } else {
            session.job.cancel()
        }
        return START_NOT_STICKY
    }

    private fun cancelRecording(id: String) {
        cancelledIds.add(id)
        val session = sessions[id]
        if (session != null) {
            session.activeCall?.cancel()
            session.job.cancel()
        } else {
            cancelledIds.remove(id)
        }
        refreshForegroundOrStop()
    }

    private fun stopAndKeepRecording(id: String) {
        val session = sessions[id]
        if (session != null) {
            stoppedIds.add(id)
            // Interrupt the HTTP read only. Cancelling [job] would also cancel
            // the COMPLETED write (Batch 5: finalize after the writer flushes).
            session.activeCall?.cancel()
        } else {
            scope.launch {
                withContext(NonCancellable) {
                    val rec = repo.get(id) ?: return@withContext
                    if (rec.status == RecordingStatus.RECORDING) {
                        val keep = rec.bytes > 0L && rec.fileUri.isNotBlank()
                        if (keep) {
                            repo.updateProgress(id, RecordingStatus.COMPLETED, rec.fileUri, rec.bytes)
                        } else {
                            repo.markFailedIfActive(id, RecordingFailureReason.STREAM_INTERRUPTED)
                        }
                    }
                }
                refreshForegroundOrStop()
            }
        }
    }

    override fun onDestroy() {
        sessions.values.forEach { it.activeCall?.cancel() }
        scope.cancel()
        super.onDestroy()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        val ids = sessions.keys.toList()
        Timber.w("Recording foreground-service time limit reached count=%d type=%d", ids.size, fgsType)
        if (ids.isEmpty()) stopSelf(startId) else ids.forEach(::stopAndKeepRecording)
    }

    private fun shouldStop(id: String): Boolean =
        cancelledIds.contains(id) || stoppedIds.contains(id)

    private suspend fun record(id: String, session: RecordingSession) {
        try {
            recordSession(id, session)
        } finally {
            sessions.remove(id, session)
            refreshForegroundOrStop()
        }
    }

    private suspend fun recordSession(id: String, session: RecordingSession) {
        val rec = repo.get(id) ?: return
        // Recurring rules always keep one future alarm queued. Advancing here,
        // before opening the stream, makes the next occurrence independent of
        // whether this recording completes cleanly or the process later dies.
        repo.advanceRecurringFor(rec.programId)
        repo.advanceSeriesFor(rec)
        val channel = playlists.getChannel(rec.channelId)
        val url = channel?.streamUrl.orEmpty()
        val playlist = channel?.let { playlists.getPlaylist(it.playlistId) }
        session.streamHeaders = headersFor(
            channel?.userAgent?.ifBlank { null } ?: playlist?.userAgent,
            channel?.referrer?.ifBlank { null } ?: playlist?.referrer,
        )
        if (url.isBlank()) {
            updateIfPresent(
                rec.copy(
                    status = RecordingStatus.FAILED,
                    failureReason = RecordingFailureReason.CHANNEL_UNAVAILABLE,
                    failedAtMs = System.currentTimeMillis(),
                ),
            )
            return
        }
        val tree = settings.settings.value.recTreeUri
        val outUri = openOutput(tree, rec.title)
        if (outUri == null) {
            updateIfPresent(
                rec.copy(
                    status = RecordingStatus.FAILED,
                    failureReason = RecordingFailureReason.OUTPUT_UNAVAILABLE,
                    failedAtMs = System.currentTimeMillis(),
                ),
            )
            return
        }
        var bytes = 0L
        val outputUri = outUri.toString()
        try {
            repo.updateProgress(id, RecordingStatus.RECORDING, outputUri, 0L)
            val deadline = rec.endMs
            val output = contentResolver.openOutputStream(outUri) ?: error("cannot open recording output")
            output.use { os: OutputStream ->
                var directUrl: okhttp3.HttpUrl? = null
                val sourceRequest = streamRequest(session, url)
                executeWithActive(session, sourceRequest) { resp ->
                    if (!resp.isSuccessful) error("stream HTTP ${resp.code}")
                    val body = resp.body ?: error("empty")
                    val isHls = url.contains(".m3u8", true) ||
                        resp.header("Content-Type").orEmpty().contains("mpegurl", true)
                    if (isHls) {
                        val playlistText = body.string()
                        if (RecordingStorage.isEncryptedHls(playlistText)) error("encrypted")
                        bytes = recordHls(id, session, resp.request.url, playlistText, os, deadline) { current ->
                            bytes = current
                            repo.updateProgress(id, RecordingStatus.RECORDING, outputUri, current)
                        }
                    } else {
                        directUrl = sourceRequest.url
                        val base = bytes
                        val copied = copyBody(id, body.byteStream(), os, deadline) { current ->
                            bytes = base + current
                            repo.updateProgress(id, RecordingStatus.RECORDING, outputUri, bytes)
                        }
                        bytes = maxOf(bytes, base + copied)
                    }
                }

                // Many IPTV providers rotate or close long-running transport
                // stream sockets. EOF is not completion for live TV: reconnect
                // and append until the programme deadline or explicit cancel.
                while (directUrl != null && System.currentTimeMillis() < deadline && !shouldStop(id)) {
                    delay(DIRECT_RECONNECT_MS)
                    if (shouldStop(id)) break
                    try {
                        executeWithActive(session, streamRequest(session, directUrl!!.toString())) { resp ->
                            if (!resp.isSuccessful) error("stream reconnect HTTP ${resp.code}")
                            val body = resp.body ?: error("empty reconnect body")
                            val base = bytes
                            val copied = copyBody(id, body.byteStream(), os, deadline) { current ->
                                bytes = base + current
                                repo.updateProgress(id, RecordingStatus.RECORDING, outputUri, bytes)
                            }
                            bytes = maxOf(bytes, base + copied)
                        }
                    } catch (t: kotlinx.coroutines.CancellationException) {
                        throw t
                    } catch (t: Throwable) {
                        if (shouldStop(id)) break
                        Timber.w(t, "recording stream interrupted; retrying id=%s", id)
                        repo.updateProgress(id, RecordingStatus.RECORDING, outputUri, bytes)
                    }
                }
                if (!cancelledIds.contains(id)) {
                    repo.updateProgress(id, RecordingStatus.RECORDING, outputUri, bytes)
                }
                os.flush()
            }
            if (!cancelledIds.remove(id)) {
                stoppedIds.remove(id)
                updateIfPresent(
                    rec.copy(
                        status = RecordingStatus.COMPLETED,
                        fileUri = outputUri,
                        bytes = bytes,
                        failureReason = RecordingFailureReason.NONE,
                        failedAtMs = 0L,
                    ),
                )
            }
        } catch (t: Throwable) {
            if (stoppedIds.remove(id)) {
                updateIfPresent(
                    rec.copy(
                        status = RecordingStatus.COMPLETED,
                        fileUri = outputUri,
                        bytes = bytes,
                        failureReason = RecordingFailureReason.NONE,
                        failedAtMs = 0L,
                    ),
                )
            } else if (!cancelledIds.remove(id)) {
                Timber.e(t, "record failed")
                if (t.message == "encrypted" || bytes <= 0L) deleteOutput(outUri)
                updateIfPresent(
                    rec.copy(
                        status = RecordingStatus.FAILED,
                        fileUri = if (bytes > 0L) outputUri else "",
                        bytes = bytes,
                        failureReason = RecordingFailureClassifier.classify(t),
                        failedAtMs = System.currentTimeMillis(),
                    ),
                )
            }
            if (t is kotlinx.coroutines.CancellationException) throw t
        }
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
            playlist = fetchText(session, mediaUrl)
        }
        if (RecordingStorage.isEncryptedHls(playlist)) error("encrypted")

        val seen = LinkedHashSet<String>()
        var written = 0L
        while (System.currentTimeMillis() < deadline && !shouldStop(id)) {
            val lines = playlist.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
            lines.filter { it.startsWith("#EXT-X-MAP") }.forEach { line ->
                if (shouldStop(id)) return@forEach
                val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1) ?: return@forEach
                val resolved = mediaUrl.resolve(uri) ?: return@forEach
                if (seen.add(resolved.toString())) written += download(id, session, resolved, output, deadline, written, onProgress)
            }
            lines.filter { !it.startsWith('#') }.forEach { uri ->
                if (shouldStop(id)) return@forEach
                val resolved = mediaUrl.resolve(uri) ?: return@forEach
                if (seen.add(resolved.toString())) written += download(id, session, resolved, output, deadline, written, onProgress)
            }
            if (shouldStop(id) || lines.any { it == "#EXT-X-ENDLIST" }) break
            val targetSeconds = lines.firstNotNullOfOrNull {
                it.removePrefix("#EXT-X-TARGETDURATION:").takeIf { _ -> it.startsWith("#EXT-X-TARGETDURATION:") }?.toLongOrNull()
            } ?: 4L
            delay((targetSeconds * 500L).coerceIn(1_000L, 10_000L))
            if (shouldStop(id)) break
            playlist = fetchText(session, mediaUrl)
        }
        return written
    }

    private suspend fun fetchText(session: RecordingSession, url: okhttp3.HttpUrl): String {
        return executeWithActive(session, streamRequest(session, url.toString())) { response ->
            if (!response.isSuccessful) error("HLS playlist HTTP ${response.code}")
            response.body?.string() ?: error("empty HLS playlist")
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
            if (!response.isSuccessful) error("HLS segment HTTP ${response.code}")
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
        input.use { source ->
            val buffer = ByteArray(32 * 1024)
            while (System.currentTimeMillis() < deadline && !shouldStop(id)) {
                val count = source.read(buffer)
                if (count <= 0) break
                output.write(buffer, 0, count)
                written += count
                val now = System.currentTimeMillis()
                if (written - lastProgressBytes >= PROGRESS_BYTES || now - lastProgressAt >= PROGRESS_MS) {
                    onProgress(written)
                    lastProgressAt = now
                    lastProgressBytes = written
                }
            }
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

    private suspend fun updateIfPresent(rec: com.nova.iptv.domain.model.Recording) {
        withContext(NonCancellable) {
            if (repo.get(rec.id) != null) repo.update(rec)
            if (rec.status == RecordingStatus.COMPLETED || rec.status == RecordingStatus.FAILED) {
                repo.reconcileRecurringRules()
                repo.reconcileSeriesRules()
            }
        }
    }

    private fun deleteOutput(uri: Uri) {
        runCatching {
            if (uri.scheme == "file") {
                uri.path?.let { java.io.File(it).delete() }
            } else {
                DocumentFile.fromSingleUri(this, uri)?.delete()
                    ?: contentResolver.delete(uri, null, null)
            }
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
                    NotificationChannel(CH, "Recordings", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }

    private fun startAsForeground(text: String) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notif(text),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notif(text))
        }
    }

    companion object {
        private const val CH = "nova_rec"
        internal const val NOTIFICATION_ID = 99
        private const val EXTRA_ID = "id"
        private const val ACTION_START = "com.nova.iptv.action.START_RECORDING"
        private const val ACTION_CANCEL = "com.nova.iptv.action.CANCEL_RECORDING"
        private const val ACTION_STOP = "com.nova.iptv.action.STOP_RECORDING"
        private const val PROGRESS_BYTES = 2L * 1024L * 1024L
        private const val PROGRESS_MS = 5_000L
        private const val DIRECT_RECONNECT_MS = 1_000L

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

internal object RecordingFailureClassifier {
    /** Converts provider/network exceptions to a fixed code; raw messages never enter Room. */
    fun classify(error: Throwable): RecordingFailureReason {
        val message = error.message.orEmpty().lowercase(java.util.Locale.ROOT)
        return when {
            error is java.io.IOException -> RecordingFailureReason.STREAM_INTERRUPTED
            "encrypted" in message -> RecordingFailureReason.ENCRYPTED_STREAM
            "cannot open recording output" in message -> RecordingFailureReason.OUTPUT_UNAVAILABLE
            "http" in message -> RecordingFailureReason.STREAM_HTTP
            "empty" in message || "no variants" in message -> RecordingFailureReason.STREAM_EMPTY
            else -> RecordingFailureReason.UNKNOWN
        }
    }
}
