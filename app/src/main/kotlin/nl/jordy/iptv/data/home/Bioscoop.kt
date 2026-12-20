package nl.jordy.iptv.data.home

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/** The three pick lists of a tv. */
enum class PickList { LIGHTS, AMBIENT, SPEAKERS }

/**
 * The Kijkmodus of this tv: while BUIS is on screen the chosen lamps go to [start] (0 = off), the
 * [ambient] lamps (sfeerlicht, a led strip behind the tv) go on at [ambientLevel], and the speakers that
 * play are paused. When BUIS leaves the screen everything goes back as it was, except at night (from
 * [nightFrom] until [MORNING]): then it is bedtime and nothing comes back on.
 * [pause] is what a paused film does: a brightness, [RESTORE] (as it was) or [NOTHING].
 */
data class BioscoopSettings(
    val lights: Set<String> = emptySet(),
    val speakers: Set<String> = emptySet(),
    val ambient: Set<String> = emptySet(),
    /** Percent; low by default: 10 % was too bright for the led strip behind Jordy's tv (2026-12-10). */
    val ambientLevel: Int = 5,
    val on: Boolean = true,
    val start: Int = 0,
    val pause: Int = RESTORE,
    val music: Boolean = true,
    /** Hour from which leaving BUIS puts nothing back; [NIGHT_OFF] = always put back. */
    val nightFrom: Int = 22,
) {
    /** Leaving BUIS at [hour] is going to bed: lamps stay, the Sonos stays quiet. */
    fun isNight(hour: Int) = nightFrom != NIGHT_OFF && (hour >= nightFrom || hour < MORNING)

    companion object {
        const val RESTORE = -1
        const val NOTHING = -2
        const val NIGHT_OFF = -1
        /** Nachtrust ends here: leaving BUIS in the morning puts everything back again. */
        const val MORNING = 6
        // Low steps too: bright lamps at 10 % are still a lot in a dark room (Jordy, 2026-12-10).
        val START_CHOICES = listOf(0, 1, 5, 10, 20, 25, 50)
        val PAUSE_CHOICES = listOf(RESTORE, 50, 25, 20, 10, NOTHING)
        val AMBIENT_CHOICES = listOf(1, 5, 10)
        val NIGHT_CHOICES = listOf(21, 22, 23, NIGHT_OFF)
        fun startLabel(p: Int) = if (p <= 0) "Uit" else "$p %"
        fun pauseLabel(p: Int) = when (p) {
            RESTORE -> "Zoals het was"
            NOTHING -> "Niets"
            else -> "$p %"
        }
        fun nightLabel(h: Int) = if (h == NIGHT_OFF) "Uit" else "Vanaf %02d:00".format(h)
        fun <T> next(list: List<T>, current: T) = list[(list.indexOf(current) + 1) % list.size]
    }
}

private val Context.bioscoop by preferencesDataStore("bioscoop")

/** Per tv, not per profile: the lights belong to the room the tv is in. */
@Singleton
class BioscoopStore @Inject constructor(@ApplicationContext private val context: Context) {
    val settings: Flow<BioscoopSettings> = context.bioscoop.data.map { p ->
        val d = BioscoopSettings()
        BioscoopSettings(
            lights = p[LIGHTS].orEmpty(),
            speakers = p[SPEAKERS].orEmpty(),
            ambient = p[AMBIENT].orEmpty(),
            ambientLevel = p[AMBIENT_LEVEL] ?: d.ambientLevel,
            on = p[ON] ?: d.on,
            start = p[START] ?: d.start,
            pause = p[PAUSE] ?: d.pause,
            music = p[MUSIC] ?: d.music,
            nightFrom = p[NIGHT_FROM] ?: d.nightFrom,
        )
    }

    /** Ticks a whole room on ([on]) or off at once, in one edit. */
    suspend fun setMany(list: PickList, ids: Collection<String>, on: Boolean) = context.bioscoop.edit { p ->
        val key = key(list)
        val now = p[key].orEmpty()
        p[key] = if (on) now + ids else now - ids.toSet()
    }

    /** Ticks a light or speaker on or off, read and written in one edit: fast OKs on a list each count. */
    suspend fun toggle(list: PickList, id: String) = context.bioscoop.edit { p ->
        val key = key(list)
        val now = p[key].orEmpty()
        p[key] = if (id in now) now - id else now + id
    }

    /** The plain settings, read and written in one edit, so fast presses on a row all count. */
    suspend fun update(change: (BioscoopSettings) -> BioscoopSettings) = context.bioscoop.edit { p ->
        val d = BioscoopSettings()
        val now = BioscoopSettings(
            ambientLevel = p[AMBIENT_LEVEL] ?: d.ambientLevel, on = p[ON] ?: d.on, start = p[START] ?: d.start,
            pause = p[PAUSE] ?: d.pause, music = p[MUSIC] ?: d.music, nightFrom = p[NIGHT_FROM] ?: d.nightFrom,
        )
        val n = change(now)
        p[AMBIENT_LEVEL] = n.ambientLevel
        p[ON] = n.on
        p[START] = n.start
        p[PAUSE] = n.pause
        p[MUSIC] = n.music
        p[NIGHT_FROM] = n.nightFrom
    }

