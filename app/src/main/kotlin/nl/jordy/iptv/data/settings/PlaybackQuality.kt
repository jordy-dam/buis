package nl.jordy.iptv.data.settings

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.jordy.iptv.player.PlaybackSession
import nl.jordy.iptv.player.PlaybackSession.Verdict
import javax.inject.Inject
import javax.inject.Singleton

/** The words for [PlaybackSession]s in Instellingen → Kijken → Afspeelkwaliteit. */
object PlaybackQuality {
    /** The row's line: how often it went wrong lately and what the usual cause is. */
    fun summary(sessions: List<PlaybackSession>): String {
        if (sessions.isEmpty()) return "Nog niets gemeten. Kijk een paar minuten, dan staat hier hoe het liep."
        val bad = sessions.filter { it.verdict != Verdict.GOOD }
        if (bad.isEmpty()) return "Laatste ${sessions.size} keer: liep goed."
        val cause = bad.groupingBy { it.verdict }.eachCount().maxBy { it.value }.key
        return "Haperde ${bad.size} van de laatste ${sessions.size} keer. ${explain(cause, bad.first { it.verdict == cause }.wired)}"
    }

    /** On a cable the wifi can't be it. */
    fun explain(v: Verdict, wired: Boolean) = when (v) {
        Verdict.GOOD -> "Liep goed."
        Verdict.DEVICE -> "Dit apparaat houdt het beeld niet bij: kies een versie in lagere kwaliteit."
        Verdict.SLOW_STREAM -> if (wired) "De stream komt te traag binnen: provider of internet." else "De stream komt te traag binnen: wifi of provider."
        Verdict.INTERRUPTIONS -> "Korte onderbrekingen in de verbinding."
    }

    /** "Film · 1080p · wifi · nodig 8,2, kreeg 9,1 Mbit/s · 3× gewacht (24 s) · 0 beelden gemist". */
    fun line(s: PlaybackSession): String = listOfNotNull(
        if (s.live) "Live" else "Film of serie",
        s.height.takeIf { it > 0 }?.let { "${it}p" },
        if (s.wired) "kabel" else "wifi",
        if (s.neededKbps > 0 && s.gotKbps > 0) "nodig ${mbit(s.neededKbps)}, kreeg ${mbit(s.gotKbps)} Mbit/s" else null,
        if (s.stalls == 0) "niet gewacht" else "${s.stalls}× gewacht (${s.stalledSecs} s)",
        "${s.droppedFrames} beelden gemist",
    ).joinToString(" · ")

    private fun mbit(kbps: Int) = "%.1f".format(java.util.Locale.forLanguageTag("nl-NL"), kbps / 1000f)
}

private val Context.playbackQuality by preferencesDataStore("playback_quality")

/** The last [KEEP] sessions on this tv. No titles: it's about the device, and the kijkgeschiedenis is elsewhere. */
@Singleton
class PlaybackQualityStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Newest first. */
    val sessions: Flow<List<PlaybackSession>> = context.playbackQuality.data.map { p -> p[SESSIONS].orEmpty().lines().mapNotNull(PlaybackSession::decode) }

    /** Outlives the player that was measured. */
    fun record(session: PlaybackSession) {
        Log.i("BUIS-quality", "${session.verdict}: ${PlaybackQuality.line(session)} · ${session.playedSecs} s")
        scope.launch {
            context.playbackQuality.edit { p -> p[SESSIONS] = (listOf(session.encode()) + p[SESSIONS].orEmpty().lines().filter { it.isNotBlank() }).take(KEEP).joinToString("\n") }
        }
    }

    fun wired(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
    }

    private companion object {
        const val KEEP = 20
        val SESSIONS = stringPreferencesKey("sessions")
    }
}
