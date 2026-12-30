package nl.jordy.iptv.ui.components

import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.repo.Taste
import javax.inject.Inject

/** What a film or series shows large under focus, the same in Films, Series, Zoeken and Favorieten. */
class PosterTexts @Inject constructor(private val db: AppDatabase, private val library: LibraryRepository) {
    /** [extra]: facts of the screen itself, such as the service. First what is on the device; the rest once you stay on it. */
    suspend fun movie(m: MovieEntity, extra: String? = null): Spotlight {
        val stored = db.movieInfo().get(m.streamId)
        fun facts(rating: Double?, genre: String?) = join(posterFacts(m.year, m.rating ?: rating, genre), extra)
        return Spotlight(
            "movie/${m.streamId}", Taste.displayTitle(m.name, m.year), facts(stored?.rating, stored?.genre),
            text = stored?.plot.orEmpty().trim(), ambientUrl = m.posterUrl,
            more = { s -> more(m.streamId)(s).let { if (stored != null) it else library.movieInfo(m.streamId)?.let { live -> it.copy(facts = facts(live.rating, live.genre)) } ?: it } },
        )
    }

    /** A film's wide picture isn't on the device, and its plot may not be: asked once, then kept while the app runs. */
    fun more(streamId: Int): suspend (Spotlight) -> Spotlight = { s ->
        library.movieInfo(streamId)?.let { live -> s.copy(text = s.text.ifEmpty { live.plot.orEmpty().trim() }, backdropUrl = live.backdropUrl) } ?: s
    }

    /** All of a series comes with the catalog, except how many seasons it has. */
    suspend fun series(s: SeriesEntity, extra: String? = null) = withSeasons(s.seriesId, Spotlight(
        "series/${s.seriesId}", Taste.displayTitle(s.name, s.year), join(posterFacts(s.year, s.rating, s.genre), extra),
        text = s.plot.orEmpty().trim(), backdropUrl = s.backdropUrl, ambientUrl = s.coverUrl,
    ))

    /** Adds "4 seizoenen" to the facts: what is on the device at once, the provider's count once you stay on the tile. */
    suspend fun withSeasons(seriesId: Int, spotlight: Spotlight): Spotlight {
        val stored = db.episodes().seasons(seriesId)
        fun facts(seasons: Collection<Int>) = join(spotlight.facts, seasonsLabel(seasons))
        return spotlight.copy(
            facts = facts(stored), pictureKnown = true,
            more = { it.copy(facts = facts(library.seasons(seriesId) ?: stored)) },
        )
    }

    /** From a list that only keeps the id; [title] and [image] for one the provider no longer has. */
    suspend fun byId(id: Int, series: Boolean, title: String, image: String?): Spotlight =
        (if (series) db.catalog().series(id)?.let { series(it) } else db.catalog().movie(id)?.let { movie(it) })
            ?: Spotlight("gone/$id", title, ambientUrl = image)

    private fun join(vararg parts: String?) = parts.filterNot { it.isNullOrEmpty() }.joinToString(" · ")
}
