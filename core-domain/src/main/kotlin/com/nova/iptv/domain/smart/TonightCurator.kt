package com.nova.iptv.domain.smart

import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.WatchKind

/**
 * Parental decision for the curator, supplied by the app from its parental policy. Anything it
 * blocks never reaches the picks, whatever its score.
 */
interface ParentalGate {
    fun isChannelBlocked(channel: Channel): Boolean
    fun isVodBlocked(vod: VodItem): Boolean

    companion object {
        val OPEN = object : ParentalGate {
            override fun isChannelBlocked(channel: Channel) = false
            override fun isVodBlocked(vod: VodItem) = false
        }
    }
}

sealed interface TonightPick {
    val score: Double

    /** Why it was picked, for a short label ("You often watch …", "Comedy", "Starts 21:00"). */
    val reason: TonightReason

    /** A channel pick; [program] is null when the playlist has no guide for it (see the fallback). */
    data class Live(
        val channel: Channel,
        val program: Program?,
        override val score: Double,
        override val reason: TonightReason,
    ) : TonightPick

    data class Vod(
        val vod: VodItem,
        override val score: Double,
        override val reason: TonightReason,
    ) : TonightPick
}

/**
 * The channel a live history row is about. Stored history rows carry it in `targetId` only (the
 * table has no channel column), so `channelId` is blank once a row comes back from the database.
 */
fun WatchHistory.liveChannelId(): String = channelId.ifBlank { if (kind == WatchKind.LIVE) targetId else "" }

enum class TonightReason { FAVORITE_CHANNEL, OFTEN_WATCHED, GENRE_MATCH, ON_NOW, WATCHLIST }

/**
 * Builds the "Tonight" selection from what is on the guide and in the catalogue, ranked by the
 * viewer's own history on this device: channels they favourite or keep returning to, genres they
 * finish. Pure and local: the app passes in everything, nothing is sent anywhere.
 *
 * Rules:
 * - Parental first: a channel, programme or title blocked by [ParentalGate] is dropped before
 *   scoring.
 * - Programmes must still be running or start inside the window; finished ones are ignored.
 * - Titles the viewer has already finished (≥ 90 %) are not suggested again.
 * - At most two picks per channel and per main genre, so the rail is not one channel all evening.
 * - Saved [Input.watchlist] titles are always candidates.
 * - No guide at all ([Input.programs] empty): the [Input.channels] the viewer favourites, watches,
 *   or that sit in a channel group they watch are picked as channels, so playlists without EPG still
 *   get a useful row.
 */
object TonightCurator {

    data class Input(
        val nowMs: Long,
        val windowEndMs: Long,
        /** Guide entries for candidate channels (current and upcoming). */
        val programs: List<Pair<Channel, Program>>,
        val vodCandidates: List<VodItem>,
        val history: List<WatchHistory>,
        /** Catalogue rows for the VOD history entries, by history target id (genres come from here). */
        val historyVod: Map<String, VodItem> = emptyMap(),
        val parental: ParentalGate,
        val limit: Int = 12,
        /** Candidate channels (favourites, watched, from watched groups); used when there is no guide. */
        val channels: List<Channel> = emptyList(),
        /** Titles the viewer saved to their Watchlist. */
        val watchlist: List<VodItem> = emptyList(),
    )

