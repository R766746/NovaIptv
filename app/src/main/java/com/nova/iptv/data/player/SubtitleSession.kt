package com.nova.iptv.data.player

/**
 * Identifies one playback of one media item for online-subtitle work.
 *
 * [mediaId] is the PlayTarget id, which PlayerManager also stores as the MediaItem's mediaId.
 * [generation] changes on every playback change, so replaying the same item still invalidates
 * work started for the earlier playback.
 */
data class SubtitleSession(val mediaId: String, val generation: Long)

/**
 * Hands out [SubtitleSession] tokens and answers whether a token is still current.
 *
 * A subtitle search or download is slow (network). It captures a token when it starts and checks
 * it before touching UI state and before attaching, so results for movie A can never be shown
 * for, or attached to, movie B.
 */
class SubtitleSessionGuard {
    private var generation = 0L
    private var mediaId = ""

    /** Starts a new playback session; every earlier token stops being current. */
    @Synchronized
    fun begin(mediaId: String): SubtitleSession {
        generation++
        this.mediaId = mediaId
        return SubtitleSession(mediaId, generation)
    }

    @Synchronized
    fun current(): SubtitleSession = SubtitleSession(mediaId, generation)

    @Synchronized
    fun isCurrent(session: SubtitleSession): Boolean =
        session.mediaId.isNotBlank() && session.generation == generation && session.mediaId == mediaId
}

/** PlayerManager's last check before attaching: the player must still be on the expected item. */
object SideloadTarget {
    fun matches(currentMediaId: String?, expectedMediaId: String): Boolean =
        expectedMediaId.isNotBlank() && currentMediaId == expectedMediaId
}
