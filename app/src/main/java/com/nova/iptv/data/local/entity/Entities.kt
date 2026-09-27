package com.nova.iptv.data.local.entity

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.ChannelOverride
import com.nova.iptv.domain.model.Episode
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.domain.model.isXtreamLike
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingFailureReason
import com.nova.iptv.domain.model.RecordingRecurrence
import com.nova.iptv.domain.model.RecordingRule
import com.nova.iptv.domain.model.RecordingStatus
import com.nova.iptv.domain.model.SeriesRecordingRule
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.domain.model.VirtualGroupChannel
import com.nova.iptv.domain.model.*
import com.nova.iptv.domain.model.VodKind
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind

@Entity(
    tableName = "playlists",
    indices = [Index(value = ["id"], unique = true)],
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val name: String,
    val type: String,
    val url: String,
    val username: String,
    val epgUrl: String,
    val userAgent: String,
    val referrer: String = "",
    val lastUpdate: Long,
    val autoUpdate: Boolean,
    val updateIntervalHours: Int,
    val enabled: Boolean,
    val sortOrder: Int,
) {
    fun toModel() = Playlist(
        id = id,
        name = name,
        type = runCatching { PlaylistType.valueOf(type) }.getOrDefault(PlaylistType.M3U),
        url = url,
        username = username,
        resolvedPassword = "",
        epgUrl = epgUrl,
        userAgent = userAgent,
        referrer = referrer,
        lastUpdate = lastUpdate,
        autoUpdate = autoUpdate,
        updateIntervalHours = updateIntervalHours,
        enabled = enabled,
        sortOrder = sortOrder,
        portal = if (runCatching { PlaylistType.valueOf(type) }.getOrDefault(PlaylistType.M3U).isXtreamLike) url else "",
    )

    companion object {
        fun from(m: Playlist) = PlaylistEntity(
            id = m.id,
            name = m.name,
            type = m.type.name,
            url = m.url,
            username = m.username,
            epgUrl = m.epgUrl,
            userAgent = m.userAgent,
            referrer = m.referrer,
            lastUpdate = m.lastUpdate,
            autoUpdate = m.autoUpdate,
            updateIntervalHours = m.updateIntervalHours,
            enabled = m.enabled,
            sortOrder = m.sortOrder,
        )
    }
}

@Entity(tableName = "playlist_libraries")
data class PlaylistLibraryEntity(
    @PrimaryKey val id: String,
    val name: String,
)

