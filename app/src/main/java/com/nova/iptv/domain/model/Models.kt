package com.nova.iptv.domain.model

import androidx.compose.runtime.Immutable

/**
 * Domain models for NovaIptv. These are UI/use-case facing copies of Room rows.
 */
enum class PlaylistType { M3U, XTREAM, FILE, STALKER, ONE_STREAM }

val PlaylistType.isXtreamLike: Boolean get() = this == PlaylistType.XTREAM || this == PlaylistType.ONE_STREAM

enum class VodKind { MOVIE, SERIES }

@Immutable
data class CatalogGroup(val name: String, val count: Int)

enum class RecordingStatus { SCHEDULED, RECORDING, COMPLETED, FAILED }

/** Stable, credential-safe recording failure codes persisted in Room. */
enum class RecordingFailureReason {
    NONE,
    MISSED,
    START_BLOCKED,
    CHANNEL_UNAVAILABLE,
    OUTPUT_UNAVAILABLE,
    OUTPUT_MISSING,
    STORAGE_FULL,
    STORAGE_PERMISSION,
    ENCRYPTED_STREAM,
    STREAM_HTTP,
    STREAM_EMPTY,
    STREAM_INTERRUPTED,
    CONFLICT,
    UNKNOWN,
}

enum class RecordingRecurrence { DAILY, WEEKLY }

enum class WatchKind { LIVE, MOVIE, SERIES, CATCHUP, RECORDING, STREAM, LOCAL_MEDIA }

@Immutable
data class Playlist(
    val id: String,
    val name: String,
    val type: PlaylistType,
    val url: String = "",
    val username: String = "",
    /** Runtime-only credential resolved from the password vault; never stored in Room. */
    val resolvedPassword: String = "",
    val epgUrl: String = "",
    val userAgent: String = DEFAULT_UA,
    val referrer: String = "",
    val lastUpdate: Long = 0L,
    val autoUpdate: Boolean = true,
    val updateIntervalHours: Int = 12,
    val enabled: Boolean = true,
    val sortOrder: Int = Int.MAX_VALUE,
    val portal: String = "",
) {
    companion object {
        const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 12; SHIELD Android TV) AppleWebKit/537.36 Chrome/120.0.0.0 Safari/537.36"
    }
}

@Immutable
data class PlaylistLibrary(
    val id: String,
    val name: String,
    val playlistIds: List<String>,
)

@Immutable
data class BrowsingScope(
    val id: String,
    val name: String,
    val library: Boolean,
    val sourceCount: Int,
)

object BrowsingScopeId {
    private const val LIBRARY_PREFIX = "library:"

    fun library(libraryId: String): String = "$LIBRARY_PREFIX$libraryId"
    fun libraryId(scopeId: String): String? =
        scopeId.removePrefix(LIBRARY_PREFIX).takeIf { scopeId.startsWith(LIBRARY_PREFIX) && it.isNotBlank() }
}

@Immutable
data class ProviderConnectionLimits(
    val reported: Map<String, Int> = emptyMap(),
    val manual: Map<String, Int> = emptyMap(),
) {
    fun reportedFor(playlistId: String): Int? = reported[playlistId]?.takeIf { it > 0 }

    fun manualFor(playlistId: String): Int? = manual[playlistId]?.takeIf { it > 0 }

    fun effectiveFor(playlistId: String): Int? = manualFor(playlistId) ?: reportedFor(playlistId)

    /**
     * The only provider limit allowed to cap simultaneous playback.
     *
     * Xtream's reported `max_connections` is useful account information, but
     * providers do not enforce it consistently. Treating it as a hard limit can
     * disable streams that the provider would otherwise serve, so only an
     * explicit user override is enforced.
     */
    fun enforcedFor(playlistId: String): Int? = manualFor(playlistId)
}

