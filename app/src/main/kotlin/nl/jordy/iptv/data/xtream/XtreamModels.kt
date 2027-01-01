package nl.jordy.iptv.data.xtream

enum class ContentType { LIVE, MOVIE, SERIES }

data class Account(
    val authenticated: Boolean,
    val status: String?,
    /** Epoch seconds, null when the subscription has no expiry. */
    val expiresAt: Long?,
    val maxConnections: Int?,
    /** Streams running on the subscription right now, on any device. */
    val activeConnections: Int? = null,
    /** The panel's time zone ("Europe/Amsterdam"): timeshift URLs take their start time in it. */
    val timezone: String? = null,
)

data class Category(val id: String, val name: String)

data class LiveStream(
    val streamId: Int,
    val categoryId: String?,
    val name: String,
    val logoUrl: String?,
    val epgChannelId: String?,
    val number: Int?,
    /** Days of catch-up the panel keeps (`tv_archive` + `tv_archive_duration`), 0 = none. */
    val archiveDays: Int = 0,
)

data class Movie(
    val streamId: Int,
    val categoryId: String?,
    val name: String,
    val posterUrl: String?,
    /** 0–10 scale. */
    val rating: Double?,
    val year: Int?,
    val containerExtension: String,
    val addedAt: Long?,
    /** The film's TMDB id when the panel sends one; the same for every language version. */
    val tmdbId: Int? = null,
)

data class Series(
    val seriesId: Int,
    val categoryId: String?,
    val name: String,
    val coverUrl: String?,
    val backdropUrl: String?,
    val plot: String?,
    val genre: String?,
    val rating: Double?,
    val year: Int?,
)

data class MovieInfo(
    val plot: String?,
    val genre: String?,
    val cast: String?,
    val director: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val durationSecs: Int?,
    val rating: Double?,
    val year: Int?,
    val containerExtension: String?,
    val tmdbId: Int? = null,
    /** "2003-05-15"; null when the provider sends none, or something else. */
    val releaseDate: String? = null,
    /** See [PictureQuality]. */
    val quality: String? = null,
) {
    /** The provider answered with nothing about the film, as it does now and then when asked a lot at once. */
    val isEmpty get() = listOfNotNull(plot, genre, cast, director, posterUrl, backdropUrl, rating).isEmpty()
}

data class Episode(
    val episodeId: Int,
    val seriesId: Int,
    val season: Int,
    val number: Int,
    val title: String,
    val containerExtension: String,
    val plot: String?,
    val imageUrl: String?,
    val durationSecs: Int?,
    /** See [PictureQuality]. */
    val quality: String? = null,
)

data class SeriesInfo(
    val plot: String?,
    val genre: String?,
    val backdropUrl: String?,
    val episodes: List<Episode>,
) {
    /** What most episodes are: an old season or one odd file doesn't speak for the series. */
    val quality: String? get() = episodes.mapNotNull { it.quality }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
}

data class EpgEntry(val title: String, val description: String?, val start: Long, val stop: Long, val extra: ProgrammeExtra? = null, val imageUrl: String? = null)

/** What the full guide knows beyond title and description; the short EPG has none of it. */
data class ProgrammeExtra(
    val subtitle: String?,
    val episode: String?,
    val year: String?,
    val genres: String?,
    val country: String?,
    val director: String?,
    val cast: String?,
)
