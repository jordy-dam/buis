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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The two kinds of watching the Bioscoopmodus tells apart; other live (news, kids) does nothing. */
enum class WatchMood(val title: String) { FILM("Films en series"), SPORT("Sport") }

/**
 * What happens for one [WatchMood]. [start] is a brightness in percent (0 = off); [pause] is a
 * brightness, [RESTORE] (as they were) or [NOTHING].
 */
data class MoodSettings(val on: Boolean, val start: Int, val pause: Int, val music: Boolean) {
    companion object {
        const val RESTORE = -1
        const val NOTHING = -2
        // Low steps too: bright lamps at 10 % are still a lot in a dark room (Jordy, 2026-12-10).
        val START_CHOICES = listOf(0, 1, 5, 10, 20, 25, 50)
        val PAUSE_CHOICES = listOf(RESTORE, 50, 25, 20, 10, NOTHING)
        fun startLabel(p: Int) = if (p <= 0) "Uit" else "$p %"
        fun pauseLabel(p: Int) = when (p) {
            RESTORE -> "Zoals het was"
            NOTHING -> "Niets"
            else -> "$p %"
        }
        fun <T> next(list: List<T>, current: T) = list[(list.indexOf(current) + 1) % list.size]
    }
}

/** The Bioscoopmodus of this tv: its lights and speakers, and what each kind of watching does with them. */
/** The three pick lists of a tv. */
enum class PickList { LIGHTS, AMBIENT, SPEAKERS }

data class BioscoopSettings(
    val lights: Set<String> = emptySet(),
    val speakers: Set<String> = emptySet(),
    /**
     * Sfeerlicht: lamps that go on during a film, at [ambientLevel] %, even when they were off, like a led
     * strip behind the tv. Afterwards they go back to how they were, so off again.
     */
    val ambient: Set<String> = emptySet(),
    /** Percent; low by default: 10 % was too bright for the led strip behind Jordy's tv (2026-12-10). */
    val ambientLevel: Int = 5,
    val film: MoodSettings = MoodSettings(on = true, start = 0, pause = MoodSettings.RESTORE, music = true),
    val sport: MoodSettings = MoodSettings(on = true, start = 50, pause = MoodSettings.NOTHING, music = true),
) {
    fun of(mood: WatchMood) = when (mood) {
        WatchMood.FILM -> film
        WatchMood.SPORT -> sport
    }

    companion object {
        val AMBIENT_CHOICES = listOf(1, 5, 10)
    }
}

private val Context.bioscoop by preferencesDataStore("bioscoop")

/** Per tv, not per profile: the lights belong to the room the tv is in. */
@Singleton
class BioscoopStore @Inject constructor(@ApplicationContext private val context: Context) {
    val settings: Flow<BioscoopSettings> = context.bioscoop.data.map { p ->
        BioscoopSettings(
            lights = p[LIGHTS].orEmpty(),
            speakers = p[SPEAKERS].orEmpty(),
            ambient = p[AMBIENT].orEmpty(),
            ambientLevel = p[AMBIENT_LEVEL] ?: BioscoopSettings().ambientLevel,
            film = read(p, WatchMood.FILM),
            sport = read(p, WatchMood.SPORT),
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

    /** The sfeerlicht stand, one step further: 1 → 5 → 10 → 1 %. */
    suspend fun cycleAmbientLevel() = context.bioscoop.edit { p ->
        p[AMBIENT_LEVEL] = MoodSettings.next(BioscoopSettings.AMBIENT_CHOICES, p[AMBIENT_LEVEL] ?: BioscoopSettings().ambientLevel)
    }

    /** Read and written in one edit, so fast presses on a row all count. */
    suspend fun update(mood: WatchMood, change: (MoodSettings) -> MoodSettings) = context.bioscoop.edit { p ->
        write(p, mood, change(read(p, mood)))
    }

    private fun read(p: Preferences, mood: WatchMood): MoodSettings {
        val d = BioscoopSettings().of(mood)
        val k = keys(mood)
        return MoodSettings(p[k.on] ?: d.on, p[k.start] ?: d.start, p[k.pause] ?: d.pause, p[k.music] ?: d.music)
    }

    private fun write(p: MutablePreferences, mood: WatchMood, m: MoodSettings) {
        val k = keys(mood)
        p[k.on] = m.on
        p[k.start] = m.start
        p[k.pause] = m.pause
        p[k.music] = m.music
    }

    private class Keys(name: String) {
        val on = booleanPreferencesKey("${name}_on")
        val start = intPreferencesKey("${name}_start")
        val pause = intPreferencesKey("${name}_pause")
        val music = booleanPreferencesKey("${name}_music")
    }

    private val film = Keys("film")
    private val sport = Keys("sport")
    private fun keys(mood: WatchMood) = if (mood == WatchMood.FILM) film else sport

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
    }
}

/**
 * The Bioscoopmodus as a state machine, without threads: start, pause, resume and stop of whatever is
 * playing, in order. Only lights that are on are touched (BUIS never switches a light on in an empty
 * room), except the sfeerlicht a film switches on on purpose; at stop only the speakers it paused itself
 * play again.
 *
 * [owner] is the player screen. A reminder opens a new player before the old one closes: the newer
 * owner takes over, and the old one's stop is ignored.
 */
class Bioscoop(private val house: HomeActions) {
    private var owner: Any? = null
    private var mood: WatchMood? = null
    private var settings: MoodSettings? = null
    /** Lights that were on at start: the ones in the snapshot, dimmed and restored. */
    private var dimmed: List<String> = emptyList()
    /** Sfeerlicht this film switched on (or set) to [ambientLevel]; in the snapshot too. */
    private var lit: List<String> = emptyList()
    private var ambientLevel = 0
    /** Speakers that were playing at start and BUIS paused. */
    private var paused: List<String> = emptyList()
    private var onPause = false

