package com.nova.iptv.data.epg

import android.content.Context
import android.net.Uri
import androidx.sqlite.db.SimpleSQLiteQuery
import com.nova.iptv.core.util.ParentalSearchPolicy
import com.nova.iptv.core.util.SqlLike
import com.nova.iptv.core.util.cancellableRunCatching
import com.nova.iptv.core.util.newId
import com.nova.iptv.data.local.DatabaseMaintenance
import com.nova.iptv.data.local.FtsSearchQuery
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.local.entity.DiagnosticsEntity
import com.nova.iptv.data.local.entity.EpgSourceEntity
import com.nova.iptv.data.local.entity.ProgramEntity
import com.nova.iptv.data.local.entity.XmltvChannelEntity
import com.nova.iptv.data.playlist.XtreamUrls
import com.nova.iptv.data.recordings.RecordingRepository
import com.nova.iptv.domain.model.BrowsingScopeId
import com.nova.iptv.domain.model.EpgSource
import com.nova.iptv.domain.model.NowNext
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.Program
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

import com.nova.iptv.domain.contract.EpgCatalog

interface EpgRepository : EpgCatalog {
    override suspend fun nowAndNext(channelId: String, nowMs: Long): NowNext
    override suspend fun programsFor(channelId: String, fromMs: Long, toMs: Long): List<Program>
    override fun observeGuideWindow(
        playlistId: String,
        group: String,
        favoritesOnly: Boolean,
        fromMs: Long,
        toMs: Long,
    ): Flow<List<Program>>
    override suspend fun searchTitles(query: String, fromMs: Long, toMs: Long): List<Program>
    override suspend fun ingestUrl(playlistId: String, url: String, timeShiftHours: Int, sourceName: String): Result<Int>
    override suspend fun ingestPrograms(programs: List<Program>): Int
    override suspend fun autoMatch(playlistId: String): Int
    override suspend fun assignEpg(channelId: String, xmltvId: String)
    override suspend fun searchXmltvNames(query: String): List<Pair<String, String>>
    override fun sources(playlistId: String): Flow<List<EpgSource>>
    override suspend fun upsertSource(source: EpgSource)
    override suspend fun deleteSource(id: String)
    override suspend fun prune(pastDays: Int): Int
    override suspend fun lastIngestDurationMs(): Long
    override suspend fun lastIngestAtMs(): Long
    override suspend fun programById(id: String): Program?
    override suspend fun clearCache()
}

