package nl.jordy.iptv.data.repo

import nl.jordy.iptv.data.repo.Taste.DISLIKE
import nl.jordy.iptv.data.repo.Taste.LIKE
import nl.jordy.iptv.data.repo.Taste.UNKNOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** "Voor jou" must follow what someone said they liked, never what they disliked or already saw. */
class TasteTest {

    private fun film(
        key: String,
        genres: List<String> = emptyList(),
        director: String? = null,
        cast: List<String> = emptyList(),
        rating: Double? = 7.0,
        versions: Int = 1,
        year: Int? = 2010,
        minutes: Int? = null,
    ) = Taste.Film(key, key.hashCode(), key, "https://img/$key.jpg", year, rating, genres, listOfNotNull(director), cast, versions, minutes?.times(60))

    private val inception = film("Inception", listOf("Sciencefiction", "Actie"), "Christopher Nolan", listOf("Leonardo DiCaprio"))
    private val notebook = film("The Notebook", listOf("Romantiek", "Drama"), "Nick Cassavetes", listOf("Ryan Gosling"))

    private val interstellar = film("Interstellar", listOf("Sciencefiction", "Drama"), "Christopher Nolan", listOf("Matthew McConaughey"))
    private val tenet = film("Tenet", listOf("Actie", "Sciencefiction"), "Christopher Nolan")
    private val dearJohn = film("Dear John", listOf("Romantiek", "Drama"), "Lasse Hallström")
    private val laLaLand = film("La La Land", listOf("Romantiek", "Muziek"), "Damien Chazelle", listOf("Ryan Gosling"))
    private val cartoon = film("Cartoon", listOf("Animatie"))
    private val all = listOf(interstellar, tenet, dearJohn, laLaLand, cartoon)

    @Test
    fun `liking a Nolan film and disliking a romance puts Nolan first and romance out`() {
        val got = Taste.suggest(all, listOf(Taste.Vote(inception, LIKE), Taste.Vote(notebook, DISLIKE)), exclude = emptySet())
        val titles = got.map { it.film.title }
        assertEquals("the two Nolan films lead", setOf("Tenet", "Interstellar"), titles.take(2).toSet())
        assertFalse("pure romance from the disliked corner is not suggested", "Dear John" in titles)
        assertFalse("nothing in common with any liked film: no suggestion", "Cartoon" in titles)
    }

    @Test
    fun `the reason names the liked film it has most in common with`() {
        val got = Taste.suggest(all, listOf(Taste.Vote(inception, LIKE), Taste.Vote(notebook, LIKE)), exclude = emptySet())
        assertEquals("Inception", got.first { it.film.key == "Tenet" }.because)
        assertEquals("The Notebook", got.first { it.film.key == "La La Land" }.because)
    }

    @Test
    fun `watched and voted films are never suggested`() {
        val votes = listOf(Taste.Vote(inception, LIKE), Taste.Vote(tenet, DISLIKE))
        val got = Taste.suggest(all + inception, votes, exclude = setOf("Interstellar")).map { it.film.key }
        assertFalse("voted on", "Inception" in got || "Tenet" in got)
        assertFalse("already watched", "Interstellar" in got)
    }

    @Test
    fun `one taste for films and series - liking Breaking Bad brings crime films`() {
        // Series come with genre and year only: no director or cast in the provider's series list.
        val breakingBad = film("series:breaking bad|2008", listOf("Drama", "Misdaad"), year = 2008)
        val crimeFilm = film("Crime film", listOf("Misdaad", "Thriller"))
        val cartoonFilm = film("Cartoon film", listOf("Animatie"))
        val got = Taste.suggest(listOf(cartoonFilm, crimeFilm), listOf(Taste.Vote(breakingBad, LIKE)), emptySet())
        assertEquals(listOf("Crime film"), got.map { it.film.key })
        assertEquals("series:breaking bad|2008", got.first().because)
    }

