package com.nova.iptv.core.util

import com.nova.iptv.domain.smart.StreamHealthTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupSourcePolicyTest {
    private fun ch(id: String, playlist: String, name: String, epg: String = "") = ChannelIdentity(id, playlist, name, epg)

    @Test
    fun `quality tags prefixes and punctuation do not change the key`() {
        val key = BackupSourcePolicy.nameKey("Sky Sports F1")
        assertEquals(key, BackupSourcePolicy.nameKey("UK | SKY SPORTS F1 FHD"))
        assertEquals(key, BackupSourcePolicy.nameKey("US: Sky-Sports F1 ᴴᴰ [Backup]"))
    }

    @Test
    fun `a backup that just failed on this device is tried after a healthy one`() {
        val current = ch("a1", "p1", "Sky Sports F1", "skyf1.uk")
        val otherProvider = ch("b1", "p2", "UK: Sky Sports F1", "skyf1.uk")   // best by preference
        val sibling = ch("a2", "p1", "Sky Sports F1 FHD", "skyf1.uk")
        val tracker = StreamHealthTracker()
        assertEquals("b1", BackupSourcePolicy.pick(current, listOf(sibling, otherProvider), emptySet()) { tracker.health(it.id) }?.id)

        tracker.recordFailure("b1")
        tracker.recordSuccess("a2")
        assertEquals("a2", BackupSourcePolicy.pick(current, listOf(sibling, otherProvider), emptySet()) { tracker.health(it.id) }?.id)
        // Still offered once nothing better is left.
        assertEquals("b1", BackupSourcePolicy.pick(current, listOf(sibling, otherProvider), setOf("a2")) { tracker.health(it.id) }?.id)
    }

    @Test
    fun `plus one channels stay distinct`() {
        val a = BackupSourcePolicy.nameKey("ITV")
        val b = BackupSourcePolicy.nameKey("ITV +1")
        assert(a != b)
    }

    @Test
    fun `another playlist is preferred over a sibling in the same playlist`() {
        val current = ch("a1", "p1", "BIGG BOSS 24X7 HINDI HD")
        val sibling = ch("a2", "p1", "BIGG BOSS 24X7 HINDI FHD")
        val other = ch("b1", "p2", "IN: Bigg Boss 24x7 Hindi")
        assertEquals("b1", BackupSourcePolicy.pick(current, listOf(sibling, other), emptySet())?.id)
        assertEquals("a2", BackupSourcePolicy.pick(current, listOf(sibling, other), setOf("b1"))?.id)
    }

    @Test
    fun `guide id match wins and unrelated channels never match`() {
        val current = ch("a1", "p1", "Sports One", epg = "sports1.de")
        val byEpg = ch("b2", "p2", "Totally different name", epg = "SPORTS1.DE")
        val byName = ch("b1", "p2", "Sports One HD")
        val unrelated = ch("c1", "p2", "Sports Two")
        assertEquals("b2", BackupSourcePolicy.pick(current, listOf(byName, byEpg, unrelated), emptySet())?.id)
        assertNull(BackupSourcePolicy.pick(current, listOf(unrelated), emptySet()))
    }

    @Test
    fun `short names do not match on name alone and the current channel is never picked`() {
        val current = ch("a1", "p1", "E!")
        assertNull(BackupSourcePolicy.pick(current, listOf(ch("b1", "p2", "E")), emptySet()))
        val same = ch("a1", "p1", "Discovery")
        assertNull(BackupSourcePolicy.pick(same, listOf(same), emptySet()))
    }

    @Test
    fun onlyOneAutomaticSwitchPerChosenChannel() {
        // A failed backup ends in the error card (Retry / Guide), not a chain of channel hops.
        assertEquals(1, BackupSourcePolicy.MAX_SWITCHES)
    }
}
