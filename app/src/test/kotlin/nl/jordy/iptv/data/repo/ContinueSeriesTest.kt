package nl.jordy.iptv.data.repo

import nl.jordy.iptv.data.db.EpisodeEntity
import nl.jordy.iptv.data.db.PlaybackPositionEntity
import nl.jordy.iptv.data.xtream.ContentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Someone following a series finds the episode they want next on Home, started or not. */
class ContinueSeriesTest {
    private fun ep(id: Int, season: Int, number: Int) = EpisodeEntity(id, 1, season, number, "E$id", "mkv", null, null, null)
    private fun at(id: Int, percent: Int, updated: Long) = id to PlaybackPositionEntity(1, ContentType.SERIES, id, percent * 1_000L, 100_000, updated)

    // Out of order, as providers send them.
    private val episodes = listOf(ep(21, 2, 1), ep(11, 1, 1), ep(13, 1, 3), ep(12, 1, 2))

    @Test
    fun `a finished episode brings the next one, not started`() {
        val e = ContinueSeries.entry(episodes, emptyMap(), mapOf(11 to 100L))!!
        assertEquals(12, e.episode.episodeId)
        assertNull(e.position)
    }

    @Test
    fun `the next season follows the last episode of this one`() {
        assertEquals(21, ContinueSeries.entry(episodes, emptyMap(), mapOf(13 to 100L))!!.episode.episodeId)
    }

    @Test
    fun `halfway an episode, that one stays, also past the 70 percent that marks it seen`() {
        val e = ContinueSeries.entry(episodes, mapOf(at(12, 80, 300)), mapOf(11 to 100L, 12 to 250L))!!
        assertEquals(12, e.episode.episodeId)
        assertNotNull(e.position)
    }

    @Test
    fun `stopped during the credits, the next one is up`() {
        assertEquals(13, ContinueSeries.entry(episodes, mapOf(at(12, 93, 300)), mapOf(12 to 250L))!!.episode.episodeId)
    }

    @Test
    fun `an episode left halfway long ago doesn't hold back what was watched since`() {
        assertEquals(21, ContinueSeries.entry(episodes, mapOf(at(11, 40, 50)), mapOf(12 to 100L, 13 to 200L))!!.episode.episodeId)
    }

    @Test
    fun `nothing when every known episode is seen, or nothing was watched`() {
        assertNull(ContinueSeries.entry(episodes, emptyMap(), episodes.associate { it.episodeId to 100L }))
        assertNull(ContinueSeries.entry(episodes, emptyMap(), emptyMap()))
    }
}