    @Test
    fun `wil ik zien pulls a little, but is never named as liked`() {
        val wanted = film("Wanted series", listOf("Misdaad"))
        val crime = film("Crime film", listOf("Misdaad"))
        val got = Taste.suggest(listOf(crime, wanted), listOf(Taste.Vote(wanted, Taste.WANT)), emptySet())
        assertEquals("the wanted one itself first, so it can be found again", listOf("Wanted series", "Crime film"), got.map { it.film.key })
        assertTrue(got.first().wanted)
        assertEquals("not in the other type's row", listOf("Crime film"), Taste.suggest(listOf(crime), listOf(Taste.Vote(wanted, Taste.WANT)), emptySet()).map { it.film.key })
        assertEquals("no 'omdat je Wanted series leuk vond': it wasn't seen", null, got.last().because)
        val w = Taste.weights(listOf(Taste.Vote(wanted, Taste.WANT), Taste.Vote(inception, LIKE)))
        assertTrue("a third of a thumb", w.getValue("g:misdaad") < w.getValue("g:sciencefiction"))
    }

    @Test
    fun `mijn smaak names what pulls and what pushes away`() {
        val votes = listOf(
            Taste.Vote(inception, LIKE),
            Taste.Vote(interstellar, LIKE),
            Taste.Vote(notebook, DISLIKE),
            Taste.Vote(film("Some 90s film", listOf("Thriller"), year = 1995), Taste.WANT),
        )
        val s = Taste.summary(votes)
        assertEquals(2, s.likes); assertEquals(1, s.dislikes); assertEquals(1, s.wants)
        assertEquals("Sciencefiction", s.genres.first())
        assertEquals(listOf("Christopher Nolan"), s.directors)
        assertTrue("Romantiek" in s.avoid)
        assertEquals("2010–2019", s.period)
        assertTrue(Taste.summary(emptyList()).empty)
        val junk = Taste.summary(listOf(Taste.Vote(film("Wrestling", listOf("Smackdown")), DISLIKE), Taste.Vote(notebook, DISLIKE)), realGenres = setOf("romantiek", "drama"))
        assertFalse("a recording's label isn't a genre to name", "Smackdown" in junk.avoid)
        assertTrue("Romantiek" in junk.avoid)
    }

    @Test
    fun `without a single thumb up there is nothing to suggest`() {
        val votes = listOf(Taste.Vote(notebook, DISLIKE), Taste.Vote(inception, UNKNOWN))
        assertTrue(Taste.suggest(all, votes, exclude = emptySet()).isEmpty())
    }

    @Test
    fun `ken ik niet weighs nothing`() {
        assertTrue(Taste.weights(listOf(Taste.Vote(inception, UNKNOWN))).isEmpty())
    }

    @Test
    fun `a film with many genres does not win on count alone`() {
        val liked = film("Liked", listOf("Actie"))
        val focused = film("Focused", listOf("Actie"), rating = 6.5)
        val sprawling = film("Sprawling", listOf("Actie", "Avontuur", "Komedie", "Familie"), rating = 6.5)
        val got = Taste.suggest(listOf(sprawling, focused), listOf(Taste.Vote(liked, LIKE)), emptySet())
        assertEquals("Focused", got.first().film.key)
    }

    @Test
    fun `the provider rating only orders films that share the same taste`() {
        val liked = film("Liked", listOf("Thriller"), "Director X")
        val sameDirectorLow = film("SameDirector", listOf("Thriller"), "Director X", rating = 5.0)
        val genreOnlyTop = film("GenreOnly", listOf("Thriller"), rating = 9.5)
        val got = Taste.suggest(listOf(genreOnlyTop, sameDirectorLow), listOf(Taste.Vote(liked, LIKE)), emptySet())
        assertEquals("SameDirector", got.first().film.key)
    }

    @Test
    fun `a round is four hits, three classics and three more genres, taking turns`() {
        val hits = (1..20).map { film("Hit $it", listOf("Actie"), rating = 7.0, versions = 50 + it, year = 2022) }
        val classics = (1..20).map { film("Classic $it", listOf("Drama"), rating = 8.0 + it / 100.0, versions = 2, year = 1985) }
        val others = listOf("Horror", "Animatie", "Western", "Komedie").flatMap { g -> (1..15).map { film("$g film $it", listOf(g), versions = 5, year = 2012) } }
        val got = Taste.probes(hits + classics + others, emptySet(), random = Random(3), thisYear = 2026)
        assertEquals(10, got.size)
        assertEquals(4, got.count { it.title.startsWith("Hit") })
        assertEquals(3, got.count { it.title.startsWith("Classic") })
        assertEquals("the other three come from genres the round doesn't have yet", 3, got.count { it.genres.first() in setOf("Horror", "Animatie", "Western", "Komedie") })
        assertEquals("kinds take turns, so no four hits in a row", listOf("Hit", "Classic"), got.take(2).map { it.title.substringBefore(' ') })
    }

