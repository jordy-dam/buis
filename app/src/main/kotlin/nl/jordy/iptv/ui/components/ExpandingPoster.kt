package nl.jordy.iptv.ui.components

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.aspectRatio
import nl.jordy.iptv.data.repo.Taste
import nl.jordy.iptv.ui.theme.SurfaceColor
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import nl.jordy.iptv.ui.theme.TextPrimary
import nl.jordy.iptv.ui.theme.TextSecondary

/** What a widened poster tile says. No video preview: that would take one of the few connections. */
data class PosterDetails(
    val title: String,
    val facts: String,
    val plot: String,
    /** A line of its own above the plot: how much is left, or why it is suggested. */
    val note: String? = null,
)

/** Null without a plot: then the tile stays a poster. */
fun posterDetails(title: String, facts: String, plot: String?) =
    plot?.trim()?.ifEmpty { null }?.let { PosterDetails(title, facts, it) }

/** "2000 · ★ 6,4 · Actie", from whatever is known. */
fun posterFacts(year: Int?, rating: Double?, genre: String?) = listOfNotNull(
    year?.takeIf { it > 0 }?.toString(),
    Taste.ratingLabel(rating),
    genre?.split(',', '/', '|')?.first()?.trim()?.ifEmpty { null },
).joinToString(" · ")

private val PANEL = 230.dp
private const val DWELL_MS = 600L
private const val ANIM_MS = 200
/** Between the posters of a grid. */
val GridGap = 12.dp
private const val GRID_ALPHA = 0.88f

internal class Expanding(val open: Boolean, val modifier: Modifier, private val details: PosterDetails?, private val cardWidth: Dp) {
    /** Right of the poster; at its full width from the start, so text never rewraps while the card grows. */
    @Composable
    fun Panel(posterWidth: Dp) {
        val d = details ?: return
        if (cardWidth <= posterWidth) return
        PanelText(d, Modifier.padding(start = posterWidth).wrapContentWidth(Alignment.Start, unbounded = true))
    }
}

@Composable
private fun PanelText(d: PosterDetails, modifier: Modifier, width: Dp = PANEL) {
    var titleLines by remember(d) { mutableIntStateOf(1) }
    Column(
        modifier.width(width).fillMaxHeight().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            d.title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { titleLines = it.lineCount },
        )
        if (d.facts.isNotEmpty()) {
            Text(d.facts, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        d.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        // A two-line title or a note costs a line of plot: the card keeps the poster's height.
        Text(d.plot, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 4 - (if (titleLines > 1) 1 else 0) - (if (d.note != null) 1 else 0), overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A poster in a grid. Columns can't make room, so the panel lies over the neighbours; the card itself
 * keeps its size, so the arrow keys still go to the poster next to it. Less see-through than in a row,
 * as there are posters behind the text. [panelLeft] for the last columns, where the right has no room.
 */
@Composable
fun GridPosterTile(
    title: String,
    imageUrl: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    width: Dp,
    panelLeft: Boolean,
    details: suspend () -> PosterDetails?,
    modifier: Modifier = Modifier,
    favorite: Boolean = false,
    progress: Float? = null,
    label: String? = null,
    watched: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<PosterDetails?>(null) }
    LaunchedEffect(focused) {
        open = false
        if (!focused) return@LaunchedEffect
        delay(DWELL_MS)
        shown = details()
        open = shown != null
    }
    // Exactly the two posters next to it, gaps included, so no strip of a neighbour sticks out.
    var cell by remember { mutableStateOf(width) }
    val full = (cell + GridGap) * 2
    val density = LocalDensity.current
    val panel by animateDpAsState(if (open && focused) full else 0.dp, tween(ANIM_MS), label = "gridPanel")
    val wide = panel > 0.dp
    // The grid decides the poster's width, so the frame is measured from that.
    val frame = Modifier.layout { measurable, c ->
        val extra = panel.roundToPx()
        val p = measurable.measure(Constraints.fixed(c.maxWidth + extra, c.maxHeight))
        layout(c.maxWidth, c.maxHeight) { p.place(if (panelLeft) -extra else 0, 0) }
    }
    Box(Modifier.zIndex(if (focused || wide) 1f else 0f).width(width).aspectRatio(2f / 3f).onSizeChanged { cell = with(density) { it.width.toDp() } }, propagateMinConstraints = true) {
        if (wide) Box(frame.clip(tileShape).background(SurfaceColor.copy(alpha = GRID_ALPHA))) {
            // At the far edge: the text slides out from behind the poster as the card grows.
            shown?.let { PanelText(it, Modifier.align(if (panelLeft) Alignment.TopStart else Alignment.TopEnd), full) }
        }
        PosterTile(
            title, imageUrl, onClick, onLongClick, modifier.onFocusChanged { focused = it.isFocused }, width,
            favorite = favorite, progress = progress, label = label, watched = watched, framed = wide,
        )
        // Above the poster, which tv-material lifts while it has focus.
        if (wide) Box(Modifier.zIndex(2f).then(frame).border(Focus.border.border, tileShape))
    }
}

/** Null without [load]: a plain poster. [load] runs only after the tile has kept focus for a while. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberExpanding(width: Dp, load: (suspend () -> PosterDetails?)?): Expanding? {
    if (load == null) return null
    var focused by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<PosterDetails?>(null) }
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) {
        ready = false
        if (!focused) return@LaunchedEffect
        delay(DWELL_MS)
        details = load()
        ready = details != null
    }
    val open = focused && ready
    // Once widths have settled: the wide card must be in the row, and a neighbour closing may have shifted us.
    LaunchedEffect(focused, open) {
        if (!focused) return@LaunchedEffect
        delay(ANIM_MS + 20L)
        inView.bringIntoView()
    }
    val cardWidth by animateDpAsState(if (open) width + PANEL else width, tween(ANIM_MS), label = "posterWidth")
    val modifier = Modifier.onFocusChanged { focused = it.isFocused }.bringIntoViewRequester(inView).width(cardWidth).height(width * 1.5f)
    return Expanding(open, modifier, details, cardWidth)
}
