package com.nova.iptv.data.playlist

import com.nova.iptv.core.util.BackupSourcePolicy
import com.nova.iptv.core.util.ChannelIdentity
import com.nova.iptv.data.local.NovaDatabase
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds another stream for a failing live channel; see [BackupSourcePolicy]. */
class BackupChannelFinder @Inject constructor(
    private val db: NovaDatabase,
) {
    /** Id of the backup channel, or null when the channel has no other copy left to try. */
    suspend fun find(channelId: String, tried: Set<String>): String? = withContext(Dispatchers.IO) {
        val current = db.channels().byId(channelId) ?: return@withContext null
        val identity = ChannelIdentity(current.id, current.playlistId, current.name, current.epgId)
        BackupSourcePolicy.pick(identity, db.channels().identityRows(), tried)?.id
    }
}