    private fun key(list: PickList) = when (list) {
        PickList.LIGHTS -> LIGHTS
        PickList.AMBIENT -> AMBIENT
        PickList.SPEAKERS -> SPEAKERS
    }

    private companion object {
        val LIGHTS = stringSetPreferencesKey("lights")
        val SPEAKERS = stringSetPreferencesKey("speakers")
        val AMBIENT = stringSetPreferencesKey("ambient")
        val AMBIENT_LEVEL = intPreferencesKey("ambient_level")
        // The film keys of the Bioscoopmodus carry on as the Kijkmodus, so what was set stays set.
        val ON = booleanPreferencesKey("film_on")
        val START = intPreferencesKey("film_start")
        val PAUSE = intPreferencesKey("film_pause")
        val MUSIC = booleanPreferencesKey("film_music")
        val NIGHT_FROM = intPreferencesKey("night_from")
    }
}

/**
 * The Kijkmodus as a state machine, without threads: [enter] when BUIS comes on screen, [leave] when it
 * goes, and a film's [pause] and [resume] in between. Only lamps that are on are dimmed (BUIS never
 * switches a lamp on in an empty room), except the sfeerlicht, which goes on on purpose; on leaving only
 * the speakers it paused itself play again.
 */
class Bioscoop(private val house: HomeActions) {
    private var settings: BioscoopSettings? = null
    /** Lamps that were on at enter: in the snapshot, dimmed and restored. */
    private var dimmed: List<String> = emptyList()
    /** Sfeerlicht switched on (or set) at enter; in the snapshot too. */
    private var lit: List<String> = emptyList()
    /** Speakers that were playing at enter and BUIS paused. */
    private var paused: List<String> = emptyList()
    private var onPause = false

    val active get() = settings != null

    suspend fun enter(all: BioscoopSettings) {
        // Already in: coming back from a dialog, the screensaver that didn't last, a second enter.
        if (settings != null || !all.on) return
        // HA unreachable: stay out, so the next enter (BUIS back on screen, HA back) tries again.
        val st = house.states(all.lights + all.speakers + all.ambient)
        settings = all
        onPause = false
        // A lamp that is gone (unavailable) can't be switched on or restored.
        lit = all.ambient.filter { st[it] == "on" || st[it] == "off" }.sorted()
        dimmed = all.lights.filter { st[it] == "on" && it !in all.ambient }.sorted()
        if (dimmed.isNotEmpty() || lit.isNotEmpty()) house.snapshot(dimmed + lit)
        if (dimmed.isNotEmpty()) house.lights(dimmed, all.start)
        if (lit.isNotEmpty()) house.lights(lit, all.ambientLevel)
        if (all.music) {
            paused = all.speakers.filter { st[it] == "playing" }.sorted()
            if (paused.isNotEmpty()) house.pause(paused)
        }
    }

    /** A film or channel paused. */
    suspend fun pause() {
        val s = settings ?: return
        if (onPause) return
        onPause = true
        if (dimmed.isEmpty() && lit.isEmpty()) return
        when (s.pause) {
            BioscoopSettings.NOTHING -> Unit
            // The room as it was, sfeerlicht off again too: light to get up by.
            BioscoopSettings.RESTORE -> house.restore()
            // A level is for the dimmed lamps; the sfeerlicht stays on.
            else -> if (dimmed.isNotEmpty()) house.lights(dimmed, s.pause)
        }
    }

    /** Playing again, or the paused player closed: back to the Kijkmodus, still in BUIS. */
    suspend fun resume() {
        val s = settings ?: return
        if (!onPause) return
        onPause = false
        if (s.pause == BioscoopSettings.NOTHING) return
        if (dimmed.isNotEmpty()) house.lights(dimmed, s.start)
        if (lit.isNotEmpty() && s.pause == BioscoopSettings.RESTORE) house.lights(lit, s.ambientLevel)
    }

    /**
     * BUIS left the screen. At [night] nothing comes back: lamps stay as they are and the Sonos stays
     * quiet, it's bedtime (Jordy, 2026-12-10). Only the sfeerlicht goes off.
     */
    suspend fun leave(night: Boolean) {
        val s = settings ?: return
        if (night) {
            // The sfeerlicht was BUIS's doing: off for the night. Left on, the next evening's snapshot
            // would take "strip on at 5 %" for how the room was, and leaving would put that back for good.
            if (lit.isNotEmpty()) house.lights(lit, 0)
        } else {
            // A pause "Zoals het was" already put the lamps back.
            val restored = onPause && s.pause == BioscoopSettings.RESTORE
            if ((dimmed.isNotEmpty() || lit.isNotEmpty()) && !restored) house.restore()
            if (paused.isNotEmpty()) house.play(paused)
        }
        // Only now: when HA failed above, the state stays, so the next leave (or Uit in Instellingen) tries again.
        settings = null
        dimmed = emptyList()
        lit = emptyList()
        paused = emptyList()
        onPause = false
    }
}

