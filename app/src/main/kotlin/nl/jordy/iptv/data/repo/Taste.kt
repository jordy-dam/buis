package nl.jordy.iptv.data.repo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.TasteFilmRow
import nl.jordy.iptv.data.db.TasteVoteEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.xtream.ContentType
import nl.jordy.iptv.data.xtream.NameParser
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * "Voor jou", on the device only. Every thumb up adds weight to the film's genres, director and
 * first actors, every thumb down takes some off (the Matchmaker weights: +3 and −2). A film not yet
 * seen scores the sum of its features' weights; the provider's rating only breaks ties.
 *
 * Feature strength: director 1.5, genre 1.0 (shared out over a film's genres, so "Actie, Avontuur,
 * Komedie, Familie" doesn't win on count), each of the first [CAST] actors 0.6. Length (kort under
 * 95 min, lang over 140) and period (decade, "voor 1980" before that) weigh 0.5 each, and only
 * nudge: a film needs a liked genre, director or actor to be suggested at all, so "also from the
 * nineties" alone never is a reason.
 *
 * Old films (before [OLD_BEFORE]) only come when the profile liked two or more from that period: one
 * liked classic would otherwise pull its director's and actors' whole filmography from that time.
 * Ahead of the taste ranking: the next parts of a series of films the profile saw or liked
 * ("Toy Story" seen → "Toy Story 2", "Toy Story 3"), then what it marked "Wil ik zien".
 */
object Taste {
    const val LIKE = 1
    const val DISLIKE = -1
    const val UNKNOWN = 0
    /** "Wil ik zien": heard of it, looks good, can't judge it yet. Shows in "voor jou" until watched, weighs a third of a thumb. */
    const val WANT = 2
    /** "Superleuk": a favourite of favourites. Weighs more than a thumb and is named first as the reason. */
    const val SUPER = 3

    /** A thumb up, ordinary or super. */
    fun isLike(vote: Int) = vote == LIKE || vote == SUPER

    private const val LIKE_WEIGHT = 3.0
    private const val SUPER_WEIGHT = 5.0
    private const val DISLIKE_WEIGHT = -2.0
    private const val WANT_WEIGHT = 1.0
    private const val DIRECTOR = 1.5
    private const val ACTOR = 0.6
    private const val CAST = 4
    private const val LENGTH = 0.5
    private const val PERIOD = 0.5
    const val SHORT_SECS = 95 * 60
    const val LONG_SECS = 140 * 60
    /** Per rating point above or below 6.5: enough to order equals, never to beat a shared feature. */
    private const val RATING = 0.15

    data class Film(
        val key: String,
        val streamId: Int,
        val title: String,
        val posterUrl: String?,
        val year: Int?,
        val rating: Double?,
        val genres: List<String>,
        val directors: List<String>,
        val cast: List<String>,
        val versions: Int = 1,
        val durationSecs: Int? = null,
        /** "2003-05-15", for the order of a film series. */
        val released: String? = null,
    )

    data class Vote(val film: Film, val vote: Int)

    /** [because]: the liked film it resembles; [sequelOf]: the part before it that was seen; [wanted]: marked "Wil ik zien". */
    data class Suggestion(val film: Film, val score: Double, val because: String?, val sequelOf: String? = null, val wanted: Boolean = false)

    /** "kort", "lang" or null for the middle (and unknown). */
    fun length(secs: Int?): String? = when {
        secs == null || secs <= 0 -> null
        secs < SHORT_SECS -> "kort"
        secs > LONG_SECS -> "lang"
        else -> null
    }

    /** "1990", "2010"… per decade; everything before 1980 is one period. */
    fun period(year: Int?): String? = when {
        year == null || year < 1900 -> null
        year < 1980 -> "voor 1980"
        else -> "${year / 10 * 10}"
    }

