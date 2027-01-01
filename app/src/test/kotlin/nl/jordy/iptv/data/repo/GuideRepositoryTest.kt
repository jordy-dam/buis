package nl.jordy.iptv.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.settings.SettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Own guides: a channel from any category goes in with one long-press, stays where it's put, and per profile. */
@RunWith(RobolectricTestRunner::class)
class GuideRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var profiles: ProfileRepository
    private lateinit var guides: GuideRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        profiles = ProfileRepository(db, SettingsStore(context))
        guides = GuideRepository(db, profiles)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `the first long-press creates Mijn gids, the second takes the channel out again`() = runTest {
        profiles.ensureOne()
        assertTrue(guides.toggleInOnlyGuide(101, "NPO 1", null))
        val g = guides.guides.first().single()
        assertEquals("Mijn gids", g.name)
        assertEquals(listOf(101), g.channels.map { it.streamId })

        assertFalse(guides.toggleInOnlyGuide(101, "NPO 1", null))
        assertEquals("no second guide made", 1, guides.guides.first().size)
        assertTrue(guides.guides.first().single().channels.isEmpty())
    }

    @Test
    fun `channels keep the order they were added in, and move one place at a time`() = runTest {
        profiles.ensureOne()
        val id = guides.create("Sport")
        listOf(1 to "Ziggo Sport", 2 to "ESPN", 3 to "Viaplay").forEach { (s, n) -> guides.toggle(id, s, n, null) }
        assertEquals(listOf(1, 2, 3), guides.channels(id).map { it.streamId })

        guides.move(id, 3, -1)
        assertEquals(listOf(1, 3, 2), guides.channels(id).map { it.streamId })
        guides.move(id, 1, -1)
        assertEquals("the top one can't go higher", listOf(1, 3, 2), guides.channels(id).map { it.streamId })
        guides.move(id, 2, 1)
        assertEquals("nor the last one lower", listOf(1, 3, 2), guides.channels(id).map { it.streamId })

        // A channel added after moving goes to the end, not between moved ones.
        guides.toggle(id, 4, "Eurosport", null)
        assertEquals(listOf(1, 3, 2, 4), guides.channels(id).map { it.streamId })
    }

    @Test
    fun `a blank name becomes Mijn gids, and a channel can sit in two guides`() = runTest {
        profiles.ensureOne()
        val mine = guides.create("   ")
        val sport = guides.create("Sport")
        guides.toggle(mine, 7, "Ziggo Sport", null)
        guides.toggle(sport, 7, "Ziggo Sport", null)
        val all = guides.guides.first()
        assertEquals(listOf("Mijn gids", "Sport"), all.map { it.name })
        assertTrue(all.all { g -> g.channels.any { it.streamId == 7 } })
        assertEquals(setOf(7), guides.channelIds.first())

        guides.delete(sport)
        assertEquals("deleting a guide leaves the other alone", listOf(7), guides.guides.first().single().channels.map { it.streamId })
    }

    @Test
    fun `each profile sees only its own guides`() = runTest {
        profiles.ensureOne()
        guides.toggleInOnlyGuide(101, "NPO 1", null)
        val bas = profiles.create("Bas", 1, kids = false, pinHash = null)
        profiles.select(bas)
        assertTrue(guides.guides.first().isEmpty())
        assertTrue(guides.channelIds.first().isEmpty())
        assertEquals("the guide still covers it for the household", listOf(101), db.guides().allChannelIds())
    }

    private fun picked(id: Int) = PickedChannel(id, "Zender $id", null)

    @Test
    fun `a guide with channels can be made before the profile has loaded`() = runTest {
        profiles.ensureOne()
        // A repository made this moment is still reading who is watching. Waiting for that inside the
        // transaction hung for good: the transaction held the connection the reading needed.
        repeat(50) { i ->
            GuideRepository(db, ProfileRepository(db, SettingsStore(ApplicationProvider.getApplicationContext()))).create("Gids $i", listOf(picked(i)))
        }
        assertEquals(50, guides.guides.first().size)
    }

    @Test
    fun `a guide made from ticks keeps the order they were ticked in`() = runTest {
        profiles.ensureOne()
        val id = guides.create("Sport", listOf(picked(30), picked(10), picked(20)))
        val g = guides.guides.first().single()
        assertEquals(id, g.id)
        assertEquals("Sport", g.name)
        assertEquals(listOf(30, 10, 20), g.channels.map { it.streamId })
    }

    @Test
    fun `changing the ticks of a guide drops what was unticked and leaves other guides alone`() = runTest {
        profiles.ensureOne()
        val sport = guides.create("Sport", listOf(picked(1), picked(2), picked(3)))
        guides.create("Kids", listOf(picked(1), picked(9)))
        val draft = GuideDraft.of(guides.guides.first().first { it.id == sport })
            .toggle(picked(2), emptyList()).toggle(picked(4), emptyList())
        guides.setChannels(sport, draft.channels)
        assertEquals(listOf(listOf(1, 3, 4), listOf(1, 9)), guides.guides.first().map { g -> g.channels.map { it.streamId } })
    }

    @Test
    fun `another version of a ticked channel counts as the same one`() {
        val draft = GuideDraft.of(null).toggle(picked(101), listOf(101, 102))
        // "Alle zenders" can show 102 for a channel whose 101 is in the guide.
        assertTrue(draft.has(102, listOf(101, 102)))
        assertTrue("out, not in twice", draft.toggle(picked(102), listOf(101, 102)).channels.isEmpty())
        assertFalse(draft.has(102, emptyList()))
    }

    @Test
    fun `ticking and unticking again leaves nothing to lose`() {
        val draft = GuideDraft.of(null)
        assertFalse(draft.changed)
        assertTrue(draft.toggle(picked(1), emptyList()).changed)
        assertFalse(draft.toggle(picked(1), emptyList()).toggle(picked(1), emptyList()).changed)
    }

    @Test
    fun `a second guide without a name can be told from the first`() = runTest {
        profiles.ensureOne()
        repeat(3) { guides.create(" ", listOf(picked(1))) }
        assertEquals(listOf("Mijn gids", "Mijn gids 2", "Mijn gids 3"), guides.guides.first().map { it.name })
    }
}