@Immutable
data class ProviderAccountStatus(
    val playlistId: String,
    val accountStatus: String,
    val expiresAtMs: Long? = null,
    val maxConnections: Int? = null,
    val activeConnections: Int? = null,
    val trial: Boolean? = null,
    val allowedFormats: List<String> = emptyList(),
    val serverTimezone: String = "",
    val latencyMs: Long,
    val checkedAtMs: Long,
) {
    val daysUntilExpiration: Long?
        get() = expiresAtMs?.let { exp ->
            val diffMs = exp - System.currentTimeMillis()
            (diffMs / (1000L * 60 * 60 * 24)).coerceAtLeast(0L)
        }

    val isExpired: Boolean
        get() = expiresAtMs?.let { it < System.currentTimeMillis() } ?: false

    val isExpiringSoon: Boolean
        get() = expiresAtMs?.let { exp ->
            val diffMs = exp - System.currentTimeMillis()
            diffMs in 0..(7L * 24 * 60 * 60 * 1000)
        } ?: false
}

@Immutable
data class Channel(
    val id: String,
    val playlistId: String,
    val number: Int,
    val name: String,
    val groupName: String,
    val logoUrl: String = "",
    val logoText: String = "",
    val logoColor: Int = 0xFFC9A36A.toInt(),
    val streamUrl: String,
    val epgId: String = "",
    val catchup: Boolean = false,
    val catchupDays: Int = 0,
    val catchupSource: String = "",
    val timeshift: String = "",
    val userAgent: String = "",
    val referrer: String = "",
    val favorite: Boolean = false,
    val hidden: Boolean = false,
    val locked: Boolean = false,
    val userOrder: Int = 0,
    val xtreamStreamId: String = "",
)

@Immutable
data class ChannelOverride(
    val channelId: String,
    val playlistId: String,
    val displayName: String = "",
    val customGroupName: String = "",
    val customNumber: Int? = null,
)

@Immutable
data class ChannelLocalState(
    val channelId: String,
    val playlistId: String,
    val hidden: Boolean = false,
    val locked: Boolean = false,
)

@Immutable
data class ChannelEditorItem(
    val channel: Channel,
    val providerName: String,
    val providerGroupName: String,
    val providerNumber: Int = channel.number,
    val nameOverridden: Boolean,
    val groupOverridden: Boolean,
    val numberOverridden: Boolean = false,
)

@Immutable
data class VirtualGroup(
    val id: String,
    val name: String,
    val sortOrder: Int = 0,
    val channelCount: Int = 0,
    val createdAtMs: Long = 0L,
)

@Immutable
data class VirtualGroupChannel(
    val groupId: String,
    val channelId: String,
    val playlistId: String,
    val position: Int,
    val addedAtMs: Long = 0L,
)

enum class ChannelEditorFilter { ALL, VISIBLE, HIDDEN }

@Immutable
data class ChannelGroupEditorItem(
    val name: String,
    val count: Int,
    val pinned: Boolean = false,
)

@Immutable
data class Program(
    val id: String,
    val channelId: String,
    val title: String,
    val description: String = "",
    val category: String = "",
    val startMs: Long,
    val endMs: Long,
    val catchup: Boolean = false,
    val subTitle: String = "",
    val episode: String = "",
    val rating: String = "",
    val categories: List<String> = emptyList(),
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
    fun progress(now: Long): Float {
        if (durationMs <= 0L) return 0f
        return ((now - startMs).toFloat() / durationMs).coerceIn(0f, 1f)
    }
    fun isNow(now: Long): Boolean = now in startMs until endMs
    fun isPast(now: Long): Boolean = endMs <= now

    fun toCoreDomain(): com.nova.iptv.domain.model.Program = com.nova.iptv.domain.model.Program(
        id = id,
        channelId = channelId,
        title = title,
        description = description,
        category = category,
        startMs = startMs,
        endMs = endMs,
        catchup = catchup,
        subTitle = subTitle,
        episode = episode,
        rating = rating,
        categories = categories,
    )
}

@Immutable
data class NowNext(
    val now: Program?,
    val next: Program?,
) {
    fun toCoreDomain(): com.nova.iptv.domain.model.NowNext = com.nova.iptv.domain.model.NowNext(
        now = now?.toCoreDomain(),
        next = next?.toCoreDomain(),
    )
}

