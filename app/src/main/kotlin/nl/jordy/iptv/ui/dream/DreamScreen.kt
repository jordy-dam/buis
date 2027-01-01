package nl.jordy.iptv.ui.dream

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import nl.jordy.iptv.R
import nl.jordy.iptv.ui.theme.BrandText
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val SHOW_MS = 14_000L
private const val FADE_MS = 2_000
/** After this the tv may do what it normally does: its own screensaver, then standby. */
private const val HOLD_SCREEN_MS = 30 * 60_000L

internal class Slide(val still: Still, val image: ImageBitmap, val number: Int)

/**
 * The screensaver over the app: [DreamScreen] until a key is let go. Not on the press: the release would
 * then land on the screen underneath, and Back would ask "BUIS afsluiten?".
 */
@Composable
internal fun DreamOverlay(stills: Flow<List<Still>>, onNothing: () -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    val view = LocalView.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    // The tv's own screensaver comes after 10 minutes and would push this one aside halfway.
    LaunchedEffect(view) {
        try {
            view.keepScreenOn = true
            delay(HOLD_SCREEN_MS)
        } finally {
            view.keepScreenOn = false
        }
    }
    Box(
        Modifier.fillMaxSize().focusRequester(focus)
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyUp) onDone()
                true
            }
            .focusable(),
    ) { DreamScreen(stills, onNothing) }
}

/**
 * Wide pictures of what the profile watches, filling the screen and moving in slowly, each with its title
 * like the title card of a film, low on the left and the right in turn, and the time small in the other corner. [onNothing]: there is no picture to show at all.
 */
@Composable
internal fun DreamScreen(stills: Flow<List<Still>>, onNothing: () -> Unit = {}) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var list by remember { mutableStateOf(emptyList<Still>()) }
    var slide by remember { mutableStateOf<Slide?>(null) }

    LaunchedEffect(stills) {
        runCatching { stills.collect { list = it } }
        if (list.isEmpty()) onNothing()
    }
    // A picture is loaded before it comes on, so a slow or dead one is skipped instead of shown empty.
    LaunchedEffect(owner) {
        var next = 0
        var number = 0
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = list
                if (now.isEmpty()) { delay(300); continue }
                val still = now[next++ % now.size]
                if (still.url == slide?.still?.url) { delay(SHOW_MS); continue }
                val request = ImageRequest.Builder(context).data(still.url).build()
                val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
                if (image == null) { delay(2_000); continue }
                slide = Slide(still, image.asImageBitmap(), number++)
                delay(SHOW_MS)
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(slide, animationSpec = tween(FADE_MS), label = "still") { s -> if (s != null) SlideView(s) }
    }
}

/** The same for every picture, so films with very different colours look like one series: a little less colour, deeper blacks. */
private val GRADE = ColorFilter.colorMatrix(
    ColorMatrix().apply {
        setToSaturation(0.9f)
        for (row in 0..2) {
            for (column in 0..2) this[row, column] *= 1.05f
            this[row, 4] = -14f
        }
    },
)

@Composable
internal fun SlideView(s: Slide) {
    // Even ones move in, odd ones out. Longer than a slide lasts, so it still moves while it fades away.
    val move = remember { Animatable(0f) }
    LaunchedEffect(Unit) { move.animateTo(1f, tween((SHOW_MS + 2 * FADE_MS).toInt(), easing = LinearEasing)) }
    val even = s.number % 2 == 0
    Box(Modifier.fillMaxSize()) {
        Image(
            s.image, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = GRADE,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val p = if (even) move.value else 1f - move.value
                scaleX = 1.03f + 0.09f * p
                scaleY = scaleX
                translationX = size.width * 0.012f * (if (even) p else -p)
            },
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 0.8f to Color.Black.copy(alpha = 0.5f), 1f to Color.Black.copy(alpha = 0.85f))))
        Box(Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.radialGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.5f), radius = size.maxDimension * 0.6f))
        })
        TitleCard(s.still, even, Modifier.align(if (even) Alignment.BottomStart else Alignment.BottomEnd).padding(horizontal = 56.dp, vertical = 48.dp))
        Clock(Modifier.align(if (even) Alignment.BottomEnd else Alignment.BottomStart).padding(horizontal = 56.dp, vertical = 48.dp))
    }
}

