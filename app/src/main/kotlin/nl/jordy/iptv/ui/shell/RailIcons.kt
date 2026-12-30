package nl.jordy.iptv.ui.shell

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The rail's own icons: thin round lines like the app's hairlines. [on] is the open tab's: the same
 * drawing with its [body] softly filled, so it stands out by more than colour alone.
 */
class RailIcon private constructor(private val body: String, private val lines: String, private val dots: String) {
    val off: ImageVector by lazy { draw(false) }
    val on: ImageVector by lazy { draw(true) }

    private fun draw(filled: Boolean) = ImageVector.Builder("rail", 24.dp, 24.dp, 24f, 24f).apply {
        val ink = SolidColor(Color.White)
        addPath(addPathNodes(body), fill = if (filled) ink else null, fillAlpha = 0.28f, stroke = ink, strokeLineWidth = LINE, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        if (lines.isNotEmpty()) addPath(addPathNodes(lines), stroke = ink, strokeLineWidth = LINE, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        if (dots.isNotEmpty()) addPath(addPathNodes(dots), fill = ink)
    }.build()

    companion object {
        private const val LINE = 1.5f

        val Search = RailIcon("M3.8 10.6 A6.8 6.8 0 1 1 17.4 10.6 A6.8 6.8 0 1 1 3.8 10.6 Z", "M15.6 15.6 L20.6 20.6 M7.2 10.2 A3.6 3.6 0 0 1 10.2 7.2", "")
        val Home = RailIcon(
            "M3.6 11 L10.9 4.4 A1.7 1.7 0 0 1 13.1 4.4 L20.4 11 M5.4 9.6 V18.4 A1.8 1.8 0 0 0 7.2 20.2 H16.8 A1.8 1.8 0 0 0 18.6 18.4 V9.6",
            "M9.6 20 V15.6 A2.4 2.4 0 0 1 14.4 15.6 V20", "",
        )
        val Heart = RailIcon("M12 20.2 C12 20.2 3.2 15.3 3.2 9.2 C3.2 6.3 5.4 4.2 8 4.2 C9.7 4.2 11.2 5.1 12 6.6 C12.8 5.1 14.3 4.2 16 4.2 C18.6 4.2 20.8 6.3 20.8 9.2 C20.8 15.3 12 20.2 12 20.2 Z", "", "")
        /** A set that is sending: the one tab that is about now. */
        val Live = RailIcon(
            "M5.2 7.4 H18.8 A2 2 0 0 1 20.8 9.4 V18.2 A2 2 0 0 1 18.8 20.2 H5.2 A2 2 0 0 1 3.2 18.2 V9.4 A2 2 0 0 1 5.2 7.4 Z",
            "M8.2 3.4 L12 7.2 L15.8 3.4 M9 11.2 A3.9 3.9 0 0 0 9 16.4 M15 11.2 A3.9 3.9 0 0 1 15 16.4",
            "M10.4 13.8 A1.6 1.6 0 1 1 13.6 13.8 A1.6 1.6 0 1 1 10.4 13.8 Z",
        )
        val Film = RailIcon(
            "M3.6 10.6 H20.4 V18.4 A1.8 1.8 0 0 1 18.6 20.2 H5.4 A1.8 1.8 0 0 1 3.6 18.4 Z",
            "M3.6 10.6 L2.9 7.6 L18.9 3.6 L19.6 6.6 Z M7.7 6.4 L9.8 9 M13 5.1 L15.1 7.7", "",
        )
        val Series = RailIcon(
            "M5.2 9 H18.8 A2 2 0 0 1 20.8 11 V18.6 A2 2 0 0 1 18.8 20.6 H5.2 A2 2 0 0 1 3.2 18.6 V11 A2 2 0 0 1 5.2 9 Z",
            "M5.6 6 H18.4 M8 3 H16", "M10.4 12.2 L14.8 14.8 L10.4 17.4 Z",
        )
        val Settings = RailIcon(
            "M13.4 6.4 A2.4 2.4 0 1 1 18.2 6.4 A2.4 2.4 0 1 1 13.4 6.4 Z M5.8 12 A2.4 2.4 0 1 1 10.6 12 A2.4 2.4 0 1 1 5.8 12 Z M12 17.6 A2.4 2.4 0 1 1 16.8 17.6 A2.4 2.4 0 1 1 12 17.6 Z",
            "M3.4 6.4 H13.4 M18.2 6.4 H20.6 M3.4 12 H5.8 M10.6 12 H20.6 M3.4 17.6 H12 M16.8 17.6 H20.6", "",
        )
    }
}
