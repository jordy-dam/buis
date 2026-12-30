package nl.jordy.iptv.data.repo

import nl.jordy.iptv.data.db.CategoryEntity
import nl.jordy.iptv.data.repo.VodGroup.Kind
import nl.jordy.iptv.data.xtream.ContentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** One list of films, the service as label and filter. Category names are the real provider's. */
class VodCatalogTest {
    private fun cat(name: String, country: String? = "NL", badges: String = "") = CategoryEntity(ContentType.MOVIE, "$name$badges", name, 0, 1, country, badges = badges)
    private var sort = 0
    private fun row(key: String, category: String, added: Long = 0, genre: String? = null, secs: Int? = null) = VodRow(key, ++sort, category, sort, added, genre, secs)
    private fun titles(vararg rows: VodRow) = VodCatalog.titles(rows.toList(), rows.associate { it.categoryId to it.categoryId })
    private fun groups(vararg names: String) = names.map { cat(it) }.let { c -> VodCatalog.groups(c, c.map { it.id }.toSet(), series = false) }

    @Test
    fun `one service per name, however the provider splits it`() {
        val g = groups("NETFLIX", "NETFLIX KIDS", "NETFLIX DOCUMENTAIRES", "HBOMAX", "DISNEY COLLECTIONS KIDS", "PATHÉ THUIS").filter { it.kind == Kind.SERVICE }
        assertEquals(listOf("Disney+", "HBO Max", "Netflix", "Pathé Thuis"), g.map { it.name })
        assertEquals(setOf("NETFLIX", "NETFLIX KIDS", "NETFLIX DOCUMENTAIRES"), g[2].categoryIds)
        assertNull("part of a word is no service", VodCatalog.service("MAXIMAAL"))
        assertNull(VodCatalog.service("NEWFAITHNETWORK"))
    }

    @Test
    fun `sport and shows are not films, also when a service brings them`() {
        val g = groups("VIAPLAY", "VIAPLAY DARTS", "UFC ┃ WWE", "BOKS FILMS")
        assertEquals(listOf("VIAPLAY DARTS", "UFC ┃ WWE"), g.filter { it.kind == Kind.SPORT }.map { it.name })
        val t = titles(row("creed", "BOKS FILMS"), row("darts", "VIAPLAY DARTS"), row("ufc 1", "UFC ┃ WWE"))
        assertEquals(1, VodCatalog.filter(t, null, g).size)
        assertEquals("still there when asked for", 1, VodCatalog.filter(t, g.first { it.name == "UFC ┃ WWE" }, g).size)
    }

    @Test
    fun `a film in several lists is one tile with its service, newest first`() {
        val t = titles(
            row("dune", "4K HDR | SDR", added = 1), row("old", "ACTIE", added = 2), row("dune", "TOP 100", added = 1), row("dune", "NETFLIX", added = 9),
        )
        val refs = VodCatalog.filter(t, null, emptyList())
        assertEquals(listOf("Netflix", null), refs.map { it.service })
        assertEquals("opens the service's version, not the 4K one", 4, refs[0].id)
        assertEquals(setOf(1, 3, 4), refs[0].versionIds.toSet())
    }

    @Test
    fun `Top 100 keeps the provider's order and opens its own version`() {
        val g = groups("TOP 100", "NETFLIX")
        val t = titles(row("b", "TOP 100", added = 1), row("a", "TOP 100", added = 5), row("b", "NETFLIX", added = 9))
        assertEquals(listOf(1, 2), VodCatalog.filter(t, g.first { it.name == "Top 100" }, g).map { it.id })
    }

