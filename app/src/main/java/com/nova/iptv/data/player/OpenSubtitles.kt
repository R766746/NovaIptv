package com.nova.iptv.data.player

import android.content.Context
import com.nova.iptv.BuildConfig
import com.nova.iptv.core.util.ArtworkTitle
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
    fun pickBest(hits: List<OnlineSubtitleHit>): OnlineSubtitleHit? =
        hits.maxWithOrNull(
            compareBy<OnlineSubtitleHit> { it.downloads }
                .thenBy { it.label.length },
        )

    fun toHits(raw: List<OsSubtitle>, language: String): List<OnlineSubtitleHit> {
        return raw.mapNotNull { item ->
            val attrs = item.attributes ?: return@mapNotNull null
            if (attrs.machineTranslated == true) return@mapNotNull null
            val file = attrs.files.firstOrNull { it.fileId != null && it.fileId > 0 } ?: return@mapNotNull null
            val lang = attrs.language.orEmpty().ifBlank { language }
            val release = attrs.release.orEmpty().ifBlank { file.fileName.orEmpty() }.ifBlank { "OpenSubtitles" }
            OnlineSubtitleHit(
                fileId = file.fileId!!,
                language = lang,
                label = release.take(42),
                downloads = attrs.downloadCount ?: 0,
            )
        }
            .sortedWith(
                compareByDescending<OnlineSubtitleHit> { it.downloads },
            )
            .distinctBy { it.fileId }
            .take(6)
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

    suspend fun search(
        title: String,
        year: Int?,
        tmdbId: String?,
        language: String,
        season: Int? = null,
        episode: Int? = null,
    ): Result<List<OnlineSubtitleHit>> = withContext(Dispatchers.IO) {
        val key = apiKey()
        if (key.isBlank()) return@withContext Result.failure(IllegalStateException("missing_key"))
        val query = ArtworkTitle.withoutLanguage(title).ifBlank { ArtworkTitle.clean(title) }
        val tmdb = tmdbId?.trim()?.trimStart('0')?.toIntOrNull()?.takeIf { it > 0 }
        val series = season != null && episode != null
        runCatching {
            val response = api.search(
                apiKey = key,
                userAgent = USER_AGENT,
                tmdbId = tmdb.takeIf { !series },
                parentTmdbId = tmdb.takeIf { series },
                query = query.takeIf { tmdb == null && it.isNotBlank() },
                year = year?.takeIf { it > 1900 && tmdb == null },
                season = season?.takeIf { it > 0 },
                episode = episode?.takeIf { it > 0 },
                languages = language.lowercase(),
                type = if (series) "episode" else "movie",
            )
            OpenSubtitleRanker.toHits(response.data, language)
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
        const val USER_AGENT = "Nova IPTV v1.0.0"
    }
}
