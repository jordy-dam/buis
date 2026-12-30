package nl.jordy.iptv.ui.components

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** One series in four has no wide picture that works; its poster stands there instead of a vague colour. */
class SpotlightPosterTest {
    @Test
    fun `a title without a wide picture shows its poster`() =
        assertEquals("poster", Spotlight("a", "A", ambientUrl = "poster").poster)

    @Test
    fun `the poster waits until the provider has answered, also when it had nothing`() = runBlocking {
        val asking = Spotlight("a", "A", ambientUrl = "poster", more = { it })
        assertNull(asking.poster)
        assertEquals("poster", asking.complete().poster)
    }

    @Test
    fun `a channel logo is never blown up`() =
        assertNull(Spotlight("a", "A", ambientUrl = "logo", logo = true).poster)
}