@Entity(
    tableName = "playlist_library_sources",
    primaryKeys = ["libraryId", "playlistId"],
    indices = [Index("playlistId"), Index(value = ["libraryId", "position"], unique = true)],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistLibraryEntity::class,
            parentColumns = ["id"],
            childColumns = ["libraryId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaylistLibrarySourceEntity(
    val libraryId: String,
    val playlistId: String,
    val position: Int,
)

@Entity(
    tableName = "channels",
    indices = [
        Index(value = ["id"], unique = true),
        Index("playlistId"),
        Index("groupName"),
        Index("favorite"),
        Index("epgId"),
        Index(value = ["playlistId", "streamUrl", "name"]),
    ],
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val playlistId: String,
    val number: Int,
    val name: String,
    val groupName: String,
    val logoUrl: String,
    val logoText: String,
    val logoColor: Int,
    val streamUrl: String,
    val epgId: String,
    val catchup: Boolean,
    val catchupDays: Int = 0,
    val catchupSource: String = "",
    val timeshift: String = "",
    val userAgent: String = "",
    val referrer: String = "",
    val favorite: Boolean,
    val hidden: Boolean,
    val locked: Boolean,
    val userOrder: Int,
    val xtreamStreamId: String = "",
) {
    fun toModel() = Channel(
        id, playlistId, number, name, groupName, logoUrl, logoText, logoColor, streamUrl,
        epgId, catchup, catchupDays, catchupSource, timeshift, userAgent, referrer,
        favorite, hidden, locked, userOrder, xtreamStreamId,
    )

    companion object {
        fun from(m: Channel) = ChannelEntity(
            id = m.id,
            playlistId = m.playlistId,
            number = m.number,
            name = m.name,
            groupName = m.groupName,
            logoUrl = m.logoUrl,
            logoText = m.logoText,
            logoColor = m.logoColor,
            streamUrl = m.streamUrl,
            epgId = m.epgId,
            catchup = m.catchup,
            catchupDays = m.catchupDays,
            catchupSource = m.catchupSource,
            timeshift = m.timeshift,
            userAgent = m.userAgent,
            referrer = m.referrer,
            favorite = m.favorite,
            hidden = m.hidden,
            locked = m.locked,
            userOrder = m.userOrder,
            xtreamStreamId = m.xtreamStreamId,
        )
    }
}

/**
 * User-owned channel metadata, deliberately separated from provider rows so a
 * playlist refresh cannot overwrite local names or group assignments.
 *
 * No foreign key is used: if a provider temporarily removes a channel, its
 * customization remains available when the stable channel id returns.
 */
@Entity(
    tableName = "channel_overrides",
    indices = [Index("playlistId"), Index("customGroupName"), Index("customNumber")],
)
data class ChannelOverrideEntity(
    @PrimaryKey val channelId: String,
    val playlistId: String,
    val displayName: String = "",
    val customGroupName: String = "",
    val customNumber: Int? = null,
    val updatedAtMs: Long = 0L,
) {
    val isEmpty: Boolean get() = displayName.isBlank() && customGroupName.isBlank() && customNumber == null

    fun withDisplayName(providerName: String, value: String, nowMs: Long = System.currentTimeMillis()) = copy(
        displayName = value.trim().take(120).takeUnless { it == providerName }.orEmpty(),
        updatedAtMs = nowMs,
    )

    fun withCustomGroup(providerGroupName: String, value: String, nowMs: Long = System.currentTimeMillis()) = copy(
        customGroupName = value.trim().take(120).takeUnless { it == providerGroupName }.orEmpty(),
        updatedAtMs = nowMs,
    )

    fun withCustomNumber(providerNumber: Int, value: Int?, nowMs: Long = System.currentTimeMillis()) = copy(
        customNumber = value?.takeUnless { it == providerNumber },
        updatedAtMs = nowMs,
    )

    fun toModel() = ChannelOverride(
        channelId = channelId,
        playlistId = playlistId,
        displayName = displayName,
        customGroupName = customGroupName,
        customNumber = customNumber,
    )

    fun applyTo(channel: Channel): Channel = channel.copy(
        name = displayName.ifBlank { channel.name },
        groupName = customGroupName.ifBlank { channel.groupName },
        number = customNumber ?: channel.number,
    )

    companion object {
        fun from(model: ChannelOverride) = ChannelOverrideEntity(
            channelId = model.channelId,
            playlistId = model.playlistId,
            displayName = model.displayName,
            customGroupName = model.customGroupName,
            customNumber = model.customNumber,
            updatedAtMs = System.currentTimeMillis(),
        )
    }
}

@Entity(
    tableName = "channel_group_positions",
    primaryKeys = ["playlistId", "groupName", "channelId"],
    indices = [
        Index("playlistId", "groupName"),
        Index("channelId"),
    ],
)
data class ChannelGroupPositionEntity(
    val playlistId: String,
    val groupName: String,
    val channelId: String,
    val position: Int,
)

@Entity(
    tableName = "virtual_groups",
    indices = [
        Index("sortOrder"),
    ],
)
data class VirtualGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    fun toModel(channelCount: Int = 0) = VirtualGroup(
        id = id,
        name = name,
        sortOrder = sortOrder,
        channelCount = channelCount,
        createdAtMs = createdAtMs,
    )
}

