package nl.jordy.iptv.data.repo

import nl.jordy.iptv.data.repo.FilmSeries.Film
import org.junit.Assert.assertEquals
import org.junit.Test

class FilmSeriesTest {
    private fun order(vararg films: Film) = FilmSeries.order(films.toList()).map { films[it].title }
    private val keanu = setOf("keanu reeves")

    @Test fun `parts of the same year follow the full date, not the search rank`() = assertEquals(
        listOf("The Matrix", "The Matrix Reloaded", "Matrix Revolutions", "The Matrix Resurrections"),
        order(
            Film("The Matrix", "1999-03-31", keanu), Film("Matrix Revolutions", "2003-11-05", keanu),
            Film("The Matrix Resurrections", "2021-12-16", keanu), Film("The Matrix Reloaded", "2003-05-15", keanu),
        ),
    )

    @Test fun `a series without numbers or a first film is recognised by its name`() = assertEquals(
        listOf("Harry Potter en de Geheime Kamer", "Harry Potter and the Goblet of Fire", "Harry Potter en de Halfbloed Prins"),
        order(
            Film("Harry Potter en de Halfbloed Prins", "2009-07-15"), Film("Harry Potter en de Geheime Kamer", "2002-11-13"),
            Film("Harry Potter and the Goblet of Fire", "2005-11-16"),
        ),
    )

    @Test fun `numbers and filler words in the name don't split a series`() = assertEquals(
        listOf("The Fast and the Furious", "2 Fast 2 Furious", "Fast & Furious 6"),
        order(Film("Fast & Furious 6", "2013-05-21"), Film("2 Fast 2 Furious", "2003-06-05"), Film("The Fast and the Furious", "2001-06-22")),
    )

    @Test fun `other films keep their place, the series sits where its first hit was`() = assertEquals(
        listOf("Heat", "Scream 2", "Scream 3", "Alien"),
        order(Film("Heat", "1995"), Film("Scream 3", "2000"), Film("Alien", "1979"), Film("Scream 2", "1997")),
    )

    @Test fun `one shared word is not a series unless someone is in both`() {
        val films = arrayOf(Film("Love", "2015", setOf("a")), Film("Love Actually", "2003", setOf("b")))
        assertEquals(listOf("Love", "Love Actually"), order(*films))
    }

    @Test fun `without dates the part number decides, without either nothing moves`() {
        assertEquals(listOf("Rocky", "Rocky II", "Rocky III"), order(Film("Rocky III"), Film("Rocky"), Film("Rocky II")))
        assertEquals(listOf("Star Wars: B", "Star Wars: A"), order(Film("Star Wars: B"), Film("Star Wars: A", "1977")))
    }

    @Test fun `only films that may be in a series are looked up`() = assertEquals(
        listOf(0, 1),
        FilmSeries.incomplete(listOf(Film("Matrix"), Film("Matrix Reloaded"), Film("Heat"), Film("John Wick", "2014-10-22", keanu), Film("John Wick 2", "2017-02-08", keanu))),
    )
}
