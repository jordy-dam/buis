package nl.jordy.iptv.data.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeAssistantTest {
    @Test
    fun `an address typed without http still works, a trailing slash is dropped`() {
        // Typed on a remote: nobody types "http://" if they don't have to.
        assertEquals("http://homeassistant.local:8123", HomeAssistant.normalize("homeassistant.local:8123/"))
        assertEquals("https://ha.example.nl", HomeAssistant.normalize(" https://ha.example.nl "))
        assertNull(HomeAssistant.normalize(""))
    }

    @Test
    fun `devices come sorted by room, those without a room last`() {
        val text = "light.woonkamer\tWoonkamer\t\nlight.kast_lamp\tKast lamp\tWoonkamer\nlight.voor\tVoor\tKeuken\n\nbroken\n"
        assertEquals(
            listOf("Voor · Keuken", "Kast lamp · Woonkamer", "Woonkamer"),
            HomeAssistant.parseDevices(text).map { it.label },
        )
    }
}
