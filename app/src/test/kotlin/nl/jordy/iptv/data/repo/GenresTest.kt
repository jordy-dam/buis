package nl.jordy.iptv.data.repo

import org.junit.Assert.assertEquals
import org.junit.Test

class GenresTest {

    @Test
    fun `messy provider fields become clean Dutch chips`() {
        assertEquals(listOf("Drama", "Misdaad"), Genres.split("Drama, Misdaad"))
        assertEquals(listOf("Actie", "Avontuur"), Genres.split("Action & Adventure"))
        assertEquals(listOf("Komedie"), Genres.split("Comedy / Komedie"))
        // The same chip (and taste) as films call it: "Sciencefiction", "Fantasie".
        assertEquals(listOf("Sciencefiction", "Fantasie"), Genres.split("Sci-Fi & Fantasy"))
        assertEquals(emptyList<String>(), Genres.split(null))
        assertEquals("fragments like 'TV' are noise", emptyList<String>(), Genres.split(" , TV"))
    }
}
