package com.nova.iptv.data.epg

import com.nova.iptv.core.imports.ParsedRawProgramme
import com.nova.iptv.core.imports.ParsedXmltvChannel
import com.nova.iptv.core.imports.ParsedMatchResult
import com.nova.iptv.core.imports.MatchableChannel
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program

data class XmltvChannel(
    val id: String,
    val displayNames: List<String>,
    val icon: String,
)

data class RawProgramme(
    val channelId: String,
    val title: String,
    val description: String,
    val category: String,
    val startMs: Long,
    val endMs: Long,
    val subTitle: String = "",
    val episode: String = "",
    val rating: String = "",
    val categories: List<String> = emptyList(),
)

data class MatchResult(
    val channelId: String,
    val xmltvId: String,
    val method: Method,
) {
    enum class Method { EXACT_ID, NORMALIZED_NAME, MANUAL }
}

fun ParsedXmltvChannel.toDomain(): XmltvChannel = XmltvChannel(id, displayNames, icon)

fun ParsedRawProgramme.toDomain(): RawProgramme = RawProgramme(
    channelId = channelId,
    title = title,
    description = description,
    category = category,
    startMs = startMs,
    endMs = endMs,
    subTitle = subTitle,
    episode = episode,
    rating = rating,
    categories = categories,
)

fun ParsedMatchResult.toDomain(): MatchResult = MatchResult(
    channelId = channelId,
    xmltvId = xmltvId,
    method = when (method) {
        ParsedMatchResult.Method.EXACT_ID -> MatchResult.Method.EXACT_ID
        ParsedMatchResult.Method.NORMALIZED_NAME -> MatchResult.Method.NORMALIZED_NAME
        ParsedMatchResult.Method.COMPACT_NAME -> MatchResult.Method.NORMALIZED_NAME
        ParsedMatchResult.Method.SIMILAR_NAME -> MatchResult.Method.NORMALIZED_NAME
        ParsedMatchResult.Method.MANUAL -> MatchResult.Method.MANUAL
    },
)

class ChannelMatchableAdapter(private val channel: Channel) : MatchableChannel {
    override val id: String get() = channel.id
    override val name: String get() = channel.name
    override val epgId: String get() = channel.epgId
}
