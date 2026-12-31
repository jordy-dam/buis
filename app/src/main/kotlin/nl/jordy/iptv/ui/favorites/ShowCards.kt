package nl.jordy.iptv.ui.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import nl.jordy.iptv.data.db.ShowAiringRow
import nl.jordy.iptv.data.repo.Show
import nl.jordy.iptv.data.xtream.NameParser
import nl.jordy.iptv.ui.components.ChannelLogos
import nl.jordy.iptv.ui.components.ListItemSurface
import nl.jordy.iptv.ui.components.Spotlight
import nl.jordy.iptv.ui.components.ignoreHeldKey
import nl.jordy.iptv.ui.components.popupPanel
import nl.jordy.iptv.ui.theme.Live
import nl.jordy.iptv.ui.theme.TextSecondary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.forLanguageTag("nl-NL"))
private val clock = DateTimeFormatter.ofPattern("HH:mm")

/** "vandaag", "gisteren", "morgen", else "di 29 dec". */
internal fun airDay(sec: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String =
    when (val day = Instant.ofEpochSecond(sec).atZone(zone).toLocalDate()) {
        today -> "vandaag"
        today.minusDays(1) -> "gisteren"
        today.plusDays(1) -> "morgen"
        else -> shortDay.format(day).replace(".", "")
    }

private fun airTime(sec: Long) = "${airDay(sec)} ${clock.format(Instant.ofEpochSecond(sec).atZone(ZoneId.systemDefault()))}"
private fun String.capital() = replaceFirstChar { it.uppercase() }
private val ShowAiringRow.channel get() = NameParser.parse(channelName).title

/** On the card: what's on beats what's new, that beats what's coming. */
internal fun Show.note(): String {
    val newest = episodes.firstOrNull()
    val coming = next
    return when {
        onAir != null -> "Nu bezig"
        newest != null && isNew -> "Nieuw · ${airDay(newest.airing.start)}"
        coming != null -> airTime(coming.airing.start).capital()
        newest != null -> "Terugkijken"
        else -> "Nu niet in de gids"
    }
}

private fun Show.nextLine() = next?.let { "Volgende: ${airTime(it.airing.start)} op ${it.channel}" }

internal fun Show.spotlight(): Spotlight {
    val a = face
    return Spotlight(
        "show/$key", title,
        facts = listOfNotNull(a?.channel, a?.airing?.episode, a?.airing?.subtitle).joinToString(" · "),
        note = note(),
        text = listOfNotNull(
            listOfNotNull(nextLine(), when (episodes.size) { 0 -> null; 1 -> "1 om terug te kijken"; else -> "${episodes.size} om terug te kijken" })
                .joinToString(" · ").ifEmpty { null },
            a?.airing?.description?.trim()?.ifEmpty { null } ?: "Zodra het weer in de gids staat, zie je hier wanneer het komt.".takeIf { a == null },
        ).joinToString("\n"),
        ambientUrl = imageUrl ?: a?.let { ChannelLogos.of(it.channel, it.logoUrl) }, logo = imageUrl == null,
    )
}

/** "Gisteren 20:00 · S35 E80 · De bruiloft". */
private fun ShowAiringRow.label() = listOfNotNull(airTime(airing.start).capital(), airing.episode, airing.subtitle?.trim()?.ifEmpty { null }).joinToString(" · ")

/** OK on a programme: what's on, the episodes to watch back (newest first), when the next one is, and to stop following. */
@Composable
internal fun ShowDialog(show: Show, hasSeries: Boolean, onPlay: (ShowAiringRow, fromStart: Boolean) -> Unit, onSeries: () -> Unit, onUnfollow: () -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    val rows: List<Pair<String, () -> Unit>> = buildList {
        show.onAir?.let { a ->
            add("Nu kijken op ${a.channel}" to { onPlay(a, false) })
            if (a.hasArchive) add("Vanaf het begin" to { onPlay(a, true) })
        }
        show.episodes.forEach { a -> add(a.label() to { onPlay(a, true) }) }
        if (hasSeries) add("Alle afleveringen bij Series" to onSeries)
        add("Niet meer volgen" to onUnfollow)
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.ignoreHeldKey().popupPanel().padding(20.dp).width(480.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(show.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp))
            show.nextLine()?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Live, modifier = Modifier.padding(start = 14.dp)) }
            if (show.episodes.isEmpty()) Text(
                "Er is nog niets om terug te kijken. Afleveringen komen hier zodra ze geweest zijn, als de zender ze bewaart.",
                style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(start = 14.dp),
            )
            LazyColumn(Modifier.heightIn(max = 340.dp), contentPadding = PaddingValues(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(rows.size) { i ->
                    ListItemSurface(rows[i].first, selected = false, onClick = rows[i].second, modifier = if (i == 0) Modifier.focusRequester(first) else Modifier)
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}
