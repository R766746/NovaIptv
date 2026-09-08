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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogSearchDaoTest {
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
    fun resolvedSearchUsesProviderFtsAndStillFindsLocalOverrides() = runBlocking {
        database.channels().upsertAll(
            listOf(
                channel("provider", "தமிழ் செய்திகள்", "News"),
                channel("override", "Provider Two", "General"),
                channel("hidden", "தமிழ் Hidden", "News", hidden = true),
            ),
        )
        database.channelOverrides().upsert(
            ChannelOverrideEntity(
                channelId = "override",
                playlistId = PLAYLIST_ID,
                displayName = "Local Cinema",
                customGroupName = "My Movies",
            ),
        )

        val provider = database.channels().searchResolved(PLAYLIST_ID, "தமிழ்*", "%தமிழ்%")
        val overrideName = database.channels().searchResolved(PLAYLIST_ID, "Local*", "%Local%")
        val overrideGroup = database.channels().searchResolved(PLAYLIST_ID, "Movies*", "%Movies%")

        assertEquals(listOf("provider"), provider.map { it.id })
        assertEquals(listOf("override"), overrideName.map { it.id })
        assertEquals(listOf("override"), overrideGroup.map { it.id })
    }

    private fun channel(
        id: String,
        name: String,
        group: String,
        hidden: Boolean = false,
    ) = ChannelEntity.from(
        Channel(
            id = id,
            playlistId = PLAYLIST_ID,
            number = id.length,
            name = name,
            groupName = group,
            streamUrl = "https://example.test/$id.m3u8",
            hidden = hidden,
        ),
    )

    companion object {
        private const val PLAYLIST_ID = "playlist"
    }
}
