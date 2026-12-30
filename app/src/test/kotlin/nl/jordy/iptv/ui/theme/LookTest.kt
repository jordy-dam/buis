package nl.jordy.iptv.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A profile's stored look must always map to something wearable, and existing profiles keep the default. */
class LookTest {

    @Test
    fun `a new or migrated profile wears the standard look`() {
        assertEquals(Look.STANDARD, Look.of(0))
    }

    @Test
    fun `an index the app no longer knows falls back to the standard look`() {
        assertEquals(Look.STANDARD, Look.of(Look.entries.size))
        assertEquals(Look.STANDARD, Look.of(-1))
    }

    @Test
    fun `garage is stored as 1`() {
        // The index is persisted per profile: reordering the enum would repaint people's profiles.
        assertEquals(Look.GARAGE, Look.of(1))
    }

    @Test
    fun `garage keeps the 911 for profiles that never picked a car`() {
        // 0 is what the migration gives every profile: Garage profiles had the 911 before the choice.
        assertEquals(GarageCar.PORSCHE, GarageCar.of(0))
        assertEquals(GarageCar.PORSCHE, GarageCar.of(GarageCar.entries.size))
    }

    @Test
    fun `OK on Uiterlijk passes every look once and comes back`() {
        val seen = generateSequence(Look.STANDARD) { it.next() }.take(Look.entries.size).toList()
        assertEquals(Look.entries.toSet(), seen.toSet())
        assertEquals(Look.STANDARD, seen.last().next())
    }

    @Test
    fun `text stays readable from the couch in every look`() {
        for (look in Look.entries) with(look.palette()) {
            assertTrue("$look: chosen chip", contrast(onBrand, brand) >= 3.9f)
            for (on in listOf(background, surface, surfaceRaised)) {
                assertTrue("$look: accent text", contrast(brandText, on) >= 4.5f)
                assertTrue("$look: second line", contrast(textSecondary, on) >= 4.5f)
                assertTrue("$look: live", contrast(live, on) >= 4.5f)
            }
        }
    }

    @Test
    fun `the accent never has the colour of the heart`() {
        // A chosen list and a favourite sit next to each other in one channel row.
        for (look in Look.entries) with(look.palette()) {
            assertTrue("$look", hueApart(brand, heart) >= 25f)
        }
    }

    @Test
    fun `time left and progress wear the look's own colour`() {
        // Amber next to a green menu clashed (Jordy, 2026-12-30). Garage has its gold.
        for (look in Look.entries - Look.GARAGE) with(look.palette()) {
            assertTrue("$look", hueApart(brand, live) < 15f)
            assertTrue("$look on a light button", contrast(liveOnLight, focusBar) >= 4.5f)
        }
    }

    @Test
    fun `a chosen row in the look's colour does not count as a light surface`() {
        // onLight() is true below 0.2: the second line in a chosen row would turn dark on dark.
        for (look in Look.entries) with(look.palette()) {
            assertTrue("$look", brandText.luminance() >= 0.2f)
            assertTrue("$look", textOnLight.luminance() < 0.2f)
        }
    }

    @Test
    fun `the accents are vivid`() {
        // Dark amber is brown and dark green is moss (Jordy, 2026-12-30). Garage is muted on purpose.
        for (look in Look.entries - Look.GARAGE) with(look.palette().brand) {
            val max = maxOf(red, green, blue)
            assertTrue("$look: bright", max >= 0.8f)
            assertTrue("$look: pure", (max - minOf(red, green, blue)) / max >= 0.75f)
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun hue(c: Color): Float {
        val max = maxOf(c.red, c.green, c.blue)
        val d = max - minOf(c.red, c.green, c.blue)
        val h = when (max) {
            c.red -> (c.green - c.blue) / d
            c.green -> (c.blue - c.red) / d + 2
            else -> (c.red - c.green) / d + 4
        }
        return (h * 60 + 360) % 360
    }

    private fun hueApart(a: Color, b: Color) = Math.abs(hue(a) - hue(b)).let { minOf(it, 360 - it) }
}
