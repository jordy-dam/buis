package nl.jordy.iptv.data.repo

/**
 * The one series that isn't watched in order of release, and whose titles often don't say which episode
 * they are ("Star Wars: The Last Jedi"). Its other films ("Rogue One") share neither a title nor people
 * with the rest, so [FilmSeries] can't find them.
 */
object StarWars {
    /** By TMDB id, which is a film's key when the provider gives one. */
    private val episodeIds = mapOf("1893" to 1, "1894" to 2, "1895" to 3, "11" to 4, "1891" to 5, "1892" to 6, "140607" to 7, "181808" to 8, "181812" to 9)
    private val otherIds = setOf("330459", "348350") // Rogue One, Solo
    private val subtitles = mapOf(
        "phantom menace" to 1, "attack of the clones" to 2, "revenge of the sith" to 3, "new hope" to 4, "empire strikes back" to 5,
        "return of the jedi" to 6, "force awakens" to 7, "last jedi" to 8, "rise of skywalker" to 9,
    )
    private val roman = listOf("i", "ii", "iii", "iv", "v", "vi", "vii", "viii", "ix")
    private val numbered = Regex("""(?:episode|star wars)[\s:.\-–]*(viii|vii|vi|iv|ix|v|iii|ii|i|[1-9])\b""")

    /** One of the nine, by number; null for the other films and everything else. */
    fun episode(f: Taste.Film): Int? {
        episodeIds[f.key]?.let { return it }
        if (f.key in otherIds) return null
        val raw = f.title.lowercase()
        if (NAME !in raw) {
            // "The Empire Strikes Back" by itself: only as the whole title.
            if (subtitles.keys.none { it in raw }) return null
            return subtitles[title(f).removePrefix("the ").removePrefix("a ")]
        }
        val title = title(f)
        // Not "LEGO Star Wars" or "Robot Chicken: Star Wars Episode III".
        if (!title.startsWith(NAME)) return null
        numbered.find(title)?.let { m -> return m.groupValues[1].let { it.toIntOrNull() ?: (roman.indexOf(it) + 1) } }
        subtitles.entries.firstOrNull { it.key in title }?.let { return it.value }
        return if (title == NAME && (f.year == null || f.year == 1977)) 4 else null
    }

    /** The nine and the films around them; not the parodies, nor documentaries about it. */
    fun belongs(f: Taste.Film): Boolean {
        if (f.key in otherIds || episode(f) != null) return true
        val raw = f.title.lowercase()
        if (NAME !in raw && "rogue one" !in raw) return false
        val title = title(f)
        if (f.genres.any { it.startsWith("document", ignoreCase = true) }) return false
        return title.startsWith(NAME) || title.endsWith("a star wars story") || title == "rogue one"
    }

    private fun title(f: Taste.Film) = Taste.displayTitle(f.title, f.year).lowercase()

    private const val NAME = "star wars"
}
