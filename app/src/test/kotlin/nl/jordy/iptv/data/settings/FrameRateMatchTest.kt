package nl.jordy.iptv.data.settings

import nl.jordy.iptv.data.settings.FrameRateMatch.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameRateMatchTest {
    private val hd60 = Mode(1, 1920, 1080, 60f)
    private val hd50 = Mode(2, 1920, 1080, 50f)
    private val hd24 = Mode(3, 1920, 1080, 24f)
    private val hd23 = Mode(4, 1920, 1080, 23.976f)
    private val hd5994 = Mode(5, 1920, 1080, 59.94f)
    private val uhd50 = Mode(6, 3840, 2160, 50f)
    private val tcl = listOf(hd60, hd50, hd24, hd23, hd5994, uhd50)

    @Test fun `Dutch tv at 25 or 50 goes to 50 Hz, not 25`() {
        assertEquals(hd50, FrameRateMatch.pick(tcl, hd60, 25f))
        assertEquals(hd50, FrameRateMatch.pick(tcl, hd60, 50f))
    }

    @Test fun `a film at 23,976 gets the exact mode over 24`() {
        assertEquals(hd23, FrameRateMatch.pick(tcl, hd60, 23.976f))
        assertEquals("without 23.976, 24 is near enough", hd24, FrameRateMatch.pick(listOf(hd60, hd24), hd60, 23.976f))
    }

    @Test fun `already fitting stays, so zapping between 25 and 50 never goes black`() {
        assertNull(FrameRateMatch.pick(tcl, hd50, 25f))
        assertNull(FrameRateMatch.pick(tcl, hd60, 30f))
        assertNull(FrameRateMatch.pick(tcl, hd5994, 29.97f))
    }

    @Test fun `the resolution stays what the tv chose`() {
        assertEquals(hd50, FrameRateMatch.pick(tcl, hd60, 50f))
        assertNull("no 4K mode that fits 24", FrameRateMatch.pick(listOf(Mode(7, 3840, 2160, 60f), uhd50), Mode(7, 3840, 2160, 60f), 24f))
    }

    @Test fun `unknown or odd frame rates leave the screen alone`() {
        assertNull(FrameRateMatch.pick(tcl, hd60, 0f))
        assertNull(FrameRateMatch.pick(listOf(hd60), hd60, 25f))
    }

    @Test fun `live without a frame rate assumes 50, except channels from 60 Hz countries`() {
        assertEquals(50f, FrameRateMatch.fallback(live = true, country = "NL"))
        assertEquals("country-less sports categories are Dutch here", 50f, FrameRateMatch.fallback(live = true, country = null))
        assertEquals(60f, FrameRateMatch.fallback(live = true, country = "US"))
        assertNull("a film says its own frame rate", FrameRateMatch.fallback(live = false, country = "NL"))
    }
}
