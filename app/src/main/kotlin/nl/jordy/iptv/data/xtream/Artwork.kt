package nl.jordy.iptv.data.xtream

/**
 * Many series posters point at the provider's own image servers, and some of those no longer answer
 * (about one series in eight, 2026-12-26). The file name is TMDB's own, so the poster comes from there.
 * And they link to episode pictures 185 pixels wide, where a card in the player is 800: TMDB has the same
 * picture larger.
 */
object Artwork {
    private val COPIED_POSTER = Regex("""^https?://[^/]+/images/([A-Za-z0-9]{26,28})_(?:big|small)\.jpg$""")

    private val SMALL_TMDB = Regex("""^(https?://image\.tmdb\.org/t/p/)w(?:92|154|185|300)(/.+)$""")

    /** Where to really load [url] from; every other link stays as it is. */
    fun resolve(url: String): String =
        COPIED_POSTER.matchEntire(url)?.let { "https://image.tmdb.org/t/p/w600_and_h900_bestv2/${it.groupValues[1]}.jpg" }
            ?: SMALL_TMDB.matchEntire(url)?.let { it.groupValues[1] + "w780" + it.groupValues[2] }
            ?: url

    private val ANY_TMDB = Regex("""^(https?://image\.tmdb\.org/t/p/)[^/]+(/.+)$""")

    /** A wide picture for the whole screen: not the few hundred pixels of a tile, nor the 4K original. */
    fun still(url: String): String = ANY_TMDB.matchEntire(url)?.let { it.groupValues[1] + "w1280" + it.groupValues[2] } ?: url
}
