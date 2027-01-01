package nl.jordy.iptv.data.xtream

import kotlinx.serialization.json.JsonObject

/** "4K", "1080p", "1080i", "720p": what the picture really is, as the provider measured it, not what the name promises. */
object PictureQuality {

    /** From the `video` part of a film's or episode's info; null when the provider sends none. */
    internal fun of(info: JsonObject): String? {
        val video = info.obj("video") ?: return null
        // "tt", "bb", "tb" and "bt" are the interlaced ones.
        val interlaced = video.str("field_order") in setOf("tt", "bb", "tb", "bt")
        return label(video.int("width") ?: 0, video.int("height") ?: 0, interlaced)
    }

    /** Width counts as well as height: a widescreen film of 1920×800 is 1080p, an old 4:3 series of 1440×1080 too. */
    fun label(width: Int, height: Int, interlaced: Boolean = false): String? = when {
        width <= 0 && height <= 0 -> null
        width >= 7000 || height >= 4000 -> "8K"
        width >= 3200 || height >= 1800 -> "4K"
        width >= 1700 || height >= 1000 -> if (interlaced) "1080i" else "1080p"
        width >= 1200 || height >= 700 -> "720p"
        else -> "SD"
    }
}
