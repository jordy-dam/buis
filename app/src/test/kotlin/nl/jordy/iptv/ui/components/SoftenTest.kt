package nl.jordy.iptv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SoftenTest {
    private val n = 32

    @Test fun `no two neighbours differ enough to show as blocks, even for a checkerboard or a hard edge`() {
        val board = IntArray(n * n) { if ((it % n + it / n) % 2 == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val edge = IntArray(n * n) { if (it % n < n / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        for (picture in listOf(board, edge)) {
            val out = Soften.blur(picture, n, n)
            // One pixel becomes about 60 on the screen: a step of a tenth over that is a slope, not an edge.
            for (y in 0 until n) for (x in 1 until n) {
                assertTrue(abs((out[y * n + x] and 255) - (out[y * n + x - 1] and 255)) <= 26)
            }
        }
    }

    @Test fun `an even colour stays that colour, up to the edges`() {
        assertTrue(Soften.blur(IntArray(n * n) { 0xFF336699.toInt() }, n, n).all { it == 0xFF336699.toInt() })
    }

    @Test fun `the clear part of a logo doesn't darken its colour`() {
        val out = Soften.blur(IntArray(n * n) { if (it % n < n / 2) 0 else 0xFFFF0000.toInt() }, n, n)
        assertEquals(255, out[n / 2] shr 16 and 255)
    }
}
