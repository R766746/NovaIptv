package com.nova.iptv.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

/**
 * Extra artwork sources used when TMDB has no poster — common for Tamil and
 * other regional catalogues. All of these except OMDb are key-free.
 */
interface ItunesApi {
    @GET("search")
    suspend fun search(
        @Query("term") term: String,
        @Query("country") country: String = "in",
        @Query("media") media: String,
        @Query("entity") entity: String,
        @Query("limit") limit: Int = 5,
    ): ItunesResponse
}

@JsonClass(generateAdapter = true)
data class ItunesResponse(val results: List<ItunesResult> = emptyList())

@JsonClass(generateAdapter = true)
data class ItunesResult(
    val trackName: String? = null,
    val collectionName: String? = null,
    val artworkUrl100: String? = null,
    val artworkUrl60: String? = null,
    val previewUrl: String? = null,
)

interface TvMazeApi {
    @GET("search/shows")
    suspend fun searchShows(@Query("q") query: String): List<TvMazeHit>
}

@JsonClass(generateAdapter = true)
data class TvMazeHit(val show: TvMazeShow? = null)

@JsonClass(generateAdapter = true)
data class TvMazeShow(
    val name: String? = null,
    val image: TvMazeImage? = null,
    val rating: TvMazeRating? = null,
)

@JsonClass(generateAdapter = true)
data class TvMazeImage(
    val medium: String? = null,
    val original: String? = null,
)

@JsonClass(generateAdapter = true)
data class TvMazeRating(val average: Double? = null)

interface OmdbApi {
    @GET("/")
    suspend fun byTitle(
        @Query("apikey") apiKey: String,
        @Query("t") title: String,
        @Query("y") year: Int? = null,
        @Query("type") type: String? = null,
    ): OmdbResult
}

@JsonClass(generateAdapter = true)
data class OmdbResult(
    @Json(name = "Response") val response: String? = null,
    @Json(name = "Poster") val poster: String? = null,
    @Json(name = "imdbRating") val imdbRating: String? = null,
    @Json(name = "Title") val title: String? = null,
) {
    val isHit: Boolean
        get() = response.equals("True", true) && !poster.isNullOrBlank() && poster != "N/A"
}

interface WikipediaApi {
    /**
     * [userAgent] identifies the app, as Wikimedia's API policy asks of every client. A browser-like
     * agent (the shared client's default) gets throttled: measured 58 refusals (HTTP 429) in one
     * startup's poster lookup.
     */
    @GET
    suspend fun summary(@Url url: String, @Header("User-Agent") userAgent: String): WikiSummary
}

@JsonClass(generateAdapter = true)
data class WikiSummary(
    val title: String? = null,
    val thumbnail: WikiImage? = null,
    val originalimage: WikiImage? = null,
)

@JsonClass(generateAdapter = true)
data class WikiImage(val source: String? = null)
