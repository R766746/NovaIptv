package com.nova.iptv

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.iptv.data.epg.EpgRepositoryImpl
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.local.entity.PlaylistEntity
import com.nova.iptv.data.recordings.RecordingRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import okhttp3.OkHttpClient
import java.io.ByteArrayInputStream

@RunWith(AndroidJUnit4::class)
class EpgMultiMapTest {

    private lateinit var db: NovaDatabase
    private lateinit var epgRepository: EpgRepositoryImpl

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java).build()
        
        // Mock deps
        val vault = com.nova.iptv.data.local.PasswordVault(context)
        val settings = SettingsRepository(context, vault)
        val client = OkHttpClient.Builder().build()
        val sessionRegistry = com.nova.iptv.data.recordings.RecordingSessionRegistry()
        val recordingRepository = RecordingRepository(db, settings, sessionRegistry, context)
        
        val matcher = com.nova.iptv.data.epg.EpgMatcher()
        epgRepository = EpgRepositoryImpl(context, db, client, matcher, settings, recordingRepository)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun multiMapFanOutCreatesMultipleProgramEntities() = runBlocking {
        // Create Playlist
        val playlist = PlaylistEntity(
            id = "p1",
            name = "Test",
            type = "M3U",
            url = "http://example.com/playlist",
            username = "",
            epgUrl = "content://fake", // use content to bypass network
            userAgent = "",
            lastUpdate = 0,
            autoUpdate = false,
            updateIntervalHours = 24,
            enabled = true,
            sortOrder = 0,
            referrer = ""
        )
        db.playlists().upsert(playlist)

        // Create 2 channels sharing the SAME epgId
        val ch1 = ChannelEntity(
            id = "ch1",
            playlistId = "p1",
            number = 1,
            name = "BBC One SD",
            epgId = "bbc1.uk",
            streamUrl = "http://a",
            groupName = "UK",
            logoUrl = "",
            logoText = "",
            logoColor = 0,
            catchup = false,
            favorite = false,
            hidden = false,
            locked = false,
            userOrder = 0
        )
        val ch2 = ChannelEntity(
            id = "ch2",
            playlistId = "p1",
            number = 2,
            name = "BBC One HD",
            epgId = "bbc1.uk",
            streamUrl = "http://b",
            groupName = "UK",
            logoUrl = "",
            logoText = "",
            logoColor = 0,
            catchup = false,
            favorite = false,
            hidden = false,
            locked = false,
            userOrder = 0
        )
        db.channels().upsertAll(listOf(ch1, ch2))

        // Programme times are relative to now: ingestUrl() prunes anything older than
        // epgPastDays (default 2), so a hard-coded date turns into a silent 0-row failure.
        val xmltvTime = java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val startMs = (System.currentTimeMillis() / 3_600_000L + 1) * 3_600_000L
        val start = xmltvTime.format(java.util.Date(startMs))
        val stop = xmltvTime.format(java.util.Date(startMs + 3_600_000L))

        // Write dummy XMLTV to temp file
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="bbc1.uk">
                <display-name>BBC One</display-name>
              </channel>
              <programme start="$start" stop="$stop" channel="bbc1.uk">
                <title>Test News</title>
              </programme>
            </tv>
        """.trimIndent()
        val tempFile = java.io.File.createTempFile("epg", ".xml")
        tempFile.writeText(xml)
        
        try {
            val ingested = epgRepository.ingestUrl("p1", "file://${tempFile.absolutePath}", 0, "test")
                .getOrThrow()
            assertEquals("one programme fanned out to two channels", 2, ingested)
            
            // Validate that BOTH channels received the programme!
            val p1 = epgRepository.programsFor("ch1", 0L, Long.MAX_VALUE)
            val p2 = epgRepository.programsFor("ch2", 0L, Long.MAX_VALUE)
            
            assertEquals(1, p1.size)
            assertEquals(1, p2.size)
            assertEquals("Test News", p1[0].title)
            assertEquals("Test News", p2[0].title)
            // They should have unique PK IDs
            assertTrue(p1[0].id.contains(":ch1:"))
            assertTrue(p2[0].id.contains(":ch2:"))
        } finally {
            tempFile.delete()
        }
    }
}
