package nl.jordy.iptv.data.repo

import nl.jordy.iptv.data.db.CategoryEntity
import nl.jordy.iptv.data.xtream.NameParser

/** One version of a film or series, as light as the grid needs to sort and filter thousands of them. */
data class VodRow(
    /** What the versions of one title share. */
    val titleKey: String,
    val id: Int,
    val categoryId: String,
    val sortIndex: Int,
    /** Higher is newer in the catalog. */
    val added: Long,
    val genre: String?,
    val durationSecs: Int?,
)

/** A choice in the "Dienst" list: a service, a collection, or a provider pick such as Top 100. */
data class VodGroup(val id: String, val name: String, val kind: Kind, val categoryIds: Set<String>) {
    enum class Kind(val title: String) {
        PICK("Uitgelicht"), SERVICE("Diensten"), COLLECTION("Collecties"), SPORT("Sport en shows"), GENRE("Genres"), ELSEWHERE("Andere talen en landen")
    }
}

/** A film or series once, whatever number of versions the provider lists. */
data class VodTitle(
    /** Best version first: from a service, then other lists, then the ones that are only about picture quality. */
    val versions: List<VodRow>,
    val service: String?,
    val genres: List<String>,
) {
    val added: Long = versions.maxOf { it.added }
    /** By list, or by the service on its label: what says Netflix is in Netflix. */
    fun isIn(group: VodGroup) = versions.any { it.categoryId in group.categoryIds } || (group.kind == VodGroup.Kind.SERVICE && service == group.name)
    fun idIn(group: VodGroup?): Int = (versions.firstOrNull { group != null && it.categoryId in group.categoryIds } ?: versions.first()).id
}

/** A tile in the grid: which version it opens, and what it says. */
data class VodRef(val id: Int, val versionIds: List<Int>, val service: String?)

/**
 * Films and Series as one list: the provider's categories (named after a service, a genre or a
 * theme) become a label and a filter. Works on names alone, so it holds for another provider too.
 */
