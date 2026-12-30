package nl.jordy.iptv.data.repo

/**
 * Series genres as providers send them ("Drama, Misdaad", "Action & Adventure", "Comedy"),
 * turned into a short list of chips. English and Dutch spellings of the same genre become one
 * Dutch chip.
 */
object Genres {
    private val dutch = mapOf(
        "comedy" to "Komedie", "crime" to "Misdaad", "mystery" to "Mysterie", "documentary" to "Documentaire",
        "animation" to "Animatie", "family" to "Familie", "action" to "Actie", "adventure" to "Avontuur",
        "war" to "Oorlog", "romance" to "Romantiek", "dram" to "Drama",
        // Series use TMDB's TV names ("Sci-Fi & Fantasy", "War & Politics"); the same chip as films.
        "sci-fi" to "Sciencefiction", "fantasy" to "Fantasie", "politics" to "Politiek", "history" to "Historisch",
    )

    /** One raw genre field → clean, distinct Dutch names. */
    fun split(raw: String?): List<String> =
        raw.orEmpty().split(',', '/', '&', '|')
            .map { it.trim() }
            .filter { it.length >= 3 }
            .map { g -> dutch[g.lowercase()] ?: g.replaceFirstChar { it.uppercase() } }
            .distinct()
}
