package nl.jordy.iptv.ui.components

import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.repo.Taste
import javax.inject.Inject

/** The text of a widened poster, the same in Films, Series, Zoeken and Favorieten. Null without a plot. */
class PosterTexts @Inject constructor(private val db: AppDatabase, private val library: LibraryRepository) {
    /** A film's plot may not be on the device yet: asked once, then kept. */
    suspend fun movie(m: MovieEntity): PosterDetails? {
        val stored = db.movieInfo().get(m.streamId)?.takeIf { !it.plot.isNullOrBlank() }
        val live = if (stored == null) library.movieInfo(m.streamId) else null
        return posterDetails(
            Taste.displayTitle(m.name, m.year),
            posterFacts(m.year, m.rating ?: stored?.rating ?: live?.rating, stored?.genre ?: live?.genre),
            stored?.plot ?: live?.plot,
        )
    }

    /** Series plots come with the catalog. */
    fun series(s: SeriesEntity) = posterDetails(Taste.displayTitle(s.name, s.year), posterFacts(s.year, s.rating, s.genre), s.plot)

    suspend fun movie(streamId: Int) = db.catalog().movie(streamId)?.let { movie(it) }
    suspend fun series(seriesId: Int) = db.catalog().series(seriesId)?.let(::series)
}
