package nl.jordy.iptv.data.sync

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** The sync must never compete with a stream for the line of a small tv. */
class WhenNothingPlaysTest {
    private val playing = MutableStateFlow(0)
    private var started = 0
    private var finished = 0
    private suspend fun work(): String { started++; delay(5_000); finished++; return "done" }

    @Test
    fun `it waits for the player to close, and for the pause between two films`() = runTest {
        playing.value = 1
        val r = async { whenNothingPlays(playing, 1_000) { work() } }
        advanceTimeBy(60_000)
        playing.value = 0
        advanceTimeBy(500)
        playing.value = 1
        advanceTimeBy(60_000)
        assertEquals(0, started)
        playing.value = 0
        assertEquals("done", r.await())
        assertEquals(1, started)
    }

    @Test
    fun `starting a film stops it, closing the film starts it again`() = runTest {
        val r = async { whenNothingPlays(playing, 1_000) { work() } }
        advanceTimeBy(3_000)
        assertEquals(1, started)
        playing.value = 1
        advanceTimeBy(60_000)
        assertEquals(0, finished)
        playing.value = 0
        r.await()
        assertEquals(2, started)
        assertEquals(1, finished)
    }
}
