package com.nova.iptv.recordings

import com.nova.iptv.data.recordings.HlsSegmentDeduplicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsSegmentDeduplicatorTest {

    @Test
    fun initMapEmittedOnceAndNeverReEmittedAcross5000Segments() {
        val dedup = HlsSegmentDeduplicator()
        val initMapUri = "https://cdn.example.com/stream/init.mp4"

        // First poll includes init map and first batch of 50 segments
        val firstPollInit = listOf(initMapUri)
        val firstPollSegments = (1..50).map { "https://cdn.example.com/stream/segment_$it.m4s" }
        val firstUnseen = dedup.filterUnseen(firstPollInit, firstPollSegments)

        assertEquals(51, firstUnseen.size)
        assertEquals(initMapUri, firstUnseen.first())

        // Subsequent polls continue to include the init map and advance segments up to 5,000
        var totalEmittedSegments = 50
        var currentSegmentId = 51
        while (currentSegmentId <= 5_000) {
            val batchSize = 50
            val batch = (currentSegmentId until (currentSegmentId + batchSize)).map {
                "https://cdn.example.com/stream/segment_$it.m4s"
            }
            val unseen = dedup.filterUnseen(listOf(initMapUri), batch)

            // initMapUri must NEVER be re-emitted
            assertTrue("Init map should never be re-emitted", !unseen.contains(initMapUri))
            assertEquals(batchSize, unseen.size)
            totalEmittedSegments += unseen.size
            currentSegmentId += batchSize
        }

        assertEquals(5_000, totalEmittedSegments)
    }

    @Test
    fun slidingDvrWindowAdvancingByTwoEmitsOnlyNewSegments() {
        val dedup = HlsSegmentDeduplicator()
        val windowSize = 900

        // Initial 900-segment sliding window
        val initialWindow = (1..windowSize).map { "https://cdn.example.com/stream/seg_$it.ts" }
        val initialUnseen = dedup.filterUnseen(emptyList<String>(), initialWindow)
        assertEquals(windowSize, initialUnseen.size)

        // Poll 100 times, advancing window by 2 segments each poll (simulating live DVR)
        var windowStart = 1
        repeat(100) {
            windowStart += 2
            val currentWindow = (windowStart until (windowStart + windowSize)).map {
                "https://cdn.example.com/stream/seg_$it.ts"
            }
            val expectedNew = listOf(
                "https://cdn.example.com/stream/seg_${windowStart + windowSize - 2}.ts",
                "https://cdn.example.com/stream/seg_${windowStart + windowSize - 1}.ts",
            )

            val unseen = dedup.filterUnseen(emptyList<String>(), currentWindow)
            assertEquals("Each poll advancing by 2 must emit exactly 2 segments", 2, unseen.size)
            assertEquals("Emitted segments must be exactly the 2 newly appeared segments", expectedNew, unseen)
        }
    }
}
