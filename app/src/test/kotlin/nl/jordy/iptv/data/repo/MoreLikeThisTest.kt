package nl.jordy.iptv.data.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Meer zoals deze": the rest of the series first, then what really resembles the film, and nothing at random. */
class MoreLikeThisTest {

    private fun film(title: String, year: Int?, genres: List<String> = listOf("Sciencefiction", "Actie"), director: String? = null, cast: List<String> = emptyList(), rating: Double = 7.0) =
        Taste.Film("$title|$year", "$title|$year".hashCode(), title, null, year, rating, genres, listOfNotNull(director), cast)

    private val matrix = film("The Matrix", 1999, director = "Lana Wachowski", cast = listOf("Keanu Reeves"))
    private val reloaded = film("The Matrix Reloaded", 2003, director = "Lana Wachowski", cast = listOf("Keanu Reeves"))
    private val resurrections = film("The Matrix Resurrections", 2021, director = "Lana Wachowski", cast = listOf("Keanu Reeves"))
    private val wick = film("John Wick", 2014, listOf("Actie"), "Chad Stahelski", listOf("Keanu Reeves"))
    private val inception = film("Inception", 2010, director = "Christopher Nolan", rating = 8.8)
    private val romance = film("The Notebook", 2004, listOf("Romantiek"), "Nick Cassavetes")

    private fun titles(film: Taste.Film, vararg others: Taste.Film, disliked: Set<String> = emptySet()) =
        MoreLikeThis.pick(film, others.toList(), disliked).map { it.film.title }

    @Test
    fun `the series comes before look-alikes, the next part before the earlier one`() {
        val got = MoreLikeThis.pick(reloaded, listOf(inception, matrix, wick, resurrections, reloaded), emptySet())
        assertEquals(listOf("The Matrix Resurrections", "The Matrix"), got.filter { it.part }.map { it.film.title })
        assertEquals(listOf(true, true, false, false), got.map { it.part })
    }

    @Test
    fun `a film with nothing in common stays out, however well rated`() {
        assertFalse("The Notebook" in titles(matrix, romance.copy(rating = 10.0), inception))
    }

    @Test
    fun `sharing an actor beats sharing only part of the genre`() {
        val other = film("Fast Cars", 2014, listOf("Actie"), "Iemand Anders", listOf("Een Ander"))
        assertEquals(listOf("John Wick", "Fast Cars"), titles(matrix, other, wick))
    }

    @Test
    fun `numbered parts belong together with another cast, titles that only start alike do not`() {
        val scream = film("Scream", 1996, listOf("Horror"), "Wes Craven")
        val scream2 = film("Scream 2 4K - 1997", 1997, listOf("Horror"), "Een Ander")
        assertTrue(MoreLikeThis.pick(scream, listOf(scream2), emptySet()).single().part)
        val minute = film("New York Minute", 2004, listOf("Komedie"), "Dennie Gordon")
        val stories = film("New York Stories", 1989, listOf("Komedie"), "Woody Allen")
        assertFalse(MoreLikeThis.pick(minute, listOf(stories), emptySet()).single().part)
    }

    @Test
    fun `accents in a title don't hide the next part`() {
        assertTrue(MoreLikeThis.pick(film("Amélie", 2001), listOf(film("Amélie 2", 2005)), emptySet()).single().part)
    }

    @Test
    fun `another copy of the film playing is not a film like it`() {
        assertEquals(emptyList<String>(), titles(matrix, matrix.copy(key = "603", streamId = 1, title = "The Matrix 4K - 1999")))
    }

    @Test
    fun `a thumb down keeps a look-alike away`() {
        assertEquals(listOf("John Wick"), titles(matrix, inception, wick, disliked = setOf(inception.key)))
    }

    @Test
    fun `one director doesn't fill the row`() {
        val nolan = (1..10).map { film("Verhaal ${'a' + it}", 2000 + it, director = "Christopher Nolan") }
        assertEquals(3, titles(inception, *nolan.toTypedArray()).size)
    }

    @Test
    fun `a film without details gets its numbered parts and no guesses`() {
        val bare = film("Toy Story", 1995, emptyList())
        assertEquals(listOf("Toy Story 2"), titles(bare, film("Toy Story 2", 1999, listOf("Animatie")), inception))
    }

    @Test
    fun `a common title word with shared actors is no endless series, and stays quick`() {
        val all = (13..5000).map { film("Film $it", 1990 + it % 30, cast = listOf("Acteur ${it % 25}", "Acteur ${100 + it % 60}")) }
        val started = System.nanoTime()
        val got = MoreLikeThis.pick(all[2], all, emptySet())
        val ms = (System.nanoTime() - started) / 1_000_000
        assertTrue("no part of a series among them", got.none { it.part })
        assertEquals(20, got.size)
        assertTrue("took $ms ms", ms < 5_000)
    }

    /** Each film's next part, from the first on, until there is none. */
    private fun chain(films: List<Taste.Film>, dates: Map<Int, String> = emptyMap()): List<String> {
        var at = films.first()
        val seen = mutableListOf(at.title)
        while (seen.size <= films.size) {
            val row = listOf(MoreLikeThis.Match(at, part = false)) + MoreLikeThis.pick(at, films.shuffled() + romance + inception, emptySet())
            at = MoreLikeThis.next(MoreLikeThis.dated(row, dates)) ?: return seen
            seen += at.title
        }
        error("a loop: $seen")
    }

