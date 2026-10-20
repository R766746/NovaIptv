package com.nova.iptv.data.recordings

/**
 * Deduplicates HLS initialization headers and media segments for live stream recording.
 *
 * Initialization segments (#EXT-X-MAP) are tracked in an unevicted set because CMAF/fMP4
 * streams repeat the header indefinitely across playlist refreshes, and re-writing the
 * initialization segment corrupts the downstream container.
 *
 * Media segments are tracked in a FIFO bounded set that evicts oldest entries only when its
 * size exceeds maxOf(minRetention, segmentMedia.size * 2). This ensures sliding DVR windows
 * (e.g. 900+ segments) never prematurely evict still-present segments while preventing
 * unbounded memory growth during multi-hour recordings.
 */
class HlsSegmentDeduplicator(private val minRetention: Int = 4_096) {
    val seenInitMaps = HashSet<String>()
    val seenSegments = LinkedHashSet<String>()

    fun <T> filterUnseen(
        initMedia: List<T>,
        segmentMedia: List<T>,
        keyOf: (T) -> String = { it.toString() },
    ): List<T> {
        val unseenInit = initMedia.filter { seenInitMaps.add(keyOf(it)) }
        val unseenSegments = segmentMedia.filter { seenSegments.add(keyOf(it)) }

        val threshold = maxOf(minRetention, segmentMedia.size * 2)
        while (seenSegments.size > threshold) {
            val oldest = seenSegments.firstOrNull() ?: break
            seenSegments.remove(oldest)
        }

        return unseenInit + unseenSegments
    }
}
