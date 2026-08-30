package com.nova.iptv.domain.model

import androidx.compose.runtime.Immutable

/**
 * Domain models for personalized recommendations on the home screen.
 */

@Immutable
data class RecommendationVod(
    val vodItem: VodItem,
    val reason: String,
    val source: RecommendationSource,
    val progress: Float = 0f,
    /** True when this title was matched to a playable row in the active playlist. */
    val availableOnProvider: Boolean = true,
)

enum class RecommendationSource {
    WATCH_HISTORY,     // Based on genres from watch history
    CONTINUE_WATCHING, // In-progress items from history
    PROVIDER_CATALOG,  // From user's playlist
    TMDB_TRENDING,     // TMDB trending/popular
    TMDB_GENRE,        // TMDB genre-based (Action, Thriller, etc.)
}

/** The ten generic catalog shelves shown above Movies and Series. */
enum class RecommendationCollection {
    TRENDING,
    TOP_10,
    POPULAR,
    NOW_PLAYING,
    ACTION,
    COMEDY,
    DRAMA,
    THRILLER,
    SCI_FI,
    HORROR,
    CONTINUE,
}

@Immutable
data class RecommendationSection(
    val title: String,
    val subtitle: String? = null,
    // Kept broad for compatibility with older callers; the current For You
    // generator emits RecommendationVod only (no Live TV cards).
    val items: List<Any>,
    val actionLabel: String? = null, // e.g., "View all Action"
    val actionId: String? = null,    // e.g., "genre:Action"
    val kind: VodKind? = null,
    val collection: RecommendationCollection = RecommendationCollection.TRENDING,
)

/**
 * Curated genre categories for the recommendations tab.
 * Mapped to TMDB genre IDs for enrichment.
 */
object RecommendationGenres {
    // TMDB genre IDs (movie, tv)
    private const val ACTION_MOVIE = 28
    private const val ACTION_TV = 10759
    private const val COMEDY_MOVIE = 35
    private const val COMEDY_TV = 35
    private const val DRAMA_MOVIE = 18
    private const val DRAMA_TV = 18
    private const val THRILLER_MOVIE = 53
    private const val THRILLER_TV = 9648 // Mystery
    private const val HORROR_MOVIE = 27
    private const val HORROR_TV = 10765 // Sci-Fi & Fantasy
    private const val SCI_FI_MOVIE = 878
    private const val SCI_FI_TV = 10765
    private const val DOCUMENTARY_MOVIE = 99
    private const val DOCUMENTARY_TV = 99
    private const val ANIMATION_MOVIE = 16
    private const val ANIMATION_TV = 16

    data class GenreInfo(
        val name: String,
        val tmdbMovieId: Int,
        val tmdbTvId: Int,
        val icon: String, // Material icon name
    )

    val CURATED_GENRES = listOf(
        GenreInfo("Action", ACTION_MOVIE, ACTION_TV, "flash_on"),
        GenreInfo("Thriller", THRILLER_MOVIE, THRILLER_TV, "psychology"),
        GenreInfo("Sci-Fi", SCI_FI_MOVIE, SCI_FI_TV, "rocket_launch"),
        GenreInfo("Drama", DRAMA_MOVIE, DRAMA_TV, "theater_comedy"),
        GenreInfo("Comedy", COMEDY_MOVIE, COMEDY_TV, "sentiment_satisfied"),
        GenreInfo("Horror", HORROR_MOVIE, HORROR_TV, "halloween"),
        GenreInfo("Documentary", DOCUMENTARY_MOVIE, DOCUMENTARY_TV, "menu_book"),
        GenreInfo("Animation", ANIMATION_MOVIE, ANIMATION_TV, "animation"),
    )

    fun getByName(name: String): GenreInfo? = CURATED_GENRES.firstOrNull { it.name == name }

    fun getAllNames(): List<String> = CURATED_GENRES.map { it.name }
}