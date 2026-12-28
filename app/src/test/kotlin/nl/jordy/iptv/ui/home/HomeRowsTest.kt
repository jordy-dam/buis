package nl.jordy.iptv.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeRowsTest {
    @Test
    fun `films and series take turns, so both are on the first screen`() {
        assertEquals(listOf("f1", "s1", "f2", "s2", "f3"), alternate(listOf("f1", "f2", "f3"), listOf("s1", "s2")))
    }

    @Test
    fun `without series the films stay in order`() {
        assertEquals(listOf("f1", "f2"), alternate(listOf("f1", "f2"), emptyList()))
    }
}
