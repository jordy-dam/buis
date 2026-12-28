package nl.jordy.iptv.ui.player

import androidx.compose.ui.unit.dp
import nl.jordy.iptv.ui.components.CornerTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CornerTurnTest {
    @Test
    fun `a card that acts by itself is never hidden behind a reminder`() {
        assertTrue(Card.SLEEP.goesFirst(false))
        assertTrue(Card.THUMBS.goesFirst(false))
        assertTrue(Card.NEXT.goesFirst(nextCounts = true))
    }

    @Test
    fun `a card that can wait for minutes doesn't make someone miss their programme`() {
        assertFalse(Card.BREAK.goesFirst(false))
        assertFalse("Kijk je nog? waits forever", Card.NEXT.goesFirst(nextCounts = false))
    }

    @Test
    fun `the old player leaving doesn't clear what the new one said`() {
        val old = Any()
        val new = Any()
        CornerTurn.player(old, first = true, lift = 100.dp)
        CornerTurn.player(new, first = true, lift = 80.dp)
        CornerTurn.playerGone(old)
        assertEquals(80.dp, CornerTurn.barLift)
        CornerTurn.playerGone(new)
        assertFalse(CornerTurn.playerFirst)
        assertEquals(0.dp, CornerTurn.barLift)
    }
}
