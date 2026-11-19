package com.nova.iptv.playlist

import com.nova.iptv.core.util.BackupSourcePolicy
import com.nova.iptv.core.util.ChannelIdentity
import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.playlist.BackupChannelFinder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.DoubleArray
import kotlin.system.measureNanoTime

/**
 * Regression and benchmark tests for BUG-04: Indexed backup-channel candidate lookup & ranking.
 */
class BackupChannelFinderTest {

    private fun channel(
        id: String,
        playlistId: String = "pl-1",
        name: String = "Channel One HD",
        groupName: String = "Entertainment",
        epgId: String = "ch1",
    ) = ChannelEntity(
        id = id,
        playlistId = playlistId,
        number = 1,
        name = name,
        groupName = groupName,
        logoUrl = "",
        logoText = "",
        logoColor = 0,
        streamUrl = "http://stream.example/$id.m3u8",
        epgId = epgId,
        catchup = false,
        favorite = false,
        hidden = false,
        locked = false,
        userOrder = 0,
    )

    private fun identity(
        id: String,
        playlistId: String = "pl-1",
        name: String = "Channel One HD",
        epgId: String = "ch1",
    ) = ChannelIdentity(
        id = id,
        playlistId = playlistId,
        name = name,
        epgId = epgId,
    )

    @Test
    fun epgFirstMatchPicksOtherPlaylistAndAvoidsFullScan() = runBlocking {
        val currentChannel = channel("ch-main", playlistId = "pl-1", epgId = "guide.sports.1", name = "Sports 1 HD")
        val fullScanCalled = AtomicBoolean(false)

        val finder = BackupChannelFinder(
            channelProvider = { id -> if (id == "ch-main") currentChannel else null },
            epgCandidateProvider = { epgId, excludeId ->
                assertEquals("guide.sports.1", epgId)
                assertEquals("ch-main", excludeId)
                listOf(
                    identity("ch-backup-other", playlistId = "pl-2", epgId = "guide.sports.1", name = "Sports 1"),
                )
            },
            groupCandidateProvider = { _, _ -> emptyList() },
            fullCandidateProvider = {
                fullScanCalled.set(true)
                emptyList()
            },
        )

        val found = finder.find("ch-main", tried = emptySet())
        assertEquals("ch-backup-other", found)
        assertFalse("Full table scan must NOT be called when EPG match in another playlist is found", fullScanCalled.get())
    }

    @Test
    fun groupFallbackMatchWhenEpgAbsent() = runBlocking {
        val currentChannel = channel("ch-no-epg", playlistId = "pl-1", epgId = "", groupName = "News", name = "Global News HD")
        val fullScanCalled = AtomicBoolean(false)

        val finder = BackupChannelFinder(
            channelProvider = { id -> if (id == "ch-no-epg") currentChannel else null },
            epgCandidateProvider = { _, _ -> emptyList() },
            groupCandidateProvider = { group, excludeId ->
                assertEquals("News", group)
                assertEquals("ch-no-epg", excludeId)
                listOf(
                    identity("ch-backup-news", playlistId = "pl-2", epgId = "", name = "Global News FHD"),
                )
            },
            fullCandidateProvider = {
                fullScanCalled.set(true)
                emptyList()
            },
        )

        val found = finder.find("ch-no-epg", tried = emptySet())
        assertEquals("ch-backup-news", found)
        assertFalse("Full table scan must NOT be called when group match is found", fullScanCalled.get())
    }

    @Test
    fun sameProviderCopyDoesNotHideAnotherProvidersCopyInADifferentGroup() = runBlocking {
        // Playlist A has a second copy of BBC One (same guide id, same group); playlist B lists it
        // under another group with no guide id. Failover must try provider B first.
        val current = channel("a-bbc1", playlistId = "pl-a", name = "BBC One", groupName = "UK", epgId = "bbc1.uk")
        val sameProvider = identity("a-bbc1-copy", playlistId = "pl-a", name = "BBC One", epgId = "bbc1.uk")
        val otherProvider = identity("b-bbc1", playlistId = "pl-b", name = "BBC One HD", epgId = "")
        val fullScanCalled = AtomicBoolean(false)

        val finder = BackupChannelFinder(
            channelProvider = { id -> if (id == current.id) current else null },
            epgCandidateProvider = { _, _ -> listOf(sameProvider) },
            groupCandidateProvider = { _, _ -> listOf(sameProvider) },
            fullCandidateProvider = {
                fullScanCalled.set(true)
                listOf(identity(current.id, playlistId = "pl-a", name = "BBC One", epgId = "bbc1.uk"), sameProvider, otherProvider)
            },
        )

        assertEquals("b-bbc1", finder.find(current.id, tried = emptySet()))
        assertTrue("A same-provider match must fall through to the full scan", fullScanCalled.get())
        // Once provider B has been tried, the same-provider copy is still used.
        assertEquals("a-bbc1-copy", finder.find(current.id, tried = setOf("b-bbc1")))
    }

