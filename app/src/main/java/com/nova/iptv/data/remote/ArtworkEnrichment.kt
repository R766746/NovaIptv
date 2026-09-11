package com.nova.iptv.data.remote

import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import timber.log.Timber

data class ArtworkEnrichStatus(
    val running: Boolean = false,
    val message: String = "",
)

/**
 * Shared poster lookup used by Settings ("Fill missing posters") and the idle
 * [ArtworkEnrichWorker]. A mutex keeps the two from hitting the same titles.
 */
@Singleton
class ArtworkEnrichment @Inject constructor(
    private val playlists: PlaylistRepository,
    private val artwork: ArtworkResolver,
    private val settings: SettingsRepository,
) {
    private val mutex = Mutex()
    private val _status = MutableStateFlow(ArtworkEnrichStatus())
    val status: StateFlow<ArtworkEnrichStatus> = _status.asStateFlow()

    val isRunning: Boolean get() = _status.value.running

    suspend fun fillAll(): ArtworkEnrichStatus = run(limit = null)

    suspend fun fillBatch(limit: Int): ArtworkEnrichStatus = run(limit = limit.coerceAtLeast(1))

    private suspend fun run(limit: Int?): ArtworkEnrichStatus {
        if (!mutex.tryLock()) return _status.value
        try {
            val pid = resolvePlaylistId()
            val totalMissing = playlists.countMissingPosters(pid)
            if (totalMissing == 0) {
                return publish(ArtworkEnrichStatus(message = "Every title already has a poster."))
            }
            val take = (limit ?: totalMissing).coerceAtMost(totalMissing)
            val missing = playlists.missingWithoutPoster(pid, take)
            if (missing.isEmpty()) {
                return publish(ArtworkEnrichStatus(message = "Every title already has a poster."))
            }
            publish(
                ArtworkEnrichStatus(
                    running = true,
                    message = "Looking up posters… 0 of ${missing.size} missing titles checked.",
                ),
            )
            var saved = 0
            missing.forEachIndexed { index, item ->
                runCatching {
                    val hit = artwork.find(
                        item.title,
                        item.year.takeIf { it > 0 },
                        item.kind.name == "MOVIE",
                    ) ?: return@runCatching
                    playlists.saveVodDetails(
                        item.copy(
                            posterUrl = hit.posterUrl,
                            backdropUrl = hit.backdropUrl.ifBlank { item.backdropUrl },
                            tmdbId = hit.tmdbId.ifBlank { item.tmdbId },
                            rating = item.rating.ifBlank { hit.rating },
                        ),
                    )
                    saved++
                }.onFailure { Timber.d(it, "artwork enrich miss for %s", item.title) }
                val checked = index + 1
                if (checked % 2 == 0 || checked == missing.size) {
                    publish(
                        ArtworkEnrichStatus(
                            running = true,
                            message = "Looking up posters… $checked of ${missing.size} missing titles checked, $saved posters saved.",
                        ),
                    )
                }
                delay(80)
            }
            val still = playlists.countMissingPosters(pid)
            val message = when {
                saved > 0 && still == 0 ->
                    "Saved $saved new posters. Every title now has artwork."
                saved > 0 ->
                    "Saved $saved new posters. $still titles still have no artwork."
                else ->
                    "Looked up ${missing.size} titles. None had artwork online. $still still missing."
            }
            return publish(ArtworkEnrichStatus(message = message))
        } catch (t: Throwable) {
            Timber.e(t, "artwork enrich failed")
            return publish(
                ArtworkEnrichStatus(message = "Poster lookup stopped. Check the connection and try again."),
            )
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun resolvePlaylistId(): String {
        val last = settings.settings.value.lastPlaylistId
        if (last.isNotBlank()) return last
        return playlists.enabledPlaylists().first().firstOrNull()?.id.orEmpty()
    }

    private fun publish(status: ArtworkEnrichStatus): ArtworkEnrichStatus {
        _status.value = status
        return status
    }
}
