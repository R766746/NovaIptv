package com.nova.iptv.data.player

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.trackselection.ExoTrackSelection

@UnstableApi
class SyncMediaPeriod(
    val upstream: MediaPeriod,
    val audioDelayProvider: () -> Long,
    val subtitleDelayProvider: () -> Long
) : MediaPeriod by upstream {

    override fun selectTracks(
        selections: Array<ExoTrackSelection?>,
        mayRetainStreamFlags: BooleanArray,
        streams: Array<SampleStream?>,
        streamResetFlags: BooleanArray,
        positionUs: Long
    ): Long {
        // Unwrap streams so upstream can cast them to its internal types
        val unwrappedStreams = arrayOfNulls<SampleStream>(streams.size)
        for (i in streams.indices) {
            val stream = streams[i]
            unwrappedStreams[i] = if (stream is SyncSampleStream) stream.upstream else stream
        }

        val resultPosition = upstream.selectTracks(selections, mayRetainStreamFlags, unwrappedStreams, streamResetFlags, positionUs)
        
        // Rewrap output streams
        for (i in unwrappedStreams.indices) {
            val unwrapped = unwrappedStreams[i]
            if (unwrapped == null) {
                streams[i] = null
                continue
            }
            
            val existingWrapper = streams[i] as? SyncSampleStream
            if (existingWrapper != null && existingWrapper.upstream === unwrapped) {
                // Upstream retained the stream; we can safely retain our wrapper
                streams[i] = existingWrapper
            } else {
                // New stream returned by upstream, wrap it if applicable
                val trackType = selections[i]?.trackGroup?.type ?: C.TRACK_TYPE_UNKNOWN
                if (trackType == C.TRACK_TYPE_AUDIO) {
                    streams[i] = SyncSampleStream(unwrapped, trackType, audioDelayProvider)
                } else if (trackType == C.TRACK_TYPE_TEXT) {
                    streams[i] = SyncSampleStream(unwrapped, trackType, subtitleDelayProvider)
                } else {
                    streams[i] = unwrapped
                }
            }
        }
        return resultPosition
    }

    override fun getStreamKeys(trackSelections: List<ExoTrackSelection>): List<androidx.media3.common.StreamKey> {
        return upstream.getStreamKeys(trackSelections)
    }
}
