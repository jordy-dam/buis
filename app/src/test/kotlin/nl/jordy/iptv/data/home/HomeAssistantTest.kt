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

    @Test
    fun `light groups and lamps that are gone stay out of the pick list`() {
        // A group holds the same lamps again: the snapshot would restore them twice.
        val text = "light.woonkamer\tWoonkamer\t\ton\tTrue\t\nlight.kast_lamp\tKast lamp\tWoonkamer\ton\tFalse\t\nlight.zolder\tZolder\t\tunavailable\tFalse\t\n"
        assertEquals(listOf("light.kast_lamp"), HomeAssistant.pickableLights(HomeAssistant.parseDevices(text)).map { it.id })
    }

    @Test
    fun `speakers are speakers, not tvs, a PlayStation or an integration's own player`() {
        // What Jordy's HA has (2026-12-10): only the Sonos and the room speakers are music in a room.
        val text = listOf(
            "media_player.woonkamer_sonos\tWoonkamer Sonos\tWoonkamer\tplaying\tFalse\tspeaker",
            "media_player.woonkamer_playstation_5\tPlayStation 5\tWoonkamer\toff\tFalse\treceiver",
            "media_player.kamer_ouders_tv\tSlaapkamer TV\tSlaapkamer\toff\tFalse\ttv",
            "media_player.f1_replay_player\tF1 - System Replayspeler\t\tidle\tFalse\t",
            "media_player.noah_noah\tNoah\tNoah\tunavailable\tFalse\tspeaker",
            "media_player.sdk_google_atv64\tsdk_google_atv64\t\tunavailable\tFalse",
        ).joinToString("\n")
        assertEquals(listOf("media_player.woonkamer_sonos"), HomeAssistant.pickableSpeakers(HomeAssistant.parseDevices(text)).map { it.id })
    }

    @Test
    fun `a house without speaker classes still gets its players, minus tvs`() {
        val text = "media_player.a\tKeuken\tKeuken\tidle\tFalse\t\nmedia_player.b\tTv\tWoonkamer\toff\tFalse\ttv"
        assertEquals(listOf("media_player.a"), HomeAssistant.pickableSpeakers(HomeAssistant.parseDevices(text)).map { it.id })
    }
}
