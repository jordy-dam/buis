package nl.jordy.iptv.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyPress
import nl.jordy.iptv.ui.theme.IptvTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** In the player play has the focus: a long OK must open the cards there and not pause as well. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class HoldOkTest {

    @get:Rule val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private var enabled = true

    private fun open() {
        val focus = FocusRequester()
        compose.setContent {
            IptvTheme {
                Box(Modifier.onHoldOk({ enabled }) { did += "cards" }) {
                    PrimaryButton("Pauze", { did += "pause" }, Modifier.focusRequester(focus))
                }
            }
        }
        compose.runOnIdle { focus.requestFocus() }
    }

    private fun ok(action: Int, repeat: Int = 0) {
        compose.onRoot().performKeyPress(androidx.compose.ui.input.key.KeyEvent(KeyEvent(0, 0, action, KeyEvent.KEYCODE_DPAD_CENTER, repeat)))
        compose.waitForIdle()
    }

    private fun hold() {
        ok(KeyEvent.ACTION_DOWN)
        for (i in 1..5) ok(KeyEvent.ACTION_DOWN, i)
        ok(KeyEvent.ACTION_UP)
    }

    private fun press() { ok(KeyEvent.ACTION_DOWN); ok(KeyEvent.ACTION_UP) }

    @Test
    fun `a long OK on the pause button opens the cards once and does not pause`() {
        open()
        hold()
        assertEquals(listOf("cards"), did)
    }

    @Test
    fun `a short OK still presses the button, also right after a long one`() {
        open()
        press()
        hold()
        press()
        assertEquals(listOf("pause", "cards", "pause"), did)
    }

    @Test
    fun `an OK already down when the cards became possible does not open them`() {
        enabled = false
        open()
        ok(KeyEvent.ACTION_DOWN)
        enabled = true
        ok(KeyEvent.ACTION_DOWN, 1)
        ok(KeyEvent.ACTION_UP)
        assertEquals(listOf("pause"), did)
    }
}