@Entity(
    tableName = "virtual_group_channels",
    primaryKeys = ["groupId", "channelId"],
    indices = [
        Index("groupId"),
        Index("channelId"),
        Index("playlistId"),
    ],
    foreignKeys = [
        ForeignKey(
            entity = VirtualGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class VirtualGroupChannelEntity(
    val groupId: String,
    val channelId: String,
    val playlistId: String,
    val position: Int,
    val addedAtMs: Long = System.currentTimeMillis(),
) {
    fun toModel() = VirtualGroupChannel(
        groupId = groupId,
        channelId = channelId,
        playlistId = playlistId,
        position = position,
        addedAtMs = addedAtMs,
    )
}

@Fts4(
    contentEntity = ChannelEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    prefix = [2, 3, 4],
)
@Entity(tableName = "channel_fts")
data class ChannelFts(
    val name: String,
    val groupName: String,
)

@Entity(
    tableName = "programs",
    indices = [
        Index(value = ["id"], unique = true),
        // (channelId, startMs) rather than channelId alone: every per-channel guide query
        // filters by channel and orders or ranges by start time. The leftmost column still
        // serves channelId-only lookups and deletes. Schema 18; see MIGRATION_17_18.
        Index(value = ["channelId", "startMs"]),
        Index(value = ["startMs", "endMs"]),
        Index("title"),
        Index(value = ["sourceId", "syncToken"]),
    ],
)
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val channelId: String,
    val title: String,
    val description: String,
    val category: String,
    val startMs: Long,
    val endMs: Long,
    val catchup: Boolean,
    val sourceId: String = "",
    val syncToken: String = "",
    val subTitle: String = "",
    val episode: String = "",
    val rating: String = "",
    val categoriesCsv: String = "",
) {
    fun toModel() = Program(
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
        categories = categoriesCsv.split(CATEGORY_SEPARATOR).filter(String::isNotBlank).ifEmpty {
            category.takeIf(String::isNotBlank)?.let(::listOf).orEmpty()
        },
    )

    companion object {
        fun from(m: Program) = ProgramEntity(
            id = m.id,
            channelId = m.channelId,
            title = m.title,
            description = m.description,
            category = m.category,
            startMs = m.startMs,
            endMs = m.endMs,
            catchup = m.catchup,
            subTitle = m.subTitle,
            episode = m.episode,
            rating = m.rating,
            categoriesCsv = m.categories.joinToString(CATEGORY_SEPARATOR).ifBlank { m.category },
        )

        private const val CATEGORY_SEPARATOR = "\u001F"
    }
}

@Fts4(
    contentEntity = ProgramEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    prefix = [2, 3, 4],
)
@Entity(tableName = "program_fts")
data class ProgramFts(
    val title: String,
    val description: String,
)

@Entity(
    tableName = "vod",
    indices = [
        Index(value = ["id"], unique = true),
        Index("playlistId"),
        Index("kind"),
        Index("title"),
        Index("addedMs"),
    ],
)
data class VodEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val playlistId: String,
    val kind: String,
    val title: String,
    val year: Int,
    val rating: String,
    val durationMin: Int,
    val genresCsv: String,
    val posterUrl: String,
    val backdropUrl: String,
    val description: String,
    val castCsv: String,
    val director: String,
    val streamUrl: String,
    val tmdbId: String,
    val watchlist: Boolean = false,
    val localRating: Float = 0f,
    val xtreamId: String = "",
    val addedMs: Long = 0L,
    val releaseMs: Long = 0L,
    val metadataGenresCsv: String = "",
) {
    fun toModel() = VodItem(
        id, playlistId,
        runCatching { VodKind.valueOf(kind) }.getOrDefault(VodKind.MOVIE),
        title, year, rating, durationMin,
        genresCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        posterUrl, backdropUrl, description,
        castCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        director, streamUrl, tmdbId, watchlist, localRating, xtreamId, addedMs, releaseMs,
        metadataGenresCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() },
    )

    companion object {
        fun from(m: VodItem) = VodEntity(
            id = m.id,
            playlistId = m.playlistId,
            kind = m.kind.name,
            title = m.title,
            year = m.year,
            rating = m.rating,
            durationMin = m.durationMin,
            genresCsv = m.genresCsv,
            posterUrl = m.posterUrl,
            backdropUrl = m.backdropUrl,
            description = m.description,
            castCsv = m.castCsv,
            director = m.director,
            streamUrl = m.streamUrl,
            tmdbId = m.tmdbId,
            watchlist = m.watchlist,
            localRating = m.localRating,
            xtreamId = m.xtreamId,
            addedMs = m.addedMs,
            releaseMs = m.releaseMs,
            metadataGenresCsv = m.metadataGenresCsv,
        )
    }
}

