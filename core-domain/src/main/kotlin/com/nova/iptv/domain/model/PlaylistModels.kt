package com.nova.iptv.domain.model

enum class PlaylistType { M3U, XTREAM, FILE, STALKER, ONE_STREAM }

val PlaylistType.isXtreamLike: Boolean get() = this == PlaylistType.XTREAM || this == PlaylistType.ONE_STREAM

enum class VodKind { MOVIE, SERIES }

data class Playlist(
    val id: String,
    val name: String,
    val type: PlaylistType,
    val url: String = "",
    val username: String = "",
    val resolvedPassword: String = "",
    val resolvedMac: String = "",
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

data class PlaylistLibrary(
    val id: String,
    val name: String,
    val playlistIds: List<String>,
)

data class BrowsingScope(
    val id: String,
    val name: String,
    val library: Boolean,
    val sourceCount: Int,
)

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
) {
    val catchupWindowDays: Int
        get() = catchupDays.takeIf { it > 0 } ?: timeshift.toIntOrNull()?.takeIf { it > 0 } ?: 0

    val hasCatchup: Boolean
        get() = (catchup || catchupSource.isNotBlank() || timeshift.isNotBlank()) && catchupWindowDays > 0
}

data class ChannelOverride(
    val channelId: String,
    val playlistId: String,
    val displayName: String = "",
    val customGroupName: String = "",
    val customNumber: Int? = null,
)

data class ChannelLocalState(
    val channelId: String,
    val playlistId: String,
    val hidden: Boolean = false,
    val locked: Boolean = false,
)

data class VirtualGroup(
    val id: String,
    val name: String,
    val sortOrder: Int = 0,
    val channelCount: Int = 0,
    val createdAtMs: Long = 0L,
)

data class VirtualGroupChannel(
    val groupId: String,
    val channelId: String,
    val playlistId: String,
    val position: Int,
    val addedAtMs: Long = 0L,
)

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
    val addedMs: Long = 0L,
    val releaseMs: Long = 0L,
    val metadataGenres: List<String> = emptyList(),
) {
    val genresCsv: String get() = genres.joinToString(",")
    val metadataGenresCsv: String get() = metadataGenres.joinToString(",")
    val castCsv: String get() = cast.joinToString(",")
}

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
    val airMs: Long = 0L,
)