    @Test
    fun `hits are recent and widely carried, classics old and highly rated`() {
        val filler = (1..15).flatMap { i -> listOf("Actie", "Drama").map { g -> film("$g filler $i", listOf(g), versions = 1, year = 2012, rating = 6.0) } }
        val oldButEverywhere = film("Old everywhere", listOf("Actie"), versions = 99, year = 1999, rating = 7.0)
        val newHit = film("New hit", listOf("Actie"), versions = 40, year = 2023)
        val lowRatedOld = film("Old so-so", listOf("Drama"), rating = 6.5, year = 1990)
        val greatOld = film("Old great", listOf("Drama"), rating = 8.6, year = 1994)
        val concert = film("Live in London 1979", listOf("Muziek"), rating = 9.0, versions = 200, year = 1979)
        val got = Taste.probes(listOf(oldButEverywhere, newHit, lowRatedOld, greatOld, concert) + filler + (1..15).map { film("Muziek $it", listOf("Muziek"), year = 2012, rating = 6.0) }, emptySet(), random = Random(1), thisYear = 2026)
        assertEquals("first comes the hit, then the classic (a feature film, not a concert)", listOf("New hit", "Old great"), got.take(2).map { it.title })
    }

    @Test
    fun `series classics run to 2015 and reality is never a classic`() {
        val filler = (1..15).map { film("Drama filler $it", listOf("Drama"), rating = 6.0, year = 2012, versions = 1) } +
            (1..15).map { film("Reality filler $it", listOf("Reality"), rating = 6.0, year = 2012, versions = 1) }
        val breakingBad = film("Breaking Bad", listOf("Drama", "Misdaad"), rating = 8.9, year = 2008, versions = 30)
        val realityShow = film("Geer en Goor", listOf("Reality"), rating = 8.0, year = 2005, versions = 40)
        val got = Taste.probes(filler + breakingBad + realityShow, emptySet(), random = Random(5), thisYear = 2026, classicUntil = Taste.SERIES_CLASSIC_UNTIL)
        // No hits in this catalog, so the round opens with its classics: Breaking Bad, not the reality show.
        assertEquals("Breaking Bad", got.first().title)
    }

    @Test
    fun `recordings and tv shows with a genre of their own stay out of the round`() {
        val films = (1..20).flatMap { i -> listOf("Actie", "Drama").map { g -> film("$g $i", listOf(g), versions = 3, year = 2015) } }
        val race = film("Formule 1 Miami Race", listOf("F10"), versions = 90, year = 2015)
        val wrestling = (1..20).map { film("AEW Dynamite $it", listOf("TV Film"), versions = 90, year = 2024) }
        val got = Taste.probes(films + race + wrestling, emptySet(), random = Random(4), thisYear = 2026).map { it.title }
        assertEquals(10, got.size)
        assertTrue(got.none { it.startsWith("Formule") || it.startsWith("AEW") })
    }

    @Test
    fun `a round never repeats voted films`() {
        val pool = (1..60).map { film("Film $it", listOf(listOf("Actie", "Drama", "Horror")[it % 3]), versions = it, year = 2015 + it % 10) }
        val voted = pool.take(10).map { it.key }.toSet()
        val got = Taste.probes(pool, voted, random = Random(2), thisYear = 2026)
        assertEquals(10, got.map { it.key }.distinct().size)
        assertTrue(got.none { it.key in voted })
    }

    @Test
    fun `films without a poster in the list still make a full round, series without one stay out`() {
        // The provider left the poster out for most films: a round of only the rest was nearly empty.
        val pool = (1..60).map { film("Film $it", listOf(listOf("Actie", "Drama", "Horror")[it % 3]), versions = it, year = 2015 + it % 10).copy(posterUrl = null) }
        assertEquals(10, Taste.probes(pool, emptySet(), random = Random(2), thisYear = 2026).size)
        assertTrue(Taste.probes(pool, emptySet(), random = Random(2), thisYear = 2026, needsPoster = true).isEmpty())
    }

