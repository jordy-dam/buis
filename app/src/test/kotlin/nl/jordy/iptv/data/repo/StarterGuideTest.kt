package nl.jordy.iptv.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.LiveChannelEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.settings.SettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Everyone starts with ten channels they know, but a guide someone deleted or made stays theirs. */
@RunWith(RobolectricTestRunner::class)
class StarterGuideTest {
    private lateinit var db: AppDatabase
    private lateinit var profiles: ProfileRepository
    private lateinit var guides: GuideRepository
    private lateinit var starter: StarterGuide

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        profiles = ProfileRepository(db, SettingsStore(context))
        guides = GuideRepository(db, profiles)
        starter = StarterGuide(context, profiles, guides, ChannelLineup(db, profiles))
    }

    @After
    fun tearDown() = db.close()

    private var id = 0
    private fun ch(name: String, vararg themes: String) = LiveChannelEntity("1", ++id, name, null, null, id, 1).let { LineupChannel(it, listOf(it), themes.toSet()) }
    private fun names(l: List<LineupChannel>) = l.map { it.channel.name }

    @Test
    fun `the usual channels come first, in their own order, wherever the provider put them`() {
        val all = listOf("ANIMAL PLANET", "RTL 8", "NET 5", "VERONICA / DISNEYXD", "RTL 7", "SBS 6", "RTL 5", "RTL 4", "NPO 3", "NPO 2 EXTRA", "NPO 2", "NPO 1").map { ch(it) }
        assertEquals(
            listOf("NPO 1", "NPO 2", "NPO 3", "RTL 4", "RTL 5", "SBS 6", "RTL 7", "VERONICA / DISNEYXD", "NET 5", "RTL 8"),
            names(StarterGuide.pick(all, kids = false)),
        )
    }

    @Test
    fun `missing channels are filled up to ten, none twice`() {
        val picked = names(StarterGuide.pick((1..20).map { ch("ZENDER $it") } + ch("NPO 1"), kids = false))
        assertEquals("NPO 1", picked.first())
        assertEquals(10, picked.toSet().size)
    }

    @Test
    fun `a kids profile gets only kids channels`() {
        val all = listOf(ch("NPO 1"), ch("NICKELODEON", "Kids"), ch("RTL 4"), ch("CARTOON NETWORK", "Kids"))
        assertEquals(listOf("NICKELODEON", "CARTOON NETWORK"), names(StarterGuide.pick(all, kids = true)))
    }

    @Test
    fun `a deleted starter guide doesn't come back`() = runTest {
        profiles.ensureOne()
        val me = profiles.currentId()
        starter.give(me, false, listOf(ch("NPO 1")))
        val g = guides.guides.first().single()
        assertEquals("Mijn gids", g.name)
        guides.delete(g.id)
        starter.give(me, false, listOf(ch("NPO 1")))
        assertTrue(guides.guides.first().isEmpty())
    }

    @Test
    fun `someone with a guide of their own keeps just that`() = runTest {
        profiles.ensureOne()
        profiles.create("Ander", 0, kids = false, pinHash = null)
        // Another profile than the test above: what was given is stored per profile.
        val me = profiles.currentId()
        guides.create("Sport", listOf(PickedChannel(1, "ESPN", null)))
        guides.createFirst(me, listOf(PickedChannel(2, "NPO 1", null)))
        assertEquals(listOf("Sport"), guides.guides.first().map { it.name })
    }
}
