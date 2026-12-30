package nl.jordy.iptv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentTest {
    private fun r(c: Int) = c shr 16 and 255
    private fun g(c: Int) = c shr 8 and 255
    private fun b(c: Int) = c and 255
    private val black = 0xFF000000.toInt()

    @Test fun `a mostly dark poster glows in its one vivid colour`() {
        val c = Accent.of(IntArray(100) { if (it < 10) 0xFFC02020.toInt() else black })!!
        assertTrue("red leads", r(c) > g(c) && r(c) > b(c))
    }

    @Test fun `two colours give the stronger one, never a muddy mix`() {
        val c = Accent.of(IntArray(100) { if (it < 70) 0xFF2060E0.toInt() else 0xFFE0A020.toInt() })!!
        assertTrue("blue leads", b(c) > r(c) && b(c) > g(c))
    }

    @Test fun `a dim colour is lifted, or the glow would vanish on the dark background`() {
        val c = Accent.of(IntArray(100) { 0xFF104018.toInt() })!!
        assertEquals(255, maxOf(r(c), g(c), b(c)))
    }

    @Test fun `black and white, or a few stray pixels, have no colour of their own`() {
        assertNull(Accent.of(IntArray(100) { if (it % 2 == 0) black else 0xFFFFFFFF.toInt() }))
        assertNull(Accent.of(IntArray(100) { if (it == 0) 0xFFFF0000.toInt() else black }))
        assertNull(Accent.of(IntArray(0)))
    }

    @Test fun `the see-through part of a logo doesn't count`() {
        val c = Accent.of(IntArray(100) { if (it < 80) 0x00FF0000 else 0xFF20C040.toInt() })!!
        assertTrue("green leads", g(c) > r(c))
    }
}
