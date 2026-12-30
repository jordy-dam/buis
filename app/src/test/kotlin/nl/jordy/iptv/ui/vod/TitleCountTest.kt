package nl.jordy.iptv.ui.vod

import org.junit.Assert.assertEquals
import org.junit.Test

/** The count stands small next to the filters: a bare 15267 was hard to read at a glance. */
class TitleCountTest {
    @Test
    fun `thousands are grouped the Dutch way and one title is singular`() {
        assertEquals("15.267 titels", titleCount(15267))
        assertEquals("1 titel", titleCount(1))
        assertEquals("0 titels", titleCount(0))
    }
}