    fun curate(input: Input): List<TonightPick> {
        val profile = Profile.from(input)
        val picks = ArrayList<TonightPick>()

        for ((channel, program) in input.programs) {
            if (input.parental.isChannelBlocked(channel)) continue
            if (program.endMs <= input.nowMs || program.startMs >= input.windowEndMs) continue
            if (program.channelId.isNotBlank() && program.channelId != channel.id) continue
            val channelAffinity = profile.channelAffinity(channel)
            val genreAffinity = profile.genreAffinity(program.categories + program.category)
            if (channelAffinity <= 0.0 && genreAffinity <= 0.0) continue
            val onNow = program.startMs <= input.nowMs
            val soon = if (onNow) 0.25 else 0.25 * (1.0 - (program.startMs - input.nowMs).toDouble() / (input.windowEndMs - input.nowMs).coerceAtLeast(1))
            val score = channelAffinity * 0.6 + genreAffinity * 0.4 + soon
            val reason = when {
                channel.favorite -> TonightReason.FAVORITE_CHANNEL
                channelAffinity >= genreAffinity && channelAffinity > 0 -> TonightReason.OFTEN_WATCHED
                genreAffinity > 0 -> TonightReason.GENRE_MATCH
                else -> TonightReason.ON_NOW
            }
            picks += TonightPick.Live(channel, program, score, reason)
        }

        if (input.programs.isEmpty()) {
            // No guide: fall back to the channels themselves.
            for (channel in input.channels.distinctBy { it.id }) {
                if (input.parental.isChannelBlocked(channel)) continue
                val channelAffinity = profile.channelAffinity(channel)
                val groupAffinity = profile.groupAffinity(channel)
                if (channelAffinity <= 0.0 && groupAffinity <= 0.0) continue
                val score = channelAffinity * 0.6 + groupAffinity * GROUP_WEIGHT
                val reason = when {
                    channel.favorite -> TonightReason.FAVORITE_CHANNEL
                    channelAffinity > 0.0 -> TonightReason.OFTEN_WATCHED
                    else -> TonightReason.GENRE_MATCH
                }
                picks += TonightPick.Live(channel, null, score, reason)
            }
        }

        val finished = input.history.filter { it.durationMs > 0 && it.positionMs.toDouble() / it.durationMs >= 0.9 }
            .flatMap { listOf(it.targetId, it.seriesId) }.filter(String::isNotBlank).toSet()
        val saved = HashSet<String>()
        // Providers list one film once per language ("Title (2026) (Hindi)", "… (Tamil)"), each with
        // its own id; one row slot per title, not one per language version.
        val titles = HashSet<String>()
        for (vod in input.watchlist.distinctBy { it.id }) {
            if (input.parental.isVodBlocked(vod)) continue
            if (vod.id in finished) continue
            if (!titles.add(baseTitle(vod.title))) continue
            saved += vod.id
            val genreAffinity = profile.genreAffinity(vod.genres + vod.metadataGenres)
            picks += TonightPick.Vod(vod, WATCHLIST_WEIGHT + genreAffinity * 0.2, TonightReason.WATCHLIST)
        }
        for (vod in input.vodCandidates.distinctBy { it.id }) {
            if (input.parental.isVodBlocked(vod)) continue
            if (vod.id in finished || vod.id in saved) continue
            val genreAffinity = profile.genreAffinity(vod.genres + vod.metadataGenres)
            if (genreAffinity <= 0.0) continue
            if (!titles.add(baseTitle(vod.title))) continue
            // Weighted below a matching programme (genre 0.4 + up to 0.25 for "on now"): this is
            // "Tonight on TV", so the guide leads and catalogue titles fill in around it.
            picks += TonightPick.Vod(vod, genreAffinity * VOD_WEIGHT, TonightReason.GENRE_MATCH)
        }

        return diversify(picks.sortedByDescending { it.score }, input.limit)
    }

    private const val VOD_WEIGHT = 0.55

    /** A saved title sits below a favourite's programme on now (≈ 0.73) and above most guesses. */
    private const val WATCHLIST_WEIGHT = 0.5

    /** A channel the viewer never opened, in a group they watch, ranks below one they did open. */
    private const val GROUP_WEIGHT = 0.3

    private fun diversify(sorted: List<TonightPick>, limit: Int): List<TonightPick> {
        val perChannel = HashMap<String, Int>()
        val perGenre = HashMap<String, Int>()
        val out = ArrayList<TonightPick>(limit)
        val skippedForGenre = ArrayList<TonightPick>()
        for (pick in sorted) {
            if (out.size >= limit) break
            val channelKey = (pick as? TonightPick.Live)?.channel?.id
            // Channel-only and Watchlist picks have no genre to crowd: the viewer chose them.
            val genreKey = when (pick) {
                is TonightPick.Live -> pick.program?.let { mainGenre(it.categories + it.category) }
                is TonightPick.Vod -> if (pick.reason == TonightReason.WATCHLIST) null else mainGenre(pick.vod.genres)
            }
            if (channelKey != null && (perChannel[channelKey] ?: 0) >= 2) continue
            if (genreKey != null && (perGenre[genreKey] ?: 0) >= 2) {
                skippedForGenre += pick
                continue
            }
            channelKey?.let { perChannel[it] = (perChannel[it] ?: 0) + 1 }
            genreKey?.let { perGenre[it] = (perGenre[it] ?: 0) + 1 }
            out += pick
        }
        // The genre spread is a preference, not a reason to leave the row half empty: top it up
        // with the best picks it held back (the per-channel cap still applies, as above).
        for (pick in skippedForGenre) {
            if (out.size >= limit) break
            out += pick
        }
        return out
    }

