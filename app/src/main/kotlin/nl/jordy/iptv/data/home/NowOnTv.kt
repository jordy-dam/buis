package nl.jordy.iptv.data.home

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.text.Normalizer
import javax.inject.Inject
import javax.inject.Singleton

/** Where [NowOnTv] writes; [HomeAssistant] does it, tests fake it. */
fun interface StateSink {
    suspend fun setState(entity: String, state: String, attributes: Map<String, String>)
}

/**
 * Tells Home Assistant what this tv plays, for the tv row on Jordy's dashboard: `sensor.buis_<tv name>`
 * is playing, paused or idle, with the title as media_title, the names HA's own media players use.
 * It only goes to HA in the house, never for adult titles (the caller passes null), and never holds up
 * playback: only the newest state is kept, and a failed write is dropped.
 */
class NowOnTvReporter(private val sink: StateSink, private val entity: String, private val name: String, scope: CoroutineScope) {
    private data class Shown(val state: String, val title: String?)

    private val queue = Channel<Shown>(Channel.CONFLATED)
    /** The player on screen. One player can replace another before the old one is cleared. Main thread only. */
    private var owner: Any? = null

    init {
        scope.launch {
            var sent: Shown? = null
            for (now in queue) {
                if (now == sent) continue
                runCatching { sink.setState(entity, now.state, attributes(now)) }
                    .onSuccess { sent = now }
                    .onFailure { Log.w("BUIS-ha", "now on tv: ${it.message}") }
            }
        }
    }

    /** [title] null = something plays that HA isn't told about. */
    fun show(player: Any, title: String?, playing: Boolean) {
        owner = player
        queue.trySend(if (title == null) IDLE else Shown(if (playing) "playing" else "paused", title))
    }

    fun clear(player: Any) {
        if (owner !== player) return
        owner = null
        queue.trySend(IDLE)
    }

    /** BUIS came on screen: a title left behind when Android killed the app is wiped. */
    fun appShown() {
        if (owner == null) queue.trySend(IDLE)
    }

    private fun attributes(s: Shown) = buildMap {
        put("friendly_name", "BUIS $name")
        put("icon", "mdi:television-play")
        put("app_name", "BUIS")
        s.title?.let { put("media_title", it) }
    }

    companion object {
        private val IDLE = Shown("idle", null)

        /** "Tv in Slaapkamer" → "sensor.buis_tv_in_slaapkamer", the way HA makes ids from names. */
        fun entityId(tvName: String): String {
            val slug = Normalizer.normalize(tvName, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
                .lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
            return "sensor.buis_${slug.ifEmpty { "tv" }}"
        }

        /** "NPO 1 · Journaal"; just the channel or film without a programme. */
        fun title(name: String, programme: String?): String? =
            listOfNotNull(name.trim(), programme?.trim()).filter { it.isNotEmpty() }.distinct().joinToString(" · ").ifEmpty { null }
    }
}

/** The one [NowOnTvReporter] of this tv, under the name the tv has in Google Home. */
@Singleton
class NowOnTv @Inject constructor(ha: HomeAssistant, @ApplicationContext context: Context) {
    private val tvName = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL
    private val reporter = NowOnTvReporter(ha, NowOnTvReporter.entityId(tvName), tvName, CoroutineScope(SupervisorJob() + Dispatchers.IO))

    fun show(player: Any, title: String?, playing: Boolean) = reporter.show(player, title, playing)
    fun clear(player: Any) = reporter.clear(player)
    fun appShown() = reporter.appShown()
}
