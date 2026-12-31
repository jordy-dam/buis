package nl.jordy.iptv.ui.player

import android.view.KeyEvent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyPress
import nl.jordy.iptv.data.db.EpisodeEntity
import nl.jordy.iptv.ui.theme.IptvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A wrong step here starts the wrong episode, and with it a spoiler. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class EpisodeCarouselTest {

    @get:Rule val compose = createComposeRule()

    /** Seasons 1, 2 and 4 of ten episodes: providers skip seasons. Index 0-9, 10-19, 20-29. */
    private val episodes = listOf(1, 2, 4).flatMap { s -> (1..10).map { n -> EpisodeEntity(s * 100 + n, 7, s, n, "S$s A$n", "mkv", null, null, null) } }
    private val picked = mutableListOf<Int>()

    private fun open(current: Int) {
        val focus = FocusRequester()
        compose.setContent { IptvTheme { EpisodeCarousel("Serie", episodes, current, emptyMap(), focus) { picked += it } } }
        compose.runOnIdle { focus.requestFocus() }
    }

    private fun press(vararg codes: Int) = codes.forEach { code ->
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            compose.onRoot().performKeyPress(androidx.compose.ui.input.key.KeyEvent(KeyEvent(0, 0, action, code, 0)))
            compose.waitForIdle()
        }
    }

    @Test
    fun `right of a season's last episode is the next season's first`() {
        open(current = 9)
        press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(10), picked)
    }

    @Test
    fun `it stops at the first and the last episode instead of going round`() {
        open(current = 0)
        press(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        repeat(12) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(0, 29), picked)
    }

    @Test
    fun `down opens the next season at its start, up again finds the episode playing`() {
        open(current = 4)
        press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(10, 4), picked)
    }

    @Test
    fun `a season the provider skipped is stepped over, and past the ends there is none`() {
        assertEquals(20, seasonJump(episodes, from = 15, down = true, current = 0))
        assertNull(seasonJump(episodes, from = 25, down = true, current = 0))
        assertNull(seasonJump(episodes, from = 3, down = false, current = 0))
    }

    @Test
    fun `at the ends no cards show that aren't there`() {
        assertEquals(0..2, carouselSlots(0, 30, round = false))
        assertEquals(27..29, carouselSlots(29, 30, round = false))
        assertEquals(0..0, carouselSlots(0, 1, round = false))
    }
}
