package nl.jordy.iptv.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import nl.jordy.iptv.data.auth.CredentialStore
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.EpisodeEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.settings.SettingsStore
import nl.jordy.iptv.data.xtream.XtreamClient
import nl.jordy.iptv.data.xtream.XtreamParser
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Person of Interest: the Dutch version has no pictures of the episodes, the MULTI one has. */
@RunWith(RobolectricTestRunner::class)
class BorrowStillsTest {
    private lateinit var db: AppDatabase
    private lateinit var library: LibraryRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        library = LibraryRepository(XtreamClient(OkHttpClient()), CredentialStore(context), db, ProfileRepository(db, SettingsStore(context)))
    }

    @After
    fun tearDown() = db.close()

    private fun ep(id: Int, series: Int, season: Int, number: Int, image: String?) = EpisodeEntity(id, series, season, number, "A$id", "mkv", null, image, null)

    @Test
    fun `a missing picture comes from the same season and number, an own picture stays`() = runTest {
        db.episodes().upsert(listOf(ep(11, 1, 1, 1, null), ep(12, 1, 1, 2, "own"), ep(13, 1, 2, 1, null), ep(14, 1, 3, 1, null)))
        db.episodes().upsert(listOf(ep(21, 2, 1, 1, "s1e1"), ep(22, 2, 1, 2, "s1e2"), ep(23, 2, 2, 1, "s2e1")))
        library.borrowStills(1, listOf(2))
        assertEquals(mapOf(11 to "s1e1", 12 to "own", 13 to "s2e1", 14 to null), db.episodes().ofSeries(1).associate { it.episodeId to it.imageUrl })
        assertEquals("A11", db.episodes().episode(11)?.title)
    }

    @Test
    fun `an episode title loses the series name and code in front, and only those`() {
        assertEquals("Pilot", XtreamParser.episodeTitle("MULTI | Person of Interest - S01E01 - Pilot"))
        assertEquals("Cura Te Ipsum", XtreamParser.episodeTitle("MULTI┃ Person of Interest - S01E04 - Cura Te Ipsum"))
        assertEquals(null, XtreamParser.episodeTitle("Person of Interest S01E01"))
        assertEquals("Mission Creep", XtreamParser.episodeTitle("Mission Creep"))
    }
}
