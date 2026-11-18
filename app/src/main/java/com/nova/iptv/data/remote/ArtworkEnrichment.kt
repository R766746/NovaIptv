package com.nova.iptv.data.remote

import android.content.Context
import com.nova.iptv.R
import com.nova.iptv.data.local.DatabaseMaintenance
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.domain.model.VodItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import timber.log.Timber

data class ArtworkEnrichStatus(
    val running: Boolean = false,
    val message: String = "",
)

/**
 * Finds posters for titles that have none, or whose poster is on an image server that is down.
 *
 * Two ways in:
 * - [request]: a poster card on screen has nothing to show. Those titles go first, through a small
 *   queue, so what the viewer is looking at gets artwork within seconds.
 * - [fillBatch] / [fillAll]: Settings and the idle [ArtworkEnrichWorker] work through the rest,
 *   newest titles first.
 *
 * Each title is looked up at most once per [ArtworkAttempts.RETRY_AFTER_MS]; requests to each
 * outside service are paced by [ArtworkRateLimiter]; results are saved in small batches so a grid
 * is not reloaded once per poster.
 */
@Singleton
class ArtworkEnrichment internal constructor(
    @ApplicationContext private val context: Context?,
    private val playlists: PlaylistRepository?,
    private val artwork: ArtworkResolver?,
    private val settings: SettingsRepository?,
    private val posterHosts: PosterHostHealthStore?,
    private val maintenance: DatabaseMaintenance?,
    cacheDir: File,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    @Inject constructor(
        @ApplicationContext context: Context,
        playlists: PlaylistRepository,
        artwork: ArtworkResolver,
        settings: SettingsRepository,
        posterHosts: PosterHostHealthStore,
        maintenance: DatabaseMaintenance,
    ) : this(
        context = context,
        playlists = playlists,
        artwork = artwork,
        settings = settings,
        posterHosts = posterHosts,
        maintenance = maintenance,
        cacheDir = context.noBackupFilesDir,
        ioDispatcher = Dispatchers.IO,
    )

    private val mutex = Mutex()
    private val _status = MutableStateFlow(ArtworkEnrichStatus())
    val status: StateFlow<ArtworkEnrichStatus> = _status.asStateFlow()

    val isRunning: Boolean get() = _status.value.running

    private val attempts = ArtworkAttempts(File(cacheDir, "poster_attempts.tsv"))
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val queued: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val queue = Channel<String>(
        capacity = QUEUE_SIZE,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
        onUndeliveredElement = { droppedId -> queued.remove(droppedId) },
    )
    private val pending = ArrayList<VodItem>()
    private val pendingLock = Mutex()
    @Volatile private var lastFlushMs = 0L

    init {
        scope.launch {
            for (id in queue) {
                try {
                    repairOne(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.d(e, "poster repair failed")
                } finally {
                    queued.remove(id)
                }
                if (queue.isEmpty) flush(force = true) else flush(force = false)
            }
        }
    }

    /** A card on screen has no usable poster for [vodId]. Cheap and safe to call repeatedly. */
    fun request(vodId: String): Boolean {
        if (vodId.isBlank()) return false
        if (!queued.add(vodId)) return false
        val sent = queue.trySend(vodId)
        if (!sent.isSuccess) {
            queued.remove(vodId)
            return false
        }
        return true
    }

    /** True when [url] points at an image server known to be down. */
    fun isDeadPoster(url: String): Boolean = url.isNotBlank() && (posterHosts?.isDeadUrl(url) == true)

    suspend fun fillAll(): ArtworkEnrichStatus = run(limit = MANUAL_LIMIT)

    suspend fun fillBatch(limit: Int): ArtworkEnrichStatus = run(limit = limit.coerceAtLeast(1))

    private suspend fun repairOne(id: String) {
        if (attempts.recentlyTried(id)) return
        val item = playlists?.getVod(id) ?: return
        val hit = lookup(item)
        attempts.markTried(id)
        if (hit != null) pendingLock.withLock { pending += hit }
    }

    /** The item with a found poster, or null when no source had one. */
    private suspend fun lookup(item: VodItem): VodItem? {
        val hit = artwork?.find(item.title, item.year.takeIf { it > 0 }, item.kind.name == "MOVIE") ?: return null
        if (hit.posterUrl.isBlank() || hit.posterUrl == item.posterUrl || isDeadPoster(hit.posterUrl)) return null
        return item.copy(
            posterUrl = hit.posterUrl,
            backdropUrl = hit.backdropUrl,
            tmdbId = hit.tmdbId,
            rating = hit.rating,
        )
    }

    private suspend fun flush(force: Boolean) {
        val batch = pendingLock.withLock {
            val due = force || pending.size >= FLUSH_SIZE || System.currentTimeMillis() - lastFlushMs > FLUSH_MS
            if (!due || pending.isEmpty()) return
            pending.toList().also { pending.clear() }
        }
        lastFlushMs = System.currentTimeMillis()
        runCatching { playlists?.saveArtwork(batch) }
            .onSuccess { Timber.i("saved %d looked-up posters", batch.size) }
            .onFailure { Timber.w(it, "could not save posters") }
    }

    /** Image-server prefixes as stored in poster links: "http://host:8080/", plus "https://host/" for default ports. */
    private fun deadHostPrefixes(): List<String> = posterHosts?.deadHosts()?.flatMap { host ->
        val url = "$host/".toHttpUrlOrNull() ?: return@flatMap emptyList()
        val withPort = "${url.scheme}://${url.host}:${url.port}/"
        if (url.port == okhttp3.HttpUrl.defaultPort(url.scheme)) listOf(withPort, "${url.scheme}://${url.host}/") else listOf(withPort)
    } ?: emptyList()

    private suspend fun run(limit: Int): ArtworkEnrichStatus {
        if (!mutex.tryLock()) return _status.value
        try {
            val pid = resolvePlaylistId()
            val prefixes = deadHostPrefixes()
            val totalMissing = playlists?.countPosterCandidates(pid, prefixes) ?: 0
            if (totalMissing == 0) {
                return publish(ArtworkEnrichStatus(message = context?.getString(R.string.artwork_enrich_all_have_posters).orEmpty()))
            }
            // Newest first, skipping titles looked up recently; page through until enough are found.
            val missing = ArrayList<VodItem>()
            var offset = 0
            while (missing.size < limit && offset < totalMissing) {
                val page = playlists?.posterCandidates(pid, prefixes, PAGE_SIZE, offset) ?: emptyList()
                if (page.isEmpty()) break
                offset += page.size
                page.filterNotTo(missing) { attempts.recentlyTried(it.id) }
            }
            if (missing.size > limit) missing.subList(limit, missing.size).clear()
            if (missing.isEmpty()) {
                return publish(
                    ArtworkEnrichStatus(message = context?.getString(R.string.artwork_enrich_recently_checked, totalMissing).orEmpty()),
                )
            }
            publish(
                ArtworkEnrichStatus(
                    running = true,
                    message = context?.getString(R.string.artwork_enrich_progress, 0, missing.size, 0).orEmpty(),
                ),
            )
            var saved = 0
            missing.forEachIndexed { index, item ->
                val hit = try {
                    lookup(item)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.d(e, "artwork enrich miss")
                    null
                }
                attempts.markTried(item.id)
                if (hit != null) {
                    pendingLock.withLock { pending += hit }
                    saved++
                }
                flush(force = false)
                val checked = index + 1
                if (checked % 2 == 0 || checked == missing.size) {
                    publish(
                        ArtworkEnrichStatus(
                            running = true,
                            message = context?.getString(R.string.artwork_enrich_progress, checked, missing.size, saved).orEmpty(),
                        ),
                    )
                }
            }
            flush(force = true)
            // Each saved poster rewrites its row and so its search-index entry; merge the index back.
            if (saved >= OPTIMIZE_AFTER_SAVES) {
                runCatching { maintenance?.afterCatalogRewrite() }.onFailure { Timber.w(it, "index merge after posters failed") }
            }
            val still = playlists?.countPosterCandidates(pid, deadHostPrefixes()) ?: 0
            val message = when {
                saved > 0 && still == 0 -> context?.getString(R.string.artwork_enrich_saved_complete, saved).orEmpty()
                saved > 0 -> context?.getString(R.string.artwork_enrich_saved_partial, saved, still).orEmpty()
                else -> context?.getString(R.string.artwork_enrich_none_found, missing.size, still).orEmpty()
            }
            return publish(ArtworkEnrichStatus(message = message))
        } catch (e: CancellationException) {
            publish(ArtworkEnrichStatus(message = context?.getString(R.string.artwork_enrich_stopped).orEmpty()))
            throw e
        } catch (t: Throwable) {
            Timber.e(t, "artwork enrich failed")
            return publish(ArtworkEnrichStatus(message = context?.getString(R.string.artwork_enrich_stopped).orEmpty()))
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun resolvePlaylistId(): String {
        val last = settings?.settings?.value?.lastPlaylistId.orEmpty()
        if (last.isNotBlank()) return last
        return playlists?.enabledPlaylists()?.first()?.firstOrNull()?.id.orEmpty()
    }

    private fun publish(status: ArtworkEnrichStatus): ArtworkEnrichStatus {
        _status.value = status
        return status
    }

    private companion object {
        const val QUEUE_SIZE = 64
        const val FLUSH_SIZE = 8
        const val FLUSH_MS = 2_000L
        const val PAGE_SIZE = 300
        /** "Fill missing posters" in Settings: one run looks up at most this many titles. */
        const val MANUAL_LIMIT = 500
        const val OPTIMIZE_AFTER_SAVES = 50
    }
}
