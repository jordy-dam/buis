package nl.jordy.iptv.ui.intro

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.jordy.iptv.R

/** The sound under [BuisIntro] (docs/brand/make-intro-sound.py). It is timed to start as the line of light does. */
class IntroSound(context: Context, private val scope: CoroutineScope) {
    private val pool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private var loaded = false
    private var stream = 0
    private var over = false

    init {
        pool.setOnLoadCompleteListener { _, _, status -> loaded = status == 0 }
    }

    private val sound = pool.load(context, R.raw.intro, 1)

    /** Not read in time: the intro stays silent, a hit after the picture is worse than none. */
    fun play() {
        if (loaded && !over) stream = pool.play(sound, 1f, 1f, 1, 0, 1f)
    }

    /** Skipped, or BUIS left the screen: out quickly, but without a click. */
    fun stop() {
        if (over) return
        over = true
        scope.launch {
            for (step in 7 downTo 0) { pool.setVolume(stream, step / 8f, step / 8f); delay(15) }
            pool.stop(stream)
        }
    }

    fun release() = pool.release()
}
