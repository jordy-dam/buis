package nl.jordy.iptv.ui.dream

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.repo.ContinueWatchingRepository
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.repo.Taste
import nl.jordy.iptv.data.repo.TasteRepository
import nl.jordy.iptv.data.xtream.Artwork
import nl.jordy.iptv.data.xtream.ContentType
import javax.inject.Inject
import javax.inject.Singleton

/** One picture of the screensaver. [fresh]: a series with new episodes since the profile last watched it. */
data class Still(val title: String, val url: String, val fresh: Boolean = false)

private val Context.stills by preferencesDataStore("stills")

/**
 * What the screensaver shows: what the profile is watching first, then its favourite films and series,
 * then what it watched before. After every [OWN_IN_A_ROW] of those comes one it hasn't seen, picked at
 * random from what "Voor jou" would suggest; without thumbs or watched films there are none.
 *
 * A series brings its wide picture with the catalog. A film's has to be asked from the provider, so the
 * link is kept for good (also when there is none), and at most [MAX_LOOKUPS] new films are asked each time.
 * The pictures themselves stay in Coil's disk cache, which drops the longest unused when it is full.
 */
@Singleton
class DreamStills @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val profiles: ProfileRepository,
    private val library: LibraryRepository,
    private val watching: ContinueWatchingRepository,
    private val taste: TasteRepository,
) {
    /** First what is known on the device, then again for every film looked up. Ends when nothing more comes. */
    fun load(): Flow<List<Still>> = load { id -> library.movieInfo(id)?.let { it.backdropUrl.orEmpty() } }

    /** [lookup]: a film's wide picture, "" when it has none, null when the provider can't be reached. */
    internal fun load(lookup: suspend (Int) -> String?): Flow<List<Still>> = flow {
        val own = picks()
        var surprises = emptyList<Pick>()
        val known = context.stills.data.first().asMap().entries.associate { (k, v) -> k.name to v as String }.toMutableMap()
        fun List<Pick>.stills() = mapNotNull { p ->
            val url = p.url ?: p.film?.let { known["$it"] }
            if (url.isNullOrBlank()) null else Still(p.title, Artwork.still(url), p.fresh)
        }
        // Mixed after the pictures are known, so a film without one leaves no gap in the turns.
        fun stills() = mix(own.stills(), surprises.stills())
        // The taste goes through the whole catalog: the first pictures don't wait for it.
        emit(stills())
        surprises = surprises(own)
        if (surprises.isNotEmpty()) emit(stills())
        // The profile's own films are asked first.
        for (film in (own + surprises).mapNotNull { it.film }.filter { "$it" !in known }.take(MAX_LOOKUPS)) {
            val url = lookup(film) ?: break
            known["$film"] = url
            context.stills.edit { it[stringPreferencesKey("$film")] = url }
            if (url.isNotBlank()) emit(stills())
        }
    }

    /** [film]: the stream id to look the picture up with, when [url] isn't on the device. */
    private class Pick(val title: String, val url: String? = null, val film: Int? = null, val fresh: Boolean = false)

    private suspend fun picks(): List<Pick> {
        val profile = profiles.currentId()
        val fresh = watching.withNewEpisodes()
        suspend fun film(id: Int) = db.catalog().movie(id)?.let { Pick(Taste.displayTitle(it.name, it.year), film = id) }
        suspend fun series(id: Int) = db.catalog().series(id)?.let { Pick(Taste.displayTitle(it.name, it.year), url = it.backdropUrl, fresh = id in fresh) }

        val watching = db.playback().recent(profile, 20).first().mapNotNull { p ->
            when (p.type) {
                ContentType.MOVIE -> film(p.itemId)
                ContentType.SERIES -> db.episodes().episode(p.itemId)?.let { series(it.seriesId) }
                ContentType.LIVE -> null
            }
        }
        val favourites = db.favorites().all(profile).first().mapNotNull { f ->
            when (f.type) {
                ContentType.MOVIE -> film(f.itemId)
                ContentType.SERIES -> series(f.itemId)
                ContentType.LIVE -> null
            }
        }
        val seen = db.playback().watched(profile).first().map { it.at to suspend { film(it.streamId) } } +
            db.playback().watchedEpisodeRows(profile).first().groupBy { it.seriesId }
                .map { (id, rows) -> rows.maxOf { it.at } to suspend { series(id) } }
        val watched = seen.sortedByDescending { it.first }.take(MAX_WATCHED).mapNotNull { it.second() }
        // Shuffled within each group, so it doesn't open with the same picture every evening.
        return (watching.shuffled() + favourites.shuffled() + watched.shuffled()).distinctBy { it.title.lowercase() }
    }

    private suspend fun surprises(own: List<Pick>): List<Pick> {
        val films = taste.surprises(ContentType.MOVIE, SURPRISES).map { Pick(Taste.displayTitle(it.title, it.year), film = it.streamId) }
        val series = taste.surprises(ContentType.SERIES, SURPRISES).mapNotNull { f ->
            db.catalog().series(f.streamId)?.let { Pick(Taste.displayTitle(it.name, it.year), url = it.backdropUrl) }
        }
        val shown = own.mapTo(HashSet()) { it.title.lowercase() }
        return (films + series).filter { shown.add(it.title.lowercase()) }.shuffled()
    }

    internal companion object {
        const val OWN_IN_A_ROW = 2
        /** Films, and as many series. */
        const val SURPRISES = 10

        /** Two of [own], one of [surprises], and so on; what is left of either comes at the end. */
        fun <T> mix(own: List<T>, surprises: List<T>): List<T> {
            val turns = own.chunked(OWN_IN_A_ROW)
            return turns.flatMapIndexed { i, two -> two + listOfNotNull(surprises.getOrNull(i)) } + surprises.drop(turns.size)
        }

        const val MAX_LOOKUPS = 10
        const val MAX_WATCHED = 40
    }
}
