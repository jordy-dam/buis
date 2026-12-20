package nl.jordy.iptv.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelDelaysTest {
    private val setting = LiveDelay.NORMAAL

    @Test fun `a channel that stalled up to Ruim starts at Ruim next time, others stay at the setting`() {
        val raw = ChannelDelays.after("", 7, setting, LiveDelay.RUIM, 2, today = 100)
        val map = ChannelDelays.parse(raw)
        assertEquals(LiveDelay.RUIM, ChannelDelays.start(setting, map[7], 100))
        assertEquals("one bad channel doesn't move the rest", setting, ChannelDelays.start(setting, map[8], 100))
    }

    @Test fun `each whole week without a stall moves one step back, never closer than the setting`() {
        val entry = ChannelDelays.Entry(LiveDelay.RUIM, 100)
        assertEquals(LiveDelay.RUIM, ChannelDelays.start(setting, entry, 106))
        assertEquals(LiveDelay.VEILIG, ChannelDelays.start(setting, entry, 107))
        assertEquals(LiveDelay.NORMAAL, ChannelDelays.start(setting, entry, 114))
        assertEquals("a bad evening doesn't stick for ever", LiveDelay.NORMAAL, ChannelDelays.start(setting, entry, 200))
    }

    @Test fun `a setting further back than the channel's memory wins`() {
        val entry = ChannelDelays.Entry(LiveDelay.VEILIG, 100)
        assertEquals(LiveDelay.RUIM, ChannelDelays.start(LiveDelay.RUIM, entry, 100))
    }

    @Test fun `a stall where it now starts keeps it there another week`() {
        var raw = ChannelDelays.after("", 7, setting, LiveDelay.RUIM, 2, today = 100)
        // A week later it has stepped back to Veilig and stalls once there: Veilig holds from today.
        val now = ChannelDelays.start(setting, ChannelDelays.parse(raw)[7], 107)
        raw = ChannelDelays.after(raw, 7, setting, now, 1, today = 107)
        assertEquals(ChannelDelays.Entry(LiveDelay.VEILIG, 107), ChannelDelays.parse(raw)[7])
        assertEquals(LiveDelay.VEILIG, ChannelDelays.start(setting, ChannelDelays.parse(raw)[7], 113))
    }

    @Test fun `a session without stalls writes nothing, so the weeks keep counting`() {
        val raw = ChannelDelays.after("", 7, setting, LiveDelay.RUIM, 2, today = 100)
        assertEquals(raw, ChannelDelays.after(raw, 7, setting, LiveDelay.RUIM, 0, today = 103))
    }

    @Test fun `a channel that stalls at the setting itself is not remembered`() {
        assertEquals("", ChannelDelays.after("", 7, setting, setting, 3, today = 100))
    }

    @Test fun `channels whose memory ran out leave the list`() {
        val raw = ChannelDelays.after("", 7, setting, LiveDelay.RUIM, 2, today = 100)
        val later = ChannelDelays.after(raw, 9, setting, LiveDelay.VEILIG, 2, today = 130)
        assertEquals(setOf(9), ChannelDelays.parse(later).keys)
    }

    @Test fun `Instellingen counts channels that start further back today`() {
        var raw = ChannelDelays.after("", 7, setting, LiveDelay.RUIM, 2, today = 100)
        raw = ChannelDelays.after(raw, 8, setting, LiveDelay.VEILIG, 2, today = 100)
        assertEquals(2, ChannelDelays.count(raw, setting, 100))
        assertEquals("Veilig stepped back to the setting after a week", 1, ChannelDelays.count(raw, setting, 107))
        assertEquals("with the setting on Ruim nobody is further back", 0, ChannelDelays.count(raw, LiveDelay.RUIM, 100))
    }
}
