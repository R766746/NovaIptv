package com.nova.iptv.data.player

import com.nova.iptv.domain.model.BufferSize

/**
 * Buffer for full-screen films and episodes.
 *
 * The buffer used to fill to its maximum (30-40 s) and then stop reading until it fell to its
 * minimum (15 s). For those ~25 s the provider connection sat idle with the server unable to
 * send. When the provider or a router dropped that idle connection without closing it, the next
 * read hung until the read timeout, longer than the 15 s left in the buffer: the picture froze
 * mid-film and only Back + Play (a new connection) brought it back quickly.
 *
 * Min equals max (as in ExoPlayer's own default), so the player keeps topping the buffer up in
 * small steps and the connection never idles for long. A byte cap, not the time, bounds memory:
 * on a 2 GB box a high-bitrate film keeps less time in the buffer instead of more megabytes.
 */
internal object VodBufferPolicy {
    data class Profile(
        val minMs: Int,
        val maxMs: Int,
        val playMs: Int,
        val rebufferMs: Int,
        val targetBytes: Int,
    )

    const val LOW_RAM_TARGET_BYTES = 64 * 1024 * 1024
    const val TARGET_BYTES = 128 * 1024 * 1024

    fun profile(size: BufferSize, lowRam: Boolean): Profile {
        val bytes = if (lowRam) LOW_RAM_TARGET_BYTES else TARGET_BYTES
        return when (size) {
            BufferSize.NONE -> Profile(10_000, 10_000, 500, 1_500, bytes)
            BufferSize.SMALL -> Profile(30_000, 30_000, 1_500, 4_000, bytes)
            BufferSize.MEDIUM -> Profile(60_000, 60_000, 2_000, 5_000, bytes)
            BufferSize.LARGE -> Profile(120_000, 120_000, 2_500, 5_000, bytes)
        }
    }
}
