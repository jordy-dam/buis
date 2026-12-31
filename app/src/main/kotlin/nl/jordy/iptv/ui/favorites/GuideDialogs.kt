package nl.jordy.iptv.ui.favorites

import androidx.compose.ui.text.style.TextOverflow
import nl.jordy.iptv.ui.components.popupPanel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import nl.jordy.iptv.data.repo.Guide
import nl.jordy.iptv.data.repo.GuideRepository
import nl.jordy.iptv.ui.components.ListItemSurface
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.components.SecondaryButton
import nl.jordy.iptv.ui.components.TvTextField
import nl.jordy.iptv.ui.components.ignoreHeldKey
import nl.jordy.iptv.ui.theme.TextSecondary

@Composable
private fun DialogColumn(content: @Composable () -> Unit) = Column(
    Modifier.ignoreHeldKey().popupPanel().padding(32.dp).width(560.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
) { content() }

/** A new guide, or a new name for one. Left empty, it's called [unnamed]. */
@Composable
fun GuideNameDialog(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit, unnamed: String = GuideRepository.DEFAULT_NAME) {
    var name by remember { mutableStateOf(initial) }
    val field = remember { FocusRequester() }
    val save = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        DialogColumn {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            TvTextField(
                "Naam",
                name,
                { name = it },
                // Down from the wide field would land on whichever button is nearest its middle: Annuleren.
                Modifier.focusRequester(field).onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) { save.requestFocus(); true } else false
                },
                imeAction = ImeAction.Done,
                onImeAction = { onSave(name) },
            )
            Text("Leeg laten heet hij \"$unnamed\".", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PrimaryButton("Opslaan", { onSave(name) }, Modifier.focusRequester(save))
                SecondaryButton("Annuleren", onDismiss)
            }
        }
    }
    LaunchedEffect(Unit) { field.requestFocus() }
}

/** Long-press on a guide: its timeline, pick its channels, rename or delete it. Deleting asks again, focus on Annuleren. */
@Composable
fun GuideMenuDialog(guide: Guide, onTimeline: () -> Unit, onPickChannels: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    if (!confirm) {
        // No onDismiss after an option: each one closes this menu itself, or asks again in its place.
        val options = listOfNotNull(
            ("Tijdlijn" to onTimeline).takeIf { guide.channels.isNotEmpty() },
            "Zenders kiezen" to onPickChannels, "Naam wijzigen" to onRename, "Verwijderen" to { confirm = true },
        )
        ChannelMenuDialog(guide.name, options, onDismiss, closeOnPick = false)
        return
    }
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        DialogColumn {
            Text("${guide.name} verwijderen?", style = MaterialTheme.typography.headlineMedium)
            Text(
                "De gids en zijn ${guide.channels.size} zenders verdwijnen. De zenders zelf blijven in Live TV.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SecondaryButton("Annuleren", onDismiss, Modifier.focusRequester(first))
                PrimaryButton("Verwijderen", onDelete)
            }
        }
    }
    LaunchedEffect(Unit) { first.requestFocus() }
}

/** The profile's guides, folded out of the one button in Favorieten, and a new one below them. */
@Composable
fun GuideListDialog(guides: List<Guide>, selected: Long?, onPick: (Guide) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit) {
    val current = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.ignoreHeldKey().popupPanel().padding(20.dp).width(320.dp).heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(guides, key = { it.id }) { g ->
                ListItemSurface(g.name, selected = g.id == selected, onClick = { onPick(g) }, modifier = if (g.id == selected) Modifier.focusRequester(current) else Modifier)
            }
            item(key = "new") { ListItemSurface("+ Nieuwe gids", selected = false, onClick = onNew) }
        }
    }
    LaunchedEffect(Unit) { runCatching { current.requestFocus() } }
}

/** Back while picking channels, with something changed: the ticks go only after a second OK. */
@Composable
fun StopPickingDialog(onStop: () -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        DialogColumn {
            Text("Stoppen met kiezen?", style = MaterialTheme.typography.headlineMedium)
            Text("Wat je hebt aangevinkt wordt niet bewaard.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PrimaryButton("Verder kiezen", onDismiss, Modifier.focusRequester(first))
                SecondaryButton("Stoppen", onStop)
            }
        }
    }
    LaunchedEffect(Unit) { first.requestFocus() }
}

/** Holding OK on a channel in a guide, or on a guide: what to do with it, the first one focused. */
@Composable
fun ChannelMenuDialog(name: String, options: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit, closeOnPick: Boolean = true) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.ignoreHeldKey().popupPanel().padding(20.dp).width(320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp, bottom = 6.dp))
            options.forEachIndexed { i, (label, action) ->
                ListItemSurface(label, selected = false, onClick = { if (closeOnPick) onDismiss(); action() }, modifier = if (i == 0) Modifier.focusRequester(first) else Modifier)
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

/** Long-press on a channel in Live TV with two guides or more: tick the guides it should be in. */
@Composable
fun GuidePickDialog(channelName: String, guides: List<Guide>, streamId: Int, onToggle: (Guide) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        DialogColumn {
            Text("$channelName in gids", style = MaterialTheme.typography.headlineMedium)
            LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(guides, key = { it.id }) { g ->
                    ListItemSurface(
                        text = g.name,
                        selected = false,
                        checked = g.channels.any { it.streamId == streamId },
                        onClick = { onToggle(g) },
                        modifier = if (g == guides.first()) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
            // The only button, so the main one, like Klaar in Volgen and Voorkeurslanden.
            PrimaryButton("Klaar", onDismiss)
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}
