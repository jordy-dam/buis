package nl.jordy.iptv.data.repo

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.EpisodeEntity
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.PlaybackPositionEntity
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.xtream.ContentType
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Which episode of a series belongs in "Verder kijken": the one you're in, else the one after the last you saw. */
object ContinueSeries {
    /** Past this part of an episode already marked seen it's the credits: the next one is what you want. */
    const val CREDITS_FRACTION = nl.jordy.iptv.player.Autoplay.CREDITS_FRACTION

    /** [position] null = the next episode, not started yet. [activity] is when the series was last watched, epoch ms. */
    data class Entry(val episode: EpisodeEntity, val position: PlaybackPositionEntity?, val activity: Long)

    /**
     * Whatever happened last counts: halfway episode 3 but watched 4 and 5 since, then it's 6.
     * [watchedAt] is episode id → when it was seen. Null when everything known is seen.
     */
    fun entry(episodes: List<EpisodeEntity>, positions: Map<Int, PlaybackPositionEntity>, watchedAt: Map<Int, Long>): Entry? {
        val sorted = episodes.sortedWith(compareBy({ it.season }, { it.number }))
        fun inCredits(p: PlaybackPositionEntity) = p.itemId in watchedAt && p.durationMs > 0 && p.positionMs >= p.durationMs * CREDITS_FRACTION
        val open = sorted.mapNotNull { e -> positions[e.episodeId]?.let { e to it } }.maxByOrNull { it.second.updatedAt }
        // When each episode was finished; stopped in the credits counts from that moment.
        val seenAt = sorted.withIndex().mapNotNull { (i, e) ->
            val at = watchedAt[e.episodeId] ?: return@mapNotNull null
            i to maxOf(at, positions[e.episodeId]?.takeIf(::inCredits)?.updatedAt ?: 0)
        }
        // A series marked seen by hand has one time for all its episodes: the last one of those.
        val last = seenAt.maxWithOrNull(compareBy({ it.second }, { it.first }))
        if (open != null && !inCredits(open.second) && open.second.updatedAt >= (last?.second ?: 0)) {
            return Entry(open.first, open.second, open.second.updatedAt)
        }
        last ?: return null
        val next = sorted.drop(last.first + 1).firstOrNull { it.episodeId !in watchedAt } ?: return null
        return Entry(next, positions[next.episodeId], last.second)
    }

    /** When the series was last watched at all, also when nothing is left to see. */
    fun lastActivity(positions: Collection<PlaybackPositionEntity>, watchedAt: Collection<Long>): Long =
        maxOf(positions.maxOfOrNull { it.updatedAt } ?: 0, watchedAt.maxOrNull() ?: 0)
}

/** One tile of "Verder kijken". */
sealed interface ContinueEntry {
    val activity: Long

    data class Film(val movie: MovieEntity, val position: PlaybackPositionEntity) : ContinueEntry {
        override val activity get() = position.updatedAt
    }

    data class Series(val seriesId: Int, val series: SeriesEntity?, val entry: ContinueSeries.Entry) : ContinueEntry {
        override val activity get() = entry.activity
    }
}

private val Context.continueHidden by preferencesDataStore("continue_hidden")
/** Series id → when BUIS last found episodes at the provider that weren't there before, epoch ms. */
private val Context.episodesArrived by preferencesDataStore("episodes_arrived")

