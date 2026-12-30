package nl.jordy.iptv.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import nl.jordy.iptv.ui.theme.Look
import nl.jordy.iptv.ui.theme.palette
import org.junit.Assert.assertTrue
import org.junit.Test

/** The story ran over a bright picture and couldn't be read (Jordy, 2026-12-30). */
class TextFadeTest {

    @Test
    fun `the story is readable on a white picture in every look, up to its last letter`() {
        for (look in Look.entries) with(look.palette()) {
            var x = 0f
            while (x <= TEXT_END) {
                val behind = background.copy(alpha = fadeAt(x)).compositeOver(Color.White)
                val text = textPrimary.copy(alpha = STORY_ALPHA).compositeOver(behind)
                val contrast = (text.luminance() + 0.05f) / (behind.luminance() + 0.05f)
                assertTrue("$look at $x: $contrast", contrast >= 4.5f)
                x += 0.02f
            }
        }
    }

    @Test
    fun `the right side of the picture stays clear`() {
        assertTrue(fadeAt(0.95f) < 0.1f)
    }

    private fun fadeAt(x: Float): Float {
        val (a, b) = TextFade.zipWithNext().first { (_, b) -> x <= b.first }
        return a.second + (b.second - a.second) * (x - a.first) / (b.first - a.first)
    }
}
