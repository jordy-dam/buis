package nl.jordy.iptv.data.repo

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.settings.UserPrefs

/** A search you don't have to type: [query] is what goes in the field, [film] lends its picture to the background. */
data class SearchIdea(val query: String, val title: String, val facts: String, val text: String, val film: MovieEntity?)

/** Zoeken before you type: the people this profile likes, then well-known ones, and years. Only what has films here. */
@Singleton
class SearchIdeas @Inject constructor(private val db: AppDatabase, private val profiles: ProfileRepository, private val taste: TasteRepository) {
    data class Ideas(val people: List<SearchIdea> = emptyList(), val periods: List<SearchIdea> = emptyList()) {
        /** A film everyone knows, for behind the screen: another one every day. */
        fun background(day: Long): MovieEntity? = people.mapNotNull { it.film }.let { films -> if (films.isEmpty()) null else films[Math.floorMod(day, films.size)] }
    }

    /** What the ideas were made from: while that is the same, opening Zoeken again doesn't go through every cast again. */
    private data class Source(val syncedAt: Long?, val countries: Set<String>, val kids: Boolean, val names: List<String>, val period: String?, val day: LocalDate)
    @Volatile private var last: Triple<Source, Long, Ideas>? = null

    suspend fun load(): Ideas = withContext(Dispatchers.Default) {
        val prefs = profiles.currentPrefs()
        val liked = taste.summary.first()
        val source = Source(db.syncInfo().get()?.lastSyncAt, prefs.preferredCountries, prefs.hideAdult, liked.directors + liked.actors, liked.period, LocalDate.now())
        val now = System.currentTimeMillis()
        last?.let { (of, at, ideas) -> if (of == source && now - at in 0..KEEP_MS) return@withContext ideas }
        make(prefs, liked).also { last = Triple(source, now, it) }
    }

    private suspend fun make(prefs: UserPrefs, liked: Taste.Summary): Ideas {
        val countries = prefs.preferredCountries.toList()
        val people = ArrayList<SearchIdea>()
        for (name in names(liked.directors + liked.actors, kids = prefs.hideAdult)) {
            if (people.size == MAX_PEOPLE) break
            val rows = db.catalog().moviesByPerson("%$name%", countries).filterNot { prefs.hideAdult && it.adult == true }
            val person = PeopleSearch.group(rows, name, max = 1, perPerson = Int.MAX_VALUE).firstOrNull()?.takeIf { it.movies.size >= MIN_FILMS } ?: continue
            people += SearchIdea(name, name, "${if (person.director) "Regie" else "Speelt mee"} · ${person.movies.size} films", titles(person.movies), person.movies.firstOrNull { it.posterUrl != null })
        }
        val periods = periods(LocalDate.now().year, liked.period).mapNotNull { q ->
            val p = PeriodSearch.parse(q) ?: return@mapNotNull null
            val films = db.catalog().moviesInYears(p.from, p.to, countries, prefs.hideAdult)
            if (films.size < MIN_FILMS) null
            // No film with it: the best rated of a year are mostly ones with a handful of votes.
            else SearchIdea(q, q.replaceFirstChar(Char::uppercase), "Films en series", "", null)
        }
        return Ideas(people, periods)
    }

    private fun titles(films: List<MovieEntity>) = films.map { Taste.displayTitle(it.name, it.year) }.distinct().take(5).joinToString(" · ")

    companion object {
        const val MAX_PEOPLE = 10
        /** Film details keep coming in, so not for good. */
        const val KEEP_MS = 3_600_000L
        /** Fewer isn't worth a button. */
        const val MIN_FILMS = 3

        private val KNOWN = listOf(
            "Christopher Nolan", "Tom Hanks", "Quentin Tarantino", "Leonardo DiCaprio", "Steven Spielberg", "Margot Robbie", "Paul Verhoeven",
            "Carice van Houten", "Martin Scorsese", "Denzel Washington", "Ridley Scott", "Meryl Streep", "David Fincher", "Tim Burton",
        )

        /** What the profile likes goes first. Kids get no names picked for grown-ups. */
        fun names(liked: List<String>, kids: Boolean): List<String> = (liked + if (kids) emptyList() else KNOWN).distinctBy { it.lowercase() }

        /** This year and the last, the time the profile likes, then a few decades. */
        fun periods(year: Int, liked: String?): List<String> =
            (listOf("$year", "${year - 1}") + listOfNotNull(liked?.takeIf { PeriodSearch.parse(it) != null }) + listOf("jaren 90", "jaren 80", "2000–2009", "jaren 70"))
                .distinctBy { PeriodSearch.parse(it)?.from to PeriodSearch.parse(it)?.to }.take(5)
    }
}
