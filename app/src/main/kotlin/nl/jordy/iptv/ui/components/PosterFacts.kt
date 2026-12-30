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

/** Between the posters of a grid: room for the glow. */
val GridGap = 16.dp
