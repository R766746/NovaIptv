package com.nova.iptv.data.epg

import com.nova.iptv.core.imports.XmltvParser as CoreXmltvParser
import com.nova.iptv.core.imports.EpgMatcher as CoreEpgMatcher
import com.nova.iptv.core.imports.XtreamEpgTime as CoreXtreamEpgTime
import com.nova.iptv.core.imports.ParsedXmltvChannel
import com.nova.iptv.core.imports.ParsedMatchResult
import com.nova.iptv.core.imports.MatchableChannel
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import java.io.InputStream

data class XmltvResult(
    val channels: List<XmltvChannel>,
    val programmes: List<RawProgramme>,
)

object XmltvParser {
    fun openMaybeGzip(input: InputStream, urlHint: String = ""): InputStream =
        CoreXmltvParser.openMaybeGzip(input, urlHint)

    fun parse(
        input: InputStream,
        timeShiftHours: Int = 0,
        urlHint: String = "",
        onYield: () -> Unit = {},
        collectProgrammes: Boolean = true,
        onChannelsReady: (List<XmltvChannel>) -> Unit = {},
        onProgrammeBatch: (List<RawProgramme>) -> Unit = {},
        maxUncompressedBytes: Long = 512L * 1024 * 1024,
        maxProgrammes: Int = 2_000_000,
    ): XmltvResult {
        val result = CoreXmltvParser.parse(
            input = input,
            timeShiftHours = timeShiftHours,
            urlHint = urlHint,
            onYield = onYield,
            collectProgrammes = collectProgrammes,
            onChannelsReady = { channels -> onChannelsReady(channels.map { it.toDomain() }) },
            onProgrammeBatch = { batch -> onProgrammeBatch(batch.map { it.toDomain() }) },
            maxUncompressedBytes = maxUncompressedBytes,
            maxProgrammes = maxProgrammes,
        )
        return XmltvResult(
            channels = result.channels.map { it.toDomain() },
            programmes = result.programmes.map { it.toDomain() },
        )
    }

    fun toPrograms(raw: List<RawProgramme>, channelIdForXmltv: (String) -> String?): List<Program> {
        val out = ArrayList<Program>(raw.size)
        raw.forEach { r ->
            val ch = channelIdForXmltv(r.channelId) ?: return@forEach
            out += Program(
                id = "xmltv:${r.channelId}:${r.startMs}",
                channelId = ch,
                title = r.title,
                description = r.description,
                category = r.category,
                startMs = r.startMs,
                endMs = r.endMs,
                catchup = false,
                subTitle = r.subTitle,
                episode = r.episode,
                rating = r.rating,
                categories = r.categories,
            )
        }
        return out
    }
}

class EpgMatcher @javax.inject.Inject constructor() {
    private val delegate = CoreEpgMatcher()

    fun match(
        channels: List<Channel>,
        xmltv: List<XmltvChannel>,
        extraTokens: String,
    ): List<MatchResult> {
        val coreChannels: List<MatchableChannel> = channels.map { ChannelMatchableAdapter(it) }
        val coreXmltv: List<ParsedXmltvChannel> = xmltv.map { ParsedXmltvChannel(it.id, it.displayNames, it.icon) }
        return delegate.match(coreChannels, coreXmltv, extraTokens).map { it.toDomain() }
    }
}

object XtreamEpgTime {
    fun parse(timestamp: String?, xmltvOrIso: String? = null): Long =
        CoreXtreamEpgTime.parse(timestamp, xmltvOrIso)
}