@Singleton
class EpgRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: NovaDatabase,
    private val client: OkHttpClient,
    private val matcher: EpgMatcher,
    private val settings: SettingsRepository,
    private val recordings: RecordingRepository,
    private val maintenance: DatabaseMaintenance = DatabaseMaintenance(db),
) : EpgRepository {
    private val ingestMutex = Mutex()

    private sealed interface IngestBatch {
        data class Channels(val rows: List<XmltvChannel>) : IngestBatch
        data class Programmes(val rows: List<RawProgramme>) : IngestBatch
    }

    override suspend fun nowAndNext(channelId: String, nowMs: Long): NowNext {
        val now = db.programs().now(channelId, nowMs)?.toModel()
        val next = db.programs().next(channelId, nowMs)?.toModel()
        return NowNext(now, next)
    }

    override suspend fun programsFor(channelId: String, fromMs: Long, toMs: Long): List<Program> =
        db.programs().overlapping(channelId, fromMs, toMs).map { it.toModel() }

    override fun observeGuideWindow(
        playlistId: String,
        group: String,
        favoritesOnly: Boolean,
        fromMs: Long,
        toMs: Long,
    ): Flow<List<Program>> = db.programs()
        .observeGuideWindow(playlistId, group, favoritesOnly, fromMs, toMs)
        .map { rows -> rows.map { it.toModel() } }

    override fun observeGuideWindowForChannels(
        playlistId: String,
        channelIds: List<String>,
        fromMs: Long,
        toMs: Long,
    ): Flow<List<Program>> {
        if (channelIds.isEmpty()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val bounded = if (channelIds.size <= 450) channelIds else channelIds.take(450)
        return db.programs()
            .observeGuideWindowForChannels(bounded, fromMs, toMs)
            .map { rows -> rows.map { it.toModel() } }
    }

    override fun observeGuideMatchedChannelCount(
        playlistId: String,
        group: String,
        favoritesOnly: Boolean,
        fromMs: Long,
        toMs: Long,
    ): Flow<Int> = db.programs()
        .observeGuideMatchedChannelCount(playlistId, group, favoritesOnly, fromMs, toMs)

    override suspend fun searchTitles(query: String, fromMs: Long, toMs: Long): List<Program> {
        val fts = FtsSearchQuery.prefix(query)
        if (fts.isBlank()) return emptyList()
        val s = settings.settings.value
        val enabledIds = db.playlists().enabledIds()
        if (enabledIds.isEmpty()) return emptyList()
        val activeScope = s.lastPlaylistId
        val scopeIds = when {
            activeScope.isBlank() || activeScope == "all" -> enabledIds
            else -> {
                val libraryId = BrowsingScopeId.libraryId(activeScope)
                val resolved = if (libraryId != null) {
                    db.playlistLibraries().enabledSourceIds(libraryId)
                } else {
                    enabledIds.filter { it == activeScope }
                }
                resolved.ifEmpty { enabledIds }
            }
        }
        val (parentalSql, parentalArgs) = ParentalSearchPolicy.channelWhereClause(
            parentalEnabled = s.parentalEnabled,
            lockedGroups = s.lockedGroups,
        )
        val scopePlaceholders = scopeIds.joinToString(",") { "?" }
        val sql = """
            SELECT p.* FROM programs p
            INNER JOIN channels c ON c.id = p.channelId
            LEFT JOIN channel_overrides o ON o.channelId = c.id
            WHERE p.pk IN (SELECT rowid FROM program_fts WHERE title MATCH ?)
              AND c.playlistId IN ($scopePlaceholders)
              AND c.hidden = 0
              AND p.startMs < ? AND p.endMs > ?$parentalSql
            LIMIT ?
        """.trimIndent()
        val args = buildList<Any> {
            add(fts)
            addAll(scopeIds)
            add(toMs)
            add(fromMs)
            addAll(parentalArgs)
            add(40)
        }
        return db.programs().searchTitlesRaw(SimpleSQLiteQuery(sql, args.toTypedArray())).map { it.toModel() }
    }

    override suspend fun ingestUrl(
        playlistId: String,
        url: String,
        timeShiftHours: Int,
        sourceName: String,
    ): Result<Int> = withContext(Dispatchers.IO) {
        ingestMutex.withLock {
            val started = System.currentTimeMillis()
            cancellableRunCatching {
                // Hash the canonical redacted URL so authenticated fetches, refreshes,
                // password rotations, and playlist deletion all resolve to the same sourceId.
                val sourceId = sourceStorageId(playlistId, url)
                val syncToken = newId()
                val channels = db.channels().byPlaylist(playlistId)
                val idMap = HashMap<String, MutableList<String>>()
                channels.forEach { ch ->
                    if (ch.epgId.isNotBlank()) {
                        idMap.getOrPut(ch.epgId.lowercase()) { mutableListOf() }.add(ch.id)
                    }
                }
                val parseAndStore: suspend (java.io.InputStream) -> Int = { input ->
                    var inserted = 0
                    coroutineScope {
                        // SAX callbacks cannot suspend. A small bounded channel gives
                        // the parser backpressure while a separate IO coroutine writes
                        // Room batches, without nesting runBlocking inside callbacks.
                        val batches = Channel<IngestBatch>(capacity = 4)
                        val writer = async(Dispatchers.IO) {
                            for (batch in batches) when (batch) {
                                is IngestBatch.Channels -> {
                                    val xml = batch.rows
                                    db.xmltvChannels().deleteBySource(sourceId)
                                    xml.chunked(500).forEach { chunk ->
                                        db.xmltvChannels().upsertAll(
                                            chunk.flatMap { xc ->
                                                xc.displayNames.ifEmpty { listOf(xc.id) }.map { name ->
                                                    XmltvChannelEntity(
                                                        xmltvId = xc.id,
                                                        displayName = name,
                                                        iconUrl = xc.icon,
                                                        sourceId = sourceId,
                                                    )
                                                }
                                            },
                                        )
                                    }
                                    val matches = matcher.match(
                                        channels.map { it.toModel() },
                                        xml,
                                        settings.settings.value.nameStripTokens,
                                    )
                                    matches.forEach { match ->
                                        idMap.getOrPut(match.xmltvId.lowercase()) { mutableListOf() }.add(match.channelId)
                                        if (match.method != MatchResult.Method.EXACT_ID) {
                                            db.channels().setEpgId(match.channelId, match.xmltvId)
                                        }
                                    }
                                }
                                is IngestBatch.Programmes -> {
                                    val rows = batch.rows.flatMap { programme ->
                                        val targetChannelIds = idMap[programme.channelId.lowercase()] ?: return@flatMap emptyList()
                                        targetChannelIds.distinct().map { channelId ->
                                            ProgramEntity(
                                                id = "xmltv:$sourceId:$channelId:${programme.startMs}",
                                                channelId = channelId,
                                                title = programme.title,
                                                description = programme.description,
                                                category = programme.category,
                                                startMs = programme.startMs,
                                                endMs = programme.endMs,
                                                catchup = false,
                                                sourceId = sourceId,
                                                syncToken = syncToken,
                                                subTitle = programme.subTitle,
                                                episode = programme.episode,
                                                rating = programme.rating,
                                                categoriesCsv = programme.categories.joinToString("\u001F").ifBlank { programme.category },
                                            )
                                        }
                                    }
                                    if (rows.isNotEmpty()) db.programs().upsertAll(rows)
                                    inserted += rows.size
                                }
                            }
                        }
                        writer.invokeOnCompletion { error -> if (error != null) batches.close(error) }
                        try {
                            XmltvParser.parse(
                                input = input,
                                timeShiftHours = timeShiftHours,
                                urlHint = url,
                                collectProgrammes = false,
                                onYield = { if (!isActive) throw kotlinx.coroutines.CancellationException() },
                                onChannelsReady = { xml -> batches.trySendBlocking(IngestBatch.Channels(xml)).getOrThrow() },
                                onProgrammeBatch = { batch -> batches.trySendBlocking(IngestBatch.Programmes(batch)).getOrThrow() },
                            )
                        } finally {
                            batches.close()
                        }
                        writer.await()
                    }
                    inserted
                }

                val uri = Uri.parse(url)
                val inserted = when (uri.scheme?.lowercase()) {
                    "content" -> context.contentResolver.openInputStream(uri)?.let { input ->
                        input.use { parseAndStore(it) }
                    } ?: error("Cannot open the selected XMLTV file")
                    "file" -> java.io.FileInputStream(uri.path ?: error("Invalid XMLTV file path")).use {
                        parseAndStore(it)
                    }
                    else -> {
                        val req = Request.Builder().url(url).header("User-Agent", Playlist.DEFAULT_UA).build()
                        client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("EPG HTTP ${resp.code}")
                            val body = resp.body ?: error("empty EPG body")
                            parseAndStore(body.byteStream())
                        }
                    }
                }
                // Only a fully parsed feed may retire its previous future rows.
                // Failed imports never reach this point, preserving the last cache.
                db.programs().deleteStaleFutureForSource(
                    sourceId = sourceId,
                    syncToken = syncToken,
                    fromMs = System.currentTimeMillis(),
                )
                val past = settings.settings.value.epgPastDays
                prune(past)
                // Each import replaces every programme; without a merge the search index keeps the
                // old entries and grew to hundreds of MB on long-lived installs.
                cancellableRunCatching { maintenance.afterGuideIngest() }
                    .onFailure { Timber.w(it, "Guide index maintenance failed") }
                db.diagnostics().upsert(
                    DiagnosticsEntity(
                        lastEpgDurationMs = System.currentTimeMillis() - started,
                        lastEpgAt = System.currentTimeMillis(),
                        lastPlaylistSize = channels.size,
                    ),
                )
                cancellableRunCatching { recordings.reconcileSeriesRules() }
                    .onFailure { Timber.w(it, "Unable to match series recording rules after EPG ingest") }
                inserted
            }.onFailure { Timber.e(it, "EPG ingest failed for %s", XtreamUrls.logSafe(url)) }
        }
    }

    override suspend fun ingestPrograms(programs: List<Program>): Int = withContext(Dispatchers.IO) {
        programs.chunked(500).forEach { chunk ->
            db.programs().upsertAll(chunk.map { ProgramEntity.from(it) })
            yield()
        }
        cancellableRunCatching { recordings.reconcileSeriesRules() }
            .onFailure { Timber.w(it, "Unable to match series recording rules after programme ingest") }
        programs.size
    }

    override suspend fun autoMatch(playlistId: String): Int {
        val channels = db.channels().byPlaylist(playlistId).map { it.toModel() }
        val all = db.xmltvChannels().listAll()
            .groupBy { it.xmltvId }
            .map { (id, rows) -> XmltvChannel(id, rows.map { it.displayName }, rows.first().iconUrl) }
        val matches = matcher.match(channels, all, settings.settings.value.nameStripTokens)
        matches.forEach { db.channels().setEpgId(it.channelId, it.xmltvId) }
        return matches.size
    }

    override suspend fun assignEpg(channelId: String, xmltvId: String) {
        db.channels().setEpgId(channelId, xmltvId)
    }

    override suspend fun searchXmltvNames(query: String): List<Pair<String, String>> =
        db.xmltvChannels().search(SqlLike.contains(query))
            .map { it.xmltvId to it.displayName }
            .distinct()

    override fun sources(playlistId: String): Flow<List<EpgSource>> =
        db.epgSources().observe(playlistId).map { list ->
            list.map { EpgSource(it.id, it.playlistId, it.url, it.enabled, it.timeShiftHours, it.name) }
        }

    override suspend fun upsertSource(source: EpgSource) {
        db.epgSources().upsert(
            EpgSourceEntity(
                id = source.id.ifBlank { newId() },
                playlistId = source.playlistId,
                url = source.url,
                enabled = source.enabled,
                timeShiftHours = source.timeShiftHours,
                name = source.name,
            ),
        )
    }

    override suspend fun deleteSource(id: String) = withContext(Dispatchers.IO) {
        db.epgSources().byId(id)?.let { source ->
            val canonicalId = sourceStorageId(source.playlistId, source.url)
            val legacyRawId = "${source.playlistId}\u0000${source.url}".hashCode().toString()
            setOf(canonicalId, legacyRawId).forEach { sid ->
                db.programs().deleteBySource(sid)
                db.xmltvChannels().deleteBySource(sid)
            }
        }
        db.epgSources().delete(id)
    }

    override suspend fun prune(pastDays: Int): Int {
        val cutoff = System.currentTimeMillis() - pastDays * 24L * 3600_000L
        // DELETE is incremental and keeps Room responsive. VACUUM rewrites and
        // exclusively locks the entire (often 100+ MB) guide database, which can
        // freeze Live TV and Guide navigation during every background refresh.
        return db.programs().pruneBefore(cutoff)
    }

    override suspend fun lastIngestDurationMs(): Long = db.diagnostics().get()?.lastEpgDurationMs ?: 0L

    override suspend fun lastIngestAtMs(): Long = db.diagnostics().get()?.lastEpgAt ?: 0L

    override suspend fun programById(id: String): Program? = db.programs().byId(id)?.toModel()

    override suspend fun clearCache() {
        db.programs().deleteAll()
        db.xmltvChannels().deleteAll()
    }

    private fun sourceStorageId(playlistId: String, url: String): String =
        "$playlistId\u0000${XtreamUrls.canonicalEpgUrl(url)}".hashCode().toString()
}