@Fts4(
    contentEntity = VodEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    prefix = [2, 3, 4],
)
@Entity(tableName = "vod_fts")
data class VodFts(
    val title: String,
    val description: String,
)

@Entity(
    tableName = "episodes",
    indices = [Index(value = ["id"], unique = true), Index("seriesId")],
)
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val seriesId: String,
    val season: Int,
    val episode: Int,
    val title: String,
    val durationMin: Int,
    val description: String,
    val streamUrl: String,
    val progress: Float,
    val airMs: Long = 0L,
) {
    fun toModel() = Episode(id, seriesId, season, episode, title, durationMin, description, streamUrl, progress, airMs)

    companion object {
        fun from(m: Episode) = EpisodeEntity(
            id = m.id,
            seriesId = m.seriesId,
            season = m.season,
            episode = m.episode,
            title = m.title,
            durationMin = m.durationMin,
            description = m.description,
            streamUrl = m.streamUrl,
            progress = m.progress,
            airMs = m.airMs,
        )
    }
}

@Entity(
    tableName = "recordings",
    indices = [Index(value = ["id"], unique = true), Index("status"), Index("startMs"), Index("ruleId")],
)
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val title: String,
    val channelId: String,
    val programId: String,
    val startMs: Long,
    val endMs: Long,
    val status: String,
    val fileUri: String,
    val bytes: Long,
    val ruleId: String = "",
    val failureReason: String = RecordingFailureReason.NONE.name,
    val retryCount: Int = 0,
    val failedAtMs: Long = 0L,
    val lastProgressAtMs: Long = 0L,
) {
    fun toModel() = Recording(
        id, title, channelId, programId, startMs, endMs,
        runCatching { RecordingStatus.valueOf(status) }.getOrDefault(RecordingStatus.SCHEDULED),
        fileUri, bytes, ruleId,
        runCatching { RecordingFailureReason.valueOf(failureReason) }
            .getOrDefault(RecordingFailureReason.UNKNOWN),
        retryCount,
        failedAtMs,
    )

    companion object {
        fun from(m: Recording) = RecordingEntity(
            id = m.id,
            title = m.title,
            channelId = m.channelId,
            programId = m.programId,
            startMs = m.startMs,
            endMs = m.endMs,
            status = m.status.name,
            fileUri = m.fileUri,
            bytes = m.bytes,
            ruleId = m.ruleId,
            failureReason = m.failureReason.name,
            retryCount = m.retryCount,
            failedAtMs = m.failedAtMs,
            lastProgressAtMs = 0L,
        )
    }
}

@Entity(
    tableName = "recording_rules",
    indices = [
        Index(value = ["id"], unique = true),
        Index("enabled"),
        Index("nextStartMs"),
    ],
)
data class RecordingRuleEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val channelId: String,
    val channelName: String,
    val title: String,
    val anchorStartMs: Long,
    val durationMinutes: Int,
    val recurrence: String,
    val nextStartMs: Long,
    val enabled: Boolean,
    val createdAtMs: Long,
) {
    fun toModel() = RecordingRule(
        id = id,
        channelId = channelId,
        channelName = channelName,
        title = title,
        anchorStartMs = anchorStartMs,
        durationMinutes = durationMinutes,
        recurrence = runCatching { RecordingRecurrence.valueOf(recurrence) }
            .getOrDefault(RecordingRecurrence.DAILY),
        nextStartMs = nextStartMs,
        enabled = enabled,
        createdAtMs = createdAtMs,
    )

    companion object {
        fun from(model: RecordingRule) = RecordingRuleEntity(
            id = model.id,
            channelId = model.channelId,
            channelName = model.channelName,
            title = model.title,
            anchorStartMs = model.anchorStartMs,
            durationMinutes = model.durationMinutes,
            recurrence = model.recurrence.name,
            nextStartMs = model.nextStartMs,
            enabled = model.enabled,
            createdAtMs = model.createdAtMs,
        )
    }
}

