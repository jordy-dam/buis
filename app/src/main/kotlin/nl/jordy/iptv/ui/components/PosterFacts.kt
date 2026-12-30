package nl.jordy.iptv.ui.components

import androidx.compose.ui.unit.dp
import nl.jordy.iptv.data.repo.Taste

/** The words about a tile on Home. */
data class PosterDetails(
    val title: String,
    val facts: String,
    val plot: String,
    /** How much is left, or why it is suggested. */
    val note: String? = null,
)

/** "2000 · ★ 6,4 · Actie", from whatever is known. */
fun posterFacts(year: Int?, rating: Double?, genre: String?) = listOfNotNull(
    year?.takeIf { it > 0 }?.toString(),
    Taste.ratingLabel(rating),
    genre?.split(',', '/', '|')?.first()?.trim()?.ifEmpty { null },
).joinToString(" · ")

/** "1 seizoen", "4 seizoenen"; null when BUIS doesn't know the episodes. Season 0 is specials, not a season, unless there is nothing else. */
fun seasonsLabel(seasons: Collection<Int>): String? {
    val all = seasons.toSet()
    return when (val n = (all - 0).size.takeIf { it > 0 } ?: all.size) {
        0 -> null
        1 -> "1 seizoen"
        else -> "$n seizoenen"
    }
}

/** Between the posters of a grid: room for the glow. */
val GridGap = 16.dp
