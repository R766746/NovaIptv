package com.nova.iptv.player

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.source.SampleStream
import com.nova.iptv.data.player.SyncSampleStream
import org.junit.Assert.assertEquals
import org.junit.Test

@UnstableApi
class SyncSampleStreamTest {

    private class FakeSampleStream(
        var returnCode: Int = C.RESULT_BUFFER_READ,
        var bufferTimeUs: Long = 1_000_000L,
        var isEndOfStream: Boolean = false,
    ) : SampleStream {
        override fun isReady(): Boolean = true
        override fun maybeThrowError() {}
        override fun readData(formatHolder: FormatHolder, buffer: DecoderInputBuffer, readFlags: Int): Int {
            if (returnCode == C.RESULT_BUFFER_READ) {
                buffer.timeUs = bufferTimeUs
                if (isEndOfStream) buffer.setFlags(C.BUFFER_FLAG_END_OF_STREAM)
            }
            return returnCode
        }
        override fun skipData(positionUs: Long): Int = 0
    }

    @Test
    fun positiveOffsetShiftsTimestampCorrectly() {
        val fake = FakeSampleStream(bufferTimeUs = 1_000_000L)
        val stream = SyncSampleStream(fake, C.TRACK_TYPE_AUDIO, delayProvider = { 250L })
        val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)

        val res = stream.readData(FormatHolder(), buffer, 0)
        assertEquals(C.RESULT_BUFFER_READ, res)
        assertEquals(1_250_000L, buffer.timeUs)
    }

    @Test
    fun negativeOffsetShiftsTimestampCorrectly() {
        val fake = FakeSampleStream(bufferTimeUs = 1_000_000L)
        val stream = SyncSampleStream(fake, C.TRACK_TYPE_AUDIO, delayProvider = { -150L })
        val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)

        val res = stream.readData(FormatHolder(), buffer, 0)
        assertEquals(C.RESULT_BUFFER_READ, res)
        assertEquals(850_000L, buffer.timeUs)
    }

    @Test
    fun offsetIsClampedAtMaxBounds() {
        val fake = FakeSampleStream(bufferTimeUs = 10_000_000L)
        val stream = SyncSampleStream(fake, C.TRACK_TYPE_AUDIO, delayProvider = { 10_000L })
        val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)

        stream.readData(FormatHolder(), buffer, 0)
        assertEquals(15_000_000L, buffer.timeUs)
    }

    @Test
    fun unsetTimestampNotModified() {
        val fake = FakeSampleStream(bufferTimeUs = C.TIME_UNSET)
        val stream = SyncSampleStream(fake, C.TRACK_TYPE_AUDIO, delayProvider = { 300L })
        val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)

        stream.readData(FormatHolder(), buffer, 0)
        assertEquals(C.TIME_UNSET, buffer.timeUs)
    }

    @Test
    fun endOfStreamBufferNotModified() {
        val fake = FakeSampleStream(bufferTimeUs = 500_000L, isEndOfStream = true)
        val stream = SyncSampleStream(fake, C.TRACK_TYPE_AUDIO, delayProvider = { 500L })
        val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)

        stream.readData(FormatHolder(), buffer, 0)
        assertEquals(500_000L, buffer.timeUs)
    }
}
