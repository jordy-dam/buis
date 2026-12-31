package nl.jordy.iptv.ui.dream

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import nl.jordy.iptv.data.auth.CredentialStore
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.FavoriteEntity
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.MovieInfoEntity
import nl.jordy.iptv.data.db.PlaybackPositionEntity
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.settings.SettingsStore
import nl.jordy.iptv.data.xtream.ContentType
import nl.jordy.iptv.data.xtream.XtreamClient
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The screensaver runs every evening, so it must not ask the provider the same thing every evening. */
@RunWith(RobolectricTestRunner::class)
class DreamStillsTest {
    private lateinit var db: AppDatabase
    private lateinit var profiles: ProfileRepository
    private lateinit var dream: DreamStills
    private val asked = mutableListOf<Int>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        profiles = ProfileRepository(db, SettingsStore(context))
        dream = DreamStills(context, db, profiles, LibraryRepository(XtreamClient(OkHttpClient()), CredentialStore(context), db, profiles))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun favouriteFilms(ids: IntRange) {
        profiles.ensureOne()
        db.catalog().upsertMovies(ids.map { MovieEntity("1", it, "Film $it", null, null, null, "mkv", null, it, 1) })
        ids.forEach { db.favorites().upsert(FavoriteEntity(profiles.currentId(), ContentType.MOVIE, it, "Film $it", null, 0)) }
    }

    private suspend fun load(answer: suspend (Int) -> String?) = dream.load { asked += it; answer(it) }

    @Test
    fun `a film is asked once, also when it has no picture`() = runTest {
        favouriteFilms(101..102)
        val answer = { id: Int -> if (id == 101) "http://host/101.jpg" else "" }
        assertEquals(listOf("http://host/101.jpg"), load(answer).last().map { it.url })
        assertEquals(setOf(101, 102), asked.toSet())
        asked.clear()
        assertEquals(listOf("http://host/101.jpg"), load(answer).last().map { it.url })
        assertTrue("asked again: $asked", asked.isEmpty())
    }

    @Test
    fun `a long list of films is spread over several evenings`() = runTest {
        favouriteFilms(201..230)
        assertEquals(DreamStills.MAX_LOOKUPS, load { "http://host/$it.jpg" }.last().size)
        assertEquals(2 * DreamStills.MAX_LOOKUPS, load { "http://host/$it.jpg" }.last().size)
    }

    @Test
    fun `a provider that doesn't answer is left alone, and asked again next time`() = runTest {
        favouriteFilms(301..305)
        load { null }.toList()
        assertEquals(1, asked.size)
        assertEquals(5, load { "http://host/$it.jpg" }.last().size)
    }

    @Test
    fun `what you are watching comes before favourites, and a title shows once`() = runTest {
        favouriteFilms(401..402)
        val profile = profiles.currentId()
        db.catalog().upsertSeries(listOf(SeriesEntity("2", 9, "Serie", null, "http://host/serie.jpg", null, null, null, null, 0, 1)))
        db.favorites().upsert(FavoriteEntity(profile, ContentType.SERIES, 9, "Serie", null, 0))
        db.playback().upsert(PlaybackPositionEntity(profile, ContentType.MOVIE, 402, 600_000, 6_000_000, 1))
        val stills = load { "http://host/$it.jpg" }.last()
        assertEquals("Film 402", stills.first().title)
        assertEquals(setOf("Film 401", "Film 402", "Serie"), stills.map { it.title }.toSet())
        assertEquals(3, stills.size)
    }

    @Test
    fun `the words under a film come from what its lookup brought`() = runTest {
        favouriteFilms(501..501)
        val still = load { id ->
            db.movieInfo().upsert(MovieInfoEntity(id, "Actie, Drama", "Een, Twee, Drie, Vier", "Regisseur, Ander", null, 8.4, 0, durationSecs = 8_880))
            "http://host/$id.jpg"
        }.last().single()
        assertTrue(still.facts, still.facts.contains("8,4") && still.facts.contains("2 u 28 min"))
        assertEquals("Regie Regisseur · Met Een, Twee, Drie", still.people)
    }
}
