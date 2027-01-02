package nl.jordy.iptv.ui.detail

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.tv.material3.Text
import nl.jordy.iptv.ui.theme.IptvTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Person of Interest, 2027-01-01: "5 seizoenen" wrapped per letter and pushed the episodes off the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class DetailScaffoldTest {

    @get:Rule val compose = createComposeRule()

    @Test
    fun `two services and long genres leave the seasons whole and on one line`() {
        compose.setContent {
            IptvTheme {
                DetailScaffold(
                    title = "Person of Interest", posterUrl = null, backdropUrl = null,
                    facts = facts(2011, 8.0, "Drama / Action & Adventure / Misdaad / Sci-Fi & Fantasy / Thriller", null) + "5 seizoenen",
                    services = listOf("HBO Max", "Netflix"), plot = "Plot", actions = { Text("Afspelen") }, below = { Text("Seizoen 1") }, quality = "720p",
                )
            }
        }
        val seasons = compose.onNodeWithText("5 seizoenen").getUnclippedBoundsInRoot()
        assertTrue("$seasons", seasons.height < 30.dp && seasons.width > 60.dp && seasons.right <= 960.dp)
        assertTrue(compose.onNodeWithText("Afspelen").getUnclippedBoundsInRoot().bottom < 260.dp)
    }
}
