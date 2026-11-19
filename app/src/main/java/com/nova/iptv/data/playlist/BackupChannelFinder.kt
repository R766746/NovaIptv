package com.nova.iptv.data.playlist

import com.nova.iptv.data.player.StreamHealthMonitor
import com.nova.iptv.domain.smart.StreamHealth
import com.nova.iptv.core.util.BackupSourcePolicy
import com.nova.iptv.core.util.ChannelIdentity
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.entity.ChannelEntity
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds another stream for a failing live channel; see [BackupSourcePolicy]. */
class BackupChannelFinder internal constructor(
    private val channelProvider: suspend (String) -> ChannelEntity?,
    private val epgCandidateProvider: suspend (String, String) -> List<ChannelIdentity>,
    private val groupCandidateProvider: suspend (String, String) -> List<ChannelIdentity>,
    private val fullCandidateProvider: suspend () -> List<ChannelIdentity>,
    private val healthOf: (String) -> StreamHealth = { StreamHealth.UNKNOWN },
) {
    @Inject
    constructor(db: NovaDatabase, streamHealth: StreamHealthMonitor) : this(
        channelProvider = { id -> db.channels().byId(id) },
        epgCandidateProvider = { epgId, excludeId -> db.channels().identityRowsByEpgId(epgId, excludeId) },
        groupCandidateProvider = { group, excludeId -> db.channels().identityRowsByGroup(group, excludeId) },
        fullCandidateProvider = { db.channels().identityRows() },
        healthOf = streamHealth::health,
    )

    /** Id of the backup channel, or null when the channel has no other copy left to try. */
    suspend fun find(channelId: String, tried: Set<String>): String? = withContext(Dispatchers.IO) {
        val current = channelProvider(channelId) ?: return@withContext null
        val identity = ChannelIdentity(current.id, current.playlistId, current.name, current.epgId)
        // A copy that failed on this device in the last few minutes is tried last, and does not end
        // the quick lookups early: the full scan may find one that is playing.
        val health: (ChannelIdentity) -> StreamHealth = { healthOf(it.id) }

        // 1. Query EPG candidates first (indexed lookup, narrowest & highest rank candidate set)
        val epgId = current.epgId.trim()
        val epgCandidates = if (epgId.isNotEmpty()) {
            epgCandidateProvider(epgId, current.id)
        } else {
            emptyList()
        }

        if (epgCandidates.isNotEmpty()) {
            val byEpg = BackupSourcePolicy.pick(identity, epgCandidates, tried, health)
            // A guide-id match in another playlist is Rank 0 (the best possible pick across the whole database)
            if (byEpg != null && byEpg.playlistId != current.playlistId && !health(byEpg).recentlyFailing) {
                return@withContext byEpg.id
            }
        }

        // 2. Query group candidates next (indexed fallback when EPG match is absent or in the same playlist)
        val groupName = current.groupName.trim()
        val groupCandidates = if (groupName.isNotEmpty()) {
            groupCandidateProvider(groupName, current.id)
        } else {
            emptyList()
        }

        if (epgCandidates.isNotEmpty() || groupCandidates.isNotEmpty()) {
            val combined = (epgCandidates + groupCandidates).distinctBy { it.id }
            val match = BackupSourcePolicy.pick(identity, combined, tried, health)
            // Only another playlist's copy is final here. Every guide-id match is in step 1, so a
            // cross-playlist match now is the best rank left. A same-playlist copy is not: another
            // provider may list the channel under a different group, which only the full scan
            // sees, and the policy tries another provider before the one that is failing.
            if (match != null && match.playlistId != current.playlistId && !health(match).recentlyFailing) {
                return@withContext match.id
            }
        }

        // 3. Full table scan when the indexed lookups found no other provider's copy
        BackupSourcePolicy.pick(identity, fullCandidateProvider(), tried, health)?.id
    }
}
