package nl.jordy.iptv.ui.intro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutroTimelineTest {
    @Test fun `the picture is flat before the line starts to shrink, and the line is a dot before the light goes out`() {
        assertEquals(1f, OutroTimeline.picture(0f))
        assertEquals(0f, OutroTimeline.picture(OutroTimeline.FLAT))
        assertEquals(1f, OutroTimeline.line(OutroTimeline.FLAT))
        assertEquals(0f, OutroTimeline.line(OutroTimeline.DOT))
        assertEquals(1f, OutroTimeline.light(OutroTimeline.DOT))
    }

    @Test fun `the last frame is black, so nothing flashes when Android takes the screen away`() {
        assertEquals(0f, OutroTimeline.picture(OutroTimeline.END))
        assertEquals(0f, OutroTimeline.light(OutroTimeline.END))
        assertTrue(OutroTimeline.OUT < OutroTimeline.END)
    }
}
