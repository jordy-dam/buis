package nl.jordy.iptv.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Light around the one picture under focus, in the colour of that picture (see [Accent]). It is the
 * border as well: one hairline in the same colour, nearly white, that the light flows out of. A white
 * border with a glow next to it read as two (Jordy, 2026-12-30). [color] null draws only the line, so
 * focus shows before the colour is known. It stands still: moving effects were too much, and too heavy
 * for the tvs. Fine steps of falling strength instead of a blur, which the tv can't afford.
 */
fun Modifier.glow(corner: Dp, reach: Dp, on: () -> Boolean, color: () -> Color?): Modifier = drawBehind {
    if (!on()) return@drawBehind
    val c = color()
    val step = 1.dp.toPx()
    fun ring(out: Float, color: Color, alpha: Float) = drawRoundRect(
        color, alpha = alpha,
        topLeft = Offset(-out, -out), size = Size(size.width + 2 * out, size.height + 2 * out),
        cornerRadius = CornerRadius(corner.toPx() + out), style = Stroke(step),
    )
    if (c != null) {
        val rings = (reach.toPx() / step).toInt()
        for (i in rings downTo 1) {
            val fall = 1f - i / (rings + 1f)
            ring(step * (i + 0.5f), c, 0.6f * fall * fall)
        }
    }
    ring(step * 0.5f, if (c != null) lerp(Color.White, c, 0.3f) else Color.White, 1f)
}

/** Room for the glow at both ends of a row: it runs on under the edges, while its tiles keep their place. */
fun Modifier.bleed() = layout { measurable, constraints ->
    val side = BLEED.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = constraints.maxWidth + 2 * side))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-side, 0) }
}

private val BLEED = 24.dp
/** The usual tile padding inside a row that [bleed]s. */
val bleedPadding = PaddingValues(horizontal = BLEED + 12.dp, vertical = 8.dp)
