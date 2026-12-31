package nl.jordy.iptv.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.EpgChannelEntity
import nl.jordy.iptv.data.db.EpgProgrammeEntity
import nl.jordy.iptv.data.db.FollowEntity
import nl.jordy.iptv.data.db.LiveChannelEntity
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.settings.SettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Favorieten › Programma's: yesterday's episode has to be there after the guide has forgotten it, but only while it plays. */
@RunWith(RobolectricTestRunner::class)
class ShowRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var profiles: ProfileRepository
    private lateinit var shows: ShowRepository
    private val now = System.currentTimeMillis() / 1000
    private val hour = 3600L
    private val day = 24 * hour

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        profiles = ProfileRepository(db, SettingsStore(context))
        shows = ShowRepository(db, profiles)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun channels(archiveDays: Int = 3) {
        profiles.ensureOne()
        db.catalog().upsertLive(
            listOf(
                LiveChannelEntity("nl", 1, "RTL 4", null, "rtl4", 0, 1),
                LiveChannelEntity("nl", 2, "RTL 4 HD", null, "rtl4", 1, 1, archiveDays = archiveDays),
            ),
        )
    }

    /** As a refresh does: the old guide goes, the new one comes. */
    private suspend fun guide(vararg p: EpgProgrammeEntity, at: Long = now) {
        db.epg().clearProgrammes()
        db.epg().clearChannels()
        db.epg().insertChannels(listOf(EpgChannelEntity(1, "rtl4"), EpgChannelEntity(2, "rtl4")))
        db.epg().insertProgrammes(p.toList())
        shows.record(at)
    }

    private fun gtst(start: Long, episode: String? = null, title: String = "Goede Tijden, Slechte Tijden", subtitle: String? = null) =
        EpgProgrammeEntity("rtl4", start, start + 1800, title, "Soap.", subtitle, episode)

    private suspend fun card() = shows.shows.first().single()

    @Test
    fun `an episode stays to watch back after the next guide has dropped it`() = runTest {
        channels()
        guide(gtst(now - day))
        shows.toggle("Goede tijden slechte tijden")
        assertEquals(listOf(now - day), card().episodes.map { it.airing.start })

        guide(gtst(now + hour))
        assertEquals(listOf(now - day), card().episodes.map { it.airing.start })
        assertEquals(now + hour, card().next?.airing?.start)
        assertEquals("on the copy of the channel that has an archive", 2, card().episodes.single().airing.streamId)
    }

    @Test
    fun `nothing to watch back past the channel's days or without an archive`() = runTest {
        channels(archiveDays = 3)
        guide(gtst(now - 4 * day), gtst(now - 2 * day))
        shows.toggle("Goede Tijden, Slechte Tijden")
        assertEquals(listOf(now - 2 * day), card().episodes.map { it.airing.start })

        channels(archiveDays = 0)
        assertTrue(card().episodes.isEmpty())
    }

    @Test
    fun `a new guide moves a planned airing instead of adding one`() = runTest {
        channels()
        guide(gtst(now + hour))
        shows.toggle("Goede Tijden, Slechte Tijden")
        guide(gtst(now + 3 * hour))
        assertEquals(listOf(now + 3 * hour), db.shows().airings().map { it.start })
    }

    @Test
    fun `plans stay when the new guide lacks the channel`() = runTest {
        channels()
        guide(gtst(now + hour))
        shows.toggle("Goede Tijden, Slechte Tijden")
        db.epg().clearProgrammes()
        db.epg().clearChannels()
        shows.record(now)
        assertEquals(now + hour, card().next?.airing?.start)
    }

    @Test
    fun `a rerun is not a second episode, the next evening is`() = runTest {
        channels()
        guide(gtst(now - 2 * day, subtitle = "De bruiloft"), gtst(now - 2 * day + 5 * hour, subtitle = "De bruiloft"), gtst(now - day, subtitle = "De bruiloft"))
        shows.toggle("Goede Tijden, Slechte Tijden")
        assertEquals(listOf(now - day, now - 2 * day), card().episodes.map { it.airing.start })
    }

    @Test
    fun `the same episode number is a rerun, however much later`() = runTest {
        channels()
        shows.toggle("Goede Tijden, Slechte Tijden")
        guide(gtst(now - 2 * day, "S1 E1"), gtst(now - day, "S1 E1"), gtst(now - hour, "S1 E2"))
        assertEquals(listOf("S1 E2", "S1 E1"), card().episodes.map { it.airing.episode })
    }

    @Test
    fun `bulletins with one description stay apart`() = runTest {
        channels()
        guide(gtst(now - 8 * hour, title = "Journaal"), gtst(now - 4 * hour, title = "Journaal"), gtst(now + hour, title = "Journaal"))
        shows.toggle("Journaal")
        assertEquals(listOf(now - 4 * hour, now - 8 * hour), card().episodes.map { it.airing.start })
        assertEquals(now + hour, card().next?.airing?.start)
    }

    @Test
    fun `new until watched, and new again with the next episode`() = runTest {
        channels()
        guide(gtst(now - 2 * day))
        shows.toggle("Goede Tijden, Slechte Tijden")
        assertTrue(card().isNew)
        shows.seen(card().key, now - 2 * day)
        assertFalse(card().isNew)
        guide(gtst(now - day))
        assertTrue(card().isNew)
        shows.seen(card().key, now - day)
        shows.seen(card().key, now - 2 * day)
        assertFalse("an older one afterwards changes nothing", card().isNew)
    }

    @Test
    fun `next is the new episode, not a rerun of the last one`() = runTest {
        channels()
        guide(gtst(now - 600, "S37 E73"), gtst(now + 4 * hour, "S37 E73"), gtst(now + 8 * hour, "S37 E74"))
        shows.toggle("Goede Tijden, Slechte Tijden")
        assertEquals("S37 E74", card().next?.airing?.episode)
        guide(gtst(now - 600, "S37 E73"), gtst(now + 4 * hour, "S37 E73"))
        assertEquals("better a rerun than nothing", now + 4 * hour, card().next?.airing?.start)
    }

    @Test
    fun `a watched episode isn't new again through its rerun`() = runTest {
        channels(archiveDays = 1)
        guide(gtst(now - 25 * hour, "S1 E1"), gtst(now - 5 * hour, "S1 E1"))
        shows.toggle("Goede Tijden, Slechte Tijden")
        shows.seen(card().key, now - 25 * hour)
        assertEquals("only the rerun is still in the archive", now - 5 * hour, card().episodes.single().airing.start)
        assertFalse(card().isNew)
    }

    @Test
    fun `the whole title counts, not a part of it`() = runTest {
        channels()
        guide(gtst(now - day, title = "Bondgenoten: de reünie"), gtst(now - 2 * day, title = "De Bondgenoten"))
        shows.toggle("Bondgenoten")
        assertEquals(listOf("De Bondgenoten"), card().episodes.map { it.airing.title })
    }

    @Test
    fun `something new to watch comes first`() = runTest {
        channels()
        guide(gtst(now + hour, title = "Straks"), gtst(now - day, title = "Gemist"), gtst(now - 2 * day, title = "Eerder gemist"))
        listOf("Nergens", "Straks", "Eerder gemist", "Gemist").forEach { shows.toggle(it) }
        assertEquals(listOf("Gemist", "Eerder gemist", "Straks", "Nergens"), shows.shows.first().map { it.title })
    }

    @Test
    fun `following replaces the reminder on the same title, other terms stay`() = runTest {
        channels()
        val id = profiles.currentId()
        listOf("De Bondgenoten", "Formule 1").forEach { db.follows().upsert(FollowEntity(id, it, 1)) }
        shows.toggle("Bondgenoten")
        assertEquals(listOf("Formule 1"), db.follows().observe(id).first().map { it.term })
        shows.toggle("De Bondgenoten")
        assertTrue("the same button stops it", shows.shows.first().isEmpty())
    }

    @Test
    fun `Home gets what is on or soon, not tomorrow night`() = runTest {
        channels()
        guide(gtst(now - 600, "S1 E1"), gtst(now + 2 * hour, "S1 E2"), gtst(now + 30 * hour, "S1 E3"))
        shows.toggle("Goede Tijden, Slechte Tijden")
        assertEquals(listOf(now - 600, now + 2 * hour), shows.upcoming(now).map { it.start })
        guide(gtst(now + 30 * hour, "S1 E3"))
        assertTrue(shows.upcoming(now).isEmpty())
    }

    @Test
    fun `finds the same programme among the series`() = runTest {
        channels()
        fun series(id: Int, name: String) = SeriesEntity("s", id, name, null, null, null, null, null, null, id, 1)
        db.catalog().upsertSeries(listOf(series(1, "Goede Tijden: het begin"), series(2, "Goede Tijden Slechte Tijden")))
        shows.toggle("Goede Tijden, Slechte Tijden")
        assertEquals(2, shows.series(card()))
        db.catalog().upsertSeries(listOf(series(3, "Goede Tijden, Slechte Tijden (2026)"), series(4, "Goede Tijden, Slechte Tijden 2025"), series(5, "Goede Tijden, Slechte Tijden Classics")))
        assertEquals("the latest year", 3, shows.series(card()))
        shows.toggle("Wie is de Mol?")
        assertNull(shows.series(shows.shows.first().single { it.title == "Wie is de Mol?" }))
    }
}
