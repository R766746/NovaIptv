package com.nova.iptv.data.player

import com.nova.iptv.domain.smart.StreamHealth
import com.nova.iptv.domain.smart.StreamHealthTracker
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-wide record of which live channels recently started or failed on this device, used to rank
 * backup streams. Keyed by channel id only: never a URL. In memory only; nothing is persisted or
 * logged. See [StreamHealthTracker].
 */
@Singleton
class StreamHealthMonitor @Inject constructor() {
    private val tracker = StreamHealthTracker()

    fun started(channelId: String) = tracker.recordSuccess(channelId)

    fun failed(channelId: String) = tracker.recordFailure(channelId)

    fun health(channelId: String): StreamHealth = tracker.health(channelId)
}
