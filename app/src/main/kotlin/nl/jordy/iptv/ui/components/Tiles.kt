package nl.jordy.iptv.ui.components

import androidx.compose.ui.BiasAlignment
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import nl.jordy.iptv.ui.theme.BrandText
import nl.jordy.iptv.ui.theme.FocusLine
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Check
import nl.jordy.iptv.ui.theme.Rows
import nl.jordy.iptv.ui.theme.Background
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import nl.jordy.iptv.data.xtream.EpgEntry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import nl.jordy.iptv.data.settings.FilteredCategories
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import nl.jordy.iptv.ui.theme.Heart
import nl.jordy.iptv.ui.theme.Live
import nl.jordy.iptv.ui.theme.FocusFill
import nl.jordy.iptv.ui.theme.SurfaceColor
import nl.jordy.iptv.ui.theme.SurfaceRaised
import nl.jordy.iptv.ui.theme.RowSurface
import nl.jordy.iptv.ui.theme.TextPrimary
import nl.jordy.iptv.ui.theme.TextSecondary

internal val tileShape = RoundedCornerShape(10.dp)

/**
 * Focus is one thing at a time, and nothing grows (Jordy, 2026-12-30). Rows, chips and the rail: a
 * hairline, as thin as the buttons on a detail page, by [bar] with [outline]. Pictures and cards:
 * light, see [glowOnFocus], with [none] for their own border. What's chosen wears the look's colour in its icon and words, see
 * [choice]; a filled block next to the hairline was double again. Only filter chips are filled.
 */
object Focus {
    const val SCALE = 1.1f
    /** For a tile with [glowOnFocus]; without it a tv Card draws a thick border of its own. */
    val none: Border get() = Border.None

    @Composable
    fun outline(corner: Dp = 8.dp, /** A faint line without focus too. */ resting: Boolean = false) = ClickableSurfaceDefaults.border(
        border = if (resting) Border(BorderStroke(1.dp, TextPrimary.copy(alpha = 0.18f)), shape = RoundedCornerShape(corner)) else Border.None,
        focusedBorder = Border(BorderStroke(1.dp, FocusLine), shape = RoundedCornerShape(corner)))

    /** An item in a menu or list of which one is chosen. */
    @Composable
    fun choice(selected: Boolean) = bar(Color.Transparent, if (selected) BrandText else TextPrimary)

    @Composable
    fun bar(container: Color = RowSurface, content: Color = TextPrimary) = ClickableSurfaceDefaults.colors(
        containerColor = container,
        contentColor = content,
        focusedContainerColor = container,
        focusedContentColor = content,
        pressedContainerColor = FocusFill,
        pressedContentColor = TextPrimary,
    )
}

/**
 * Menu key = secondary action (favourite), alongside long-press on OK. Some remotes have no
 * menu key, so long-press must always work too.
 */
fun Modifier.onMenuKey(action: () -> Unit) = onPreviewKeyEvent {
    if (it.type == KeyEventType.KeyUp && it.key.nativeKeyCode == KeyEvent.KEYCODE_MENU) {
        action(); true
    } else false
}

/**
 * For the last item of a horizontal row: Right stays put instead of jumping to whatever is nearest
 * in another row (e.g. from the last season up to the Favoriet button). Left is untouched, so the
 * first item can still reach the navigation rail.
 */
fun Modifier.lastInRow(isLast: Boolean) = if (isLast) focusProperties { right = FocusRequester.Cancel } else this