    @Test
    fun `the next part follows the release, two parts in one year by their dates`() {
        val revolutions = film("The Matrix Revolutions", 2003, director = "Lana Wachowski", cast = listOf("Keanu Reeves"))
        // Titled the other way round than they came out, so only the date can tell.
        val first = reloaded.copy(title = "The Matrix Zwei", key = "z")
        val dates = mapOf(first.streamId to "2003-05-15", revolutions.streamId to "2003-11-05")
        assertEquals(listOf("The Matrix", "The Matrix Zwei", "The Matrix Revolutions", "The Matrix Resurrections"), chain(listOf(matrix, first, revolutions, resurrections), dates))
        val row = listOf(MoreLikeThis.Match(matrix, false)) + MoreLikeThis.pick(matrix, listOf(first, revolutions, resurrections), emptySet())
        assertEquals("only those two need looking up", setOf(first, revolutions), MoreLikeThis.undated(row).toSet())
    }

    @Test
    fun `Die Hard goes on under titles that start differently`() {
        fun hard(title: String, year: Int) = film(title, year, listOf("Actie"), "Regisseur $year", listOf("Bruce Willis"))
        val films = listOf(hard("Die Hard", 1988), hard("Die Hard 2", 1990), hard("Die Hard with a Vengeance", 1995), hard("Live Free or Die Hard", 2007), hard("A Good Day to Die Hard", 2013))
        assertEquals(films.map { it.title }, chain(films))
        assertEquals("another film with the same actor is no part", emptyList<String>(), MoreLikeThis.pick(films[0], listOf(hard("The Sixth Sense", 1999)), emptySet()).filter { it.part }.map { it.film.title })
    }

    @Test
    fun `The Hunger Games run to their last part`() {
        val games = listOf(
            film("The Hunger Games", 2012, director = "Gary Ross", cast = listOf("Jennifer Lawrence")),
            film("The Hunger Games: Catching Fire", 2013, director = "Francis Lawrence", cast = listOf("Jennifer Lawrence")),
            film("The Hunger Games: Mockingjay - Part 1", 2014, director = "Francis Lawrence", cast = listOf("Jennifer Lawrence")),
            film("The Hunger Games: Mockingjay - Part 2", 2015, director = "Francis Lawrence", cast = listOf("Jennifer Lawrence")),
            film("The Hunger Games: The Ballad of Songbirds & Snakes", 2023, director = "Francis Lawrence", cast = listOf("Rachel Zegler")),
        )
        assertEquals(games.map { it.title }, chain(games))
    }

    @Test
    fun `a look-alike is never the next part`() {
        assertEquals(null, MoreLikeThis.next(listOf(MoreLikeThis.Match(matrix, false)) + MoreLikeThis.pick(matrix, listOf(inception, wick), emptySet())))
    }

    // As providers name them: with a number, with only the subtitle, or known by TMDB id alone.
    private val saga = listOf(
        film("Star Wars: Episode I - The Phantom Menace", 1999), film("Star Wars: Attack of the Clones 4K - 2002", 2002),
        film("Star Wars: Episode III - Revenge of the Sith", 2005), film("Star Wars", 1977), film("The Empire Strikes Back", 1980),
        film("Star Wars: De terugkeer van de Jedi", 1983).copy(key = "1892"), film("Star Wars: Episode VII - The Force Awakens", 2015),
        film("Star Wars: The Last Jedi", 2017), film("Star Wars: The Rise of Skywalker", 2019),
    )
    private val rogueOne = film("Rogue One: A Star Wars Story", 2016, director = "Gareth Edwards", cast = listOf("Felicity Jones"))
    private val solo = film("Solo: A Star Wars Story", 2018, director = "Ron Howard", cast = listOf("Alden Ehrenreich"))

    @Test
    fun `Star Wars goes by episode number, I to IX, and stops there`() {
        assertEquals(saga.map { it.title }, chain(saga))
        val last = listOf(MoreLikeThis.Match(saga.last(), false)) + MoreLikeThis.pick(saga.last(), saga + rogueOne + solo, emptySet())
        assertEquals("a spin-off is no tenth episode", null, MoreLikeThis.next(last))
    }

    @Test
    fun `Rogue One and Solo are shown with Star Wars, after the episodes`() {
        val got = MoreLikeThis.pick(saga[3], (saga + solo + rogueOne + inception).shuffled(), emptySet())
        assertEquals(listOf(5, 6, 7, 8, 9, 1, 2, 3).map { saga[it - 1].title } + listOf(rogueOne.title, solo.title), got.filter { it.part }.map { it.film.title })
        val fromRogue = MoreLikeThis.pick(rogueOne, saga + solo, emptySet())
        assertEquals("and back", saga.map { it.title } + solo.title, fromRogue.filter { it.part }.map { it.film.title })
        assertEquals("no next after a spin-off", null, MoreLikeThis.next(listOf(MoreLikeThis.Match(rogueOne, false)) + fromRogue))
    }

    @Test
    fun `parodies, documentaries and a second version of an episode are no parts of Star Wars`() {
        val odd = listOf(
            film("LEGO Star Wars: Episode V", 2009), film("Robot Chicken: Star Wars Episode III", 2010),
            film("Star Wars: The Legacy Revealed", 2007, listOf("Documentaire")), film("Star Wars: Episode IV - Een nieuwe hoop", 1978), film("Solo", 2008),
        )
        assertEquals(emptyList<String>(), MoreLikeThis.pick(saga[3], odd, emptySet()).filter { it.part }.map { it.film.title })
    }
}