class FakeEpgRepository : EpgRepository {
    private val programs = MutableStateFlow<List<Program>>(emptyList())
    private val src = MutableStateFlow<List<EpgSource>>(emptyList())
    override suspend fun nowAndNext(channelId: String, nowMs: Long): NowNext {
        val list = programs.value.filter { it.channelId == channelId }.sortedBy { it.startMs }
        return NowNext(list.firstOrNull { it.isNow(nowMs) }, list.firstOrNull { it.startMs > nowMs })
    }

    override suspend fun programsFor(channelId: String, fromMs: Long, toMs: Long) =
        programs.value.filter { it.channelId == channelId && it.startMs < toMs && it.endMs > fromMs }

    override fun observeGuideWindow(
        playlistId: String,
        group: String,
        favoritesOnly: Boolean,
        fromMs: Long,
        toMs: Long,
    ): Flow<List<Program>> = programs.map { list ->
        list.filter { it.startMs < toMs && it.endMs > fromMs }
    }

    override suspend fun searchTitles(query: String, fromMs: Long, toMs: Long) =
        programs.value.filter { it.title.contains(query, true) }

    override suspend fun ingestUrl(playlistId: String, url: String, timeShiftHours: Int, sourceName: String) =
        Result.success(programs.value.size)

    override suspend fun ingestPrograms(programs: List<Program>): Int {
        this.programs.value = (this.programs.value + programs).distinctBy { it.id }
        return programs.size
    }
    override suspend fun autoMatch(playlistId: String) = 0
    override suspend fun assignEpg(channelId: String, xmltvId: String) = Unit
    override suspend fun searchXmltvNames(query: String) = emptyList<Pair<String, String>>()
    override fun sources(playlistId: String) = src
    override suspend fun upsertSource(source: EpgSource) {
        src.value = src.value.filterNot { it.id == source.id } + source
    }
    override suspend fun deleteSource(id: String) {
        src.value = src.value.filterNot { it.id == id }
    }
    override suspend fun prune(pastDays: Int) = 0
    override suspend fun lastIngestDurationMs() = 0L
    override suspend fun lastIngestAtMs() = 0L
    override suspend fun programById(id: String) = programs.value.firstOrNull { it.id == id }
    override suspend fun clearCache() { programs.value = emptyList() }
}
