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
        val parts = FilmSeries.partsOf(film.forSeries(), others.map { it.forSeries() }).map { others[it] }
        // What comes next first, then what came before.
        val (after, before) = parts.partition { isAfter(it, film) }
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
        return (after + before).map { Match(it, part = true) } + alike.map { Match(it, part = false) }
    }

    private fun isAfter(other: Taste.Film, film: Taste.Film): Boolean {
        val a = other.year
        val b = film.year
        if (a != null && b != null && a != b) return a > b
        return (Taste.part(other.title, null)?.second ?: 1) > (Taste.part(film.title, null)?.second ?: 1)
    }

    private fun Taste.Film.forSeries() = FilmSeries.Film(title, year?.toString(), (directors + cast).mapTo(HashSet()) { it.lowercase() })
}