/** "Verder kijken" on Home: films halfway, and per series one tile, also when the next episode hasn't been started. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ContinueWatchingRepository @Inject constructor(
    private val db: AppDatabase,
    private val library: LibraryRepository,
    private val profiles: ProfileRepository,
    @ApplicationContext private val context: Context,
) {
    private val refreshed = MutableStateFlow(0)
    /** Series id → when the provider was last asked for new episodes, for as long as the app runs. */
    private val asked = ConcurrentHashMap<Int, Long>()

    val row: Flow<List<ContinueEntry>> = profiles.currentId.flatMapLatest { profile ->
        combine(library.recentPositions(POSITIONS), db.playback().watchedEpisodeRows(profile), context.continueHidden.data, refreshed) { positions, watched, hidden, _ ->
            val films = positions.filter { it.type == ContentType.MOVIE }.mapNotNull { p -> db.catalog().movie(p.itemId)?.let { ContinueEntry.Film(it, p) } }
            val series = seriesOf(positions, watched.groupBy({ it.seriesId }, { it.episodeId to it.at }).mapValues { it.value.toMap() })
                .mapNotNull { s ->
                    val entry = ContinueSeries.entry(s.episodes, s.positions, s.watchedAt) ?: return@mapNotNull null
                    // Taken out of the row: until something of it is watched again.
                    if (entry.activity <= (hidden[hiddenKey(profile, s.id)] ?: 0)) return@mapNotNull null
                    ContinueEntry.Series(s.id, db.catalog().series(s.id), entry)
                }
            (films + series).sortedByDescending { it.activity }.take(ROW_SIZE)
        }
    }

    private class Known(val id: Int, val episodes: List<EpisodeEntity>, val positions: Map<Int, PlaybackPositionEntity>, val watchedAt: Map<Int, Long>)

    private suspend fun seriesOf(positions: List<PlaybackPositionEntity>, watched: Map<Int, Map<Int, Long>>): List<Known> {
        val open = positions.filter { it.type == ContentType.SERIES }
            .mapNotNull { p -> db.episodes().episode(p.itemId)?.let { it.seriesId to p } }.groupBy({ it.first }, { it.second })
        val adult = db.catalog().adultCategoryIds(ContentType.SERIES).toSet()
        val recent = watched.entries.sortedByDescending { it.value.values.max() }.take(ROW_SIZE).map { it.key }
            .filter { id -> db.catalog().series(id)?.let { it.categoryId !in adult } ?: false }
        return (open.keys + recent).distinct().map { id ->
            Known(id, db.episodes().forSeries(id).first(), open[id].orEmpty().associateBy { it.itemId }, watched[id].orEmpty())
        }
    }

    /**
     * Series seen up to the last episode BUIS knows: asks the provider whether there are new ones, or the
     * new season would only show after opening the series by hand. At most twice a day per series.
     */
    suspend fun lookForNewEpisodes(now: Long = System.currentTimeMillis()) {
        val profile = profiles.currentId()
        val watched = db.playback().watchedEpisodeRows(profile).first().groupBy({ it.seriesId }, { it.episodeId to it.at }).mapValues { it.value.toMap() }
        val done = seriesOf(library.recentPositions(POSITIONS).first(), watched).filter { s ->
            ContinueSeries.entry(s.episodes, s.positions, s.watchedAt) == null &&
                now - ContinueSeries.lastActivity(s.positions.values, s.watchedAt.values) < FOLLOW_MS &&
                now - (asked[s.id] ?: 0) > ASK_MS
        }
        for (s in done) {
            asked[s.id] = now
            val info = library.refreshSeries(s.id) ?: continue
            if (info.episodes.size > s.episodes.size) {
                episodesArrived(s.id, now)
                refreshed.update { it + 1 }
            }
        }
    }

    internal suspend fun episodesArrived(seriesId: Int, at: Long) {
        context.episodesArrived.edit { it[longPreferencesKey("$seriesId")] = at }
    }

    /** Series this profile watches that got new episodes since it last watched them. Watching on ends it. */
    suspend fun withNewEpisodes(): Set<Int> {
        val arrived = context.episodesArrived.data.first().asMap().entries.associate { (k, v) -> k.name.toInt() to v as Long }
        if (arrived.isEmpty()) return emptySet()
        val watched = db.playback().watchedEpisodeRows(profiles.currentId()).first().groupBy({ it.seriesId }, { it.episodeId to it.at }).mapValues { it.value.toMap() }
        return seriesOf(library.recentPositions(POSITIONS).first(), watched)
            .filter { s -> (arrived[s.id] ?: 0) > ContinueSeries.lastActivity(s.positions.values, s.watchedAt.values) }
            .map { it.id }.toSet()
    }

    /** Long OK → Verwijderen: a film forgets its position; a series stays away until it's watched again. */
    suspend fun remove(entry: ContinueEntry) {
        when (entry) {
            is ContinueEntry.Film -> library.forgetPosition(ContentType.MOVIE, entry.movie.streamId)
            is ContinueEntry.Series -> {
                val key = hiddenKey(profiles.currentId(), entry.seriesId)
                context.continueHidden.edit { it[key] = System.currentTimeMillis() }
                if (entry.entry.position != null) library.forgetPosition(ContentType.SERIES, entry.entry.episode.episodeId)
            }
        }
    }

    private fun hiddenKey(profile: Long, seriesId: Int) = longPreferencesKey("$profile:$seriesId")

    private companion object {
        const val ROW_SIZE = 20
        /** More than the row: several episodes of one series share a tile. */
        const val POSITIONS = 60
        const val FOLLOW_MS = 90 * 24 * 3_600_000L
        const val ASK_MS = 12 * 3_600_000L
    }
}
