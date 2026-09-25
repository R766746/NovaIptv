package com.nova.iptv.data.remote

import android.content.Context
import com.nova.iptv.R
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import dagger.hilt.android.qualifiers.ApplicationContext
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
    @ApplicationContext private val context: Context,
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
                return publish(
                    ArtworkEnrichStatus(message = context.getString(R.string.artwork_enrich_all_have_posters)),
                )
            }
            val take = (limit ?: totalMissing).coerceAtMost(totalMissing)
            val missing = playlists.missingWithoutPoster(pid, take)
            if (missing.isEmpty()) {
                return publish(
                    ArtworkEnrichStatus(message = context.getString(R.string.artwork_enrich_all_have_posters)),
                )
            }
            publish(
                ArtworkEnrichStatus(
                    running = true,
                    message = context.getString(R.string.artwork_enrich_progress, 0, missing.size, 0),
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
                            message = context.getString(
                                R.string.artwork_enrich_progress,
                                checked,
                                missing.size,
                                saved,
                            ),
                        ),
                    )
                }
                delay(80)
            }
            val still = playlists.countMissingPosters(pid)
            val message = when {
                saved > 0 && still == 0 ->
                    context.getString(R.string.artwork_enrich_saved_complete, saved)
                saved > 0 ->
                    context.getString(R.string.artwork_enrich_saved_partial, saved, still)
                else ->
                    context.getString(R.string.artwork_enrich_none_found, missing.size, still)
            }
            return publish(ArtworkEnrichStatus(message = message))
        } catch (t: Throwable) {
            Timber.e(t, "artwork enrich failed")
            return publish(
                ArtworkEnrichStatus(message = context.getString(R.string.artwork_enrich_stopped)),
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