@Immutable
data class EpgSource(
    val id: String,
    val playlistId: String,
    val url: String,
    val enabled: Boolean = true,
    val timeShiftHours: Int = 0,
    val name: String = "",
) {
    fun toCoreDomain(): com.nova.iptv.domain.model.EpgSource = com.nova.iptv.domain.model.EpgSource(
        id = id,
        playlistId = playlistId,
        url = url,
        enabled = enabled,
        timeShiftHours = timeShiftHours,
        name = name,
    )
}

data class VodItem(
    val id: String,
    val playlistId: String,
    val kind: VodKind,
    val title: String,
    val year: Int = 0,
    val rating: String = "",
    val durationMin: Int = 0,
    val genres: List<String> = emptyList(),
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val description: String = "",
    val cast: List<String> = emptyList(),
    val director: String = "",
    val streamUrl: String = "",
    val tmdbId: String = "",
    val watchlist: Boolean = false,
    val localRating: Float = 0f,
    val xtreamId: String = "",
    /** Provider "date added" in epoch millis. 0 when unknown. */
    val addedMs: Long = 0L,
    /** Full calendar release / first-air date. 0 when only [year] is known. */
    val releaseMs: Long = 0L,
    /** Semantic genres supplied by the provider (Action, Comedy, Horror, etc.). */
    val metadataGenres: List<String> = emptyList(),
) {
    val genresCsv: String get() = genres.joinToString(",")
    val metadataGenresCsv: String get() = metadataGenres.joinToString(",")
    val castCsv: String get() = cast.joinToString(",")
    fun dateLabel(nowMs: Long = System.currentTimeMillis()): String =
        com.nova.iptv.core.util.ReleaseDates.label(releaseMs, year, nowMs)
}

@Immutable
data class Episode(
    val id: String,
    val seriesId: String,
    val season: Int,
    val episode: Int,
    val title: String,
    val durationMin: Int = 0,
    val description: String = "",
    val streamUrl: String = "",
    val progress: Float = 0f,
    /** Episode air / release date. 0 when the provider did not send one. */
    val airMs: Long = 0L,
)

@Immutable
data class Recording(
    val id: String,
    val title: String,
    val channelId: String,
    val programId: String,
    val startMs: Long,
    val endMs: Long,
    val status: RecordingStatus,
    val fileUri: String = "",
    val bytes: Long = 0L,
    val ruleId: String = "",
    val failureReason: RecordingFailureReason = RecordingFailureReason.NONE,
    val retryCount: Int = 0,
    val failedAtMs: Long = 0L,
)

@Immutable
data class RecordingRule(
    val id: String,
    val channelId: String,
    val channelName: String,
    val title: String,
    val anchorStartMs: Long,
    val durationMinutes: Int,
    val recurrence: RecordingRecurrence,
    val nextStartMs: Long,
    val enabled: Boolean = true,
    val createdAtMs: Long,
)

@Immutable
data class SeriesRecordingRule(
    val id: String,
    val channelId: String,
    val channelName: String,
    val seriesTitle: String,
    val matchKey: String,
    val nextStartMs: Long = 0L,
    val lastHandledStartMs: Long = 0L,
    val enabled: Boolean = true,
    val createdAtMs: Long,
)

@Immutable
data class ProgramReminder(
    val id: String,
    val channelId: String,
    val programId: String,
    val title: String,
    val channelName: String,
    val startMs: Long,
    val notifyAtMs: Long,
)

