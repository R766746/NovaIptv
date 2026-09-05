package com.nova.iptv

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.entity.ChannelEntity
import com.nova.iptv.data.local.entity.ChannelOverrideEntity
import com.nova.iptv.domain.model.Channel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChannelBulkEditDaoTest {
    private lateinit var database: NovaDatabase

    @Before
    fun openDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NovaDatabase::class.java,
        ).build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun batchFlagsOnlyChangeSelectedChannels() = runBlocking {
        database.channels().upsertAll(listOf(channel("one"), channel("two"), channel("three")))

        database.channels().setFavoriteByIds(listOf("one", "two"), true)
        database.channels().setHiddenByIds(listOf("two"), true)
        database.channels().setLockedByIds(listOf("one", "two"), true)

        val rows = database.channels().byIds(listOf("one", "two", "three")).associateBy { it.id }
        assertTrue(rows.getValue("one").favorite)
        assertTrue(rows.getValue("one").locked)
        assertFalse(rows.getValue("one").hidden)
        assertTrue(rows.getValue("two").favorite)
        assertTrue(rows.getValue("two").locked)
        assertTrue(rows.getValue("two").hidden)
        assertFalse(rows.getValue("three").favorite)
        assertFalse(rows.getValue("three").locked)
        assertFalse(rows.getValue("three").hidden)
    }

    @Test
    fun overrideBatchCanUpdateAndRemoveSelectedRows() = runBlocking {
        val overrides = listOf(
            ChannelOverrideEntity("one", PLAYLIST_ID, displayName = "One", customGroupName = "News"),
            ChannelOverrideEntity("two", PLAYLIST_ID, customGroupName = "News"),
        )
        database.channelOverrides().upsertAll(overrides)

        assertEquals(2, database.channelOverrides().byChannelIds(listOf("one", "two")).size)
        database.channelOverrides().deleteByChannelIds(listOf("two"))

        val remaining = database.channelOverrides().byPlaylist(PLAYLIST_ID)
        assertEquals(listOf("one"), remaining.map { it.channelId })
        assertEquals("News", remaining.single().customGroupName)
    }

    @Test
    fun effectiveGroupLookupIncludesHiddenAndLocallyMovedChannels() = runBlocking {
        database.channels().upsertAll(listOf(channel("one"), channel("two"), channel("three")))
        database.channels().setHiddenByIds(listOf("two"), true)
        database.channelOverrides().upsertAll(
            listOf(
                ChannelOverrideEntity("one", PLAYLIST_ID, customGroupName = "Local"),
                ChannelOverrideEntity("two", PLAYLIST_ID, customGroupName = "Local"),
            ),
        )

        val rows = database.channels().allByEffectiveGroup(PLAYLIST_ID, "Local")

        assertEquals(listOf("one", "two"), rows.map { it.id })
        assertTrue(rows.single { it.id == "two" }.hidden)
    }

    private fun channel(id: String) = ChannelEntity.from(
        Channel(
            id = id,
            playlistId = PLAYLIST_ID,
            number = id.length,
            name = id,
            groupName = "Provider",
            streamUrl = "https://example.test/$id.m3u8",
        ),
    )

    companion object {
        private const val PLAYLIST_ID = "playlist"
    }
}
