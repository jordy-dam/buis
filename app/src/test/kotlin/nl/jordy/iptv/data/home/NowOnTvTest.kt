package nl.jordy.iptv.data.home

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class NowOnTvTest {
    private val sent = mutableListOf<Pair<String, String?>>()
    private var broken = false

    private fun TestScope.reporter() = NowOnTvReporter(
        { _, state, attributes -> if (broken) error("HA is weg"); sent += state to attributes["media_title"] },
        "sensor.buis_tv", "Tv", backgroundScope,
    )

    @Test
    fun `the id follows the tv's name the way HA writes it, the dashboard looks for exactly this`() {
        assertEquals("sensor.buis_woonkamer_tv", NowOnTvReporter.entityId("Woonkamer TV"))
        assertEquals("sensor.buis_tv_in_slaapkamer", NowOnTvReporter.entityId("Tv in Slaapkamer"))
        assertEquals("sensor.buis_yasper_s_kamer_tv", NowOnTvReporter.entityId("Yasper's Kamer TV"))
        assertEquals("sensor.buis_tv", NowOnTvReporter.entityId("📺"))
    }

    @Test
    fun `channel and programme together, the channel alone without a guide`() {
        assertEquals("NPO 1 · Journaal", NowOnTvReporter.title("NPO 1", "Journaal"))
        assertEquals("NPO 1", NowOnTvReporter.title("NPO 1", null))
        assertNull(NowOnTvReporter.title(" ", ""))
    }

    @Test
    fun `an adult title wipes the one before it instead of leaving it up`() = runTest {
        val r = reporter()
        r.show(this, "NPO 1", playing = true); runCurrent()
        r.show(this, null, playing = true); runCurrent()
        assertEquals(listOf("playing" to "NPO 1", "idle" to null), sent)
    }

    @Test
    fun `an old player closing doesn't wipe what the new one shows`() = runTest {
        val r = reporter()
        val old = Any(); val new = Any()
        r.show(old, "NPO 1", playing = true); runCurrent()
        r.show(new, "Film", playing = true); runCurrent()
        r.clear(old); r.appShown(); runCurrent()
        assertEquals("playing" to "Film", sent.last())
        r.clear(new); runCurrent()
        assertEquals("idle" to null, sent.last())
    }

    @Test
    fun `after HA was away the same title is sent again`() = runTest {
        val r = reporter()
        broken = true
        r.show(this, "Film", playing = true); runCurrent()
        broken = false
        r.show(this, "Film", playing = true); runCurrent()
        assertEquals(listOf<Pair<String, String?>>("playing" to "Film"), sent)
    }
}