    /** Feature → strength for one film. */
    fun features(f: Film): Map<String, Double> = buildMap {
        val g = if (f.genres.isEmpty()) 0.0 else 1.0 / sqrt(f.genres.size.toDouble())
        f.genres.forEach { put("g:${it.lowercase()}", g) }
        f.directors.forEach { put("d:${it.lowercase()}", DIRECTOR) }
        f.cast.take(CAST).forEach { put("c:${it.lowercase()}", ACTOR) }
        length(f.durationSecs)?.let { put("l:$it", LENGTH) }
        period(f.year)?.let { put("p:$it", PERIOD) }
    }

    /** Genre, director, actors: what a film is, as opposed to how long or how old. */
    private fun isCore(key: String) = key.startsWith("g:") || key.startsWith("d:") || key.startsWith("c:")

    /** The profile's taste: feature → weight from all its thumbs. "Ken ik niet" adds nothing. */
    fun weights(votes: List<Vote>): Map<String, Double> {
        val w = HashMap<String, Double>()
        for (v in votes) {
            val sign = when (v.vote) {
                LIKE -> LIKE_WEIGHT
                SUPER -> SUPER_WEIGHT
                DISLIKE -> DISLIKE_WEIGHT
                WANT -> WANT_WEIGHT
                else -> continue
            }
            features(v.film).forEach { (k, s) -> w[k] = (w[k] ?: 0.0) + sign * s }
        }
        return w
    }

    fun score(f: Film, weights: Map<String, Double>): Double {
        val taste = features(f).entries.sumOf { (k, s) -> (weights[k] ?: 0.0) * s }
        val r = f.rating?.takeIf { it > 0 }?.let { (it.coerceAtMost(10.0) - 6.5) * RATING } ?: 0.0
        return taste + r
    }

    /**
     * The best films not voted on and not in [exclude] (watched or started). Only films that share
     * a genre, director or actor the profile liked: with nothing to go on there is no suggestion.
     */
    fun suggest(candidates: List<Film>, votes: List<Vote>, exclude: Set<String>, limit: Int = 20): List<Suggestion> {
        val voted = votes.mapTo(HashSet()) { it.film.key }
        val sequels = sequels(candidates, votes, exclude)
        val taken = sequels.mapTo(HashSet()) { it.film.key }
        // Marked "Wil ik zien" and not watched yet: this is where they can be found again. Only in
        // its own row: a wanted film is no series suggestion.
        val own = candidates.mapTo(HashSet()) { it.key }
        val wanted = votes.asSequence().filter { it.vote == WANT && it.film.key in own && it.film.key !in exclude && it.film.key !in taken }
            .take(MAX_WANTED).map { Suggestion(it.film, 0.0, null, wanted = true) }.toList()
        taken += wanted.map { it.film.key }
        if (votes.none { isLike(it.vote) || it.vote == WANT }) return (sequels + wanted).take(limit)
        // Only a real thumb up is named as the reason: "omdat je X leuk vond" isn't true of a "wil ik zien".
        // Superleuk first: on a tie in common features, that one is named.
        val liked = votes.filter { isLike(it.vote) }.sortedByDescending { it.vote == SUPER }.map { it.film }
        val weights = weights(votes)
        val likedPeriods = votes.filter { isLike(it.vote) || it.vote == WANT }.mapNotNull { period(it.film.year) }.groupingBy { it }.eachCount()
        val byTaste = candidates.asSequence()
            .filter { it.key !in voted && it.key !in exclude && it.key !in taken }
            .filter { f -> f.year == null || f.year >= OLD_BEFORE || (likedPeriods[period(f.year)] ?: 0) >= OLD_LIKES }
            .mapNotNull { f ->
                val positive = features(f).entries.filter { isCore(it.key) }.sumOf { (k, s) -> ((weights[k] ?: 0.0) * s).coerceAtLeast(0.0) }
                if (positive <= 0.0) return@mapNotNull null
                val s = score(f, weights)
                if (s <= 0.0) null else f to s
            }
            .sortedByDescending { it.second }
            // Variety: one liked Clint Eastwood film must not fill the row with his filmography.
            .let { ranked -> val perDirector = HashMap<String, Int>(); ranked.filter { (f, _) -> f.directors.none { (perDirector[it.lowercase()] ?: 0) >= PER_DIRECTOR }.also { ok -> if (ok) f.directors.forEach { d -> perDirector.merge(d.lowercase(), 1, Int::plus) } } } }
            .take(limit)
            .map { (f, s) -> Suggestion(f, s, because(f, liked)) }
            .toList()
        return (sequels + wanted + byTaste).take(limit)
    }

