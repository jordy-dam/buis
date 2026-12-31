package nl.jordy.iptv.ui.favorites

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import nl.jordy.iptv.data.repo.Guide
import nl.jordy.iptv.ui.components.Chip

/** What the guide button has open. The same button is in Live TV and Favorieten. */
class GuideButtonState {
    var unfolded by mutableStateOf(false)
    var menuFor by mutableStateOf<Guide?>(null)
    var naming by mutableStateOf<Guide?>(null)
    var focused by mutableStateOf(false)
}

@Composable
fun rememberGuideButtonState() = remember { GuideButtonState() }

/**
 * "Mijn gids ▾ · Tijdlijn", one button however many guides there are: OK shows the guide, OK again folds out the
 * others, holding OK gives its options. Without a guide it's "+ Nieuwe gids". [modifier] goes to the button.
 */
fun LazyListScope.guideButton(state: GuideButtonState, guide: Guide?, selected: Boolean, modifier: Modifier, onPick: (Guide) -> Unit, onOpenGuide: (Long) -> Unit, onNew: () -> Unit, timeline: Boolean = true) {
    if (guide == null) {
        item(key = "new") { Chip("+ Nieuwe gids", false, modifier, onClick = onNew) }
        return
    }
    item(key = "guide") {
        Chip(
            guide.name, selected, modifier.onFocusChanged { state.focused = it.isFocused },
            onLongClick = { state.menuFor = guide }, unfolds = true,
        ) { if (selected) state.unfolded = true else onPick(guide) }
    }
    if (timeline && guide.channels.isNotEmpty()) item(key = "timeline") { Chip("Tijdlijn", false) { onOpenGuide(guide.id) } }
}

/** The windows of [guideButton]. */
@Composable
fun GuideButtonDialogs(
    state: GuideButtonState,
    guides: List<Guide>,
    selected: Long?,
    onPick: (Guide) -> Unit,
    onOpenGuide: (Long) -> Unit,
    /** To tick channels, for this guide or (null) a new one. */
    onPickChannels: (Guide?) -> Unit,
    onRename: (Guide, String) -> Unit,
    onDelete: (Guide) -> Unit,
) {
    if (state.unfolded) GuideListDialog(
        guides, selected,
        onPick = { state.unfolded = false; onPick(it) },
        onNew = { state.unfolded = false; onPickChannels(null) },
        onDismiss = { state.unfolded = false },
    )
    state.menuFor?.let { g ->
        GuideMenuDialog(
            g,
            onTimeline = { state.menuFor = null; onOpenGuide(g.id) },
            onPickChannels = { state.menuFor = null; onPickChannels(g) },
            onRename = { state.menuFor = null; state.naming = g },
            onDelete = { state.menuFor = null; onDelete(g) },
            onDismiss = { state.menuFor = null },
        )
    }
    state.naming?.let { g ->
        GuideNameDialog("Naam wijzigen", g.name, onSave = { onRename(g, it); state.naming = null }, onDismiss = { state.naming = null })
    }
}
