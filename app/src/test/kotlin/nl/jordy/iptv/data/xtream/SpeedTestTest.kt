package nl.jordy.iptv.data.xtream

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SpeedTestTest {
    private val server = MockWebServer()
    private val http = OkHttpClient()
    private val films = listOf(1 to "mkv", 2 to "mp4")

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private suspend fun run() = SpeedTest(XtreamClient(http), http).run(XtreamCredentials(server.url("/").toString(), "u", "p"), films)
    private fun account(active: Int, max: Int) =
        server.enqueue(MockResponse.Builder().body("""{"user_info":{"auth":1,"status":"Active","active_cons":"$active","max_connections":"$max"}}""").build())

    @Test
    fun `no film is opened when every connection is in use, or someone's stream could be cut off`() = runTest {
        account(active = 1, max = 1)
        assertEquals(SpeedResult.Busy, run())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `a dead film is skipped for the next one`() = runTest {
        account(active = 0, max = 1)
        server.enqueue(MockResponse.Builder().code(404).build())
        server.enqueue(MockResponse.Builder().body("x".repeat(500_000)).build())
        assertTrue(run() is SpeedResult.Measured)
    }

    @Test
    fun `no working film is a failure, not a speed of zero`() = runTest {
        account(active = 0, max = 0)
        repeat(2) { server.enqueue(MockResponse.Builder().code(403).build()) }
        assertEquals(SpeedResult.Failed, run())
    }

    @Test
    fun `the slow start of a connection doesn't lower the speed`() {
        val m = SpeedMeter()
        m.update(100_000, 1_500)
        m.update(100_000 + 8_500_000, 10_000)
        assertEquals(8_000, m.kbps)
    }
}