    @Test
    fun `genre and length narrow a service`() {
        val g = groups("NETFLIX", "HORROR")
        val t = titles(
            row("a", "NETFLIX", genre = "Comedy, Romance", secs = 85 * 60), row("b", "NETFLIX", genre = "Komedie", secs = 140 * 60),
            row("c", "NETFLIX"), row("d", "HORROR"),
        )
        val netflix = g.first { it.name == "Netflix" }
        fun ids(genre: String?, max: Int = 0, group: VodGroup? = netflix) = VodCatalog.filter(t, group, g, genre, max).map { it.id }.sorted()
        assertEquals("both spellings", listOf(1, 2), ids("Komedie"))
        assertEquals("a mood is several genres", listOf(1, 2), ids("Licht"))
        assertEquals("without a known length it doesn't pass", listOf(1), ids(null, 100 * 60))
        assertEquals("the provider's own genre list counts before details arrive", listOf(4), ids("Horror", group = null))
    }

    @Test
    fun `genre lists are chips, lists from elsewhere say where they're from`() {
        val c = listOf(cat("NETFLIX"), cat("DRAMA ┃ ROMANTIEK"), cat("TRUE CRIME"), cat("NETFLIX", null, "Multi"), cat("NEW RELEASES", null, "Multi"))
        val g = VodCatalog.groups(c, home = c.filter { it.country == "NL" }.map { it.id }.toSet(), series = false)
        assertEquals(
            listOf("Nieuwe films" to Kind.PICK, "Netflix" to Kind.SERVICE, "TRUE CRIME" to Kind.COLLECTION, "DRAMA ┃ ROMANTIEK" to Kind.GENRE, "Netflix (Multi)" to Kind.ELSEWHERE),
            g.map { it.name to it.kind },
        )
        assertEquals(listOf("Drama", "Romantiek"), titles(row("x", "DRAMA ┃ ROMANTIEK")).single().genres)
    }

    @Test
    fun `series versions match on title and year, remakes don't`() {
        val key = VodCatalog.seriesKey("The Killing [Forbrydelsen] (2007)", 2007)
        assertEquals(key, VodCatalog.seriesKey("The Killing [Forbrydelsen] [HEVC] (2007)", 2007))
        assertNotEquals(VodCatalog.seriesKey("Charmed", 1998), VodCatalog.seriesKey("Charmed", 2018))
        assertNotEquals("a title that is only brackets keeps itself", VodCatalog.seriesKey("[REC]", 2007), VodCatalog.seriesKey("[Rec 2]", 2007))
    }

    @Test
    fun `the detail screen names the services here, not the ones abroad`() {
        val versions = listOf(cat("BIOSCOOP"), cat("NETFLIX"), cat("NETFLIX KIDS"), cat("VIDEOLAND NL GESPROKEN"), cat("AMAZON PRIME", "DE"))
        assertEquals(listOf("Netflix", "Videoland"), VodCatalog.servicesOf(versions, setOf("NL")))
        assertEquals("a multi-language list is not abroad", listOf("Netflix"), VodCatalog.servicesOf(listOf(cat("ASIA / KOREA"), cat("NETFLIX", null, "Multi")), setOf("NL")))
        assertEquals("opened from abroad: then that's where it is", listOf("Prime Video"), VodCatalog.servicesOf(listOf(cat("AMAZON PRIME", "DE")), setOf("NL")))
        assertEquals(emptyList<String>(), VodCatalog.servicesOf(listOf(cat("ACTIE")), setOf("NL")))
    }

    @Test
    fun `a multi-language list lends its service to the poster, without adding titles or versions`() {
        val g = groups("ASIA / KOREA", "NETFLIX", "VIDEOLAND")
        val rows = listOf(row("korea", "ASIA / KOREA", added = 2), row("vals", "VIDEOLAND", added = 1))
        val multi = listOf(row("korea", "m"), row("vals", "m"), row("only multi", "m"))
        val t = VodCatalog.titles(rows, rows.associate { it.categoryId to it.categoryId }, multi, mapOf("m" to "NETFLIX"))
        val refs = VodCatalog.filter(t, null, g)
        assertEquals("its own service goes first", listOf("Netflix", "Videoland"), refs.map { it.service })
        assertEquals(listOf(1, 1), refs.map { it.versionIds.size })
        assertEquals("what says Netflix is in Netflix", listOf(1), VodCatalog.filter(t, g.first { it.name == "Netflix" }, g).map { it.id })
    }
}