    @Test
    fun `liking long films and the nineties nudges, but is never the reason on its own`() {
        val liked = film("Liked", listOf("Drama"), year = 1994, minutes = 170)
        val longNinetiesDrama = film("Long 90s drama", listOf("Drama"), year = 1997, minutes = 160, rating = 6.5)
        val shortNewDrama = film("Short new drama", listOf("Drama"), year = 2021, minutes = 85, rating = 6.5)
        val longNinetiesHorror = film("Long 90s horror", listOf("Horror"), year = 1996, minutes = 150)
        val got = Taste.suggest(listOf(shortNewDrama, longNinetiesDrama, longNinetiesHorror), listOf(Taste.Vote(liked, LIKE)), emptySet()).map { it.film.title }
        assertEquals(listOf("Long 90s drama", "Short new drama"), got)
    }

    @Test
    fun `length and period buckets`() {
        assertEquals("kort", Taste.length(80 * 60))
        assertEquals(null, Taste.length(110 * 60))
        assertEquals("lang", Taste.length(150 * 60))
        assertEquals(null, Taste.length(null))
        assertEquals("1990", Taste.period(1994))
        assertEquals("voor 1980", Taste.period(1962))
        assertEquals(2008, Taste.yearOf(null, "The Dark Knight 4K - 2008"))
        assertEquals(1999, Taste.yearOf(1999, "The Matrix"))
    }

    @Test
    fun `titles in the reason line lose the provider's quality label and year, not a year that is the title`() {
        assertEquals("The Dark Knight", Taste.displayTitle("The Dark Knight 4K - 2008"))
        assertEquals("Frozen II", Taste.displayTitle("Frozen II (2019)"))
        assertEquals("Blade Runner 2049", Taste.displayTitle("Blade Runner 2049"))
        assertEquals("1917", Taste.displayTitle("1917"))
        assertEquals("Raging Bull", Taste.displayTitle("Raging Bull 1980", 1980))
        assertEquals("Blade Runner 2049", Taste.displayTitle("Blade Runner 2049", 2017))
        assertEquals("1917", Taste.displayTitle("1917", 2019))
    }

    @Test
    fun `the rating reads the Dutch way and is left out when the provider has none`() {
        assertEquals("★ 7,8", Taste.ratingLabel(7.83))
        assertEquals("★ 10,0", Taste.ratingLabel(12.0))
        assertEquals(null, Taste.ratingLabel(0.0))
        assertEquals(null, Taste.ratingLabel(null))
    }

    @Test
    fun `names split the provider's lists`() {
        assertEquals(listOf("Christopher Nolan", "Emma Thomas"), Taste.names("Christopher Nolan, Emma Thomas"))
        assertEquals(listOf("A B", "C D"), Taste.names("A B / C D"))
        assertTrue(Taste.names(null).isEmpty())
    }

    // Vervolgdelen: who saw part 1 wants to know part 2 is there, before any taste guess.

    @Test
    fun `seeing part one brings the next parts first, in order, and not the ones already seen`() {
        val one = film("Toy Story", listOf("Animatie"), year = 1995)
        val two = film("Toy Story 2", listOf("Animatie"), year = 1999)
        val three = film("Toy Story 3", listOf("Animatie"), year = 2010)
        val four = film("Toy Story 4 (2019)", listOf("Animatie"), year = 2019)
        val inceptionFan = Taste.Vote(inception, LIKE)
        val got = Taste.suggest(listOf(four, interstellar, three, two, one), listOf(inceptionFan), exclude = setOf("Toy Story", "Toy Story 3"))
        assertEquals(listOf("Toy Story 2", "Toy Story 4 (2019)"), got.take(2).map { it.film.key })
        assertEquals("Toy Story", got.first().sequelOf)
        assertEquals("then the taste ranking", "Interstellar", got[2].film.key)
    }

    @Test
    fun `parts also follow without any thumbs, and a disliked part stops the series`() {
        val one = film("Rocky", listOf("Drama"), year = 1976)
        val two = film("Rocky II", listOf("Drama"), year = 1979)
        assertEquals(listOf("Rocky II"), Taste.suggest(listOf(one, two), emptyList(), exclude = setOf("Rocky")).map { it.film.key })
        val three = film("Rocky III", listOf("Drama"), year = 1982)
        val got = Taste.suggest(listOf(one, two, three), listOf(Taste.Vote(two, DISLIKE)), exclude = setOf("Rocky"))
        assertTrue(got.none { it.sequelOf != null })
    }

