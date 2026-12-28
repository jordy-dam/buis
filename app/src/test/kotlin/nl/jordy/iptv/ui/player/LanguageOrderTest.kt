package nl.jordy.iptv.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageOrderTest {
    @Test
    fun `Dutch and English come first and still point at their own track`() {
        assertEquals(listOf(2, 4, 1, 3, 0), languageOrder(listOf("Koreaans", "Engels", "Nederlands", "Engels (doven)", "Nederlands (online)")))
    }
}