@Immutable
data class WatchHistory(
    val id: String,
    val kind: WatchKind,
    val refId: String,
    val title: String,
    val subtitle: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val atMs: Long,
    val artwork: String = "",
) {
    val fraction: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    /** Keep earlier progress when a later write (e.g. opening the player) has no clock yet. */
    fun mergePreservingProgress(existing: WatchHistory?): WatchHistory {
        if (existing == null) return this
        return copy(
            id = existing.id,
            positionMs = if (positionMs > 0L) positionMs else existing.positionMs,
            durationMs = if (durationMs > 0L) durationMs else existing.durationMs,
            artwork = artwork.ifBlank { existing.artwork },
            title = title.ifBlank { existing.title },
            subtitle = subtitle.ifBlank { existing.subtitle },
        )
    }

    fun isContinueCandidate(): Boolean {
        if (kind != WatchKind.MOVIE && kind != WatchKind.SERIES) return false
        return if (durationMs > 0L) fraction in 0.02f..0.95f else positionMs >= 20_000L
    }
}

// EpgSource is imported from pure :core-domain above

@Immutable
data class SearchHit(
    val kind: String,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artwork: String = "",
    val logoColor: Int = 0,
)

@Immutable
data class ImportProgress(
    val stage: Stage,
    val downloadedKb: Int = 0,
    val parsed: Int = 0,
    val total: Int = 0,
    val message: String = "",
    val liveDone: Int = 0,
    val liveTotal: Int = 0,
    val moviesDone: Int = 0,
    val moviesTotal: Int = 0,
    val seriesDone: Int = 0,
    val seriesTotal: Int = 0,
) {
    enum class Stage { CONNECTING, DOWNLOADING, PARSING, SAVING, DONE, ERROR }

    val active: Boolean get() = stage == Stage.CONNECTING || stage == Stage.DOWNLOADING ||
        stage == Stage.PARSING || stage == Stage.SAVING

    val hasKindCounts: Boolean
        get() = liveTotal > 0 || moviesTotal > 0 || seriesTotal > 0 ||
            liveDone > 0 || moviesDone > 0 || seriesDone > 0

    fun countsLine(final: Boolean = false): String = buildList {
        if (liveTotal > 0 || liveDone > 0) {
            add(if (final) "Live TVs $liveDone" else "Live TVs $liveDone/$liveTotal")
        }
        if (moviesTotal > 0 || moviesDone > 0) {
            add(if (final) "Movies $moviesDone" else "Movies $moviesDone/$moviesTotal")
        }
        if (seriesTotal > 0 || seriesDone > 0) {
            add(if (final) "Series $seriesDone" else "Series $seriesDone/$seriesTotal")
        }
    }.joinToString("  ·  ")

    fun userMessage(): String {
        val counts = countsLine(final = stage == Stage.DONE)
        return when (stage) {
            Stage.CONNECTING -> "Connecting to playlist…"
            Stage.DOWNLOADING -> when {
                counts.isNotBlank() -> "Downloading…  $counts"
                message.isNotBlank() -> "Downloading $message…"
                else -> "Downloading playlist…"
            }
            Stage.PARSING -> when {
                counts.isNotBlank() -> "Indexing…  $counts"
                parsed > 0 -> "Indexing $parsed items…"
                else -> "Indexing playlist…"
            }
            Stage.SAVING -> if (counts.isNotBlank()) "Saving…  $counts" else "Saving library…"
            Stage.DONE -> if (counts.isNotBlank()) "Update complete  ·  $counts"
                else if (parsed > 0) "Update complete · $parsed items"
                else "Update complete"
            Stage.ERROR -> "Update failed${if (message.isNotBlank()) ": $message" else ""}"
        }
    }
}

data class GuideRow(
    val channel: Channel,
    val programs: List<Program>,
    val now: Program?,
)

data class DiagnosticsSnapshot(
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val decoderCount: Int,
    val lastEpgDurationMs: Long,
    val playlistSize: Int,
    val lowRam: Boolean,
    val previewActive: Boolean,
    val multiViewActive: Int,
    val channelCount: Int = 0,
    val movieCount: Int = 0,
    val seriesCount: Int = 0,
    val databaseMb: Long = 0,
    val imageCacheMb: Long = 0,
    val physicalRamMb: Long = 0,
    val heapClassMb: Int = 0,
    val vaultFallback: Boolean = false,
)
