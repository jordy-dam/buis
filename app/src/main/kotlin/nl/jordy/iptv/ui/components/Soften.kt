package nl.jordy.iptv.ui.components

import android.graphics.Bitmap
import coil3.size.Size
import coil3.transform.Transformation

/**
 * Blurs a tiny copy of a poster or logo, so that stretched over the whole screen it is only soft colour.
 * Without it the few pixels themselves show, as blocks. On so few pixels the blur costs the tv nothing.
 */
object Soften : Transformation() {
    override val cacheKey = "soften"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        val px = IntArray(w * h)
        input.getPixels(px, 0, w, 0, 0, w, h)
        return Bitmap.createBitmap(blur(px, w, h), w, h, Bitmap.Config.ARGB_8888)
    }

    /** Three box blurs, close to a Gaussian. Colours count by their alpha: a logo's clear part adds no black. */
    fun blur(pixels: IntArray, w: Int, h: Int): IntArray {
        val radius = maxOf(w, h) / 8
        var c = Array(4) { ch ->
            FloatArray(pixels.size) { i ->
                val p = pixels[i]
                val a = (p ushr 24) / 255f
                if (ch == 3) a * 255 else (p shr (16 - 8 * ch) and 255) * a
            }
        }
        repeat(3) { c = Array(4) { pass(pass(c[it], w, h, radius, 1), w, h, radius, w) } }
        return IntArray(pixels.size) { i ->
            val a = c[3][i]
            fun ch(n: Int) = if (a < 0.5f) 0 else (c[n][i] * 255 / a + 0.5f).toInt().coerceIn(0, 255)
            ((a + 0.5f).toInt().coerceIn(0, 255) shl 24) or (ch(0) shl 16) or (ch(1) shl 8) or ch(2)
        }
    }

    /** One direction: [step] 1 goes along the rows, the width goes down the columns. The edge pixel repeats. */
    private fun pass(src: FloatArray, w: Int, h: Int, r: Int, step: Int) = FloatArray(src.size) { i ->
        val at = if (step == 1) i % w else i / w
        val last = (if (step == 1) w else h) - 1
        var sum = 0f
        for (d in -r..r) sum += src[i + ((at + d).coerceIn(0, last) - at) * step]
        sum / (2 * r + 1)
    }
}
