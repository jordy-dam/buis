package nl.jordy.iptv.data.repo

import nl.jordy.iptv.data.db.SearchEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaitsTest {
    private fun hit(type: String, id: Int, title: String) = SearchEntity(title, type, id, "1", "NL")

    private val old2024 = hit("MOVIE", 10, "The Painter")
    private val channel = hit("LIVE", 3, "The Painter TV")

    @Test fun `what the search already found when the wait started never counts as arrived`() {
        val known = Waits.known(listOf(old2024, channel))
        assertEquals("channels aren't films: only films and series are remembered", "MOVIE:10", known)
        assertNull(Waits.firstNew(listOf(old2024, channel), known, "The Painter"))
    }

    @Test fun `a film that arrives later is found, even with an older one of the same name`() {
        val known = Waits.known(listOf(old2024))
        val new2027 = hit("MOVIE", 99, "The Painter")
        assertEquals(new2027, Waits.firstNew(listOf(old2024, new2027), known, "The Painter"))
    }

    @Test fun `nothing found at the start means anything that turns up is new`() {
        val arrived = hit("MOVIE", 99, "The Painter")
        assertEquals(arrived, Waits.firstNew(listOf(arrived), Waits.known(emptyList()), "the painter"))
    }

    @Test fun `of several new hits, the film whose title starts with the term wins`() {
        val wife = hit("MOVIE", 50, "A Painter's Wife")
        val series = hit("SERIES", 7, "The Painter")
        val film = hit("MOVIE", 99, "The Painter")
        assertEquals(film, Waits.firstNew(listOf(wife, series, film), "", "The Painter"))
        assertEquals("a series when no film arrived", series, Waits.firstNew(listOf(series), "", "The Painter"))
    }

    @Test fun `a new channel with the name is no reason to call`() {
        assertNull(Waits.firstNew(listOf(channel), "", "The Painter"))
    }

    @Test fun `another language version of a film that was already there is not the film you wait for`() {
        val ids = mapOf(10 to Waits.movieIdentity("The Painter", 2024, 555), 11 to Waits.movieIdentity("The Painter", 2024, 555), 99 to Waits.movieIdentity("The Painter", 2027, 777))
        val identity: (SearchEntity) -> List<String> = { ids[it.itemId].orEmpty() }
        val known = Waits.known(listOf(old2024), identity)
        val nlVersion = hit("MOVIE", 11, "The Painter")
        assertNull(Waits.firstNew(listOf(old2024, nlVersion), known, "The Painter", identity))
        val new2027 = hit("MOVIE", 99, "The Painter")
        assertEquals(new2027, Waits.firstNew(listOf(old2024, nlVersion, new2027), known, "The Painter", identity))
    }

    @Test fun `without a TMDB id, the same title and year is the same film`() {
        val ids = mapOf(10 to Waits.movieIdentity("The Painter", 2024, null), 11 to Waits.movieIdentity("the painter", 2024, null))
        val identity: (SearchEntity) -> List<String> = { ids[it.itemId].orEmpty() }
        assertNull(Waits.firstNew(listOf(hit("MOVIE", 11, "The Painter")), Waits.known(listOf(old2024), identity), "The Painter", identity))
    }
}
