package nl.jordy.iptv.data.repo

import nl.jordy.iptv.data.db.LineupRow
import nl.jordy.iptv.data.db.LiveChannelEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Names are the real provider's. A wrong merge hides a channel, a missed one shows it twice. */
class ChannelMergeTest {
    private var id = 0
    private fun ch(name: String, guide: String? = null, category: String = "1") = LiveChannelEntity(category, ++id, name, null, guide, id, 1)
    private fun row(name: String, category: String, guide: String? = null, country: String = "NL") = LineupRow(ch(name, guide, category), category, country)
    private fun together(a: String, b: String, guide: String? = null) = ChannelMerge.groups(listOf(ch(a, guide), ch(b, guide))).size == 1

    @Test
    fun `spellings of one channel merge`() {
        listOf(
            "RTL 4" to "VIDEOLAND┃ RTL 4", "TV538" to "TV 538", "SLAM!" to "SLAM!TV", "RTV OOST" to "TV OOST",
            "HORSE AND COUNTRY" to "HORSE & COUNTRY TV", "NGC WILD" to "NATIONAL GEOGRAPHIC WILD",
        ).forEach { (a, b) -> assertTrue("$a = $b", together(a, b)) }
        assertTrue(together("VERONICA / DISNEYXD", "VERONICA / DINSEYXD", "v.nl"))
        assertTrue(together("ESPN", "ESPN 1", "espn.nl"))
    }

    @Test
    fun `different channels stay apart, also when the provider gives them one guide id`() {
        listOf(
            "NPO 2" to "NPO 2 EXTRA", "NATIONAL GEOGRAPHIC" to "NATIONAL GEOGRAPHIC WILD", "STINGRAY DJAZZ" to "STINGRAY I-CONCERTS",
            "TV NOORD" to "NOORD HOLLAND (NH)", "ESPN 1" to "ESPN 2", "VIAPLAY TV" to "VIAPLAY TV+",
            "F1 TV┃ LEC LECLERC ┃ FERRARI" to "F1 TV┃ HAM HAMILTON ┃ FERRARI",
        ).forEach { (a, b) -> assertFalse("$a ≠ $b", together(a, b, "x.nl")) }
    }

    @Test
    fun `apart wins from a detour over a third name`() {
        val rules = ChannelMerge.Rules(listOf(listOf("A1", "B1"), listOf("B1", "C1")), listOf(listOf("A1", "C1")))
        assertEquals(2, ChannelMerge.groups(listOf(ch("A1"), ch("B1"), ch("C1")), rules).size)
    }

    @Test
    fun `the lineup has every channel once, small ones too, and no event slots`() {
        val rows = listOf(
            row("NPO 1", "NEDERLAND", "npo1.nl"), row("OMROEP VENLO", "NEDERLAND"), row("RTL 4", "NEDERLAND"),
            row("NPO 1", "ZIGGO KABEL"), row("RTL 4", "ZIGGO KABEL"),
            row("DAZN EVENT 1", "DAZN EVENT"), row("DAZN EVENT 2", "DAZN EVENT"), row("DAZN EVENT 3", "DAZN EVENT"),
        )
        val lineup = ChannelMerge.lineup(rows)
        assertEquals(listOf("NPO 1", "OMROEP VENLO", "RTL 4"), lineup.map { it.channel.name })
        assertEquals(listOf(2, 1, 2), lineup.map { it.versions.size })
    }

    @Test
    fun `the same name in another country is another channel`() {
        val rows = listOf(row("ESPN 1", "NEDERLAND", "espn.nl"), row("ESPN 1", "AUSTRALIA", "espn.au", country = "AU"))
        assertEquals(2, ChannelMerge.lineup(rows).size)
    }

    @Test
    fun `the version with a guide stands for the channel, so what's on now shows`() {
        val rows = listOf(row("RTL Z", "NEDERLAND"), row("RTL Z", "ZIGGO KABEL", "rtlz.nl"))
        assertEquals("rtlz.nl", ChannelMerge.lineup(rows).single().channel.epgChannelId)
    }

    @Test
    fun `themes come from the provider's headings, and a mixed category gives none`() {
        val rows = listOf(
            row("NPO 1", "NEDERLAND", "a"), row("☰☰☰☰ NL┃ JEUGD PAKKET HD ☰☰☰☰", "NEDERLAND"), row("NICKELODEON", "NEDERLAND", "b"),
            row("☰☰☰☰ NL┃ LIFESTYLE PAKKET HD ☰☰☰☰", "NEDERLAND"), row("TLC", "NEDERLAND", "c"), row("ZIGGO SPORT 2", "NEDERLAND", "d"),
            row("MTV", "AMUSEMENT | MUZIEK", "e"),
        )
        assertEquals(
            mapOf("NPO 1" to emptySet(), "NICKELODEON" to setOf("Kids"), "TLC" to emptySet(), "ZIGGO SPORT 2" to setOf("Sport"), "MTV" to emptySet<String>()),
            ChannelMerge.lineup(rows).associate { it.channel.name to it.themes },
        )
    }

    @Test
    fun `a channel starts with its own version until that one keeps hiccuping`() {
        val own = ch("NPO 1")
        val steady = ch("NPO 1")
        val c = LineupChannel(own, listOf(own, steady))
        val good = ChannelAdvice.Stats(5, 0)
        assertEquals(own.streamId, ChannelAdvice.start(c, emptyMap()))
        assertEquals("one bad evening is no reason to switch", own.streamId, ChannelAdvice.start(c, mapOf(own.streamId to ChannelAdvice.Stats(2, 1), steady.streamId to good)))
        assertEquals(steady.streamId, ChannelAdvice.start(c, mapOf(own.streamId to ChannelAdvice.Stats(4, 3), steady.streamId to good)))
    }
}
