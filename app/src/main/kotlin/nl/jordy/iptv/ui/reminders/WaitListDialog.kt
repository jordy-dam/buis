package nl.jordy.iptv.ui.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import nl.jordy.iptv.data.db.WaitEntity
import nl.jordy.iptv.ui.components.Focus
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.theme.TextSecondary
import nl.jordy.iptv.ui.components.popupPanel

/** What the profile waits for ("Laat weten als hij er is" in Zoeken), looks like [FollowDialog]; OK on a line removes it. */
@Composable
internal fun WaitListDialog(waits: List<WaitEntity>, onRemove: (String) -> Unit, onDismiss: () -> Unit) {
    val rows = remember { mutableMapOf<String, FocusRequester>() }
    val done = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            withFrameNanos { } // the list's lines exist only after the first layout
            runCatching { (waits.firstOrNull()?.let { rows[it.term] } ?: done).requestFocus() }
        }
        Column(
            Modifier.popupPanel().padding(32.dp).width(520.dp).heightIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Waar je op wacht", style = MaterialTheme.typography.headlineMedium)
            Text(
                if (waits.isEmpty()) "Je wacht nergens op. Zoek een film of serie die er nog niet is en kies \"Laat weten als hij er is\"."
                else "BUIS kijkt na elke catalogusvernieuwing. OK haalt een titel weg.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(waits, key = { _, w -> w.term }) { i, w ->
                    Surface(
                        onClick = {
                            // Focus first goes to the line that takes its place, so it isn't lost with it. In a
                            // long list that one can be off screen (not composed): then the one above.
                            val near = listOfNotNull(waits.getOrNull(i + 1), waits.getOrNull(i - 1)).mapNotNull { rows[it.term] }
                            (near + done).any { runCatching { it.requestFocus() }.getOrDefault(false) }
                            onRemove(w.term)
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(remember(w.term) { rows.getOrPut(w.term) { FocusRequester() } }),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                        colors = Focus.bar(container = Color.Transparent),
                        border = Focus.outline(),
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Text(w.term, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (w.foundId == null) "Nog niet binnen" else "Binnen: ${w.foundTitle}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            PrimaryButton("Klaar", onDismiss, Modifier.focusRequester(done))
        }
    }
}
