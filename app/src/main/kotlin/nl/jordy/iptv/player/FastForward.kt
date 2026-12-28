package nl.jordy.iptv.player

/**
 * Fast forward with the picture on: each press is a step faster, after the fastest it's normal again.
 * This is how an intro is skipped: the provider has no chapter marks and a cold open is never equally
 * long, so a fixed jump per series landed minutes too far. Watching it go by stops at the right spot.
 */
object FastForward {
    val SPEEDS = listOf(2, 3, 5)

    /** [current] null = normal speed. */
    fun next(current: Int?): Int? = if (current == null) SPEEDS.first() else SPEEDS.getOrNull(SPEEDS.indexOf(current) + 1)
}