    /**
     * Later parts of film series the profile watched (in [exclude]) or liked, not seen yet, lowest
     * part first, at most [MAX_PARTS] per series. A series with a part someone disliked is left alone.
     */
    fun sequels(candidates: List<Film>, votes: List<Vote>, exclude: Set<String>): List<Suggestion> {
        val voted = votes.associate { it.film.key to it.vote }
        val seen = candidates.filter { it.key in exclude } + votes.filter { isLike(it.vote) }.map { it.film }
        if (seen.isEmpty()) return emptyList()
        // Per series: the parts seen, and the title of the first one, for the reason line.
        val seenParts = HashMap<String, MutableMap<Int, String>>()
        seen.forEach { f -> part(f.title, f.year)?.let { (base, n) -> seenParts.getOrPut(base) { sortedMapOf() }[n] = f.title } }
        val disliked = votes.filter { it.vote == DISLIKE }.mapNotNullTo(HashSet()) { part(it.film.title, it.film.year)?.first }
        return candidates.asSequence()
            .filter { it.key !in exclude && voted[it.key].let { v -> v == null || v == WANT || v == UNKNOWN } }
            .mapNotNull { f -> part(f.title, f.year)?.let { (base, n) -> Triple(f, base, n) } }
            .filter { (_, base, n) -> base !in disliked && seenParts[base]?.let { parts -> n > parts.keys.min() && n !in parts } == true }
            .groupBy { it.second }.values
            .flatMap { parts -> parts.sortedBy { it.third }.distinctBy { it.third }.take(MAX_PARTS) }
            .map { (f, base, _) -> Suggestion(f, 0.0, null, sequelOf = seenParts.getValue(base).values.first()) }
            .toList()
    }

    /**
     * "Toy Story 2" → ("toy story", 2), "The Godfather Part II" → ("the godfather", 2), "Kill Bill:
     * Vol. 1" → ("kill bill", 1), "Dune: Part Two" → ("dune", 2); a title without a number is part 1.
     * Numbers over [MAX_PART] aren't parts ("Blade Runner 2049"). Null for a title too short to match on.
     */
    fun part(title: String, year: Int?): Pair<String, Int>? {
        val t = displayTitle(title, year).lowercase().trim()
        partPattern.matchEntire(t)?.let { m ->
            val base = m.groupValues[1].trim(' ', ':', '-', ',', '.', '–')
            val n = m.groupValues[2].let { it.toIntOrNull() ?: partWords[it] }
            if (n != null && n in 1..MAX_PART && base.length >= MIN_BASE) return base to n
        }
        return t.takeIf { it.length >= MIN_BASE }?.let { it to 1 }
    }

    private val partWords = mapOf(
        "i" to 1, "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "een" to 1, "twee" to 2, "drie" to 3,
    )
    private val partPattern = Regex(
        """^(.+?)[\s:,.\-–]+(?:part|deel|chapter|hoofdstuk|vol\.?|volume|episode)?\s*(\d{1,2}|viii|vii|vi|iv|ix|v|iii|ii|i|one|two|three|four|five|een|twee|drie)(?:\s*[:\-–]\s*.+)?$""",
    )
    private const val MAX_PART = 12
    private const val MIN_BASE = 3
    private const val MAX_PARTS = 3
    private const val MAX_WANTED = 5
    /** At most this many films by one director in the taste ranking. */
    private const val PER_DIRECTOR = 2
    /** Films from before this year need [OLD_LIKES] liked films from their period to be suggested. */
    const val OLD_BEFORE = 1990
    private const val OLD_LIKES = 2

    /** The liked film this one has most in common with (genre, director, actors), for "Omdat je X leuk vond". */
    fun because(f: Film, liked: List<Film>): String? {
        val mine = features(f).filterKeys(::isCore)
        return liked.map { l -> l to features(l).entries.sumOf { (k, s) -> (mine[k] ?: 0.0) * s } }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first?.title
    }

