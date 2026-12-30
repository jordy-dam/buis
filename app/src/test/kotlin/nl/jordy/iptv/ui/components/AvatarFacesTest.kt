package nl.jordy.iptv.ui.components

import nl.jordy.iptv.data.profile.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarFacesTest {
    /** The picker offers FACES of them, and a new profile gets one: a missing drawing would show a letter instead. */
    @Test fun `every face on offer has a drawing`() {
        assertEquals(ProfileRepository.FACES, AvatarFaces.all.size)
    }

    /** Profiles store the number, so an existing one may never turn into another figure. */
    @Test fun `the first faces keep their number`() {
        assertEquals(
            listOf("Kat", "Vos", "Robot", "Uil", "Monster", "Hond", "Beer", "Panda", "Konijn", "Pinguïn", "Kikker", "Leeuw"),
            (1..12).map { AvatarFaces.name(it) },
        )
    }

    /** A figure missing from the order could never be chosen. */
    @Test fun `the picker offers the letter and every face once`() {
        assertEquals((0..ProfileRepository.FACES).toList(), AvatarFaces.pickOrder.sorted())
    }
}