    val active get() = mood

    suspend fun start(owner: Any, mood: WatchMood?, all: BioscoopSettings) {
        if (mood != null && mood == this.mood) {
            // Next episode, a zap within sport, a reminder's new player: no flicker, just carry on.
            this.owner = owner
            resume(owner)
            return
        }
        this.owner?.let { stop(it) }
        val m = mood?.let { all.of(it) }?.takeIf { it.on } ?: return
        this.owner = owner
        this.mood = mood
        settings = m
        onPause = false
        val ambient = if (mood == WatchMood.FILM) all.ambient else emptySet()
        val st = house.states(all.lights + all.speakers + ambient)
        // A lamp that is gone (unavailable) can't be switched on or restored.
        ambientLevel = all.ambientLevel
        lit = ambient.filter { st[it] == "on" || st[it] == "off" }.sorted()
        dimmed = all.lights.filter { st[it] == "on" && it !in ambient }.sorted()
        if (dimmed.isNotEmpty() || lit.isNotEmpty()) house.snapshot(dimmed + lit)
        if (dimmed.isNotEmpty()) house.lights(dimmed, m.start)
        if (lit.isNotEmpty()) house.lights(lit, ambientLevel)
        if (m.music) {
            paused = all.speakers.filter { st[it] == "playing" }.sorted()
            if (paused.isNotEmpty()) house.pause(paused)
        }
    }

    suspend fun pause(owner: Any) {
        val m = settings?.takeIf { owner === this.owner } ?: return
        if (onPause) return
        onPause = true
        if (dimmed.isEmpty() && lit.isEmpty()) return
        when (m.pause) {
            MoodSettings.NOTHING -> Unit
            // The room as it was, sfeerlicht off again too: light to get up by.
            MoodSettings.RESTORE -> house.restore()
            // A level is for the dimmed lamps; the sfeerlicht stays on.
            else -> if (dimmed.isNotEmpty()) house.lights(dimmed, m.pause)
        }
    }

    suspend fun resume(owner: Any) {
        val m = settings?.takeIf { owner === this.owner } ?: return
        if (!onPause) return
        onPause = false
        if (m.pause == MoodSettings.NOTHING) return
        if (dimmed.isNotEmpty()) house.lights(dimmed, m.start)
        if (lit.isNotEmpty() && m.pause == MoodSettings.RESTORE) house.lights(lit, ambientLevel)
    }

    suspend fun stop(owner: Any) {
        if (owner !== this.owner || mood == null) return
        // Closing from a pause that already put the lights back (Back pauses first) needs no second restore.
        val restored = onPause && settings?.pause == MoodSettings.RESTORE
        try {
            if ((dimmed.isNotEmpty() || lit.isNotEmpty()) && !restored) house.restore()
            if (paused.isNotEmpty()) house.play(paused)
        } finally {
            this.owner = null
            mood = null
            settings = null
            dimmed = emptyList()
            lit = emptyList()
            paused = emptyList()
            onPause = false
        }
    }
}

/**
 * The app-wide Bioscoopmodus the player talks to. Calls return at once; the house is asked in the
 * background, one thing at a time and in order, and when HA can't be reached the film just plays.
 */
@Singleton
class BioscoopModus @Inject constructor(
    private val ha: HomeAssistant,
    private val store: BioscoopStore,
) {
    private val machine = Bioscoop(ha)
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            for (job in queue) {
                runCatching { job() }.onFailure { Log.w(TAG, "bioscoopmodus: ${it.message}") }
            }
        }
    }

    fun start(owner: Any, mood: WatchMood?) = queue.trySend {
        if (ha.login.first() != null) machine.start(owner, mood, store.settings.first())
    }

    fun pause(owner: Any) = queue.trySend { machine.pause(owner) }

    fun resume(owner: Any) = queue.trySend { machine.resume(owner) }

    fun stop(owner: Any) = queue.trySend { machine.stop(owner) }

    /**
     * The Test row: does to the chosen lights that are on what a film's start does, for three seconds, and
     * puts them back. So a start level can be judged on the real lamps.
     * Returns what it did, in Dutch. Skipped while something is playing with the Bioscoopmodus on.
     */
    suspend fun test(): String {
        if (machine.active != null) return "Er speelt nu iets met de bioscoopmodus; test na het kijken."
        val s = store.settings.first()
        if (s.lights.isEmpty() && s.ambient.isEmpty()) return "Kies eerst de lampen."
        val st = ha.states(s.lights + s.ambient)
        val lit = s.ambient.filter { st[it] == "on" || st[it] == "off" }.sorted()
        val on = s.lights.filter { st[it] == "on" && it !in s.ambient }.sorted()
        if (on.isEmpty() && lit.isEmpty()) return "Geen van de gekozen lampen staat aan; BUIS zet alleen sfeerlicht aan."
        val level = s.film.start
        ha.snapshot(on + lit)
        if (on.isNotEmpty()) ha.lights(on, level)
        if (lit.isNotEmpty()) ha.lights(lit, s.ambientLevel)
        delay(3_000)
        ha.restore()
        val parts = buildList {
            if (on.isNotEmpty()) add("${lampCount(on.size)} ${if (level <= 0) "uit" else "op $level %"}")
            if (lit.isNotEmpty()) add("sfeerlicht op ${s.ambientLevel} %")
        }
        return parts.joinToString(", ").replaceFirstChar { it.uppercase() } + ", en teruggezet."
    }

    private companion object {
        const val TAG = "BUIS-ha"
    }
}

private fun lampCount(n: Int) = if (n == 1) "1 lamp" else "$n lampen"
