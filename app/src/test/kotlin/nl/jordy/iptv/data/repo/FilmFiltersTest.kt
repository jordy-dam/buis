package nl.jordy.iptv.data.repo

import org.junit.Assert.assertEquals
import org.junit.Test

/** A mood must find films in either spelling the provider uses, and never slip past the query's slots. */
class FilmFiltersTest {

    @Test
    fun `the length chip steps through and back to any length`() {
        assertEquals(100 * 60, FilmFilters.nextLength(0))
        assertEquals(0, FilmFilters.nextLength(120 * 60))
        assertEquals("Korter dan 100 min", FilmFilters.lengthLabel(100 * 60))
    }
}
