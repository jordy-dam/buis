package nl.jordy.iptv.data.xtream

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The label is a promise about the picture, so it follows the real size, in the odd shapes providers send. */
class PictureQualityTest {
    private fun film(info: String) = XtreamParser.movieInfo(Json.parseToJsonElement("""{"info":$info,"movie_data":{}}""")).quality

    @Test
    fun `black bars cut off don't make a film lower quality`() {
        assertEquals("1080p", PictureQuality.label(1920, 800))
        assertEquals("1080p", PictureQuality.label(1440, 1080))
        assertEquals("4K", PictureQuality.label(3840, 1600))
        assertEquals("720p", PictureQuality.label(1280, 536))
        assertEquals("SD", PictureQuality.label(720, 576))
    }

    @Test
    fun `a film's own video info, interlaced told apart, nothing when it is missing`() {
        assertEquals("1080p", film("""{"video":{"width":1920,"height":1080,"field_order":"progressive"}}"""))
        assertEquals("1080i", film("""{"video":{"width":"1920","height":"1080","field_order":"tt"}}"""))
        assertNull(film("""{"video":[]}"""))
        assertNull(film("""{"video":{"codec_name":"h264"}}"""))
        assertNull(film("[]"))
    }

    @Test
    fun `a series is what most of its episodes are`() {
        fun e(n: Int, height: Int) = """{"id":$n,"episode_num":$n,"season":1,"info":{"video":{"width":${height * 16 / 9},"height":$height}}}"""
        val info = XtreamParser.seriesInfo(1, Json.parseToJsonElement("""{"episodes":{"1":[${e(1, 576)},${e(2, 1080)},${e(3, 1080)}]}}"""))
        assertEquals("1080p", info.quality)
    }
}
