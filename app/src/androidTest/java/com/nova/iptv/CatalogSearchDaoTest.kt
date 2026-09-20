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

/**
 * Locks in the search-lane contract the catalog search depends on:
 * provider text is found through FTS, local renames/custom groups through the override lane,
 * and neither lane ever surfaces a hidden channel.
 */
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
    fun nameLaneFindsProviderFtsMatchesAndSkipsHiddenChannels() = runBlocking {
        seed()

        val hits = database.channels().searchFtsByName(SCOPE, "தமிழ்*", limit = 50)

        assertEquals(listOf("provider"), hits.map { it.id })
    }

    @Test
    fun groupLaneMatchesProviderGroupsAndSkipsHiddenChannels() = runBlocking {
        seed()

        val hits = database.channels().searchFtsByGroup(SCOPE, "News*", limit = 50)

        assertEquals(listOf("provider"), hits.map { it.id })
    }

    @Test
    fun overrideLaneFindsLocalRenamesAndCustomGroups() = runBlocking {
        seed()

        val byName = database.channelOverrides().searchIds(SCOPE, "%Local%", limit = 50)
        val byGroup = database.channelOverrides().searchIds(SCOPE, "%My Movies%", limit = 50)

        assertEquals(listOf("override"), byName)
        assertEquals(listOf("override"), byGroup)
        // The provider FTS never sees the local rename; the override lane plus byIds resolves it.
        assertEquals(
            listOf("override"),
            database.channels().byIds(byName).map { it.id },
        )
    }

    @Test
    fun vodLaneMatchesOnlyTheRequestedKind() = runBlocking {
        seed()

        val movies = database.vod().searchFts(SCOPE, kind = "MOVIE", match = "Local*", limit = 50)
        val series = database.vod().searchFts(SCOPE, kind = "SERIES", match = "Local*", limit = 50)

        assertEquals(1, movies.size)
        assertEquals(1, series.size)
        assertEquals("MOVIE", movies.first().kind)
        assertEquals("SERIES", series.first().kind)
    }

    private suspend fun seed() {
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
        database.vod().upsertAll(
            listOf(
                vod("movie-local", "Local Cinema", "MOVIE"),
                vod("series-local", "Local Cinema Series", "SERIES"),
            ),
        )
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

    private fun vod(id: String, title: String, kind: String) =
        com.nova.iptv.data.local.entity.VodEntity(
            id = id,
            playlistId = PLAYLIST_ID,
            kind = kind,
            title = title,
            year = 2024,
            rating = "",
            durationMin = 90,
            genresCsv = "Drama",
            posterUrl = "",
            backdropUrl = "",
            description = "",
            castCsv = "",
            director = "",
            streamUrl = "https://example.test/$id.mp4",
            tmdbId = "",
        )

    companion object {
        private const val PLAYLIST_ID = "playlist"
        private val SCOPE = listOf(PLAYLIST_ID)
    }
}