/** The screensaver's own letter, in one weight: bold was too heavy over a picture (Jordy). */
private val LETTER = FontFamily(Font(R.font.instrument_sans_regular))
private val TITLE = TextStyle(color = Color.White, fontFamily = LETTER, fontSize = 50.sp, letterSpacing = (-0.01).em, lineBreak = LineBreak.Heading)
private val SUBTITLE = TITLE.copy(color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp, letterSpacing = 0.04.em)
private val TITLE_WIDTH = 720.dp

/** "Drive - The Pretenders" is DRIVE with THE PRETENDERS under it: the name large, the rest small. A dash goes before a colon, for "Mission: Impossible - Fallout". */
internal fun titleLines(title: String): Pair<String, String?> {
    for (mark in listOf(Regex("""\s+[-–—]\s+"""), Regex(""":\s+"""))) {
        val parts = title.trim().split(mark, limit = 2)
        if (parts.size == 2 && parts.all { it.isNotEmpty() }) return parts[0] to parts[1]
    }
    return title.trim() to null
}

/** The picture first, then the title over it, which keeps growing a little for as long as it is there. */
@Composable
private fun TitleCard(still: Still, left: Boolean, modifier: Modifier) {
    val (name, rest) = remember(still) { titleLines(still.title.uppercase(Locale.ROOT)) }
    val show = remember { Animatable(0f) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { grow.animateTo(1f, tween((SHOW_MS + 2 * FADE_MS).toInt(), easing = LinearEasing)) }
        show.animateTo(1f, tween(FADE_MS, delayMillis = FADE_MS / 2))
    }
    Column(
        modifier.graphicsLayer {
            alpha = show.value
            transformOrigin = TransformOrigin(if (left) 0f else 1f, 1f)
            scaleX = 0.96f + 0.04f * grow.value
            scaleY = scaleX
        },
        horizontalAlignment = if (left) Alignment.Start else Alignment.End,
    ) {
        // The star on the inside, so the letters keep to the edge.
        Row {
            if (still.fresh && !left) Star(Modifier.padding(top = 4.dp, end = 10.dp))
            FittedText(name, TITLE, smallest = 36.sp, left, Modifier.weight(1f, fill = false))
            if (still.fresh && left) Star(Modifier.padding(top = 4.dp, start = 10.dp))
        }
        if (rest != null) FittedText(rest, SUBTITLE, smallest = 16.sp, left, Modifier.padding(top = 4.dp))
    }
}

/** New episodes: a four-pointed star in the profile's colour. */
@Composable
private fun Star(modifier: Modifier) {
    val color = BrandText
    Canvas(modifier.size(20.dp)) {
        val c = size.width / 2
        val near = c * 0.14f
        drawPath(
            Path().apply {
                moveTo(c, 0f)
                quadraticTo(c + near, c - near, 2 * c, c)
                quadraticTo(c + near, c + near, c, 2 * c)
                quadraticTo(c - near, c + near, 0f, c)
                quadraticTo(c - near, c - near, c, 0f)
            },
            color,
        )
    }
}

/** On one line as large as it fits, and on two once that would be smaller than [smallest]. */
@Composable
private fun FittedText(text: String, style: TextStyle, smallest: TextUnit, left: Boolean, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val room = with(LocalDensity.current) { TITLE_WIDTH.toPx() }
    val size = remember(text, style, room) {
        val wide = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
        (style.fontSize.value * minOf(1f, 0.98f * room / wide)).coerceAtLeast(smallest.value).sp
    }
    // Some Android versions put half the letter spacing at the ends of a line too. Out of the way, or the two lines don't line up.
    val inset = remember(size, style) {
        val one = style.copy(fontSize = size)
        (measurer.measure("I", one).size.width - measurer.measure("I", one.copy(letterSpacing = 0.em)).size.width) / 2f
    }
    Text(
        text, style = style.copy(fontSize = size, lineHeight = size * 1.15f, textAlign = if (left) TextAlign.Start else TextAlign.End),
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = modifier.widthIn(max = TITLE_WIDTH).graphicsLayer { translationX = if (left) -inset else inset },
    )
}

private val clock = DateTimeFormatter.ofPattern("HH:mm")

/** Small, on the line the title card ends on. */
@Composable
private fun Clock(modifier: Modifier) {
    val now by produceState(LocalTime.now()) {
        while (true) {
            value = LocalTime.now()
            delay(10_000)
        }
    }
    // Wanders a little, against burn-in.
    val drift by rememberInfiniteTransition(label = "drift").animateFloat(
        initialValue = -8f, targetValue = 8f,
        animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift",
    )
    Text(clock.format(now), style = SUBTITLE, modifier = modifier.graphicsLayer { translationX = drift * density; translationY = drift * density / 2 })
}
