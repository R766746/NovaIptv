package com.nova.iptv.epg

import com.nova.iptv.core.imports.EpgDateParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class EpgDateParserTest {

    @Test
    fun parsesStandardXmltvUtc() {
        val epoch = EpgDateParser.xmltvToEpoch("20240101120000 +0000")
        // 2024-01-01 12:00:00 UTC = 1704110400000 ms
        assertEquals(1704110400000L, epoch)
    }

    @Test
    fun parsesOffsetsCorrectly() {
        // 12:00:00 at -0500 is 17:00:00 UTC = 1704128400000 ms
        val est = EpgDateParser.xmltvToEpoch("20240101120000 -0500")
        assertEquals(1704128400000L, est)

        // 12:00:00 at +0530 is 06:30:00 UTC = 1704090600000 ms
        val ist = EpgDateParser.xmltvToEpoch("20240101120000 +0530")
        assertEquals(1704090600000L, ist)
    }

    @Test
    fun parsesZAndEmptyOffsets() {
        val zEpoch = EpgDateParser.xmltvToEpoch("20240101120000 Z")
        assertEquals(1704110400000L, zEpoch)

        val noTz = EpgDateParser.xmltvToEpoch("20240101120000")
        assertEquals(1704110400000L, noTz)
    }

    @Test
    fun concurrentParsingThreadSafe() {
        val pool = Executors.newFixedThreadPool(8)
        val errors = java.util.concurrent.atomic.AtomicInteger(0)
        val iterations = 1000

        for (i in 0 until iterations) {
            pool.submit {
                val est = EpgDateParser.xmltvToEpoch("20240101120000 -0500")
                if (est != 1704128400000L) errors.incrementAndGet()

                val ist = EpgDateParser.xmltvToEpoch("20240101120000 +0530")
                if (ist != 1704090600000L) errors.incrementAndGet()

                val utc = EpgDateParser.xmltvToEpoch("20240101120000 +0000")
                if (utc != 1704110400000L) errors.incrementAndGet()
            }
        }

        pool.shutdown()
        assertTrue("Pool shutdown in time", pool.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals("No thread-safety concurrency errors", 0, errors.get())
    }
}