    @Test
    fun `part numbers in the ways providers write them`() {
        assertEquals("toy story" to 2, Taste.part("Toy Story 2", 1999))
        assertEquals("the godfather" to 2, Taste.part("The Godfather Part II", 1974))
        assertEquals("kill bill" to 1, Taste.part("Kill Bill: Vol. 1", 2003))
        assertEquals("dune" to 2, Taste.part("Dune: Part Two 4K", 2024))
        assertEquals("home alone" to 2, Taste.part("Home Alone 2: Lost in New York", 1992))
        assertEquals("a year is no part", "blade runner 2049" to 1, Taste.part("Blade Runner 2049", 2017))
        assertEquals("inception" to 1, Taste.part("Inception - 2010", 2010))
    }

    // One liked classic must not turn the row into its director's 1970s filmography.

    @Test
    fun `one liked old film does not bring old films, two from that time do`() {
        val godfather = film("The Godfather", listOf("Misdaad", "Drama"), "Francis Ford Coppola", listOf("Al Pacino"), year = 1972)
        val conversation = film("The Conversation", listOf("Misdaad", "Drama"), "Francis Ford Coppola", year = 1974)
        val newCrime = film("New crime", listOf("Misdaad"), year = 2019)
        val one = Taste.suggest(listOf(conversation, newCrime), listOf(Taste.Vote(godfather, LIKE)), emptySet()).map { it.film.key }
        assertEquals(listOf("New crime"), one)

        val serpico = film("Serpico", listOf("Misdaad", "Drama"), "Sidney Lumet", listOf("Al Pacino"), year = 1973)
        val two = Taste.suggest(listOf(conversation, newCrime), listOf(Taste.Vote(godfather, LIKE), Taste.Vote(serpico, LIKE)), emptySet()).map { it.film.key }
        assertEquals(listOf("The Conversation", "New crime"), two)
    }

    @Test
    fun `one liked Eastwood film brings at most two more of his, and room for others`() {
        val granTorino = film("Gran Torino", listOf("Drama"), "Clint Eastwood", listOf("Clint Eastwood"), year = 2008)
        val eastwood = (1..5).map { film("Eastwood $it", listOf("Drama"), "Clint Eastwood", listOf("Clint Eastwood"), year = 2000 + it) }
        val otherDrama = film("Other drama", listOf("Drama"), "Someone Else", year = 2015)
        val got = Taste.suggest(eastwood + otherDrama, listOf(Taste.Vote(granTorino, LIKE)), emptySet()).map { it.film.key }
        assertEquals(2, got.count { it.startsWith("Eastwood") })
        assertTrue("Other drama" in got)
    }

    // Superleuk: a favourite of favourites pulls harder and is the one named.

    @Test
    fun `superleuk pulls harder than leuk and is named first as the reason`() {
        val heat = film("Heat", listOf("Misdaad"), "Michael Mann", year = 1995)
        val drive = film("Drive", listOf("Misdaad"), "Nicolas Winding Refn", year = 2011)
        val manns = film("Mann thriller", listOf("Misdaad"), "Michael Mann", year = 2015)
        val refns = film("Refn thriller", listOf("Misdaad"), "Nicolas Winding Refn", year = 2016)
        val got = Taste.suggest(listOf(refns, manns), listOf(Taste.Vote(drive, LIKE), Taste.Vote(heat, Taste.SUPER)), emptySet())
        assertEquals("Mann thriller", got.first().film.key)
        val w = Taste.weights(listOf(Taste.Vote(drive, LIKE), Taste.Vote(heat, Taste.SUPER)))
        assertTrue(w.getValue("d:michael mann") > w.getValue("d:nicolas winding refn"))
        val crime = film("Crime", listOf("Misdaad"), year = 2018)
        assertEquals("on a tie the superleuk film is the reason", "Heat",
            Taste.suggest(listOf(crime), listOf(Taste.Vote(drive, LIKE), Taste.Vote(heat, Taste.SUPER)), emptySet()).single().because)
    }
}
