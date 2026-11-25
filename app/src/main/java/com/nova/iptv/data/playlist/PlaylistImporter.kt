package com.nova.iptv.data.playlist

import android.content.Context
import android.net.Uri
import com.nova.iptv.core.util.ArtworkTitle
import com.nova.iptv.core.util.GenreSimilarity
import com.nova.iptv.core.util.ReleaseDates
import com.nova.iptv.core.util.UserErrorPolicy
import com.nova.iptv.core.util.cancellableRunCatching
import com.nova.iptv.core.util.colorFromName
import com.nova.iptv.core.util.logoInitials
import com.nova.iptv.core.util.newId
import com.nova.iptv.core.imports.M3uParser
import com.nova.iptv.data.epg.EpgRepository
import com.nova.iptv.data.epg.XtreamEpgTime
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.remote.XtreamApi
import com.nova.iptv.data.remote.ProviderAccountRepository
import com.nova.iptv.data.playlist.stalker.StalkerPortalClient
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.ImportProgress
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.buffer
import okio.source
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    private val xtreamApi: XtreamApi,
    private val repo: PlaylistRepository,
    private val epg: EpgRepository,
    private val settings: SettingsRepository,
    private val providerAccounts: ProviderAccountRepository,
    private val stalkerClient: StalkerPortalClient,
    private val vault: com.nova.iptv.data.local.PasswordVault,
    private val newEpisodes: NewEpisodeRefresher,
    private val gate: PlaylistOperationGate = PlaylistOperationGate(),
) {
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _syncProgress = MutableStateFlow<ImportProgress?>(null)
    val syncProgress: StateFlow<ImportProgress?> = _syncProgress.asStateFlow()

    /**
     * Resyncs started from Settings and from the auto-update worker, keyed by playlist id.
     *
     * They deliberately run on [backgroundScope] rather than a screen's `viewModelScope`: an Xtream
     * resync can take minutes (categories + live + VOD + series + EPG) and leaving Settings used to
     * cancel the coroutine mid-import, which looked exactly like "Update now does nothing" — the
     * catalogue stayed stale and nothing was reported back. Progress flows through [syncProgress],
     * the per-source spinner through [refreshingIds], and a failure stays visible as an
     * `ImportProgress.Stage.ERROR` message until the next refresh.
     */
    private class RefreshRun(val token: Any, val job: Deferred<Result<Playlist>>)

    private val refreshes = ConcurrentHashMap<String, RefreshRun>()
    private val epgJobs = ConcurrentHashMap<String, Job>()
    private val _refreshingIds = MutableStateFlow<Set<String>>(emptySet())
    private val _lastRefreshLabel = MutableStateFlow("")

    /** Playlist ids with a resync in flight, so Settings can show a per-source spinner. */
    val refreshingIds: StateFlow<Set<String>> = _refreshingIds.asStateFlow()

    /** Name of the source the current (or most recent) resync belongs to, for progress/error text. */
    val lastRefreshLabel: StateFlow<String> = _lastRefreshLabel.asStateFlow()

    private fun tracked(callback: (ImportProgress) -> Unit): (ImportProgress) -> Unit = { progress ->
        _syncProgress.value = progress
        callback(progress)
    }

    /**
     * An import that fails or is cancelled (e.g. the Add playlist screen closes mid-import) stops
     * publishing progress while [syncProgress] still says "downloading". Nothing cleared it for a
     * new import, so the "Updating playlist" dialog stayed up forever with no work running. Clear
     * it when this import's coroutine completes in an active stage, unless a refresh owns it.
     */
    /**
     * Runs one catalog request with an overall deadline. OkHttp's read timeout is per read, so a
     * provider that trickles bytes or holds an extra connection open (many allow one connection)
     * could keep the import "downloading" forever. A timeout becomes an ordinary failure here, so
     * the importer's existing handling applies (keep the last VOD catalog, M3U fallback for live)
     * instead of cancelling the whole import.
     */
    private suspend fun <T> bounded(timeoutMs: Long, block: suspend () -> T): T =
        withTimeoutOrNull(timeoutMs) { block() } ?: throw java.io.IOException("catalog request timed out")

    private suspend fun clearSyncProgressWhenDone() {
        currentCoroutineContext()[Job]?.invokeOnCompletion {
            if (_syncProgress.value?.active == true && refreshes.isEmpty()) _syncProgress.value = null
        }
    }

    fun isRefreshing(playlistId: String): Boolean = refreshes[playlistId]?.job?.isActive == true

    private fun publishRefreshing() {
        _refreshingIds.value = refreshes.keys.toSet()
    }

    /**
     * Clears a finished run, but only while it still owns the slot: a cancel followed by an
     * immediate restart must not have the old coroutine release the new run's slot (that would
     * report "idle" while an import is running and let a third one start on top of it).
     */
    private fun release(playlistId: String, token: Any) {
        val current = refreshes[playlistId]
        if (current != null && current.token === token) refreshes.remove(playlistId)
        publishRefreshing()
    }

    /**
     * Resync one playlist on an application-scoped job, at most one per playlist.
     *
     * The single-flight gate covers both callers — Settings' "Update now" and the auto-update worker
     * — because two imports of the same source would interleave writes into the same catalogue and
     * interleave their progress reports.
     *
     * @return a deferred result for callers that need the outcome (the worker does), or null when
     *   this playlist already has a resync in flight.
     */
    fun startRefresh(playlist: Playlist): Deferred<Result<Playlist>>? {
        return gate.tryRegisterRefresh(playlist.id) {
            if (isRefreshing(playlist.id)) return@tryRegisterRefresh null
            _lastRefreshLabel.value = playlist.name
            val token = Any()
            lateinit var deferred: Deferred<Result<Playlist>>
            deferred = backgroundScope.async {
                try {
                    refresh(playlist)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    // refresh() only throws before it can publish a stage (a credential lookup failure,
                    // for example); report it rather than failing silently.
                    Timber.w(error, "playlist refresh crashed for %s", playlist.name)
                    val message = UserErrorPolicy.safeMessage(error, "Playlist update failed")
                    _syncProgress.value = ImportProgress(ImportProgress.Stage.ERROR, message = message)
                    Result.failure(error)
                } finally {
                    release(playlist.id, token)
                }
            }
            refreshes[playlist.id] = RefreshRun(token, deferred)
            publishRefreshing()
            deferred.invokeOnCompletion { cause ->
                when {
                    cause == null ->
                        // A returned failure (an expired account, a dead portal, an empty catalogue)
                        // already published Stage.ERROR; keep a log trail for support queries.
                        deferred.getCompleted()
                            .onFailure { error -> Timber.w(error, "playlist refresh failed for %s", playlist.name) }
                    cause !is CancellationException ->
                        Timber.w(cause, "playlist refresh crashed for %s", playlist.name)
                }
            }
            deferred
        }
    }

    /**
     * Clears a finished result (success or error) from the shared progress state. Settings keeps the
     * last outcome on screen on purpose; Home shows it as a dismissible banner, and without this the
     * error would outlive the acknowledgement until the next resync anywhere in the app.
     */
    fun clearSyncProgress() {
        if (refreshes.isEmpty()) _syncProgress.value = null
    }

    /**
     * Cancels an in-flight resync: the source is being deleted, or the user cancelled a run that
     * looks stuck. The import publishes "Cancelled" while it unwinds, so the progress card is
     * cleared once nothing else is running.
     */
    fun cancelRefresh(playlistId: String) {
        epgJobs.remove(playlistId)?.cancel()
        refreshes.remove(playlistId)?.let { run ->
            run.job.cancel()
            run.job.invokeOnCompletion { if (refreshes.isEmpty()) _syncProgress.value = null }
        }
        publishRefreshing()
    }

    suspend fun cancelRefreshAndJoin(playlistId: String) {
        val (run, epgJob) = gate.reserveDeletion(playlistId) {
            val r = refreshes.remove(playlistId)
            val e = epgJobs.remove(playlistId)
            publishRefreshing()
            r to e
        }
        epgJob?.cancel()
        if (run != null) {
            run.job.cancel()
            run.job.join()
            if (refreshes.isEmpty()) _syncProgress.value = null
        }
        epgJob?.join()
    }

    fun clearDeleting(playlistId: String) {
        gate.clearDeleting(playlistId)
    }

    private class KindProgress(private val emit: (ImportProgress) -> Unit) {
        private val lock = Any()
        @Volatile private var current = ImportProgress(ImportProgress.Stage.CONNECTING)

        fun update(block: ImportProgress.() -> ImportProgress) {
            val next = synchronized(lock) {
                current.block().also { current = it }
            }
            emit(next)
        }
    }

    suspend fun importRemoteM3u(
        name: String,
        url: String,
        epgUrl: String,
        userAgent: String,
        existingId: String? = null,
        onProgress: (ImportProgress) -> Unit,
    ): Result<Playlist> = withContext(Dispatchers.IO) {
        val onProgress = tracked(onProgress)
        clearSyncProgressWhenDone()
        val id = existingId ?: newId()
        cancellableRunCatching {
            onProgress(ImportProgress(ImportProgress.Stage.CONNECTING))
            val ua = userAgent.ifBlank { Playlist.DEFAULT_UA }
            val req = Request.Builder().url(url).header("User-Agent", ua).build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) error("401")
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("empty")
                var downloaded = 0
                val parsed = body.source().use { src ->
                    onProgress(ImportProgress(ImportProgress.Stage.DOWNLOADING, downloadedKb = 0))
                    M3uParser.parse(src, id, { n ->
                        downloaded = n
                        onProgress(ImportProgress(ImportProgress.Stage.PARSING, parsed = n, total = 0))
                    }, { isActive })
                }
                persist(
                    Playlist(
                        id = id,
                        name = name.ifBlank { hostOf(url) },
                        type = PlaylistType.M3U,
                        url = url,
                        epgUrl = epgUrl.ifBlank { parsed.headerEpgUrl },
                        userAgent = parsed.headerUserAgent.ifBlank { ua },
                        referrer = parsed.headerReferrer,
                    ),
                    parsed.toDomainChannels(),
                    parsed.toDomainVod(),
                    onProgress,
                    isNew = existingId == null,
                )
            }
        }.recoverCatching {
            if (it is CancellationException) {
                onProgress(ImportProgress(ImportProgress.Stage.ERROR, message = "Cancelled"))
                throw it
            }
            onProgress(
                ImportProgress(
                    ImportProgress.Stage.ERROR,
                    message = UserErrorPolicy.safeMessage(it, "Playlist import failed"),
                ),
            )
            mapError(it)
        }
    }

    suspend fun importLocalFile(
        name: String,
        uri: String,
        existingId: String? = null,
        onProgress: (ImportProgress) -> Unit,
    ): Result<Playlist> = withContext(Dispatchers.IO) {
        val onProgress = tracked(onProgress)
        clearSyncProgressWhenDone()
        val id = existingId ?: newId()
        cancellableRunCatching {
            onProgress(ImportProgress(ImportProgress.Stage.CONNECTING))
            val parsedUri = Uri.parse(uri)
            context.contentResolver.openInputStream(parsedUri)?.source()?.buffer().use { src ->
                if (src == null) error("Could not open file")
                onProgress(ImportProgress(ImportProgress.Stage.PARSING))
                val parsed = M3uParser.parse(src, id, { n ->
                    onProgress(ImportProgress(ImportProgress.Stage.PARSING, parsed = n))
                }, { isActive })
                persist(
                    Playlist(
                        id = id,
                        name = name.ifBlank { parsedUri.lastPathSegment ?: "File playlist" },
                        type = PlaylistType.FILE,
                        url = uri,
                        epgUrl = parsed.headerEpgUrl,
                        userAgent = parsed.headerUserAgent.ifBlank { Playlist.DEFAULT_UA },
                        referrer = parsed.headerReferrer,
                    ),
                    parsed.toDomainChannels(),
                    parsed.toDomainVod(),
                    onProgress,
                    isNew = existingId == null,
                )
            } ?: error("Could not open file")
        }.recoverCatching {
            if (it is CancellationException) {
                onProgress(ImportProgress(ImportProgress.Stage.ERROR, message = "Cancelled"))
                throw it
            }
            onProgress(
                ImportProgress(
                    ImportProgress.Stage.ERROR,
                    message = UserErrorPolicy.safeMessage(it, "Playlist import failed"),
                ),
            )
            mapError(it)
        }
    }

    suspend fun importXtream(
        name: String,
        portal: String,
        username: String,
        password: String,
        existingId: String? = null,
        onProgress: (ImportProgress) -> Unit,
        type: PlaylistType = PlaylistType.XTREAM,
    ): Result<Playlist> = withContext(Dispatchers.IO) {
        val onProgress = tracked(onProgress)
        clearSyncProgressWhenDone()
        val normalizedPortal = XtreamUrls.portalRoot(portal)
        val matching = if (existingId == null) {
            repo.playlists().first().filter {
                it.type.isXtreamLike &&
                    it.url.trim().trimEnd('/').equals(normalizedPortal, ignoreCase = true) &&
                    it.username == username
            }
        } else emptyList()
        val id = existingId ?: matching.firstOrNull()?.id ?: newId()
        cancellableRunCatching {
            onProgress(ImportProgress(ImportProgress.Stage.CONNECTING))
            val base = normalizedPortal
            val api = "$base/player_api.php"
            val auth = xtreamApi.authenticate(api, username, password)
            val status = auth.userInfo?.status.orEmpty()
            val ok = auth.userInfo?.auth == 1 || status.equals("Active", true)
            if (!ok && auth.userInfo != null) {
                error("invalid credentials")
            }
            val kinds = KindProgress(onProgress)
            kinds.update { copy(stage = ImportProgress.Stage.DOWNLOADING, message = "live") }
            val (categoryResults, streamResults) = coroutineScope {
                val liveCats = async { cancellableRunCatching { bounded(CATEGORY_TIMEOUT_MS) { xtreamApi.liveCategories(api, username, password) } } }
                val vodCats = async { cancellableRunCatching { bounded(CATEGORY_TIMEOUT_MS) { xtreamApi.vodCategories(api, username, password) } } }
                val seriesCats = async { cancellableRunCatching { bounded(CATEGORY_TIMEOUT_MS) { xtreamApi.seriesCategories(api, username, password) } } }
                val live = async {
                    cancellableRunCatching { bounded(CATALOG_TIMEOUT_MS) { xtreamApi.liveStreams(api, username, password) } }.also { result ->
                        result.getOrNull()?.let { rows ->
                            kinds.update {
                                copy(
                                    stage = ImportProgress.Stage.DOWNLOADING,
                                    message = "live",
                                    liveDone = rows.size,
                                    liveTotal = rows.size,
                                )
                            }
                        }
                    }
                }
                val vod = async {
                    cancellableRunCatching { bounded(CATALOG_TIMEOUT_MS) { xtreamApi.vodStreams(api, username, password) } }.also { result ->
                        result.getOrNull()?.let { rows ->
                            kinds.update {
                                copy(
                                    stage = ImportProgress.Stage.DOWNLOADING,
                                    message = "movies",
                                    moviesDone = rows.size,
                                    moviesTotal = rows.size,
                                )
                            }
                        }
                    }
                }
                val series = async {
                    cancellableRunCatching { bounded(CATALOG_TIMEOUT_MS) { xtreamApi.series(api, username, password) } }.also { result ->
                        result.getOrNull()?.let { rows ->
                            kinds.update {
                                copy(
                                    stage = ImportProgress.Stage.DOWNLOADING,
                                    message = "series",
                                    seriesDone = rows.size,
                                    seriesTotal = rows.size,
                                )
                            }
                        }
                    }
                }
                Triple(liveCats.await(), vodCats.await(), seriesCats.await()) to
                    Triple(live.await(), vod.await(), series.await())
            }
            val liveCats = categoryResults.first.getOrDefault(emptyList())
            val vodCats = categoryResults.second.getOrDefault(emptyList())
            val seriesCats = categoryResults.third.getOrDefault(emptyList())
            val liveMap = liveCats.associate { it.categoryId.orEmpty() to it.categoryName.orEmpty() }
            val vodMap = vodCats.associate { it.categoryId.orEmpty() to it.categoryName.orEmpty() }
            val serMap = seriesCats.associate { it.categoryId.orEmpty() to it.categoryName.orEmpty() }
            val liveOrder = liveCats.mapIndexed { index, category -> category.categoryId.orEmpty() to index }.toMap()
            val vodOrder = vodCats.mapIndexed { index, category -> category.categoryId.orEmpty() to index }.toMap()
            val seriesOrder = seriesCats.mapIndexed { index, category -> category.categoryId.orEmpty() to index }.toMap()

            val live = streamResults.first.getOrElse {
                if (it is CancellationException) throw it
                Timber.w(it, "live streams failed, trying m3u_plus fallback")
                return@cancellableRunCatching importM3uPlus(id, name, base, username, password, onProgress, type = type, isNew = existingId == null)
            }
            val moviesOk = streamResults.second.isSuccess
            val seriesOk = streamResults.third.isSuccess
            val vods = streamResults.second.getOrDefault(emptyList())
            val series = streamResults.third.getOrDefault(emptyList())
            // Success is authoritative even when the returned list is empty.
            // A transport/API failure keeps the complete last-known-good VOD catalog.
            val replaceVod = CatalogRefreshPolicy.shouldReplaceVod(moviesOk, seriesOk)
            if (!replaceVod) {
                Timber.w("Xtream VOD list failed (moviesOk=%s seriesOk=%s) — keeping last catalog", moviesOk, seriesOk)
            }
            kinds.update {
                copy(
                    stage = ImportProgress.Stage.PARSING,
                    parsed = live.size + vods.size + series.size,
                    total = live.size + vods.size + series.size,
                    liveDone = live.size,
                    liveTotal = live.size,
                    moviesDone = vods.size,
                    moviesTotal = vods.size,
                    seriesDone = series.size,
                    seriesTotal = series.size,
                )
            }

            val proto = auth.serverInfo?.server_protocol?.takeIf { it.isNotBlank() }
                ?: Uri.parse(base).scheme.orEmpty().ifBlank { "http" }
            val serverUrl = auth.serverInfo?.url.orEmpty().trim().trimEnd('/')
            val port = auth.serverInfo?.port ?: ""
            val serverUri = Uri.parse(
                if (serverUrl.startsWith("http://", true) || serverUrl.startsWith("https://", true)) serverUrl
                else "$proto://$serverUrl",
            )
            val host = serverUri.host.orEmpty().ifBlank { Uri.parse(base).host.orEmpty() }
            val root = when {
                host.isBlank() -> base
                port.isNotBlank() -> "$proto://$host:$port"
                serverUrl.isNotBlank() -> "$proto://$host"
                else -> base
            }

            val channels = live.mapIndexed { idx, s ->
                val sid = s.streamId?.toString().orEmpty()
                val title = s.name.orEmpty().ifBlank { "Channel ${s.num}" }
                Channel(
                    id = "$id:live:$sid",
                    playlistId = id,
                    number = s.num ?: (idx + 1),
                    name = title,
                    groupName = liveMap[s.categoryId.orEmpty()].orEmpty().ifBlank { "Live" },
                    logoUrl = s.streamIcon.orEmpty(),
                    logoText = logoInitials(title),
                    logoColor = colorFromName(title),
                    streamUrl = XtreamUrls.liveStored(root, sid),
                    epgId = s.epgChannelId.orEmpty(),
                    catchup = (s.tvArchive ?: 0) > 0,
                    catchupDays = s.tvArchiveDuration ?: 0,
                    userOrder = (liveOrder[s.categoryId.orEmpty()] ?: liveCats.size) * 1_000_000 + idx,
                    xtreamStreamId = sid,
                )
            }
            val vodItems = vods.sortedBy { vodOrder[it.categoryId.orEmpty()] ?: vodCats.size }.map { v ->
                val sid = v.streamId?.toString().orEmpty()
                val title = v.name.orEmpty()
                val ext = v.container?.ifBlank { "mp4" } ?: "mp4"
                VodItem(
                    id = "$id:vod:$sid",
                    playlistId = id,
                    kind = VodKind.MOVIE,
                    title = title,
                    year = ReleaseDates.yearOf(v.year),
                    rating = v.rating.orEmpty(),
                    durationMin = parseMinutes(v.duration),
                    genres = vodMap[v.categoryId.orEmpty()]?.trim()?.takeIf { it.isNotBlank() }?.let { listOf(it) }.orEmpty(),
                    posterUrl = v.streamIcon.orEmpty(),
                    description = v.plot.orEmpty(),
                    director = v.director.orEmpty(),
                    streamUrl = XtreamUrls.movieStored(root, sid, ext),
                    xtreamId = sid,
                    addedMs = ArtworkTitle.parseProviderTimestamp(v.added),
                    releaseMs = ReleaseDates.first(v.releasedate, v.releaseDate, v.year),
                    metadataGenres = GenreSimilarity.parse(v.genre),
                )
            } + series.sortedBy { seriesOrder[it.categoryId.orEmpty()] ?: seriesCats.size }.map { s ->
                val sid = s.seriesId?.toString().orEmpty()
                VodItem(
                    id = "$id:series:$sid",
                    playlistId = id,
                    kind = VodKind.SERIES,
                    title = s.name.orEmpty(),
                    year = ReleaseDates.yearOf(s.year),
                    rating = s.rating.orEmpty(),
                    genres = serMap[s.categoryId.orEmpty()]?.let { listOf(it) }.orEmpty(),
                    posterUrl = s.cover.orEmpty(),
                    backdropUrl = s.backdrop_path?.firstOrNull().orEmpty(),
                    description = s.plot.orEmpty(),
                    cast = s.cast.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
                    director = s.director.orEmpty(),
                    xtreamId = sid,
                    addedMs = ArtworkTitle.parseProviderTimestamp(s.added)
                        .takeIf { it > 0 }
                        ?: ArtworkTitle.parseProviderTimestamp(s.lastModified),
                    releaseMs = ReleaseDates.first(s.releasedate, s.releaseDate, s.year),
                    metadataGenres = GenreSimilarity.parse(s.genre),
                )
            }
            persist(
                Playlist(
                    id = id,
                    name = name.ifBlank { username },
                    type = type,
                    url = base,
                    username = username,
                    resolvedPassword = "",
                    // Xtream-compatible servers normally expose the complete
                    // guide in one request. Persisting it also lets WorkManager
                    // refresh EPG later without issuing a request per channel.
                    epgUrl = XtreamUrls.xmltvStored(base),
                    userAgent = Playlist.DEFAULT_UA,
                ),
                channels,
                vodItems,
                onProgress,
                password,
                replaceVod = replaceVod,
                isNew = existingId == null,
            ).also {
                providerAccounts.rememberReportedLimit(id, auth)
                matching.drop(1).forEach { duplicate -> repo.deletePlaylist(duplicate.id) }
                // Refresh of an existing source: re-read episodes only for followed series whose
                // last_modified moved (at most 10, never while a stream is playing).
                if (existingId != null && seriesOk) {
                    val stamps = series.mapNotNull { s ->
                        val sid = s.seriesId?.toString().orEmpty()
                        val stamp = ArtworkTitle.parseProviderTimestamp(s.lastModified)
                        if (sid.isBlank() || stamp <= 0) null else "$id:series:$sid" to stamp
                    }.toMap()
                    newEpisodes.afterImport(id, base, username, password, stamps)
                }
            }
        }.recoverCatching {
            if (it is CancellationException) {
                onProgress(ImportProgress(ImportProgress.Stage.ERROR, message = "Cancelled"))
                throw it
            }
            onProgress(
                ImportProgress(
                    ImportProgress.Stage.ERROR,
                    message = UserErrorPolicy.safeMessage(it, "Playlist import failed"),
                ),
            )
            mapError(it)
        }
    }

    private suspend fun kotlinx.coroutines.CoroutineScope.importM3uPlus(
        id: String,
        name: String,
        base: String,
        user: String,
        pass: String,
        onProgress: (ImportProgress) -> Unit,
        type: PlaylistType = PlaylistType.XTREAM,
        isNew: Boolean = false,
    ): Playlist {
        val url = XtreamM3uUrl.build(base, user, pass)
        val req = Request.Builder().url(url).build()
        return client.newCall(req).execute().use { resp ->
            if (resp.code == 401) error("401")
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body ?: error("empty response")
            val parsed = M3uParser.parse(body.source(), id, { n ->
                onProgress(ImportProgress(ImportProgress.Stage.PARSING, parsed = n))
                }, { isActive })
            persist(
                Playlist(
                    id = id,
                    name = name,
                    type = type,
                    url = base,
                    username = user,
                    epgUrl = XtreamUrls.xmltvStored(base),
                ),
                parsed.toDomainChannels(),
                parsed.toDomainVod(),
                onProgress,
                pass,
                isNew = isNew,
            )
        }
    }

    suspend fun import1Stream(
        name: String,
        portal: String,
        username: String,
        password: String,
        existingId: String? = null,
        onProgress: (ImportProgress) -> Unit,
    ): Result<Playlist> = withContext(Dispatchers.IO) {
        importXtream(name, portal, username, password, existingId, onProgress, type = PlaylistType.ONE_STREAM)
    }

    suspend fun importStalker(
        name: String,
        portal: String,
        macAddress: String,
        existingId: String? = null,
        onProgress: (ImportProgress) -> Unit,
    ): Result<Playlist> = withContext(Dispatchers.IO) {
        val onProgress = tracked(onProgress)
        clearSyncProgressWhenDone()
        val endpoint = StalkerPortalClient.resolvePortalEndpoint(portal)
        val mac = StalkerPortalClient.normalizeMac(macAddress)
        val id = existingId ?: newId()
        cancellableRunCatching {
            onProgress(ImportProgress(ImportProgress.Stage.CONNECTING))
            val session = stalkerClient.authenticate(endpoint, mac).getOrThrow()
            onProgress(ImportProgress(ImportProgress.Stage.DOWNLOADING))
            val genres = stalkerClient.getGenres(session)
            val genreMap = genres.associate { it.id to it.title }
            onProgress(ImportProgress(ImportProgress.Stage.PARSING))
            val stalkerChannels = stalkerClient.getAllChannels(session)
            if (stalkerChannels.isEmpty()) {
                error("No channels found in Stalker portal")
            }
            val channels = stalkerChannels.mapIndexed { index, sc ->
                val streamUrl = StalkerPortalClient.extractStreamUrlFromCmd(sc.cmd.orEmpty())
                val title = sc.name.ifBlank { "Channel ${index + 1}" }
                Channel(
                    id = "$id:stk:${sc.id}",
                    playlistId = id,
                    number = sc.number?.toIntOrNull() ?: (index + 1),
                    name = title,
                    groupName = genreMap[sc.tvGenreId.orEmpty()].orEmpty().ifBlank { "General" },
                    logoUrl = sc.logo.orEmpty(),
                    logoText = logoInitials(title),
                    logoColor = colorFromName(title),
                    streamUrl = streamUrl,
                    epgId = "",
                    catchup = false, // Stalker archive URLs are not yet implemented; enabled only when create_link archive cmd is supported
                    userOrder = index,
                )
            }
            vault.putMac(id, mac)
            persist(
                Playlist(
                    id = id,
                    name = name.ifBlank { hostOf(endpoint) },
                    type = PlaylistType.STALKER,
                    url = endpoint,
                    username = "",
                    resolvedMac = mac,
                ),
                channels,
                emptyList(),
                onProgress,
                isNew = existingId == null,
            )
        }.recoverCatching {
            if (it is CancellationException) {
                onProgress(ImportProgress(ImportProgress.Stage.ERROR, message = "Cancelled"))
                throw it
            }
            onProgress(
                ImportProgress(
                    ImportProgress.Stage.ERROR,
                    message = UserErrorPolicy.safeMessage(it, "Stalker import failed"),
                ),
            )
            mapError(it)
        }
    }

    suspend fun refresh(playlist: Playlist, onProgress: (ImportProgress) -> Unit = {}): Result<Playlist> {
        return when (playlist.type) {
            PlaylistType.M3U -> importRemoteM3u(
                playlist.name, playlist.url, playlist.epgUrl, playlist.userAgent,
                existingId = playlist.id, onProgress = onProgress,
            )
            PlaylistType.FILE -> importLocalFile(
                playlist.name, playlist.url, existingId = playlist.id, onProgress = onProgress,
            )
            PlaylistType.XTREAM -> {
                val pass = repo.resolvedPassword(playlist)
                importXtream(
                    playlist.name, playlist.url, playlist.username, pass,
                    existingId = playlist.id, onProgress = onProgress,
                )
            }
            PlaylistType.ONE_STREAM -> {
                val pass = repo.resolvedPassword(playlist)
                import1Stream(
                    playlist.name, playlist.url, playlist.username, pass,
                    existingId = playlist.id, onProgress = onProgress,
                )
            }
            PlaylistType.STALKER -> {
                val mac = repo.resolvedMac(playlist)
                importStalker(
                    playlist.name, playlist.url, mac,
                    existingId = playlist.id, onProgress = onProgress,
                )
            }
        }
    }

    private suspend fun persist(
        playlist: Playlist,
        channels: List<Channel>,
        vod: List<VodItem>,
        onProgress: (ImportProgress) -> Unit,
        password: String = "",
        episodes: List<Episode> = emptyList(),
        replaceVod: Boolean = true,
        isNew: Boolean = false,
    ): Playlist {
        if (channels.isEmpty() && vod.isEmpty()) error("empty playlist")
        val unique = channels.distinctBy { it.streamUrl + "|" + it.name }
        val movieTotal = vod.count { it.kind == VodKind.MOVIE }
        val seriesTotal = vod.count { it.kind == VodKind.SERIES }
        onProgress(
            ImportProgress(
                ImportProgress.Stage.SAVING,
                parsed = unique.size + vod.size,
                total = unique.size + vod.size,
                liveDone = 0,
                liveTotal = unique.size,
                moviesDone = 0,
                moviesTotal = movieTotal,
                seriesDone = 0,
                seriesTotal = seriesTotal,
            ),
        )
        repo.saveImported(playlist, unique, vod, episodes, password, replaceVod, isNew) { live, movies, series, liveT, movieT, seriesT ->
            onProgress(
                ImportProgress(
                    ImportProgress.Stage.SAVING,
                    parsed = live + movies + series,
                    total = liveT + movieT + seriesT,
                    liveDone = live,
                    liveTotal = liveT,
                    moviesDone = movies,
                    moviesTotal = movieT,
                    seriesDone = series,
                    seriesTotal = seriesT,
                ),
            )
        }
        onProgress(
            ImportProgress(
                ImportProgress.Stage.DONE,
                parsed = unique.size + vod.size,
                total = unique.size + vod.size,
                liveDone = unique.size,
                liveTotal = unique.size,
                moviesDone = movieTotal,
                moviesTotal = movieTotal,
                seriesDone = seriesTotal,
                seriesTotal = seriesTotal,
                message = if (!replaceVod) "Movies/series kept (provider list failed)" else "",
            ),
        )
        // The saved catalog is usable immediately. XMLTV parsing can be much
        // slower than the channel import and must not hold the UI on "Saving".
        val fetchEpgUrl = XtreamUrls.playableEpgUrl(playlist, password).ifBlank { playlist.epgUrl }
        if (fetchEpgUrl.isNotBlank() && settings.settings.value.updateEpgOnPlaylistChange) {
            val shiftHours = settings.settings.value.epgTimeShiftHours
            val epgJob = backgroundScope.launch {
                try {
                    if (gate.isDeleting(playlist.id)) return@launch
                    val xmltv = epg.ingestUrl(playlist.id, fetchEpgUrl, shiftHours)
                    xmltv.onFailure { failure ->
                        if (failure is CancellationException || gate.isDeleting(playlist.id)) return@onFailure
                        Timber.w(failure, "XMLTV background ingest failed")
                        if (playlist.type.isXtreamLike && password.isNotBlank()) {
                            val api = "${playlist.url.trimEnd('/')}/player_api.php"
                            val favoriteIds = cancellableRunCatching {
                                repo.favoriteIdsIncludingHidden(playlist.id).toSet()
                            }.getOrDefault(emptySet())
                            cancellableRunCatching {
                                ingestXtreamEpg(api, playlist.username, password, unique, favoriteIds)
                            }.onFailure { Timber.w(it, "Xtream short EPG fallback failed") }
                        }
                    }
                } finally {
                    val activeJob = coroutineContext[Job]
                    if (activeJob != null && epgJobs[playlist.id] === activeJob) {
                        epgJobs.remove(playlist.id)
                    }
                }
            }
            epgJobs.put(playlist.id, epgJob)?.cancel()
        }
        return playlist
    }

    private fun mapError(t: Throwable): Playlist {
        Timber.e(t, "import failed")
        throw ImportException(UserErrorPolicy.classify(t).code, t)
    }

    private fun hostOf(url: String): String = runCatching { Uri.parse(url).host ?: url }.getOrDefault(url)

    private fun parseMinutes(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        val parts = raw.split(':')
        return when (parts.size) {
            3 -> parts[0].toIntOrNull()?.times(60)?.plus(parts[1].toIntOrNull() ?: 0) ?: 0
            2 -> parts[0].toIntOrNull() ?: 0
            else -> raw.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    internal suspend fun ingestXtreamEpg(
        api: String,
        username: String,
        password: String,
        channels: List<Channel>,
        favoriteIds: Set<String> = emptySet(),
    ) {
        val prioritized = XtreamEpgFallbackPolicy.prioritizeChannels(channels, favoriteIds)
        if (prioritized.isEmpty()) return
        val permits = Semaphore(XtreamEpgFallbackPolicy.MAX_CONCURRENCY)
        val consecutiveFailures = AtomicInteger(0)
        val circuitTripped = AtomicBoolean(false)

        for (chunk in prioritized.chunked(XtreamEpgFallbackPolicy.CHUNK_SIZE)) {
            if (circuitTripped.get()) break
            val chunkPrograms = coroutineScope {
                chunk.map { channel ->
                    async(Dispatchers.IO) {
                        permits.withPermit {
                            if (circuitTripped.get()) return@withPermit emptyList()
                            val sid = channel.xtreamStreamId.takeIf { it.isNotBlank() } ?: return@withPermit emptyList()
                            val response = cancellableRunCatching {
                                xtreamApi.simpleEpg(api, username, password, streamId = sid)
                            }.getOrElse {
                                if (circuitTripped.get()) return@withPermit emptyList()
                                cancellableRunCatching {
                                    xtreamApi.shortEpg(api, username, password, streamId = sid)
                                }.getOrNull() ?: run {
                                    if (consecutiveFailures.incrementAndGet() >= XtreamEpgFallbackPolicy.CIRCUIT_BREAKER_CONSECUTIVE_FAILURES) {
                                        circuitTripped.set(true)
                                    }
                                    return@withPermit emptyList()
                                }
                            }
                            consecutiveFailures.set(0)
                            response.listings.orEmpty().mapNotNull { listing ->
                                val start = XtreamEpgTime.parse(listing.startTs, listing.start)
                                val end = XtreamEpgTime.parse(listing.stopTs, listing.end ?: listing.stop)
                                if (start <= 0L || end <= start) return@mapNotNull null
                                Program(
                                    id = "xtream:${channel.id}:$start",
                                    channelId = channel.id,
                                    title = decodeXtreamText(listing.title).ifBlank { "Programme" },
                                    description = decodeXtreamText(listing.description),
                                    startMs = start,
                                    endMs = end,
                                    catchup = channel.catchup && end < System.currentTimeMillis(),
                                )
                            }
                        }
                    }
                }.awaitAll().flatten()
            }
            if (chunkPrograms.isNotEmpty()) {
                epg.ingestPrograms(chunkPrograms)
            }
        }
    }

    private fun decodeXtreamText(value: String?): String {
        val raw = value.orEmpty()
        if (raw.isBlank()) return ""
        return runCatching {
            val decoded = android.util.Base64.decode(raw, android.util.Base64.DEFAULT).decodeToString()
            decoded.takeIf { it.all { c -> !c.isISOControl() || c == '\n' || c == '\r' || c == '\t' } } ?: raw
        }.getOrDefault(raw)
    }
}

internal object XtreamEpgFallbackPolicy {
    const val MAX_FALLBACK_CHANNELS = 100
    const val MAX_CONCURRENCY = 4
    const val CHUNK_SIZE = 25
    const val CIRCUIT_BREAKER_CONSECUTIVE_FAILURES = 8

    fun prioritizeChannels(
        channels: List<Channel>,
        favoriteIds: Set<String> = emptySet(),
        maxChannels: Int = MAX_FALLBACK_CHANNELS,
    ): List<Channel> {
        if (maxChannels <= 0 || channels.isEmpty()) return emptyList()
        return channels
            .asSequence()
            .filter { it.xtreamStreamId.isNotBlank() }
            .sortedByDescending { it.favorite || it.id in favoriteIds }
            .take(maxChannels)
            .toList()
    }
}

class ImportException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Deadline for one Xtream category list request. */
private const val CATEGORY_TIMEOUT_MS = 60_000L

/** Deadline for one Xtream stream list (live / movies / series); large catalogs are tens of MB. */
private const val CATALOG_TIMEOUT_MS = 5 * 60_000L

/**
 * The Xtream `get.php` M3U fallback address. Username and password are query-encoded: a password
 * with `&`, `#`, `+`, `%` or a space would otherwise cut the query short or change its meaning.
 */
internal object XtreamM3uUrl {
    fun build(base: String, user: String, pass: String): String {
        val parsed = "$base/get.php".toHttpUrlOrNull()
            ?: return "$base/get.php?username=$user&password=$pass&type=m3u_plus&output=ts"
        return parsed.newBuilder()
            .addQueryParameter("username", user)
            .addQueryParameter("password", pass)
            .addQueryParameter("type", "m3u_plus")
            .addQueryParameter("output", "ts")
            .build()
            .toString()
    }
}
