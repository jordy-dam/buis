package nl.jordy.iptv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.jordy.iptv.data.repo.MoreLikeThis
import nl.jordy.iptv.data.repo.Taste
import nl.jordy.iptv.data.xtream.MovieInfo
import nl.jordy.iptv.ui.components.Accents
import nl.jordy.iptv.ui.components.LocalWatchedFilms
import nl.jordy.iptv.ui.components.WatchedBadge

/**
 * "Meer zoals deze" as cards: the film playing first, then the other parts of its series, then films like
 * it (see [MoreLikeThis]). [films] may grow while it's open. [details] has the wide picture and the story.
 */
@Composable
internal fun FilmCarousel(
    films: List<MoreLikeThis.Match>,
    focus: FocusRequester,
    details: suspend (Int) -> MovieInfo?,
    onPick: (Taste.Film) -> Unit,
) {
    val watched = LocalWatchedFilms.current
    val known = remember { mutableStateMapOf<Int, MovieInfo>() }
    fun title(i: Int) = films[i].film.let { Taste.displayTitle(it.title, it.year) }
    fun kind(i: Int) = when {
        i == 0 -> "Je kijkt nu"
        films[i].part -> "Uit deze reeks"
        else -> "Lijkt hierop"
    }
    CardCarousel(
        count = films.size,
        start = 0,
        round = false,
        focus = focus,
        description = { i -> "${title(i)}, ${kind(i)}" },
        onPick = { i -> onPick(films[i].film) },
        heading = { i ->
            val f = films[i].film
            val facts = listOfNotNull(f.year?.toString(), f.genres.take(2).joinToString(", ").ifEmpty { null }, Taste.ratingLabel(f.rating)).joinToString("  ·  ")
            CarouselHeading("Meer zoals deze", facts.ifEmpty { null }, title(i), known[f.streamId]?.plot)
        },
    ) { i, at ->
        val f = films[i].film
        LaunchedEffect(f.streamId) {
            if (f.streamId in known) return@LaunchedEffect
            // A question to the provider per film: not for cards a held arrow only runs past.
            delay(250)
            details(f.streamId)?.let { known[f.streamId] = it }
        }
        val wide = known[f.streamId]?.backdropUrl
        var noWide by remember(wide) { mutableStateOf(wide == null) }
        var noPoster by remember(f.posterUrl) { mutableStateOf(f.posterUrl == null) }
        CarouselCard(at, light = if (!noWide) wide else f.posterUrl.takeUnless { noPoster }) {
            if (!noWide) AsyncImage(model = wide, contentDescription = null, contentScale = ContentScale.Crop, onError = { noWide = true }, modifier = Modifier.fillMaxSize())
            else if (!noPoster) {
                // A poster is upright: whole at the side, on its own colour, instead of a strip from its middle.
                f.posterUrl?.let { Accents[it] }?.takeIf { it.isSpecified }?.let { Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(it.copy(alpha = 0.65f), it.copy(alpha = 0.15f))))) }
                AsyncImage(model = f.posterUrl, contentDescription = null, contentScale = ContentScale.Crop, onError = { noPoster = true }, modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().aspectRatio(2f / 3f))
            }
            CardShade()
            if (watched.has(f.streamId, f.key)) WatchedBadge(Modifier.align(Alignment.TopEnd).padding(14.dp))
            CardWords(label = kind(i), title = title(i), side = f.durationSecs?.takeIf { it >= 60 }?.let { "${it / 60} min" }, below = null, progress = null)
        }
    }
}