    /**
     * Ten films for "Leer mijn smaak", already voted ones never again: [HITS] hits (recent and
     * carried widely), [CLASSICS] classics (rated 7.5 or more, from [classicUntil] or before) and
     * the rest from genres the round doesn't cover yet, mixed so the kinds take turns. Each kind is
     * a random pick among its best [POOL], so a second round brings other films. A kind the catalog
     * can't fill is filled from the genre spread. [needsPoster]: for series, whose poster can't be looked up
     * like a film's; leaving films out would drop most of the catalog (2027-01-01).
     */
    fun probes(candidates: List<Film>, votedKeys: Set<String>, count: Int = 10, random: Random = Random.Default, thisYear: Int = java.time.Year.now().value, classicUntil: Int = CLASSIC_UNTIL, needsPoster: Boolean = false): List<Film> {
        // Real genres only, for every kind: a "genre" with a handful of titles is a recording ("F10",
        // "Kids"), and "TV Film" is mostly shows (wrestling), not films anyone has an opinion about.
        val usable = candidates.filter { it.key !in votedKeys && it.genres.isNotEmpty() && (it.posterUrl != null || !needsPoster) && (it.rating ?: 0.0) >= 6.0 }
        val genreSize = usable.groupingBy { it.genres.first().lowercase() }.eachCount()
        val pool = usable.filter { f -> f.genres.none { it.lowercase() in notFilms } && (genreSize[f.genres.first().lowercase()] ?: 0) >= MIN_GENRE_FILMS }
        val seen = HashSet<String>()
        fun best(films: List<Film>, order: Comparator<Film>, n: Int): List<Film> =
            films.filter { it.key !in seen }.sortedWith(order).take(POOL).shuffled(random).take(n).onEach { seen += it.key }

        val hits = best(
            pool.filter { (it.year ?: 0) >= thisYear - HIT_YEARS },
            compareByDescending<Film> { it.versions }.thenByDescending { it.rating ?: 0.0 }, HITS,
        )
        val classics = best(
            // A classic is a feature film: high-rated documentaries and concert recordings aren't.
            pool.filter { f -> (f.rating ?: 0.0) >= CLASSIC_RATING && f.year != null && f.year <= classicUntil && f.genres.none { it.lowercase() in notFeature } },
            // Widely carried first: the highest rated old films are often obscure ones with few votes.
            compareByDescending<Film> { it.versions }.thenByDescending { it.rating ?: 0.0 }, CLASSICS,
        )
        // The rest: one film per genre the round has no film of yet, then any genre.
        val covered = (hits + classics).flatMap { it.genres }.mapTo(HashSet()) { it.lowercase() }
        val known = compareByDescending<Film> { it.versions }.thenByDescending { it.rating ?: 0.0 }
        val spread = mutableListOf<Film>()
        val byGenre = pool.groupBy { it.genres.first().lowercase() }
        val genres = byGenre.keys.filter { it !in covered }.shuffled(random) + byGenre.keys.filter { it in covered }.shuffled(random)
        // Round after round over the genres, until the ten are there or the pool is used up.
        while (hits.size + classics.size + spread.size < count) {
            val before = spread.size
            for (g in genres) {
                if (hits.size + classics.size + spread.size >= count) break
                spread += best(byGenre.getValue(g), known, 1)
            }
            if (spread.size == before) break
        }
        // Take turns: hit, classic, genre, hit, …
        val queues = listOf(hits.toMutableList(), classics.toMutableList(), spread.toMutableList())
        val picked = mutableListOf<Film>()
        while (picked.size < count && queues.any { it.isNotEmpty() }) {
            for (q in queues) {
                q.removeFirstOrNull()?.let { picked += it }
                if (picked.size == count) break
            }
        }
        return picked
    }

