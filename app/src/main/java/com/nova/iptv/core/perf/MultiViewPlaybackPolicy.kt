package com.nova.iptv.core.perf

/** Resource limits shared by the player and the multi-view UI. */
object MultiViewPlaybackPolicy {
    data class BufferProfile(
        val minMs: Int,
        val maxMs: Int,
        val playMs: Int,
        val rebufferMs: Int,
    )

    data class VideoSize(val width: Int, val height: Int)

    fun bufferProfile(activePlayers: Int): BufferProfile =
        if (activePlayers >= 3) {
            BufferProfile(minMs = 6_000, maxMs = 14_000, playMs = 2_000, rebufferMs = 4_000)
        } else {
            BufferProfile(minMs = 8_000, maxMs = 20_000, playMs = 2_000, rebufferMs = 4_000)
        }

    fun adaptiveVideoSize(activePlayers: Int): VideoSize =
        if (activePlayers >= 3) VideoSize(960, 540) else VideoSize(1280, 720)

    fun adaptiveMaxBitrate(activePlayers: Int): Int =
        if (activePlayers >= 3) 3_500_000 else 6_000_000

    fun shouldFallbackToTwo(activePlayers: Int, loadingPlayers: Int): Boolean =
        activePlayers == 4 && loadingPlayers >= 3
}