/**
 * The app-wide Kijkmodus. Calls return at once; the house is asked in the background, one thing at a
 * time and in order, and when HA can't be reached BUIS just carries on.
 */
@Singleton
class BioscoopModus @Inject constructor(
    private val ha: HomeAssistant,
    private val store: BioscoopStore,
) {
    private val machine = Bioscoop(ha)
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** A leave waiting out [LEAVE_GRACE_MS]; an enter in that time cancels it. Main thread only. */
    private var leaving: Job? = null
    /**
     * BUIS screens on screen. A second MainActivity can open over the first; closing that one with Back
     * isn't leaving BUIS. Main thread only.
     */
    private var visible = 0

    init {
        scope.launch {
            for (job in queue) {
                runCatching { job() }.onFailure { Log.w(TAG, "kijkmodus: ${it.message}") }
            }
        }
    }

    /** A BUIS screen came on screen. */
    fun enter() {
        visible++
        leaving?.cancel()
        leaving = null
        queue.trySend { if (ha.login.first() != null) machine.enter(store.settings.first()) }
    }

    /**
     * BUIS left the screen: Home, another app, the tv off, the screensaver. A moment's grace first, so a
     * voice search or system dialog over BUIS doesn't flicker the lamps. [recreating]: the screen is only
     * being rebuilt (a configuration change) and comes straight back with its own enter; it stops counting
     * but nothing leaves, or the count would grow by one each time and BUIS would never leave again.
     */
    fun leave(recreating: Boolean = false) {
        visible = (visible - 1).coerceAtLeast(0)
        if (recreating || visible > 0) return
        leaving?.cancel()
        leaving = scope.launch {
            delay(LEAVE_GRACE_MS)
            val night = store.settings.first().isNight(LocalTime.now().hour)
            queue.send { machine.leave(night) }
        }
    }

    /** From Instellingen, while BUIS is on screen: the Kijkmodus now, without counting a screen. */
    fun start() = queue.trySend { if (ha.login.first() != null) machine.enter(store.settings.first()) }

    fun pause() = queue.trySend { machine.pause() }

    fun resume() = queue.trySend { machine.resume() }

    /** The Kijkmodus switched off in Instellingen: everything back now, whatever the hour. */
    fun end() = queue.trySend { machine.leave(night = false) }

    /**
     * The Test row. In the Kijkmodus: puts the room back and applies the settings again, so a change shows
     * at once. With the Kijkmodus off: does it for three seconds and puts it back. Returns what it did, in Dutch.
     */
    suspend fun test(): String {
        val s = store.settings.first()
        if (s.lights.isEmpty() && s.ambient.isEmpty()) return "Kies eerst de lampen."
        val st = ha.states(s.lights + s.ambient)
        val lit = s.ambient.filter { st[it] == "on" || st[it] == "off" }
        val on = s.lights.filter { st[it] == "on" && it !in s.ambient }
        if (machine.active) {
            // Through the queue, so it can't cross a pause or a leave.
            val done = kotlinx.coroutines.CompletableDeferred<Unit>()
            queue.send {
                try {
                    machine.leave(night = false)
                    machine.enter(store.settings.first())
                } finally {
                    done.complete(Unit)
                }
            }
            done.await()
            return "Opnieuw toegepast: " + what(s, on.size, lit.isNotEmpty()) + "."
        }
        if (on.isEmpty() && lit.isEmpty()) return "Geen van de gekozen lampen staat aan; BUIS zet alleen sfeerlicht aan."
        ha.snapshot(on.sorted() + lit.sorted())
        if (on.isNotEmpty()) ha.lights(on.sorted(), s.start)
        if (lit.isNotEmpty()) ha.lights(lit.sorted(), s.ambientLevel)
        delay(3_000)
        ha.restore()
        return what(s, on.size, lit.isNotEmpty()).replaceFirstChar { it.uppercase() } + ", en teruggezet."
    }

    private fun what(s: BioscoopSettings, on: Int, lit: Boolean) = buildList {
        if (on > 0) add("${lampCount(on)} ${if (s.start <= 0) "uit" else "op ${s.start} %"}")
        if (lit) add("sfeerlicht op ${s.ambientLevel} %")
    }.joinToString(", ").ifEmpty { "geen lampen aan" }

    private companion object {
        const val TAG = "BUIS-ha"
        const val LEAVE_GRACE_MS = 5_000L
    }
}

private fun lampCount(n: Int) = if (n == 1) "1 lamp" else "$n lampen"
