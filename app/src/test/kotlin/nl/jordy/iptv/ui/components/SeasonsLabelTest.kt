package nl.jordy.iptv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeasonsLabelTest {
    @Test fun `says nothing while the episodes are unknown`() = assertNull(seasonsLabel(emptyList()))

    @Test fun `counts each season once, in Dutch`() {
        assertEquals("1 seizoen", seasonsLabel(listOf(1, 1)))
        assertEquals("3 seizoenen", seasonsLabel(listOf(1, 2, 3)))
    }

    @Test fun `specials are not a season of their own`() {
        assertEquals("2 seizoenen", seasonsLabel(listOf(0, 1, 2)))
        assertEquals("1 seizoen", seasonsLabel(listOf(0)))
    }
}
