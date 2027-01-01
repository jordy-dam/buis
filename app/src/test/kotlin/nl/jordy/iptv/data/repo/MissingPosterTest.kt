package nl.jordy.iptv.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.xtream.XtreamParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The provider's film list lost many posters (2027-01-01); what the details give must last, and never replace a good one. */
@RunWith(RobolectricTestRunner::class)
class MissingPosterTest {
    @Test
    fun `a found poster stays in every category of the film, and one the list gave is left alone`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build()
        fun film(category: String, id: Int, poster: String?) = MovieEntity(category, id, "Film $id", poster, null, null, "mp4", null, id, 1)
        db.catalog().upsertMovies(listOf(film("nl", 1, null), film("top", 1, null), film("nl", 2, "https://a/list.jpg")))

        db.catalog().fillPoster(1, "https://a/details.jpg")
        db.catalog().fillPoster(2, "https://a/details.jpg")

        assertEquals("https://a/details.jpg", db.catalog().moviesByIds(listOf(1)).single().posterUrl)
        assertEquals("https://a/list.jpg", db.catalog().moviesByIds(listOf(2)).single().posterUrl)
        db.close()
    }

    @Test
    fun `an answer that says nothing is told apart, so it can't overwrite stored details`() {
        fun info(json: String) = XtreamParser.movieInfo(Json.parseToJsonElement(json))
        assertTrue(info("""{"info":[],"movie_data":{"stream_id":1,"container_extension":"mkv"}}""").isEmpty)
        assertTrue(info("[]").isEmpty)
        assertFalse(info("""{"info":{"genre":"Drama"}}""").isEmpty)
    }
}
