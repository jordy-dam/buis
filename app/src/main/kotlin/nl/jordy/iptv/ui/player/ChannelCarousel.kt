package nl.jordy.iptv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import nl.jordy.iptv.data.db.LiveChannelEntity
import nl.jordy.iptv.data.xtream.EpgEntry
import nl.jordy.iptv.ui.components.Accents
import nl.jordy.iptv.ui.components.ChannelLogos
import nl.jordy.iptv.ui.components.OverPicture
import nl.jordy.iptv.ui.components.progress
import nl.jordy.iptv.ui.components.rememberNowAndNext
import nl.jordy.iptv.ui.theme.Background
import nl.jordy.iptv.ui.theme.Heart
import nl.jordy.iptv.ui.theme.TextPrimary

/**
 * The channels Up/Down zap through as cards, starting on the one playing, with what's on in words above
 * them. Left/Right go round like zapping, OK tunes in.
 */
@Composable
internal fun ChannelCarousel(
    channels: List<LiveChannelEntity>,
    current: Int,
    favorites: Set<Int>,
    focus: FocusRequester,
    load: suspend (Int) -> Pair<EpgEntry?, EpgEntry?>,
    onPick: (Int) -> Unit,
) {
    val programmes = remember { mutableStateMapOf<Int, Pair<EpgEntry?, EpgEntry?>>() }
    fun now(i: Int) = programmes[channels[i].streamId]?.first
    CardCarousel(
        count = channels.size,
        start = current,
        round = true,
        focus = focus,
        description = { i -> listOfNotNull(channels[i].name, now(i)?.title).joinToString(", ") },
        onPick = onPick,
        heading = { i ->
            val now = now(i)
            // Without a programme the name is the large line; twice would be noise.
            CarouselHeading("${i + 1}", channels[i].name.takeIf { now != null }, now?.title ?: channels[i].name, now?.description)
        },
    ) { i, at ->
        val c = channels[i]
        val programme = rememberNowAndNext(c.streamId, load)
        LaunchedEffect(programme) { if (programme.first != null || programme.second != null) programmes[c.streamId] = programme }
        ChannelCarouselCard(c, i + 1, programme.first, programme.second, playing = i == current, favorite = c.streamId in favorites, at)
    }
}

/** The guide's pictures are upright: a wide cut from the middle takes the heads off. */
private val FACES = BiasAlignment(0f, -0.6f)

private val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

@Composable
private fun ChannelCarouselCard(channel: LiveChannelEntity, number: Int, now: EpgEntry?, next: EpgEntry?, playing: Boolean, favorite: Boolean, at: CarouselPlace) {
    val logo = ChannelLogos.of(channel.name, channel.logoUrl)
    val picture = now?.imageUrl
    // Addresses that no longer work: the logo instead of the picture, the name instead of the logo.
    var noLogo by remember(logo) { mutableStateOf(logo == null) }
    var noPicture by remember(picture) { mutableStateOf(picture == null) }
    CarouselCard(at, light = if (noPicture) logo else picture) {
        if (!noPicture) AsyncImage(model = picture, contentDescription = null, contentScale = ContentScale.Crop, alignment = FACES, onError = { noPicture = true }, modifier = Modifier.fillMaxSize())
        else {
            logo?.let { Accents[it] }?.takeIf { it.isSpecified }?.let { Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(it.copy(alpha = 0.65f), it.copy(alpha = 0.15f))))) }
            if (noLogo) Text(channel.name, style = MaterialTheme.typography.headlineMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(BiasAlignment(0f, -0.25f)).padding(horizontal = 24.dp))
            else AsyncImage(model = logo, contentDescription = null, contentScale = ContentScale.Fit, onError = { noLogo = true }, modifier = Modifier.align(BiasAlignment(0f, -0.3f)).size(170.dp, 72.dp))
        }
        // Dark in the logo's corner and under the words, whatever the picture shows there.
        if (!noPicture) Box(Modifier.fillMaxSize().background(Brush.linearGradient(0f to Background.copy(alpha = 0.9f), 0.2f to Background.copy(alpha = 0.6f), 0.45f to Color.Transparent)))
        CardShade()

        if (!noPicture) {
            if (noLogo) Text(channel.name, style = MaterialTheme.typography.titleMedium.copy(shadow = OverPicture), color = TextPrimary, maxLines = 1, modifier = Modifier.align(Alignment.TopStart).padding(16.dp))
            else AsyncImage(model = logo, contentDescription = null, contentScale = ContentScale.Fit, alignment = Alignment.TopStart, onError = { noLogo = true }, modifier = Modifier.align(Alignment.TopStart).padding(16.dp).height(30.dp).widthIn(max = 80.dp))
        }
        if (favorite) Icon(Icons.Filled.Favorite, contentDescription = "Favoriet", tint = Heart, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).size(20.dp))

        CardWords(
            label = listOfNotNull("$number", channel.name, "Je kijkt nu".takeIf { playing }).joinToString("  ·  "),
            title = now?.title ?: "Geen programma-informatie",
            side = now?.let { "${time(it.start)} – ${time(it.stop)}" },
            below = next?.let { "Straks: ${it.title}" },
            progress = now?.progress(),
            known = now != null,
        )
    }
}

private fun time(seconds: Long) = clock.format(Instant.ofEpochSecond(seconds))
