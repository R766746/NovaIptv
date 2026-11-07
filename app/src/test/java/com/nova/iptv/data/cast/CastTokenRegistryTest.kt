package com.nova.iptv.data.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CastTokenRegistryTest {

    @Test
    fun `sliding ttl keeps active segment tokens alive and expires idle ones`() {
        val registry = CastTokenRegistry<String>(maxEntries = 16, ttlMs = 1_000L)
        registry.put("seg-1", "http://cdn/seg-1.ts", pinned = false, nowMs = 0L)
        registry.put("seg-2", "http://cdn/seg-2.ts", pinned = false, nowMs = 0L)

        // Touch seg-1 at t=700ms; seg-2 stays idle.
        assertEquals("http://cdn/seg-1.ts", registry.get("seg-1", nowMs = 700L))

        // At t=1_200ms, seg-2 (>1_000ms idle) expires while seg-1 (500ms since last read) survives.
        assertNull(registry.get("seg-2", nowMs = 1_200L))
        assertEquals("http://cdn/seg-1.ts", registry.get("seg-1", nowMs = 1_200L))
    }

    @Test
    fun `pinned root or playlist token survives past ttl until unpinned on next share`() {
        val registry = CastTokenRegistry<String>(maxEntries = 8, ttlMs = 1_000L)
        registry.put("root", "http://cdn/movie.mp4", pinned = true, nowMs = 0L)

        // Paused progressive cast seeks 30 minutes later: pinned root token still resolves.
        assertEquals("http://cdn/movie.mp4", registry.get("root", nowMs = 30 * 60_000L))

        // Starting a new cast share unpins previous root streams so they age out after ttl.
        registry.unpinAll(nowMs = 30 * 60_000L)
        assertNotNull(registry.get("root", nowMs = 30 * 60_000L + 500L))
        assertNull(registry.get("root", nowMs = 30 * 60_000L + 1_600L))
    }

    @Test
    fun `maxEntries bounds memory by evicting least recently used non-pinned segments`() {
        val registry = CastTokenRegistry<String>(maxEntries = 4, ttlMs = 60_000L)
        registry.put("root", "http://cdn/live.m3u8", pinned = true, nowMs = 0L)
        registry.put("seg-1", "http://cdn/1.ts", pinned = false, nowMs = 10L)
        registry.put("seg-2", "http://cdn/2.ts", pinned = false, nowMs = 20L)
        registry.put("seg-3", "http://cdn/3.ts", pinned = false, nowMs = 30L)

        // Access seg-1 so seg-2 becomes the LRU non-pinned entry.
        assertEquals("http://cdn/1.ts", registry.get("seg-1", nowMs = 40L))

        // Inserting seg-4 overflows maxEntries=4 and evicts seg-2 while preserving pinned root + seg-1.
        registry.put("seg-4", "http://cdn/4.ts", pinned = false, nowMs = 50L)
        assertEquals(4, registry.size(nowMs = 50L))
        assertEquals("http://cdn/live.m3u8", registry.get("root", nowMs = 50L))
        assertEquals("http://cdn/1.ts", registry.get("seg-1", nowMs = 50L))
        assertNull(registry.get("seg-2", nowMs = 50L))
        assertEquals("http://cdn/4.ts", registry.get("seg-4", nowMs = 50L))
    }
}
