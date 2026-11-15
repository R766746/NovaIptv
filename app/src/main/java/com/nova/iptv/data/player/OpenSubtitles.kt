package com.nova.iptv.data.player

import android.content.Context
import com.nova.iptv.BuildConfig
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.remote.OpenSubtitlesApi
import com.nova.iptv.data.remote.OsDownloadRequest
import com.nova.iptv.data.remote.OsLoginRequest
import com.nova.iptv.data.remote.OsSubtitle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException
import timber.log.Timber
import java.io.File
import java.io.IOException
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
    /** Long enough for any real release name, bounded against a malformed response. */
    const val MAX_LABEL = 160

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
                // The full release name: it is how the user tells versions apart (the list wraps it).
                label = c.release.ifBlank { c.fileName }.ifBlank { "OpenSubtitles" }.take(MAX_LABEL),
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
        if (key.isBlank()) return@withContext Result.failure(SubtitleFailure(SubtitleFailure.Reason.MISSING_KEY, MISSING_KEY))
        request.problem()?.let { return@withContext Result.failure(IllegalStateException(it)) }
        val episode = request.type == SubtitleMediaType.EPISODE
        guarded("search") {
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
        }
    }

    /**
     * Downloads [hit] as validated subtitle text and returns the cached file. The file extension
     * matches the detected format (.srt, .vtt or .ass) so Media3 gets the right MIME type.
     * Failures are [SubtitleFailure]s with a [SubtitleFailure.Reason] the UI can explain.
     */
    suspend fun download(hit: OnlineSubtitleHit): Result<File> = withContext(Dispatchers.IO) {
        val key = apiKey()
        if (key.isBlank()) return@withContext Result.failure(SubtitleFailure(SubtitleFailure.Reason.MISSING_KEY, MISSING_KEY))
        cachedFile(hit.fileId)?.let { return@withContext Result.success(it) }
        guarded("download") {
            val link = requestDownloadLink(key, hit.fileId)
            val payload = SubtitleContent.decode(fetchBounded(link)).getOrThrow()
            writeCache(hit.fileId, payload)
        }
    }

    /** Asks for a temporary link. Refreshes an expired login once and waits out a short 429. */
    private suspend fun requestDownloadLink(key: String, fileId: Int): String {
        var refreshedLogin = false
        var waitedForRateLimit = false
        while (true) {
            val token = ensureUserToken(key)
            try {
                val granted = api.download(
                    apiKey = key,
                    userAgent = USER_AGENT,
                    authorization = token?.let { "Bearer $it" },
                    body = OsDownloadRequest(fileId),
                )
                val link = granted.link?.trim().orEmpty()
                if (!link.startsWith("https://") && !link.startsWith("http://")) {
                    throw SubtitleFailure(SubtitleFailure.Reason.SERVER, "no_download_link")
                }
                return link
            } catch (e: HttpException) {
                when (SubtitleFailure.fromHttp(e.code())) {
                    SubtitleFailure.Reason.AUTH -> if (token != null && !refreshedLogin) {
                        refreshedLogin = true
                        userToken = null
                        continue
                    }
                    SubtitleFailure.Reason.RATE_LIMITED -> {
                        val waitSec = e.response()?.headers()?.get("Retry-After")?.trim()?.toLongOrNull() ?: 1L
                        if (!waitedForRateLimit && waitSec in 0..MAX_RETRY_AFTER_SEC) {
                            waitedForRateLimit = true
                            delay(waitSec * 1_000L)
                            continue
                        }
                    }
                    else -> Unit
                }
                throw e
            }
        }
    }

    /** Reads at most [SubtitleContent.MAX_BYTES]; a larger body is rejected, not buffered. */
    private fun fetchBounded(link: String): ByteArray =
        http.newCall(
            Request.Builder()
                .url(link)
                .header("User-Agent", USER_AGENT)
                .build(),
        ).execute().use { resp ->
            if (!resp.isSuccessful) throw SubtitleFailure(SubtitleFailure.fromHttp(resp.code), "file_http_${resp.code}")
            val source = resp.body?.source() ?: throw SubtitleFailure(SubtitleFailure.Reason.INVALID_CONTENT, "empty")
            if (source.request(SubtitleContent.MAX_BYTES + 1L)) {
                throw SubtitleFailure(SubtitleFailure.Reason.INVALID_CONTENT, "too_large")
            }
            source.readByteArray()
        }

    private suspend fun ensureUserToken(apiKey: String): String? {
        userToken?.let { return it }
        val user = settings.settings.value.openSubtitlesUser.trim()
        val pass = settings.settings.value.openSubtitlesPassword
        if (user.isBlank() || pass.isBlank()) return null
        return try {
            val token = api.login(apiKey, USER_AGENT, body = OsLoginRequest(user, pass)).token?.trim().orEmpty()
            token.takeIf { it.isNotBlank() }?.also { userToken = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Downloads still work without a login, on the smaller anonymous quota.
            Timber.w("opensubtitles login failed: %s", e.javaClass.simpleName)
            null
        }
    }

    private fun cacheDir(): File = File(context.cacheDir, "subs")

    /** A cached subtitle, re-validated before reuse; a bad or mislabelled file is discarded. */
    private fun cachedFile(fileId: Int): File? {
        for (format in SubtitleFormat.entries) {
            val file = File(cacheDir(), "$fileId.${format.extension}")
            if (!file.exists()) continue
            val valid = file.length() in 1..SubtitleContent.MAX_BYTES.toLong() &&
                runCatching { SubtitleContent.decode(file.readBytes()).getOrNull()?.format == format }.getOrDefault(false)
            if (valid) return file
            file.delete()
        }
        return null
    }

    /** Written to a temporary file and renamed, so a half-written subtitle is never reused. */
    private fun writeCache(fileId: Int, payload: SubtitlePayload): File {
        val dir = cacheDir().apply { mkdirs() }
        val target = File(dir, "$fileId.${payload.format.extension}")
        val temp = File(dir, "$fileId.${payload.format.extension}.tmp")
        temp.writeText(payload.text, Charsets.UTF_8)
        SubtitleFormat.entries.filter { it != payload.format }.forEach { File(dir, "$fileId.${it.extension}").delete() }
        if (!temp.renameTo(target)) {
            target.delete()
            if (!temp.renameTo(target)) {
                temp.delete()
                throw SubtitleFailure(SubtitleFailure.Reason.UNKNOWN, "cache_write")
            }
        }
        return target
    }

    /**
     * Runs a network operation and turns any failure into a [SubtitleFailure]. Cancellation is
     * rethrown (the caller moved on). Only the failure kind is logged, never the temporary
     * download link or credentials.
     */
    private suspend fun <T> guarded(operation: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val failure = when (e) {
            is SubtitleFailure -> e
            is HttpException -> SubtitleFailure(SubtitleFailure.fromHttp(e.code()), "http_${e.code()}")
            is IOException -> SubtitleFailure(SubtitleFailure.Reason.NETWORK, e.javaClass.simpleName)
            else -> SubtitleFailure(SubtitleFailure.Reason.UNKNOWN, e.javaClass.simpleName)
        }
        Timber.w("opensubtitles %s failed: %s (%s)", operation, failure.reason, failure.message)
        Result.failure(failure)
    }

    companion object {
        const val MISSING_KEY = "missing_key"
        private const val MAX_RETRY_AFTER_SEC = 5L
        val USER_AGENT = "Vesper v${BuildConfig.VERSION_NAME}"
    }
}
