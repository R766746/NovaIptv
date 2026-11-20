package com.nova.iptv.data.playlist

import com.nova.iptv.core.util.ReleaseDates
import com.nova.iptv.data.remote.XtreamSeriesInfo
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.VodItem

/**
 * Turns an Xtream `get_series_info` answer into the episode rows Vesper stores. Shared by the
 * details screen and the playlist refresh that updates followed series ([NewEpisodeRefresher]).
 * Stream addresses are built in their stored (credential-free) form.
 */
internal object XtreamSeriesEpisodes {

    fun map(series: VodItem, base: String, result: XtreamSeriesInfo, defaultTitle: (Int) -> String): List<Episode> =
        result.episodes.orEmpty().flatMap { (seasonKey, list) ->
            list.mapIndexed { index, ep ->
                val episodeId = ep.id.orEmpty()
                val ext = ep.container_extension.orEmpty().ifBlank { "mp4" }
                Episode(
                    id = "${series.id}:episode:$episodeId",
                    seriesId = series.id,
                    season = ep.season ?: seasonKey.toIntOrNull() ?: 0,
                    episode = ep.episodeNum ?: index + 1,
                    title = ep.title.orEmpty().ifBlank { defaultTitle(index + 1) },
                    durationMin = durationMinutes(ep.resolvedDuration()),
                    description = ep.resolvedPlot(),
                    streamUrl = XtreamUrls.seriesStored(base, episodeId, ext),
                    airMs = ReleaseDates.parse(ep.resolvedAirDate()),
                )
            }
        }

    /** "01:42:10" → 102, "45:00" → 45, "52 min" → 52. */
    fun durationMinutes(raw: String?): Int {
        val parts = raw.orEmpty().split(':')
        return when (parts.size) {
            3 -> (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0)
            2 -> parts[0].toIntOrNull() ?: 0
            else -> raw.orEmpty().filter(Char::isDigit).toIntOrNull() ?: 0
        }
    }
}
