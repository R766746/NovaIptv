package com.nova.iptv.domain.contract

import com.nova.iptv.domain.model.EpgSource
import com.nova.iptv.domain.model.NowNext
import com.nova.iptv.domain.model.Program
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface EpgCatalog {
    suspend fun nowAndNext(channelId: String, nowMs: Long = System.currentTimeMillis()): NowNext
    suspend fun programsFor(channelId: String, fromMs: Long, toMs: Long): List<Program>
    fun observeGuideWindow(
        playlistId: String,
        group: String,
        favoritesOnly: Boolean,
        fromMs: Long,
        toMs: Long,
    ): Flow<List<Program>>
    fun observeGuideWindowForChannels(
        playlistId: String,
        channelIds: List<String>,
        fromMs: Long,
        toMs: Long,
    ): Flow<List<Program>> {
        val idSet = channelIds.toHashSet()
        return observeGuideWindow(playlistId, "", false, fromMs, toMs).map { list ->
            list.filter { it.channelId in idSet }
        }
    }
    fun observeGuideMatchedChannelCount(
        playlistId: String,
        group: String,
        favoritesOnly: Boolean,
        fromMs: Long,
        toMs: Long,
    ): Flow<Int>? = null
    suspend fun searchTitles(query: String, fromMs: Long, toMs: Long): List<Program>
    suspend fun ingestUrl(playlistId: String, url: String, timeShiftHours: Int, sourceName: String = ""): Result<Int>
    suspend fun ingestPrograms(programs: List<Program>): Int
    suspend fun autoMatch(playlistId: String): Int
    suspend fun assignEpg(channelId: String, xmltvId: String)
    suspend fun searchXmltvNames(query: String): List<Pair<String, String>>
    fun sources(playlistId: String): Flow<List<EpgSource>>
    suspend fun upsertSource(source: EpgSource)
    suspend fun deleteSource(id: String)
    suspend fun prune(pastDays: Int): Int
    suspend fun lastIngestDurationMs(): Long
    suspend fun lastIngestAtMs(): Long
    suspend fun programById(id: String): Program?
    suspend fun clearCache()
}
