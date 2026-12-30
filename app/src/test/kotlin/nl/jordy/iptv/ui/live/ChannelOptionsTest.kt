package nl.jordy.iptv.ui.live

import nl.jordy.iptv.ui.live.ChannelOption.FAVORITE
import nl.jordy.iptv.ui.live.ChannelOption.FROM_START
import nl.jordy.iptv.ui.live.ChannelOption.GUIDE
import nl.jordy.iptv.ui.live.ChannelOption.WATCH
import org.junit.Assert.assertEquals
import org.junit.Test

/** The menu never offers what then does nothing: an empty guide, or a start the provider didn't keep. */
class ChannelOptionsTest {
    @Test
    fun `everything for a channel with a guide and an archive`() =
        assertEquals(listOf(WATCH, FROM_START, GUIDE, FAVORITE), channelOptions(archive = true, guide = true, onNow = true))

    @Test
    fun `no guide without programmes and no start without an archive`() {
        assertEquals(listOf(WATCH, FAVORITE), channelOptions(archive = false, guide = false, onNow = false))
        assertEquals(listOf(WATCH, GUIDE, FAVORITE), channelOptions(archive = false, guide = true, onNow = true))
    }

    @Test
    fun `an archive alone doesn't tell where the programme started`() =
        assertEquals(listOf(WATCH, GUIDE, FAVORITE), channelOptions(archive = true, guide = true, onNow = false))
}