@Entity(
    tableName = "series_recording_rules",
    indices = [
        Index(value = ["id"], unique = true),
        Index(value = ["channelId", "matchKey"], unique = true),
        Index("enabled"),
        Index("nextStartMs"),
    ],
)
data class SeriesRecordingRuleEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val channelId: String,
    val channelName: String,
    val seriesTitle: String,
    val matchKey: String,
    val nextStartMs: Long,
    val lastHandledStartMs: Long,
    val enabled: Boolean,
    val createdAtMs: Long,
) {
    fun toModel() = SeriesRecordingRule(
        id = id,
        channelId = channelId,
        channelName = channelName,
        seriesTitle = seriesTitle,
        matchKey = matchKey,
        nextStartMs = nextStartMs,
        lastHandledStartMs = lastHandledStartMs,
        enabled = enabled,
        createdAtMs = createdAtMs,
    )

    companion object {
        fun from(model: SeriesRecordingRule) = SeriesRecordingRuleEntity(
            id = model.id,
            channelId = model.channelId,
            channelName = model.channelName,
            seriesTitle = model.seriesTitle,
            matchKey = model.matchKey,
            nextStartMs = model.nextStartMs,
            lastHandledStartMs = model.lastHandledStartMs,
            enabled = model.enabled,
            createdAtMs = model.createdAtMs,
        )
    }
}

@Entity(
    tableName = "program_reminders",
    indices = [Index(value = ["id"], unique = true), Index("notifyAtMs")],
)
data class ProgramReminderEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val channelId: String,
    val programId: String,
    val title: String,
    val channelName: String,
    val startMs: Long,
    val notifyAtMs: Long,
) {
    fun toModel() = com.nova.iptv.domain.model.ProgramReminder(
        id = id,
        channelId = channelId,
        programId = programId,
        title = title,
        channelName = channelName,
        startMs = startMs,
        notifyAtMs = notifyAtMs,
    )

    companion object {
        fun from(model: com.nova.iptv.domain.model.ProgramReminder) = ProgramReminderEntity(
            id = model.id,
            channelId = model.channelId,
            programId = model.programId,
            title = model.title,
            channelName = model.channelName,
            startMs = model.startMs,
            notifyAtMs = model.notifyAtMs,
        )
    }
}

@Entity(
    tableName = "watch_history",
    indices = [Index(value = ["id"], unique = true), Index("atMs"), Index("refId")],
)
data class WatchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val kind: String,
    val refId: String,
    val title: String,
    val subtitle: String,
    val positionMs: Long,
    val durationMs: Long,
    val atMs: Long,
    val artwork: String = "",
) {
    fun toModel() = WatchHistory(
        id = id,
        kind = runCatching { WatchKind.valueOf(kind) }.getOrDefault(WatchKind.LIVE),
        targetId = refId,
        title = title,
        subtitle = subtitle,
        positionMs = positionMs,
        durationMs = durationMs,
        watchedAt = atMs,
        posterUrl = artwork,
    )

    companion object {
        fun from(m: WatchHistory) = WatchHistoryEntity(
            id = m.id,
            kind = m.kind.name,
            refId = m.targetId,
            title = m.title,
            subtitle = m.subtitle,
            positionMs = m.positionMs,
            durationMs = m.durationMs,
            atMs = m.watchedAt,
            artwork = m.posterUrl,
        )
    }
}

@Entity(
    tableName = "epg_sources",
    indices = [Index(value = ["id"], unique = true), Index("playlistId")],
)
data class EpgSourceEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val id: String,
    val playlistId: String,
    val url: String,
    val enabled: Boolean,
    val timeShiftHours: Int,
    val name: String,
)

@Entity(
    tableName = "xmltv_channels",
    indices = [Index("xmltvId"), Index("displayName")],
)
data class XmltvChannelEntity(
    @PrimaryKey(autoGenerate = true) val pk: Long = 0,
    val xmltvId: String,
    val displayName: String,
    val iconUrl: String = "",
    val sourceId: String = "",
)

@Entity(tableName = "diagnostics")
data class DiagnosticsEntity(
    @PrimaryKey val id: Int = 1,
    val lastEpgDurationMs: Long = 0,
    val lastEpgAt: Long = 0,
    val lastPlaylistSize: Int = 0,
)

