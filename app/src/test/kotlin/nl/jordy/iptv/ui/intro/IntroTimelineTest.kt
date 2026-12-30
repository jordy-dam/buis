package nl.jordy.iptv.ui.intro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroTimelineTest {
    @Test fun `a slow frame makes the logo wait instead of skipping part of the intro`() {
        assertTrue(IntroTimeline.advance(100f, 900f, ready = true) < IntroTimeline.LINE)
    }

    @Test fun `without a screen to go to it stays on the logo, and goes on once there is one`() {
        var t = 0f
        repeat(1_000) { t = IntroTimeline.advance(t, 16f, ready = false) }
        assertEquals(IntroTimeline.THROUGH, t)
        assertTrue(IntroTimeline.advance(t, 16f, ready = true) > IntroTimeline.THROUGH)
    }
}
