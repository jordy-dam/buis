package nl.jordy.iptv.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Beeldfrequentie volgen: the tv shows a film at 24 Hz and Dutch tv at 50 Hz instead of its own 60 Hz,
 * so every frame stays on screen equally long (no judder on pans and a rolling ball). The price is
 * 1–2 s of black while the tv switches, so a switch only happens when the current mode doesn't fit.
 */
object FrameRateMatch {
    data class Mode(val id: Int, val width: Int, val height: Int, val refresh: Float)

    /**
     * Countries that broadcast at 60 Hz. Live streams rarely tell their frame rate; everything else on
     * this provider is European tv at 25/50, country-less sports categories (Viaplay, ESPN NL) included.
     */
    private val SIXTY_HZ = setOf("US", "CA", "MX", "BR", "JP", "KR", "TW", "PH", "CO", "PE", "CL", "VE", "EC")

    /** What to assume when the stream doesn't say: live at 50 unless the channel is from a 60 Hz country. */
    fun fallback(live: Boolean, country: String?): Float? = when {
        !live -> null
        country?.uppercase() in SIXTY_HZ -> 60f
        else -> 50f
    }

    /**
     * The mode to switch to for [fps], or null to stay: unknown fps, nothing fits, or [current] fits as
     * well as anything. Only modes with the current resolution: the tv picked that one itself.
     * A mode fits when its refresh is a whole multiple of fps: exact (23.976 on 23.976) beats near
     * (23.976 on 24, a hitch every 40 s), and among equals the highest refresh up to 60 wins (50 for 25).
     */
    fun pick(modes: List<Mode>, current: Mode, fps: Float): Mode? {
        if (fps < 10f) return null
        fun tier(m: Mode): Int? {
            if (m.refresh > 61f) return null
            val n = (m.refresh / fps).roundToInt().takeIf { it >= 1 } ?: return null
            val err = abs(m.refresh - n * fps) / m.refresh
            return when {
                err < 0.0003f -> 0
                err < 0.002f -> 1
                else -> null
            }
        }
        val best = modes.filter { it.width == current.width && it.height == current.height }
            .mapNotNull { m -> tier(m)?.let { m to it } }
            .sortedWith(compareBy<Pair<Mode, Int>> { it.second }.thenByDescending { it.first.refresh })
            .firstOrNull() ?: return null
        val now = tier(current)
        if (now != null && now <= best.second) return null
        return best.first
    }
}

private val Context.displayPrefs by preferencesDataStore("display")

/** For the whole tv, not per profile: it is about the screen. */
@Singleton
class FrameRateStore @Inject constructor(@ApplicationContext private val context: Context) {
    val enabled: Flow<Boolean> = context.displayPrefs.data.map { it[MATCH] ?: false }

    suspend fun toggle() {
        context.displayPrefs.edit { it[MATCH] = !(it[MATCH] ?: false) }
    }

    private companion object {
        val MATCH = booleanPreferencesKey("match_frame_rate")
    }
}
