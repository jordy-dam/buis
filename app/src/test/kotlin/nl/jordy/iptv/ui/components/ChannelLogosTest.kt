package nl.jordy.iptv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ChannelLogosTest {
    private fun file(name: String) = ChannelLogos.of(name, "provider")?.substringAfterLast('/')

    /** A name without a file would leave the card without a logo; the provider's then never gets its turn. */
    @Test
    fun `the list and the files are the same, and every other name leads to a file`() {
        val files = File("src/main/assets/logos").list().orEmpty().map { it.removeSuffix(".png") }.toSet()
        assertEquals(files, ChannelLogos.KNOWN)
        assertEquals(emptySet<String>(), ChannelLogos.ALIASES.values.toSet() - files)
    }

    @Test
    fun `quality and spelling don't matter`() {
        assertEquals("npo1.png", file("NPO 1 HD"))
        assertEquals("viaplaytv.png", file("VIAPLAY TV+"))
        assertEquals("omropfryslan.png", file("OMROEP FRYSLAN"))
    }

    @Test
    fun `a channel that only looks like one keeps the provider's logo`() {
        assertEquals("provider", file("MTV3"))
        assertEquals("provider", file("FAWLTY TOWERS"))
    }
}
