package nl.jordy.iptv.data.sync

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import nl.jordy.iptv.data.auth.CredentialStore
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.epg.EpgGuide
import nl.jordy.iptv.data.xtream.ContentType
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the catalog a day fresh without anyone waiting for it, the way [EpgGuide] does the guide:
 * the screensaver and the idle testbeeld are the moments meant for it, and coming back to the app
 * is the safety net. The app opens on yesterday's catalog meanwhile; the sync screen is only for
 * the very first catalog after logging in (and for "Catalogus vernieuwen" in Instellingen).
 */
@Singleton
class CatalogRefresh @Inject constructor(
    private val sync: CatalogSync,
    private val credentials: CredentialStore,
    private val db: AppDatabase,
    private val guide: EpgGuide,
    private val waits: nl.jordy.iptv.data.repo.WaitRepository,
    private val enricher: nl.jordy.iptv.data.repo.MovieEnricher,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var lastAttempt = 0L
    /** Also while it waits for the player to close, when the sync itself isn't running. */
    private val busy = AtomicBoolean(false)

    /**
     * Cheap when the catalog is fresh; a failed attempt waits an hour before the next. Gives way to
     * whoever is watching: the lists are large, and on a small tv they compete with the stream.
     */
    fun refreshIfStale() {
        if (!busy.compareAndSet(false, true)) return
        scope.launch { try { refresh() } finally { busy.set(false) } }
    }

    private suspend fun refresh() {
        val now = System.currentTimeMillis()
        if (sync.isRunning || now - lastAttempt < RETRY_AFTER_MS) return
        val info = db.syncInfo().get() ?: return // no catalog yet: the sync screen does the first one
        if (now - info.lastSyncAt < RESYNC_AFTER_MS) return
        val c = credentials.current() ?: return
        lastAttempt = now
        val started = System.currentTimeMillis()
        runCatching { whenNothingPlays(enricher.playing, SETTLE_MS) { sync.run(c) } }
            .onSuccess {
                Log.i(TAG, "catalog sync ${System.currentTimeMillis() - started} ms, changed ${it.changed}, removed ${it.removed}")
                // New or changed channels may carry new EPG ids: rebuild the guide with them.
                if (it.touched(ContentType.LIVE)) guide.refresh()
                // "Laat weten als hij er is": what arrived may be what someone waits for.
                if (it.touched(ContentType.MOVIE) || it.touched(ContentType.SERIES)) runCatching { waits.check() }
            }
            .onFailure { Log.w(TAG, "catalog sync failed: ${it.javaClass.simpleName}") }
    }

    companion object {
        /** A catalog older than this is refreshed at the next quiet moment. */
        const val RESYNC_AFTER_MS = 24 * 60 * 60 * 1000L
        private const val RETRY_AFTER_MS = 60 * 60 * 1000L
        /** Long enough to pick the next film without the sync jumping in between. */
        private const val SETTLE_MS = 20_000L
        private const val TAG = "BUIS-catalog"
    }
}

/**
 * Runs [block] once no player has been open ([playing] is 0) for [settleMs]. Opening one stops it; when
 * the player closes, [block] starts over, so it must be able to pick up after being cut off.
 */
internal suspend fun <T : Any> whenNothingPlays(playing: Flow<Int>, settleMs: Long, block: suspend () -> T): T {
    while (true) {
        playing.first { it == 0 }
        if (withTimeoutOrNull(settleMs) { playing.first { it > 0 } } != null) continue
        val done: T? = coroutineScope {
            val work = async { block() }
            val opened = async { playing.first { it > 0 } }
            select<T?> {
                work.onAwait { it }
                opened.onAwait { null }
            }.also { work.cancel(); opened.cancel() }
        }
        if (done != null) return done
    }
}
