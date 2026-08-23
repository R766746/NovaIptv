package com.nova.iptv.epg

import com.nova.iptv.data.remote.XtreamEpgListing
import com.nova.iptv.data.remote.XtreamFlexibleStringAdapter
import com.nova.iptv.data.remote.XtreamShortEpg
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamFlexibleStringTest {
    private val moshi = Moshi.Builder()
        .add(XtreamFlexibleStringAdapter())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun numberTimestampsDoNotDropTheListing() {
        val json = """
            {"epg_listings":[{"title":"News","start_timestamp":1700000000,"stop_timestamp":1700003600,"start":"2023-11-14 22:13:20","end":"2023-11-14 23:13:20"}]}
        """.trimIndent()
        val parsed = moshi.adapter(XtreamShortEpg::class.java).fromJson(json)
        val listing = parsed?.listings?.single()
        requireNotNull(listing)
        assertEquals("1700000000", listing.startTs)
        assertEquals("1700003600", listing.stopTs)
        assertEquals("News", listing.title)
    }

    @Test
    fun listingHelpersPreferTimestampFields() {
        val listing = XtreamEpgListing(
            start = "ignored",
            end = "ignored-end",
            stop = "ignored-stop",
            startTs = "1700000000",
            stopTs = "1700003600",
        )
        assertEquals("1700000000", listing.startRaw())
        assertEquals("1700003600", listing.endRaw())
    }

    @Test
    fun stopFieldFillsMissingEnd() {
        val listing = XtreamEpgListing(startTs = "1", stop = "2")
        assertEquals("2", listing.endRaw())
        assertTrue(listing.endRaw()!!.isNotBlank())
    }
}