/** 2:3 poster for films and series. The title shows through when the artwork is missing or broken. */
@Composable
fun PosterTile(
    title: String,
    imageUrl: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = Rows.posterWidth,
    favorite: Boolean = false,
    progress: Float? = null,
    /** A small note in the corner, such as "2 versies". */
    label: String? = null,
    /** Seen (a film played 70% or more): a check bottom right. */
    watched: Boolean = false,
) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.width(width).aspectRatio(2f / 3f).onMenuKey(onLongClick),
        shape = CardDefaults.shape(tileShape),
        scale = CardDefaults.scale(focusedScale = 1f),
        border = CardDefaults.border(focusedBorder = Focus.none),
        colors = CardDefaults.colors(containerColor = SurfaceColor),
    ) {
        Box(Modifier.fillMaxSize()) {
            // Fallback when there's no artwork (or it's broken): looks like a title card, not an error.
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
            if (imageUrl != null) {
                AsyncImage(model = imageUrl, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            // Top right, like the heart and next to it: one corner for what's yours about a title.
            if (favorite || watched) Row(Modifier.align(Alignment.TopEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (watched) WatchedBadge()
                if (favorite) FavoriteBadge()
            }
            if (label != null) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // Up to the heart and the check, which share the top edge.
                    modifier = Modifier.align(Alignment.TopStart).padding(5.dp).padding(end = (if (favorite) 24.dp else 0.dp) + (if (watched) 24.dp else 0.dp))
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** A channel row's height; the list in the player counts with it. */
val ChannelTileHeight = 48.dp

/**
 * A channel in a list: number, logo, name with what's on underneath, and at the end how long that still
 * takes. Fixed height on purpose: a row that grows on focus makes the whole list jump.
 */
@Composable
fun ChannelTile(
    name: String,
    logoUrl: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    number: Int? = null,
    now: EpgEntry? = null,
    /** The one that's playing: its name in the look's colour. */
    current: Boolean = false,
    /** Best picture quality ("4K", "FHD"…), see [bestQuality]. */
    quality: String? = null,
    catchup: Boolean = false,
    /** The row's own background; over the picture it's see-through, so only its box shades it. */
    container: Color = RowSurface,
) {
    val logo = ChannelLogos.of(name, logoUrl)
    var noLogo by remember(logo) { mutableStateOf(logo == null) }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().height(ChannelTileHeight).onMenuKey(onLongClick),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = Focus.bar(container),
        border = Focus.outline(),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (number != null) {
                Text("$number", style = MaterialTheme.typography.bodyMedium, color = TextSecondary, textAlign = TextAlign.End, modifier = Modifier.width(26.dp).padding(end = 4.dp))
            }
            Box(Modifier.padding(horizontal = 8.dp).size(width = 52.dp, height = 28.dp), contentAlignment = Alignment.Center) {
                if (noLogo) Text(name.take(2).uppercase(), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                else AsyncImage(model = logo, contentDescription = null, contentScale = ContentScale.Fit, onError = { noLogo = true }, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f).padding(start = 4.dp, end = 12.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = if (current) BrandText else TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (now != null) Text(now.title, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // Terugkijken: the programme can be watched from its start.
            if (catchup) androidx.tv.material3.Icon(Icons.Filled.History, contentDescription = "Terugkijken", tint = TextSecondary, modifier = Modifier.padding(end = 6.dp).size(18.dp))
            if (quality != null) TagLabel(quality)
            if (now != null) Column(Modifier.width(76.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val left = ((now.stop - System.currentTimeMillis() / 1000) / 60).coerceAtLeast(0)
                Text(if (left >= 60) "nog ${left / 60} u ${left % 60}" else "nog $left min", style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1)
                Box(Modifier.fillMaxWidth().height(2.dp).background(TextPrimary.copy(alpha = 0.15f))) {
                    Box(Modifier.fillMaxWidth(now.progress()).height(2.dp).background(Live))
                }
            }
        }
    }
}

/** The guide's pictures are upright: a wide cut from the middle takes the heads off. */
private val FACES = BiasAlignment(0f, -0.6f)

/**
 * A channel as a picture card, as wide as a poster: a picture of what's on with the logo small in the
 * corner. Without one the logo stands large on its own strongest colour.
 */
@Composable
fun ChannelCard(name: String, providerLogo: String?, line: String?, progress: Float?, onClick: () -> Unit, modifier: Modifier = Modifier, /** Of the programme, from the guide. */ imageUrl: String? = null, /** "Morgen 15:00", for a programme that isn't on yet. */ time: String? = null, favorite: Boolean = false, onLongClick: (() -> Unit)? = null) {
    val context = LocalContext.current
    val logoUrl = ChannelLogos.of(name, providerLogo)
    // Addresses that no longer work: the logo instead of the picture, the name instead of the logo.
    var noLogo by remember(logoUrl) { mutableStateOf(logoUrl == null) }
    var noPicture by remember(imageUrl) { mutableStateOf(imageUrl == null) }
    LaunchedEffect(logoUrl, noPicture) { if (noPicture && logoUrl != null) Accents.find(context, logoUrl) }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        // In a grid the column decides the width.
        modifier = modifier.width(124.dp).aspectRatio(16f / 9f).then(if (onLongClick != null) Modifier.onMenuKey(onLongClick) else Modifier),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = Focus.bar(SurfaceRaised),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (!noPicture) AsyncImage(model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop, alignment = FACES, onError = { noPicture = true }, modifier = Modifier.fillMaxSize())
            else logoUrl?.let { Accents[it] }?.takeIf { it.isSpecified }?.let { Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(it.copy(alpha = 0.65f), it.copy(alpha = 0.15f))))) }
            // Dark in the logo's corner and under the words, whatever the picture shows there.
            if (!noPicture) Box(Modifier.fillMaxSize().background(Brush.linearGradient(0f to Background.copy(alpha = 0.95f), 0.25f to Background.copy(alpha = 0.7f), 0.55f to Color.Transparent)))
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.6f).background(Brush.verticalGradient(listOf(Color.Transparent, Background.copy(alpha = 0.9f)))))
            when {
                noLogo -> Text(
                    name, style = if (noPicture) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge.copy(shadow = OverPicture), color = TextPrimary,
                    textAlign = if (noPicture) TextAlign.Center else TextAlign.Start, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = if (noPicture) Modifier.align(Alignment.TopCenter).padding(top = 18.dp, start = 8.dp, end = 8.dp) else Modifier.align(Alignment.TopStart).padding(8.dp),
                )
                else -> AsyncImage(
                    model = logoUrl, contentDescription = name, contentScale = ContentScale.Fit, onError = { noLogo = true },
                    modifier = if (noPicture) Modifier.align(Alignment.TopCenter).padding(top = 10.dp).height(32.dp).width(92.dp)
                    else Modifier.align(Alignment.TopStart).padding(6.dp).height(18.dp).widthIn(max = 44.dp),
                )
            }
            Text(
                buildAnnotatedString {
                    time?.let { withStyle(SpanStyle(color = Live, fontWeight = FontWeight.Medium)) { append("$it  ") } }
                    append(line ?: name.takeUnless { noLogo }.orEmpty())
                },
                style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
            )
            if (progress != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(2.dp).background(Live))
            if (favorite) androidx.tv.material3.Icon(Icons.Filled.Favorite, contentDescription = "Favoriet", tint = Heart, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(14.dp))
        }
    }
}

/** A quiet label for picture quality or a tag like "PPV", so it reads as a property, not a button. */
@Composable
fun TagLabel(text: String) {
    // Drawn like Material's HD / SD / 4K icons (letters in a block). Better is lighter, not a colour:
    // colours each mean one thing in BUIS (the look's for chosen and live, red heart), and most channels are
    // HD, so a coloured badge would tint whole lists. SD is only an outline.
    val shape = RoundedCornerShape(3.dp)
    val fill = when (text) {
        "4K", "8K" -> TextPrimary
        "SD" -> null
        else -> TextSecondary
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        color = if (fill == null) TextSecondary else Background,
        maxLines = 1,
        modifier = (if (fill == null) Modifier.border(1.dp, TextSecondary, shape) else Modifier.background(fill, shape))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

/** The best picture quality among a channel's labels, or null; "Multi" and the like aren't qualities. */
fun bestQuality(badges: List<String>): String? {
    val rank = listOf("8K", "UHD", "4K", "FHD", "HD", "SD")
    return badges.map { it.uppercase() }.filter { it in rank }.minByOrNull { rank.indexOf(it) }
        ?.let { if (it == "UHD") "4K" else it }
}

/**
 * The labels a category shows next to its name: its best quality, then tags like "PPV" or "Multi".
 * Frame rates stay out. Codecs stay in: "BEIN SPORTS" with HEVC and with RAW are different categories.
 */
fun categoryTags(badges: String): List<String> {
    val all = badges.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val technical = Regex("""\d+FPS|8K|UHD|4K|FHD|HD|SD""", RegexOption.IGNORE_CASE)
    return listOfNotNull(bestQuality(all)) + all.filterNot { technical.matches(it) }
}

/** How far the programme is, 0..1, at this moment. */
fun EpgEntry.progress(nowSec: Long = System.currentTimeMillis() / 1000): Float =
    if (stop <= start) 0f else ((nowSec - start).toFloat() / (stop - start)).coerceIn(0f, 1f)

/**
 * What's on [streamId] now and next, loaded once the row has settled on screen and refreshed
 * every minute, so titles roll over and progress bars move.
 */
@Composable
fun rememberNowAndNext(streamId: Int, load: suspend (Int) -> Pair<EpgEntry?, EpgEntry?>): Pair<EpgEntry?, EpgEntry?> {
    val value by produceState<Pair<EpgEntry?, EpgEntry?>>(null to null, streamId) {
        delay(150) // only for rows that stay on screen while scrolling
        while (true) {
            value = load(streamId)
            delay(60_000 - System.currentTimeMillis() % 60_000)
        }
    }
    return value
}

/** Plain focusable row for lists such as categories. */
@Composable
fun ListItemSurface(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    /** Multi-select lists: a check in front of picked items (and room for it in front of the others). */
    checked: Boolean? = null,
    /** Labels after the name ("PPV", "FHD"), see [categoryTags]. */
    tags: List<String> = emptyList(),
    /** At the end of the row: the arrow of a row that folds open. */
    trailing: ImageVector? = null,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().then(if (onLongClick != null) Modifier.onMenuKey(onLongClick) else Modifier),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = Focus.choice(selected),
        border = Focus.outline(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (checked != null) {
                Box(Modifier.padding(end = 10.dp).size(20.dp)) {
                    if (checked) androidx.tv.material3.Icon(Icons.Filled.Check, contentDescription = "Gekozen", modifier = Modifier.size(20.dp))
                }
            }
            Text(
                text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (selected) FontWeight.Medium else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            tags.forEach { Spacer(Modifier.width(8.dp)); TagLabel(it) }
            trailing?.let { androidx.tv.material3.Icon(it, contentDescription = null, tint = TextSecondary, modifier = Modifier.padding(start = 6.dp).size(20.dp)) }
        }
    }
}

@Composable
fun FavoriteBadge(modifier: Modifier = Modifier) {
    Box(modifier.size(28.dp).background(Heart, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        androidx.tv.material3.Icon(Icons.Filled.Favorite, contentDescription = "Favoriet", tint = nl.jordy.iptv.ui.theme.OnHeart, modifier = Modifier.size(16.dp))
    }
}

/**
 * "Gezien": a disc filled with the profile's accent and a dark check, the heart's size. Not white:
 * that vanished on light posters and looked like the focus.
 */
@Composable
fun WatchedBadge(modifier: Modifier = Modifier, size: Dp = 28.dp, iconSize: Dp = size * 0.65f) {
    Box(modifier.size(size).background(nl.jordy.iptv.ui.theme.Live, CircleShape), contentAlignment = Alignment.Center) {
        androidx.tv.material3.Icon(Icons.Filled.Check, contentDescription = "Gezien", tint = Color.Black.copy(alpha = 0.85f), modifier = Modifier.size(iconSize))
    }
}

/** The active profile's watched films, provided once at the top so every poster can show its check. */
val LocalWatchedFilms = androidx.compose.runtime.staticCompositionLocalOf { nl.jordy.iptv.data.repo.WatchedFilms() }

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, thickness: Dp = 5.dp) {
    Box(modifier.fillMaxWidth().height(thickness).background(SurfaceRaised)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(thickness).background(Live))
    }
}

/** Last entry of a category list: switches the country filter off for this visit, or back on. */
fun LazyListScope.filterToggle(filter: FilteredCategories?, onToggle: () -> Unit) {
    val f = filter ?: return
    if (f.hidden == 0 && !f.showingAll) return
    item(key = "filter-toggle") {
        ListItemSurface(
            text = if (f.showingAll) "Alleen voorkeurslanden" else "Alle landen tonen (${f.hidden} meer)",
            selected = false,
            onClick = onToggle,
        )
    }
}
