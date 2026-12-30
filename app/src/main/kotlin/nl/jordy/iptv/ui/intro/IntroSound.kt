package nl.jordy.iptv.ui.intro

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.jordy.iptv.R

/**
 * The sound under [BuisIntro] (docs/brand/make-intro-sound.py), timed to start as the line of light does.
 * Plain samples, so there is nothing to decode while the app starts. Its near-silent lead plays round and
 * round until then: a tv's speakers need a moment to wake up, and would swallow the start.
 */
class IntroSound(context: Context, private val scope: CoroutineScope) {
    private var track: AudioTrack? = null
    /** When the first light was, if the sound wasn't there yet. */
    private var lightAt = 0L
    private var over = false

    init {
        scope.launch {
            val made = withContext(Dispatchers.IO) { runCatching { load(context) }.onFailure { Log.w("IntroSound", "no sound", it) }.getOrNull() } ?: return@launch
            if (over) return@launch made.release()
            track = made
            if (lightAt == 0L) {
                made.setLoopPoints(0, LEAD_FRAMES, -1)
                made.play()
            } else {
                // Late: join in where the picture is by now, a hit after the picture is worse than a missed start.
                from(made, lateFrames(System.nanoTime() - lightAt))
            }
        }
    }

    fun play() {
        if (over) return
        lightAt = System.nanoTime()
        track?.let { from(it, 0) }
    }

    private fun from(t: AudioTrack, frame: Int) {
        if (LEAD_FRAMES + frame >= t.bufferSizeInFrames) return
        t.pause()
        t.setLoopPoints(0, 0, 0)
        t.playbackHeadPosition = LEAD_FRAMES + frame
        t.play()
    }

    /** Skipped, or BUIS left the screen: out quickly, but without a click. */
    fun stop() {
        if (over) return
        over = true
        val t = track ?: return
        scope.launch {
            for (step in 7 downTo 0) { t.setVolume(step / 8f); delay(15) }
            t.pause()
        }
    }

    fun release() {
        over = true
        track?.release()
        track = null
    }

    private fun load(context: Context): AudioTrack {
        val wav = context.resources.openRawResource(R.raw.intro).use { it.readBytes() }
        val size = wav.size - WAV_HEADER
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(size)
            .build().also { check(it.write(wav, WAV_HEADER, size) == size) }
    }

    internal companion object {
        const val RATE = 48_000
        const val WAV_HEADER = 44
        /** Half a second, LEAD in make-intro-sound.py. */
        const val LEAD_FRAMES = RATE / 2

        fun lateFrames(nanos: Long) = (nanos * RATE / 1_000_000_000).toInt()
    }
}
