package nl.jordy.iptv.data.xtream

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkTest {
    @Test
    fun `a poster on a provider's dead image server is loaded from TMDB`() {
        assertEquals(
            "https://image.tmdb.org/t/p/w600_and_h900_bestv2/k7Us5kt3cGwlFWneLWQDrUnVTQm.jpg",
            Artwork.resolve("http://img.example:8080/images/k7Us5kt3cGwlFWneLWQDrUnVTQm_big.jpg"),
        )
    }

    @Test
    fun `artwork that isn't a TMDB copy keeps its own link`() {
        for (url in listOf(
            "http://img.example/images/65341_tv_backdrop_0.jpg",
            "http://img.example/images/_big.jpg",
            "https://m.example/images/I/81XeBxhOkVL._AC_UF894,1000_QL80_.jpg",
            "https://image.tmdb.org/t/p/w500/k7Us5kt3cGwlFWneLWQDrUnVTQm.jpg",
        )) assertEquals(url, Artwork.resolve(url))
    }

    @Test
    fun `a small TMDB picture is asked large enough for a card, others stay`() {
        assertEquals("https://image.tmdb.org/t/p/w780/still.jpg", Artwork.resolve("https://image.tmdb.org/t/p/w185/still.jpg"))
        listOf("https://image.tmdb.org/t/p/w1280/a.jpg", "https://image.tmdb.org/t/p/original/a.jpg", "https://image.tmdb.org/t/p/w600_and_h900_bestv2/a.jpg", "http://host/t/p/w185/a.jpg")
            .forEach { assertEquals(it, Artwork.resolve(it)) }
    }

    @Test
    fun `a still fills the screen without the 4K original, other servers keep their link`() {
        listOf("w300", "w780", "original").forEach {
            assertEquals("https://image.tmdb.org/t/p/w1280/a.jpg", Artwork.still("https://image.tmdb.org/t/p/$it/a.jpg"))
        }
        assertEquals("http://host/img/a.jpg", Artwork.still("http://host/img/a.jpg"))
    }
}
