package nl.jordy.iptv.data.repo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import nl.jordy.iptv.data.db.LineupRow
import nl.jordy.iptv.data.db.LiveChannelEntity
import java.util.Locale

/** A channel as "Alle zenders" shows it: once, with every version of it the provider has. */
data class LineupChannel(
    /** The version that stands for the channel (guide, favourites, history). */
    val channel: LiveChannelEntity,
    val versions: List<LiveChannelEntity>,
    val themes: Set<String> = emptySet(),
)

/**
 * Finds the versions of each channel, from certain to less certain: the same name after tidying;
 * the same guide id when the names don't contradict each other (the provider reuses ids: npo2.nl
 * is on NPO 2 EXTRA too); and the pairs in `zender-regels.json`, where "apart" always wins.
 * `tools/zenders/voeg_samen.py` does the same on a pulled database and prints the doubts.
 */
object ChannelMerge {
    class Rules(val together: List<List<String>>, val apart: List<List<String>>)

    val rules: Rules by lazy {
        val json = Json.parseToJsonElement(ChannelMerge::class.java.getResource("/zender-regels.json")!!.readText()).jsonObject
        fun lists(key: String) = json.getValue(key).jsonArray.map { g -> g.jsonArray.map { it.jsonPrimitive.content } }
        Rules(lists("samen"), lists("apart"))
    }

    /** A word only one of two names has, that makes it another channel. */
    private val other = setOf("EXTRA", "WILD", "KIDS", "SPORT", "NEWS", "PLUS", "FAMILY", "ACTION", "DRAMA", "EVENT", "PPV")
    private val qualities = setOf("HD", "FHD", "UHD", "SD")
    private val regional = setOf("RTV", "TV", "OMROEP", "OMROP")
    private val word = Regex("""[\p{L}\p{N}]+""")
    private val digits = Regex("""\d+""")

    private fun words(name: String): List<String> {
        var n = name.uppercase(Locale.ROOT)
        // "VIDEOLAND┃ RTL 4" is RTL 4; with more bars ("F1 TV┃ HAM HAMILTON ┃ FERRARI") every part counts.
        if (n.count { it == '┃' } == 1) n = n.substringAfter('┃')
        val w = word.findAll(n.replace("&", " AND ").replace("+", " PLUS ")).map { it.value }.filter { it !in qualities }.toMutableList()
        while (w.size > 1 && (w.last() == "TV" || w.last() == "CHANNEL")) w.removeAt(w.lastIndex)
        // Regional broadcasters go by all of these: "RTV OOST", "TV OOST", "OMROEP GELDERLAND".
        if (w.size > 1 && !w[1].all(Char::isDigit) && w[0] in regional) w[0] = "OMROEP"
        return w
    }

    fun key(name: String): String = words(name).joinToString("").ifEmpty { name.uppercase(Locale.ROOT) }

    /** Another number or a telling word: certainly two channels. "ESPN" is "ESPN 1". */
    private fun contradict(a: String, b: String): Boolean {
        fun numbers(n: String) = digits.findAll(key(n)).map { it.value }.toList().ifEmpty { listOf("1") }
        val (wa, wb) = words(a).toSet() to words(b).toSet()
        return numbers(a) != numbers(b) || ((wa - wb) + (wb - wa)).any { it in other }
    }

