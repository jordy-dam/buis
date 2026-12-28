package nl.jordy.iptv.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl

/**
 * How much the player keeps in memory. The part already played ([backMs]) comes out of the same byte
 * budget as what's ahead: with a minute of it, a heavy film had next to nothing left to ride out a dip in
 * the wifi. A film can be fetched far ahead, so it gets nearly everything in front; live can't, and keeps
 * its minute for −10. The budget follows the device: 138 MB (ExoPlayer's own) is most of the memory a
 * Chromecast gives an app.
 */
data class PlayerBuffers(val minMs: Int, val maxMs: Int, val startMs: Int, val afterStallMs: Int, val backMs: Int, val bytes: Int) {
    @OptIn(UnstableApi::class)
    fun loadControl(): DefaultLoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(minMs, maxMs, startMs, afterStallMs)
        .setBackBuffer(backMs, true)
        .setTargetBufferBytes(bytes)
        .build()

    companion object {
        private const val MB = 1024 * 1024

        /** [memoryClassMb]: what Android lets this app use, `ActivityManager.memoryClass`. */
        fun of(live: Boolean, memoryClassMb: Int): PlayerBuffers {
            val bytes = (memoryClassMb * 3 / 8).coerceIn(48, 128) * MB
            return if (live) {
                // Start rendering after 1s of buffer instead of the default 2.5s: the biggest single zap-time win.
                PlayerBuffers(15_000, 50_000, 1_000, 2_500, backMs = if (bytes >= 96 * MB) 60_000 else 20_000, bytes = bytes)
            } else {
                // After a stall, wait for more: one longer pause instead of a row of hiccups.
                PlayerBuffers(60_000, 120_000, 2_000, 8_000, backMs = 10_000, bytes = bytes)
            }
        }
    }
}
