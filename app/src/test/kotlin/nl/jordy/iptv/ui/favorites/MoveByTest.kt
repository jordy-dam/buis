package nl.jordy.iptv.ui.favorites

import androidx.compose.ui.input.key.Key
import nl.jordy.iptv.data.db.GuideChannelEntity
import nl.jordy.iptv.data.repo.GuideRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoveByTest {
    private val guide = (1..7).map { GuideChannelEntity(guideId = 1, streamId = it, name = "$it", logoUrl = null, position = it) }

    private fun after(id: Int, key: Key) = GuideRepository.moved(guide, id, moveBy(key)!!).map { it.streamId }

    /** Five cards in a row: down has to land right underneath, not one further in the list. */
    @Test
    fun `down goes to the card underneath`() = assertEquals(listOf(1, 3, 4, 5, 6, 7, 2), after(2, Key.DirectionDown))

    @Test
    fun `where there is no card it stays put`() {
        assertEquals((1..7).toList(), after(4, Key.DirectionDown))
        assertEquals((1..7).toList(), after(3, Key.DirectionUp))
        assertEquals((1..7).toList(), after(1, Key.DirectionLeft))
    }

    /** OK puts it down; it must not be swallowed as a move. */
    @Test
    fun `OK is no move`() = assertNull(moveBy(Key.DirectionCenter))
}
