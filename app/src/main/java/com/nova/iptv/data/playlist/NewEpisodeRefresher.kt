package com.nova.iptv.data.playlist

import android.content.Context
import com.nova.iptv.R
import com.nova.iptv.core.perf.ProviderConnectionCoordinator
import com.nova.iptv.data.remote.XtreamApi
import com.nova.iptv.domain.model.WatchKind
import com.nova.iptv.domain.smart.NewEpisodeRefreshPlan
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The provider's `last_modified` stamp of each followed series, as seen at the last playlist
 * refresh. Small (at most [NewEpisodeRefreshPlan.MAX_TRACKED] entries per playlist), local, never
 * logged. Kept in preferences rather than the Room schema: it is a cache that can be lost at no cost
 * (the next refresh only re-learns the stamps).
 */
@Singleton
class SeriesUpdateStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("series_updates", Context.MODE_PRIVATE)

    fun stamps(seriesIds: Collection<String>): Map<String, Long> =
        seriesIds.mapNotNull { id -> prefs.getLong(id, 0L).takeIf { it > 0 }?.let { id to it } }.toMap()

    /** Replaces the remembered stamps of [playlistId]'s series with [stamps]. */
    fun replace(playlistId: String, stamps: Map<String, Long>) {
        val prefix = "$playlistId:"
        val edit = prefs.edit()
        prefs.all.keys.filter { it.startsWith(prefix) && it !in stamps }.forEach(edit::remove)
        stamps.forEach { (id, stamp) -> edit.putLong(id, stamp) }
        edit.apply()
    }
}

/**
 * During an Xtream playlist refresh, re-downloads the episode list of the viewer's recently watched
 * series whose `last_modified` changed (see [NewEpisodeRefreshPlan]), so "New Episodes" on Home can
 * show episodes the provider added. Home itself never goes to the network.
 *
 * Connection-safe: it does nothing while any stream holds a provider connection (playback, preview,
 * multi-view or a recording), and leaves the remembered stamps unchanged so the next refresh tries
 * again. Requests are sequential and bounded. Nothing about the series or the account is logged.
 */
@Singleton
class NewEpisodeRefresher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: PlaylistRepository,
    private val xtreamApi: XtreamApi,
    private val connections: ProviderConnectionCoordinator,
    private val store: SeriesUpdateStore,
) {

    /**
     * @param stamps `last_modified` (ms) by series id, from the bulk series list just downloaded.
     */
    suspend fun afterImport(playlistId: String, base: String, username: String, password: String, stamps: Map<String, Long>) {
        if (stamps.isEmpty() || password.isBlank()) return
        try {
            val watched = recentlyWatchedSeries(playlistId)
            if (watched.isEmpty()) return
            val plan = NewEpisodeRefreshPlan.plan(watched, store.stamps(watched), stamps)
            if (plan.fetch.isNotEmpty() && streamActive()) return
            val api = "${base.trimEnd('/')}/player_api.php"
            var fetched = 0
            for (seriesId in plan.fetch) {
                if (streamActive()) return
                val series = repo.getVod(seriesId) ?: continue
                if (series.xtreamId.isBlank()) continue
                val result = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                    runCatching { xtreamApi.seriesInfo(api, username, password, seriesId = series.xtreamId) }.getOrNull()
                } ?: continue
                val episodes = XtreamSeriesEpisodes.map(series, base.trimEnd('/'), result) { number ->
                    context.getString(R.string.episode_default_title, number)
                }
                if (episodes.isNotEmpty()) {
                    repo.saveVodDetails(series, episodes)
                    fetched++
                }
            }
            store.replace(playlistId, plan.remember)
            Timber.i("new episodes: %d followed series, %d refreshed", plan.remember.size, fetched)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Timber.w("new episodes refresh skipped: %s", error.javaClass.simpleName)
        }
    }

    /** Series of [playlistId] the viewer watched, most recent first. */
    private suspend fun recentlyWatchedSeries(playlistId: String): List<String> {
        val prefix = "$playlistId:"
        return repo.history(HISTORY_SCAN).first().asSequence()
            .filter { it.kind == WatchKind.SERIES }
            .toList()
            .mapNotNull { entry -> entry.seriesId.ifBlank { repo.getEpisode(entry.targetId)?.seriesId.orEmpty() }.takeIf(String::isNotBlank) }
            .filter { it.startsWith(prefix) }
            .distinct()
            .take(NewEpisodeRefreshPlan.MAX_TRACKED)
    }

    private fun streamActive(): Boolean = connections.activeLeases.value.values.any { it.isNotEmpty() }

    private companion object {
        const val HISTORY_SCAN = 200
        const val FETCH_TIMEOUT_MS = 20_000L
    }
}
