package com.nova.iptv.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface TmdbApi {
    @GET("3/search/movie")
    suspend fun searchMovies(
        @Query("api_key") apiKey: String,
        @Query("query") query: String,
        @Query("year") year: Int? = null,
        @Query("language") language: String? = null,
        @Query("region") region: String? = null,
        @Query("include_adult") includeAdult: Boolean = false,
    ): TmdbSearchResponse

    @GET("3/search/tv")
    suspend fun searchSeries(
        @Query("api_key") apiKey: String,
        @Query("query") query: String,
        @Query("first_air_date_year") year: Int? = null,
        @Query("language") language: String? = null,
        @Query("region") region: String? = null,
        @Query("include_adult") includeAdult: Boolean = false,
    ): TmdbSearchResponse

    @GET("3/movie/{id}/recommendations")
    suspend fun movieRecommendations(
        @Path("id") id: String,
        @Query("api_key") apiKey: String,
    ): TmdbRecommendationsResponse

    @GET("3/tv/{id}/recommendations")
    suspend fun tvRecommendations(
        @Path("id") id: String,
        @Query("api_key") apiKey: String,
    ): TmdbRecommendationsResponse

    @GET("3/movie/{id}/videos")
    suspend fun movieVideos(
        @Path("id") id: String,
        @Query("api_key") apiKey: String,
    ): TmdbVideosResponse

    @GET("3/tv/{id}/videos")
    suspend fun tvVideos(
        @Path("id") id: String,
        @Query("api_key") apiKey: String,
    ): TmdbVideosResponse
}

@JsonClass(generateAdapter = true)
data class TmdbSearchResponse(val results: List<TmdbSearchResult> = emptyList())

@JsonClass(generateAdapter = true)
data class TmdbSearchResult(
    val id: Long,
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "vote_average") val voteAverage: Double? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbVideosResponse(val results: List<TmdbVideo> = emptyList())

@JsonClass(generateAdapter = true)
data class TmdbVideo(
    val key: String? = null,
    val site: String? = null,
    val type: String? = null,
    val official: Boolean? = null,
    val name: String? = null,
)

@JsonClass(generateAdapter = true)
data class TmdbRecommendationsResponse(val results: List<TmdbRecommendation> = emptyList())

/** A movie (`title`, `release_date`) or series (`name`, `first_air_date`) recommendation. */
@JsonClass(generateAdapter = true)
data class TmdbRecommendation(
    val id: Long = 0,
    val title: String? = null,
    val name: String? = null,
    @Json(name = "original_title") val originalTitle: String? = null,
    @Json(name = "original_name") val originalName: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "first_air_date") val firstAirDate: String? = null,
)
