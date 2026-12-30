package nl.jordy.iptv.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNull
import nl.jordy.iptv.data.db.ProfileEntity
import nl.jordy.iptv.data.db.PlaybackPositionEntity
import nl.jordy.iptv.data.db.EpisodeEntity
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.CategoryEntity
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.MovieInfoEntity
import nl.jordy.iptv.data.db.MovieVersionRow
import nl.jordy.iptv.data.xtream.ContentType
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Providers list "Film", "┃NL-SUB┃ Film" and "┃MULTI┃ Film" separately; the household sees one film. */
@RunWith(RobolectricTestRunner::class)
class MovieVersionsTest {

    private fun movie(cat: String, id: Int, name: String, year: Int?, badges: String = "", sort: Int = id, tmdb: Int? = null) =
        MovieEntity(cat, id, name, null, null, year, "mp4", null, sort, 1, badges, tmdb)

    @Test
    fun `each version gets a distinct, readable name`() {
        val rows = listOf(
            MovieVersionRow(movie("a", 1, "Film", 2020), "NL"),
            MovieVersionRow(movie("a", 2, "Film", 2020, "NL sub"), "NL"),
            MovieVersionRow(movie("b", 3, "Film", 2020, "Multi,4K"), null),
            MovieVersionRow(movie("c", 4, "Film", 2020), null),
            MovieVersionRow(movie("d", 5, "Film", 2020), null),
        )
        val labels = MovieVersions.labels(rows)
        assertEquals(listOf("Origineel 1", "Nederlands ondertiteld", "Meerdere talen", "Origineel 2", "Origineel 3"), labels.map { it.language })
        assertEquals("quality goes on the second line", listOf("", "", "4K", "", ""), labels.map { it.detail })
    }

    @Test
    fun `versions with different titles say which title they are`() {
        val rows = listOf(
            MovieVersionRow(movie("a", 1, "The Croods 2: Een Nieuw Begin", 2020, "NL gesproken"), "NL"),
            MovieVersionRow(movie("a", 2, "The Croods: A New Age", 2020), "NL"),
        )
        assertEquals(
            listOf(
                MovieVersions.Label("Nederlands gesproken", "The Croods 2: Een Nieuw Begin"),
                MovieVersions.Label("Origineel", "The Croods: A New Age"),
            ),
            MovieVersions.labels(rows),
        )
    }

    @Test
    fun `provider tags read as plain Dutch, UK audio is English`() {
        val rows = listOf(
            MovieVersionRow(movie("a", 1, "Film", 2020, "UK audio,HDR"), null),
            MovieVersionRow(movie("a", 2, "Film", 2020, "NL audio"), "NL"),
        )
        assertEquals(
            listOf(MovieVersions.Label("Engels gesproken", "HDR"), MovieVersions.Label("Nederlands gesproken", "")),
            MovieVersions.labels(rows),
        )
    }

    @Test
    fun `Play starts the version watched last, else the one opened`() {
        assertEquals(3, MovieVersions.pickDefault(listOf(1, 2, 3), mapOf(1 to 100L, 3 to 200L), opened = 2))
        assertEquals(2, MovieVersions.pickDefault(listOf(1, 2, 3), emptyMap(), opened = 2))
        assertEquals("opened from elsewhere", 1, MovieVersions.pickDefault(listOf(1, 2), emptyMap(), opened = 9))
    }

