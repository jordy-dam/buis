package nl.jordy.iptv.ui.player

import android.view.KeyEvent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyPress
import nl.jordy.iptv.data.db.LiveChannelEntity
import nl.jordy.iptv.ui.theme.IptvTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The remote has four keys here; each must do the one thing the viewer expects, and the OK that opened it nothing. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class ChannelCarouselTest {

    @get:Rule val compose = createComposeRule()

    private val picked = mutableListOf<Int>()

    private fun open(count: Int, current: Int) {
        val focus = FocusRequester()
        compose.setContent {
            IptvTheme {
                ChannelCarousel(
                    channels = List(count) { LiveChannelEntity("1", it, "Zender $it", null, null, it, 1) },
                    current = current, favorites = emptySet(), focus = focus, load = { null to null }, onPick = { picked += it },
                )
            }
        }
        compose.runOnIdle { focus.requestFocus() }
    }

    private fun key(action: Int, code: Int, repeat: Int = 0) {
        compose.onRoot().performKeyPress(androidx.compose.ui.input.key.KeyEvent(KeyEvent(0, 0, action, code, repeat)))
        compose.waitForIdle()
    }

    private fun press(code: Int) { key(KeyEvent.ACTION_DOWN, code); key(KeyEvent.ACTION_UP, code) }

    @Test
    fun `OK tunes in to the channel the arrows stopped on`() {
        open(count = 9, current = 3)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(4), picked)
    }

    @Test
    fun `left of the first channel is the last, like zapping`() {
        open(count = 9, current = 0)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(8), picked)
    }

    @Test
    fun `the held OK that opened it picks nothing`() {
        open(count = 9, current = 3)
        key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, repeat = 5)
        key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(emptyList<Int>(), picked)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(3), picked)
    }

    @Test
    fun `no channel shows twice, however few there are`() {
        for (count in 0..12) for (center in -3..3) {
            val shown = carouselSlots(center, count).map { it.mod(count) }
            assertEquals("$count channels around $center", shown.distinct(), shown)
            assertEquals(minOf(count, 5), shown.size)
        }
    }
}