    private const val HITS = 4
    private const val CLASSICS = 3
    /** A hit came out in the last ten years. */
    private const val HIT_YEARS = 10
    private const val CLASSIC_RATING = 7.5
    const val CLASSIC_UNTIL = 2005
    /** Series had their great years later (The Wire to Breaking Bad and beyond). */
    const val SERIES_CLASSIC_UNTIL = 2015
    /** Each kind picks at random among its best few, so rounds differ but stay well known. */
    private const val POOL = 15
    private const val MIN_GENRE_FILMS = 15
    /** Titles a genre needs in the catalog to be named in "Mijn smaak". */
    const val REAL_GENRE = 15
    private val notFilms = setOf("tv film", "tv movie", "tv-film")
    private val notFeature = setOf("documentaire", "documentary", "muziek", "music", "reality", "kids", "kinderen", "talk", "news", "nieuws", "soap")

    /** What "Mijn smaak" shows: the strongest pulls and pushes, in words. */
    data class Summary(
        val likes: Int,
        val dislikes: Int,
        val wants: Int,
        val genres: List<String>,
        val avoid: List<String>,
        val directors: List<String>,
        val actors: List<String>,
        val period: String?,
        val length: String?,
    ) {
        val empty get() = likes + dislikes + wants == 0
    }

    /**
     * [realGenres]: genres that are more than a label on a few recordings ("Smackdown", a Greek
     * provider tag); null shows every genre. Weights keep them either way, they're just not worth saying.
     */
    fun summary(votes: List<Vote>, realGenres: Set<String>? = null): Summary {
        val w = weights(votes).filterKeys { k -> !k.startsWith("g:") || realGenres == null || k.removePrefix("g:") in realGenres }
        fun top(prefix: String, n: Int, positive: Boolean = true) = w.entries
            .filter { it.key.startsWith(prefix) && if (positive) it.value > 0 else it.value < 0 }
            .sortedBy { if (positive) -it.value else it.value }
            .take(n).map { label(it.key.removePrefix(prefix)) }
        return Summary(
            likes = votes.count { isLike(it.vote) },
            dislikes = votes.count { it.vote == DISLIKE },
            wants = votes.count { it.vote == WANT },
            genres = top("g:", 5),
            avoid = top("g:", 3, positive = false),
            directors = top("d:", 3),
            actors = top("c:", 3),
            period = top("p:", 1).firstOrNull()?.let { p ->
                // "1990" → "jaren 90"; from 2000 on "jaren 10" is ambiguous, so "2010–2019".
                p.toIntOrNull()?.let { d -> if (d < 2000) "jaren ${d % 100}" else "$d–${d + 9}" } ?: p.lowercase()
            },
            length = top("l:", 1).firstOrNull()?.let { if (it == "Kort") "korte films" else "lange films" },
        )
    }

    /** "christopher nolan" → "Christopher Nolan"; keys are stored lower case. */
    private fun label(key: String) = key.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    /** The provider's rating as people read it here: "★ 7,8"; null when there is none (0 or missing). */
    fun ratingLabel(rating: Double?): String? =
        rating?.takeIf { it > 0 }?.coerceAtMost(10.0)?.let { "★ " + "%.1f".format(java.util.Locale.forLanguageTag("nl"), it) }

    /** "The Dark Knight 4K - 2008" → "The Dark Knight": the provider's labels and year don't belong in a sentence. */
    fun displayTitle(raw: String, year: Int? = null): String {
        val clean = NameParser.parse(raw.replace(trailingYear, "")).title.replace(trailingYear, "").trim().ifEmpty { raw }
        // "Raging Bull 1980" with year 1980: the year shows next to it already. "Blade Runner 2049" (2017) keeps it.
        return if (year != null && clean.endsWith(" $year")) clean.removeSuffix(" $year").trim() else clean
    }

    private val trailingYear = Regex("""\s*[-(]\s*(19|20)\d{2}\)?\s*$""")

    /** "Christopher Nolan, Emma Thomas" → names; providers separate with commas, sometimes slashes. */
    fun names(raw: String?): List<String> = raw.orEmpty().split(',', '/', '|').map { it.trim() }.filter { it.length >= 2 }.distinct()

