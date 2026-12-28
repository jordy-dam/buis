package nl.jordy.iptv.player

import nl.jordy.iptv.player.PlaybackSession.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The verdict decides what the household tries next (wifi, or a lighter version), so each cause must be told apart. */
class PlaybackMeterTest {
    private class Run {
        val m = PlaybackMeter()
        var now = 0L; var bytes = 0L; var buffered = 0L

        /** [needed] is the stream's bitrate, [got] what the line gives, both in kbit/s; the player loads all the time. */
        fun play(secs: Int, needed: Int = 8_000, got: Int = 8_000, playing: Boolean = true) = repeat(secs * 2) {
            now += 500
            bytes += got * 500L / 8
            buffered += 500L * got / needed
            m.tick(now, playing, buffering = !playing, loading = true, bytes = bytes, bufferedMs = buffered)
        }

        fun end() = m.session(0, live = false, height = 1080, fps = 25f, wired = false)
    }

    @Test
    fun `waiting while the line gives less than the stream needs is a slow stream`() {
        val r = Run().apply { play(60, got = 6_000); play(10, got = 6_000, playing = false); play(30, got = 6_000) }
        val s = r.end()!!
        assertEquals(1, s.stalls)
        assertEquals(10, s.stalledSecs)
        assertEquals(8_000, s.neededKbps)
        assertEquals(Verdict.SLOW_STREAM, s.verdict)
    }

    @Test
    fun `waiting on a line with speed to spare is an interruption`() {
        val r = Run().apply { play(60, got = 30_000); play(3, got = 30_000, playing = false); play(30, got = 30_000) }
        assertEquals(Verdict.INTERRUPTIONS, r.end()!!.verdict)
    }

    @Test
    fun `many missed frames blame the device, a few don't`() {
        assertEquals(Verdict.DEVICE, Run().apply { play(100); m.dropped(100) }.end()!!.verdict)
        assertEquals(Verdict.GOOD, Run().apply { play(100); m.dropped(5) }.end()!!.verdict)
    }

    @Test
    fun `loading at the start and after a seek is not a stall`() {
        val r = Run().apply { play(3, playing = false); play(60); m.seeked(); play(4, playing = false); play(20) }
        assertEquals(0, r.end()!!.stalls)
    }

    @Test
    fun `half a second of buffering isn't a stall, or a good evening would read as trouble`() {
        val r = Run().apply { play(60) }
        r.now += 500
        r.m.tick(r.now, playing = false, buffering = true, loading = true, bytes = r.bytes, bufferedMs = r.buffered)
        r.play(30)
        assertEquals(Verdict.GOOD, r.end()!!.verdict)
    }

    @Test
    fun `a minute is the least that says something, and a session survives being stored`() {
        assertNull(Run().apply { play(40) }.end())
        val s = Run().apply { play(90) }.end()!!
        assertEquals(s, PlaybackSession.decode(s.encode()))
        assertNull(PlaybackSession.decode("kapot"))
    }
}