    /** Can two names with the same guide id be one channel? */
    private fun compatible(a: String, b: String): Boolean {
        if (contradict(a, b)) return false
        val (short, long) = listOf(key(a), key(b)).sortedBy { it.length }
        return (short.length >= 4 && long.startsWith(short)) || (short.length >= 7 && distance(short, long) <= 2)
    }

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return row[b.length]
    }

    /** The channels of one country, grouped into versions; groups and versions keep the given order. */
    fun groups(channels: List<LiveChannelEntity>, rules: Rules = this.rules): List<List<LiveChannelEntity>> {
        val byKey = channels.groupBy { key(it.name) }
        val root = byKey.keys.associateWithTo(HashMap()) { it }
        val members = byKey.keys.associateWithTo(HashMap()) { mutableListOf(it) }
        val apart = rules.apart.flatMap { g -> g.flatMap { a -> g.map { b -> key(a) to key(b) } } }.toSet()

        fun union(a: String, b: String) {
            val ra = root[a] ?: return
            val rb = root[b] ?: return
            if (ra == rb) return
            val (ma, mb) = members.getValue(ra) to members.getValue(rb)
            if (ma.any { x -> mb.any { y -> x to y in apart } }) return
            mb.forEach { root[it] = ra }
            ma += mb
            members.remove(rb)
        }
        for (g in rules.together) {
            // Not every catalog has the first name of a rule.
            val present = g.map(::key).filter { it in byKey }
            present.drop(1).forEach { union(present[0], it) }
        }
        channels.filter { !it.epgChannelId.isNullOrBlank() }.groupBy({ it.epgChannelId!!.lowercase(Locale.ROOT) }, { key(it.name) }).values.forEach { same ->
            val keys = same.distinct()
            for (i in keys.indices) for (j in i + 1 until keys.size) {
                if (compatible(byKey.getValue(keys[i])[0].name, byKey.getValue(keys[j])[0].name)) union(keys[i], keys[j])
            }
        }
        return channels.groupBy { root.getValue(key(it.name)) }.values.map { g -> g.distinctBy { it.streamId } }
    }

    // "Alle zenders"

    /** "☰☰☰☰ NL┃ JEUGD PAKKET HD ☰☰☰☰": a heading the provider puts between its channels. */
    private val heading = Regex("""^([^\p{L}\p{N}\s])\1{2}""")

    val themes = listOf("Sport", "Kids", "Film en series", "Muziek", "Regionaal")
    private val themeWords = mapOf(
        "Sport" to setOf("SPORT", "SPORTS"),
        "Kids" to setOf("JEUGD", "BABY", "KIDS", "KINDEREN"),
        "Film en series" to setOf("FILM", "FILMS", "MOVIES", "SERIE", "SERIES"),
        "Muziek" to setOf("MUZIEK", "MUSIC"),
        "Regionaal" to setOf("REGIONALE", "REGIONAAL", "OMROEPEN"),
    )
    private val filler = setOf("PAKKET", "EN", "XL", "NL", "TV", "PLUS", "HD")

    /** The theme of a heading or category that is about one thing; "AMUSEMENT | MUZIEK" is about two, so none. */
    private fun theme(title: String): String? {
        val w = word.findAll(title.substringAfter('┃').uppercase(Locale.ROOT)).map { it.value }.filter { it !in filler }.toList()
        return themeWords.entries.firstOrNull { (_, words) -> w.isNotEmpty() && w.all { it in words } }?.key
    }

    private fun themeOfName(name: String): String? = when {
        words(name).any { it == "SPORT" || it == "ESPN" || it == "EUROSPORT" } -> "Sport"
        else -> null
    }

    /**
     * Every real channel once, in the provider's order. Most of what a provider lists as live isn't a
     * channel but an event slot ("DAZN EVENT 41") or a loop of one show. Those sit in categories of
     * their own: a category counts as a package when at least half of it has a guide or also exists in
     * another category (measured on the real provider: packages 60–100%, the rest at most 11%).
     */
    fun lineup(rows: List<LineupRow>, rules: Rules = this.rules): List<LineupChannel> =
        rows.groupBy { it.country }.values.flatMap { lineupOfCountry(it, rules) }

    private fun lineupOfCountry(rows: List<LineupRow>, rules: Rules): List<LineupChannel> {
        val themeOf = HashMap<Int, MutableSet<String>>()
        var category: String? = null
        var section: String? = null
        val channels = rows.filter { r ->
            if (r.channel.categoryId != category) { category = r.channel.categoryId; section = null }
            val isHeading = heading.containsMatchIn(r.channel.name)
            if (isHeading) section = theme(r.channel.name)
            else themeOf.getOrPut(r.channel.streamId) { mutableSetOf() } += listOfNotNull(section, theme(r.categoryName), themeOfName(r.channel.name))
            !isHeading
        }.map { it.channel }

        val groups = groups(channels, rules)
        val real = groups.filter { g -> g.any { !it.epgChannelId.isNullOrBlank() } || g.distinctBy { it.categoryId }.size > 1 }
            .flatten().groupingBy { it.categoryId }.eachCount()
        val packages = channels.groupingBy { it.categoryId }.eachCount().filter { (id, n) -> (real[id] ?: 0) * 2 >= n }.keys
        return groups.filter { g -> g.any { it.categoryId in packages } }.map { g ->
            LineupChannel(
                // The first with a guide, so what's on now shows whenever any version knows it.
                channel = g.firstOrNull { !it.epgChannelId.isNullOrBlank() } ?: g.first(),
                versions = g,
                themes = g.flatMapTo(mutableSetOf()) { themeOf[it.streamId].orEmpty() },
            )
        }
    }
}
