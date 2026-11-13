package com.nova.iptv.data.player

import android.content.Context
import com.nova.iptv.BuildConfig
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.remote.OpenSubtitlesApi
import com.nova.iptv.data.remote.OsDownloadRequest
import com.nova.iptv.data.remote.OsLoginRequest
import com.nova.iptv.data.remote.OsSubtitle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class OnlineSubtitleHit(
    val fileId: Int,
    val language: String,
    val label: String,
    val downloads: Int,
    /** HIGH may be applied automatically; MEDIUM only when the user picks it. */
    val confidence: MatchConfidence = MatchConfidence.MEDIUM,
)

object SubtitleLangs {
    val codes = listOf("en", "ta", "hi", "es", "fr", "ar", "pt", "de")

    fun label(code: String): String = when (code.lowercase()) {
        "en" -> "English"
        "ta" -> "Tamil"
        "hi" -> "Hindi"
        "es" -> "Spanish"
        "fr" -> "French"
        "ar" -> "Arabic"
        "pt" -> "Portuguese"
        "de" -> "German"
        else -> code.uppercase()
    }

    fun next(code: String): String {
        val i = codes.indexOf(code.lowercase()).let { if (it < 0) 0 else it }
        return codes[(i + 1) % codes.size]
    }
}

object OpenSubtitleRanker {
    /** Only an exact match is applied without the user choosing it. */
    fun pickAutomatic(hits: List<OnlineSubtitleHit>): OnlineSubtitleHit? =
        hits.firstOrNull { it.confidence == MatchConfidence.HIGH }

    fun candidates(raw: List<OsSubtitle>): List<SubtitleCandidate> = raw.mapNotNull(SubtitleCandidate::from)

    /** Rated results the user may see, best first, as list entries. */
    fun toHits(rated: List<RatedSubtitle>, language: String): List<OnlineSubtitleHit> =
        SubtitleMatchPolicy.manualList(rated).map { (c, confidence) ->
            OnlineSubtitleHit(
                fileId = c.fileId,
                language = c.language.ifBlank { language },
                label = c.release.ifBlank { c.fileName }.ifBlank { "OpenSubtitles" }.take(42),
                downloads = c.downloads,
                confidence = confidence,
            )
        }
}

@Singleton
class OpenSubtitlesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: OpenSubtitlesApi,
    private val http: OkHttpClient,
    private val settings: SettingsRepository,
) {
    @Volatile private var userToken: String? = null

    fun apiKey(): String =
        settings.settings.value.openSubtitlesKey.trim().ifBlank { BuildConfig.OPENSUBTITLES_API_KEY.trim() }

    /**
     * Searches for [request] and rates every result against it (see [SubtitleMatchPolicy]).
     *
     * The stored TMDB id is tried first because it is precise when right, but it comes from the
     * loose poster lookup and can name another film. When it yields no exact match, a title search
     * follows; each result carries its own title/year/ids, so identity is checked without extra
     * lookups. Fails with [SubtitleRequest.problem] codes instead of searching unsafely (an
     * episode without season/episode is never searched as a movie).
     */
    suspend fun search(request: SubtitleRequest): Result<List<OnlineSubtitleHit>> = withContext(Dispatchers.IO) {
        val key = apiKey()
        if (key.isBlank()) return@withContext Result.failure(IllegalStateException("missing_key"))
        request.problem()?.let { return@withContext Result.failure(IllegalStateException(it)) }
        val episode = request.type == SubtitleMediaType.EPISODE
        runCatching {
            val byId = request.tmdbId?.let { tmdb ->
                SubtitleMatchPolicy.rate(
                    request,
                    OpenSubtitleRanker.candidates(
                        api.search(
                            apiKey = key,
                            userAgent = USER_AGENT,
                            tmdbId = tmdb.takeIf { !episode },
                            parentTmdbId = tmdb.takeIf { episode },
                            season = request.season.takeIf { episode },
                            episode = request.episode.takeIf { episode },
                            languages = request.language.lowercase(),
                            type = if (episode) "episode" else "movie",
                        ).data,
                    ),
                )
            }.orEmpty()
            val rated = if (SubtitleMatchPolicy.autoPick(byId) != null) {
                byId
            } else {
                val byTitle = SubtitleMatchPolicy.rate(
                    request,
                    OpenSubtitleRanker.candidates(
                        api.search(
                            apiKey = key,
                            userAgent = USER_AGENT,
                            query = SubtitleTitles.searchQuery(request.title),
                            // A series' year is not its episodes' year.
                            year = request.year?.takeIf { !episode && it > 1900 },
                            season = request.season.takeIf { episode },
                            episode = request.episode.takeIf { episode },
                            languages = request.language.lowercase(),
                            type = if (episode) "episode" else "movie",
                        ).data,
                    ),
                )
                SubtitleMatchPolicy.merge(byId, byTitle)
            }
            OpenSubtitleRanker.toHits(rated, request.language)
        }.onFailure { Timber.w(it, "opensubtitles search failed") }
    }

    suspend fun download(hit: OnlineSubtitleHit): Result<File> = withContext(Dispatchers.IO) {
        val key = apiKey()
        if (key.isBlank()) return@withContext Result.failure(IllegalStateException("missing_key"))
        val cached = cacheFile(hit.fileId)
        if (cached.exists() && cached.length() > 16L) return@withContext Result.success(cached)
        runCatching {
            val token = ensureUserToken(key)
            val granted = api.download(
                apiKey = key,
                userAgent = USER_AGENT,
                authorization = token?.let { "Bearer $it" },
                body = OsDownloadRequest(hit.fileId),
            )
            val link = granted.link?.trim().orEmpty()
            if (link.isBlank() || (!link.startsWith("https://") && !link.startsWith("http://"))) {
                error("no_download_link")
            }
            val body = http.newCall(
                Request.Builder()
                    .url(link)
                    .header("User-Agent", USER_AGENT)
                    .build(),
            ).execute().use { resp ->
                if (!resp.isSuccessful) error("download_http_${resp.code}")
                val bytes = resp.body?.bytes() ?: error("empty_subtitle")
                decodeSubtitleBytes(bytes)
            }
            cached.parentFile?.mkdirs()
            cached.writeText(body, Charsets.UTF_8)
            cached
        }.onFailure { Timber.w(it, "opensubtitles download failed") }
    }

    private suspend fun ensureUserToken(apiKey: String): String? {
        userToken?.let { return it }
        val user = settings.settings.value.openSubtitlesUser.trim()
        val pass = settings.settings.value.openSubtitlesPassword
        if (user.isBlank() || pass.isBlank()) return null
        return runCatching {
            val token = api.login(apiKey, USER_AGENT, body = OsLoginRequest(user, pass)).token?.trim().orEmpty()
            token.takeIf { it.isNotBlank() }?.also { userToken = it }
        }.onFailure { Timber.w(it, "opensubtitles login failed") }.getOrNull()
    }

    private fun cacheFile(fileId: Int): File = File(File(context.cacheDir, "subs"), "$fileId.srt")

    private fun decodeSubtitleBytes(bytes: ByteArray): String {
        val unzipped = if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
        } else bytes
        return unzipped.toString(Charsets.UTF_8).trim().ifBlank { error("empty_subtitle") }
    }

    companion object {
        const val USER_AGENT = "Vesper v1.0.0"
    }
}
