package nl.jordy.iptv.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Whose turn the corner is. The player draws its own cards and its bar; reminders and bedtime float over
 * the whole app in a window of their own, so neither can see the other. One card at a time: a player card
 * that acts by itself when its time is up goes first (nobody may miss it), else the app's card does.
 */
object CornerTurn {
    /** The player shows a card that can't wait; reminders and bedtime come after it. */
    var playerFirst by mutableStateOf(false)
        private set

    /** Height of the player bar while it shows: cards sit above it. */
    var barLift by mutableStateOf(0.dp)
        private set

    /** A reminder or bedtime is on screen: the player keeps its waiting card back. */
    var appCardUp by mutableStateOf(false)

    private var owner: Any? = null

    fun player(who: Any, first: Boolean, lift: Dp) {
        owner = who
        playerFirst = first
        barLift = lift
    }

    /** Only the player that spoke last: a reminder opens the next one before the old one is gone. */
    fun playerGone(who: Any) {
        if (owner !== who) return
        owner = null
        playerFirst = false
        barLift = 0.dp
    }
}
