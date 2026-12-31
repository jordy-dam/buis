package nl.jordy.iptv.ui.dream

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import nl.jordy.iptv.ui.theme.Brand
import nl.jordy.iptv.ui.theme.BrandText
import nl.jordy.iptv.ui.theme.TextPrimary
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val SHOW_MS = 14_000L
private const val FADE_MS = 2_000
/** After this the tv may do what it normally does: its own screensaver, then standby. */
private const val HOLD_SCREEN_MS = 30 * 60_000L

private class Slide(val still: Still, val image: ImageBitmap, val number: Int)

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
 * Wide pictures of what the profile watches, filling the screen and moving in slowly, with the title in the
 * logo's chrome and the time. [onNothing]: there is no picture to show at all.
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
        Clock(Modifier.align(if ((slide?.number ?: 0) % 2 == 0) Alignment.BottomEnd else Alignment.BottomStart))
    }
}

@Composable
private fun SlideView(s: Slide) {
    // Even ones move in, odd ones out. Longer than a slide lasts, so it still moves while it fades away.
    val move = remember { Animatable(0f) }
    LaunchedEffect(Unit) { move.animateTo(1f, tween((SHOW_MS + 2 * FADE_MS).toInt(), easing = LinearEasing)) }
    val even = s.number % 2 == 0
    Box(Modifier.fillMaxSize()) {
        Image(
            s.image, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val p = if (even) move.value else 1f - move.value
                scaleX = 1.03f + 0.09f * p
                scaleY = scaleX
                translationX = size.width * 0.012f * (if (even) p else -p)
            },
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.88f))))
        Column(
            Modifier.align(if (even) Alignment.BottomStart else Alignment.BottomEnd).padding(horizontal = 48.dp, vertical = 36.dp),
            horizontalAlignment = if (even) Alignment.Start else Alignment.End,
        ) {
            ChromeTitle(s.still.title, if (even) TextAlign.Start else TextAlign.End)
            Text(
                s.still.why.uppercase(DUTCH), color = BrandText, fontSize = 15.sp, letterSpacing = 0.08.em,
                fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic,
            )
        }
    }
}

private val DUTCH = Locale.forLanguageTag("nl")
/** The logo's letters: light, a dark band just below the middle, light again. */
private val CHROME = arrayOf(0.20f to Color.White, 0.52f to Color(0xFFC9D6E8), 0.60f to Color(0xFF8FA3BF), 0.68f to Color(0xFFDCE6F3), 0.85f to Color.White)
private val STEEL = Color(0xFFC9D6E8)

/** A title as in the BUIS logo: slanted chrome capitals with a blue glow, and the little antenna on the first I. */
@Composable
internal fun ChromeTitle(title: String, align: TextAlign) {
    val text = title.uppercase(DUTCH)
    val size = when {
        text.length <= 14 -> 52.sp
        text.length <= 28 -> 42.sp
        else -> 32.sp
    }
    val line = size * 1.15f
    val linePx = with(LocalDensity.current) { line.toPx() }
    val sizePx = with(LocalDensity.current) { size.toPx() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text,
        maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = align,
        onTextLayout = { layout = it },
        style = TextStyle(
            brush = Brush.verticalGradient(*CHROME, startY = 0f, endY = linePx, tileMode = TileMode.Repeated),
            shadow = Shadow(Brand, Offset.Zero, blurRadius = sizePx * 0.35f),
            fontSize = size, lineHeight = line, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
        ),
        modifier = Modifier.widthIn(max = 640.dp).padding(top = 20.dp).drawWithContent {
            drawContent()
            val l = layout ?: return@drawWithContent
            // Only on the first line: on the second it would stand in the letters above.
            val at = text.indexOf('I').takeIf { it >= 0 && l.getLineForOffset(it) == 0 } ?: return@drawWithContent
            val box = l.getBoundingBox(at)
            val cap = sizePx * 0.71f
            // Slanted letters lean right: the top of the I is right of the middle of its box.
            val foot = Offset(box.center.x + cap * 0.10f, l.getLineBaseline(0) - cap - sizePx * 0.02f)
            val thick = sizePx * 0.035f
            drawArc(STEEL, 180f, 180f, true, foot - Offset(sizePx * 0.10f, sizePx * 0.07f), androidx.compose.ui.geometry.Size(sizePx * 0.20f, sizePx * 0.14f))
            for (tip in listOf(Offset(-sizePx * 0.15f, -sizePx * 0.27f), Offset(sizePx * 0.21f, -sizePx * 0.29f))) {
                drawLine(STEEL, foot, foot + tip, thick, StrokeCap.Round)
                drawCircle(Color.White, thick * 1.2f, foot + tip)
            }
        },
    )
}

private val clock = DateTimeFormatter.ofPattern("HH:mm")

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
    Text(
        clock.format(now), style = MaterialTheme.typography.displaySmall, color = TextPrimary.copy(alpha = 0.85f),
        modifier = modifier.padding(horizontal = 48.dp, vertical = 36.dp).graphicsLayer { translationX = drift * density; translationY = drift * density / 2 },
    )
}