    @Test
    fun `the grid shows one tile per title and year, remakes stay apart`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        val dao = db.catalog()
        dao.upsertCategories(listOf(CategoryEntity(ContentType.MOVIE, "c", "Netflix", 0, 1, "NL")))
        dao.upsertMovies(
            listOf(
                movie("c", 10, "Dune", 2021, sort = 0),
                movie("c", 11, "Dune", 2021, "NL sub", sort = 1),
                movie("c", 12, "dune", 2021, "Multi", sort = 2),
                movie("c", 13, "Dune", 1984, sort = 3),
                movie("c", 14, "Arrival", 2016, sort = 4),
            ),
        )
        fun tiles(category: String) = runBlocking { VodCatalog.titles(dao.movieRows(listOf(category)), mapOf(category to category)) }.map { it.versions.first().id to it.versions.size }
        assertEquals(listOf(10 to 3, 13 to 1, 14 to 1), tiles("c"))
        assertEquals("all versions across the catalog", listOf(10, 11, 12), dao.movieVersions("Dune", 2021, null).map { it.movie.streamId })
        db.close()
    }

    @Test
    fun `a Dutch and an English title of the same film are one tile through the TMDB id`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        val dao = db.catalog()
        dao.upsertCategories(listOf(CategoryEntity(ContentType.MOVIE, "d", "Disney+", 0, 1, "NL")))
        dao.upsertMovies(
            listOf(
                // As measured on the tv: the NL-dubbed and the original version under different titles.
                movie("d", 1, "The Croods 2: Een Nieuw Begin", 2020, "NL gesproken", sort = 0, tmdb = 529203),
                movie("d", 2, "The Croods: A New Age", 2020, sort = 1),
                movie("d", 3, "Garfield 2", 2006, sort = 2),
            ),
        )
        // The second version's id only comes with its details (get_vod_info).
        db.movieInfo().upsert(MovieInfoEntity(2, "Familie", null, null, null, null, 1, tmdbId = 529203))
        val tiles = VodCatalog.titles(dao.movieRows(listOf("d")), mapOf("d" to "Disney+"))
        assertEquals(listOf(1 to 2, 3 to 1), tiles.map { it.versions.first().id to it.versions.size })
        assertEquals(listOf(1, 2), dao.movieVersions("The Croods 2: Een Nieuw Begin", 2020, 529203).map { it.movie.streamId })
        db.close()
    }

    @Test
    fun `a series version says which service it is at, and equal ones can be told apart`() {
        fun series(id: Int, category: String, badges: String = "") = SeriesEntity(category, id, "The Head", null, null, null, null, null, 2020, 0, 1, badges)
        fun category(name: String, country: String) = CategoryEntity(ContentType.SERIES, name, name, 0, 1, country)
        val categories = listOf(category("AMAZON PRIME VIDEO", "NL"), category("HEVC", "NL"), category("NETFLIX", "DE")).associateBy { it.id }
        assertEquals(
            listOf(MovieVersions.Label("Prime Video", ""), MovieVersions.Label("HEVC", "")),
            MovieVersions.seriesLabels(listOf(series(1, "AMAZON PRIME VIDEO"), series(2, "HEVC")), categories),
        )
        assertEquals("Netflix 2", MovieVersions.seriesLabels(listOf(series(1, "NETFLIX"), series(2, "NETFLIX")), categories)[1].language)
        assertEquals("the country, once they differ", listOf("Nederland", "Duitsland"), MovieVersions.seriesLabels(listOf(series(1, "HEVC"), series(2, "NETFLIX")), categories).map { it.detail })
    }

    @Test
    fun `a series opens on the version watched last, finished episodes included`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        db.profiles().insert(ProfileEntity(1, "A", avatar = 0))
        db.episodes().upsert(listOf(EpisodeEntity(100, 1, 1, 1, "a", "mp4", null, null, null), EpisodeEntity(200, 2, 1, 1, "a", "mp4", null, null, null)))
        assertNull(db.catalog().lastWatchedSeries(1, listOf(1, 2)))
        db.playback().upsert(PlaybackPositionEntity(1, ContentType.SERIES, 100, 10, 100, updatedAt = 5))
        assertEquals(1, db.catalog().lastWatchedSeries(1, listOf(1, 2)))
        // Finished: its position is gone, the check remains.
        db.playback().markEpisodeWatched(1, 200, at = 9)
        assertEquals(2, db.catalog().lastWatchedSeries(1, listOf(1, 2)))
        assertNull("another profile", db.catalog().lastWatchedSeries(2, listOf(1, 2)))
        db.close()
    }
}
