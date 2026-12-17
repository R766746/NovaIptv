package com.nova.iptv.data.player

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Outcome of attaching a downloaded subtitle, as confirmed by the player's tracks. */
enum class SideloadResult {
    /** The track loaded and is selected. */
    ATTACHED,

    /** Playback moved to another item (or player) first; nothing was attached. */
    WRONG_ITEM,

    /** No player or media item to attach to. */
    NO_PLAYER,

    /** The track appeared but the device/Media3 cannot render this format. */
    UNSUPPORTED,

    /** The track never appeared or was never selected within the time allowed. */
    NOT_LOADED,

    /** Attaching failed (exception or a playback error while loading the subtitle). */
    ERROR,
}

/** Restore the previous source if this attempt ends without confirming the replacement. */
internal suspend fun awaitSubtitleAttachment(
    outcome: CompletableDeferred<SideloadResult>,
    timeoutMs: Long,
    restoreIfCurrent: () -> Unit,
    load: () -> Unit,
): SideloadResult {
    var result: SideloadResult? = null
    try {
        load()
        val confirmed = withTimeoutOrNull(timeoutMs) { outcome.await() } ?: SideloadResult.NOT_LOADED
        result = confirmed
        return confirmed
    } finally {
        if (result != SideloadResult.ATTACHED && result != SideloadResult.WRONG_ITEM) {
            restoreIfCurrent()
        }
    }
}

/** One text track as the player reports it. Indexes point into `Player.currentTracks.groups`. */
data class TextTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val id: String?,
    val label: String?,
    val language: String?,
    val supported: Boolean,
    val selected: Boolean,
)

/**
 * Finds the side-loaded subtitle among the player's text tracks.
 *
 * The subtitle is given a unique id; Media3 may prefix it (for example "1:" for the merged
 * source), so "<prefix>:<id>" counts too. If the player reports no or a different id, the label
 * (the OpenSubtitles release name) plus language identifies it, but never a track that carries
 * the id of an earlier side-loaded subtitle.
 */
object SubtitleTrackMatcher {
    const val ID_PREFIX = "vesper-sub-"

    fun find(tracks: List<TextTrackInfo>, trackId: String, label: String, language: String): TextTrackInfo? =
        tracks.firstOrNull { it.id == trackId || it.id?.endsWith(":$trackId") == true }
            ?: tracks.firstOrNull {
                it.id?.contains(ID_PREFIX) != true && it.label == label && sameLanguage(it.language, language)
            }

    private fun sameLanguage(actual: String?, wanted: String): Boolean =
        actual.orEmpty().substringBefore('-').equals(wanted.substringBefore('-'), ignoreCase = true)
}
