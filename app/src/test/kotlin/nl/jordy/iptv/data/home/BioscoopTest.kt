package nl.jordy.iptv.data.home

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BioscoopTest {
    /** Records what the Kijkmodus asks of the house, in order. */
    private class FakeHouse(var states: Map<String, String>) : HomeActions {
        val calls = mutableListOf<String>()
        override suspend fun states(ids: Collection<String>) = states.filterKeys { it in ids }
        override suspend fun snapshot(lights: List<String>) { calls += "snapshot $lights" }
        override suspend fun restore() { calls += "restore" }
        override suspend fun lights(ids: List<String>, percent: Int) { calls += "lights $ids $percent" }
        override suspend fun pause(players: List<String>) { calls += "pause $players" }
        override suspend fun play(players: List<String>) { calls += "play $players" }
    }

    private val settings = BioscoopSettings(
        lights = setOf("light.kast", "light.aap"),
        speakers = setOf("media_player.woonkamer", "media_player.keuken"),
        ambient = setOf("light.strip"),
        ambientLevel = 1,
        start = 5,
        pause = BioscoopSettings.RESTORE,
        music = true,
    )
    private val house = FakeHouse(
        mapOf(
            "light.kast" to "on", "light.aap" to "off", "light.strip" to "off",
            "media_player.woonkamer" to "playing", "media_player.keuken" to "paused",
        ),
    )

    @Test
    fun `BUIS on screen dims the lamps that are on, lights the strip and pauses only the music that plays`() = runTest {
        // A lamp that's off stays off: BUIS never switches on a light in an empty room. The strip is the
        // exception, on purpose. The keuken speaker was already paused, so it must not start afterwards.
        val b = Bioscoop(house)
        b.enter(settings)
        b.leave(night = false)
        assertEquals(
            listOf(
                // The strip is in the snapshot while off, so the restore switches it off again.
                "snapshot [light.kast, light.strip]",
                "lights [light.kast] 5",
                "lights [light.strip] 1",
                "pause [media_player.woonkamer]",
                "restore",
                "play [media_player.woonkamer]",
            ),
            house.calls,
        )
    }

    @Test
    fun `a second enter inside BUIS doesn't flicker the room`() = runTest {
        // The reason for the Kijkmodus: back from a dialog or a screensaver that didn't last changes nothing.
        val b = Bioscoop(house)
        b.enter(settings)
        house.calls.clear()
        b.enter(settings)
        assertEquals(emptyList<String>(), house.calls)
    }

    @Test
    fun `leaving at night puts nothing back, so the Sonos stays quiet, only the sfeerlicht goes off, or the next evening's snapshot would take it as how the room was`() = runTest {
        val b = Bioscoop(house)
        b.enter(settings)
        house.calls.clear()
        b.leave(night = true)
        assertEquals(listOf("lights [light.strip] 0"), house.calls)
        assertFalse(b.active)
    }

    @Test
    fun `HA unreachable at enter, BUIS stays out, and the next enter tries again`() = runTest {
        val down = object : HomeActions by house {
            override suspend fun states(ids: Collection<String>): Map<String, String> = throw java.io.IOException("HA down")
        }
        val b = Bioscoop(down)
        runCatching { b.enter(settings) }
        assertFalse(b.active)
        val up = Bioscoop(house)
        up.enter(settings)
        assertTrue(up.active)
    }

    @Test
    fun `a restore that fails keeps the state, so the next leave tries again`() = runTest {
        var fail = true
        val flaky = object : HomeActions by house {
            override suspend fun restore() { if (fail) throw java.io.IOException("HA down") else house.restore() }
        }
        val b = Bioscoop(flaky)
        b.enter(settings)
        runCatching { b.leave(night = false) }
        assertTrue("still dimmed: nothing forgotten", b.active)
        fail = false
        house.calls.clear()
        b.leave(night = false)
        assertTrue(house.calls.contains("restore"))
        assertFalse(b.active)
    }

    @Test
    fun `nachtrust runs from its hour until six in the morning`() {
        val s = BioscoopSettings(nightFrom = 22)
        assertFalse(s.isNight(21))
        assertTrue(s.isNight(22))
        assertTrue(s.isNight(1))
        assertFalse(s.isNight(6))
        assertFalse(BioscoopSettings(nightFrom = BioscoopSettings.NIGHT_OFF).isNight(23))
    }

    @Test
    fun `a pause back to how it was turns the strip off too, playing again brings the Kijkmodus back`() = runTest {
        val b = Bioscoop(house)
        b.enter(settings)
        house.calls.clear()
        b.pause()
        b.resume()
        assertEquals(listOf("restore", "lights [light.kast] 5", "lights [light.strip] 1"), house.calls)
    }

    @Test
    fun `a pause to a level leaves the strip on`() = runTest {
        val b = Bioscoop(house)
        b.enter(settings.copy(pause = 25))
        house.calls.clear()
        b.pause()
        b.resume()
        assertEquals(listOf("lights [light.kast] 25", "lights [light.kast] 5"), house.calls)
    }

    @Test
    fun `leaving BUIS from a pause that already put the room back doesn't restore twice`() = runTest {
        val b = Bioscoop(house)
        b.enter(settings)
        b.pause()
        house.calls.clear()
        b.leave(night = false)
        assertEquals(listOf("play [media_player.woonkamer]"), house.calls)
    }

    @Test
    fun `a pause set to nothing does nothing`() = runTest {
        val b = Bioscoop(house)
        b.enter(settings.copy(pause = BioscoopSettings.NOTHING))
        house.calls.clear()
        b.pause()
        b.resume()
        assertEquals(emptyList<String>(), house.calls)
    }

    @Test
    fun `the Kijkmodus switched off does nothing at all`() = runTest {
        val b = Bioscoop(house)
        b.enter(settings.copy(on = false))
        b.pause()
        b.leave(night = false)
        assertEquals(emptyList<String>(), house.calls)
    }

    @Test
    fun `with every lamp off and no strip nothing is snapshotted or restored`() = runTest {
        house.states = mapOf("light.kast" to "off", "light.aap" to "off")
        val b = Bioscoop(house)
        b.enter(settings.copy(ambient = emptySet(), speakers = emptySet()))
        b.pause()
        b.leave(night = false)
        assertEquals(emptyList<String>(), house.calls)
    }

    @Test
    fun `a strip that is gone is left out`() = runTest {
        house.states = house.states + ("light.strip" to "unavailable")
        val b = Bioscoop(house)
        b.enter(settings.copy(speakers = emptySet()))
        assertEquals(listOf("snapshot [light.kast]", "lights [light.kast] 5"), house.calls)
    }

    @Test
    fun `a strip picked under Lampen too counts as sfeerlicht`() = runTest {
        house.states = house.states + ("light.strip" to "on")
        val b = Bioscoop(house)
        b.enter(settings.copy(lights = settings.lights + "light.strip", speakers = emptySet()))
        assertEquals(listOf("snapshot [light.kast, light.strip]", "lights [light.kast] 5", "lights [light.strip] 1"), house.calls)
    }
}
