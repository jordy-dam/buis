package nl.jordy.iptv.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleStyleTest {
    @Test
    fun `one button reaches every size and comes back`() {
        val seen = generateSequence(SubtitleStyle()) { it.nextSize() }.take(4).map { it.size }.toList()
        assertEquals(listOf(SubtitleStyle.Size.NORMAL, SubtitleStyle.Size.LARGE, SubtitleStyle.Size.SMALL, SubtitleStyle.Size.NORMAL), seen)
    }

    @Test
    fun `a stored name this version doesn't know leaves subtitles readable`() {
        assertEquals(SubtitleStyle(), SubtitleStyle.of("HUGE", null))
    }
}