object VodCatalog {
    private fun words(pattern: String) = Regex("""(?<![\p{L}\p{N}])($pattern)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)

    /** In this order: "DISNEY+ | HULU" is Disney+. */
    private val services = listOf(
        "Netflix" to "netflix", "Disney+" to "disney", "Prime Video" to "amazon|prime video", "HBO Max" to "hbo ?max|hbo|max",
        "Apple TV+" to "apple", "Videoland" to "videoland", "SkyShowtime" to "skyshowtime", "Viaplay" to "viaplay",
        "Paramount+" to "paramount", "NPO Start" to "npo( ?(start|plus))?", "NLZIET" to "nlziet", "KIJK" to "kijk", "Hulu" to "hulu",
        "Peacock" to "peacock", "Canal+" to "canal", "Starz" to "starz", "Discovery+" to "discovery", "BBC" to "bbc", "ITV" to "itvx?",
        "MGM+" to "mgm", "Crunchyroll" to "crunchyroll", "Hayu" to "hayu", "Nick+" to "nick", "BET+" to "bet", "Pathé Thuis" to "path[ée]",
        "Google Play" to "google play", "MUBI" to "mubi", "National Geographic" to "national geographic", "Cartoon Network" to "cartoon network",
        "WithLove" to "withlove", "MTV" to "mtv",
    ).map { (name, pattern) -> name to words(pattern) }

    private val sport = words(
        "sports?|f1|formule ?1|motogp|mxgp|motocross|nascar|darts?|ufc|wwe|glory|pfl|dazn|feyenoord|ajax|psv|vroo+m|concerten|concerts?|festivals?|cabaret|tv shows",
    )
    private val genre = words(
        "actie|action|avontuur|adventure|horror|drama|romantiek|romance|komedie|comedy|thriller|familie|family|fantasy|sci-?fi|science fiction|" +
            "documentaires?|documentary|oorlog|war|history|historisch|misdaad|crime|animatie|animation|western|mysterie|mystery|muziek|musical",
    )
    private val topList = Regex("""^\W*top ?(\d+)""", RegexOption.IGNORE_CASE)
    private val newList = Regex("""^\W*(new releases?|nieuwe? (films|releases|series))\b""", RegexOption.IGNORE_CASE)
    private val otherPick = Regex("""^\W*(trending|populair|popular|must ?see)\b""", RegexOption.IGNORE_CASE)
    private val quality = Regex("""^(4K|UHD|HDR10\+?|HDR|SDR|HEVC|X26[45]|H26[45]|DOLBY|VISION|[\W_])+$""", RegexOption.IGNORE_CASE)

    fun service(category: String): String? =
        if (sport.containsMatchIn(category)) null else services.firstOrNull { it.second.containsMatchIn(category) }?.first

    /**
     * The services a title is at, for its detail screen: those of its versions ([versions], the opened one first)
     * in the profile's [countries] or in the lists without one ("NETFLIX" Multi). A service abroad says nothing about here.
     */
    fun servicesOf(versions: List<CategoryEntity>, countries: Set<String>): List<String> =
        versions.filterIndexed { i, c -> i == 0 || countries.isEmpty() || c.country == null || c.country in countries }.mapNotNull { service(it.name) }.distinct()

    /** "SCIENCE FICTION" → Sciencefiction, "DRAMA ┃ ROMANTIEK" → Drama, Romantiek: the names the chips use. */
    private fun genresOf(category: String): List<String> =
        category.lowercase().split('|', '┃', '/').flatMap { Genres.split(it.trim().replace("science fiction", "sci-fi").replace("documentaires", "documentaire")) }

    private fun kind(name: String): VodGroup.Kind = when {
        topList.containsMatchIn(name) || newList.containsMatchIn(name) || otherPick.containsMatchIn(name) -> VodGroup.Kind.PICK
        sport.containsMatchIn(name) -> VodGroup.Kind.SPORT
        service(name) != null -> VodGroup.Kind.SERVICE
        // "TRUE CRIME" is a shelf of its own, not the genre.
        genre.containsMatchIn(name) && !name.contains("true crime", ignoreCase = true) -> VodGroup.Kind.GENRE
        else -> VodGroup.Kind.COLLECTION
    }

    /**
     * The choices for [categories] (already filtered for the profile). [home] are the ones the grid is
     * about; a pick stays a pick wherever it comes from, the rest of what's outside goes last.
     */
    fun groups(categories: List<CategoryEntity>, home: Set<String>, series: Boolean): List<VodGroup> {
        val found = LinkedHashMap<Pair<VodGroup.Kind, String>, MutableSet<String>>()
        for (c in categories) {
            val kind = kind(c.name)
            val (group, name) = when {
                kind == VodGroup.Kind.PICK -> kind to when {
                    newList.containsMatchIn(c.name) -> if (series) "Nieuwe series" else "Nieuwe films"
                    else -> topList.find(c.name)?.let { "Top ${it.groupValues[1]}" } ?: c.name
                }
                c.id !in home -> {
                    val from = (c.badges.split(',').filter { it.isNotBlank() } + listOfNotNull(c.country?.let(NameParser::countryName))).joinToString(", ")
                    VodGroup.Kind.ELSEWHERE to (service(c.name) ?: c.name) + (if (from.isEmpty()) "" else " ($from)")
                }
                kind == VodGroup.Kind.SERVICE -> kind to service(c.name)!!
                else -> kind to (listOf(c.name) + c.badges.split(',').filter { it.isNotBlank() && !c.name.contains(it, ignoreCase = true) }).joinToString(" · ")
            }
            found.getOrPut(group to name) { linkedSetOf() } += c.id
        }
        return found.map { (k, ids) -> VodGroup("${k.first}:${k.second}", k.second, k.first, ids) }
            .sortedWith(compareBy<VodGroup> { it.kind }.thenBy { if (it.kind == VodGroup.Kind.SERVICE) it.name.lowercase() else "" }.thenBy { if (it.kind == VodGroup.Kind.PICK && !it.name.startsWith("Top")) 1 else 0 })
    }

    /**
     * Every title once. [others] are rows of lists the grid isn't about but that do name a service ("NETFLIX" Multi),
     * by [otherCategories]: a title without a service of its own gets its label from there, as on the detail screen.
     */
    fun titles(rows: List<VodRow>, categories: Map<String, String>, others: List<VodRow> = emptyList(), otherCategories: Map<String, String> = emptyMap()): List<VodTitle> {
        val otherServices = otherCategories.mapValues { service(it.value) }
        val elsewhere = HashMap<String, String>()
        others.forEach { r -> otherServices[r.categoryId]?.let { elsewhere.putIfAbsent(r.titleKey, it) } }
        val serviceOf = categories.mapValues { service(it.value) }
        val rank = categories.mapValues { (id, name) -> if (serviceOf[id] != null) 0 else if (quality.matches(name)) 2 else 1 }
        val categoryGenres = categories.mapValues { if (kind(it.value) == VodGroup.Kind.GENRE) genresOf(it.value) else emptyList() }
        // A few thousand distinct texts for tens of thousands of rows.
        val split = HashMap<String, List<String>>()
        return rows.groupBy { it.titleKey }.values.map { group ->
            val versions = if (group.size == 1) group else group.sortedWith(compareBy({ rank[it.categoryId] ?: 1 }, { it.sortIndex }))
            VodTitle(
                versions = versions,
                service = versions.firstNotNullOfOrNull { serviceOf[it.categoryId] } ?: elsewhere[group.first().titleKey],
                genres = versions.flatMap { v -> v.genre?.let { g -> split.getOrPut(g) { Genres.split(g) } }.orEmpty() + categoryGenres[v.categoryId].orEmpty() }.distinct(),
            )
        }
    }

    /** What the grid shows. Without [group]: everything but [sport], newest first. A pick keeps the provider's order. */
    fun filter(titles: List<VodTitle>, group: VodGroup?, groups: List<VodGroup>, genre: String? = null, maxSecs: Int = 0): List<VodRef> {
        val sportIds = groups.filter { it.kind == VodGroup.Kind.SPORT }.flatMapTo(HashSet()) { it.categoryIds }
        val wanted = genre?.let { FilmFilters.MOODS[it] ?: listOf(it) }
        val shown = titles.filter { t ->
            (if (group == null) t.versions.any { it.categoryId !in sportIds } else t.isIn(group)) &&
                (wanted == null || t.genres.any { it in wanted }) &&
                // A title without a known length can't be judged on it.
                (maxSecs == 0 || t.versions.any { v -> v.durationSecs != null && v.durationSecs in 1..maxSecs })
        }
        val sorted = if (group?.kind == VodGroup.Kind.PICK) shown.sortedBy { t -> t.versions.filter { it.categoryId in group.categoryIds }.minOf { it.sortIndex } }
        else shown.sortedByDescending { it.added }
        return sorted.map { t -> VodRef(t.idIn(group), t.versions.map { it.id }, t.service) }
    }

    fun topGenres(titles: List<VodTitle>, group: VodGroup?, max: Int = 10): List<String> =
        titles.filter { t -> group == null || t.isIn(group) }
            .flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(max).map { it.key }

    private val bracket = Regex("""\[[^\]]*]""")
    private val yearAtEnd = Regex("""\(\d{4}\)\s*$""")
    private val sign = Regex("""[^\p{L}\p{N}]+""")

    /** "The Killing [Forbrydelsen] [HEVC] (2007)" and "The Killing [Forbrydelsen]", 2007: one series. The year keeps remakes apart. */
    fun seriesKey(name: String, year: Int?): String {
        val bare = sign.replace(bracket.replace(name, " ").trim().replace(yearAtEnd, ""), "").lowercase()
        return "${bare.ifEmpty { name.lowercase() }}|${year ?: ""}"
    }
}
