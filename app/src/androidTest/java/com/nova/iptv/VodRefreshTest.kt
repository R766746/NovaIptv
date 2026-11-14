package com.nova.iptv

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nova.iptv.data.local.NovaDatabase
import com.nova.iptv.data.local.PasswordVault
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistOperationGate
import com.nova.iptv.data.playlist.PlaylistRepositoryImpl
import com.nova.iptv.data.recordings.RecordingRepository
import com.nova.iptv.data.recordings.RecordingSessionRegistry
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A movie/series refresh writes in place when the provider kept its order, and must read exactly
 * like a full rewrite either way: same rows, provider order, local state kept.
 */
@RunWith(AndroidJUnit4::class)
class VodRefreshTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: NovaDatabase
    private lateinit var repo: PlaylistRepositoryImpl
    private val playlist = Playlist(id = "P", name = "Refresh test", type = PlaylistType.M3U, url = "http://example.invalid/p.m3u")

    @Before
    fun open() {
        database = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java).build()
        val vault = PasswordVault(context)
        val settings = SettingsRepository(context, vault)
        repo = PlaylistRepositoryImpl(
            context,
            database,
            vault,
            settings,
            RecordingRepository(database, settings, RecordingSessionRegistry(), context),
            PlaylistOperationGate(),
        )
    }

    @After
    fun close() {
        database.close()
    }

    @Test
    fun unchangedRefreshKeepsEveryRowAndAppendsNewOnes() = runBlocking {
        save(movies("a", "b", "c"), isNew = true)
        database.vod().setWatchlist("P:b", true)
        val before = database.vod().byKind("P", "MOVIE")

        save(movies("a", "b", "c", "d"))

        val after = database.vod().byKind("P", "MOVIE")
        assertEquals(listOf("P:a", "P:b", "P:c", "P:d"), after.map { it.id })
        // Stored rows were not rewritten: same pks, watchlist kept.
        assertEquals(before.map { it.pk }, after.take(3).map { it.pk })
        assertEquals(true, after.single { it.id == "P:b" }.watchlist)
    }

    @Test
    fun changedAndRemovedRowsAreApplied() = runBlocking {
        save(movies("a", "b", "c"), isNew = true)

        save(listOf(movie("a"), movie("c").copy(title = "Renamed")))

        val after = database.vod().byKind("P", "MOVIE")
        assertEquals(listOf("P:a", "P:c"), after.map { it.id })
        assertEquals("Renamed", after.last().title)
        assertEquals(1, database.vod().searchFts(listOf("P"), "MOVIE", "Renamed*", 10).size)
    }

    @Test
    fun reorderedProviderListIsRewrittenInProviderOrder() = runBlocking {
        save(movies("a", "b", "c"), isNew = true)
        database.vod().setWatchlist("P:a", true)

        save(movies("c", "new", "a", "b"))

        val after = database.vod().byKind("P", "MOVIE")
        assertEquals(listOf("P:c", "P:new", "P:a", "P:b"), after.map { it.id })
        assertEquals(true, after.single { it.id == "P:a" }.watchlist)
    }

    @Test
    fun failedCatalogResponseKeepsThePreviousRows() = runBlocking {
        save(movies("a", "b"), isNew = true)

        repo.saveImported(playlist, emptyList(), emptyList(), replaceVod = false)

        assertEquals(listOf("P:a", "P:b"), database.vod().byKind("P", "MOVIE").map { it.id })
    }

    private suspend fun save(vod: List<VodItem>, isNew: Boolean = false) =
        repo.saveImported(playlist, emptyList(), vod, isNew = isNew)

    private fun movies(vararg keys: String) = keys.map(::movie)

    private fun movie(key: String) = VodItem(
        id = "P:$key",
        playlistId = "P",
        kind = VodKind.MOVIE,
        title = "Movie $key",
        addedMs = 1_000L,
    )
}
