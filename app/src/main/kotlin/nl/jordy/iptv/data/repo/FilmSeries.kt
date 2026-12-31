package nl.jordy.iptv.data.repo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.MovieEntity
import java.text.Normalizer
import javax.inject.Inject

/**
 * Films that belong together (The Matrix, Reloaded, Revolutions) in order of release. The provider
 * names no film series, so they are recognised by their titles, and where a title alone says too
 * little ("Love" and "Love Actually") by a shared actor or director.
 */
object FilmSeries {
    /** [released]: "2003-05-15", or just the year. [people]: null while the film's details are unknown. */
    data class Film(val title: String, val released: String? = null, val people: Set<String>? = null)

    /** The indexes of [films] in their new order: a series sits where its first film was, the rest stays. */
    fun order(films: List<Film>): List<Int> {
        val groups = groups(films, loose = false).associateBy { it.min() }
        val grouped = groups.values.flatten().toSet()
        return films.indices.flatMap { i -> groups[i]?.let { sorted(it, films) } ?: if (i in grouped) emptyList() else listOf(i) }
    }

    /** The films whose release date (or cast, to tell whether they belong) has to be looked up first. */
    fun incomplete(films: List<Film>): List<Int> {
        val sure = groups(films, loose = false).flatten().filter { !isFull(films[it].released) }
        val maybe = groups(films, loose = true).flatten().filter { films[it].people == null }
        return (sure + maybe).distinct().sorted()
    }

    /**
     * The indexes in [all] of the other parts of [film]'s series, in no order. Stricter than
     * [order]: that sorts a handful of search results, this goes through the whole catalog, where two
     * words in common say little ("New York Minute", "New York Stories"). So a numbered part, or
     * someone in common.
     */
    fun partsOf(film: Film, all: List<Film>): List<Int> {
        val mine = words(film.title)
        // Taking a title apart is slow and there are thousands: only those that could match at all. As
        // written and without accents, any telling word: "Live Free or Die Hard" starts differently.
        val raw = Taste.displayTitle(film.title).lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { words(it).isNotEmpty() }
        val keys = (mine + raw).distinct().let { all -> all.filter { it.length >= 3 }.ifEmpty { all } }
        val possible = all.indices.filter { i -> keys.any { all[i].title.contains(it, ignoreCase = true) } }
            .associateWith { words(all[it].title) }
        // From part to part: "Matrix Reloaded" and "Matrix Resurrections" only meet in "The Matrix".
        val found = LinkedHashSet<Int>()
        val queue = ArrayDeque(listOf(film to mine))
        while (queue.isNotEmpty()) {
            val (from, fromWords) = queue.removeFirst()
            possible.forEach { (i, w) -> if (i !in found && samePart(from, fromWords, all[i], w) && found.add(i)) queue.add(all[i] to w) }
            // That many isn't a series but a common word whose films happen to share actors: only real numbers count then.
            if (found.size > MAX_SERIES) {
                found.clear()
                possible.keys.filterTo(found) { isNumbered(film, all[it]) }
                break
            }
        }
        return found.toList()
    }

    private fun samePart(a: Film, aw: List<String>, b: Film, bw: List<String>): Boolean {
        if (isNumbered(a, b)) return true
        return a.people.orEmpty().any { it in b.people.orEmpty() } && (related(a, aw, b, bw, loose = false) || holds(aw, bw) || holds(bw, aw))
    }

    /** "Die Hard" inside "Live Free or Die Hard"; one word is too little to go on. */
    private fun holds(short: List<String>, long: List<String>) = short.size >= 2 && long.windowed(short.size).any { it == short }

    /** "Scream" and "Scream 2": one title, another number. */
    private fun isNumbered(a: Film, b: Film): Boolean {
        val pa = Taste.part(a.title, null) ?: return false
        val pb = Taste.part(b.title, null) ?: return false
        return pa.first == pb.first && pa.second != pb.second
    }

    fun isFull(date: String?) = date != null && date.length >= 10

    private fun sorted(group: List<Int>, films: List<Film>): List<Int> {
        val parts = group.associateWith { Taste.part(films[it].title, null) }
        fun number(i: Int) = parts[i]?.second ?: 1
        return when {
            group.all { isFull(films[it].released) } -> group.sortedWith(compareBy({ films[it].released }, ::number))
            // Two parts of one year (Matrix 2 and 3): the part number decides, else they stay as they were.
            group.all { films[it].released != null } -> group.sortedWith(compareBy({ films[it].released!!.take(4) }, ::number))
            parts.values.map { it?.first }.distinct().size == 1 && parts.values.distinct().size == group.size -> group.sortedBy(::number)
            else -> group
        }
    }

