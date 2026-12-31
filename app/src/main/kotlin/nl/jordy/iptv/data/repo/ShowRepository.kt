package nl.jordy.iptv.data.repo

import androidx.room.withTransaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.FollowedShowEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import javax.inject.Inject
import javax.inject.Singleton

/** The programmes the watching profile follows, with their episodes to watch back. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ShowRepository @Inject constructor(private val db: AppDatabase, private val profiles: ProfileRepository) {
    private val recording = Mutex()

    val shows: Flow<List<Show>> = profiles.current.filterNotNull().flatMapLatest { p ->
        combine(db.shows().observe(p.id), db.shows().observeAirings(p.id), minutes()) { s, a, now -> Shows.cards(s, a, now) }
    }

    /** [Shows.key] of each followed programme. */
    val keys: Flow<Set<String>> = profiles.current.filterNotNull().flatMapLatest { db.shows().observe(it.id) }.map { l -> l.map { it.showKey }.toSet() }

    private fun minutes() = flow {
        while (true) {
            emit(System.currentTimeMillis() / 1000)
            delay(60_000)
        }
    }

    /** Follows the programme with this title, or stops. A Volgen term that is just this title goes: the card replaces its reminder. */
    suspend fun toggle(title: String) {
        val id = profiles.currentId()
        val key = Shows.key(title)
        if (key.isEmpty()) return
        if (db.shows().observe(id).first().any { it.showKey == key }) {
            db.shows().delete(id, key)
            return
        }
        db.shows().upsert(FollowedShowEntity(id, key, title.trim(), System.currentTimeMillis()))
        db.follows().observe(id).first().filter { Shows.key(it.term) == key }.forEach { db.follows().delete(id, it.term) }
        record()
    }

    suspend fun remove(key: String) = db.shows().delete(profiles.currentId(), key)

    /** An episode was opened: it and what aired before it are no longer new. */
    suspend fun seen(key: String, start: Long) = db.shows().seen(profiles.currentId(), key, start)

    /** Takes over from the stored guide when followed programmes are on; after every new guide, and for a new one at once. */
    suspend fun record(nowSec: Long = System.currentTimeMillis() / 1000) = recording.withLock {
        val dao = db.shows()
        val keys = dao.keys().toSet()
        val titles = if (keys.isEmpty()) emptyList() else dao.guideTitles().filter { Shows.key(it) in keys }
        val fresh = Shows.fresh(titles.chunked(500).flatMap { dao.programmes(it) })
        db.withTransaction {
            val all = Shows.merge(dao.airings(), fresh, keys, dao.guideStreams().toSet(), nowSec)
            dao.clearAirings()
            dao.upsertAirings(all)
        }
    }

    /** On now or within [hours], for Home; without a reminder. */
    suspend fun upcoming(nowSec: Long = System.currentTimeMillis() / 1000, hours: Int = 12): List<FollowMatch> =
        Shows.cards(db.shows().observe(profiles.currentId()).first(), db.shows().observeAirings(profiles.currentId()).first(), nowSec)
            .flatMap { listOfNotNull(it.onAir, it.next) }
            .filter { it.airing.start < nowSec + hours * 3600L }
            .map { FollowMatch(it.airing.title, it.airing.title, it.airing.start, it.airing.stop, it.airing.streamId, it.channelName, it.categoryId, it.hasArchive, it.logoUrl) }

    /** The same programme among the provider's series, if it's there. */
    suspend fun series(show: Show): Int? {
        val word = show.title.split(Regex("[^\\p{L}\\p{N}]+")).maxByOrNull { it.length }?.takeIf { it.isNotEmpty() } ?: return null
        return Shows.series(show.key, db.shows().seriesLike(word))
    }
}
