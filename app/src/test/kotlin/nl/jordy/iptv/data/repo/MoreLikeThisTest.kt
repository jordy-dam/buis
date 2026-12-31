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
}
