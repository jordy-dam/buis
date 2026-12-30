package nl.jordy.iptv.ui.components

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The colour a picture is remembered by, for the light around its tile: the hue with the most vivid
 * pixels, not the average (that is mud). Always bright enough to glow on the dark background.
 * Null for black-and-white pictures: they get the app's own colour.
 */
object Accent {
    private const val BINS = 12
    private const val MIN_SATURATION = 0.25f
    private const val MIN_VALUE = 0.2f
    /** This much of the picture has to be vivid; a few stray pixels are not its colour. */
    private const val MIN_SHARE = 0.03f

    fun of(pixels: IntArray): Int? {
        val weight = FloatArray(BINS)
        val rgb = Array(BINS) { FloatArray(3) }
        var vivid = 0
        for (p in pixels) {
            if (p ushr 24 < 128) continue
            val r = (p shr 16 and 255) / 255f
            val g = (p shr 8 and 255) / 255f
            val b = (p and 255) / 255f
            val v = max(r, max(g, b))
            val s = if (v == 0f) 0f else (v - min(r, min(g, b))) / v
            if (s < MIN_SATURATION || v < MIN_VALUE) continue
            vivid++
            val bin = (hue(r, g, b) / 360f * BINS).toInt() % BINS
            val w = s * v
            weight[bin] += w
            rgb[bin][0] += r * w; rgb[bin][1] += g * w; rgb[bin][2] += b * w
        }
        if (pixels.isEmpty() || vivid < pixels.size * MIN_SHARE) return null
        val best = weight.indices.maxBy { weight[it] }
        val (r, g, b) = rgb[best].map { it / weight[best] }
        val v = max(r, max(g, b))
        val s = (v - min(r, min(g, b))) / v
        return hsv(hue(r, g, b), s.coerceIn(0.5f, 0.85f), 1f)
    }

    private fun hue(r: Float, g: Float, b: Float): Float {
        val hi = max(r, max(g, b))
        val d = hi - min(r, min(g, b))
        if (d == 0f) return 0f
        val h = when (hi) {
            r -> (g - b) / d
            g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        }
        return (h * 60 + 360) % 360
    }

    private fun hsv(h: Float, s: Float, v: Float): Int {
        val c = v * s
        val x = c * (1 - abs(h / 60 % 2 - 1))
        val (r, g, b) = when ((h / 60).toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun to255(f: Float) = ((f + v - c) * 255 + 0.5f).toInt()
        return (255 shl 24) or (to255(r) shl 16) or (to255(g) shl 8) or to255(b)
    }
}
