package com.nova.iptv

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.entity.PlaylistEntity
import com.nova.iptv.data.local.entity.PlaylistLibraryEntity
import com.nova.iptv.data.local.entity.PlaylistLibrarySourceEntity
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaylistLibraryDaoTest {
    private lateinit var database: NovaDatabase

    @Before
    fun openDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NovaDatabase::class.java,
        ).build()
    }

    @After
    fun closeDatabase() = database.close()

    @Test
    fun playlistUpdatePreservesMembershipAndDeleteCascadesIt() = runBlocking {
        val playlist = PlaylistEntity.from(Playlist("source", "Source", PlaylistType.M3U))
        database.playlists().upsert(playlist)
        database.playlistLibraries().upsertLibrary(PlaylistLibraryEntity("library", "Combined"))
        database.playlistLibraries().insertSources(
            listOf(PlaylistLibrarySourceEntity("library", "source", 0)),
        )

        database.playlists().upsert(playlist.copy(name = "Renamed"))
        assertEquals(
            listOf("source"),
            database.playlistLibraries().observeAllMemberships().first().map { it.playlistId },
        )

        database.playlists().delete("source")
        assertEquals(emptyList<String>(), database.playlistLibraries().observeAllMemberships().first().map { it.playlistId })
    }
}