    private fun groups(films: List<Film>, loose: Boolean): List<List<Int>> {
        val words = films.map { words(it.title) }
        // Every film is compared with every other: take each title apart once.
        val parts = HashMap<String, Pair<String, Int>?>()
        fun part(title: String) = if (title in parts) parts[title] else Taste.part(title, null).also { parts[title] = it }
        val root = IntArray(films.size) { it }
        fun find(i: Int): Int = if (root[i] == i) i else find(root[i]).also { root[i] = it }
        for (a in films.indices) for (b in a + 1 until films.size) {
            if (related(films[a], words[a], films[b], words[b], loose, ::part)) root[maxOf(find(a), find(b))] = minOf(find(a), find(b))
        }
        return films.indices.groupBy(::find).values.filter { it.size > 1 }
    }

    private fun related(a: Film, aw: List<String>, b: Film, bw: List<String>, loose: Boolean, part: (String) -> Pair<String, Int>? = { Taste.part(it, null) }): Boolean {
        val shared = aw.zip(bw).takeWhile { (x, y) -> x == y }.map { it.first }
        if (shared.isEmpty()) return false
        // "Harry Potter and…", "Mission: Impossible…": two telling words in common.
        if (shared.size >= 2) return true
        val pa = part(a.title)
        val pb = part(b.title)
        // "Scream 2" and "Scream 3".
        if (pa != null && pb != null && pa.second != pb.second && pa.first == pb.first) return true
        // "Matrix" and "Matrix Reloaded": one word, so only with someone in common.
        if (shared.size < minOf(aw.size, bw.size) || shared.joinToString("").length < MIN_BASE) return false
        val ap = a.people ?: return loose
        val bp = b.people ?: return loose
        return ap.any { it in bp }
    }

    /**
     * The telling words, without accents, labels in brackets, numbers and filler: "The Matrix [DTS]" →
     * [matrix], and "2 Fast 2 Furious" and "The Fast and the Furious" are both [fast, furious].
     */
    private fun words(title: String): List<String> =
        Normalizer.normalize(Taste.displayTitle(title).lowercase(), Normalizer.Form.NFD)
            .replace(marksAndLabels, "")
            .split(noWord).filter { it.isNotEmpty() && it !in FILLER && !it.first().isDigit() }

    private val marksAndLabels = Regex("\\p{M}+|\\[[^\\]]*]")
    private val noWord = Regex("[^\\p{L}\\p{N}]+")
    private const val MIN_BASE = 4
    private const val MAX_SERIES = 30
    private val FILLER = setOf("the", "a", "an", "de", "het", "een", "of", "and", "en", "van", "in", "on", "op", "to", "te", "for", "voor", "with", "met", "how", "hoe", "is", "i", "my", "mijn", "you", "je")
}

/** Puts lists of films in [FilmSeries.order], with the dates the device knows or asks the provider for. */
class FilmSeriesOrder @Inject constructor(private val db: AppDatabase, private val library: LibraryRepository) {
    suspend fun movies(list: List<MovieEntity>, fetch: Boolean) = order(list, fetch, { it.streamId }, { it.name }, { it.year })

    /** [fetch]: look up what is missing, only for films that look like part of a series; it is kept afterwards. */
    suspend fun <T> order(list: List<T>, fetch: Boolean, id: (T) -> Int, title: (T) -> String, year: (T) -> Int?): List<T> = withContext(Dispatchers.Default) {
        if (list.size < 2) return@withContext list
        val stored = db.movieInfo().getAll(list.map(id)).associateBy { it.streamId }
        val films = list.mapTo(ArrayList()) { item ->
            val info = stored[id(item)]?.takeIf { !it.failed }
            FilmSeries.Film(title(item), info?.releaseDate ?: (year(item) ?: yearInTitle.find(title(item))?.groupValues?.get(1))?.toString(), info?.let { people(it.cast, it.director) })
        }
        if (fetch) coroutineScope {
            val gate = Semaphore(PARALLEL)
            FilmSeries.incomplete(films).take(MAX_FETCH).map { i -> async { i to gate.withPermit { library.movieInfo(id(list[i])) } } }.awaitAll()
        }.forEach { (i, info) ->
            if (info != null) films[i] = films[i].copy(released = info.releaseDate ?: info.year?.toString() ?: films[i].released, people = people(info.cast, info.director))
        }
        FilmSeries.order(films).map { list[it] }
    }

    private fun people(cast: String?, director: String?) = (Taste.names(cast) + Taste.names(director)).mapTo(HashSet()) { it.lowercase() }

    private companion object {
        /** "Outcome - 2026", "Cape Fear (2026)". */
        val yearInTitle = Regex("""[-(]\s*((?:19|20)\d{2})\)?\s*$""")
        const val PARALLEL = 3
        const val MAX_FETCH = 30
    }
}
