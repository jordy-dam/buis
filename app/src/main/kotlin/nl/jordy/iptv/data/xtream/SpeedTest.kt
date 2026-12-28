package nl.jordy.iptv.data.xtream

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

sealed interface SpeedResult {
    data class Measured(val kbps: Int, val wired: Boolean = false) : SpeedResult
    /** Every connection of the subscription is in use; one more could cut off whoever is watching. */
    data object Busy : SpeedResult
    data object Failed : SpeedResult
}

/** Speed from what came in. The first moments don't count: a connection needs time to get up to speed. */
class SpeedMeter {
    private var bytes = 0L
    private var ms = 0L
    private var warmBytes = 0L
    private var warmMs = 0L

    /** Both are totals since the start of the download. */
    fun update(totalBytes: Long, elapsedMs: Long) {
        bytes = totalBytes
        ms = elapsedMs
        if (elapsedMs <= WARM_UP_MS) { warmBytes = totalBytes; warmMs = elapsedMs }
    }

    /** Bits per millisecond is kilobits per second. A short download has no warm-up to leave out. */
    val kbps: Int
        get() = if (ms < WARM_UP_MS * 2) (bytes * 8 / ms.coerceAtLeast(1)).toInt() else ((bytes - warmBytes) * 8 / (ms - warmMs)).toInt()

    private companion object { const val WARM_UP_MS = 1_500L }
}

/** Downloads part of a film the way the player would, and throws it away: that is the speed playback gets. */
@Singleton
class SpeedTest @Inject constructor(private val xtream: XtreamClient, http: OkHttpClient) {
    private val http = http.newBuilder().readTimeout(8, TimeUnit.SECONDS).build()

    /** [films] are tried in turn (stream id and extension), as a provider's list can hold dead ones. */
    suspend fun run(c: XtreamCredentials, films: List<Pair<Int, String>>, onProgress: (Int) -> Unit = {}): SpeedResult {
        val base = c.baseUrl ?: return SpeedResult.Failed
        val account = (xtream.login(c) as? LoginResult.Success)?.account ?: return SpeedResult.Failed
        val max = account.maxConnections ?: 0
        if (max > 0 && (account.activeConnections ?: 0) >= max) return SpeedResult.Busy
        return withContext(Dispatchers.IO) {
            films.firstNotNullOfOrNull { (id, ext) -> download(StreamUrls.movie(base, c, id, ext), onProgress) }
                ?.let { SpeedResult.Measured(it) } ?: SpeedResult.Failed
        }
    }

    /** Null when nothing came in. A line that drops halfway still has a speed: the wait counts. */
    private suspend fun download(url: String, onProgress: (Int) -> Unit): Int? {
        val meter = SpeedMeter()
        var total = 0L
        var start = 0L
        fun elapsed() = (System.nanoTime() - start) / 1_000_000
        try {
            http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val input = resp.body.byteStream()
                val buffer = ByteArray(64 * 1024)
                start = System.nanoTime()
                var shown = 0L
                while (elapsed() < DURATION_MS) {
                    coroutineContext.ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    val now = elapsed()
                    meter.update(total, now)
                    if (now - shown >= 500) { shown = now; onProgress(meter.kbps) }
                }
            }
        } catch (_: IOException) {
            if (total > 0) meter.update(total, elapsed())
        }
        return if (total > 0) meter.kbps else null
    }

    companion object {
        private const val DURATION_MS = 10_000L

        fun mbit(kbps: Int): String = "%.0f Mbit/s".format(Locale.forLanguageTag("nl-NL"), kbps / 1000f)

        fun explain(r: SpeedResult): String = when (r) {
            SpeedResult.Busy -> "Alle verbindingen van je abonnement zijn in gebruik. Probeer het als er niemand kijkt."
            SpeedResult.Failed -> "Testen lukte niet: de provider gaf geen film door."
            is SpeedResult.Measured -> when {
                r.kbps < 10_000 -> "Krap: ook HD kan haperen."
                r.kbps < 32_000 -> "Genoeg voor HD, krap voor 4K."
                else -> "Ruim genoeg, ook voor 4K."
            } + if (r.wired) " Gemeten via kabel." else " Gemeten via wifi."
        }
    }
}
