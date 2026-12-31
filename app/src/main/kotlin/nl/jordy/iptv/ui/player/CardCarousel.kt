package nl.jordy.iptv.ui.player

import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.delay
import nl.jordy.iptv.ui.components.Accents
import nl.jordy.iptv.ui.components.glow
import nl.jordy.iptv.ui.components.ignoreHeldKey
import nl.jordy.iptv.ui.components.progress
import nl.jordy.iptv.ui.theme.Background
import nl.jordy.iptv.ui.theme.BrandText
import nl.jordy.iptv.ui.theme.Live
import nl.jordy.iptv.ui.theme.SafeArea
import nl.jordy.iptv.ui.theme.SurfaceRaised
import nl.jordy.iptv.ui.theme.TextPrimary
import nl.jordy.iptv.ui.theme.TextSecondary

private val CardWidth = 400.dp
private val CardHeight = 225.dp
private val CardCorner = 16.dp
/** The cards sit below the middle, so the words above them have room. */
private val CardsDown = 72.dp

/** How many cards show on each side; the last one is mostly off the screen. */
private const val REACH = 2
/** From here on a jump skips the cards between; a held arrow runs a few behind and must not. */
private const val FAR = 8

/** Per step away from the middle: how far a card moves (dp), its size and how dark it gets. */
private val SHIFT = floatArrayOf(0f, 300f, 490f, 620f)
private val SCALE = floatArrayOf(1f, 0.74f, 0.54f, 0.4f)
private val DIM = floatArrayOf(0f, 0.5f, 0.7f, 1f)

/** Between two steps, in proportion: a card on its way is between their places. */
private fun FloatArray.at(distance: Float): Float {
    val d = distance.coerceIn(0f, lastIndex.toFloat())
    val i = d.toInt().coerceAtMost(lastIndex - 1)
    return this[i] + (this[i + 1] - this[i]) * (d - i)
}

/**
 * The places to draw around [center]. In a row that goes [round], places run on endlessly and card = place
 * mod [count]; with few cards there are fewer places, as none may show twice. Else it stops at both ends.
 */
internal fun carouselSlots(center: Int, count: Int, round: Boolean = true): IntRange = when {
    count <= 0 -> IntRange.EMPTY
    round -> center - minOf(REACH, (count - 1) / 2)..center + minOf(REACH, count / 2)
    else -> maxOf(0, center - REACH)..minOf(count - 1, center + REACH)
}

/** One card's place in the row, for [CarouselCard]. [distance] is read while drawing only: a moving card costs no recomposition. */
internal class CarouselPlace(val chosen: Boolean, val distance: () -> Float, val modifier: Modifier)

/**
 * Cards over the dimmed picture, the chosen one large in the middle with [heading] in words above it. It
 * starts on [start]; Left/Right move, OK picks, Back is the player's. Up and Down go where [vertical]
 * says, or nowhere. Focus stays on the whole: the cards move under it, so a held arrow never waits for a
 * card to exist.
 */
@Composable
internal fun CardCarousel(
    count: Int,
    start: Int,
    round: Boolean,
    focus: FocusRequester,
    description: (Int) -> String,
    onPick: (Int) -> Unit,
    heading: @Composable ColumnScope.(Int) -> Unit,
    vertical: (from: Int, down: Boolean) -> Int? = { _, _ -> null },
    footer: @Composable BoxScope.(Int) -> Unit = {},
    card: @Composable (Int, CarouselPlace) -> Unit,
) {
    if (count <= 0) return
    val first = remember { start.coerceIn(0, count - 1) }
    var chosen by remember { mutableIntStateOf(first) }
    val place = remember { Animatable(first.toFloat()) }
    LaunchedEffect(chosen) {
        // A jump far away (another season) comes in from just beside it, not past every card between.
        val away = chosen - place.value
        if (abs(away) > FAR) place.snapTo(chosen - REACH * sign(away))
        place.animateTo(chosen.toFloat(), spring(stiffness = Spring.StiffnessMediumLow))
    }
    val center by remember { derivedStateOf { place.value.roundToInt() } }
    val index = chosen.mod(count)
    fun move(to: Int) { chosen = if (round) to else to.coerceIn(0, count - 1) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.65f))))
            // The OK that opened it is still held: its repeats and release must not pick at once.
            .ignoreHeldKey()
            .focusRequester(focus)
            .onKeyEvent { e ->
                val down = e.type == KeyEventType.KeyDown
                val fresh = down && e.nativeKeyEvent.repeatCount == 0
                when (val code = e.key.nativeKeyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { if (down) move(chosen - 1); true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) move(chosen + 1); true }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (fresh) vertical(chosen.mod(count), code == KeyEvent.KEYCODE_DPAD_DOWN)?.let(::move)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { if (fresh) onPick(chosen.mod(count)); true }
                    else -> false
                }
            }
            .semantics { contentDescription = description(index) }
            .focusable(),
    ) {
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = SafeArea).width(720.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
        ) { heading(index) }
        for (slot in carouselSlots(center, count, round)) key(slot) {
            card(
                slot.mod(count),
                CarouselPlace(slot == chosen, { slot - place.value }, Modifier.align(Alignment.Center).offset(y = CardsDown).zIndex(-abs(slot - center).toFloat())),
            )
        }
        footer(index)
    }
}

/** The heading's lines, the same over every row of cards: a small line, the title and up to two lines about it. */
@Composable
internal fun CarouselHeading(code: String, name: String?, title: String, about: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(code, style = MaterialTheme.typography.titleMedium, color = Live)
        if (name != null) Text(name, style = MaterialTheme.typography.titleMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text(title, style = MaterialTheme.typography.headlineMedium, color = TextPrimary, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (!about.isNullOrBlank()) Text(about, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** The card itself: its size and place, the light around the chosen one in the colour of [light], and its [content]. */
@Composable
internal fun CarouselCard(at: CarouselPlace, light: String?, content: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    val accent = BrandText
    LaunchedEffect(light, at.chosen) {
        if (light == null) return@LaunchedEffect
        // Not for cards a held arrow only runs past.
        delay(60)
        Accents.find(context, light)
    }
    Box(
        at.modifier
            .size(CardWidth, CardHeight)
            .graphicsLayer {
                val d = at.distance()
                val scale = SCALE.at(abs(d))
                scaleX = scale
                scaleY = scale
                translationX = SHIFT.at(abs(d)).dp.toPx() * if (d < 0) -1 else 1
            }
            .glow(CardCorner, 18.dp, { at.chosen }) { if (light == null) accent else Accents[light]?.takeOrElse { accent } }
            .clip(RoundedCornerShape(CardCorner))
            .drawWithContent {
                drawContent()
                // Darker, not see-through: the cards lie over each other.
                drawRect(Color.Black, alpha = DIM.at(abs(at.distance())))
            }
            .background(SurfaceRaised),
        content = content,
    )
}

/** Under the words at the bottom of a card, whatever the picture shows there. */
@Composable
internal fun BoxScope.CardShade() =
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.65f).background(Brush.verticalGradient(listOf(Color.Transparent, Background.copy(alpha = 0.92f)))))

/** The words at the bottom of a card: a small coloured line, the title with [side] at its end, a line below and how far it is. */
@Composable
internal fun BoxScope.CardWords(label: String, title: String, side: String?, below: String?, progress: Float?, known: Boolean = true) {
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = BrandText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = if (known) TextPrimary else TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (side != null) Text(side, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1)
        }
        if (below != null) Text(below, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (progress != null) Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).background(TextPrimary.copy(alpha = 0.2f))) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(Live))
        }
    }
}