    /** The provider's year, or the one at the end of its title ("The Dark Knight 4K - 2008"). */
    fun yearOf(year: Int?, title: String): Int? = year?.takeIf { it > 1900 }
        ?: trailingYear.find(title)?.value?.filter(Char::isDigit)?.toIntOrNull()

    fun film(r: TasteFilmRow) = Film(
        key = r.filmKey, streamId = r.streamId, title = r.name, posterUrl = r.posterUrl, year = yearOf(r.year, r.name), rating = r.rating,
        genres = Genres.split(r.genre), directors = names(r.director), cast = names(r.cast), versions = r.versions, durationSecs = r.durationSecs, released = r.releaseDate,
    )
}

@Singleton
class TasteRepository @Inject constructor(
    private val db: AppDatabase,
    private val profiles: ProfileRepository,
) {
    private val dao = db.taste()

    @OptIn(ExperimentalCoroutinesApi::class)
    val votes: Flow<List<TasteVoteEntity>> = profiles.currentId.flatMapLatest { dao.observe(it) }

    /**
     * "Films voor jou" / "Series voor jou" for the watching profile, recomputed when a vote, the
     * profile's countries or what it watched change (a film seen leaves the row at once). One taste:
     * a thumb for a series counts for films too, and back.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun suggestions(type: ContentType): Flow<List<Taste.Suggestion>> = combine(
        profiles.currentId, profiles.prefs, votes,
        profiles.currentId.flatMapLatest { db.playback().watched(it) },
        // Live zapping writes the log too: only a film or episode started counts, so the row isn't redone per zap.
        profiles.currentId.flatMapLatest { db.watchLog().since(it, 0) }.map { rows -> rows.count { it.type != ContentType.LIVE } }.distinctUntilChanged(),
    ) { id, p, v, _, _ -> Triple(id, p, v) }
        .mapLatest { (id, p, v) ->
            withContext(Dispatchers.Default) {
                // No thumbs yet still gives the next parts of what was watched.
                Taste.suggest(candidates(type, p.preferredCountries.toList(), p.hideAdult), voted(v), watched(type, id))
            }
        }

    /**
     * [count] picks at random from the [pool] best suggestions, for the screensaver: more than the row on Home
     * shows, so they differ every evening. Never adult titles: nobody chose to have these on the screen.
     */
    suspend fun surprises(type: ContentType, count: Int, pool: Int = 60): List<Taste.Film> = withContext(Dispatchers.Default) {
        val profile = profiles.currentId()
        val countries = profiles.currentPrefs().preferredCountries.toList()
        Taste.suggest(candidates(type, countries, hideAdult = true), voted(dao.all(profile)), watched(type, profile), pool)
            .shuffled().take(count).map { it.film }
    }

    /** "Meer zoals deze" for the film playing, itself first; only that one when its details are unknown. */
    suspend fun moreLike(streamId: Int, title: String): List<MoreLikeThis.Match> = withContext(Dispatchers.Default) {
        val p = profiles.currentPrefs()
        val film = dao.filmsById(listOf(streamId)).firstOrNull()?.let(Taste::film)
            ?: Taste.Film(keyOf(ContentType.MOVIE, streamId).orEmpty(), streamId, title, null, null, null, emptyList(), emptyList(), emptyList())
        val disliked = dao.all(profiles.currentId()).filter { it.vote == Taste.DISLIKE }.mapTo(HashSet()) { it.filmKey }
        listOf(MoreLikeThis.Match(film, part = false)) + MoreLikeThis.pick(film, candidates(ContentType.MOVIE, p.preferredCountries.toList(), p.hideAdult), disliked)
    }

    /** Ten films or series to swipe for the watching profile. */
    suspend fun probes(type: ContentType = ContentType.MOVIE, count: Int = 10): List<Taste.Film> = withContext(Dispatchers.Default) {
        val p = profiles.currentPrefs()
        val votedKeys = dao.all(profiles.currentId()).mapTo(HashSet()) { it.filmKey }
        Taste.probes(
            candidates(type, p.preferredCountries.toList(), p.hideAdult), votedKeys, count,
            classicUntil = if (type == ContentType.SERIES) Taste.SERIES_CLASSIC_UNTIL else Taste.CLASSIC_UNTIL,
            needsPoster = type == ContentType.SERIES,
        )
    }

    suspend fun vote(id: Int, title: String, vote: Int, key: String? = null, type: ContentType = ContentType.MOVIE) {
        val profile = profiles.currentId()
        val k = key ?: keyOf(type, id) ?: return
        // "Wil ik zien" stays out of Favorieten (Jordy, 2026-11-25): it shows in "voor jou" until watched.
        dao.upsert(TasteVoteEntity(profile, k, id, title, vote, System.currentTimeMillis(), type))
    }

    /** Takes back the thumb on this film or series (pressing the lit thumb again). */
    suspend fun clearVote(id: Int, type: ContentType = ContentType.MOVIE) {
        val k = keyOf(type, id) ?: return
        dao.delete(profiles.currentId(), k)
    }

    /** The watching profile's thumb on this film (any of its versions), live; null when none. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun voteFor(id: Int, type: ContentType = ContentType.MOVIE): Flow<Int?> = votes.mapLatest { v ->
        val k = keyOf(type, id) ?: return@mapLatest null
        v.firstOrNull { it.filmKey == k }?.vote
    }

    /** Thumbs for many films at once, by stream id: the watch history's rows. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun votesFor(ids: Flow<List<Int>>): Flow<Map<Int, Int>> = combine(ids, votes) { i, v -> i to v }.mapLatest { (ids, v) ->
        val byKey = v.filter { it.type == ContentType.MOVIE }.associate { it.filmKey to it.vote }
        ids.distinct().mapNotNull { id -> keyOf(ContentType.MOVIE, id)?.let { k -> byKey[k]?.let { id to it } } }.toMap()
    }

    suspend fun hasVoted(id: Int, type: ContentType = ContentType.MOVIE): Boolean {
        val key = keyOf(type, id) ?: return false
        return dao.count(profiles.currentId(), key) > 0
    }

    /** "Mijn smaak" for the watching profile. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val summary: Flow<Taste.Summary> = votes.mapLatest { v ->
        withContext(Dispatchers.Default) {
            val p = profiles.currentPrefs()
            val all = candidates(ContentType.MOVIE, p.preferredCountries.toList(), p.hideAdult) + candidates(ContentType.SERIES, p.preferredCountries.toList(), p.hideAdult)
            val real = all.flatMap { it.genres }.groupingBy { it.lowercase() }.eachCount().filterValues { it >= Taste.REAL_GENRE }.keys
            Taste.summary(voted(v), real)
        }
    }

    /** "Smaak wissen": every thumb of the watching profile, "Wil ik zien" included. */
    suspend fun reset() = dao.clear(profiles.currentId())

    private suspend fun keyOf(type: ContentType, id: Int) = if (type == ContentType.SERIES) dao.seriesKey(id) else dao.filmKey(id)

    private suspend fun candidates(type: ContentType, countries: List<String>, hideAdult: Boolean) =
        (if (type == ContentType.SERIES) dao.series(countries, hideAdult) else dao.films(countries, hideAdult)).map(Taste::film)

    private suspend fun watched(type: ContentType, profile: Long) =
        (if (type == ContentType.SERIES) dao.watchedSeriesKeys(profile) else dao.watchedKeys(profile)).toSet()

    private suspend fun voted(v: List<TasteVoteEntity>): List<Taste.Vote> {
        val (series, films) = v.partition { it.type == ContentType.SERIES }
        val byId = dao.filmsById(films.map { it.streamId }).associateBy { "m${it.streamId}" } +
            dao.seriesById(series.map { it.streamId }).associateBy { "s${it.streamId}" }
        return v.map { e ->
            // Details that never came still count as voted, so it isn't suggested or swiped again.
            val row = byId[(if (e.type == ContentType.SERIES) "s" else "m") + e.streamId]
            val film = row?.let(Taste::film)?.copy(key = e.filmKey)
                ?: Taste.Film(e.filmKey, e.streamId, e.title, null, null, null, emptyList(), emptyList(), emptyList())
            Taste.Vote(film, e.vote)
        }
    }
}
