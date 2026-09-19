package com.nova.iptv.data.playlist

import com.nova.iptv.core.imports.ParsedChannel
import com.nova.iptv.core.imports.ParsedM3u
import com.nova.iptv.core.imports.ParsedVodKind
import com.nova.iptv.core.imports.ParsedVod
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.VodKind

internal fun ParsedM3u.toDomainChannels(): List<Channel> = channels.map(ParsedChannel::toDomain)

internal fun ParsedM3u.toDomainVod(): List<VodItem> = vod.map(ParsedVod::toDomain)

private fun ParsedChannel.toDomain() = Channel(
    id = id,
    playlistId = playlistId,
    number = number,
    name = name,
    groupName = groupName,
    logoUrl = logoUrl,
    logoText = logoText,
    logoColor = logoColor,
    streamUrl = streamUrl,
    epgId = epgId,
    catchup = catchup,
    catchupDays = catchupDays,
    catchupSource = catchupSource,
    timeshift = timeshift,
    userAgent = userAgent,
    referrer = referrer,
)

private fun ParsedVod.toDomain() = VodItem(
    id = id,
    playlistId = playlistId,
    kind = if (kind == ParsedVodKind.SERIES) VodKind.SERIES else VodKind.MOVIE,
    title = title,
    year = year,
    posterUrl = posterUrl,
    streamUrl = streamUrl,
    genres = listOfNotNull(genre.takeIf { it.isNotBlank() }),
    addedMs = addedMs,
    releaseMs = releaseMs,
)