    /** "Joe's College Road Trip (2026) (Hindi)" and "… (Tamil)" → the same key. */
    internal fun baseTitle(title: String): String =
        TextSimilarity.normalize(title.replace(BRACKETED, " ")).ifBlank { TextSimilarity.normalize(title) }

    private val BRACKETED = Regex("""\([^)]*\)|\[[^\]]*\]""")

    private fun mainGenre(labels: List<String>): String? =
        labels.firstOrNull(String::isNotBlank)?.let(TextSimilarity::normalize)

    /** What the viewer's history says they like, normalised to [0, 1]. */
    private class Profile(
        private val channelWeights: Map<String, Double>,
        private val genreWeights: Map<String, Double>,
        private val groupWeights: Map<String, Double>,
    ) {
        fun channelAffinity(channel: Channel): Double =
            maxOf(channelWeights[channel.id] ?: 0.0, if (channel.favorite) 0.8 else 0.0)

        /** How much the viewer watches the channel group (category) this channel is in. */
        fun groupAffinity(channel: Channel): Double =
            groupWeights[TextSimilarity.normalize(channel.groupName)] ?: 0.0

        fun genreAffinity(labels: List<String>): Double {
            var best = 0.0
            for (label in labels) {
                val key = TextSimilarity.normalize(label)
                if (key.isBlank()) continue
                genreWeights[key]?.let { best = maxOf(best, it) }
                // A guide category such as "Football" counts for a liked "Sports"/"Football" genre.
                for ((canonical, _) in SmartSearchInterpreter.genreAliases) {
                    if (SmartSearchInterpreter.matchesGenre(canonical, listOf(label))) {
                        genreWeights[canonical]?.let { best = maxOf(best, it) }
                    }
                }
            }
            return best
        }

        companion object {
            fun from(input: Input): Profile {
                val channel = HashMap<String, Double>()
                val genre = HashMap<String, Double>()
                val group = HashMap<String, Double>()
                val knownChannels = HashMap<String, Channel>()
                input.channels.forEach { knownChannels[it.id] = it }
                input.programs.forEach { (ch, _) -> knownChannels[ch.id] = ch }
                for (entry in input.history) {
                    // Recent viewing counts more; anything older than ~30 days fades out.
                    val ageDays = ((input.nowMs - entry.watchedAt).coerceAtLeast(0L) / 86_400_000.0)
                    val recency = 1.0 / (1.0 + ageDays / 7.0)
                    when (entry.kind) {
                        WatchKind.LIVE -> entry.liveChannelId().takeIf(String::isNotBlank)?.let { id ->
                            channel[id] = (channel[id] ?: 0.0) + recency
                            knownChannels[id]?.groupName
                                ?.let(TextSimilarity::normalize)
                                ?.takeIf(String::isNotBlank)
                                ?.let { group[it] = (group[it] ?: 0.0) + recency }
                        }
                        WatchKind.MOVIE, WatchKind.SERIES -> {
                            val vod = input.historyVod[entry.targetId] ?: continue
                            val completion = if (entry.durationMs > 0) (entry.positionMs.toDouble() / entry.durationMs).coerceIn(0.0, 1.0) else 0.3
                            // Abandoned after a few minutes says little; finishing says a lot.
                            val weight = recency * (0.3 + completion)
                            for (g in vod.genres + vod.metadataGenres) {
                                val key = TextSimilarity.normalize(g)
                                if (key.isBlank()) continue
                                genre[key] = (genre[key] ?: 0.0) + weight
                                for (canonical in SmartSearchInterpreter.genreAliases.keys) {
                                    if (SmartSearchInterpreter.matchesGenre(canonical, listOf(g))) {
                                        genre[canonical] = (genre[canonical] ?: 0.0) + weight
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
                return Profile(channel.normalized(), genre.normalized(), group.normalized())
            }

            private fun Map<String, Double>.normalized(): Map<String, Double> {
                val max = values.maxOrNull() ?: return emptyMap()
                if (max <= 0.0) return emptyMap()
                return mapValues { it.value / max }
            }
        }
    }
}
