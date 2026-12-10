package nl.jordy.iptv.data.home

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BioscoopTest {
    /** Records what the Bioscoopmodus asks of the house, in order. */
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
        lights = setOf("light.kast", "light.aap", "light.strip"),
        speakers = setOf("media_player.woonkamer", "media_player.keuken"),
        film = MoodSettings(on = true, start = 0, pause = MoodSettings.RESTORE, music = true),
        sport = MoodSettings(on = true, start = 50, pause = MoodSettings.NOTHING, music = false),
    )
    private val house = FakeHouse(
        mapOf(
            "light.kast" to "on", "light.aap" to "off", "light.strip" to "on",
            "media_player.woonkamer" to "playing", "media_player.keuken" to "paused",
        ),
    )
    private val player = Any()

    @Test
    fun `a film dims only the lights that are on and pauses only the music that plays`() = runTest {
        // A light that's off stays off: BUIS never switches on a light in an empty room. The keuken
        // speaker was already paused, so it must not start playing afterwards.
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, settings)
        b.stop(player)
        assertEquals(
            listOf(
                "snapshot [light.kast, light.strip]", "lights [light.kast, light.strip] 0", "pause [media_player.woonkamer]",
                "restore", "play [media_player.woonkamer]",
            ),
            house.calls,
        )
    }

    @Test
    fun `pause puts the lights back as they were, playing again dims them again`() = runTest {
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, settings)
        house.calls.clear()
        b.pause(player)
        b.pause(player) // a second pause event changes nothing
        b.resume(player)
        assertEquals(listOf("restore", "lights [light.kast, light.strip] 0"), house.calls)
    }

    @Test
    fun `closing from a pause that already put the lights back restores once`() = runTest {
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, settings)
        house.calls.clear()
        b.pause(player)
        b.stop(player)
        assertEquals(listOf("restore", "play [media_player.woonkamer]"), house.calls)
    }

    @Test
    fun `sport keeps the lights at pause and leaves the music alone when set so`() = runTest {
        val b = Bioscoop(house)
        b.start(player, WatchMood.SPORT, settings)
        b.pause(player)
        b.resume(player)
        assertEquals(listOf("snapshot [light.kast, light.strip]", "lights [light.kast, light.strip] 50"), house.calls)
    }

    @Test
    fun `a zap from sport to the news puts everything back`() = runTest {
        val b = Bioscoop(house)
        b.start(player, WatchMood.SPORT, settings)
        house.calls.clear()
        b.start(player, null, settings)
        assertEquals(listOf("restore"), house.calls)
        assertNull(b.active)
    }

    @Test
    fun `the next episode or a zap within sport doesn't flicker the lights`() = runTest {
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, settings)
        house.calls.clear()
        b.start(player, WatchMood.FILM, settings)
        assertEquals(emptyList<String>(), house.calls)
    }

    @Test
    fun `a reminder's new player takes over, the old one closing doesn't put the lights back`() = runTest {
        val b = Bioscoop(house)
        val old = Any()
        val new = Any()
        b.start(old, WatchMood.SPORT, settings)
        b.start(new, WatchMood.SPORT, settings)
        house.calls.clear()
        b.stop(old)
        assertEquals(emptyList<String>(), house.calls)
        b.stop(new)
        assertEquals(listOf("restore"), house.calls)
    }

    @Test
    fun `a kind of watching that is switched off does nothing`() = runTest {
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, settings.copy(film = settings.film.copy(on = false)))
        b.pause(player)
        b.stop(player)
        assertEquals(emptyList<String>(), house.calls)
    }

    @Test
    fun `with every chosen light off nothing is snapshotted or restored`() = runTest {
        house.states = house.states.mapValues { (id, s) -> if (id.startsWith("light.")) "off" else s }
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, settings)
        b.pause(player)
        b.stop(player)
        assertEquals(listOf("pause [media_player.woonkamer]", "play [media_player.woonkamer]"), house.calls)
    }

    // Sfeerlicht: the led strip behind the tv goes on for a film even when it was off, at its own stand
    // (1 % here; 10 % was too bright for it, Jordy 2026-12-10).
    private val withStrip = settings.copy(lights = setOf("light.kast", "light.aap"), ambient = setOf("light.strip"), ambientLevel = 1)

    @Test
    fun `sfeerlicht goes on for a film even when it was off, and off again afterwards`() = runTest {
        house.states = house.states + ("light.strip" to "off")
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, withStrip)
        b.stop(player)
        assertEquals(
            listOf(
                // In the snapshot while off, so the restore switches it off again.
                "snapshot [light.kast, light.strip]",
                "lights [light.kast] 0",
                "lights [light.strip] 1",
                "pause [media_player.woonkamer]",
                "restore",
                "play [media_player.woonkamer]",
            ),
            house.calls,
        )
    }

    @Test
    fun `a pause back to how it was turns sfeerlicht off, going on turns it on again`() = runTest {
        house.states = house.states + ("light.strip" to "off")
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, withStrip)
        house.calls.clear()
        b.pause(player)
        b.resume(player)
        assertEquals(listOf("restore", "lights [light.kast] 0", "lights [light.strip] 1"), house.calls)
    }

    @Test
    fun `a pause to a level leaves sfeerlicht on`() = runTest {
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, withStrip.copy(film = withStrip.film.copy(pause = 25)))
        house.calls.clear()
        b.pause(player)
        b.resume(player)
        assertEquals(listOf("lights [light.kast] 25", "lights [light.kast] 0"), house.calls)
    }

    @Test
    fun `sfeerlicht is for films, sport leaves it alone`() = runTest {
        house.states = house.states + ("light.strip" to "off")
        val b = Bioscoop(house)
        b.start(player, WatchMood.SPORT, withStrip)
        assertEquals(listOf("snapshot [light.kast]", "lights [light.kast] 50"), house.calls)
    }

    @Test
    fun `sfeerlicht alone, every other lamp off, still makes a film evening`() = runTest {
        house.states = mapOf("light.kast" to "off", "light.aap" to "off", "light.strip" to "off")
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, withStrip)
        b.stop(player)
        assertEquals(listOf("snapshot [light.strip]", "lights [light.strip] 1", "restore"), house.calls)
    }

    @Test
    fun `a sfeerlicht lamp that is gone is left out`() = runTest {
        house.states = house.states + ("light.strip" to "unavailable")
        val b = Bioscoop(house)
        b.start(player, WatchMood.FILM, withStrip.copy(speakers = emptySet()))
        assertEquals(listOf("snapshot [light.kast]", "lights [light.kast] 0"), house.calls)
    }
}
