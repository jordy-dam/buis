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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import nl.jordy.iptv.R
import nl.jordy.iptv.ui.theme.BrandText
import java.time.LocalTime
import java.time.format.DateTimeFormatter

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
 * Wide pictures of what the profile watches, filling the screen and moving in slowly, with the title, what
 * is known about it and the time. [onNothing]: there is no picture to show at all.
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
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 0.72f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black.copy(alpha = 0.92f))))
        Column(
            Modifier.align(if (even) Alignment.BottomStart else Alignment.BottomEnd).padding(horizontal = 48.dp, vertical = 36.dp).widthIn(max = 700.dp),
            horizontalAlignment = if (even) Alignment.Start else Alignment.End,
        ) { Words(s.still, if (even) TextAlign.Start else TextAlign.End) }
    }
}

/** The screensaver's own letter: round and tight, readable from the couch. */
private val OUTFIT = FontFamily(Font(R.font.outfit_regular, FontWeight.Normal), Font(R.font.outfit_bold, FontWeight.Bold))

/** The title large, then the facts in the profile's own colour, then who made it. */
@Composable
private fun Words(s: Still, align: TextAlign) {
    val size = when {
        s.title.length <= 16 -> 68.sp
        s.title.length <= 30 -> 52.sp
        s.title.length <= 50 -> 40.sp
        else -> 32.sp
    }
    Text(
        s.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = align,
        fontFamily = OUTFIT, fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size * 1.05f, letterSpacing = (-0.015).em,
    )
    if (s.facts.isNotEmpty()) Text(
        s.facts.replace(" · ", "  ·  "), color = BrandText, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align,
        fontFamily = OUTFIT, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 8.dp),
    )
    if (s.people.isNotEmpty()) Text(
        s.people.replace(" · ", "  ·  "), color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align,
        fontFamily = OUTFIT, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp),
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
        clock.format(now), color = Color.White.copy(alpha = 0.85f), fontFamily = OUTFIT, fontSize = 30.sp,
        modifier = modifier.padding(horizontal = 48.dp, vertical = 36.dp).graphicsLayer { translationX = drift * density; translationY = drift * density / 2 },
    )
}
