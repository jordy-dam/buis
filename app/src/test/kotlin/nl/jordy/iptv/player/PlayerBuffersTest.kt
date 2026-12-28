package nl.jordy.iptv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A film must have most of its memory ahead of it, whatever the device. */
class PlayerBuffersTest {
    private fun secondsAhead(b: PlayerBuffers, mbit: Int) = b.bytes / (mbit * 125_000) - b.backMs / 1000

    @Test
    fun `a heavy film on a small device still has a real buffer ahead`() {
        assertTrue(secondsAhead(PlayerBuffers.of(live = false, memoryClassMb = 192), mbit = 12) >= 30)
    }

    @Test
    fun `live keeps room ahead of its replay minute, also on a small device`() {
        assertTrue(secondsAhead(PlayerBuffers.of(live = true, memoryClassMb = 192), mbit = 8) >= 30)
    }

    @Test
    fun `the budget stays within what the device gives`() {
        val mb = 1024 * 1024
        assertEquals(48 * mb, PlayerBuffers.of(false, 96).bytes)
        assertEquals(128 * mb, PlayerBuffers.of(false, 512).bytes)
    }
}
