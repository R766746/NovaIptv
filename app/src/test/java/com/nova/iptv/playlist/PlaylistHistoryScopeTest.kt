package com.nova.iptv.playlist

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistHistoryScopeTest {
    @Test
    fun historyIsRestrictedToTheRequestedPlaylistAndIncludesEpisodes() = runBlocking {
        val first = "playlist-one"
        val second = "playlist-two"
        val repo = FakePlaylistRepository()
        repo.seed(
            playlistRows = listOf(
                Playlist(first, "One", PlaylistType.M3U),
                Playlist(second, "Two", PlaylistType.M3U),
            ),
            channels = listOf(
                channel("channel-one", first, at = 1),
                channel("channel-two", second, at = 2),
            ),
            vod = listOf(
                vod("series-one", first, VodKind.SERIES),
                vod("series-two", second, VodKind.SERIES),
                vod("movie-one", first, VodKind.MOVIE),
            ),
            episodes = listOf(
                Episode("episode-one", "series-one", 1, 2, "Episode one", streamUrl = "http://one/episode"),
                Episode("episode-two", "series-two", 1, 2, "Episode two", streamUrl = "http://two/episode"),
            ),
            history = listOf(
                history("episode-one", WatchKind.SERIES, at = 40),
                history("channel-two", WatchKind.LIVE, at = 30),
                history("movie-one", WatchKind.MOVIE, at = 20),
                history("episode-two", WatchKind.SERIES, at = 10),
            ),
        )

        val scoped = repo.historyForPlaylist(first, limit = 20)

        assertEquals(listOf("episode-one", "movie-one"), scoped.map { it.refId })
        assertFalse(scoped.any { it.refId == "episode-two" })
        assertFalse(scoped.any { it.refId == "channel-two" })
    }

    @Test
    fun boundedRecommendationSnapshotsStayWithinTheActivePlaylist() = runBlocking {
        val first = "playlist-one"
        val second = "playlist-two"
        val repo = FakePlaylistRepository()
        repo.seed(
            playlistRows = listOf(
                Playlist(first, "One", PlaylistType.M3U),
                Playlist(second, "Two", PlaylistType.M3U),
            ),
            channels = listOf(
                channel("channel-one", first, at = 1),
                channel("channel-two", second, at = 2),
            ),
            vod = listOf(
                vod("movie-one", first, VodKind.MOVIE),
                vod("movie-two", second, VodKind.MOVIE),
                vod("series-one", first, VodKind.SERIES),
            ),
            episodes = listOf(
                Episode("episode-one", "series-one", 1, 1, "Episode one"),
            ),
        )

        assertEquals(listOf("channel-one"), repo.snapshotChannelsByIds(first, listOf("channel-one", "channel-two")).map { it.id })
        assertEquals(listOf("movie-one", "series-one"), repo.snapshotVodByIds(first, listOf("movie-one", "movie-two", "series-one")).map { it.id })
        assertEquals(listOf("episode-one"), repo.episodesByIds(first, listOf("episode-one")).map { it.id })
        assertTrue(repo.snapshotVodLimited(first, VodKind.MOVIE.name, 1).all { it.playlistId == first })
    }

    @Test
    fun historyLimitAndOrderingAreStable() = runBlocking {
        val playlist = "playlist-one"
        val repo = FakePlaylistRepository()
        repo.seed(
            channels = listOf(channel("channel", playlist, at = 1)),
            history = listOf(
                history("channel", WatchKind.LIVE, at = 1),
                history("channel", WatchKind.LIVE, at = 3),
            ),
        )

        val result = repo.historyForPlaylist(playlist, limit = 1)

        assertEquals(1, result.size)
        assertTrue(result.single().atMs == 3L)
    }

    private fun channel(id: String, playlistId: String, at: Int): Channel = Channel(
        id = id,
        playlistId = playlistId,
        number = at,
        name = id,
        groupName = "News",
        streamUrl = "http://$id/stream",
    )

    private fun vod(id: String, playlistId: String, kind: VodKind): VodItem = VodItem(
        id = id,
        playlistId = playlistId,
        kind = kind,
        title = id,
        genres = listOf("Drama"),
        streamUrl = "http://$id/stream",
    )

    private fun history(refId: String, kind: WatchKind, at: Int): WatchHistory = WatchHistory(
        id = "history-$refId-$at",
        kind = kind,
        refId = refId,
        title = refId,
        atMs = at.toLong(),
    )
}
