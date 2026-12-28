package nl.jordy.iptv.player

import org.junit.Assert.assertEquals
import org.junit.Test

class FastForwardTest {
    @Test
    fun `each press is faster, and after the fastest it plays normally again`() {
        assertEquals(listOf(2, 3, 5, null), generateSequence(FastForward.next(null)) { FastForward.next(it) }.toList() + null)
    }
}
