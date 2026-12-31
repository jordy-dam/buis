package nl.jordy.iptv.data.repo

/**
 * "Meer zoals deze", behind a long OK in a film: the other parts of its series first, then the films it
 * has most in common with. About this film, not about the profile: "Voor jou" does that.
 */
object MoreLikeThis {
    private const val LIMIT = 20
    /** Of one director among the look-alikes: the row is about the film, not a filmography. */
    private const val PER_DIRECTOR = 3

    data class Match(val film: Taste.Film, /** Another part of the same series. */ val part: Boolean)

    /** [disliked]: keys of films with a thumb down; never offered as a look-alike, though a part stays a part. */
    fun pick(film: Taste.Film, candidates: List<Taste.Film>, disliked: Set<String>): List<Match> {
        val title = Taste.displayTitle(film.title, film.year).lowercase()
        // The same film can be there twice, as a version the provider gives no shared id.
        val others = candidates.filter { it.key != film.key && it.streamId != film.streamId && !(it.year == film.year && Taste.displayTitle(it.title, it.year).lowercase() == title) }
        val parts = (if (StarWars.belongs(film)) starWars(film, others) else FilmSeries.partsOf(film.forSeries(), others.map { it.forSeries() }).map { others[it] })
            .distinctBy { Taste.displayTitle(it.title, it.year).lowercase() to it.year }
        val taken = parts.mapTo(HashSet()) { it.key }

        val weights = Taste.weights(listOf(Taste.Vote(film, Taste.LIKE)))
        val perDirector = HashMap<String, Int>()
        val alike = others.asSequence()
            .filter { it.key !in taken && it.key !in disliked && Taste.because(it, listOf(film)) != null }
            .map { it to Taste.score(it, weights) }
            .sortedByDescending { it.second }
            .map { it.first }
            .filter { f ->
                val names = f.directors.map { it.lowercase() }
                names.none { (perDirector[it] ?: 0) >= PER_DIRECTOR }.also { ok -> if (ok) names.forEach { perDirector.merge(it, 1, Int::plus) } }
            }
            .take(LIMIT)
        return arrange(film, parts).map { Match(it, part = true) } + alike.map { Match(it, part = false) }
    }

    /** Each episode once: a version in another language may have no shared id, and another title. */
    private fun starWars(film: Taste.Film, others: List<Taste.Film>): List<Taste.Film> {
        val here = StarWars.episode(film)
        return others.filter { StarWars.belongs(it) && (here == null || StarWars.episode(it) != here) }.distinctBy { StarWars.episode(it) ?: it.key }
    }

    /** The parts as the row shows them: what comes next first, then what came before. */
    fun arrange(film: Taste.Film, parts: List<Taste.Film>): List<Taste.Film> {
        if (StarWars.belongs(film)) {
            val here = StarWars.episode(film) ?: 0
            val (episodes, others) = parts.partition { StarWars.episode(it) != null }
            val (after, before) = episodes.sortedBy { StarWars.episode(it) }.partition { StarWars.episode(it)!! > here }
            return after + before + inOrder(others)
        }
        val all = inOrder(parts + film)
        val here = all.indexOf(film)
        return all.drop(here + 1) + all.take(here)
    }

    /** The part after the film playing ([row] starts with it); null for the last one, or no series. */
    fun next(row: List<Match>): Taste.Film? {
        val film = row.firstOrNull()?.film ?: return null
        val parts = row.drop(1).filter { it.part }.map { it.film }
        // By episode number, I to IX; the films around them have no next.
        if (StarWars.belongs(film)) return StarWars.episode(film)?.let { here -> parts.filter { (StarWars.episode(it) ?: 0) > here }.minByOrNull { StarWars.episode(it)!! } }
        val all = inOrder(parts + film)
        return all.getOrNull(all.indexOf(film) + 1)
    }

    /** Of [row]'s series, the films of which only the full date tells the order: two parts in one year. */
    fun undated(row: List<Match>): List<Taste.Film> =
        if (row.firstOrNull()?.film?.let(StarWars::belongs) == true) emptyList()
        else row.filterIndexed { i, m -> i == 0 || m.part }.map { it.film }.groupBy(::year).values
            .filter { it.size > 1 }.flatten().filter { !FilmSeries.isFull(it.released) }

    /** [row] with the dates (by stream id) filled in and its series back in order. */
    fun dated(row: List<Match>, dates: Map<Int, String>): List<Match> {
        fun Taste.Film.dated() = dates[streamId]?.let { copy(released = it) } ?: this
        val film = row.first().film.dated()
        val (parts, alike) = row.drop(1).partition { it.part }
        return listOf(Match(film, part = false)) + arrange(film, parts.map { it.film.dated() }).map { Match(it, part = true) } + alike
    }

    /** By year; within one year by date when all have one, else by part number. The title settles the rest, so there is never a loop. */
    private fun inOrder(films: List<Taste.Film>): List<Taste.Film> = films.groupBy(::year).toSortedMap().values.flatMap { same ->
        val exact = same.all { FilmSeries.isFull(it.released) }
        same.sortedWith(compareBy({ if (exact) it.released else null }, { Taste.part(it.title, it.year)?.second ?: 1 }, { it.title.lowercase() }))
    }

    private fun year(f: Taste.Film): Int = f.released?.take(4)?.toIntOrNull() ?: f.year ?: Int.MAX_VALUE

    private fun Taste.Film.forSeries() = FilmSeries.Film(title, year?.toString(), (directors + cast).mapTo(HashSet()) { it.lowercase() })
}
