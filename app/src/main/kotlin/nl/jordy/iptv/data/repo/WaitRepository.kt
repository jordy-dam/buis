package nl.jordy.iptv.data.repo

import android.util.Log
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.SearchEntity
import nl.jordy.iptv.data.db.WaitEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.xtream.ContentType
import javax.inject.Inject
import javax.inject.Singleton

/** The pure part of "Laat weten als hij er is": which search hits count as new. */
object Waits {
    private val TYPES = setOf(ContentType.MOVIE.name, ContentType.SERIES.name)

    fun key(type: String, id: Int) = "$type:$id"

    /**
     * What [hits] holds of films and series, as stored in [WaitEntity.known]: their ids, and what makes them
     * the same title ([identity]), so another language version of a film that was already there isn't new.
     */
    fun known(hits: List<SearchEntity>, identity: (SearchEntity) -> List<String> = { emptyList() }): String =
        hits.filter { it.type in TYPES }.flatMap { listOf(key(it.type, it.itemId)) + identity(it) }.distinct().joinToString(",")

    /** A film is the same title by TMDB id, or else by name and year; a series by name and year. */
    fun movieIdentity(name: String, year: Int?, tmdbId: Int?) = listOfNotNull(tmdbId?.let { "TMDB:$it" }, "FILM:${name.lowercase()}|$year")
    fun seriesIdentity(name: String, year: Int?) = listOf("SERIE:${name.lowercase()}|$year")

    /**
     * The best hit that wasn't [known] when the wait started, nor a version of something that was: films before series, then titles that start
     * with the term, then the shortest title (closest to what was typed). Null while nothing new is there.
     */
    fun firstNew(hits: List<SearchEntity>, known: String, term: String, identity: (SearchEntity) -> List<String> = { emptyList() }): SearchEntity? {
        val old = known.split(',').filter { it.isNotEmpty() }.toSet()
        val t = term.trim().lowercase()
        return hits.filter { it.type in TYPES && key(it.type, it.itemId) !in old && identity(it).none { id -> id in old } }
            .sortedWith(compareBy({ it.type != ContentType.MOVIE.name }, { !it.title.lowercase().startsWith(t) }, { it.title.length }))
            .firstOrNull()
    }
}

/** [Waits.movieIdentity] / [Waits.seriesIdentity] for the films and series among [hits], looked up once. */
internal suspend fun identities(db: AppDatabase, hits: List<SearchEntity>): (SearchEntity) -> List<String> {
    val dao = db.catalog()
    val movies = hits.filter { it.type == ContentType.MOVIE.name }.map { it.itemId }.distinct().chunked(500)
        .flatMap { dao.moviesByIds(it) }.associate { it.streamId to Waits.movieIdentity(it.name, it.year, it.tmdbId) }
    val series = hits.filter { it.type == ContentType.SERIES.name }.map { it.itemId }.distinct().chunked(500)
        .flatMap { dao.seriesByIds(it) }.associate { it.seriesId to Waits.seriesIdentity(it.name, it.year) }
    return { h -> (if (h.type == ContentType.MOVIE.name) movies[h.itemId] else series[h.itemId]).orEmpty() }
}

/**
 * After a catalog sync: every open wait of every profile searches again, and a film or series that wasn't
 * there when it started is written down as found. A kids profile skips adult categories. Only the
 * database, so a test can run it after a real sync.
 */
class WaitCheck(private val db: AppDatabase) {
    private suspend fun hits(term: String): List<SearchEntity> {
        val match = SearchRanking.matchExpression(term) ?: return emptyList()
        return db.search().match(match, emptyList(), limit = 600)
    }

    suspend fun run() {
        val open = db.waits().open().takeIf { it.isNotEmpty() } ?: return
        val dao = db.catalog()
        val kids = db.profiles().all().filter { it.kids }.map { it.id }.toSet()
        val adult = if (open.any { it.profileId in kids }) ContentType.entries.associateWith { dao.adultCategoryIds(it).toSet() } else emptyMap()
        for (w in open) {
            var hits = hits(w.term)
            if (w.profileId in kids) hits = hits.filterNot { h -> h.categoryId in adult[ContentType.valueOf(h.type)].orEmpty() }
            val hit = Waits.firstNew(hits, w.known, w.term, identities(db, hits)) ?: continue
            val image = when (hit.type) {
                ContentType.MOVIE.name -> dao.moviesByIds(listOf(hit.itemId)).firstOrNull()?.posterUrl
                else -> dao.seriesByIds(listOf(hit.itemId)).firstOrNull()?.coverUrl
            }
            Log.i("BUIS-wait", "\"${w.term}\" found: ${hit.type} ${hit.itemId} \"${hit.title}\"")
            db.waits().upsert(w.copy(foundType = hit.type, foundId = hit.itemId, foundTitle = hit.title, foundImage = image))
        }
    }
}

/** "Laat weten als hij er is", per profile: searches that wait for a film or series to arrive. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class WaitRepository @Inject constructor(
    private val db: AppDatabase,
    private val profiles: ProfileRepository,
) {
    val waits: Flow<List<WaitEntity>> = profiles.current.filterNotNull().flatMapLatest { db.waits().observe(it.id) }

    private suspend fun hits(term: String): List<SearchEntity> {
        val match = SearchRanking.matchExpression(term) ?: return emptyList()
        return db.search().match(match, emptyList(), limit = 600)
    }

    /** Remembers what the term already finds, so only what arrives later counts. */
    suspend fun add(term: String) {
        val t = term.trim().replace(Regex("""\s+"""), " ")
        if (t.length < 2) return
        val hits = hits(t)
        db.waits().upsert(WaitEntity(profiles.currentId(), t, System.currentTimeMillis(), Waits.known(hits, identities(db, hits))))
    }

    suspend fun remove(term: String) = db.waits().delete(profiles.currentId(), term)

    /** After a catalog sync: see [WaitCheck]. */
    suspend fun check() = WaitCheck(db).run()
}
