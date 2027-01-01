package nl.jordy.iptv.ui.intro

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import nl.jordy.iptv.R

/**
 * BUIS switches on like an old picture tube: a line of light, the logo opens out of it, light runs over
 * the chrome, and you go through the ring into the app. Any key skips it (MainActivity).
 */
@Composable
fun BuisIntro(
    /** False while the first screen isn't known yet: the logo then waits. */
    ready: () -> Boolean,
    /** The first light: the moment for the sound. */
    onLight: () -> Unit,
    /** The logo stands still: the moment for heavy work underneath. */
    onStill: () -> Unit,
    onDone: () -> Unit,
) {
    var t by remember { mutableFloatStateOf(IntroTimeline.BEGIN) }
    val isReady by rememberUpdatedState(ready)
    val logo = ImageBitmap.imageResource(R.drawable.intro_logo)
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        var last = start
        var light = false
        var still = false
        while (t < IntroTimeline.END && !(last - start > IntroTimeline.LIMIT_NANOS && isReady())) {
            withFrameNanos { now ->
                t = IntroTimeline.advance(t, (now - last) / 1_000_000f, isReady())
                last = now
            }
            if (!light && t >= 0f) { light = true; onLight() }
            if (!still && t >= IntroTimeline.STILL) { still = true; onStill() }
        }
        onDone()
    }
    // Only drawing follows the time; nothing is composed or measured again.
    Spacer(Modifier.fillMaxSize().drawBehind { tube(t, logo) })
}

/** When what happens, in milliseconds. */
internal object IntroTimeline {
    /** Black first: Android is still fading the app in. */
    const val BEGIN = -250f
    const val LINE = 260f
    const val OPEN = 620f
    /** Everything has arrived; until [SHINE] nothing moves. */
    const val STILL = 660f
    const val SHINE = 900f
    const val THROUGH = 1_650f
    const val END = 2_200f
    /** On a tv that can't keep up it ends here, wherever it is. */
    const val LIMIT_NANOS = 4_000_000_000L
    private const val MAX_STEP = 80f

    /** A frame that took long makes the intro wait, not jump. It stays before [THROUGH] until there is a screen to go to. */
    fun advance(t: Float, elapsed: Float, ready: Boolean): Float {
        val next = t + elapsed.coerceIn(0f, MAX_STEP)
        return if (ready) next else next.coerceAtMost(THROUGH)
    }

    /** How far [t] is between [from] and [to], 0 to 1. */
    fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
}

internal val Beam = Color(0xFFDCEBFF)
internal val TubeBlue = Color(0xFF2F7BEA)

private fun easeOut(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)

private fun DrawScope.tube(t: Float, logo: ImageBitmap) {
    val line = easeOut(IntroTimeline.part(t, 0f, IntroTimeline.LINE))
    val open = easeOut(IntroTimeline.part(t, IntroTimeline.LINE, IntroTimeline.OPEN))
    val shine = IntroTimeline.part(t, IntroTimeline.SHINE, IntroTimeline.THROUGH - 100f)
    val through = IntroTimeline.part(t, IntroTimeline.THROUGH, IntroTimeline.END)
    // The app comes up behind the logo in the second half of the way through.
    drawRect(Color.Black, alpha = 1f - IntroTimeline.part(through, 0.25f, 0.9f))

    // The beam, behind the logo: grows from the middle, then dissolves into the picture it opens.
    if (open < 1f) {
        val width = size.width * 0.5f * line * (1f - 0.5f * open)
        val strength = (1f - open) * (1f - open)
        for ((thick, alpha) in BeamLayers) {
            val h = thick.dp.toPx() * (1f + 4f * open)
            drawRoundRect(
                if (thick <= 3) Beam else TubeBlue, alpha = alpha * strength,
                topLeft = Offset(center.x - width / 2 - h, center.y - h / 2), size = Size(width + 2 * h, h), cornerRadius = CornerRadius(h / 2),
            )
        }
    }

    val side = 220.dp.toPx()
    val fade = 1f - IntroTimeline.part(through, 0.35f, 1f)
    if (open > 0f && fade > 0f) {
        val glow = size.height * 0.62f
        drawCircle(
            Brush.radialGradient(listOf(TubeBlue.copy(alpha = 0.45f), Color.Transparent), center, glow),
            radius = glow, alpha = open * (1f - through),
        )
        // Accelerates: slow to leave, past you at the end.
        val zoom = 1f + through * through * through * 8f
        scale(zoom * (1.25f - 0.25f * open), zoom * open) {
            val at = Offset(center.x - side / 2, center.y - side / 2)
            drawImage(
                logo, dstOffset = IntOffset(at.x.toInt(), at.y.toInt()), dstSize = IntSize(side.toInt(), side.toInt()),
                alpha = fade, filterQuality = FilterQuality.High,
            )
            if (shine > 0f && shine < 1f) clipPath(Path().apply { addOval(Rect(center, side * 0.49f)) }) {
                val x = at.x - side * 0.5f + shine * side * 2f
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.5f), 1f to Color.Transparent,
                        start = Offset(x - side * 0.2f, center.y - side * 0.08f), end = Offset(x + side * 0.2f, center.y + side * 0.08f),
                    ),
                    topLeft = at, size = Size(side, side),
                )
            }
        }
    }
}

/** Thickness in dp to strength: light around the line, without a blur the tv can't afford. */
internal val BeamLayers = listOf(22 to 0.08f, 14 to 0.14f, 8 to 0.25f, 3 to 1f)
