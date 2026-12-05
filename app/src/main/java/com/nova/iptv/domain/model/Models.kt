package com.nova.iptv.domain.model

import androidx.compose.runtime.Immutable

val PlaylistType.isXtreamLike: Boolean get() = this == PlaylistType.XTREAM || this == PlaylistType.ONE_STREAM

object BrowsingScopeId {
    private const val LIBRARY_PREFIX = "library:"
    fun library(libraryId: String): String = "$LIBRARY_PREFIX$libraryId"
    fun libraryId(scopeId: String): String? =
        scopeId.removePrefix(LIBRARY_PREFIX).takeIf { scopeId.startsWith(LIBRARY_PREFIX) && it.isNotBlank() }
}

fun ProviderConnectionLimits.reportedFor(playlistId: String): Int? = reported[playlistId]?.takeIf { it > 0 }
fun ProviderConnectionLimits.manualFor(playlistId: String): Int? = manual[playlistId]?.takeIf { it > 0 }
fun ProviderConnectionLimits.effectiveFor(playlistId: String): Int? = manualFor(playlistId) ?: reportedFor(playlistId)
fun ProviderConnectionLimits.enforcedFor(playlistId: String): Int? = manualFor(playlistId)

val ProviderAccountStatus.daysUntilExpiration: Long?
    get() = expiresAtMs?.let { exp ->
        val diffMs = exp - System.currentTimeMillis()
        (diffMs / (1000L * 60 * 60 * 24)).coerceAtLeast(0L)
    }

val ProviderAccountStatus.isExpired: Boolean
    get() = expiresAtMs?.let { it < System.currentTimeMillis() } ?: false

val ProviderAccountStatus.isExpiringSoon: Boolean
    get() = expiresAtMs?.let { exp ->
        val diffMs = exp - System.currentTimeMillis()
        diffMs in 0..(7L * 24 * 60 * 60 * 1000)
    } ?: false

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

enum class ChannelEditorFilter { ALL, VISIBLE, HIDDEN }

@Immutable
data class ChannelGroupEditorItem(
    val name: String,
    val count: Int,
    val pinned: Boolean = false,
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

val WatchHistory.fraction: Float
    get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

fun WatchHistory.mergePreservingProgress(existing: WatchHistory?): WatchHistory {
    if (existing == null) return this
    return copy(
        id = existing.id,
        positionMs = if (positionMs > 0L) positionMs else existing.positionMs,
        durationMs = if (durationMs > 0L) durationMs else existing.durationMs,
        posterUrl = posterUrl.ifBlank { existing.posterUrl },
        title = title.ifBlank { existing.title },
        subtitle = subtitle.ifBlank { existing.subtitle },
    )
}

fun WatchHistory.isContinueCandidate(): Boolean {
    if (kind != WatchKind.MOVIE && kind != WatchKind.SERIES) return false
    return if (durationMs > 0L) fraction in 0.02f..0.95f else positionMs >= 20_000L
}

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
            add(if (final) "Live channels $liveDone" else "Live channels $liveDone/$liveTotal")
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

@Immutable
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

val VodItem.genresCsv: String get() = genres.joinToString(",")
val VodItem.metadataGenresCsv: String get() = metadataGenres.joinToString(",")
val VodItem.castCsv: String get() = cast.joinToString(",")
fun VodItem.dateLabel(nowMs: Long = System.currentTimeMillis()): String =
    com.nova.iptv.core.util.ReleaseDates.label(releaseMs, year, nowMs)
