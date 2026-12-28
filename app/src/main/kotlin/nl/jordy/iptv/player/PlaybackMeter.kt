package nl.jordy.iptv.player

/** How one film, episode or channel played: enough to tell a slow line from a device that can't keep up. */
data class PlaybackSession(
    val at: Long,
    val live: Boolean,
    val playedSecs: Int,
    val stalls: Int,
    val stalledSecs: Int,
    val droppedFrames: Int,
    /** Frames that should have been shown, from the frame rate and the time played. */
    val frames: Int,
    val height: Int,
    /** What the stream needs and what came in while it was loading; 0 = not known. */
    val neededKbps: Int,
    val gotKbps: Int,
    val wired: Boolean,
) {
    enum class Verdict { GOOD, DEVICE, SLOW_STREAM, INTERRUPTIONS }

    val verdict: Verdict
        get() = when {
            frames > 0 && droppedFrames >= frames * DROPPED_SHARE -> Verdict.DEVICE
            stalls == 0 -> Verdict.GOOD
            neededKbps > 0 && gotKbps > 0 && gotKbps < neededKbps * HEADROOM -> Verdict.SLOW_STREAM
            else -> Verdict.INTERRUPTIONS
        }

    fun encode() = listOf(at, if (live) 1 else 0, playedSecs, stalls, stalledSecs, droppedFrames, frames, height, neededKbps, gotKbps, if (wired) 1 else 0).joinToString(",")

    companion object {
        /** From here dropped frames show as stutter. */
        const val DROPPED_SHARE = 0.02
        /** Under this much spare speed the buffer can't refill after a dip. */
        const val HEADROOM = 1.3

        fun decode(line: String): PlaybackSession? {
            val p = line.split(",").map { it.toLongOrNull() ?: return null }
            if (p.size != 11) return null
            fun i(n: Int) = p[n].toInt()
            return PlaybackSession(p[0], p[1] == 1L, i(2), i(3), i(4), i(5), i(6), i(7), i(8), i(9), p[10] == 1L)
        }
    }
}

/** Follows one session from the player's ticks. A wait right after a seek or the first start isn't a stall. */
class PlaybackMeter {
    private var last: Long? = null
    private var playedMs = 0L
    private var stalledMs = 0L
    private var stalls = 0
    /** The wait going on now; it only counts from [MIN_STALL_MS]. */
    private var waitMs = 0L
    /** Buffering is expected until it plays again. */
    private var expected = true
    private var dropped = 0
    private var lastBytes = 0L
    private var lastBuffered = 0L
    private var wasLoading = false
    private var loadBytes = 0L
    private var loadMs = 0L
    private var mediaBytes = 0L
    private var mediaMs = 0L

    fun seeked() { expected = true }

    fun dropped(frames: Int) { dropped += frames }

    /** [bytes] is everything received so far, [bufferedMs] the position up to which the player has the stream. */
    fun tick(now: Long, playing: Boolean, buffering: Boolean, loading: Boolean, bytes: Long, bufferedMs: Long) {
        val step = last?.let { now - it } ?: 0
        last = now
        if (playing) {
            playedMs += step
            expected = false
            waitMs = 0
        } else if (buffering && !expected) {
            val before = waitMs
            waitMs += step
            if (waitMs >= MIN_STALL_MS) {
                if (before < MIN_STALL_MS) { stalls++; stalledMs += waitMs } else stalledMs += step
            }
        }
        val got = bytes - lastBytes
        val media = bufferedMs - lastBuffered
        if (step > 0) {
            // Only a tick spent loading from start to end says how fast the line is.
            if (loading && wasLoading) { loadBytes += got; loadMs += step }
            // A jump (a seek, another stream) says nothing about the bitrate.
            if (media in 0..JUMP_MS) { mediaBytes += got; mediaMs += media }
        }
        lastBytes = bytes
        lastBuffered = bufferedMs
        wasLoading = loading
    }

    /** Null when it was too short to say anything. */
    fun session(at: Long, live: Boolean, height: Int, fps: Float, wired: Boolean): PlaybackSession? {
        if (playedMs < MIN_PLAYED_MS) return null
        // Bits per millisecond is kilobits per second.
        fun kbps(bytes: Long, ms: Long) = if (ms < 5_000) 0 else (bytes * 8 / ms).toInt()
        val rate = if (fps > 0) fps else 25f
        return PlaybackSession(
            at, live, (playedMs / 1000).toInt(), stalls, (stalledMs / 1000).toInt(), dropped, (playedMs / 1000 * rate).toInt(),
            height, kbps(mediaBytes, mediaMs), kbps(loadBytes, loadMs), wired,
        )
    }

    private companion object {
        const val MIN_PLAYED_MS = 60_000L
        const val JUMP_MS = 30_000L
        /** Shorter is a blip nobody sees (a track switched on again), not a stall. */
        const val MIN_STALL_MS = 1_000L
    }
}