    @Test
    fun excludesFailedChannelIdAndTriedIds() = runBlocking {
        val currentChannel = channel("ch-failed", playlistId = "pl-1", epgId = "guide.ch", name = "Channel")

        val finder = BackupChannelFinder(
            channelProvider = { id -> if (id == "ch-failed") currentChannel else null },
            epgCandidateProvider = { _, _ ->
                listOf(
                    identity("ch-failed", playlistId = "pl-1", epgId = "guide.ch", name = "Channel"),
                    identity("ch-already-tried", playlistId = "pl-2", epgId = "guide.ch", name = "Channel"),
                    identity("ch-working-backup", playlistId = "pl-2", epgId = "guide.ch", name = "Channel"),
                )
            },
            groupCandidateProvider = { _, _ -> emptyList() },
            fullCandidateProvider = { emptyList() },
        )

        val found = finder.find("ch-failed", tried = setOf("ch-already-tried"))
        assertEquals("ch-working-backup", found)
        assertNotEquals("ch-failed", found)
        assertNotEquals("ch-already-tried", found)
    }

    @Test
    fun benchmarkLookupAndRankingWith30kChannels() {
        val totalChannels = 35_000

        // Generate 35,000 synthetic channels across 5 playlists and 20 groups
        val groups = (1..20).map { "Group-$it" }
        val playlists = (1..5).map { "pl-$it" }

        val syntheticCandidates = ArrayList<ChannelIdentity>(totalChannels)
        for (i in 1..totalChannels) {
            val pl = playlists[i % playlists.size]
            val grp = groups[i % groups.size]
            val epg = if (i % 3 == 0) "epg.$grp.${i % 500}" else ""
            val name = "Channel ${i % 2000} ${if (i % 2 == 0) "HD" else "FHD"}"
            syntheticCandidates.add(
                ChannelIdentity(
                    id = "ch-$i",
                    playlistId = pl,
                    name = name,
                    epgId = epg,
                ),
            )
        }

        // Test target channel
        val target = ChannelIdentity(
            id = "target-ch",
            playlistId = "pl-1",
            name = "Channel 42 HD",
            epgId = "epg.Group-2.42",
        )

        // Warm up JIT
        repeat(50) {
            BackupSourcePolicy.pick(target, syntheticCandidates.take(500), emptySet())
        }

        // Benchmark: Full scan pick over 35,000 channels vs Indexed candidate pick over ~50 candidates
        val iterations = 100
        val fullScanLatenciesMs = DoubleArray(iterations)
        val indexedLatenciesMs = DoubleArray(iterations)

        val indexedCandidates = syntheticCandidates.filter {
            it.epgId == target.epgId || it.name.startsWith("Channel 42")
        }

        for (i in 0 until iterations) {
            val tIndexed = measureNanoTime {
                val match = BackupSourcePolicy.pick(target, indexedCandidates, emptySet())
                assertNotNull(match)
            }
            indexedLatenciesMs[i] = tIndexed / 1_000_000.0

            val tFull = measureNanoTime {
                val match = BackupSourcePolicy.pick(target, syntheticCandidates, emptySet())
                assertNotNull(match)
            }
            fullScanLatenciesMs[i] = tFull / 1_000_000.0
        }

        indexedLatenciesMs.sort()
        fullScanLatenciesMs.sort()

        val indexedP50 = indexedLatenciesMs[(iterations * 0.50).toInt()]
        val indexedP95 = indexedLatenciesMs[(iterations * 0.95).toInt()]

        val fullP50 = fullScanLatenciesMs[(iterations * 0.50).toInt()]
        val fullP95 = fullScanLatenciesMs[(iterations * 0.95).toInt()]

        println("=== BackupChannelFinder Benchmark (35,000 Channels) ===")
        println("Targeted Indexed Candidate Lookup: p50 = ${"%.3f".format(indexedP50)} ms, p95 = ${"%.3f".format(indexedP95)} ms")
        println("Full Database Scan (unindexed):     p50 = ${"%.3f".format(fullP50)} ms, p95 = ${"%.3f".format(fullP95)} ms")

        // Wall-clock numbers swing on a loaded CI runner (TV and phone test tasks run in parallel),
        // so the checks are structural and relative, with only a generous absolute ceiling:
        // - the indexed lookup ranks a small slice of the catalogue,
        // - its median beats the full scan's median (both measured under the same load),
        // - its p95 stays far below anything a viewer would notice.
        assertTrue(
            "Indexed candidates (${indexedCandidates.size}) must be under 2% of the catalogue ($totalChannels)",
            indexedCandidates.size * 50 < totalChannels,
        )
        assertTrue(
            "Indexed median (${"%.3f".format(indexedP50)} ms) must beat the full-scan median (${"%.3f".format(fullP50)} ms)",
            indexedP50 < fullP50,
        )
        assertTrue("Indexed candidate ranking p95 must be under 25 ms (was ${"%.3f".format(indexedP95)})", indexedP95 < 25.0)
    }
}
