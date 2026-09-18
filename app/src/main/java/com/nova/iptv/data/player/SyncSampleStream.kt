package com.nova.iptv.data.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.source.SampleStream

@UnstableApi
class SyncSampleStream(
    val upstream: SampleStream,
    val trackType: Int,
    private val delayProvider: () -> Long
) : SampleStream by upstream {
    override fun readData(formatHolder: FormatHolder, buffer: DecoderInputBuffer, readFlags: Int): Int {
        val result = upstream.readData(formatHolder, buffer, readFlags)
        if (result == C.RESULT_BUFFER_READ && !buffer.isEndOfStream() && buffer.timeUs != C.TIME_UNSET) {
            val offset = delayProvider().coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)
            if (offset != 0L) {
                buffer.timeUs += (offset * 1000L)
            }
        }
        return result
    }

    companion object {
        const val MAX_OFFSET_MS = 5000L
    }
}
