package com.nova.iptv.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

/** Official OpenSubtitles.com REST API v1. */
interface OpenSubtitlesApi {
    @GET("api/v1/subtitles")
    suspend fun search(
        @Header("Api-Key") apiKey: String,
        @Header("User-Agent") userAgent: String,
        @Header("Accept") accept: String = "application/json",
        @Query("tmdb_id") tmdbId: Int? = null,
        @Query("parent_tmdb_id") parentTmdbId: Int? = null,
        @Query("query") query: String? = null,
        @Query("year") year: Int? = null,
        @Query("season_number") season: Int? = null,
        @Query("episode_number") episode: Int? = null,
        @Query("languages") languages: String? = null,
        @Query("type") type: String? = null,
        @Query("machine_translated") machineTranslated: String = "exclude",
    ): OsSearchResponse

    @POST("api/v1/login")
    suspend fun login(
        @Header("Api-Key") apiKey: String,
        @Header("User-Agent") userAgent: String,
        @Header("Accept") accept: String = "application/json",
        @Header("Content-Type") contentType: String = "application/json",
        @Body body: OsLoginRequest,
    ): OsLoginResponse

    @POST("api/v1/download")
    suspend fun download(
        @Header("Api-Key") apiKey: String,
        @Header("User-Agent") userAgent: String,
        @Header("Accept") accept: String = "application/json",
        @Header("Content-Type") contentType: String = "application/json",
        @Header("Authorization") authorization: String? = null,
        @Body body: OsDownloadRequest,
    ): OsDownloadResponse
}

@JsonClass(generateAdapter = true)
data class OsSearchResponse(val data: List<OsSubtitle> = emptyList())

@JsonClass(generateAdapter = true)
data class OsSubtitle(
    val id: String? = null,
    val attributes: OsAttributes? = null,
)

@JsonClass(generateAdapter = true)
data class OsAttributes(
    val language: String? = null,
    @Json(name = "download_count") val downloadCount: Int? = null,
    @Json(name = "hearing_impaired") val hearingImpaired: Boolean? = null,
    @Json(name = "from_trusted") val fromTrusted: Boolean? = null,
    @Json(name = "machine_translated") val machineTranslated: Boolean? = null,
    val release: String? = null,
    val files: List<OsFile> = emptyList(),
    // Typed loosely (number, string or boolean on the wire): a single odd value must not fail
    // parsing of the whole response. Read through SubtitleCandidate.from().
    @Json(name = "ai_translated") val aiTranslated: Any? = null,
    @Json(name = "foreign_parts_only") val foreignPartsOnly: Any? = null,
    val votes: Any? = null,
    val ratings: Any? = null,
    val fps: Any? = null,
    @Json(name = "feature_details") val featureDetails: OsFeatureDetails? = null,
)

/** The movie or episode a subtitle was made for, as OpenSubtitles identifies it. */
@JsonClass(generateAdapter = true)
data class OsFeatureDetails(
    @Json(name = "feature_type") val featureType: Any? = null,
    val title: Any? = null,
    val year: Any? = null,
    @Json(name = "movie_name") val movieName: Any? = null,
    @Json(name = "imdb_id") val imdbId: Any? = null,
    @Json(name = "tmdb_id") val tmdbId: Any? = null,
    @Json(name = "parent_title") val parentTitle: Any? = null,
    @Json(name = "parent_imdb_id") val parentImdbId: Any? = null,
    @Json(name = "parent_tmdb_id") val parentTmdbId: Any? = null,
    @Json(name = "season_number") val seasonNumber: Any? = null,
    @Json(name = "episode_number") val episodeNumber: Any? = null,
)

@JsonClass(generateAdapter = true)
data class OsFile(
    @Json(name = "file_id") val fileId: Int? = null,
    @Json(name = "file_name") val fileName: String? = null,
)

@JsonClass(generateAdapter = true)
data class OsLoginRequest(val username: String, val password: String)

@JsonClass(generateAdapter = true)
data class OsLoginResponse(val token: String? = null, val status: Int? = null)

/** `sub_format = "srt"` asks OpenSubtitles to convert, so most downloads arrive as SubRip. */
@JsonClass(generateAdapter = true)
data class OsDownloadRequest(val file_id: Int, val sub_format: String = "srt")

@JsonClass(generateAdapter = true)
data class OsDownloadResponse(
    val link: String? = null,
    val file_name: String? = null,
    val remaining: Int? = null,
    val message: String? = null,
)
