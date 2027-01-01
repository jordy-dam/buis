package nl.jordy.iptv.ui.dream

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import nl.jordy.iptv.data.auth.CredentialStore
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.CategoryEntity
import nl.jordy.iptv.data.db.EpisodeEntity
import nl.jordy.iptv.data.db.FavoriteEntity
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.PlaybackPositionEntity
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.repo.ContinueWatchingRepository
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.repo.Taste
import nl.jordy.iptv.data.repo.TasteRepository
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
    private lateinit var watching: ContinueWatchingRepository
    private val asked = mutableListOf<Int>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        profiles = ProfileRepository(db, SettingsStore(context))
        val library = LibraryRepository(XtreamClient(OkHttpClient()), CredentialStore(context), db, profiles)
        watching = ContinueWatchingRepository(db, library, profiles, context)
        dream = DreamStills(context, db, profiles, library, watching, TasteRepository(db, profiles))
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
    fun `a series has its dot from when episodes arrive until it is watched again`() = runTest {
        profiles.ensureOne()
        val profile = profiles.currentId()
        db.catalog().upsertSeries(listOf(701, 702).map { SeriesEntity("2", it, "Serie $it", null, "http://host/$it.jpg", null, null, null, null, 0, 1) })
        // 702 is a favourite nobody watched: everything of it is unseen, nothing is news.
        listOf(701, 702).forEach { db.favorites().upsert(FavoriteEntity(profile, ContentType.SERIES, it, "Serie $it", null, 0)) }
        db.episodes().upsert((1..2).map { EpisodeEntity(7010 + it, 701, 1, it, "Aflevering $it", "mkv", null, null, null) })
        suspend fun dotted() = load { "" }.last().filter { it.fresh }.map { it.title }
        fun seen(episode: Int, at: Long) = PlaybackPositionEntity(profile, ContentType.SERIES, episode, 600_000, 6_000_000, at)

        db.playback().upsert(seen(7011, at = 1_000))
        assertEquals(emptyList<String>(), dotted())
        listOf(701, 702).forEach { watching.episodesArrived(it, at = 2_000) }
        assertEquals(listOf("Serie 701"), dotted())
        db.playback().upsert(seen(7012, at = 3_000))
        assertEquals(emptyList<String>(), dotted())
    }

    @Test
    fun `unseen titles to the profile's taste come in between, never adult ones`() = runTest {
        profiles.ensureOne()
        val profile = profiles.currentId()
        // Real names: numbered ones would count as parts of one series, which are suggested whatever their genre.
        val names = mapOf(1 to "Deadwood", 2 to "Godless", 3 to "Hatfields", 11 to "Yellowstone", 12 to "Big Brother", 13 to "Saloon Girls")
        fun series(id: Int, genre: String, category: String = "nl") =
            SeriesEntity(category, id, names.getValue(id), null, "http://host/$id.jpg", null, genre, null, 2020, 0, 1)
        db.catalog().upsertCategories(listOf(
            CategoryEntity(ContentType.SERIES, "nl", "Series", 0, 1, country = "NL"),
            CategoryEntity(ContentType.SERIES, "xxx", "XXX", 1, 1, country = "NL", adult = true),
        ))
        db.catalog().upsertSeries((1..3).map { series(it, "Western") } + series(11, "Western") + series(12, "Reality") + series(13, "Western", "xxx"))
        (1..3).forEach { db.favorites().upsert(FavoriteEntity(profile, ContentType.SERIES, it, names.getValue(it), null, 0)) }
        suspend fun titles() = load { "" }.last().map { it.title }

        assertEquals("nothing is known of the taste yet", setOf("Deadwood", "Godless", "Hatfields"), titles().toSet())
        val taste = TasteRepository(db, profiles)
        (1..3).forEach { taste.vote(it, names.getValue(it), Taste.LIKE, type = ContentType.SERIES) }
        val shown = titles()
        assertEquals("the third picture is the surprise", "Yellowstone", shown[2])
        assertEquals(setOf("Deadwood", "Godless", "Hatfields", "Yellowstone"), shown.toSet())
    }

    @Test
    fun `a surprise comes after every two of your own`() {
        assertEquals(listOf("a", "b", "1", "c", "2", "3"), DreamStills.mix(listOf("a", "b", "c"), listOf("1", "2", "3")))
        assertEquals(listOf("a", "b", "1", "c", "d", "e"), DreamStills.mix(listOf("a", "b", "c", "d", "e"), listOf("1")))
    }

    @Test
    fun `only a separate part of a title goes on the small line`() {
        assertEquals("Drive" to "The Pretenders", titleLines("Drive - The Pretenders"))
        assertEquals("Mission: Impossible" to "Fallout", titleLines("Mission: Impossible - Fallout"))
        assertEquals("Star Wars" to "Andor", titleLines("Star Wars: Andor"))
        assertEquals("Bloodhounds (사냥개들)" to null, titleLines("Bloodhounds [사냥개들]"))
        assertEquals("Spider-Man" to null, titleLines("Spider-Man"))
        assertEquals("12:29" to null, titleLines("12:29"))
    }
}
