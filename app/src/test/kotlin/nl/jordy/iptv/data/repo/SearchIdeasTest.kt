package nl.jordy.iptv.data.repo

import nl.jordy.iptv.data.settings.SearchHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class SearchIdeasTest {
    /** Pressing a card types its words: words the search doesn't take as a period would look for a title called "jaren 90". */
    @Test
    fun `every period on a card is one the search understands`() =
        SearchIdeas.periods(2026, "2010–2019").forEach { assertNotNull(it, PeriodSearch.parse(it)) }

    @Test
    fun `the time you like isn't there twice`() {
        assertEquals(listOf("2026", "2025", "jaren 90", "jaren 80", "2000–2009"), SearchIdeas.periods(2026, "jaren 90"))
        // Mijn smaak can also say "recent", which is no period to search for.
        assertEquals(listOf("2026", "2025", "jaren 90", "jaren 80", "2000–2009"), SearchIdeas.periods(2026, "recent"))
    }

    @Test
    fun `who you like goes first and only once`() {
        val names = SearchIdeas.names(listOf("Greta Gerwig", "tom hanks"), kids = false)
        assertEquals(listOf("Greta Gerwig", "tom hanks"), names.take(2))
        assertEquals(1, names.count { it.equals("Tom Hanks", ignoreCase = true) })
    }

    @Test
    fun `a kids profile gets no names for grown-ups`() = assertFalse(SearchIdeas.names(emptyList(), kids = true).isNotEmpty())

    @Test
    fun `searching again moves it to the front`() {
        assertEquals(listOf("Dune", "f1"), SearchHistory.added(listOf("f1", "dune"), " Dune "))
        assertEquals(SearchHistory.MAX, SearchHistory.added((1..SearchHistory.MAX).map { "$it" }, "nieuw").size)
        assertEquals(listOf("f1"), SearchHistory.added(listOf("f1"), "  "))
    }
}
