package nl.jordy.iptv.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import nl.jordy.iptv.data.db.EpisodeEntity
import nl.jordy.iptv.data.db.PlaybackPositionEntity
import nl.jordy.iptv.player.Autoplay
import nl.jordy.iptv.ui.components.LocalWatchedFilms
import nl.jordy.iptv.ui.components.WatchedBadge
import nl.jordy.iptv.ui.components.progress
import nl.jordy.iptv.ui.theme.TextSecondary

/**
 * A series' episodes as cards, starting on the one playing: Left/Right through all of them, on into the
 * next season but not round (a story has a beginning and an end), Up/Down a season at a time.
 */
@Composable
internal fun EpisodeCarousel(
    series: String,
    episodes: List<EpisodeEntity>,
    current: Int,
    positions: Map<Int, PlaybackPositionEntity>,
    focus: FocusRequester,
    onPick: (Int) -> Unit,
) {
    val watched = LocalWatchedFilms.current
    CardCarousel(
        count = episodes.size,
        start = current,
        round = false,
        focus = focus,
        description = { i -> "${Autoplay.code(episodes[i])}, ${episodes[i].title}" },
        onPick = onPick,
        heading = { i -> episodes[i].let { CarouselHeading("Seizoen ${it.season}", series, it.title, it.plot) } },
        vertical = { from, down -> seasonJump(episodes, from, down, current) },
        footer = { i ->
            // Where Up and Down go, each only when there is such a season.
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                seasonJump(episodes, i, false, current)?.let { SeasonHint(Icons.Filled.KeyboardArrowUp, "Omhoog", episodes[it].season) }
                seasonJump(episodes, i, true, current)?.let { SeasonHint(Icons.Filled.KeyboardArrowDown, "Omlaag", episodes[it].season) }
            }
        },
    ) { i, at ->
        val e = episodes[i]
        val position = positions[e.episodeId]?.takeIf { it.durationMs > 0 }
        var noPicture by remember(e.imageUrl) { mutableStateOf(e.imageUrl == null) }
        CarouselCard(at, light = e.imageUrl.takeUnless { noPicture }) {
            if (noPicture) Text("${e.number}", style = MaterialTheme.typography.displayMedium, color = TextSecondary, modifier = Modifier.align(BiasAlignment(0f, -0.3f)))
            else AsyncImage(model = e.imageUrl, contentDescription = null, contentScale = ContentScale.Crop, onError = { noPicture = true }, modifier = Modifier.fillMaxSize())
            CardShade()
            if (watched.hasEpisode(e.episodeId)) WatchedBadge(Modifier.align(Alignment.TopEnd).padding(14.dp))
            CardWords(
                label = listOfNotNull(Autoplay.code(e), "Je kijkt nu".takeIf { i == current }).joinToString("  ·  "),
                title = e.title,
                side = e.durationSecs?.takeIf { it >= 60 }?.let { "${it / 60} min" },
                below = null,
                progress = position?.let { it.positionMs.toFloat() / it.durationMs },
            )
        }
    }
}

@Composable
private fun SeasonHint(icon: ImageVector, key: String, season: Int) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, contentDescription = key, tint = TextSecondary, modifier = Modifier.size(26.dp))
    Text("Seizoen $season", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
}

/**
 * Where a season up or down lands: on its first episode, or on the one playing ([current]) when that's
 * its season, so going back finds it. Null when there is no such season. [episodes] in order.
 */
internal fun seasonJump(episodes: List<EpisodeEntity>, from: Int, down: Boolean, current: Int): Int? {
    val seasons = episodes.map { it.season }.distinct()
    val season = seasons.getOrNull(seasons.indexOf(episodes[from].season) + if (down) 1 else -1) ?: return null
    return if (episodes.getOrNull(current)?.season == season) current else episodes.indexOfFirst { it.season == season }
}
