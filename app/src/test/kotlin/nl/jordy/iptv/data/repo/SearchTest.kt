package nl.jordy.iptv.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.MovieInfoEntity
import nl.jordy.iptv.data.db.SearchEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
class SearchTest {

    @Test
    fun `typed text becomes a safe prefix query`() {
        assertEquals("npo* 1*", SearchRanking.matchExpression("NPO 1"))
        assertEquals("amelie*", SearchRanking.matchExpression("Amélie"))
        // Lower-cased, "OR" is just a word, so typed operators can't change the query.
        assertEquals("kill* or* bill*", SearchRanking.matchExpression("\"kill\" OR -bill"))
        assertNull(SearchRanking.matchExpression("  ¡! "))
    }

    @Test
    fun `dutch first, then titles starting with the query, each item once`() {
        val hits = listOf(
            SearchEntity("The Batman", "MOVIE", 1, "c", "US"),
            SearchEntity("Batman Begins", "MOVIE", 2, "c", "US"),
            SearchEntity("Batman Begins", "MOVIE", 2, "d", "US"), // same film in a second category
            SearchEntity("Batman", "MOVIE", 3, "c", "NL"),
        )
        val ranked = SearchRanking.rank(hits, "batman", setOf("NL"), perType = 10).getValue("MOVIE")
        assertEquals(listOf(3, 2, 1), ranked.map { it.itemId })
    }

    @Test
    fun `search over a 100k-item catalog answers well within half a second`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        val words = listOf("Journaal", "Sport", "Film", "Nieuws", "Kids", "Docu", "Muziek", "Live", "Event", "Show")
        (0 until 100_000).chunked(5_000).forEach { chunk ->
            db.search().insert(chunk.map { i -> SearchEntity("${words[i % 10]} ${words[(i / 10) % 10]} $i", if (i % 3 == 0) "LIVE" else "MOVIE", i, "c", if (i % 7 == 0) "NL" else "US") })
        }
        val repo = SearchRepository(db)

        repo.search("journ", setOf("NL")) // warm-up
        val start = System.nanoTime()
        val results = repo.search("journaal sport", setOf("NL"))
        val ms = (System.nanoTime() - start) / 1_000_000

        assertTrue("took $ms ms", ms < 500)
        assertTrue("index finds matches", db.search().match("journaal* sport*", listOf("NL"), 10).isNotEmpty())
        // Catalog tables are empty in this test, so the hydrated results are too; timing covers the full path.
        assertTrue(results.isEmpty)
        db.close()
    }

    /** On the tv this froze Zoeken for over ten seconds, after which Android closed BUIS (2026-12-31). */
    @Test
    fun `a common name in many films never keeps the thread that asked busy`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        db.catalog().upsertMovies((1..2000).map { MovieEntity("1", it, "Film $it", null, null, 2000, "mkv", null, it, 1) })
        db.movieInfo().upsertAll((1..2000).map { i -> MovieInfoEntity(i, null, (1..15).joinToString(", ") { "John Acteur${i * it % 900}" }, "Regisseur $i", null, null, 0) })
        lateinit var ui: Thread
        val busy = mutableSetOf<String>()
        Executors.newSingleThreadExecutor { r -> Thread(r).also { ui = it } }.asCoroutineDispatcher().use { main ->
            val search = async(main) { SearchRepository(db).search("john", setOf("NL")) }
            val watch = async(Dispatchers.Default) {
                while (search.isActive) { ui.stackTrace.filter { it.className.contains("PeopleSearch") || it.className.contains("SearchRepository") }.forEach { busy += it.methodName }; Thread.sleep(1) }
            }
            assertEquals("the search itself works", 3, search.await().people.size)
            watch.await()
        }
        db.close()
        assertEquals("work seen on the asking thread", emptySet<String>(), busy - setOf("search", "invokeSuspend"))
    }

    @Test
    fun `typing on gives the same people as asking afresh`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        val casts = listOf("Tom Hanks, Meg Ryan", "Tom Hanks", "Colin Hanks", "Hank Azaria", "Hank Azaria, Tom Hanks", "Penélope Cruz")
        db.catalog().upsertMovies(casts.indices.map { MovieEntity("1", it, "Film $it", null, null, 2000 + it, "mkv", null, it, 1) })
        db.movieInfo().upsertAll(casts.mapIndexed { i, c -> MovieInfoEntity(i, null, c, null, null, null, 0) })
        val typing = SearchRepository(db)
        // Both "Hank" and "Hanks" fit the first; the second must lose the Hanks again.
        for (q in listOf("hank", "hanks", "tom hanks", "hank az", "meg ryan")) {
            assertEquals(q, SearchRepository(db).people(q, setOf("NL")), typing.people(q, setOf("NL")))
        }
        assertEquals(listOf("Tom Hanks" to 3, "Colin Hanks" to 1), typing.people("hanks", setOf("NL")).map { it.name to it.movies.size })
        db.close()
    }
}
