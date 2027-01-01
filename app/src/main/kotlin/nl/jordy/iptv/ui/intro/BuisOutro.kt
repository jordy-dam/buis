package nl.jordy.iptv.ui.intro

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/**
 * BUIS switches off like an old picture tube, [BuisIntro] the other way round: the picture falls flat into a
 * line of light, the line shrinks to a dot, and the dot goes out. This draws the light and the black around the
 * picture; whoever shows the picture squeezes it by [OutroTimeline.picture].
 */
@Composable
fun BuisOutro(time: () -> Float, onTime: (Float) -> Unit, onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        var last = start
        while (time() < OutroTimeline.END && last - start < OutroTimeline.LIMIT_NANOS) {
            withFrameNanos { now ->
                onTime(IntroTimeline.advance(time(), (now - last) / 1_000_000f, ready = true))
                last = now
            }
        }
        onTime(OutroTimeline.END)
        onDone()
    }
    Spacer(Modifier.fillMaxSize().drawBehind { tubeOff(time()) })
}

/** When what happens, in milliseconds. */
internal object OutroTimeline {
    const val FLAT = 200f
    const val DOT = 430f
    /** The dot is out; the rest is black, so the last frame before Android takes over is too. */
    const val OUT = 660f
    const val END = 700f
    /** On a tv that can't keep up BUIS still closes in time. */
    const val LIMIT_NANOS = 1_500_000_000L

    /** How much of the picture's height is left, 1 to 0: it falls faster and faster. */
    fun picture(t: Float): Float = IntroTimeline.part(t, 0f, FLAT).let { 1f - it * it }

    /** How much of the line's width is left, 1 to 0: fast at first, then it settles into the dot. */
    fun line(t: Float): Float = IntroTimeline.part(t, FLAT, DOT).let { (1f - it) * (1f - it) * (1f - it) }

    /** How bright the light is: it comes up while the picture falls, and goes out after the dot. */
    fun light(t: Float): Float = if (t < FLAT) IntroTimeline.part(t, FLAT * 0.4f, FLAT) else 1f - IntroTimeline.part(t, DOT, OUT)
}

private fun DrawScope.tubeOff(t: Float) {
    val picture = size.height * OutroTimeline.picture(t)
    val light = OutroTimeline.light(t)
    // What is left of the picture burns out to white as it gets thinner.
    if (picture > 0f) drawRect(Beam, alpha = light * 0.9f, topLeft = Offset(0f, center.y - picture / 2), size = Size(size.width, picture))
    val edge = (size.height - picture) / 2
    drawRect(Color.Black, size = Size(size.width, edge))
    drawRect(Color.Black, topLeft = Offset(0f, size.height - edge), size = Size(size.width, edge))

    // Only once the picture is nearly flat: any earlier it is a stripe across it.
    val beam = light * IntroTimeline.part(t, OutroTimeline.FLAT * 0.8f, OutroTimeline.FLAT)
    if (beam <= 0f) return
    val line = OutroTimeline.line(t)
    val width = size.width * line
    for ((thick, alpha) in BeamLayers) {
        // All the light of the line gathers in the dot, so that one is thicker.
        val h = thick.dp.toPx() * (1f + 1.5f * (1f - line))
        drawRoundRect(
            if (thick <= 3) Beam else TubeBlue, alpha = alpha * beam,
            topLeft = Offset(center.x - (width + h) / 2, center.y - h / 2), size = Size(width + h, h), cornerRadius = CornerRadius(h / 2),
        )
    }
}
