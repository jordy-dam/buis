package nl.jordy.iptv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay

/** Looks up the poster of a film the provider's list has none for; provided once at the top, for every row and grid. */
val LocalPosterLookup = staticCompositionLocalOf<suspend (streamId: Int) -> String?> { { null } }

/** [url], or for a film without one (its [streamId], null for a series) the poster from its details, a moment later. */
@Composable
fun rememberPoster(streamId: Int?, url: String?): String? {
    val lookup = LocalPosterLookup.current
    val poster by produceState(url, streamId, url) {
        value = url
        if (url == null && streamId != null) {
            delay(300) // not for what only scrolls by
            value = lookup(streamId)
        }
    }
    return poster
}
