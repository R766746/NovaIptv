package com.nova.iptv.core.imports

import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import okio.BufferedSource
import okio.buffer
import okio.source

private class SizeLimitedInputStream(
    input: InputStream,
    private val maxBytes: Long,
) : FilterInputStream(input) {
    private var consumed = 0L

    private fun account(count: Int): Int {
        if (count > 0) {
            consumed += count
            if (consumed > maxBytes) throw IOException("XMLTV feed exceeds ${maxBytes / (1024 * 1024)} MB limit")
        }
        return count
    }

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) account(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        account(super.read(buffer, offset, length))
}

data class ParsedXmltvChannel(
    val id: String,
    val displayNames: List<String>,
    val icon: String,
)

data class ParsedXmltvResult(
    val channels: List<ParsedXmltvChannel>,
    val programmes: List<ParsedRawProgramme>,
)

data class ParsedRawProgramme(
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

/**
 * Pure streaming XMLTV pull parser.
 */
object XmltvParser {

    fun openMaybeGzip(input: InputStream, urlHint: String = ""): InputStream {
        val buffered = if (input.markSupported()) input else BufferedInputStream(input)
        if (urlHint.endsWith(".gz", true) || urlHint.endsWith(".gzip", true)) {
            return GZIPInputStream(buffered)
        }
        buffered.mark(4)
        val b1 = buffered.read()
        val b2 = buffered.read()
        buffered.reset()
        return if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(buffered) else buffered
    }

    fun parse(
        input: InputStream,
        timeShiftHours: Int = 0,
        urlHint: String = "",
        onYield: () -> Unit = {},
        collectProgrammes: Boolean = true,
        onChannelsReady: (List<ParsedXmltvChannel>) -> Unit = {},
        onProgrammeBatch: (List<ParsedRawProgramme>) -> Unit = {},
        maxUncompressedBytes: Long = 512L * 1024 * 1024,
        maxProgrammes: Int = 2_000_000,
    ): ParsedXmltvResult {
        val stream = SizeLimitedInputStream(openMaybeGzip(input, urlHint), maxUncompressedBytes)
        val channels = ArrayList<ParsedXmltvChannel>(512)
        val programmes = ArrayList<ParsedRawProgramme>(4096)
        val programmeBatch = ArrayList<ParsedRawProgramme>(500)
        val shift = timeShiftHours * 3_600_000L
        val handler = object : DefaultHandler() {
            var channelId = ""
            var names = ArrayList<String>()
            var icon = ""
            var programmeChannel = ""
            var start = 0L
            var stop = 0L
            var title = ""
            var description = ""
            var subTitle = ""
            var episode = ""
            var episodeSystem = ""
            var rating = ""
            var categories = ArrayList<String>()
            val text = StringBuilder()
            var count = 0
            var channelsDelivered = false

            fun deliverChannels() {
                if (!channelsDelivered) {
                    channelsDelivered = true
                    onChannelsReady(channels.toList())
                }
            }

            fun flushProgrammes() {
                if (programmeBatch.isNotEmpty()) {
                    onProgrammeBatch(programmeBatch.toList())
                    programmeBatch.clear()
                }
            }

            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                text.setLength(0)
                when (qName) {
                    "channel" -> {
                        channelId = attributes.getValue("id").orEmpty()
                        names = ArrayList()
                        icon = ""
                    }
                    "icon" -> icon = attributes.getValue("src").orEmpty()
                    "programme" -> {
                        deliverChannels()
                        programmeChannel = attributes.getValue("channel").orEmpty()
                        start = EpgDateParser.xmltvToEpoch(attributes.getValue("start").orEmpty()) + shift
                        stop = EpgDateParser.xmltvToEpoch(attributes.getValue("stop") ?: attributes.getValue("end").orEmpty()) + shift
                        title = ""; description = ""; subTitle = ""; episode = ""; episodeSystem = ""; rating = ""; categories = ArrayList()
                    }
                    "episode-num" -> episodeSystem = attributes.getValue("system").orEmpty()
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                val remaining = (MAX_ELEMENT_TEXT - text.length).coerceAtLeast(0)
                if (remaining > 0) text.append(ch, start, length.coerceAtMost(remaining))
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                val value = text.toString().trim()
                when (qName) {
                    "display-name" -> if (value.isNotEmpty()) names += value
                    "title" -> title = value
                    "sub-title" -> subTitle = value
                    "desc" -> description = value
                    "category" -> if (value.isNotEmpty() && value !in categories) categories += value
                    "episode-num" -> episode = episodeLabel(value, episodeSystem)
                    "value" -> if (value.isNotEmpty() && rating.isEmpty()) rating = value
                    "channel" -> channels += ParsedXmltvChannel(channelId, names.toList(), icon)
                    "programme" -> {
                        if (programmeChannel.isNotBlank() && start > 0 && stop > start) {
                            val programme = ParsedRawProgramme(
                                channelId = programmeChannel,
                                title = title.ifBlank { "Programme" },
                                description = description,
                                category = categories.firstOrNull().orEmpty(),
                                startMs = start,
                                endMs = stop,
                                subTitle = subTitle,
                                episode = episode,
                                rating = rating,
                                categories = categories.toList(),
                            )
                            if (collectProgrammes) programmes += programme
                            programmeBatch += programme
                        }
                        count++
                        if (count > maxProgrammes) throw SAXException("XMLTV programme limit exceeded: $maxProgrammes")
                        if (programmeBatch.size >= 500) {
                            flushProgrammes()
                            onYield()
                        }
                    }
                }
                text.setLength(0)
            }
        }
        stream.use {
            val factory = SAXParserFactory.newInstance().apply {
                isNamespaceAware = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
                runCatching { isXIncludeAware = false }
            }
            factory.newSAXParser().xmlReader.apply {
                contentHandler = handler
                entityResolver = org.xml.sax.EntityResolver { _, _ -> InputSource(StringReader("")) }
                parse(InputSource(it))
            }
        }
        handler.deliverChannels()
        handler.flushProgrammes()
        return ParsedXmltvResult(channels, programmes)
    }

    private const val MAX_ELEMENT_TEXT = 64 * 1024

    internal fun episodeLabel(value: String, system: String): String {
        val raw = value.trim()
        if (raw.isEmpty()) return ""
        if (!system.equals("xmltv_ns", ignoreCase = true)) return raw
        val parts = raw.split('.')
        val season = parts.getOrNull(0)?.toIntOrNull()?.plus(1)
        val episode = parts.getOrNull(1)?.toIntOrNull()?.plus(1)
        return when {
            season != null && episode != null -> "S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
            episode != null -> "E${episode.toString().padStart(2, '0')}"
            else -> raw
        }
    }

    fun xmltvToEpoch(raw: String): Long = EpgDateParser.xmltvToEpoch(raw)
}

object XtreamEpgTime {
    fun parse(timestamp: String?, xmltvOrIso: String? = null): Long {
        parseOne(timestamp).takeIf { it > 0L }?.let { return it }
        return parseOne(xmltvOrIso)
    }

    private fun parseOne(raw: String?): Long {
        val ts = raw?.trim().orEmpty()
        if (ts.isEmpty()) return 0L
        val n = ts.toLongOrNull()
        if (n != null && n > 0L) {
            return if (n < 10_000_000_000L) n * 1000L else n
        }
        return xmltvMillis(ts)
    }

    private fun xmltvMillis(raw: String): Long {
        if (raw.isEmpty()) return 0L
        EpgDateParser.xmltvToEpoch(raw).takeIf { it > 0L }?.let { return it }
        val digits = raw.filter { it.isDigit() }
        return if (digits.length >= 14) EpgDateParser.xmltvToEpoch(digits.take(14)) else 0L
    }
}
